package cz.druheoci.bank

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.telecom.TelecomManager
import android.util.Log
import androidx.core.content.ContextCompat
import cz.druheoci.core.Actions
import cz.druheoci.core.Iban
import cz.druheoci.core.PaymentRequest
import cz.druheoci.core.ReportedAccounts
import cz.druheoci.core.fake.DemoData
import java.util.Collections
import kotlinx.coroutines.delay

/**
 * Seznam nahlášených účtů: demo data + účty nahlášené za běhu (tlačítko „Nahlásit podvod“).
 * V produkci by to byl sdílený seznam banky. Drží se jen v paměti.
 */
class RuntimeReportedAccounts : ReportedAccounts {
  private val reported = Collections.synchronizedSet(DemoData.reported.map(Iban::normalize).toMutableSet())

  fun add(iban: String) {
    reported += Iban.normalize(iban)
  }

  override suspend fun isReported(iban: String): Boolean = Iban.normalize(iban) in reported

  fun reset() {
    synchronized(reported) {
      reported.clear()
      reported += DemoData.reported.map(Iban::normalize)
    }
  }
}

/**
 * Akce po varování Strážce.
 * - Zavolat blízké: když je v nastavení číslo a oprávnění CALL_PHONE, hovor se opravdu vytočí
 *   (TelecomManager.placeCall – funguje i se zhasnutou obrazovkou, nejde přes spuštění aktivity).
 *   Bez oprávnění se jen otevře vytáčení (ACTION_DIAL). Bez čísla jen ukázka (stav „Volám Lence…“ v UI).
 * - Nahlásit podvod: účet se přidá do [reported], příště ho Strážce zastaví hned.
 */
class AppActions(
    private val context: Context,
    private val reported: RuntimeReportedAccounts,
    private val contactPhone: () -> String?,
) : Actions {
  override suspend fun callTrustedContact() {
    val phone = contactPhone()?.takeIf { it.isNotBlank() }
    if (phone != null) {
      val uri = Uri.fromParts("tel", phone.filter { it.isDigit() || it == '+' }, null)
      val canCall =
          ContextCompat.checkSelfPermission(context, Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED
      val called =
          canCall &&
              runCatching {
                    context.getSystemService(TelecomManager::class.java).placeCall(uri, Bundle())
                    Log.i(TAG, "Volám blízké osobě")
                  }
                  .onFailure { Log.w(TAG, "Hovor nejde vytočit (${it.javaClass.simpleName})") }
                  .isSuccess
      if (!called) {
        val intent = Intent(Intent.ACTION_DIAL, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }.onFailure { Log.w(TAG, "Vytáčení nejde otevřít", it) }
      }
    }
    delay(SIMULATED_CALL_MS)
  }

  override suspend fun reportFraud(request: PaymentRequest) {
    reported.add(request.iban)
    Log.i(TAG, "Nahlášen účet končící ${Iban.last4(request.iban)}")
  }

  companion object {
    private const val TAG = "Iris"
    private const val SIMULATED_CALL_MS = 3_000L
  }
}
