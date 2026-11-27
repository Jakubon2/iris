package cz.druheoci.core

import cz.druheoci.core.fake.DemoData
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
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest

class SmartFeaturesTest {
  private val today = LocalDate.of(2026, 11, 25)
  private val now = LocalDateTime.of(2026, 11, 25, 8, 30)

  // ---------- dopisy ----------

  private val cezLetter =
      """
      ČEZ Prodej, a.s.
      Duhová 1/425, 140 53 Praha 4
      Vyúčtování elektřiny za období 2025/2026
      Vážená paní,
      zasíláme vyúčtování dodávky elektřiny.
      Doplatek k úhradě: 1 200,00 Kč
      Datum splatnosti: 15.12.2026
      Variabilní symbol: 7788990011
      """.trimIndent()

  @Test
  fun `dopis od CEZ - odesilatel typ castka splatnost`() {
    val s = LetterSummarizer.summarize(cezLetter, today)!!
    assertTrue(s.startsWith("Dopis od ČEZu: vyúčtování, doplatek tisíc dvě stě korun, splatnost patnáctého prosince."), s)
  }

  @Test
  fun `dopis bez cisla uctu nabidne Georgi`() {
    val s = LetterSummarizer.summarize(cezLetter, today)!!
    assertTrue(s.endsWith("Číslo účtu jsem nenašla, zaplaťte prosím v Georgi."), s)
  }

  @Test
  fun `upominka od O2`() {
    val text = "O2 Czech Republic a.s.\nUPOMÍNKA\nNeuhradili jste fakturu po splatnosti.\nČástka k úhradě 849 Kč\nSplatnost 1.12.2026"
    val l = LetterSummarizer.parse(text)!!
    assertEquals("O2", l.sender)
    assertEquals("upomínka", l.kind)
    assertEquals(84_900L, l.amountMinor)
    assertEquals(LocalDate.of(2026, 12, 1), l.dueDate)
  }

  @Test
  fun `oznameni bez castky`() {
    val text = "Česká správa sociálního zabezpečení\nOznámení o zvýšení důchodu\nSdělujeme Vám, že od ledna se Váš důchod zvyšuje."
    val s = LetterSummarizer.summarize(text, today)!!
    assertTrue(s.startsWith("Dopis od České správy sociálního zabezpečení: oznámení."), s)
  }

  @Test
  fun `faktura s cislem uctu nese platbu`() {
    val text =
        "Instalatér Novák\nFaktura č. 2026115\nDodavatel: Instalatér Novák\nČíslo účtu: 19-4455667788/0100\nCelkem k úhradě: 3 500,00 Kč\nVariabilní symbol: 20261125\nDatum splatnosti: 9.12.2026"
    val l = LetterSummarizer.parse(text)!!
    assertNotNull(l.payment)
    assertEquals("faktura", l.kind)
    assertEquals(350_000L, l.amountMinor)
    assertTrue(!LetterSummarizer.describe(l, today).contains("Georgi"))
  }

  @Test
  fun `odesilatel z radku Odesilatel`() {
    val text = "Odesílatel: Spolek přátel Kampy\nOznámení o členském příspěvku\nČástka 300 Kč"
    assertEquals("Spolek přátel Kampy", LetterSummarizer.parse(text)!!.sender)
  }

  @Test
  fun `nahodny text neni dopis`() {
    assertNull(LetterSummarizer.parse("Mléko 1,5 % 1 l"))
    assertNull(LetterSummarizer.parse(""))
    assertNull(LetterSummarizer.parse(null))
  }

  @Test
  fun `radove cislovky dnu`() {
    assertEquals("prvního", CzechDates.dayGenitive(1))
    assertEquals("patnáctého", CzechDates.dayGenitive(15))
    assertEquals("dvacátého třetího", CzechDates.dayGenitive(23))
    assertEquals("třicátého prvního", CzechDates.dayGenitive(31))
    assertEquals("patnáctého prosince 2027", CzechDates.spoken(LocalDate.of(2027, 12, 15), today))
  }

  // ---------- cenovky ----------

  @Test
  fun `cena v eurech`() {
    val p = PriceTag.find("Pizza Margherita 24,90 €")!!
    assertEquals(PriceTag.Price("EUR", 2_490), p)
    // 24,90 € × 24,30 Kč = 605 Kč → zaokrouhleno na desítky
    // Cena z cenovky zazní taky (audit #51).
    assertEquals("Cena dvacet čtyři eur devadesát, to je asi šest set deset korun.", PriceTag.sentence(p, 2_430))
  }

  @Test
  fun `symbol pred cenou a dolary`() {
    assertEquals(PriceTag.Price("EUR", 1_500), PriceTag.find("€15"))
    assertEquals(PriceTag.Price("USD", 999), PriceTag.find("Price \$9.99"))
    assertEquals(PriceTag.Price("GBP", 1_200), PriceTag.find("£12"))
    assertEquals(PriceTag.Price("EUR", 300), PriceTag.find("3 EUR"))
  }

  @Test
  fun `zaokrouhleni pro rec`() {
    assertEquals(7_200L, PriceTag.czkMinor(PriceTag.Price("EUR", 300), 2_430)) // 72,90 → 72 Kč
    assertEquals(240_000L, PriceTag.czkMinor(PriceTag.Price("EUR", 10_000), 2_430)) // 2 430 Kč → asi 2 400 Kč
  }

  @Test
  fun `bez kurzu`() {
    assertTrue(PriceTag.sentence(PriceTag.Price("EUR", 100), null).contains("kurz teď nemám"))
    assertNull(PriceTag.find("Rohlík 4 Kč"))
  }

  // ---------- potvrzení hlasem ----------

  private fun risk(level: RiskLevel, last: Boolean = true) =
      RiskAssessment(level, if (last) PastPayment("CZ", 1, today) else null, 1, true)

  @Test
  fun `hlasem jen znamy prijemce pod limitem`() {
    val p = ConfirmPolicy(50_000)
    val req = DemoData.request(DemoData.Scenario.O2, today).copy(amountMinor = 40_000)
    assertTrue(p.voiceOnly(req, risk(RiskLevel.KNOWN)))
    assertTrue(!p.voiceOnly(req.copy(amountMinor = 50_001), risk(RiskLevel.KNOWN)))
    for (l in listOf(RiskLevel.NEW_RECIPIENT, RiskLevel.UNUSUAL_AMOUNT, RiskLevel.DUPLICATE, RiskLevel.REPORTED)) {
      assertTrue(!p.voiceOnly(req, risk(l)), l.name)
    }
    assertTrue(!ConfirmPolicy(0).voiceOnly(req, risk(RiskLevel.KNOWN)))
    assertTrue(!p.voiceOnly(req.copy(source = PaymentSource.INVOICE_TEXT), risk(RiskLevel.KNOWN)))
  }

  // ---------- ranní přehled ----------

  @Test
  fun `ranni prehled`() = runTest {
    val text = Briefing.build(UserProfile(), now, FakeAccountData { today }, stoppedThisWeek = 2)
    assertTrue(text.startsWith("Dobré ráno, Marie."), text)
    // Iris mluví v první osobě jako všude jinde (audit #53).
    assertTrue(text.contains("Tento týden jsem zastavila dvě podezřelé platby."), text)
    assertTrue(text.contains("Na účtu máte"), text)
  }

  @Test
  fun `vecerni pozdrav bez dat`() = runTest {
    val text = Briefing.build(UserProfile("Karel", false, null), now.withHour(20), null, 0)
    assertEquals("Dobrý večer, Karel.", text)
  }

  // ---------- chytré ťuknutí ----------

  /** Hlas: řekne předem daný text (nebo ticho), po zadané době. */
  private class ScriptedVoice(private val replies: ArrayDeque<String?>, private val delayMs: Long = 1_500) : VoiceIO {
    val spoken = mutableListOf<String>()

    override suspend fun tone(tone: Tone) {}

    override suspend fun speak(text: String, slow: Boolean) {
      spoken += text
    }

    override suspend fun listen(timeoutMs: Long): Heard {
      delay(delayMs)
      val r = replies.removeFirstOrNull() ?: return Heard(VoiceIntent.TIMEOUT)
      return IntentClassifier.classify(listOf(r))
    }

    override fun stop() {}
  }

  private class FixedText(private val text: String?) : TextReader {
    override suspend fun text(photo: Photo) = text
  }

  private val noQr =
      object : PaymentQrReader {
        override suspend fun read(photo: Photo) = QrResult.NoQr
      }

  private fun flow(voice: VoiceIO, reader: PaymentQrReader, text: String? = null, policy: ConfirmPolicy = ConfirmPolicy()) =
      PaymentFlow(
          photos = FakePhotoSource(),
          reader = reader,
          guardian = Guardian(FakePaymentHistory(today), FakeReportedAccounts(), { today }),
          voice = voice,
          authorizer = FakeAuthorizer(true),
          bank = FakeBank(delayMs = 10),
          phrases = Phrases(UserProfile(), { today }),
          accountData = FakeAccountData { today },
          now = { now },
          rates = FakeExchangeRates(),
          textReader = FixedText(text),
          confirmPolicy = policy,
      )

  @Test
  fun `chytre tuknuti - QR ma prednost a plati`() = runTest {
    val v = ScriptedVoice(ArrayDeque(listOf("ano")))
    val f = flow(v, FakePaymentQrReader(DemoData.Scenario.O2) { today })
    f.smart()
    assertIs<FlowState.Done>(f.state.value)
    assertTrue(v.spoken.first().startsWith("Platba"), "po ťuknutí jen tón, žádné „Moment“")
  }

  @Test
  fun `chytre tuknuti - otazka na banku`() = runTest {
    val f = flow(ScriptedVoice(ArrayDeque(listOf("kolik mám na účtu"))), noQr)
    f.smart()
    val s = assertIs<FlowState.BankAnswer>(f.state.value)
    assertTrue(s.text.startsWith("Na účtu máte"), s.text)
  }

  @Test
  fun `chytre tuknuti - dopis`() = runTest {
    val f = flow(ScriptedVoice(ArrayDeque()), noQr, cezLetter)
    f.smart()
    val s = assertIs<FlowState.Spoken>(f.state.value)
    assertEquals("Dopis", s.title)
    assertTrue(s.text.startsWith("Dopis od ČEZ"))
  }

  @Test
  fun `chytre tuknuti - cenovka`() = runTest {
    val f = flow(ScriptedVoice(ArrayDeque()), noQr, "Espresso 2,50 €")
    f.smart()
    val s = assertIs<FlowState.Spoken>(f.state.value)
    assertTrue(s.text.contains("to je asi"), s.text)
  }

  @Test
  fun `chytre tuknuti - nic`() = runTest {
    val f = flow(ScriptedVoice(ArrayDeque()), noQr, null)
    f.smart()
    val s = assertIs<FlowState.Spoken>(f.state.value)
    assertEquals("Nic nenalezeno", s.title)
  }

  @Test
  fun `mala platba hlasem bez otisku`() = runTest {
    val v = ScriptedVoice(ArrayDeque(listOf("ano")))
    val auth = FakeAuthorizer(false) // otisk by selhal – nesmí se volat
    val f =
        PaymentFlow(
            photos = FakePhotoSource(),
            reader = FakePaymentQrReader(DemoData.Scenario.O2) { today },
            guardian = Guardian(FakePaymentHistory(today), FakeReportedAccounts(), { today }),
            voice = v,
            authorizer = auth,
            bank = FakeBank(delayMs = 10),
            phrases = Phrases(UserProfile(), { today }),
            now = { now },
            confirmPolicy = ConfirmPolicy(500_000),
        )
    f.run()
    assertIs<FlowState.Done>(f.state.value)
    assertTrue(v.spoken.any { it == "Malá platba známému příjemci, potvrzeno hlasem." })
  }

  @Test
  fun `ranni prehled jako interakce`() = runTest {
    val v = ScriptedVoice(ArrayDeque())
    val f = flow(v, noQr)
    f.briefing(1)
    val s = assertIs<FlowState.Spoken>(f.state.value)
    assertEquals("Ranní přehled", s.title)
    assertTrue(v.spoken.last().contains("jednu podezřelou platbu"), v.spoken.last())
  }
}
