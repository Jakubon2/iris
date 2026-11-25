package cz.druheoci.bank

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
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
 * - Zavolat blízké: v demu se nevolá doopravdy (stav „Volám Lence…“ vykreslí UI podle FlowState).
 *   Pokud je v nastavení vyplněné číslo, otevře se jen vytáčení (ACTION_DIAL), nic se nevytočí samo.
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
      val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$phone")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      runCatching { context.startActivity(intent) }.onFailure { Log.w(TAG, "Vytáčení nejde otevřít", it) }
    }
    delay(SIMULATED_CALL_MS)
  }

  override suspend fun reportFraud(request: PaymentRequest) {
    reported.add(request.iban)
    Log.i(TAG, "Nahlášen účet končící ${Iban.last4(request.iban)}")
  }

  companion object {
    private const val TAG = "DruheOci"
    private const val SIMULATED_CALL_MS = 3_000L
  }
}
