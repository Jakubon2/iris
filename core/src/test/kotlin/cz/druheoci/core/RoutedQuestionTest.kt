package cz.druheoci.core

import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

class RoutedQuestionTest {
  private val today = LocalDate.of(2026, 11, 27)

  @Test
  fun `vydaje za jidlo minuly mesic`() {
    val q = RoutedQuestion("SPENDING", period = "LAST_MONTH", category = "food").toQuestion(today)
    assertEquals(
        BankQuestion.Spending(Period(LocalDate.of(2026, 10, 1), LocalDate.of(2026, 10, 31), "Minulý měsíc"), SpendCategory.FOOD),
        q)
  }

  @Test
  fun `mesic v budoucnu znamena loni a popisek je v lokalu`() {
    val q = RoutedQuestion("INCOME", period = "MONTH", month = 12).toQuestion(today) as BankQuestion.Income
    assertEquals(LocalDate.of(2025, 12, 1), q.period!!.from)
    // loňský měsíc s rokem (audit #40)
    assertEquals("V prosinci 2025", q.period!!.label)
  }

  @Test
  fun `poslednich n dni`() {
    val q = RoutedQuestion("LARGEST_EXPENSE", period = "LAST_N_DAYS", days = 14).toQuestion(today) as BankQuestion.LargestExpense
    assertEquals(LocalDate.of(2026, 11, 14), q.period!!.from)
  }

  @Test
  fun `mimo tema a nesmysly`() {
    assertEquals(BankQuestion.OffTopic, RoutedQuestion("OFF_TOPIC").toQuestion(today))
    assertEquals(BankQuestion.Unknown, RoutedQuestion("RECEPT").toQuestion(today))
    assertEquals(BankQuestion.Unknown, RoutedQuestion("EXCHANGE_RATE", currency = "korun").toQuestion(today))
    assertEquals(BankQuestion.Spending(null), RoutedQuestion("SPENDING", period = "MONTH", month = 13).toQuestion(today))
  }

  @Test
  fun `faq jen se znamym id`() {
    assertEquals(BankQuestion.Faq("lost_card"), RoutedQuestion("FAQ", faqId = "lost_card").toQuestion(today, setOf("lost_card")))
    assertEquals(BankQuestion.Unknown, RoutedQuestion("FAQ", faqId = "vymysleno").toQuestion(today, setOf("lost_card")))
  }

  @Test
  fun `kurz a pocet plateb`() {
    assertEquals(BankQuestion.ExchangeRate("EUR"), RoutedQuestion("EXCHANGE_RATE", currency = "eur").toQuestion(today))
    assertEquals(BankQuestion.LastPayments(10), RoutedQuestion("LAST_PAYMENTS", count = 50).toQuestion(today))
  }
}
