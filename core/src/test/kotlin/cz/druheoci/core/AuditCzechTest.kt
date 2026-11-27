package cz.druheoci.core

import cz.druheoci.core.fake.FakeAccountData
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

/**
 * Audit funkcí, skupina 3 „čeština“ (#10, #15, #32, #37, #39, #52, #55, #56).
 *
 * Pravidlo pro částky: tvar podstatného jména podle posledních dvou číslic –
 * 1 / x01 → koruna, 2–4 / x02–x04 → koruny, jinak korun. Složená číslovka 21–24 (i 121, 1 022 …)
 * se pojí s 2. pádem a poslední jednotka zní „jedna, dva“: „dvacet jedna korun“, „dvacet dva korun“,
 * „šest set čtyřicet dva korun“, „dvacet dva eur“.
 */
class AuditCzechTest {
  private val today = LocalDate.of(2026, 11, 25)

  /** Celé jednotky (bez haléřů / centů) → očekávané slovní vyjádření pro každou měnu. */
  private val wholes = listOf(1L, 2, 3, 5, 21, 22, 25, 101, 102, 1_000, 1_001, 1_002, 2_000, 21_000, 22_000, 100_000, 1_000_000, 2_000_000)

  private val czk =
      listOf(
          "jedna koruna", "dvě koruny", "tři koruny", "pět korun",
          "dvacet jedna korun", "dvacet dva korun", "dvacet pět korun",
          "sto jedna koruna", "sto dvě koruny",
          "tisíc korun", "tisíc jedna koruna", "tisíc dvě koruny", "dva tisíce korun",
          "dvacet jeden tisíc korun", "dvacet dva tisíc korun", "sto tisíc korun",
          "milion korun", "dva miliony korun")

  private val eur =
      listOf(
          "jedno euro", "dvě eura", "tři eura", "pět eur",
          "dvacet jedna eur", "dvacet dva eur", "dvacet pět eur",
          "sto jedno euro", "sto dvě eura",
          "tisíc eur", "tisíc jedno euro", "tisíc dvě eura", "dva tisíce eur",
          "dvacet jeden tisíc eur", "dvacet dva tisíc eur", "sto tisíc eur",
          "milion eur", "dva miliony eur")

  private val usd =
      listOf(
          "jeden dolar", "dva dolary", "tři dolary", "pět dolarů",
          "dvacet jeden dolarů", "dvacet dva dolarů", "dvacet pět dolarů",
          "sto jeden dolar", "sto dva dolary",
          "tisíc dolarů", "tisíc jeden dolar", "tisíc dva dolary", "dva tisíce dolarů",
          "dvacet jeden tisíc dolarů", "dvacet dva tisíc dolarů", "sto tisíc dolarů",
          "milion dolarů", "dva miliony dolarů")

  private val gbp =
      listOf(
          "jedna libra", "dvě libry", "tři libry", "pět liber",
          "dvacet jedna liber", "dvacet dva liber", "dvacet pět liber",
          "sto jedna libra", "sto dvě libry",
          "tisíc liber", "tisíc jedna libra", "tisíc dvě libry", "dva tisíce liber",
          "dvacet jeden tisíc liber", "dvacet dva tisíc liber", "sto tisíc liber",
          "milion liber", "dva miliony liber")

  private fun table(currency: String, expected: List<String>) {
    assertEquals(wholes.size, expected.size)
    wholes.zip(expected).forEach { (n, e) -> assertEquals(e, Czech.amount(n * 100, currency), "$n $currency") }
  }

  @Test fun `CZK cele koruny`() = table("CZK", czk)

  @Test fun `EUR cele eura - stredni rod`() = table("EUR", eur)

  @Test fun `USD cele dolary - zadne hlaskovani kodu`() = table("USD", usd)

  @Test fun `GBP cele libry`() = table("GBP", gbp)

  @Test
  fun `halere a centy`() {
    // 1 koruna + 1, 2, 5, 50 haléřů
    assertEquals("jedna koruna jeden haléř", Czech.amount(101))
    assertEquals("jedna koruna dva haléře", Czech.amount(102))
    assertEquals("jedna koruna pět haléřů", Czech.amount(105))
    assertEquals("jedna koruna padesát haléřů", Czech.amount(150))
    assertEquals("dvacet dva korun padesát haléřů", Czech.amount(2_250))
    assertEquals("padesát haléřů", Czech.amount(50))

    assertEquals("jedno euro jeden cent", Czech.amount(101, "EUR"))
    assertEquals("dvě eura dva centy", Czech.amount(202, "EUR"))
    assertEquals("pět eur pět centů", Czech.amount(505, "EUR"))
    assertEquals("dvě eura padesát centů", Czech.amount(250, "EUR"))
    assertEquals("dvacet dva dolarů padesát centů", Czech.amount(2_250, "USD"))
    assertEquals("jedna libra dvě pence", Czech.amount(102, "GBP"))
    assertEquals("pět liber padesát pencí", Czech.amount(550, "GBP"))
  }

  @Test
  fun `prikladni castky z auditu`() {
    assertEquals("dvacet dva korun", Czech.amount(2_200))
    assertEquals("třicet čtyři korun", Czech.amount(3_400))
    assertEquals("šest set čtyřicet dva korun padesát haléřů", Czech.amount(64_250))
    assertEquals("sto dvě koruny", Czech.amount(10_200))
    assertEquals("tisíc dvě stě dvě koruny padesát haléřů", Czech.amount(120_250))
    assertEquals("tisíc dvě stě tři koruny", Czech.amount(120_300))
    assertEquals("tisíc dvě stě čtyřicet devět korun", Czech.amount(124_900))
    assertEquals("sedmdesát devět tisíc devět set čtyřicet dva korun", Czech.amount(7_994_200))
    assertEquals("dvacet tři tisíc čtyři sta korun", Czech.amount(2_340_000))
    assertEquals("dvacet jeden milionů korun", Czech.amount(2_100_000_000))
    assertEquals("minus dvacet dva korun", Czech.amount(-2_200))
  }

  @Test
  fun `cislovky a tvar podle poslednich cislic`() {
    assertEquals("dvacet dva tisíc", Czech.number(22_000))
    assertEquals("sto dva tisíce", Czech.number(102_000))
    assertEquals("dvě", Czech.number(2, Czech.Gender.FEMININE))
    assertEquals("dvacet dva", Czech.number(22, Czech.Gender.FEMININE))
    assertEquals("jedno", Czech.number(1, Czech.Gender.NEUTER))
    // Počty plateb: „dvacet dva plateb“, „dvě platby“, „sto jedna platba“.
    fun plateb(n: Long) = "${Czech.number(n, Czech.Gender.FEMININE)} ${Czech.form(n, "platba", "platby", "plateb")}"
    assertEquals("dvě platby", plateb(2))
    assertEquals("dvacet dva plateb", plateb(22))
    assertEquals("dvacet jedna plateb", plateb(21))
    assertEquals("sto jedna platba", plateb(101))
    assertEquals("dvanáct plateb", plateb(12))
  }

  @Test
  fun `zustatek v odpovedi banky`() = runTest {
    val answer = BankAnswers(UserProfile()) { today }.answer(BankQuestion.Balance, FakeAccountData { today })
    assertEquals("Na účtu máte dvacet tři tisíc čtyři sta korun.", answer)
  }

  // ---------- #39 O dvojka, jméno příjemce bez skloňování ----------

  @Test
  fun `O dvojka je O2`() {
    for (t in listOf("kolik platím O dvojce", "kdy jsem naposledy platila o dvojce", "kolik jsem dala ó dvojce za telefon")) {
      val q = BankQuestionParser.parse(t, today)
      assertTrue("O2" in q.toString(), "$t → $q")
    }
  }

  @Test
  fun `platby prijemci bez sklonovani jmena`() = runTest {
    val answers = BankAnswers(UserProfile()) { today }
    val data = FakeAccountData { today }
    val albert = answers.answer(BankQuestion.PaymentsTo("Albert", null, null), data)
    assertTrue(albert.startsWith("Naposledy jste platila: Albert, včera, šest set čtyřicet dva korun"), albert)
    val none = answers.answer(BankQuestion.PaymentsTo("Lenka", null, null), data)
    assertEquals("Platbu pro příjemce Lenka jsem v historii nenašla.", none)
  }

  // ---------- #37, #52 dopisy ----------

  @Test
  fun `PRE jen jako cele slovo`() {
    val vzp = "Všeobecná zdravotní pojišťovna\nZveme vás na preventivní prohlídku.\nOznámení o termínu\nČástka k úhradě 0 Kč"
    val l = LetterSummarizer.parse(vzp)
    assertEquals("Všeobecná zdravotní pojišťovna", l?.sender)
    val s = LetterSummarizer.describe(l!!, today)
    assertFalse("PRE" in s, s)
    assertTrue(s.startsWith("Dopis od Všeobecné zdravotní pojišťovny"), s)

    val pre = "Pražská energetika\nPRE\nVyúčtování elektřiny\nDoplatek 500 Kč"
    assertEquals("PRE", LetterSummarizer.parse(pre)?.sender)
  }

  @Test
  fun `odesilatel ve druhem pade nebo bez sklonovani`() {
    val fu = "Finanční úřad pro hlavní město Prahu\nRozhodnutí o dani\nČástka k úhradě 1 200 Kč"
    assertTrue(LetterSummarizer.summarize(fu, today)!!.startsWith("Dopis od finančního úřadu: rozhodnutí"))
    val cs = "Česká spořitelna, a.s.\nOznámení o změně sazebníku\nInformujeme vás o změně."
    assertTrue(LetterSummarizer.summarize(cs, today)!!.startsWith("Dopis od České spořitelny: oznámení"))
    val unknown = "Teplárna Jih a.s.\nVyúčtování tepla\nDoplatek k úhradě 2 202 Kč"
    val s = LetterSummarizer.summarize(unknown, today)!!
    assertTrue(s.startsWith("Dopis od odesílatele Teplárna Jih a.s: vyúčtování, doplatek dva tisíce dvě stě dvě koruny"), s)
  }

  @Test
  fun `oznameni bez odesilatele neni dopis od Oznameni`() {
    val notice = "Oznámení\nOd 1. 12. bude pobočka z technických důvodů uzavřena.\nDěkujeme za pochopení."
    // Bez odesílatele i částky dopis nic neřekne – text přečte ReadAloud.
    assertNull(LetterSummarizer.parse(notice))
    val invoice = "FAKTURA\nCelkem k úhradě 350 Kč"
    val l = LetterSummarizer.parse(invoice)
    assertNull(l?.sender)
  }

  // ---------- #55 Georgi jen u platby přes Spořitelnu ----------

  @Test
  fun `zaplaceno - Georgi jen u platby pres CS`() {
    val p = Phrases(UserProfile())
    assertEquals("Platba odeslána.", p.paid("FAKE-1234ABCD"))
    assertEquals("Platba odeslána. Najdete ji v Georgi.", p.paid("ČS-12345678"))
  }

  // ---------- #56 přirozené věty ----------

  @Test
  fun `opravene vety`() {
    assertTrue(BankFaq.answer("instant_payment")!!.endsWith("Jestli peníze přišly, můžete se zeptat mě."))
    val other = Phrases(UserProfile()).scamText(TextVerdict(true, emptyList(), null, 0.9))
    assertTrue("Je napsaná stejně jako podvodné zprávy." in other, other)
  }
}
