package cz.druheoci.bank

import android.content.Context
import cz.druheoci.core.AccountData
import cz.druheoci.core.AccountTransaction
import cz.druheoci.core.Balance
import cz.druheoci.core.Iban
import cz.druheoci.core.PaymentRequest
import java.time.LocalDate

/**
 * Platby provedené v aplikaci, uložené v telefonu. Sandbox ČS i demo data jsou statická, takže bez
 * tohohle by se zaplacená částka nikdy neodečetla ze zůstatku ani neobjevila ve výdajích.
 * Ukládá se jen datum, částka a jméno/poslední 4 číslice účtu (žádný celý IBAN).
 */
class LocalLedger(context: Context) {
  private val prefs = context.getSharedPreferences("ledger", Context.MODE_PRIVATE)

  @Synchronized
  fun record(request: PaymentRequest, date: LocalDate = LocalDate.now()) {
    val amount = request.amountMinor ?: return
    val who = (request.recipientName ?: "účet končící ${Iban.last4(request.iban)}").replace("|", " ").replace("\n", " ")
    val line = "${date.toEpochDay()}|$amount|$who"
    val all = prefs.getString(KEY, "").orEmpty()
    prefs.edit().putString(KEY, if (all.isEmpty()) line else "$all\n$line").apply()
  }

  @Synchronized
  fun all(): List<AccountTransaction> =
      prefs.getString(KEY, "").orEmpty().lines().filter { it.isNotBlank() }.mapNotNull { l ->
        val p = l.split("|", limit = 3)
        if (p.size < 3) null
        else
            runCatching { AccountTransaction(LocalDate.ofEpochDay(p[0].toLong()), -p[1].toLong(), p[2], null) }.getOrNull()
      }

  fun clear() = prefs.edit().remove(KEY).apply()

  /** Data účtu = základ (sandbox / demo) + platby provedené v aplikaci. */
  fun overlay(base: () -> AccountData): AccountData =
      object : AccountData {
        override val sourceLabel: String
          get() = base().sourceLabel

        override suspend fun balance(): Balance {
          val b = base().balance()
          return b.copy(availableMinor = b.availableMinor + all().sumOf { it.amountMinor })
        }

        override suspend fun transactions(from: LocalDate, to: LocalDate): List<AccountTransaction> =
            (base().transactions(from, to) + all().filter { !it.date.isBefore(from) && !it.date.isAfter(to) })
                .sortedByDescending { it.date }
      }

  companion object {
    private const val KEY = "payments"
  }
}
