package cz.druheoci.core

import java.io.File
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Evaluační sada 40 otázek (src/test/resources/eval/otazky.tsv), offline část: pravidla [BankQuestionParser].
 * Pravidla smí otázku nechat na LLM (Unknown), ale nesmí odpovědět ŠPATNĚ.
 *
 * Vedlejší výstup pro tools/eval_questions.py: build/eval/offline.tsv a build/eval/router.json
 * (stejný prompt a schéma jako aplikace).
 */
class QuestionEvalTest {
  private val today = LocalDate.of(2026, 11, 27)

  data class Case(val group: String, val text: String, val expected: Set<String>)

  private val cases: List<Case> =
      javaClass.getResource("/eval/otazky.tsv")!!.readText(Charsets.UTF_8).lines()
          .filter { it.isNotBlank() && !it.startsWith("#") }
          .map { line ->
            val (g, t, e) = line.split('\t')
            Case(g, t, e.split('|').map { it.trim() }.toSet())
          }

  @Test
  fun `sada ma 40 otazek`() {
    assertEquals(40, cases.size)
    assertTrue(cases.count { it.group == "mimo" } >= 8, "dost otázek mimo téma")
  }

  @Test
  fun `pravidla nikdy neodpovi spatne a exportuji vysledky`() {
    val rows = cases.map { c -> c to label(BankQuestionParser.parse(c.text, today)) }
    val wrong = rows.filter { (c, got) -> got != "UNKNOWN" && got !in c.expected }
    assertTrue(wrong.isEmpty(), "pravidla odpověděla špatně: ${wrong.map { it.first.text to it.second }}")

    val dir = File("build/eval").apply { mkdirs() }
    File(dir, "offline.tsv").writeText(
        rows.joinToString("\n") { (c, got) -> listOf(c.group, c.text, c.expected.joinToString("|"), got).joinToString("\t") },
        Charsets.UTF_8)
    File(dir, "router.json").writeText(
        RouterPrompt.toJson(mapOf("system" to RouterPrompt.system(BankFaq.descriptions), "schema" to RouterPrompt.schema(BankFaq.descriptions))),
        Charsets.UTF_8)
  }

  companion object {
    fun label(q: BankQuestion): String =
        when (q) {
          BankQuestion.Balance -> "BALANCE"
          is BankQuestion.Spending -> "SPENDING"
          is BankQuestion.Income -> "INCOME"
          is BankQuestion.LastPayments -> "LAST_PAYMENTS"
          is BankQuestion.LargestExpense -> "LARGEST_EXPENSE"
          is BankQuestion.SpendingBreakdown -> "SPENDING_BREAKDOWN"
          is BankQuestion.PaymentsTo -> "PAYMENTS_TO"
          BankQuestion.UpcomingBills -> "UPCOMING_BILLS"
          BankQuestion.Atm -> "ATM"
          is BankQuestion.ExchangeRate -> "EXCHANGE_RATE"
          BankQuestion.Help -> "HELP"
          BankQuestion.OffTopic -> "OFF_TOPIC"
          is BankQuestion.Faq -> "FAQ:${q.id}"
          BankQuestion.Unknown -> "UNKNOWN"
        }
  }
}
