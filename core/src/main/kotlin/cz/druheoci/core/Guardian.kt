package cz.druheoci.core

import java.time.LocalDate
import java.time.YearMonth

/**
 * Strážce: posoudí platbu podle historie klienta a seznamu nahlášených účtů.
 * Říká jen fakta, která banka zná. Nikdy netvrdí, komu účet patří.
 *
 * Priorita: REPORTED > UNUSUAL_AMOUNT (> 3× medián) > NEW_RECIPIENT (žádná historie) > KNOWN.
 */
class Guardian(
    private val history: PaymentHistory,
    private val reported: ReportedAccounts,
    private val today: () -> LocalDate = { LocalDate.now() },
) {
  suspend fun assess(req: PaymentRequest): RiskAssessment {
    val iban = Iban.normalize(req.iban)
    val past = history.paymentsTo(iban).sortedBy { it.date }
    val last = past.lastOrNull()
    val typical = median(past.map { it.amountMinor })
    val monthly = isMonthly(past)

    val level =
        when {
          reported.isReported(iban) -> RiskLevel.REPORTED
          past.isEmpty() -> RiskLevel.NEW_RECIPIENT
          req.amountMinor != null && typical != null && typical > 0 &&
              req.amountMinor > UNUSUAL_FACTOR * typical -> RiskLevel.UNUSUAL_AMOUNT
          else -> RiskLevel.KNOWN
        }
    return RiskAssessment(level, last, typical, monthly)
  }

  /** Aspoň 3 platby v různých měsících a poslední ne starší než 45 dní. */
  private fun isMonthly(past: List<PastPayment>): Boolean {
    val last = past.lastOrNull() ?: return false
    if (last.date.isBefore(today().minusDays(45))) return false
    return past.map { YearMonth.from(it.date) }.distinct().size >= 3
  }

  companion object {
    const val UNUSUAL_FACTOR = 3

    internal fun median(values: List<Long>): Long? {
      if (values.isEmpty()) return null
      val s = values.sorted()
      val mid = s.size / 2
      return if (s.size % 2 == 1) s[mid] else (s[mid - 1] + s[mid]) / 2
    }
  }
}
