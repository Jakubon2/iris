package cz.druheoci.core

import java.time.LocalDate
import java.time.YearMonth

/**
 * Strážce: posoudí platbu podle historie klienta a seznamu nahlášených účtů.
 * Říká jen fakta, která banka zná. Nikdy netvrdí, komu účet patří.
 *
 * Priorita: REPORTED > NAME_MISMATCH (jen bez historie) > DUPLICATE > UNUSUAL_AMOUNT (> 3× medián) > NEW_RECIPIENT (žádná historie)
 * > KNOWN.
 *
 * NAME_MISMATCH (kontrakt v2): jméno z QR nesedí se jménem majitele účtu v [payees]. Registr nesmí shodit
 * platbu – chyba nebo timeout = [NameMatch.UNAVAILABLE].
 *
 * DUPLICATE: stejný účet + stejná částka + stejný VS. Se shodným VS hlídáme 45 dní,
 * když VS chybí na obou stranách jen 7 dní (aby pravidelná měsíční platba bez VS nebyla „dvojí“).
 */
class Guardian(
    private val history: PaymentHistory,
    private val reported: ReportedAccounts,
    private val today: () -> LocalDate = { LocalDate.now() },
    /** Veřejný registr transparentních účtů (volitelný). Úroveň rizika nemění, jen doplní ověřené jméno. */
    private val verified: VerifiedAccounts? = null,
    /** Registr jmen majitelů účtů (kontrakt v2, volitelný). */
    private val payees: PayeeRegistry? = null,
) {
  suspend fun assess(req: PaymentRequest): RiskAssessment {
    val iban = Iban.normalize(req.iban)
    val past = history.paymentsTo(iban).sortedBy { it.date }
    val last = past.lastOrNull()
    val typical = median(past.map { it.amountMinor })
    val monthly = isMonthly(past)
    val duplicate = findDuplicate(req, past)

    val isReported = reported.isReported(iban)
    val nameCheck = if (isReported) null else checkName(req, iban)

    val level =
        when {
          isReported -> RiskLevel.REPORTED
          // Nesedící jméno zastaví jen příjemce BEZ historie. Účtu, kterému klient už platil, věříme víc
          // (historie je fakt, registr se může mýlit – OSVČ, změna názvu); Iris jen varuje (viz Phrases.question).
          nameCheck?.result == NameMatch.NO_MATCH && past.isEmpty() -> RiskLevel.NAME_MISMATCH
          duplicate != null -> RiskLevel.DUPLICATE
          past.isEmpty() -> RiskLevel.NEW_RECIPIENT
          req.amountMinor != null && typical != null && typical > 0 &&
              req.amountMinor > UNUSUAL_FACTOR * typical -> RiskLevel.UNUSUAL_AMOUNT
          else -> RiskLevel.KNOWN
        }
    val verifiedAccount =
        try {
          verified?.lookup(iban)
        } catch (e: kotlinx.coroutines.CancellationException) {
          throw e
        } catch (e: Exception) {
          null
        }
    return RiskAssessment(level, last, typical, monthly, duplicate, verifiedAccount, nameCheck)
  }

  /** null = neověřovalo se (registr chybí nebo QR jméno neuvádí). */
  private suspend fun checkName(req: PaymentRequest, iban: String): NameCheck? {
    val registry = payees ?: return null
    if (req.recipientName.isNullOrBlank()) return null
    val holder =
        try {
          kotlinx.coroutines.withTimeoutOrNull(NAME_TIMEOUT_MS) { registry.holderName(iban) }
        } catch (e: kotlinx.coroutines.CancellationException) {
          throw e
        } catch (e: Exception) {
          null
        } ?: return NameCheck(NameMatch.UNAVAILABLE)
    return PayeeNameMatcher.check(req.recipientName, holder)
  }

  private fun findDuplicate(req: PaymentRequest, past: List<PastPayment>): PastPayment? {
    val amount = req.amountMinor ?: return null
    val now = today()
    val vs = req.variableSymbol?.trimStart('0')?.ifEmpty { "0" }
    return past
        .filter { p ->
          val pvs = p.variableSymbol?.trimStart('0')?.ifEmpty { "0" }
          val window = if (vs == null && pvs == null) DUPLICATE_DAYS_NO_VS else DUPLICATE_DAYS
          p.amountMinor == amount && pvs == vs && !p.date.isAfter(now) && !p.date.isBefore(now.minusDays(window))
        }
        .maxWithOrNull(compareBy<PastPayment>({ it.date }, { it.time }))
  }

  /** Aspoň 3 platby v různých měsících a poslední ne starší než 45 dní. */
  private fun isMonthly(past: List<PastPayment>): Boolean {
    val last = past.lastOrNull() ?: return false
    if (last.date.isBefore(today().minusDays(45))) return false
    return past.map { YearMonth.from(it.date) }.distinct().size >= 3
  }

  companion object {
    const val UNUSUAL_FACTOR = 3
    const val DUPLICATE_DAYS = 45L
    const val DUPLICATE_DAYS_NO_VS = 7L
    const val NAME_TIMEOUT_MS = 700L

    internal fun median(values: List<Long>): Long? {
      if (values.isEmpty()) return null
      val s = values.sorted()
      val mid = s.size / 2
      return if (s.size % 2 == 1) s[mid] else (s[mid - 1] + s[mid]) / 2
    }
  }
}
