package cz.druheoci.core

import cz.druheoci.core.fake.FakeAccountData
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

/** „Nejvíc“ = součet po obchodech; „Za co nejvíc utrácím“ = rozpad po kategoriích. */
class SpendingAnswersTest {
  private val today = LocalDate.of(2026, 11, 27)
  private val answers = BankAnswers(UserProfile()) { today }
  private val data = FakeAccountData { today }

  private suspend fun ask(q: String) = answers.answer(BankQuestionParser.parse(q, today), data)

  @Test
  fun `nejvic u jidla je soucet za obchod, ne jedna platba`() = runTest {
    val food = ask("kolik jsem tento měsíc utratil za jídlo")
    val albert = ask("kolik jsem utratil v Albertu")
    // Součet v Albertu (z odpovědi na obchod) musí zaznít i v „Nejvíc Albert…“.
    val albertSum = Regex("utratila (.+?) korun").find(albert)!!.groupValues[1]
    assertTrue("Nejvíc Albert" in food && "dohromady $albertSum korun" in food, food)
  }

  @Test
  fun `za co nejvic utracim - po kategoriich`() = runTest {
    for (q in listOf("za co nejvíc utrácím", "kam mi jdou peníze", "na co nejvíc utrácím tento měsíc", "kde nejvíc utrácím")) {
      assertIs<BankQuestion.SpendingBreakdown>(BankQuestionParser.parse(q, today), q)
    }
    val a = ask("za co nejvíc utrácím")
    assertTrue(a.startsWith("Tento měsíc jste nejvíc utratila za "), a)
    assertTrue(" Pak " in a, a)
  }

  @Test
  fun `nejvetsi platba zustava jedna platba`() = runTest {
    for (q in listOf("jaká byla moje největší platba", "nejdražší nákup tento měsíc")) {
      assertIs<BankQuestion.LargestExpense>(BankQuestionParser.parse(q, today), q)
    }
    assertFalse("dohromady" in ask("jaká byla moje největší platba"))
  }

  @Test
  fun `jedna platba v kategorii bez dohromady`() = runTest {
    val a = ask("kolik jsem utratila za léky")
    assertFalse("dohromady" in a && "jednou" in a, a)
    assertEquals(true, a.startsWith("Tento měsíc jste za zdraví a léky utratila"), a)
  }
}
