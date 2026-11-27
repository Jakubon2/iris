package cz.druheoci.core

import java.time.LocalDate

/**
 * Výstup LLM routeru (structured output) → [BankQuestion]. LLM jen pojmenuje záměr a parametry,
 * období i odpověď počítá telefon. Neznámé nebo nesmyslné hodnoty → [BankQuestion.Unknown] / null,
 * nikdy výjimka.
 *
 * Hodnoty polí odpovídají enumům v JSON schématu ClaudeQuestionRouteru (app/.../ai/).
 */
data class RoutedQuestion(
    /** BALANCE, SPENDING, INCOME, LAST_PAYMENTS, LARGEST_EXPENSE, PAYMENTS_TO, UPCOMING_BILLS, ATM,
     *  EXCHANGE_RATE, HELP, FAQ, OFF_TOPIC, UNKNOWN */
    val kind: String,
    /** NONE, TODAY, YESTERDAY, THIS_WEEK, LAST_WEEK, THIS_MONTH, LAST_MONTH, THIS_YEAR, LAST_YEAR, MONTH, LAST_N_DAYS */
    val period: String? = null,
    /** 1–12 pro period = MONTH. */
    val month: Int? = null,
    /** 1–90 pro period = LAST_N_DAYS. */
    val days: Int? = null,
    /** Název [SpendCategory] nebo null. */
    val category: String? = null,
    val counterparty: String? = null,
    /** ISO kód měny (EUR, USD…). */
    val currency: String? = null,
    val count: Int? = null,
    val faqId: String? = null,
) {
  fun toQuestion(today: LocalDate, knownFaqIds: Set<String> = emptySet()): BankQuestion {
    val p = period(today)
    val cat = category?.let { c -> SpendCategory.entries.firstOrNull { it.name.equals(c.trim(), ignoreCase = true) } }
    val who = counterparty?.trim()?.takeIf { it.isNotEmpty() && it.length <= 40 }
    return when (kind.trim().uppercase()) {
      "BALANCE" -> BankQuestion.Balance
      "SPENDING" -> BankQuestion.Spending(p, cat, who)
      "INCOME" -> BankQuestion.Income(p)
      "LAST_PAYMENTS" -> BankQuestion.LastPayments((count ?: 3).coerceIn(1, 10))
      "LARGEST_EXPENSE" -> BankQuestion.LargestExpense(p)
      "PAYMENTS_TO" -> if (who == null && cat == null) BankQuestion.Spending(p) else BankQuestion.PaymentsTo(who, cat, p)
      "UPCOMING_BILLS" -> BankQuestion.UpcomingBills
      "ATM" -> BankQuestion.Atm
      "EXCHANGE_RATE" ->
          currency?.trim()?.uppercase()?.takeIf { it.matches(Regex("[A-Z]{3}")) && it != "CZK" }
              ?.let { BankQuestion.ExchangeRate(it) } ?: BankQuestion.Unknown
      "HELP" -> BankQuestion.Help
      "FAQ" -> faqId?.trim()?.takeIf { it in knownFaqIds }?.let { BankQuestion.Faq(it) } ?: BankQuestion.Unknown
      "OFF_TOPIC" -> BankQuestion.OffTopic
      else -> BankQuestion.Unknown
    }
  }

  /** Období přes kanonickou českou frázi → stejné popisky jako u [BankQuestionParser]. */
  private fun period(today: LocalDate): Period? {
    val phrase =
        when (period?.trim()?.uppercase()) {
          "TODAY" -> "dnes"
          "YESTERDAY" -> "včera"
          "THIS_WEEK" -> "tento týden"
          "LAST_WEEK" -> "minulý týden"
          "THIS_MONTH" -> "tento měsíc"
          "LAST_MONTH" -> "minulý měsíc"
          "THIS_YEAR" -> "letos"
          "LAST_YEAR" -> "loni"
          "MONTH" -> month?.takeIf { it in 1..12 }?.let { MONTH_NAMES[it - 1] }
          "LAST_N_DAYS" -> days?.takeIf { it in 1..90 }?.let { "posledních $it dní" }
          else -> null
        } ?: return null
    return BankQuestionParser.period(BankQuestionParser.Words(BankQuestionParser.normalize(phrase)), today)
  }

  private companion object {
    val MONTH_NAMES =
        listOf("leden", "únor", "březen", "duben", "květen", "červen", "červenec", "srpen", "září", "říjen", "listopad", "prosinec")
  }
}
