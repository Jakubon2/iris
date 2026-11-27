package cz.druheoci.core

import cz.druheoci.core.BankQuestion.Atm
import cz.druheoci.core.BankQuestion.Balance
import cz.druheoci.core.BankQuestion.ExchangeRate
import cz.druheoci.core.BankQuestion.Help
import cz.druheoci.core.BankQuestion.Income
import cz.druheoci.core.BankQuestion.LargestExpense
import cz.druheoci.core.BankQuestion.LastPayments
import cz.druheoci.core.BankQuestion.PaymentsTo
import cz.druheoci.core.BankQuestion.Spending
import cz.druheoci.core.BankQuestion.Unknown
import cz.druheoci.core.BankQuestion.UpcomingBills
import cz.druheoci.core.fake.FakeAccountData
import cz.druheoci.core.fake.FakeAuthorizer
import cz.druheoci.core.fake.FakeBank
import cz.druheoci.core.fake.FakeExchangeRates
import cz.druheoci.core.fake.FakePaymentHistory
import cz.druheoci.core.fake.FakePaymentQrReader
import cz.druheoci.core.fake.FakePhotoSource
import cz.druheoci.core.fake.FakeReportedAccounts
import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

class BankQuestionsTest {
  /** Středa 25. 11. 2026. */
  private val today = LocalDate.of(2026, 11, 25)

  private fun q(text: String) = BankQuestionParser.parse(text, today)

  private fun kind(text: String) = q(text)::class.simpleName

  @Test
  fun `zustatek ruznymi slovy`() {
    for (t in listOf("Kolik mám na účtu?", "jaký mám zůstatek", "kolik mám peněz", "kolik mi zbývá", "stav účtu prosím",
        "zustatek", "Kolik je na mym účtu"))
        assertEquals(Balance, q(t), t)
  }

  @Test
  fun `vydaje a obdobi`() {
    assertEquals(Spending(BankQuestionParser.thisMonth(today)), q("kolik jsem tento měsíc utratila"))
    val minuly = assertIs<Spending>(q("Kolik jsem minulý měsíc utratil?"))
    assertEquals(LocalDate.of(2026, 10, 1), minuly.period?.from)
    assertEquals(LocalDate.of(2026, 10, 31), minuly.period?.to)
    assertEquals("Minulý týden", assertIs<Spending>(q("jaké jsem měla výdaje minulý týden")).period?.label)
    assertEquals("Včera", assertIs<Spending>(q("kolik jsem včera utratila")).period?.label)
    assertEquals("Dnes", assertIs<Spending>(q("kolik jsem dneska zaplatila")).period?.label)
    assertEquals("Letos", assertIs<Spending>(q("kolik jsem letos utratila")).period?.label)
    val sedm = assertIs<Spending>(q("kolik jsem utratila za posledních sedm dní"))
    assertEquals(today.minusDays(6), sedm.period?.from)
    val deset = assertIs<Spending>(q("výdaje za posledních 10 dní"))
    assertEquals(today.minusDays(9), deset.period?.from)
    val rijen = assertIs<Spending>(q("kolik jsem utratila v říjnu"))
    assertEquals(LocalDate.of(2026, 10, 1), rijen.period?.from)
    assertEquals("V říjnu", rijen.period?.label)
    // prosinec ještě nebyl → loňský
    assertEquals(2025, assertIs<Spending>(q("kolik jsem utratila v prosinci")).period?.from?.year)
  }

  @Test
  fun `kategorie`() {
    assertEquals(SpendCategory.FOOD, assertIs<Spending>(q("kolik jsem minulý měsíc utratila za jídlo")).category)
    assertEquals(SpendCategory.FOOD, assertIs<Spending>(q("kolik mě stály nákupy")).category)
    assertEquals(SpendCategory.TRANSPORT, assertIs<Spending>(q("kolik jsem dala za benzín")).category)
    assertEquals(SpendCategory.HEALTH, assertIs<Spending>(q("kolik jsem utratila v lékárně")).category)
    // „platím“ = zvyk → kdy a kolik naposledy, ne „tento měsíc nic“ (audit #43)
    assertEquals(SpendCategory.ENERGY, assertIs<PaymentsTo>(q("kolik platím za elektřinu")).category)
    assertEquals(SpendCategory.ENERGY, assertIs<Spending>(q("kolik jsem zaplatila za elektřinu")).category)
    assertEquals(SpendCategory.HOUSING, assertIs<Spending>(q("kolik jsem zaplatila za nájem letos")).category)
    assertEquals(SpendCategory.FUN, assertIs<Spending>(q("kolik jsem utratila za zábavu")).category)
  }

  @Test
  fun `prijemci`() {
    assertEquals(PaymentsTo("O2", null, null), q("kolik jsem platila O2"))
    assertEquals(PaymentsTo("O2", null, null), q("kdy jsem naposledy platila ó dva"))
    assertEquals("Albert", assertIs<Spending>(q("kolik jsem utratila v Albertu")).counterparty)
    val elektrina = assertIs<PaymentsTo>(q("kdy jsem naposledy platila za elektřinu"))
    assertEquals(SpendCategory.ENERGY, elektrina.category)
  }

  @Test
  fun `prijmy`() {
    assertIs<Income>(q("přišel mi už důchod?"))
    assertIs<Income>(q("přišla výplata"))
    assertIs<Income>(q("kolik mi přišlo minulý měsíc"))
    assertIs<Income>(q("jaké mám příjmy"))
  }

  @Test
  fun `posledni a nejvetsi platby`() {
    assertEquals(LastPayments(3), q("co jsem naposledy platila"))
    assertEquals(LastPayments(5), q("posledních pět plateb"))
    assertEquals(LastPayments(3), q("jaké byly moje poslední platby"))
    assertIs<LargestExpense>(q("jaká byla moje největší platba tento měsíc"))
    assertIs<LargestExpense>(q("za co jsem nejvíc utratila"))
  }

  @Test
  fun `ostatni typy`() {
    assertEquals(UpcomingBills, q("co mám zaplatit"))
    assertEquals(UpcomingBills, q("co mě čeká za platby"))
    assertEquals(Atm, q("kde je bankomat"))
    assertEquals(Atm, q("potřebuju vybrat peníze"))
    assertEquals(ExchangeRate("EUR"), q("kolik je euro"))
    assertEquals(ExchangeRate("USD"), q("jaký je kurz dolaru"))
    assertEquals(ExchangeRate("EUR"), q("jaký je kurz"))
    assertEquals(Help, q("co umíš"))
    assertEquals(Help, q("na co se můžu zeptat"))
    assertEquals(Unknown, q("dneska je hezky"))
    assertEquals(Unknown, q(""))
  }

  @Test
  fun `chyby prepisu reci`() {
    assertEquals(Balance, q("kolik mam na uctu")) // bez diakritiky
    assertEquals(Balance, q("jakej je muj zustatek")) // hovorově
    assertEquals(Balance, q("zůstatech")) // jedna chyba v kmeni
    assertIs<Spending>(q("kolik jsem utratyla"))
    assertIs<Income>(q("přyšel důchod"))
    assertEquals(
        Balance,
        BankQuestionParser.parseBest(listOf("kolik mám na učto", "kolik mám na účtu"), today),
    )
  }

  private val answers = BankAnswers(UserProfile()) { today }
  private val data = FakeAccountData { today }

  @Test
  fun `odpovedi nad demo daty`() = runTest {
    assertEquals("Na účtu máte dvacet tři tisíc čtyři sta korun.", answers.answer(Balance, data))

    val jidlo = answers.answer(q("kolik jsem minulý měsíc utratila za jídlo"), data)
    assertTrue(jidlo.startsWith("Minulý měsíc jste za jídlo utratila "), jidlo)
    assertTrue("Nejvíc" in jidlo, jidlo)

    val posledni = answers.answer(q("co jsem naposledy platila"), data)
    assertTrue(posledni.startsWith("Naposledy jste platila: Albert šest set čtyřicet dva korun padesát haléřů, včera"), posledni)

    val o2 = answers.answer(q("kdy jsem naposledy platila O2"), data)
    assertTrue(o2.startsWith("Naposledy jste platila: O2, 15. října, tisíc dvě stě čtyřicet devět korun."), o2)

    val duchod = answers.answer(q("přišel mi důchod?"), data)
    assertTrue(duchod.startsWith("Ano. 10. listopadu vám přišlo osmnáct tisíc pět set korun, Důchod ČSSZ."), duchod)

    val ceka = answers.answer(UpcomingBills, data)
    assertTrue(ceka.startsWith("Podle minulých měsíců vás čeká:"), ceka)
    assertTrue("platíte nájem" in ceka || "O2" in ceka, ceka)

    val nic = answers.answer(q("kolik jsem dnes utratila"), data)
    assertEquals("Dnes jste nic nezaplatila.", nic)

    val nejvetsi = answers.answer(LargestExpense(BankQuestionParser.thisMonth(today)), data)
    assertTrue(nejvetsi.startsWith("Tento měsíc byla vaše největší platba nájem, devět tisíc osm set korun"), nejvetsi)
  }

  @Test
  fun `muzsky rod a kurz`() = runTest {
    val m = BankAnswers(UserProfile("Karel", feminine = false)) { today }
    assertTrue(m.answer(q("co jsem naposledy platil"), data).startsWith("Naposledy jste platil:"))
    assertEquals("Jedno euro je teď za dvacet čtyři korun třicet haléřů.", m.exchangeRate("EUR", 2_430))
    assertEquals("Kurzy teď nemám k dispozici.", m.exchangeRate("EUR", null))
  }

  @Test
  fun `kategorie transakce podle obchodnika`() {
    assertEquals(SpendCategory.FOOD, BankAnswers.categoryOf(AccountTransaction(today, -100, "ALBERT HYPERMARKET 1234")))
    assertEquals(SpendCategory.TRANSPORT, BankAnswers.categoryOf(AccountTransaction(today, -100, "Benzina Praha")))
    assertEquals(SpendCategory.TELECOM, BankAnswers.categoryOf(AccountTransaction(today, -100, "O2 Czech Republic")))
    assertEquals(SpendCategory.HEALTH, BankAnswers.categoryOf(AccountTransaction(today, -100, "Dr.Max")))
  }

  /** Hlas, který „slyší“ zadané věty (jako přepis z rozpoznávače). */
  private class TextVoice(vararg answers: String) : VoiceIO {
    private val queue = ArrayDeque(answers.toList())
    val spoken = mutableListOf<String>()

    override suspend fun tone(tone: Tone) {}

    override suspend fun speak(text: String, slow: Boolean) {
      spoken += text
    }

    override suspend fun listen(timeoutMs: Long): Heard {
      val t = queue.removeFirstOrNull() ?: return Heard(VoiceIntent.TIMEOUT)
      return IntentClassifier.classify(listOf(t))
    }

    override fun stop() {}
  }

  private fun flow(voice: VoiceIO) =
      PaymentFlow(
          photos = FakePhotoSource(),
          reader = FakePaymentQrReader { today },
          guardian = Guardian(FakePaymentHistory(today), FakeReportedAccounts(), { today }),
          voice = voice,
          authorizer = FakeAuthorizer(),
          bank = FakeBank(delayMs = 0),
          phrases = Phrases(UserProfile(), { today }),
          accountData = data,
          now = { LocalDateTime.of(today, java.time.LocalTime.NOON) },
          rates = FakeExchangeRates(),
      )

  @Test
  fun `askBank s prirozenou otazkou`() = runTest {
    val v = TextVoice("kolik jsem minulý měsíc utratila za jídlo")
    val f = flow(v)
    f.askBank()
    val a = assertIs<FlowState.BankAnswer>(f.state.value)
    assertTrue(a.text.startsWith("Minulý měsíc jste za jídlo utratila"), a.text)
  }

  @Test
  fun `askBank napoprve nerozumi a poradi priklady`() = runTest {
    val v = TextVoice("dneska je hezky", "co jsem naposledy platila")
    val f = flow(v)
    f.askBank()
    assertTrue(v.spoken.any { it.startsWith("Nerozuměla jsem. Můžete se zeptat třeba") }, v.spoken.toString())
    assertTrue(assertIs<FlowState.BankAnswer>(f.state.value).text.startsWith("Naposledy jste platila:"))
  }

  @Test
  fun `askBank kurz a napoveda`() = runTest {
    val f1 = flow(TextVoice("kolik je euro"))
    f1.askBank()
    assertEquals("Jedno euro je teď za dvacet čtyři korun třicet haléřů.", assertIs<FlowState.BankAnswer>(f1.state.value).text)
    val f2 = flow(TextVoice("co umíš"))
    f2.askBank()
    assertTrue(assertIs<FlowState.BankAnswer>(f2.state.value).text.startsWith("Můžete se mě zeptat třeba"))
  }
}
