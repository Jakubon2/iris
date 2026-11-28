package cz.druheoci.camera

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.util.Log
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.SurfaceOrientedMeteringPointFactory
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import com.google.mlkit.vision.barcode.BarcodeScanner
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import cz.druheoci.camera.PhoneCameraPolicy.Status
import cz.druheoci.camera.PhoneCameraPolicy.Unavailable
import cz.druheoci.core.GlassesState
import cz.druheoci.core.Photo
import cz.druheoci.core.PhotoSource
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Zadní kamera telefonu přes CameraX – kamera se při každé fotce opravdu zapne a uživatel vidí náhled
 * ([active] → `PhoneCameraOverlay`). Postup: Preview + ImageCapture + ImageAnalysis (hledá QR kód) →
 * zaostření na střed → fotka hned, když náhled uvidí QR kód, nebo po klepnutí na Vyfotit ([shootNow]),
 * nejpozději po [scanMs] → kamera se vypne a náhled ještě chvíli ukazuje „Mám to.“.
 *
 * Dřív se ImageCapture navázal bez náhledu a fotil hned po startu kamery: nezaostřená, tmavá fotka
 * (expozice ještě nedoběhla), na obrazovce nic, a jedna chyba nechala zdroj trvale v ERROR (tok pak hlásil
 * „Brýle nejsou připojené“). Teď zdroj zůstává READY a každá fotka je nový pokus.
 *
 * Slouží jako režim „Kamera telefonu“ a jako záloha, když brýle nevyfotí. Kamera jde jen s aktivitou
 * na obrazovce – jinak [onUnavailable] (řekne českou větu) a null.
 */
class PhoneCameraPhotoSource(
    private val context: Context,
    private val lifecycleOwner: () -> LifecycleOwner?,
    private val onUnavailable: (Unavailable) -> Unit = {},
) : PhotoSource {
  private val _state = MutableStateFlow(GlassesState.READY)
  override val state: StateFlow<GlassesState> = _state.asStateFlow()

  private val _active = MutableStateFlow(false)
  /** true = kamera je právě zapnutá a má se ukázat náhled přes celou obrazovku. */
  val active: StateFlow<Boolean> = _active.asStateFlow()

  private val _status = MutableStateFlow(Status.OPENING)
  val status: StateFlow<Status> = _status.asStateFlow()

  private val _permissionRequests = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
  /** Aktivita má požádat o oprávnění CAMERA (s vysvětlením). */
  val permissionRequests: SharedFlow<Unit> = _permissionRequests.asSharedFlow()

  /**
   * Jak dlouho čekat, až náhled uvidí QR kód ([PhoneCameraPolicy.scanMs]). Nastavuje ViewModel podle režimu:
   * Kamera telefonu = dost času na zamíření, záloha za brýle = krátce.
   */
  @Volatile var scanMs: Long = PhoneCameraPolicy.FOCUS_MS

  /** Tlačítko Vyfotit v náhledu (dopis, faktura bez QR kódu). null = kamera právě nečeká na fotku. */
  @Volatile private var shootNowSignal: CompletableDeferred<Unit>? = null

  /** Vyfotit hned (tlačítko Vyfotit v náhledu). */
  fun shootNow() {
    shootNowSignal?.complete(Unit)
  }

  // Po fotce náhled chvíli drží „Mám to.“ (DONE_HOLD_MS); další pokus to zruší a navazuje bez probliknutí.
  private val uiScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
  private var holdJob: Job? = null

  private var surfaceProvider: Preview.SurfaceProvider? = null
  private var preview: Preview? = null

  // Jedna fotka naráz: zrušená fotka (ťuknutí = stop) musí kameru vypnout dřív, než nová zapne svou –
  // jinak by její finally (unbindAll, active = false) zhasla kameru i náhled nové fotky.
  private val captureLock = Mutex()

  private val scanner: BarcodeScanner by lazy {
    BarcodeScanning.getClient(BarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_QR_CODE).build())
  }

  /** Načíst CameraX dopředu (první start je jinak o ~0,5 s pomalejší). Nic nezapíná. */
  fun prewarm() {
    if (!hasPermission()) return
    runCatching { ProcessCameraProvider.getInstance(context) }
  }

  fun hasPermission(): Boolean =
      ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

  /** Náhled z UI (PreviewView). Volat na hlavním vlákně; null = náhled zmizel. */
  fun attachPreview(provider: Preview.SurfaceProvider?) {
    surfaceProvider = provider
    preview?.let { p -> runCatching { p.setSurfaceProvider(provider) } }
  }

  override suspend fun capture(): Photo? {
    val owner = withContext(Dispatchers.Main) { lifecycleOwner() }
    val inForeground =
        withContext(Dispatchers.Main) { owner?.lifecycle?.currentState?.isAtLeast(Lifecycle.State.STARTED) == true }
    PhoneCameraPolicy.unavailable(hasPermission(), inForeground)?.let { reason ->
      Log.i(TAG, "Kamera telefonu nefotí: $reason")
      if (reason == Unavailable.NO_PERMISSION && inForeground) _permissionRequests.tryEmit(Unit)
      onUnavailable(reason)
      return null
    }
    return captureLock.withLock { withContext(Dispatchers.Main) {
      val started = System.currentTimeMillis()
      holdJob?.cancel()
      holdJob = null
      _status.value = Status.OPENING
      _active.value = true
      var photo: Photo? = null
      val analysisExecutor = Executors.newSingleThreadExecutor()
      var provider: ProcessCameraProvider? = null
      try {
        provider = providerFuture()
        photo = shoot(provider, owner!!, analysisExecutor)
        if (photo == null) onUnavailable(Unavailable.FAILED)
        Log.i(TAG, "LATENCE fotka telefonem: ${System.currentTimeMillis() - started} ms (${if (photo != null) "ok" else "bez fotky"})")
        photo
      } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
      } catch (e: Exception) {
        Log.w(TAG, "Kamera telefonu: ${e.javaClass.simpleName}")
        onUnavailable(Unavailable.FAILED)
        null
      } finally {
        // Kamera se po každé fotce vypne (i při zrušení ťuknutím).
        runCatching { provider?.unbindAll() }
        preview = null
        shootNowSignal = null
        analysisExecutor.shutdown()
        if (photo != null) {
          // Potvrzení místo okamžitého skoku na Domů: „Mám to. Čtu…“ ještě chvíli nad náhledem.
          _status.value = Status.DONE
          holdJob =
              uiScope.launch {
                delay(PhoneCameraPolicy.DONE_HOLD_MS)
                _active.value = false
              }
        } else {
          _active.value = false
        }
      }
    } }
  }

  /** Na hlavním vlákně: navázat kameru, zaostřit, počkat na QR nebo [PhoneCameraPolicy.FOCUS_MS], vyfotit. */
  private suspend fun shoot(provider: ProcessCameraProvider, owner: LifecycleOwner, executor: ExecutorService): Photo? {
    val firstFrame = CompletableDeferred<Unit>()
    val qrSeen = CompletableDeferred<Unit>()
    val p = Preview.Builder().build()
    surfaceProvider?.let { p.setSurfaceProvider(it) }
    preview = p
    val ic =
        ImageCapture.Builder()
            .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
            .setJpegQuality(92)
            .build()
    val analysis =
        ImageAnalysis.Builder().setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build().also {
          it.setAnalyzer(executor, qrAnalyzer(firstFrame, qrSeen))
        }
    provider.unbindAll()
    val camera =
        try {
          provider.bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, p, ic, analysis)
        } catch (e: Exception) {
          // Některé telefony neunesou tři use case najednou – bez hledání QR v náhledu.
          Log.i(TAG, "Kamera telefonu bez analýzy: ${e.javaClass.simpleName}")
          provider.unbindAll()
          try {
            provider.bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, p, ic).also { firstFrame.complete(Unit) }
          } catch (e2: Exception) {
            Log.w(TAG, "Kameru telefonu nelze spustit: ${e2.javaClass.simpleName}")
            return null
          }
        }
    if (firstFrame.isCompleted) delay(PhoneCameraPolicy.NO_ANALYSIS_WARMUP_MS)
    else withTimeoutOrNull(PhoneCameraPolicy.FIRST_FRAME_MS) { firstFrame.await() }
    _status.value = Status.FOCUSING
    runCatching {
      val center = SurfaceOrientedMeteringPointFactory(1f, 1f).createPoint(0.5f, 0.5f)
      camera.cameraControl.startFocusAndMetering(FocusMeteringAction.Builder(center).build())
    }
    // Fotí se, až náhled uvidí QR kód, nebo když uživatel klepne na Vyfotit – ne natvrdo po zaostření.
    // Bez QR kódu do [scanMs] (dopis) se vyfotí i tak. Po [PhoneCameraPolicy.HINT_MS] klidná rada.
    val manual = CompletableDeferred<Unit>().also { shootNowSignal = it }
    val go = CompletableDeferred<Boolean>() // true = QR kód v náhledu
    qrSeen.invokeOnCompletion { go.complete(true) }
    manual.invokeOnCompletion { go.complete(false) }
    val scan = scanMs
    val sawQr =
        coroutineScope {
          val hint =
              if (scan > PhoneCameraPolicy.HINT_MS)
                  launch {
                    delay(PhoneCameraPolicy.HINT_MS)
                    if (!go.isCompleted) _status.value = Status.HINT
                  }
              else null
          val r = withTimeoutOrNull(scan) { go.await() } == true
          hint?.cancel()
          r
        }
    shootNowSignal = null
    _status.value = if (sawQr) Status.QR_SEEN else Status.SHOOTING
    return takePicture(ic)
  }

  /**
   * Hledá QR kód v náhledu, aby se fotilo hned, jak je kód vidět. Každý snímek se musí zavřít.
   * Falešné „Mám to“ (podlaha, látka): ML Kit občas ohlásí kód bez obsahu – fotí se, až je
   * stejný neprázdný kód vidět [PhoneCameraPolicy.QR_STABLE_FRAMES]× za sebou.
   */
  @SuppressLint("UnsafeOptInUsageError")
  private fun qrAnalyzer(firstFrame: CompletableDeferred<Unit>, qrSeen: CompletableDeferred<Unit>): ImageAnalysis.Analyzer {
    val busy = AtomicBoolean(false)
    var lastValue: String? = null
    var streak = 0
    return ImageAnalysis.Analyzer { proxy ->
      firstFrame.complete(Unit)
      val media = proxy.image
      if (media == null || qrSeen.isCompleted || !busy.compareAndSet(false, true)) {
        proxy.close()
        return@Analyzer
      }
      try {
        scanner
            .process(InputImage.fromMediaImage(media, proxy.imageInfo.rotationDegrees))
            .addOnSuccessListener { codes ->
              val value = codes.firstNotNullOfOrNull { c -> c.rawValue?.takeIf { it.isNotBlank() } }
              streak = if (value != null && value == lastValue) streak + 1 else if (value != null) 1 else 0
              lastValue = value
              if (PhoneCameraPolicy.qrConfirmed(streak)) qrSeen.complete(Unit)
            }
            .addOnCompleteListener {
              proxy.close()
              busy.set(false)
            }
      } catch (e: Exception) {
        proxy.close()
        busy.set(false)
      }
    }
  }

  private suspend fun takePicture(capture: ImageCapture): Photo? = suspendCancellableCoroutine { cont ->
    try {
      capture.takePicture(
          ContextCompat.getMainExecutor(context),
          object : ImageCapture.OnImageCapturedCallback() {
            override fun onCaptureSuccess(image: ImageProxy) {
              // Výjimka v callbacku by běžela na hlavním vlákně mimo korutinu = pád aplikace.
              val p =
                  try {
                    toPhoto(image)
                  } catch (e: Exception) {
                    Log.w(TAG, "Fotku telefonem nelze přečíst: ${e.javaClass.simpleName}")
                    null
                  } finally {
                    image.close()
                  }
              if (cont.isActive) cont.resume(p)
            }

            override fun onError(exception: ImageCaptureException) {
              Log.w(TAG, "Fotka telefonem selhala: ${exception.imageCaptureError}")
              if (cont.isActive) cont.resume(null)
            }
          })
    } catch (e: Exception) {
      Log.w(TAG, "takePicture: ${e.javaClass.simpleName}")
      if (cont.isActive) cont.resume(null)
    }
  }

  private suspend fun providerFuture(): ProcessCameraProvider = suspendCancellableCoroutine { cont ->
    val f = ProcessCameraProvider.getInstance(context)
    // f.get() hodí ExecutionException, když CameraX nejde inicializovat – v listeneru by to byl pád.
    f.addListener(
        {
          runCatching { f.get() }
              .onSuccess { if (cont.isActive) cont.resume(it) }
              .onFailure { if (cont.isActive) cont.resumeWith(Result.failure(it)) }
        },
        ContextCompat.getMainExecutor(context))
  }

  private fun toPhoto(image: ImageProxy): Photo {
    val buffer = image.planes[0].buffer
    val bytes = ByteArray(buffer.remaining()).also { buffer.get(it) }
    return Photo(bytes, System.currentTimeMillis(), image.imageInfo.rotationDegrees)
  }

  companion object {
    private const val TAG = "Iris"
  }
}
