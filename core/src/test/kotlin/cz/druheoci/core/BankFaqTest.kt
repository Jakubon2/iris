package cz.druheoci.core

import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class BankFaqTest {
  private val today = LocalDate.of(2026, 11, 27)

  private fun faq(text: String) = (BankQuestionParser.parse(text, today) as? BankQuestion.Faq)?.id

  @Test
  fun `caste otazky offline`() {
    assertEquals("lost_card", faq("Ztratila jsem kartu, co mám dělat?"))
    assertEquals("lost_card", faq("ukradli mi peněženku i s kartou"))
    assertEquals("lost_card", faq("jak zablokuju kartu"))
    assertEquals("scam_sms", faq("Jak poznám podvodnou SMS?"))
    assertEquals("scam_sms", faq("přišla mi falešná zpráva s odkazem"))
    assertEquals("bank_never_asks", faq("někdo po mně chtěl PIN"))
    assertEquals("bank_call", faq("volal mi někdo z banky"))
    assertEquals("safe_account", faq("mám převést peníze na bezpečný účet?"))
    assertEquals("sent_by_mistake", faq("poslala jsem omylem platbu"))
    assertEquals("sent_by_mistake", faq("jde zrušit platbu?"))
    assertEquals("what_is_iban", faq("co je to iban"))
    assertEquals("variable_symbol", faq("k čemu je variabilní symbol"))
    assertEquals("qr_payment", faq("jak funguje QR platba"))
    assertEquals("instant_payment", faq("co je okamžitá platba"))
  }

  @Test
  fun `faq neprebije bankovni otazky`() {
    assertEquals(BankQuestion.Balance, BankQuestionParser.parse("kolik mám na účtu", today))
    assertIs<BankQuestion.Spending>(BankQuestionParser.parse("kolik jsem utratila za jídlo", today))
    assertIs<BankQuestion.LastPayments>(BankQuestionParser.parse("co jsem naposledy platila", today))
    // Mimo téma pozná od TECH_REVIEW (C3) už pravidlo offline, ne FAQ.
    assertEquals(BankQuestion.OffTopic, BankQuestionParser.parse("jak se dělá svíčková", today))
    assertEquals(BankQuestion.OffTopic, BankQuestionParser.parse("jaké bude zítra počasí", today))
  }

  @Test
  fun `odpovedi bez vymyslenych cisel a bez bezpecne`() {
    for (e in BankFaq.entries) {
      val a = assertNotNull(BankFaq.answer(e.id))
      assertFalse(Regex("\\d{3}").containsMatchIn(a), "${e.id}: žádná telefonní čísla")
      assertFalse(Regex("(?i)www\\.|https?:|\\.cz\\b").containsMatchIn(a), "${e.id}: žádné adresy")
      assertFalse(a.contains("je to bezpečné") || a.contains("je bezpečn"), "${e.id}: nikdy „bezpečné“")
      assertTrue(a.length < 260, "${e.id}: krátké do ucha")
    }
    assertEquals(BankFaq.entries.size, BankFaq.ids.size, "id jsou unikátní")
  }

  @Test
  fun `odpoved na faq a mimo tema`() = kotlinx.coroutines.runBlocking {
    val answers = BankAnswers(UserProfile("Jana", feminine = true)) { today }
    val data = cz.druheoci.core.fake.FakeAccountData { today }
    assertEquals(BankFaq.answer("lost_card"), answers.answer(BankQuestion.Faq("lost_card"), data))
    assertTrue(answers.answer(BankQuestion.OffTopic, data).startsWith("S tím vám neporadím"))
  }
}
