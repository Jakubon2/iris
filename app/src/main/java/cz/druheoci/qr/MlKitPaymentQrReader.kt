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
 * 1. QR kódy – první platební (SPD*) vyhrává. Když celý snímek žádný QR nedá (kód je z dálky malý),
 *    zkusí se zvětšené výřezy podle [QrCrops] (střed, mřížka) s časovým rozpočtem [CROP_BUDGET_MS].
 * 2. Když QR není: rozpoznání textu (latinka) → [InvoiceTextParser] (číslo účtu / IBAN, částka, VS).
 *    Výsledek má source = INVOICE_TEXT a UI ho označí „Přečteno z textu faktury – zkontrolujte“.
 */
class MlKitPaymentQrReader(
    private val readInvoiceText: Boolean = true,
    /** Víceúrovňové čtení QR (výřezy), když celý snímek nic nedá. Vypínač pro případ potíží. */
    private val multiScale: Boolean = MULTI_SCALE,
) : PaymentQrReader, TextReader {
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
    Log.i(TAG, "LATENCE čtení QR: ${System.currentTimeMillis() - t0} ms (${values.size} kódů, ${bitmap.width}×${bitmap.height})")
    if (values.isNotEmpty()) {
      val results = values.map { SpaydParser.parse(it) }
      return results.firstOrNull { it is QrResult.Found }
          ?: results.firstOrNull { it is QrResult.Invalid }
          ?: results.first()
    }
    // QR v celém snímku nenalezen – z dálky je moc malý. Zkusit zvětšené výřezy (viz QrCrops).
    if (multiScale) readCrops(bitmap, photo.rotationDegrees)?.let { return it }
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

  /**
   * Víceúrovňové čtení: výřezy z [QrCrops.plan] převedené na jas, zvětšené/doostřené ([QrImageOps])
   * a předané ML Kitu jako NV21. Končí u prvního platebního QR nebo po [CROP_BUDGET_MS].
   * Nepovinné vylepšení – jakákoli chyba (i nedostatek paměti) = null a čtení pokračuje dál (OCR).
   */
  private suspend fun readCrops(bitmap: Bitmap, rotation: Int): QrResult? {
    val t0 = System.currentTimeMillis()
    val plan = QrCrops.plan(bitmap.width, bitmap.height)
    var tried = 0
    var other: QrResult? = null
    try {
      for (c in plan) {
        if (System.currentTimeMillis() - t0 > CROP_BUDGET_MS) break
        tried++
        val luma =
            withContext(Dispatchers.Default) {
              val region = IntArray(c.width * c.height)
              bitmap.getPixels(region, 0, c.width, c.left, c.top, c.width, c.height)
              QrImageOps.crop(QrImageOps.luma(region, c.width, c.height), c.copy(left = 0, top = 0))
            }
        val input =
            InputImage.fromByteArray(QrImageOps.toNv21(luma), luma.width, luma.height, rotation, InputImage.IMAGE_FORMAT_NV21)
        val results = scanner.process(input).await().mapNotNull { it.rawValue }.map { SpaydParser.parse(it) }
        val found = results.firstOrNull { it is QrResult.Found }
        if (found != null) {
          Log.i(TAG, "LATENCE QR výřezy: ${System.currentTimeMillis() - t0} ms, nalezeno ve výřezu „${c.label}“ " +
              "(pokus $tried/${plan.size}, ${luma.width}×${luma.height})")
          return found
        }
        if (other == null) other = results.firstOrNull { it is QrResult.Invalid } ?: results.firstOrNull()
      }
    } catch (e: Exception) {
      Log.w(TAG, "QR výřezy selhaly: ${e.javaClass.simpleName}")
    } catch (e: OutOfMemoryError) {
      Log.w(TAG, "QR výřezy: málo paměti")
    }
    Log.i(TAG, "LATENCE QR výřezy: ${System.currentTimeMillis() - t0} ms, nic (${tried}/${plan.size} pokusů)")
    // Jiný než platební QR (nebo vadné SPD) ve výřezu – stejně jako u celého snímku ho vrátit, bez OCR.
    return other
  }

  private suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { cont ->
    addOnSuccessListener { cont.resume(it) }
    addOnFailureListener { cont.resumeWithException(it) }
  }

  companion object {
    private const val TAG = "Iris"
    /** Výchozí stav víceúrovňového čtení QR. */
    const val MULTI_SCALE = true
    /** Časový rozpočet výřezů (Pixel: ML Kit ~30–60 ms na výřez ~1400 px). */
    const val CROP_BUDGET_MS = 600L
  }
}
