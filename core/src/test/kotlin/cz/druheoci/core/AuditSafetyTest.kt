package cz.druheoci.core

import cz.druheoci.core.fake.DemoData
import cz.druheoci.core.fake.FakeAccountData
import cz.druheoci.core.fake.FakeActions
import cz.druheoci.core.fake.FakeAuthorizer
import cz.druheoci.core.fake.FakeBank
import cz.druheoci.core.fake.FakePayeeRegistry
import cz.druheoci.core.fake.FakePaymentHistory
import cz.druheoci.core.fake.FakePaymentQrReader
import cz.druheoci.core.fake.FakePhotoSource
import cz.druheoci.core.fake.FakeReportedAccounts
import cz.druheoci.core.fake.FakeVerifiedAccounts
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

/**
 * Audit funkcí (docs/AUDIT_FUNKCI.md), skupina 1 „bezpečnost a důvěra“: #3, #6, #7, #8, #17, #18, #34, #36, #47.
 * (#2 – ukládání „Připravit demo“ – je v :app, MainViewModel.)
 */
class AuditSafetyTest {
  private val today = LocalDate.of(2026, 11, 28)

  // ---------- #3: zdvořilé zápory a zápor v nižší hypotéze ----------

  @Test
  fun `zdvorile zapory jsou NE`() {
    for (t in listOf("nezaplaťte", "neplaťte", "nezaplatím", "neplatím", "tohle neplatím", "nebudu", "nene", "neee", "Nezaplaťte to."))
        assertEquals(VoiceIntent.NO, IntentClassifier.classify(t), t)
  }

  @Test
  fun `zapor v kterekoli hypoteze vyhraje nad ANO`() {
    for (h in
        listOf(
            listOf("nezaplaťte", "zaplaťte"),
            listOf("neplaťte to", "plaťte to", "zaplaťte to"),
            listOf("nezaplatím", "zaplatit"),
            listOf("ano", "ne"),
            listOf("zaplať", "nezaplať"),
        )) {
      assertEquals(VoiceIntent.NO, IntentClassifier.classify(h).intent, h.toString())
    }
    assertEquals(VoiceIntent.CANCEL, IntentClassifier.classify(listOf("ano", "zrušit")).intent)
  }

  @Test
  fun `ANO z nizsi hypotezy neplati, kdyz nekde zazni zapor`() {
    assertEquals(VoiceIntent.UNCLEAR, IntentClassifier.classify(listOf("nevím", "ano vím")).intent)
    // Bez záporu nižší hypotéza dál pomáhá.
    assertEquals(VoiceIntent.YES, IntentClassifier.classify(listOf("hano", "ano")).intent)
    assertEquals(VoiceIntent.YES, IntentClassifier.classify(listOf("ano", "a no")).intent)
  }

  // ---------- #36: běžné „ano“ ----------

  @Test
  fun `bezne ano seniorky`() {
    for (t in listOf("jasně", "dobře", "určitě", "okej", "ok", "potvrzuju", "potvrzuji", "anoo", "Jasně, zaplať."))
        assertEquals(VoiceIntent.YES, IntentClassifier.classify(t), t)
  }

  @Test
  fun `bezne ano se zaporem neni ano`() {
    for (t in listOf("ne, dobře", "určitě ne", "jasně že ne", "dobře, nezaplaťte", "okej, neplaťte"))
        assertEquals(VoiceIntent.NO, IntentClassifier.classify(t), t)
  }

  // ---------- #17 a #47: nabídka zavolat blízké osobě ----------

  private fun heard(vararg texts: String) = IntentClassifier.classify(texts.toList())

  @Test
  fun `odmitnuti hovoru nevola`() {
    for (h in
        listOf(
            listOf("ne, zavolám jí sama"),
            listOf("nechci volat"),
            listOf("nechci nikomu volat"),
            listOf("ne volej"),
            listOf("ne, já jí zavolám"),
            listOf("ano ale nevolej"),
            listOf("už jsem volala"),
            listOf("nevolej", "ne volej"),
            listOf("zavolej", "nevolej"),
            listOf("co prosím"),
            listOf("lenost"),
        )) {
      assertFalse(CallIntent.wants(IntentClassifier.classify(h), "Lence"), h.toString())
    }
  }

  @Test
  fun `zavolej bance nevola Lence`() {
    for (t in listOf("zavolej bance", "zavolejte do banky", "zavolat bance"))
        assertEquals(CallIntent.Decision.BANK, CallIntent.decide(heard(t), "Lence"), t)
  }

  @Test
  fun `kratky souhlas k hovoru vola`() {
    for (t in listOf("jasně", "dobře", "okej", "ok", "prosím", "určitě", "ano prosím", "zavolej Lence", "Lenku", "ano"))
        assertTrue(CallIntent.wants(heard(t), "Lence"), t)
  }

  private class TextVoice(private val replies: ArrayDeque<String?>) : VoiceIO {
    val spoken = mutableListOf<String>()
    val privateSpoken = mutableListOf<String>()

    override suspend fun tone(tone: Tone) {}

    override suspend fun speak(text: String, slow: Boolean) {
      spoken += text
    }

    override suspend fun speakPrivate(text: String, slow: Boolean) {
      spoken += text
      privateSpoken += text
    }

    override suspend fun listen(timeoutMs: Long): Heard {
      val r = replies.removeFirstOrNull() ?: return Heard(VoiceIntent.TIMEOUT)
      return IntentClassifier.classify(listOf(r))
    }

    override fun stop() {}
  }

  private class FixedText(private val text: String?) : TextReader {
    override suspend fun text(photo: Photo) = text
  }

  private class Counting(private val approve: Boolean = true) : Authorizer {
    var calls = 0

    override suspend fun authorize(request: PaymentRequest): Boolean {
      calls++
      return approve
    }
  }

  private fun flow(
      voice: VoiceIO,
      reader: PaymentQrReader = FakePaymentQrReader(DemoData.Scenario.PARKING_SCAM) { today },
      actions: FakeActions = FakeActions(),
      text: String? = null,
      authorizer: Authorizer = FakeAuthorizer(true),
      bank: FakeBank = FakeBank(delayMs = 0),
  ) =
      PaymentFlow(
          photos = FakePhotoSource(),
          reader = reader,
          guardian = Guardian(FakePaymentHistory(today), FakeReportedAccounts(), { today }, FakeVerifiedAccounts(), FakePayeeRegistry()),
          voice = voice,
          authorizer = authorizer,
          bank = bank,
          phrases = Phrases(UserProfile(), { today }),
          actions = actions,
          accountData = FakeAccountData { today },
          history = FakePaymentHistory(today),
          textReader = text?.let { FixedText(it) },
          now = { today.atTime(10, 0) },
      )

  @Test
  fun `scena B - ne zavolam ji sama nevola`() = runTest {
    val actions = FakeActions()
    val v = TextVoice(ArrayDeque(listOf("ne, zavolám jí sama")))
    flow(v, actions = actions).run()
    assertEquals(0, actions.calls)
  }

  @Test
  fun `scena B - zavolej bance poradi cislo z karty a nevola`() = runTest {
    val actions = FakeActions()
    val v = TextVoice(ArrayDeque(listOf("zavolej bance")))
    val f = flow(v, actions = actions)
    f.run()
    assertEquals(0, actions.calls)
    assertEquals("Zavolejte bance sami, na číslo ze zadní strany karty.", v.spoken.last())
    assertFalse(f.state.value is FlowState.CallingContact)
  }

  @Test
  fun `scena B - jasne vola`() = runTest {
    val actions = FakeActions()
    flow(TextVoice(ArrayDeque(listOf("jasně"))), actions = actions).run()
    assertEquals(1, actions.calls)
  }

  // ---------- #6: ConfirmPolicy ----------

  private val o2 = DemoData.request(DemoData.Scenario.O2, today)
  private val past = PastPayment(DemoData.O2_IBAN, 124_900, today.minusMonths(1))

  private fun known(nameCheck: NameCheck? = null) =
      RiskAssessment(RiskLevel.KNOWN, past, 124_900, true, null, null, nameCheck)

  @Test
  fun `hlasem jen v korunach a se sedicim jmenem`() {
    val p = ConfirmPolicy(200_000)
    assertTrue(p.voiceOnly(o2, known()))
    assertTrue(p.voiceOnly(o2, known(NameCheck(NameMatch.MATCH))))
    assertFalse(p.voiceOnly(o2.copy(currency = "EUR", amountMinor = 150_000), known()), "cizí měna")
    assertFalse(p.voiceOnly(o2.copy(recipientName = "Petr Novák"), known(NameCheck(NameMatch.NO_MATCH))), "jméno nesedí")
    assertFalse(p.voiceOnly(o2, known(NameCheck(NameMatch.UNAVAILABLE))), "registr nedostupný")
  }

  // ---------- #7: před otiskem nikdy neověřené jméno z QR ----------

  private val phrases = Phrases(UserProfile(), { today })

  @Test
  fun `podpis u nesediciho jmena rika konec uctu, ne jmeno`() {
    val spoofed = o2.copy(recipientName = "Petr Novák")
    val risk = known(NameCheck(NameMatch.NO_MATCH))
    val q = phrases.question(spoofed, risk)
    assertFalse("Petr Novák" in q, q)
    assertTrue("končí" in q, q)
    val b = phrases.beforeBiometric(spoofed, risk)
    assertFalse("Petr Novák" in b, b)
    assertTrue(b.startsWith("Podepisujete tisíc dvě stě čtyřicet devět korun na účet, který končí"), b)
    assertFalse("Petr Novák" in phrases.pullOutPhone(spoofed, risk))
  }

  @Test
  fun `podpis u noveho neovereneho prijemce nerika jmeno`() {
    val req = DemoData.request(DemoData.Scenario.HANDYMAN, today)
    val risk = RiskAssessment(RiskLevel.NEW_RECIPIENT, null, null, false, null, null, null)
    val b = phrases.beforeBiometric(req, risk)
    assertFalse("Instalatér" in b, b)
    assertTrue("končí" in b, b)
  }

  @Test
  fun `scena A - overene jmeno zustava, veta s nahravkou se nemeni`() {
    assertEquals(
        "Podepisujete tisíc dvě stě čtyřicet devět korun pro O2. Přiložte prst k telefonu.",
        phrases.beforeBiometric(o2, known(NameCheck(NameMatch.MATCH))))
  }

  @Test
  fun `tok - znamy ucet s cizim jmenem nikde nerika to jmeno`() = runTest {
    val spoofed = o2.copy(recipientName = "Petr Novák")
    val reader =
        object : PaymentQrReader {
          override suspend fun read(photo: Photo) = QrResult.Found(spoofed)
        }
    val v = TextVoice(ArrayDeque(listOf("ano")))
    val f = flow(v, reader = reader)
    f.run()
    assertIs<FlowState.Done>(f.state.value)
    assertTrue(v.spoken.none { "Petr Novák" in it }, v.spoken.toString())
  }

  // ---------- #8: Podrobnosti nesmí odporovat „Jméno odpovídá účtu“ ----------

  @Test
  fun `podrobnosti podle overeni jmena`() {
    val handyman = DemoData.request(DemoData.Scenario.HANDYMAN, today)
    val match = RiskAssessment(RiskLevel.NEW_RECIPIENT, null, null, false, null, null, NameCheck(NameMatch.MATCH))
    val q = phrases.question(handyman, match)
    val d = phrases.details(handyman, match)
    assertTrue("Jméno odpovídá účtu" in q, q)
    assertFalse("neověřuje" in d, d)
    assertTrue("odpovídá majiteli účtu" in d, d)

    val noMatch = known(NameCheck(NameMatch.NO_MATCH))
    assertTrue("nesedí" in phrases.details(o2.copy(recipientName = "Petr Novák"), noMatch))
    // Bez ověření dřívější věta.
    assertTrue("neověřuje" in phrases.details(handyman))
  }

  @Test
  fun `podrobnosti ctou splatnost slovy`() {
    val d = phrases.details(o2, known(NameCheck(NameMatch.MATCH)))
    assertTrue("Splatnost ${CzechDates.spoken(o2.dueDate!!, today)}." in d, d)
  }

  // ---------- #18: skutečný QR na podvodném dopisu ----------

  private val scamLetter =
      "Vážená klientko, kvůli útoku na vaše konto převeďte úspory na bezpečný účet. " +
          "Použijte přiložený QR kód. Bezpečnostní oddělení banky"

  @Test
  fun `podvodny dopis se skutecnym QR varuje a nenabidne platbu`() = runTest {
    val auth = Counting()
    val bank = FakeBank(delayMs = 0)
    // Na nabídku hovoru nic neřekne (timeout) – zůstane varování.
    val v = TextVoice(ArrayDeque())
    val f = flow(v, reader = FakePaymentQrReader(DemoData.Scenario.HANDYMAN) { today }, text = scamLetter, authorizer = auth, bank = bank)
    f.smart()
    assertIs<FlowState.ScamText>(f.state.value)
    assertEquals(0, auth.calls)
    assertTrue(bank.payments.isEmpty())
    assertTrue(v.spoken.none { "Zaplatit?" in it }, v.spoken.toString())
  }

  @Test
  fun `scena A - bezna faktura O2 s webem dal plati`() = runTest {
    // První poslech patří chytrému ťuknutí (ticho), druhý otázce „Zaplatit?“.
    val v = TextVoice(ArrayDeque(listOf(null, "ano")))
    val f =
        flow(
            v,
            reader = FakePaymentQrReader(DemoData.Scenario.O2) { today },
            text = "O2 Czech Republic a.s. Vyúčtování služeb za listopad. Celkem k úhradě 1 249,00 Kč. Více na www.o2.cz",
        )
    f.smart()
    assertIs<FlowState.Done>(f.state.value)
  }

  // ---------- #34: text z fotky nikdy do online hlasu ----------

  @Test
  fun `precteny text z fotky jde jen soukrome`() = runTest {
    val v = TextVoice(ArrayDeque())
    val f =
        flow(
            v,
            reader = object : PaymentQrReader {
              override suspend fun read(photo: Photo) = QrResult.NoQr
            },
            text = "Vložte kartu.\nZadejte PIN.\nVyberte částku.",
        )
    f.smart()
    val s = assertIs<FlowState.Spoken>(f.state.value)
    assertTrue(s.text in v.privateSpoken, v.privateSpoken.toString())
  }

  @Test
  fun `pevne vety platby nejsou soukrome, jmeno z QR ano`() = runTest {
    val v = TextVoice(ArrayDeque(listOf("ano")))
    val f = flow(v, reader = FakePaymentQrReader(DemoData.Scenario.O2) { today })
    f.run()
    assertIs<FlowState.Done>(f.state.value)
    assertFalse(phrases.paid in v.privateSpoken)
    assertTrue(v.privateSpoken.isNotEmpty() && v.privateSpoken.all { "O2" in it }, v.privateSpoken.toString())
  }

  @Test
  fun `vychozi speakPrivate vola speak`() = runTest {
    val spoken = mutableListOf<String>()
    val voice =
        object : VoiceIO {
          override suspend fun tone(tone: Tone) {}

          override suspend fun speak(text: String, slow: Boolean) {
            spoken += text
          }

          override suspend fun listen(timeoutMs: Long) = Heard(VoiceIntent.TIMEOUT)

          override fun stop() {}
        }
    voice.speakPrivate("Ahoj.")
    assertEquals(listOf("Ahoj."), spoken)
  }
}
