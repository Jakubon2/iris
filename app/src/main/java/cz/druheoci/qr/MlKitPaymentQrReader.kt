package cz.druheoci.qr

import android.graphics.BitmapFactory
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import cz.druheoci.core.PaymentQrReader
import cz.druheoci.core.Photo
import cz.druheoci.core.QrResult
import cz.druheoci.core.SpaydParser
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

/** ML Kit (bundled, offline) najde QR kódy na fotce; první platební (SPD*) vyhrává. */
class MlKitPaymentQrReader : PaymentQrReader {
  private val scanner =
      BarcodeScanning.getClient(BarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_QR_CODE).build())

  override suspend fun read(photo: Photo): QrResult {
    val bitmap =
        withContext(Dispatchers.Default) { BitmapFactory.decodeByteArray(photo.bytes, 0, photo.bytes.size) }
            ?: return QrResult.NoQr
    val image = InputImage.fromBitmap(bitmap, photo.rotationDegrees)
    val codes: List<Barcode> = suspendCancellableCoroutine { cont ->
      scanner
          .process(image)
          .addOnSuccessListener { cont.resume(it) }
          .addOnFailureListener { cont.resumeWithException(it) }
    }
    val values = codes.mapNotNull { it.rawValue }
    if (values.isEmpty()) return QrResult.NoQr
    val results = values.map { SpaydParser.parse(it) }
    return results.firstOrNull { it is QrResult.Found }
        ?: results.firstOrNull { it is QrResult.Invalid }
        ?: results.first()
  }
}
