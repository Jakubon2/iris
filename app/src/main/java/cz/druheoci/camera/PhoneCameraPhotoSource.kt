package cz.druheoci.camera

import android.content.Context
import android.util.Log
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import cz.druheoci.core.GlassesState
import cz.druheoci.core.Photo
import cz.druheoci.core.PhotoSource
import kotlin.coroutines.resume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

/**
 * Zadní kamera telefonu přes CameraX ImageCapture (bez náhledu). Fotka na pokyn, JPEG + rotace.
 * Slouží jako režim „Kamera telefonu“ (ukázka „zítra v Georgi“) a jako záloha, když brýle nejsou připojené.
 * Kamera se naváže na životní cyklus aktivity při první fotce; s koncem aktivity se uvolní sama.
 */
class PhoneCameraPhotoSource(
    private val context: Context,
    private val lifecycleOwner: () -> LifecycleOwner?,
) : PhotoSource {
  private val _state = MutableStateFlow(GlassesState.READY)
  override val state: StateFlow<GlassesState> = _state.asStateFlow()

  private var imageCapture: ImageCapture? = null
  private var boundTo: LifecycleOwner? = null

  override suspend fun capture(): Photo? =
      withContext(Dispatchers.Main) {
        val capture = bind() ?: return@withContext null
        val started = System.currentTimeMillis()
        val photo = suspendCancellableCoroutine { cont ->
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
                        Log.w(TAG, "Fotku telefonem nelze přečíst", e)
                        null
                      } finally {
                        image.close()
                      }
                  if (cont.isActive) cont.resume(p)
                }

                override fun onError(exception: ImageCaptureException) {
                  Log.w(TAG, "Fotka telefonem selhala", exception)
                  if (cont.isActive) cont.resume(null)
                }
              })
          } catch (e: Exception) {
            Log.w(TAG, "takePicture: ${e.javaClass.simpleName}")
            if (cont.isActive) cont.resume(null)
          }
        }
        Log.i(TAG, "LATENCE fotka telefonem: ${System.currentTimeMillis() - started} ms")
        photo
      }

  private suspend fun bind(): ImageCapture? {
    val owner = lifecycleOwner() ?: return null.also { _state.value = GlassesState.ERROR }
    // Aktivita na pozadí (služba, zamčený telefon): CameraX by kameru neotevřel a fotka by visela
    // až do timeoutu. Rovnou null → tok to ohlásí.
    if (!owner.lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)) {
      Log.i(TAG, "Kamera telefonu: aplikace není na obrazovce")
      return null
    }
    imageCapture?.let { if (boundTo === owner) return it }
    val provider = providerFuture()
    val ic =
        ImageCapture.Builder()
            .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
            .setJpegQuality(92)
            .build()
    return try {
      provider.unbindAll()
      provider.bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, ic)
      imageCapture = ic
      boundTo = owner
      _state.value = GlassesState.READY
      ic
    } catch (e: Exception) {
      Log.w(TAG, "Kameru telefonu nelze spustit", e)
      _state.value = GlassesState.ERROR
      null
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
    private const val TAG = "DruheOci"
  }
}
