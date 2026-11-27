package cz.druheoci.glasses

import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.media.ExifInterface
import android.util.Log
import com.meta.wearable.dat.camera.Camera
import com.meta.wearable.dat.camera.addCamera
import com.meta.wearable.dat.camera.photo.types.PhotoCaptureData
import com.meta.wearable.dat.camera.photo.types.PhotoError
import com.meta.wearable.dat.camera.photo.types.PhotoQuality
import com.meta.wearable.dat.camera.photo.types.PhotoResolution
import com.meta.wearable.dat.camera.photo.types.PhotoState
import com.meta.wearable.dat.camera.removeCamera
import com.meta.wearable.dat.camera.types.PhotoData
import com.meta.wearable.dat.camera.types.StreamConfiguration
import com.meta.wearable.dat.camera.types.StreamError
import com.meta.wearable.dat.camera.types.StreamState
import com.meta.wearable.dat.camera.types.VideoQuality
import com.meta.wearable.dat.core.Wearables
import com.meta.wearable.dat.core.selectors.AutoDeviceSelector
import com.meta.wearable.dat.core.session.DeviceSession
import com.meta.wearable.dat.core.session.DeviceSessionState
import com.meta.wearable.dat.core.types.DeviceCompatibility
import com.meta.wearable.dat.core.types.DeviceIdentifier
import com.meta.wearable.dat.core.types.DeviceSessionError
import com.meta.wearable.dat.core.types.LinkState
import com.meta.wearable.dat.core.types.Permission
import com.meta.wearable.dat.core.types.PermissionStatus
import com.meta.wearable.dat.core.types.RegistrationState
import com.meta.wearable.dat.core.types.ThermalLevel
import com.meta.wearable.dat.inputs.Inputs
import com.meta.wearable.dat.inputs.addInputs
import com.meta.wearable.dat.inputs.removeInputs
import com.meta.wearable.dat.inputs.types.InputEvent
import com.meta.wearable.dat.inputs.types.InputSource
import com.meta.wearable.dat.inputs.types.InputsConfiguration
import cz.druheoci.core.GlassesState
import cz.druheoci.core.Photo
import cz.druheoci.core.PhotoSource
import cz.druheoci.core.Trigger
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** Proč brýle teď nejdou použít – UI k tomu ukáže srozumitelnou hlášku a tlačítko na opravu. */
enum class GlassesIssue {
  NOT_REGISTERED,
  NO_PERMISSION,
  /** DAT aplikace v brýlích je zastaralá – opraví [DatGlasses.openFix] (Meta AI → App Connections). */
  APP_UPDATE_REQUIRED,
  /**
   * Session opakovaně padá hned při startu (SDK hlásí UNEXPECTED_ERROR, v logu SERVICE_NOT_FOUND):
   * aplikace v brýlích neodpovídá. Pomůže restart brýlí, nebo [DatGlasses.openFix] (Meta AI → App Connections).
   * Spojení se dál samo zkouší obnovit.
   */
  GLASSES_APP_UNREACHABLE,
  FIRMWARE_UPDATE_REQUIRED,
  NOT_CONNECTED,
  THERMAL,
  BATTERY_LOW,
}

/**
 * Jak brýle fotí pro čtení QR. Vyšší rozlišení = QR čitelný z větší dálky (9cm kód ve snímku
 * 504×896 jen na ~40 cm). Přepíná se bez nové instalace: `adb shell setprop debug.iris.capture PHOTO_LARGE`
 * (načte se při ťuknutí / prewarm), nebo přes [DatGlasses.captureMode].
 */
enum class CaptureMode {
  /** Snímek ze streamu 504×896 (VideoQuality.MEDIUM). Ověřeno na Pixel 10 + Ray-Ban Meta. */
  STREAM_MEDIUM,
  /** Snímek ze streamu 720×1280 (VideoQuality.HIGH): 1,43× víc pixelů na šířku. Na hardwaru neověřeno. */
  STREAM_HIGH,
  /**
   * Samostatná fotka (DAT Photo, beta) 1080p. Stream a Photo nesmí běžet zároveň: stream se zastaví,
   * po fotce se kamera odebere. Při chybě/timeoutu [DatGlasses.PHOTO_TIMEOUT_MS] → stream MEDIUM.
   */
  PHOTO_LARGE,
  /** Jako [PHOTO_LARGE], ale nativní 4032×3024 (delší přenos do telefonu). */
  PHOTO_FULL;

  val isPhoto: Boolean
    get() = this == PHOTO_LARGE || this == PHOTO_FULL
}

/**
 * Brýle přes Meta Wearables DAT 1.1.0. Funguje se skutečnými i simulovanými brýlemi
 * (MockDeviceKit se zapíná zvlášť v [MockGlasses]).
 *
 * Fotka na pokyn: při capture() se spustí stream (pokud neběží), pořídí se fotka
 * přes stream.capturePhoto() a stream se po [IDLE_STOP_MS] nečinnosti zastaví (baterie, teplo).
 * Rozlišení určuje [captureMode] (stream MEDIUM/HIGH, nebo samostatná fotka Photo LARGE/FULL).
 *
 * Ťuknutí: DAT podle dokumentace pozastaví session/stream při jednom ťuknutí na dotykovou plochu.
 * Tuto pauzu bereme jako ťuknutí a session hned obnovíme. EXPERIMENT – ověřit na skutečných brýlích.
 *
 * Spojení se samo obnovuje: po STOPPED nebo chybě s backoffem (2 s, 5 s, 10 s, max 5 pokusů),
 * po návratu do aplikace ([onAppResumed]) a ručně ([reconnect]). Problémy, které musí vyřešit
 * uživatel (aktualizace, registrace, oprávnění), hlásí [issue] a opravuje [openFix].
 */
class DatGlasses(private val scope: CoroutineScope) : PhotoSource, Trigger {
  private val _state = MutableStateFlow(GlassesState.NOT_REGISTERED)
  override val state: StateFlow<GlassesState> = _state.asStateFlow()

  private val _taps = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
  override val taps: Flow<Unit> = _taps

  /** Dvojí ťuknutí na dotykové ploše (DAT Inputs, beta: `InputEvent.Select`). */
  private val _doubleTaps = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
  val doubleTaps: Flow<Unit> = _doubleTaps

  /** Aplikace je propojená (registrovaná) v Meta AI – pro hlášku v Nastavení. */
  private val _registered = MutableStateFlow(false)
  val isRegistered: StateFlow<Boolean> = _registered.asStateFlow()

  /** Poslední chyba česky (pro UI). Surový text SDK jde jen do logu. */
  private val _lastError = MutableStateFlow<String?>(null)
  val lastError: StateFlow<String?> = _lastError.asStateFlow()

  private val _issue = MutableStateFlow<GlassesIssue?>(null)
  val issue: StateFlow<GlassesIssue?> = _issue.asStateFlow()

  private var session: DeviceSession? = null
  private var sessionJobs: List<Job> = emptyList()
  private var camera: Camera? = null
  /** Co je teď přidané: stream v dané kvalitě, nebo PHOTO_* (samostatná fotka, bez streamu). */
  private var cameraKind: CaptureMode? = null

  /** Režim focení – viz [CaptureMode]. Přepíše ho i systémová vlastnost [CAPTURE_MODE_PROP]. */
  @Volatile var captureMode: CaptureMode = DEFAULT_CAPTURE_MODE
  private var inputs: Inputs? = null
  private var inputsJobs: List<Job> = emptyList()
  private var lastDoubleTapMs = 0L
  private var stopJob: Job? = null
  private var retryJob: Job? = null
  private var retryAttempt = 0
  /** Neúspěšné starty session po sobě (UNEXPECTED_ERROR / DWA_UNAVAILABLE); nuluje se při STARTED. */
  private var startFailures = 0
  private var lastTapMs = 0L
  private var observeJobs: List<Job> = emptyList()
  private val deviceJobs = mutableMapOf<DeviceIdentifier, Job>()
  private var registered = false
  private var permissionGranted = false

  /** Sleduje registraci v Meta AI a stav brýlí. Volat po Wearables.initialize. */
  fun observe() {
    if (observeJobs.isNotEmpty()) return
    // Volání Wearables.* před initialize shodí aplikaci (např. „Propojit v Meta AI“ bez oprávnění Bluetooth).
    if (!WearablesInit.initialized) {
      Log.i(TAG, "brýle: SDK není inicializované, sledování odloženo")
      return
    }
    refreshCaptureMode()
    observeJobs =
        listOf(
            scope.launch {
              Wearables.registrationState.collect { reg ->
                Log.i(TAG, "registrace: $reg")
                registered = reg == RegistrationState.REGISTERED
                _registered.value = registered
                when (reg) {
                  RegistrationState.REGISTERED -> {
                    if (_issue.value == GlassesIssue.NOT_REGISTERED) setIssue(null)
                    if (session == null) {
                      _state.value = GlassesState.CONNECTING
                      // Po registraci se rovnou zkusíme připojit, pokud už oprávnění máme.
                      scope.launch { if (checkPermission()) openSession() }
                    }
                  }
                  RegistrationState.REGISTERING -> _state.value = GlassesState.REGISTERING
                  else ->
                      if (session == null) {
                        _state.value = GlassesState.NOT_REGISTERED
                        setIssue(GlassesIssue.NOT_REGISTERED)
                      }
                }
              }
            },
            scope.launch {
              Wearables.devices.collect { ids ->
                (deviceJobs.keys - ids).forEach { deviceJobs.remove(it)?.cancel() }
                ids.filter { it !in deviceJobs }.forEach { id -> deviceJobs[id] = observeDevice(id) }
              }
            },
        )
  }

  /** Stav konkrétních brýlí: kompatibilita (firmware), spojení, teplota. */
  private fun observeDevice(id: DeviceIdentifier): Job =
      scope.launch {
        val flow = Wearables.devicesMetadata[id] ?: return@launch
        flow.collect { d ->
          Log.i(TAG, "brýle ${d.name}: link=${d.linkState} compat=${d.compatibility} fw=${d.firmwareInfo} " +
              "baterie=${d.batteryLevel} teplo=${d.thermalLevel}")
          when {
            d.compatibility == DeviceCompatibility.DEVICE_UPDATE_REQUIRED ->
                setIssue(GlassesIssue.FIRMWARE_UPDATE_REQUIRED)
            d.thermalLevel in HOT -> setIssue(GlassesIssue.THERMAL)
            else -> {
              if (_issue.value == GlassesIssue.FIRMWARE_UPDATE_REQUIRED || _issue.value == GlassesIssue.THERMAL) {
                setIssue(null)
              }
              // Brýle se znovu spojily s telefonem a session nemáme → zkusit hned.
              if (d.linkState == LinkState.CONNECTED && session == null && registered && permissionGranted) {
                scheduleReconnect(immediate = true)
              }
            }
          }
        }
      }

  /** Otevře Meta AI, kde uživatel aplikaci povolí. Návrat přes schéma druheoci://. */
  fun register(activity: Activity) {
    if (!WearablesInit.ensure(activity)) {
      showError("Nejdřív povolte Bluetooth (zařízení v okolí) v oprávněních aplikace.")
      return
    }
    observe()
    _state.value = GlassesState.REGISTERING
    // Otevírá Meta AI – když není nainstalovaná nebo aktivita končí, nesmí to shodit aplikaci.
    try {
      Wearables.startRegistration(activity)
    } catch (e: Exception) {
      Log.w(TAG, "startRegistration: ${e.javaClass.simpleName}")
      showError("Aplikaci Meta AI se nepodařilo otevřít.")
    }
  }

  /**
   * Registrace spuštěná z aplikace Meta AI (deep link druheoci://). Volat z MainActivity
   * v onCreate i onNewIntent. Vrací true, když intent patřil DAT a byl zpracovaný.
   */
  fun handleIntent(activity: Activity, intent: Intent?): Boolean {
    if (intent == null) return false
    return try {
      Wearables.handleIntent(intent) { request ->
            request.continueRegistration(activity).onFailure { e, _ -> Log.w(TAG, "registrace z Meta AI: $e") }
          }
          .fold(onSuccess = { it }, onFailure = { e, _ -> Log.i(TAG, "handleIntent: $e"); false })
    } catch (e: Exception) {
      // Wearables ještě nemusí být inicializované.
      Log.w(TAG, "handleIntent selhal: ${e.javaClass.simpleName}")
      false
    }
  }

  /**
   * Zkontroluje oprávnění kamery (případně o něj požádá přes Meta AI) a otevře session.
   * requestPermission spouští Wearables.RequestPermissionContract z aktivity.
   */
  suspend fun connect(requestPermission: suspend (Permission) -> PermissionStatus) {
    if (!WearablesInit.initialized) {
      showError("Nejdřív povolte Bluetooth (zařízení v okolí) v oprávněních aplikace.")
      return
    }
    observe()
    if (!checkPermission()) {
      permissionGranted = requestPermission(Permission.CAMERA) == PermissionStatus.Granted
      if (!permissionGranted) {
        _state.value = GlassesState.NO_PERMISSION
        setIssue(GlassesIssue.NO_PERMISSION)
        return
      }
    }
    if (_issue.value == GlassesIssue.NO_PERMISSION) setIssue(null)
    reconnect()
  }

  /** Zahodí mrtvou session a vytvoří novou (bez dotazu na oprávnění – ten dělá [connect]). */
  fun reconnect() {
    if (!WearablesInit.initialized) return
    retryJob?.cancel()
    retryAttempt = 0
    scope.launch {
      if (!checkPermission()) {
        if (registered) {
          _state.value = GlassesState.NO_PERMISSION
          setIssue(GlassesIssue.NO_PERMISSION)
        }
        return@launch
      }
      val s = session
      if (s != null && s.state.value in ALIVE) return@launch
      dropSession()
      openSession()
    }
  }

  /** Volat z MainActivity.onResume – typicky návrat z Meta AI po aktualizaci nebo povolení. */
  fun onAppResumed() {
    if (!registered) return
    val s = session
    if (s == null || s.state.value !in ALIVE || _issue.value != null) reconnect()
  }

  /** Tlačítko „Opravit“ u hlášky: otevře správné místo v Meta AI. */
  fun openFix(activity: Activity, issue: GlassesIssue) {
    if (!WearablesInit.ensure(activity)) return
    try {
      openFixUnsafe(activity, issue)
    } catch (e: Exception) {
      Log.w(TAG, "openFix($issue): ${e.javaClass.simpleName}")
    }
  }

  private fun openFixUnsafe(activity: Activity, issue: GlassesIssue) {
    when (issue) {
      GlassesIssue.APP_UPDATE_REQUIRED,
      GlassesIssue.GLASSES_APP_UNREACHABLE ->
          Wearables.openDATGlassesAppUpdate(activity).onFailure { e, _ -> Log.w(TAG, "openDATGlassesAppUpdate: $e") }
      GlassesIssue.FIRMWARE_UPDATE_REQUIRED ->
          Wearables.openFirmwareUpdate(activity).onFailure { e, _ -> Log.w(TAG, "openFirmwareUpdate: $e") }
      GlassesIssue.NOT_REGISTERED -> register(activity)
      GlassesIssue.NO_PERMISSION,
      GlassesIssue.NOT_CONNECTED,
      GlassesIssue.THERMAL,
      GlassesIssue.BATTERY_LOW -> Unit
    }
  }

  private suspend fun checkPermission(): Boolean {
    if (!WearablesInit.initialized) return false
    permissionGranted =
        try {
          Wearables.checkPermissionStatus(Permission.CAMERA).getOrDefault(PermissionStatus.Denied) ==
              PermissionStatus.Granted
        } catch (e: Exception) {
          false
        }
    return permissionGranted
  }

  /** createSession/start můžou hodit výjimku (brýle odpojené, SDK v nečekaném stavu) – nesmí shodit aplikaci. */
  private fun openSession() {
    try {
      openSessionUnsafe()
    } catch (e: Exception) {
      Log.w(TAG, "openSession: ${e.javaClass.simpleName}")
      session = null
      scheduleReconnect()
    }
  }

  private fun openSessionUnsafe() {
    if (session != null) return
    _state.value = GlassesState.CONNECTING
    Wearables.createSession(AutoDeviceSelector())
        .fold(
            onSuccess = { s ->
              session = s
              sessionJobs =
                  listOf(
                      scope.launch { s.errors.collect { e -> onSessionError(e) } },
                      scope.launch {
                        var previous: DeviceSessionState? = null
                        s.state.collect { st ->
                          Log.i(TAG, "session: $st")
                          when (st) {
                            DeviceSessionState.STARTED -> {
                              _state.value = GlassesState.READY
                              retryAttempt = 0
                              startFailures = 0
                              setIssue(null)
                              _lastError.value = null
                              if (USE_INPUTS && inputs == null) addInputs(s)
                            }
                            DeviceSessionState.PAUSED -> {
                              // Pauza ze strany brýlí = ťuknutí na dotykovou plochu (viz KDoc).
                              if (previous == DeviceSessionState.STARTED) onDeviceTap()
                              s.resume()
                            }
                            DeviceSessionState.STOPPED -> {
                              if (session === s) {
                                session = null
                                camera = null
                                cameraKind = null
                                clearInputs()
                                _state.value = GlassesState.CONNECTING
                                scheduleReconnect()
                              }
                            }
                            else -> Unit
                          }
                          previous = st
                        }
                      },
                  )
              s.start()
            },
            onFailure = { e, _ ->
              onSessionError(e)
              scheduleReconnect()
            },
        )
  }

  private fun onSessionError(e: DeviceSessionError) {
    Log.w(TAG, "session chyba: $e (${e.description})")
    if (e == DeviceSessionError.UNEXPECTED_ERROR || e == DeviceSessionError.DWA_UNAVAILABLE) startFailures++
    val unreachable = startFailures >= UNREACHABLE_AFTER
    val issue =
        if (unreachable) GlassesIssue.GLASSES_APP_UNREACHABLE
        else when (e) {
          DeviceSessionError.DAT_APP_ON_THE_GLASSES_UPDATE_REQUIRED -> GlassesIssue.APP_UPDATE_REQUIRED
          DeviceSessionError.NOT_REGISTERED -> GlassesIssue.NOT_REGISTERED
          DeviceSessionError.THERMAL_CRITICAL,
          DeviceSessionError.THERMAL_EMERGENCY -> GlassesIssue.THERMAL
          DeviceSessionError.BATTERY_CRITICAL,
          DeviceSessionError.PEAK_POWER_SHUTDOWN -> GlassesIssue.BATTERY_LOW
          DeviceSessionError.NO_ELIGIBLE_DEVICE,
          DeviceSessionError.DEVICE_DISCONNECTED,
          DeviceSessionError.SESSION_ENDED_BY_DEVICE,
          DeviceSessionError.DWA_UNAVAILABLE -> GlassesIssue.NOT_CONNECTED
          DeviceSessionError.CAPABILITY_DENIED -> GlassesIssue.NO_PERMISSION
          // Nepodstatné nebo jen varování (DWA_OUT_OF_STU_RANGE je neblokující).
          else -> null
        }
    if (issue != null && (issue != GlassesIssue.GLASSES_APP_UNREACHABLE || _issue.value != issue)) setIssue(issue)
    if (e == DeviceSessionError.INSUFFICIENT_SDK_VERSION) {
      showError("Tato verze aplikace Iris je pro brýle příliš stará. Je potřeba nová verze aplikace.")
    } else if (issue == null && e != DeviceSessionError.DWA_OUT_OF_STU_RANGE) {
      showError("Spojení s brýlemi se nepodařilo. Zkouším to znovu.")
    }
  }

  private fun setIssue(issue: GlassesIssue?) {
    _issue.value = issue
    if (issue != null) {
      if (issue == GlassesIssue.NO_PERMISSION) _state.value = GlassesState.NO_PERMISSION
      showError(messageFor(issue))
    }
  }

  /** Automatické obnovení spojení s backoffem. Problémy, které musí vyřešit člověk, čekají na [onAppResumed]. */
  private fun scheduleReconnect(immediate: Boolean = false) {
    if (_issue.value in NEEDS_USER) return
    if (retryJob?.isActive == true) return
    if (retryAttempt >= RETRY_DELAYS_MS.size) {
      Log.w(TAG, "obnovení spojení vzdáno po ${RETRY_DELAYS_MS.size} pokusech")
      if (_issue.value == null) setIssue(GlassesIssue.NOT_CONNECTED)
      return
    }
    val wait = if (immediate) 0L else RETRY_DELAYS_MS[retryAttempt]
    retryAttempt++
    retryJob =
        scope.launch {
          delay(wait)
          if (!registered || !checkPermission()) return@launch
          if (session != null) return@launch
          Log.i(TAG, "obnovuji spojení s brýlemi (pokus $retryAttempt)")
          openSession()
        }
  }

  private fun dropSession() {
    sessionJobs.forEach { it.cancel() }
    sessionJobs = emptyList()
    stopJob?.cancel()
    camera = null
    cameraKind = null
    session?.let { s -> inputs?.let { runCatching { s.removeInputs() } } }
    clearInputs()
    session?.let { s -> runCatching { if (s.state.value != DeviceSessionState.STOPPED) s.stop() } }
    session = null
  }

  fun disconnect() {
    retryJob?.cancel()
    stopCamera()
    dropSession()
  }

  /**
   * Rozběhne kameru brýlí hned při ťuknutí (souběžně s větou „Poslouchám“), aby capture() nečekal
   * na start streamu (na Pixelu 10 + Ray-Ban Meta to bylo ~7 s). V režimu PHOTO_* místo streamu
   * připraví samostatnou fotku (Photo) – stream a Photo nesmí běžet zároveň.
   */
  fun prewarm() {
    refreshCaptureMode()
    val s = session ?: return
    if (s.state.value != DeviceSessionState.STARTED) return
    stopJob?.cancel()
    val mode = captureMode
    if (mode.isPhoto) {
      if (cameraKind?.isPhoto != true) {
        stopCamera()
        // Přístup k camera.photo ji vytvoří a spustí (DAT Android: implicitně).
        addPhotoCamera(s, mode)?.photo
      }
    } else if (camera == null || cameraKind != mode) {
      stopCamera()
      addCamera(s, mode)
    }
    scheduleStop()
  }

  override suspend fun capture(): Photo? {
    val s = session
    if (s == null) {
      showError(_issue.value?.let { messageFor(it) } ?: "Brýle nejsou připojené.")
      scheduleReconnect(immediate = true)
      return null
    }
    if (s.state.value != DeviceSessionState.STARTED) {
      withTimeoutOrNull(5_000) { s.state.first { it == DeviceSessionState.STARTED } } ?: return null
    }
    stopJob?.cancel()
    val mode = captureMode
    val t0 = System.currentTimeMillis()
    if (mode.isPhoto) {
      val photo = captureStandalone(s, mode)
      if (photo != null) {
        Log.i(TAG, "LATENCE fotka brýlí $mode: ${System.currentTimeMillis() - t0} ms, ${photo.bytes.size / 1024} kB")
        return photo
      }
      Log.i(TAG, "LATENCE fotka brýlí $mode selhala po ${System.currentTimeMillis() - t0} ms → stream $STREAM_FALLBACK")
    }
    val streamMode = if (mode.isPhoto) STREAM_FALLBACK else mode
    val photo = captureFromStream(s, streamMode)
    Log.i(
        TAG,
        "LATENCE fotka brýlí $streamMode${if (mode.isPhoto) " (záloha za $mode)" else ""}: " +
            "${System.currentTimeMillis() - t0} ms${if (photo == null) ", nic" else ", ${photo.bytes.size / 1024} kB"}")
    return photo
  }

  /** Snímek ze streamu (původní ověřená cesta). Stream se po [IDLE_STOP_MS] nečinnosti zastaví. */
  private suspend fun captureFromStream(s: DeviceSession, mode: CaptureMode): Photo? {
    if (camera != null && cameraKind != mode) stopCamera()
    val cam = camera ?: addCamera(s, mode) ?: return null
    val streaming = withTimeoutOrNull(6_000) { cam.stream.state.first { it == StreamState.STREAMING } }
    if (streaming == null) {
      showError("Kamera brýlí se nerozběhla. Zkuste to znovu.")
      stopCamera()
      return null
    }
    var photo: Photo? = null
    // Druhý pokus: přepnutí zvuku / krátká pauza session umí první capturePhoto shodit
    // („Failed to capture photo“). Počkat, až stream zase běží, a zkusit znovu.
    for (attempt in 1..2) {
      if (attempt == 2) {
        withTimeoutOrNull(2_000) { s.state.first { it == DeviceSessionState.STARTED } }
        withTimeoutOrNull(2_000) { cam.stream.state.first { it == StreamState.STREAMING } } ?: break
      }
      cam.stream
          .capturePhoto()
          .onSuccess { data -> photo = withContext(Dispatchers.Default) { toPhoto(data) } }
          .onFailure { e, _ -> Log.w(TAG, "fotka selhala (pokus $attempt): ${e.description}") }
      if (photo != null) break
    }
    if (photo == null) showError("Brýle nepořídily fotku. Zkuste to znovu.")
    scheduleStop()
    return photo
  }

  /**
   * Samostatná fotka (DAT Photo, beta): `camera.photo` → počkat na [PhotoState.STARTED] →
   * `capturePhoto(resolution, PhotoQuality.HIGH)` → data přijdou v `photoStream`. Photo je po stop()
   * konečné, proto se po každé fotce kamera odebere (další fotka = nová kamera). Celé do
   * [PHOTO_TIMEOUT_MS]; při chybě null (volající padá na stream). Chyby jen do logu, ne do UI.
   */
  private suspend fun captureStandalone(s: DeviceSession, mode: CaptureMode): Photo? {
    val t0 = System.currentTimeMillis()
    val resolution = if (mode == CaptureMode.PHOTO_FULL) PhotoResolution.FULL else PhotoResolution.LARGE
    var phase = "kamera"
    val data: PhotoCaptureData? =
        try {
          withTimeoutOrNull(PHOTO_TIMEOUT_MS) {
            // Běžící stream by Photo zablokoval (soupeří o hardware kamery).
            if (cameraKind?.isPhoto != true) stopCamera()
            val cam = camera ?: addPhotoCamera(s, mode) ?: return@withTimeoutOrNull null
            val photo = cam.photo
            phase = "start"
            val st = photo.state.first { it == PhotoState.STARTED || it == PhotoState.STOPPED }
            if (st != PhotoState.STARTED) return@withTimeoutOrNull null
            val tReady = System.currentTimeMillis()
            phase = "snímek"
            val outcome = coroutineScope {
              val done = CompletableDeferred<Any>()
              // UNDISPATCHED: odběr SharedFlow musí začít dřív, než zavoláme capturePhoto().
              val jobs =
                  listOf(
                      launch(start = CoroutineStart.UNDISPATCHED) { photo.photoStream.collect { done.complete(it) } },
                      launch(start = CoroutineStart.UNDISPATCHED) { photo.errors.collect { done.complete(it) } },
                      launch(start = CoroutineStart.UNDISPATCHED) {
                        photo.transferProgressStream.collect { p ->
                          if (p.totalBytes > 0 && p.bytesReceived >= p.totalBytes) phase = "přeneseno ${p.totalBytes / 1024} kB"
                        }
                      },
                  )
              photo.capturePhoto(resolution, PhotoQuality.HIGH)
              val r = done.await()
              jobs.forEach { it.cancel() }
              r
            }
            when (outcome) {
              is PhotoCaptureData -> {
                Log.i(
                    TAG,
                    "LATENCE fotka brýlí $mode: start Photo ${tReady - t0} ms, snímek+přenos " +
                        "${System.currentTimeMillis() - tReady} ms, ${outcome.imageData.size / 1024} kB")
                outcome
              }
              is PhotoError -> {
                Log.w(TAG, "fotka brýlí $mode: chyba $outcome (${outcome.description})")
                null
              }
              else -> null
            }
          }
        } catch (e: Exception) {
          Log.w(TAG, "fotka brýlí $mode: ${e.javaClass.simpleName}")
          null
        }
    if (data == null) Log.w(TAG, "fotka brýlí $mode: nic za ${System.currentTimeMillis() - t0} ms (fáze $phase)")
    // Photo je po použití konečné – uvolnit kameru (další fotka i záloha na stream začnou s novou).
    stopCamera()
    if (data == null || data.imageData.isEmpty()) return null
    return withContext(Dispatchers.Default) { photoFromBytes(data.imageData) }
  }

  /** Kamera jen pro samostatnou fotku: stream se nespouští (soupeří o hardware kamery). */
  private fun addPhotoCamera(s: DeviceSession, mode: CaptureMode): Camera? {
    var result: Camera? = null
    // StreamConfiguration je u addCamera povinná, stream se ale v tomto režimu nespustí.
    s.addCamera(StreamConfiguration(videoQuality = VideoQuality.MEDIUM, frameRate = 15))
        .fold(
            onSuccess = { cam ->
              camera = cam
              cameraKind = mode
              result = cam
              scope.launch { cam.photo.errors.collect { e -> onPhotoError(e) } }
            },
            onFailure = { e, _ -> Log.w(TAG, "addCamera (fotka): $e") },
        )
    return result
  }

  private fun onPhotoError(e: PhotoError) {
    Log.w(TAG, "fotka chyba: $e (${e.description})")
    when (e) {
      PhotoError.PERMISSION_DENIED -> setIssue(GlassesIssue.NO_PERMISSION)
      PhotoError.DEVICE_HEALTH_CRITICAL -> setIssue(GlassesIssue.THERMAL)
      else -> Unit // ostatní řeší záloha na stream
    }
  }

  /** Režim z `adb shell setprop debug.iris.capture …` (prázdné = beze změny). Neblokuje volajícího. */
  private fun refreshCaptureMode() {
    scope.launch(Dispatchers.IO) {
      val value =
          try {
            val p = ProcessBuilder("getprop", CAPTURE_MODE_PROP).redirectErrorStream(true).start()
            val out = p.inputStream.bufferedReader().use { it.readText() }.trim()
            p.waitFor()
            out
          } catch (e: Exception) {
            ""
          }
      if (value.isEmpty()) return@launch
      val mode = CaptureMode.entries.firstOrNull { it.name.equals(value, ignoreCase = true) }
      if (mode == null) {
        Log.w(TAG, "$CAPTURE_MODE_PROP=$value neznám (${CaptureMode.entries.joinToString()})")
      } else if (mode != captureMode) {
        Log.i(TAG, "režim focení brýlí: $captureMode → $mode ($CAPTURE_MODE_PROP)")
        captureMode = mode
      }
    }
  }

  private fun addCamera(s: DeviceSession, mode: CaptureMode): Camera? {
    var result: Camera? = null
    val high = mode == CaptureMode.STREAM_HIGH
    s.addCamera(StreamConfiguration(videoQuality = if (high) VideoQuality.HIGH else VideoQuality.MEDIUM, frameRate = 15))
        .fold(
            onSuccess = { cam ->
              camera = cam
              cameraKind = if (high) CaptureMode.STREAM_HIGH else CaptureMode.STREAM_MEDIUM
              result = cam
              scope.launch {
                var previous: StreamState? = null
                cam.stream.state.collect { st ->
                  if (st == StreamState.PAUSED && previous == StreamState.STREAMING) onDeviceTap()
                  previous = st
                }
              }
              scope.launch { cam.stream.errorStream.collect { e -> onStreamError(e) } }
              cam.stream.start().onFailure { e, _ ->
                Log.w(TAG, "stream start: ${e.description}")
                showError("Kamera brýlí se nerozběhla. Zkuste to znovu.")
              }
            },
            onFailure = { e, _ -> onSessionError(e) },
        )
    return result
  }

  private fun onStreamError(e: StreamError) {
    Log.w(TAG, "stream chyba: $e (${e.description})")
    when (e) {
      StreamError.THERMAL_HOT -> setIssue(GlassesIssue.THERMAL)
      StreamError.BATTERY_LOW,
      StreamError.PEAK_POWER_LIMIT -> setIssue(GlassesIssue.BATTERY_LOW)
      StreamError.HINGE_CLOSED -> showError("Brýle jsou složené nebo sundané. Nasaďte je a zkuste to znovu.")
      StreamError.PERMISSIONS_DENIED -> setIssue(GlassesIssue.NO_PERMISSION)
      else -> Unit // STREAM_ERROR je informativní, CRITICAL řeší capture timeout
    }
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
      runCatching { it.stop() }
      session?.let { s -> runCatching { s.removeCamera() } }
    }
    camera = null
    cameraKind = null
  }

  /**
   * DAT Inputs (beta): dvojí ťuknutí na dotykové ploše chodí jako [InputEvent.Select]. Ostatní
   * události jen logujeme (zjišťujeme, co brýle posílají). Chyba Inputs nesmí shodit jedno ťuknutí
   * (pauza session) – při chybě Inputs odebereme.
   */
  private fun addInputs(s: DeviceSession) {
    s.addInputs(InputsConfiguration(sources = setOf(InputSource.CAPTOUCH), consumeBack = false))
        .fold(
            onSuccess = { inp ->
              inputs = inp
              Log.i(TAG, "inputs: přidáno")
              inputsJobs =
                  listOf(
                      scope.launch { inp.state.collect { Log.i(TAG, "inputs stav: $it") } },
                      scope.launch {
                        inp.errors.collect { e ->
                          if (e != null) Log.w(TAG, "inputs chyba: $e")
                        }
                      },
                      scope.launch {
                        inp.events.collect { ev ->
                          Log.i(TAG, "inputs událost: $ev")
                          if (ev is InputEvent.Select) onDoubleTap()
                        }
                      },
                  )
            },
            onFailure = { e, _ -> Log.w(TAG, "inputs nejdou přidat: $e") },
        )
  }

  private fun clearInputs() {
    inputsJobs.forEach { it.cancel() }
    inputsJobs = emptyList()
    inputs = null
  }

  private fun onDoubleTap() {
    val now = System.currentTimeMillis()
    if (now - lastDoubleTapMs < 1_000) return
    lastDoubleTapMs = now
    Log.i(TAG, "dvojí ťuknutí na brýle (inputs)")
    _doubleTaps.tryEmit(Unit)
  }

  /** Ťuknutí z jiného zdroje (mediální tlačítko brýlí). Stejný debounce jako pauza session. */
  fun externalTap() = onDeviceTap()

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

  /** Samostatná fotka (JPEG/HEIC): otočení z EXIF – QR ho nepotřebuje, OCR faktury ano. */
  private fun photoFromBytes(bytes: ByteArray): Photo {
    val rotation =
        try {
          val exif = ExifInterface(ByteArrayInputStream(bytes))
          when (exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90
            ExifInterface.ORIENTATION_ROTATE_180 -> 180
            ExifInterface.ORIENTATION_ROTATE_270 -> 270
            else -> 0
          }
        } catch (e: Exception) {
          0
        }
    return Photo(bytes, System.currentTimeMillis(), rotation)
  }

  private fun showError(message: String) {
    Log.w(TAG, message)
    _lastError.value = message
  }

  companion object {
    private const val TAG = "Iris"
    private const val IDLE_STOP_MS = 180_000L
    private val RETRY_DELAYS_MS = longArrayOf(2_000, 5_000, 10_000, 10_000, 10_000)
    /**
     * Výchozí režim focení. STREAM_MEDIUM = jediný ověřený na hardwaru (Pixel 10 + Ray-Ban Meta).
     * Dosah QR zvyšuje víceúrovňové čtení v MlKitPaymentQrReader; vyšší rozlišení zapnout po změření
     * na brýlích (`adb shell setprop debug.iris.capture STREAM_HIGH|PHOTO_LARGE|PHOTO_FULL`).
     */
    val DEFAULT_CAPTURE_MODE = CaptureMode.STREAM_MEDIUM
    /** Systémová vlastnost pro přepnutí režimu bez nové instalace (prázdná = beze změny). */
    const val CAPTURE_MODE_PROP = "debug.iris.capture"
    /** Strop na samostatnou fotku (start Photo + snímek + přenos), pak záloha na stream. */
    const val PHOTO_TIMEOUT_MS = 3_000L
    /** Záloha za neúspěšnou samostatnou fotku – ověřená kvalita streamu. */
    val STREAM_FALLBACK = CaptureMode.STREAM_MEDIUM
    /** Vypínač DAT Inputs (beta) – kdyby rozbily jedno ťuknutí. */
    const val USE_INPUTS = true
    private val ALIVE = setOf(DeviceSessionState.IDLE, DeviceSessionState.STARTING, DeviceSessionState.STARTED, DeviceSessionState.PAUSED)
    private val NEEDS_USER =
        setOf(
            GlassesIssue.APP_UPDATE_REQUIRED,
            GlassesIssue.FIRMWARE_UPDATE_REQUIRED,
            GlassesIssue.NOT_REGISTERED,
            GlassesIssue.NO_PERMISSION,
        )
    /** Po kolika neúspěšných startech session po sobě nabídnout [GlassesIssue.GLASSES_APP_UNREACHABLE]. */
    const val UNREACHABLE_AFTER = 3
    private val HOT = setOf(ThermalLevel.CRITICAL, ThermalLevel.EMERGENCY, ThermalLevel.SHUTDOWN)

    /** Srozumitelná česká hláška k problému (pro UI i titulky). */
    fun messageFor(issue: GlassesIssue): String =
        when (issue) {
          GlassesIssue.NOT_REGISTERED -> "Brýle zatím nejsou propojené s aplikací. Klepněte na Propojit v Meta AI."
          GlassesIssue.NO_PERMISSION -> "Aplikace nemá povolený přístup ke kameře brýlí. Klepněte na Povolit kameru."
          GlassesIssue.APP_UPDATE_REQUIRED ->
              "Brýle potřebují aktualizovat aplikaci pro připojení. Klepněte na Aktualizovat – otevře se Meta AI."
          GlassesIssue.GLASSES_APP_UNREACHABLE ->
              "Brýle neodpovídají. Vypněte je a zapněte. Když to nepomůže, klepněte na Aktualizovat – otevře se Meta AI."
          GlassesIssue.FIRMWARE_UPDATE_REQUIRED -> "Brýle potřebují aktualizovat software. Klepněte na Aktualizovat."
          GlassesIssue.NOT_CONNECTED ->
              "Brýle nejsou spojené s telefonem. Zapněte je, nasaďte a zkontrolujte Bluetooth. Zkouším se připojit."
          GlassesIssue.THERMAL -> "Brýle jsou přehřáté. Nechte je chvíli vychladnout."
          GlassesIssue.BATTERY_LOW -> "Brýle mají slabou baterii. Dejte je nabít do pouzdra."
        }
  }
}
