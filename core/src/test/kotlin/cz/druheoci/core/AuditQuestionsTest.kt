package cz.druheoci.core

import cz.druheoci.core.BankQuestion.Faq
import cz.druheoci.core.BankQuestion.Income
import cz.druheoci.core.BankQuestion.PaymentsTo
import cz.druheoci.core.BankQuestion.Spending
import cz.druheoci.core.fake.FakeAccountData
import cz.druheoci.core.fake.FakeAuthorizer
import cz.druheoci.core.fake.FakeBank
import cz.druheoci.core.fake.FakePaymentHistory
import cz.druheoci.core.fake.FakePhotoSource
import cz.druheoci.core.fake.FakeReportedAccounts
import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest

/** Skupina 4 z docs/AUDIT_FUNKCI.md: špatně pochopené otázky a fotky. Čísla v názvech = sekce auditu. */
class AuditQuestionsTest {
  private val today = LocalDate.of(2026, 11, 27)
  private val data = FakeAccountData { today }
  private val answers = BankAnswers(UserProfile()) { today }

  private fun q(text: String) = BankQuestionParser.parse(text, today)

  private fun answer(text: String) = kotlinx.coroutines.runBlocking { answers.answer(q(text), data) }

  // ---------- #1 „Přečti mi to“ odpoví fotka, ne LLM ----------

  private val offTopicRouter =
      object : QuestionRouter {
        var calls = 0

        override suspend fun route(text: String, today: LocalDate): BankQuestion {
          calls++
          return BankQuestion.OffTopic
        }
      }

  @Test
  fun `1 precti mi to - precte plakat bez LLM`() = runTest {
    val v = Voice("Přečti mi to")
    val f = flow(v, text = "Pobočka České spořitelny\nOtevřeno Po–Pá 9:00–17:00\nSo–Ne zavřeno", router = offTopicRouter)
    f.smart()
    val s = assertIs<FlowState.Spoken>(f.state.value)
    assertEquals("Přečteno", s.title)
    assertTrue("9:00–17:00" in s.text, s.text)
    assertEquals(0, offTopicRouter.calls)
  }

  @Test
  fun `1 co je to za dopis - shrnuti dopisu bez LLM`() = runTest {
    val letter = "ČEZ Prodej, a.s.\nVyúčtování elektřiny\nDoplatek: 1 200 Kč\nSplatnost: 15. 12. 2026"
    for (heard in listOf("co je to za dopis", "co tam je napsáno", "co tam stojí")) {
      val f = flow(Voice(heard), text = letter, router = offTopicRouter)
      f.smart()
      val s = assertIs<FlowState.Spoken>(f.state.value, heard)
      assertTrue(s.text.startsWith("Dopis od ČEZ"), "$heard → ${s.text}")
    }
    assertEquals(0, offTopicRouter.calls)
  }

  @Test
  fun `1 kolik to stoji - cenovka bez LLM a s cenou z cenovky`() = runTest {
    val f = flow(Voice("kolik to stojí"), text = "Hat\n€ 25", router = offTopicRouter)
    f.smart()
    val s = assertIs<FlowState.Spoken>(f.state.value)
    assertTrue("dvacet pět eur" in s.text, s.text)
    assertEquals(0, offTopicRouter.calls)
  }

  @Test
  fun `1 mimo tema od LLM neprebije fotku s textem`() = runTest {
    val f = flow(Voice("mám dotaz na něco zvláštního"), text = "Pobočka České spořitelny\nOtevřeno Po–Pá 9:00–17:00", router = offTopicRouter)
    f.smart()
    assertIs<FlowState.Spoken>(f.state.value)
  }

  @Test
  fun `1 bankovni otazka s fotkou dal odpovida banka`() = runTest {
    val f = flow(Voice("kolik mám na účtu"), text = "Pobočka České spořitelny\nOtevřeno Po–Pá 9:00–17:00")
    f.smart()
    assertIs<FlowState.BankAnswer>(f.state.value)
  }

  @Test
  fun `1 rozpoznani otazky na fotku`() {
    for (t in listOf("přečti mi to", "co je tam napsáno", "co tam stojí", "kolik to stojí", "kolik stoji", "co je to za dopis", "kolik tam je"))
        assertTrue(PhotoQuestion.matches(listOf(t), today), t)
    for (t in listOf("kolik mám na účtu", "kolik stojí O2 měsíčně", "kolik jsem utratila za jídlo"))
        assertFalse(PhotoQuestion.matches(listOf(t), today), t)
  }

  // ---------- #11, #19 běžné věty nejsou podvodný hovor ----------

  @Test
  fun `11 19 bezne vety nespusti Zaveste`() {
    for (t in listOf("potřebuju volat do banky", "volala jsem do spořitelny kvůli kartě", "bankomat chce PIN",
        "kolik mám na bezpečnostním účtu", "chtěla bych změnit PIN", "jaký je telefon do banky, chci volat",
        "volala jsem do banky", "chci zavolat do banky")) {
      val r = q(t)
      assertFalse(r is Faq && r.id in BankFaq.scamCallIds, "$t → $r")
    }
    assertEquals(Faq("pin_change"), q("chtěla bych změnit PIN"))
    assertEquals(Faq("call_bank"), q("potřebuju volat do banky"))
  }

  @Test
  fun `11 19 skutecny podvodny hovor se chyta dal`() {
    for (t in listOf("volá mi banka", "volali mi z banky, že mám převést peníze", "chtějí po mně PIN", "volal mi policista"))
        assertTrue((q(t) as? Faq)?.id in BankFaq.scamCallIds, "$t → ${q(t)}")
  }

  // ---------- #20 hlášení podvodu ----------

  @Test
  fun `20 obet podvodu a podvodne hovory`() {
    val scamCall = listOf("pan z banky chce abych převedla peníze", "mám teď na telefonu někoho z banky")
    for (t in scamCall) assertTrue((q(t) as? Faq)?.id in BankFaq.scamCallIds, "$t → ${q(t)}")
    assertEquals(Faq("family_call"), q("volal vnuk že potřebuje peníze"))
    for (t in listOf("někdo mi vybral peníze z účtu", "dala jsem někomu číslo karty", "zadala jsem pin do odkazu", "klikla jsem na odkaz, co teď"))
        assertEquals(Faq("victim"), q(t), t)
    assertEquals(Faq("scam_sms"), q("přišla mi divná esemeska"))
    assertEquals(Faq("scam_sms"), q("přišla mi sms že mám zaplatit poště"))
    assertEquals(Faq("scam_sms"), q("je to podvod?"))
  }

  // ---------- #12, #13 příjmy ----------

  @Test
  fun `12 SMS a e-mail nejsou prijem`() {
    for (t in listOf("přišla mi divná sms", "přišla mi sms od banky", "přišel mi email z banky")) assertEquals(Faq("scam_sms"), q(t), t)
  }

  @Test
  fun `13 prijem - nepotvrdit, co neprislo`() {
    val lenka = answer("přišly mi peníze od Lenky?")
    assertTrue(lenka.startsWith("Ne, za posledních třicet dní jsem nic od Lenky nenašla."), lenka)
    val vyplata = answer("přišla mi výplata?")
    assertTrue(vyplata.startsWith("Ne,") && "Důchod ČSSZ" in vyplata, vyplata)
    val duchod = answer("přišel mi důchod?")
    assertTrue(duchod.startsWith("Ano. 10. listopadu"), duchod)
    val kolik = answer("kolik mi přišlo minulý měsíc")
    assertFalse(kolik.startsWith("Ano"), kolik)
    val kdy = answer("kdy mi přijde důchod")
    assertTrue(kdy.startsWith("Důchod chodí obvykle kolem desátého.") && "10. prosince" in kdy, kdy)
    assertIs<Income>(q("dostala jsem penzi"))
    assertIs<Income>(q("kolik jsem dostala tento měsíc"))
  }

  // ---------- #14 co mě čeká ----------

  @Test
  fun `14 co me ceka - O2 a energie, ne lekarna a pekarna`() {
    val a = answer("co mě čeká")
    assertTrue(a.startsWith("Podle minulých měsíců vás čeká: O2, obvykle kolem patnáctého"), a)
    assertTrue("Energie Praha" in a && "nájem" in a, a)
    assertTrue("tento měsíc platbu ještě nevidím" in a, a)
    assertFalse("Dr.Max" in a || "Pekárna" in a || "Benu" in a, a)
    assertFalse("čeká: Obvykle" in a, a)
  }

  // ---------- #16 neznámé „za X“ ----------

  @Test
  fun `16 nezname za X rekne, ze to nerozlisi`() {
    assertEquals(SpendCategory.ENERGY, assertIs<Spending>(q("kolik jsem platila za plyn")).category)
    assertEquals("Tesco", assertIs<Spending>(q("kolik jsem utratila v tescu")).counterparty)
    assertEquals("Billa", assertIs<Spending>(q("kolik jsem utratila v bille")).counterparty)
    val voda = answer("kolik jsem platila za vodu")
    assertTrue(voda.startsWith("Platby za vodu zvlášť nerozliším."), voda)
    assertTrue("Tento měsíc jste celkem zaplatila" in voda, voda)
    assertNull(assertIs<Spending>(q("kolik jsem utratila za minulý měsíc")).unknown)
    assertNull(assertIs<Spending>(q("kolik jsem utratila za poslední týden")).unknown)
  }

  // ---------- #40 období ----------

  @Test
  fun `40 obdobi`() {
    fun label(t: String) = assertIs<Spending>(q(t)).period?.label
    assertEquals("Za poslední tři měsíce", label("kolik jsem utratila za poslední tři měsíce"))
    assertEquals("Za poslední dva měsíce", label("kolik jsem utratila za dva měsíce"))
    assertEquals("Předminulý měsíc", label("kolik jsem utratila předminulý měsíc"))
    assertEquals("Za poslední rok", label("kolik jsem utratila za poslední rok"))
    assertEquals("Za posledních čtrnáct dní", label("kolik jsem utratila za poslední dva týdny"))
    assertEquals("Za posledních sedm dní", label("kolik jsem utratila poslední tejden"))
    assertEquals("Minulý týden", label("kolik jsem utratila minulej tejden"))
    assertEquals("Za posledních dvacet jedna dní", label("kolik jsem utratila za posledních dvacet jedna dní"))
    assertEquals("Za poslední den", RoutedQuestion("SPENDING", period = "LAST_N_DAYS", days = 1).toQuestion(today).let { (it as Spending).period?.label })
    assertEquals("V prosinci 2025", label("kolik jsem utratila v prosinci"))
  }

  // ---------- #41 pekárna ----------

  @Test
  fun `41 pekarna neni lekarna`() {
    assertEquals(SpendCategory.FOOD, assertIs<Spending>(q("kolik jsem utratila v pekárně")).category)
    assertEquals(SpendCategory.HEALTH, assertIs<Spending>(q("kolik jsem utratila v lékárně")).category)
    assertEquals(SpendCategory.HOUSING, assertIs<Spending>(q("kolik jsem zaplatila za nájem")).category)
  }

  // ---------- #42 „na účtu“ a „kolik peněz“ ----------

  @Test
  fun `42 pohyby na uctu a minout`() {
    assertIs<BankQuestion.LastPayments>(q("jaké jsou moje poslední pohyby na účtu"))
    assertIs<Spending>(q("kolik peněz jsem minula"))
    assertIs<Spending>(q("kolik jsem minula tenhle měsíc"))
    assertEquals(BankQuestion.Balance, q("kolik mám na účtu"))
  }

  // ---------- #43 zvyky, ano/ne a rozkazy ----------

  @Test
  fun `43 zvyk, ano-ne a rozkaz`() {
    val tel = answer("kolik platím za telefon")
    assertTrue(tel.startsWith("Naposledy jste platila za telefon a internet 15. října"), tel)
    val najem = answer("zaplatila jsem už nájem tento měsíc")
    assertTrue(najem.startsWith("Naposledy jste platila za bydlení 5. listopadu"), najem)
    assertEquals(Faq("pay_by_voice"), q("zaplať nájem"))
    assertEquals(Faq("pay_by_voice"), q("pošli Lence pět set"))
    val bydleni = answer("kolik jsem utratila za bydlení tento měsíc")
    assertFalse("Nejvíc Nájem" in bydleni, bydleni)
  }

  // ---------- #44 další běžné formulace offline ----------

  @Test
  fun `44 bezne formulace bez LLM`() {
    val expected =
        mapOf(
            "co všechno umíte" to "HELP", "na co se tě můžu zeptat" to "HELP", "pomoc" to "HELP",
            "kolik mi zbejvá peněz" to "BALANCE", "mám ještě nějaký peníze" to "BALANCE",
            "co jsem kupovala včera" to "SPENDING", "co musím tento měsíc zaplatit" to "UPCOMING_BILLS",
            "co mám ještě platit" to "UPCOMING_BILLS", "mám nějaké složenky" to "UPCOMING_BILLS",
            "jaké mám platby tento měsíc" to "SPENDING", "co bylo nejdražší" to "LARGEST_EXPENSE")
    for ((t, e) in expected) assertEquals(e, QuestionEvalTest.label(q(t)), t)
  }

  // ---------- #5 faktura zaplacená zálohami, přeplatek, výpis ----------

  @Test
  fun `5 nula k uhrade, preplatek a vypis se nenabidnou k platbe`() {
    val paid = "Faktura\nCelkem: 1 500,00 Kč\nUhrazeno zálohou: 1 500,00\nK úhradě: 0,00 Kč\nBankovní spojení: 123456789/0300"
    assertNull(InvoiceTextParser.parse(paid))
    val pre = "PRE\nVyúčtování elektřiny\nPřeplatek: 1 570 Kč\nČástka 15 230 Kč\nPřeplatek vám vrátíme na účet 123456789/0300"
    assertNull(InvoiceTextParser.parse(pre))
    val l = assertNotNull(LetterSummarizer.parse(pre))
    val d = LetterSummarizer.describe(l, today)
    assertTrue("přeplatek tisíc pět set sedmdesát korun" in d && "doplatek" !in d, d)
    val vypis = "Česká spořitelna\nVýpis z účtu\nČíslo účtu 123456789/0800\nCelkem příjmy 18 000,00 Kč\nCelkem výdaje 12 000,00 Kč\nZůstatek 6 000,00 Kč"
    assertNull(InvoiceTextParser.parse(vypis))
    val v = LetterSummarizer.describe(assertNotNull(LetterSummarizer.parse(vypis)), today)
    assertFalse("k úhradě" in v, v)
    // Běžná faktura dál funguje.
    assertNotNull(InvoiceTextParser.parse("Faktura\nK úhradě: 1 249,00 Kč\nÚčet 123456789/0300"))
  }

  // ---------- #23, #24, #26 terminál ----------

  @Test
  fun `23 spropitne - celkova castka`() {
    assertEquals(137_400, TerminalAmount.find("Částka 1 249,00 Kč\nSpropitné 125,00 Kč\nCelkem 1 374,00 Kč\nPřiložte kartu")?.amountMinor)
  }

  @Test
  fun `24 anglicky format castky`() {
    assertEquals(124_900, TerminalAmount.find("TOTAL CZK 1,249.00\nINSERT CARD")?.amountMinor)
    assertEquals(124_900, TerminalAmount.find("TOTAL CZK 1,249.00")?.amountMinor)
    assertEquals(124_900, TerminalAmount.find("1.249,00 Kč\nPřiložte kartu")?.amountMinor)
  }

  @Test
  fun `26 dopis s kartou neni terminal`() {
    assertNull(TerminalAmount.find("Vážená klientko,\nVaši novou kartu jsme odeslali.\nPoplatek za vydání 150 Kč.")?.takeIf { it.cardCue })
    assertNull(TerminalAmount.find("Žádost o příspěvek\nPřiložte doklad o příjmu.\nPoplatek 100 Kč")?.takeIf { it.cardCue })
  }

  // ---------- #25 účtenky ----------

  @Test
  fun `25 uctenka neni dopis k uhrade`() {
    val l = assertNotNull(LetterSummarizer.parse("Lidl\nCelkem 349,00 Kč\nPlatba kartou"))
    assertTrue(l.receipt)
    val d = LetterSummarizer.describe(l, today)
    assertEquals("Účtenka: Lidl, celkem tři sta čtyřicet devět korun, zaplaceno kartou.", d)
    assertFalse("Georgi" in d)
    val billa = "BILLA s.r.o.\nRohlík 4,90\nMléko 24,90\nChléb 39,90\nDPH 21 %\nCelkem 213,80 Kč\nHotově 213,80"
    assertTrue(assertNotNull(LetterSummarizer.parse(billa)).receipt)
    // Faktura se splatností účtenka není.
    assertFalse(assertNotNull(LetterSummarizer.parse("Faktura\nDodavatel: Instalatér Novák\nK úhradě: 2 500 Kč\nSplatnost: 10. 12. 2026")).receipt)
  }

  // ---------- #27 bankomat ----------

  @Test
  fun `27 bankomat`() = runTest {
    suspend fun said(text: String): FlowState.Spoken {
      val f = flow(Voice(null), text = text)
      f.smart()
      return assertIs<FlowState.Spoken>(f.state.value, text)
    }
    val menu = said("Výběr hotovosti\nZůstatek na účtu\nVýpis\nDobití telefonu\nKonec")
    assertEquals("Bankomat", menu.title)
    val fee = said("Poplatek za výběr 40 Kč\nPokračovat?\nANO NE")
    assertEquals("Bankomat chce poplatek čtyřicet korun. Ptá se, jestli pokračovat.", fee.text)
    val amounts = said("Vyberte částku\n500 Kč\n1 000 Kč\n2 000 Kč\nJiná částka")
    assertTrue(amounts.text.startsWith("Bankomat nabízí: pět set korun, tisíc korun, dva tisíce korun"), amounts.text)
    assertEquals("Bankomat", said("Vložte kartu").title)
  }

  // ---------- #28 přečtení: data, časy, telefony ----------

  @Test
  fun `28 precteni necha casy, data a telefony`() {
    val hours = assertNotNull(ReadAloud.prepare("Pobočka České spořitelny\nPo–Pá 9:00–17:00\nSo–Ne zavřeno")).text
    assertTrue("9:00–17:00" in hours, hours)
    val concert = assertNotNull(ReadAloud.prepare("Koncert v kostele\n12. 12. 2026 v 19:00\nVstupné dobrovolné\nInfo: 777 123 456")).text
    assertTrue("12. 12. 2026" in concert && "777 123 456" in concert, concert)
    val notice = ReadAloud.prepare("Upozornění: Od 15. 12. bude pobočka zavřená. Otevřeno opět 2. 1. Děkujeme za pochopení.")!!
    assertFalse(notice.truncated, notice.text)
  }

  // ---------- #29, #51 cenovky ----------

  @Test
  fun `29 cenovky`() {
    assertEquals(PriceTag.Price("EUR", 129_900), PriceTag.find("Jacket\n1 299 €"))
    assertEquals(PriceTag.Price("EUR", 1_250), PriceTag.find("Price EUR 12,50"))
    assertEquals(PriceTag.Price("CHF", 2_500), PriceTag.find("Hat 25 CHF"))
    assertEquals(PriceTag.Price("HUF", 150_000), PriceTag.find("Lángos 1500 Ft"))
    // Dlouhý leták s jednou zmínkou o dolarech se čte, nepřevádí.
    assertNull(PriceTag.find("Zájezd do USA\nLetenky\nHotel\nVýlety\nPrůvodce\nKapesné asi 20 \$ denně"))
  }

  @Test
  fun `51 cena z cenovky a polozky menu`() {
    assertEquals("Hat: cena dvacet pět eur, to je asi šest set deset korun.", PriceTag.sentence(PriceTag.findAll("Hat\n€ 25"), 2_430))
    val menu = PriceTag.sentence(PriceTag.findAll("Pizza Margherita 9,50 €\nPasta 12 €\nWine 4,50 €"), 2_430)
    assertTrue(menu.startsWith("Pizza Margherita devět eur padesát, asi") && "Pasta dvanáct eur" in menu && "Wine" in menu, menu)
    assertTrue("dvacet pět eur" in PriceTag.sentence(PriceTag.Price("EUR", 2_500), null))
  }

  // ---------- #21, #22, #45 LinkGuard ----------

  @Test
  fun `21 bezne zpravy s odkazem nejsou poplach`() {
    for (t in listOf("Vas recept je pripraven k vyzvednuti. Overte stav na drmax.cz",
        "Datova schranka: Mate novou zpravu. Prihlaste se na www.mojedatovaschranka.cz",
        "VZP: Vase zadost byla prijata. Overeni stavu na www.vzp.cz",
        "Lekarna: recept je pripraven, overte stav na lekarna-novak.cz"))
        assertFalse(LinkGuard.check(t).suspicious, t)
    // Neznámý odkaz + PIN dál varuje.
    assertTrue(LinkGuard.check("Zadejte PIN na overeni-karty.top").suspicious)
  }

  @Test
  fun `22 bez odkazu se nemluvi o odkazu`() {
    val phrases = Phrases(UserProfile(trustedContactDative = null)) { today }
    val noLink = phrases.scamText(TextVerdict(true, listOf(ScamReason.URGENCY), null, 0.8))
    assertFalse("odkaz" in noLink, noLink)
    assertTrue("na číslo ze zprávy nevolejte" in noLink, noLink)
    val ml = phrases.scamText(TextVerdict(true, listOf(ScamReason.ML_SCORE), null, 0.9))
    assertTrue("Je napsaná stejně jako podvodné zprávy." in ml, ml)
    val withLink = phrases.scamText(TextVerdict(true, listOf(ScamReason.UNKNOWN_LINK, ScamReason.URGENCY), "x.top", 0.8))
    assertTrue("Na odkaz neklikejte" in withLink, withLink)
  }

  @Test
  fun `45 zpetne volani a vyhra podle pravidel`() {
    assertTrue(LinkGuard.check("Policie CR: Na vasem uctu probehla podezrela transakce. Neprodlene kontaktujte nasi linku 777 123 456.").suspicious)
    assertTrue(LinkGuard.check("Vase karta byla zablokovana. Zavolejte ihned na cislo 800 123 456.").suspicious)
    assertTrue(LinkGuard.check("Gratulujeme! Vyhral jste iPhone 15. Vyzvednete si na vyhra-cz.top").suspicious)
    assertFalse(LinkGuard.check("Gratulujeme k narozeninam! Babicka").suspicious)
    assertFalse(LinkGuard.check("Objednavka je pripravena k vyzvednuti. Info na 777 123 456.").suspicious)
  }

  // ---------- #53 „kolik mám platit“ u terminálu ----------

  @Test
  fun `53 kolik mam platit u terminalu odpovi terminal`() = runTest {
    val f = flow(Voice("kolik mám platit"), text = "Celkem 89 Kč")
    f.smart()
    val s = assertIs<FlowState.Spoken>(f.state.value)
    assertTrue(s.text.startsWith("Terminál ukazuje"), s.text)
  }

  // ---------- pomůcky ----------

  private class Voice(private val reply: String?) : VoiceIO {
    val spoken = mutableListOf<String>()

    override suspend fun tone(tone: Tone) {}

    override suspend fun speak(text: String, slow: Boolean) {
      spoken += text
    }

    override suspend fun listen(timeoutMs: Long): Heard {
      delay(1_000)
      return reply?.let { IntentClassifier.classify(listOf(it)) } ?: Heard(VoiceIntent.TIMEOUT)
    }

    override fun stop() {}
  }

  private fun flow(voice: VoiceIO, text: String? = null, router: QuestionRouter? = null) =
      PaymentFlow(
          photos = FakePhotoSource(),
          reader =
              object : PaymentQrReader {
                override suspend fun read(photo: Photo) = QrResult.NoQr
              },
          guardian = Guardian(FakePaymentHistory(today), FakeReportedAccounts(), { today }),
          voice = voice,
          authorizer = FakeAuthorizer(true),
          bank = FakeBank(delayMs = 10),
          phrases = Phrases(UserProfile(trustedContactDative = "Lence"), { today }),
          accountData = FakeAccountData { today },
          now = { LocalDateTime.of(today, java.time.LocalTime.NOON) },
          textReader =
              object : TextReader {
                override suspend fun text(photo: Photo) = text
              },
          questionRouter = router,
      )
}
