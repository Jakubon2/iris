package cz.druheoci.qr

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Log
import com.google.android.gms.tasks.Task
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import cz.druheoci.core.InvoiceTextParser
import cz.druheoci.core.PaymentQrReader
import cz.druheoci.core.Photo
import cz.druheoci.core.QrResult
import cz.druheoci.core.SpaydParser
import cz.druheoci.core.TextReader
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

/**
 * Čtení platby z fotky, vše offline (bundled ML Kit):
 * 1. QR kódy – první platební (SPD*) vyhrává.
 * 2. Když QR není: rozpoznání textu (latinka) → [InvoiceTextParser] (číslo účtu / IBAN, částka, VS).
 *    Výsledek má source = INVOICE_TEXT a UI ho označí „Přečteno z textu faktury – zkontrolujte“.
 */
class MlKitPaymentQrReader(private val readInvoiceText: Boolean = true) : PaymentQrReader, TextReader {
  /** OCR text poslední fotky – read() a text() nad stejnou fotkou nerozpoznávají dvakrát. */
  @Volatile private var lastText: Pair<Photo, String>? = null
  private val scanner =
      BarcodeScanning.getClient(BarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_QR_CODE).build())
  private val textRecognizer by lazy { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }

  override suspend fun read(photo: Photo): QrResult {
    val t0 = System.currentTimeMillis()
    val bitmap: Bitmap =
        withContext(Dispatchers.Default) { BitmapFactory.decodeByteArray(photo.bytes, 0, photo.bytes.size) }
            ?: return QrResult.NoQr
    val image = InputImage.fromBitmap(bitmap, photo.rotationDegrees)

    val values = scanner.process(image).await().mapNotNull { it.rawValue }
    Log.i(TAG, "LATENCE čtení QR: ${System.currentTimeMillis() - t0} ms (${values.size} kódů)")
    if (values.isNotEmpty()) {
      val results = values.map { SpaydParser.parse(it) }
      return results.firstOrNull { it is QrResult.Found }
          ?: results.firstOrNull { it is QrResult.Invalid }
          ?: results.first()
    }
    if (!readInvoiceText) return QrResult.NoQr

    val t1 = System.currentTimeMillis()
    val text = textRecognizer.process(image).await().text
    lastText = photo to text
    val request = withContext(Dispatchers.Default) { InvoiceTextParser.parse(text) }
    Log.i(TAG, "LATENCE čtení textu faktury: ${System.currentTimeMillis() - t1} ms (${if (request != null) "nalezeno" else "nic"})")
    return if (request != null) QrResult.Found(request) else QrResult.NoQr
  }

  /** Text na fotce (dopisy, cenovky). */
  override suspend fun text(photo: Photo): String? {
    lastText?.let { (p, t) -> if (p === photo) return t }
    val bitmap =
        withContext(Dispatchers.Default) { BitmapFactory.decodeByteArray(photo.bytes, 0, photo.bytes.size) } ?: return null
    val t0 = System.currentTimeMillis()
    val text = textRecognizer.process(InputImage.fromBitmap(bitmap, photo.rotationDegrees)).await().text
    Log.i(TAG, "LATENCE OCR textu: ${System.currentTimeMillis() - t0} ms (${text.length} znaků)")
    lastText = photo to text
    return text
  }

  private suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { cont ->
    addOnSuccessListener { cont.resume(it) }
    addOnFailureListener { cont.resumeWithException(it) }
  }

  companion object {
    private const val TAG = "DruheOci"
  }
}
