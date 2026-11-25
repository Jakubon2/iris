package cz.druheoci.glasses

import android.app.Activity
import android.graphics.Bitmap
import android.util.Log
import com.meta.wearable.dat.camera.Camera
import com.meta.wearable.dat.camera.addCamera
import com.meta.wearable.dat.camera.removeCamera
import com.meta.wearable.dat.camera.types.PhotoData
import com.meta.wearable.dat.camera.types.StreamConfiguration
import com.meta.wearable.dat.camera.types.StreamState
import com.meta.wearable.dat.camera.types.VideoQuality
import com.meta.wearable.dat.core.Wearables
import com.meta.wearable.dat.core.selectors.AutoDeviceSelector
import com.meta.wearable.dat.core.session.DeviceSession
import com.meta.wearable.dat.core.session.DeviceSessionState
import com.meta.wearable.dat.core.types.Permission
import com.meta.wearable.dat.core.types.PermissionStatus
import com.meta.wearable.dat.core.types.RegistrationState
import cz.druheoci.core.GlassesState
import cz.druheoci.core.Photo
import cz.druheoci.core.PhotoSource
import cz.druheoci.core.Trigger
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Brýle přes Meta Wearables DAT 1.1.0. Funguje se skutečnými i simulovanými brýlemi
 * (MockDeviceKit se zapíná zvlášť v [MockGlasses]).
 *
 * Fotka na pokyn: při capture() se spustí stream (pokud neběží), pořídí se fotka
 * přes stream.capturePhoto() a stream se po [IDLE_STOP_MS] nečinnosti zastaví (baterie, teplo).
 *
 * Ťuknutí: DAT podle dokumentace pozastaví session/stream při jednom ťuknutí na dotykovou plochu.
 * Tuto pauzu bereme jako ťuknutí a session hned obnovíme. EXPERIMENT – ověřit na skutečných brýlích.
 */
class DatGlasses(private val scope: CoroutineScope) : PhotoSource, Trigger {
  private val _state = MutableStateFlow(GlassesState.NOT_REGISTERED)
  override val state: StateFlow<GlassesState> = _state.asStateFlow()

  private val _taps = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
  override val taps: Flow<Unit> = _taps

  private val _lastError = MutableStateFlow<String?>(null)
  val lastError: StateFlow<String?> = _lastError.asStateFlow()

  private var session: DeviceSession? = null
  private var camera: Camera? = null
  private var stopJob: Job? = null
  private var lastTapMs = 0L
  private var registrationJob: Job? = null

  /** Sleduje registraci v Meta AI. Volat po Wearables.initialize. */
  fun observe() {
    if (registrationJob != null) return
    registrationJob =
        scope.launch {
          Wearables.registrationState.collect { reg ->
            Log.i(TAG, "registrace: $reg")
            when (reg) {
              RegistrationState.REGISTERED -> if (session == null) _state.value = GlassesState.CONNECTING
              RegistrationState.REGISTERING -> _state.value = GlassesState.REGISTERING
              else -> if (session == null) _state.value = GlassesState.NOT_REGISTERED
            }
          }
        }
  }

  /** Otevře Meta AI, kde uživatel aplikaci povolí. Návrat přes schéma druheoci://. */
  fun register(activity: Activity) {
    _state.value = GlassesState.REGISTERING
    Wearables.startRegistration(activity)
  }

  /**
   * Zkontroluje oprávnění kamery (případně o něj požádá přes Meta AI) a otevře session.
   * requestPermission spouští Wearables.RequestPermissionContract z aktivity.
   */
  suspend fun connect(requestPermission: suspend (Permission) -> PermissionStatus) {
    val status = Wearables.checkPermissionStatus(Permission.CAMERA).getOrDefault(PermissionStatus.Denied)
    if (status != PermissionStatus.Granted) {
      if (requestPermission(Permission.CAMERA) != PermissionStatus.Granted) {
        _state.value = GlassesState.NO_PERMISSION
        return
      }
    }
    openSession()
  }

  private fun openSession() {
    if (session != null) return
    _state.value = GlassesState.CONNECTING
    Wearables.createSession(AutoDeviceSelector())
        .fold(
            onSuccess = { s ->
              session = s
              scope.launch { s.errors.collect { e -> error("Session: ${e.description}") } }
              scope.launch {
                var previous: DeviceSessionState? = null
                s.state.collect { st ->
                  Log.i(TAG, "session: $st")
                  when (st) {
                    DeviceSessionState.STARTED -> _state.value = GlassesState.READY
                    DeviceSessionState.PAUSED -> {
                      // Pauza ze strany brýlí = ťuknutí na dotykovou plochu (viz KDoc).
                      if (previous == DeviceSessionState.STARTED) onDeviceTap()
                      s.resume()
                    }
                    DeviceSessionState.STOPPED -> {
                      session = null
                      camera = null
                      _state.value = GlassesState.CONNECTING
                    }
                    else -> Unit
                  }
                  previous = st
                }
              }
              s.start()
            },
            onFailure = { e, _ -> error("Nelze otevřít spojení s brýlemi: ${e.description}") },
        )
  }

  fun disconnect() {
    stopCamera()
    session?.stop()
    session = null
  }

  override suspend fun capture(): Photo? {
    val s = session ?: return null.also { error("Brýle nejsou připojené.") }
    if (s.state.value != DeviceSessionState.STARTED) {
      withTimeoutOrNull(5_000) { s.state.first { it == DeviceSessionState.STARTED } } ?: return null
    }
    stopJob?.cancel()
    val cam = camera ?: addCamera(s) ?: return null
    val streaming = withTimeoutOrNull(6_000) { cam.stream.state.first { it == StreamState.STREAMING } }
    if (streaming == null) {
      error("Kamera brýlí se nerozběhla.")
      return null
    }
    var photo: Photo? = null
    cam.stream
        .capturePhoto()
        .onSuccess { data -> photo = withContext(Dispatchers.Default) { toPhoto(data) } }
        .onFailure { e, _ -> error("Fotka selhala: ${e.description}") }
    scheduleStop()
    return photo
  }

  private fun addCamera(s: DeviceSession): Camera? {
    var result: Camera? = null
    s.addCamera(StreamConfiguration(videoQuality = VideoQuality.MEDIUM, frameRate = 15))
        .fold(
            onSuccess = { cam ->
              camera = cam
              result = cam
              scope.launch {
                var previous: StreamState? = null
                cam.stream.state.collect { st ->
                  if (st == StreamState.PAUSED && previous == StreamState.STREAMING) onDeviceTap()
                  previous = st
                }
              }
              scope.launch { cam.stream.errorStream.collect { e -> Log.w(TAG, "stream: ${e.description}") } }
              cam.stream.start().onFailure { e, _ -> error("Stream: ${e.description}") }
            },
            onFailure = { e, _ -> error("Kameru nelze přidat: ${e.description}") },
        )
    return result
  }

  private fun scheduleStop() {
    stopJob?.cancel()
    stopJob =
        scope.launch {
          delay(IDLE_STOP_MS)
          stopCamera()
        }
  }

  private fun stopCamera() {
    camera?.let {
      it.stop()
      session?.removeCamera()
    }
    camera = null
  }

  private fun onDeviceTap() {
    val now = System.currentTimeMillis()
    if (now - lastTapMs < 1_000) return
    lastTapMs = now
    Log.i(TAG, "ťuknutí na brýle")
    _taps.tryEmit(Unit)
  }

  private fun toPhoto(data: PhotoData): Photo {
    val bytes =
        when (data) {
          is PhotoData.Bitmap -> {
            val out = ByteArrayOutputStream()
            data.bitmap.compress(Bitmap.CompressFormat.JPEG, 95, out)
            out.toByteArray()
          }
          is PhotoData.HEIC -> {
            val buf = data.data.duplicate()
            ByteArray(buf.remaining()).also { buf.get(it) }
          }
        }
    return Photo(bytes, System.currentTimeMillis())
  }

  private fun error(message: String) {
    Log.w(TAG, message)
    _lastError.value = message
  }

  companion object {
    private const val TAG = "DruheOci"
    private const val IDLE_STOP_MS = 20_000L
  }
}
