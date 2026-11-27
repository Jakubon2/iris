package cz.druheoci.core

import cz.druheoci.core.fake.DemoData
import cz.druheoci.core.fake.FakeAccountData
import cz.druheoci.core.fake.FakeActions
import cz.druheoci.core.fake.FakeAuthorizer
import cz.druheoci.core.fake.FakeBank
import cz.druheoci.core.fake.FakePaymentHistory
import cz.druheoci.core.fake.FakeReportedAccounts
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout

/** Audit funkcí, skupina 2 „konverzace“ (docs/AUDIT_FUNKCI.md #4, #9, #38, #46, #50, #33). */
class AuditConversationTest {
  private val today = LocalDate.of(2026, 11, 25)

  /** Hlas podle scénáře: text → IntentClassifier, null = ticho (TIMEOUT po celé době poslechu). */
  private class ScriptVoice(vararg replies: String?) : VoiceIO {
    private val replies = ArrayDeque(replies.toList())
    val spoken = mutableListOf<String>()
    val spokenAt = mutableListOf<Pair<Long, String>>()
    var now: () -> Long = { 0 }

    override suspend fun tone(tone: Tone) {}

    override suspend fun speak(text: String, slow: Boolean) {
      spoken += text
      spokenAt += now() to text
      delay(500)
    }

    override suspend fun listen(timeoutMs: Long): Heard {
      if (replies.isEmpty()) {
        delay(timeoutMs)
        return Heard(VoiceIntent.TIMEOUT)
      }
      val r = replies.removeFirst()
      if (r == null) {
        delay(timeoutMs)
        return Heard(VoiceIntent.TIMEOUT)
      }
      delay(1_000)
      return IntentClassifier.classify(listOf(r))
    }

    override fun stop() {}
  }

  private class SlowPhotos(private val ms: Long) : PhotoSource {
    override val state: StateFlow<GlassesState> = MutableStateFlow(GlassesState.READY)

    override suspend fun capture(): Photo {
      delay(ms)
      return Photo(ByteArray(0), 0)
    }
  }

  private inner class Setup(
      scope: TestScope,
      vararg replies: String?,
      scenario: DemoData.Scenario = DemoData.Scenario.O2,
      reader: PaymentQrReader? = null,
      text: String? = null,
      captureMs: Long = 300,
  ) {
    val voice = ScriptVoice(*replies).also { v -> v.now = { scope.testScheduler.currentTime } }
    val bank = FakeBank(delayMs = 10)
    val actions = FakeActions()
    val flow =
        PaymentFlow(
            photos = SlowPhotos(captureMs),
            reader = reader ?: object : PaymentQrReader {
              override suspend fun read(photo: Photo) = QrResult.Found(DemoData.request(scenario, today))
            },
            guardian = Guardian(FakePaymentHistory(today), FakeReportedAccounts(), { today }),
            voice = voice,
            authorizer = FakeAuthorizer(true),
            bank = bank,
            phrases = Phrases(UserProfile(trustedContactDative = "Lence"), { today }),
            actions = actions,
            accountData = FakeAccountData { today },
            clock = { scope.testScheduler.currentTime },
            now = { LocalDateTime.of(today, LocalTime.NOON) },
            textReader = text?.let { t -> object : TextReader { override suspend fun text(photo: Photo) = t } },
        )
  }

  // ---------- #4: nejasné odpovědi a ticho ----------

  @Test
  fun `4 - po dvou nejasnych odpovedich hlas dal posloucha`() = runTest {
    val s = Setup(this, "hm", null, "ano")
    withTimeout(120_000) { s.flow.run() }
    assertIs<FlowState.Done>(s.flow.state.value)
    assertEquals(1, s.bank.payments.size)
  }

  @Test
  fun `4 - ticho neni nejasna odpoved - jen znovu otazka`() = runTest {
    val s = Setup(this, null, "ano")
    withTimeout(120_000) { s.flow.run() }
    assertIs<FlowState.Done>(s.flow.state.value)
    assertFalse(s.voice.spoken.any { it == Phrases(UserProfile()).onlyYesNo }, s.voice.spoken.toString())
  }

  @Test
  fun `4 - dlouhe ticho zrusi platbu a rekne ze se nic nezaplatilo`() = runTest {
    val s = Setup(this) // nikdo nic neříká
    val t0 = testScheduler.currentTime
    withTimeout(120_000) { s.flow.run() }
    assertIs<FlowState.Cancelled>(s.flow.state.value)
    assertTrue(s.bank.payments.isEmpty())
    assertTrue("nic se nezaplatilo" in s.voice.spoken.last().lowercase(), s.voice.spoken.last())
    assertTrue(testScheduler.currentTime - t0 < 40_000, "trvalo ${testScheduler.currentTime - t0} ms")
  }

  @Test
  fun `4 - porad nejasne - po case zrusi s jasnou vetou`() = runTest {
    val s = Setup(this, "hm", "hm", "hm", "hm", "hm", "hm", "hm", "hm")
    withTimeout(120_000) { s.flow.run() }
    assertIs<FlowState.Cancelled>(s.flow.state.value)
    assertTrue("nic se nezaplatilo" in s.voice.spoken.last().lowercase(), s.voice.spoken.last())
  }

  @Test
  fun `4 - tlacitko funguje i po nejasnych odpovedich`() = runTest {
    val s = Setup(this, "hm", "hm", null, null, null)
    val job = launch { s.flow.run() }
    advanceTimeBy(9_000)
    s.flow.answer(VoiceIntent.YES)
    advanceUntilIdle()
    assertIs<FlowState.Done>(s.flow.state.value)
    job.cancel()
  }

  // ---------- #9: otázky během „Zaplatit?“ ----------

  @Test
  fun `9 - kolik to je - rekne castku a zepta se znovu`() = runTest {
    val s = Setup(this, "kolik to je", "ano")
    withTimeout(120_000) { s.flow.run() }
    assertIs<FlowState.Done>(s.flow.state.value)
    val answer = s.voice.spoken.first { "tisíc dvě stě čtyřicet devět" in it && "končí" in it }
    assertTrue(answer.endsWith("?"), answer)
    assertFalse(s.voice.spoken.contains(Phrases(UserProfile()).onlyYesNo))
  }

  @Test
  fun `9 - komu a kam - konec uctu, nikdy komu patri`() = runTest {
    for (q in listOf("komu", "komu to platím", "kam to jde", "co je to za účet")) {
      val s = Setup(this, q, "ne")
      withTimeout(120_000) { s.flow.run() }
      assertIs<FlowState.Cancelled>(s.flow.state.value)
      val answer = s.voice.spoken.first { "končí" in it && "Zaplatit" in it && it != s.voice.spoken.first() }
      assertFalse("patří" in answer, answer)
      assertFalse(s.voice.spoken.contains(Phrases(UserProfile()).onlyYesNo), "$q: ${s.voice.spoken}")
    }
  }

  @Test
  fun `9 - jo ale kolik to je neni ano`() = runTest {
    for (q in listOf("jo ale kolik to je", "jo a komu to jde", "ano kolik to stojí")) {
      val s = Setup(this, q, "ne")
      withTimeout(120_000) { s.flow.run() }
      assertTrue(s.bank.payments.isEmpty(), q)
      assertIs<FlowState.Cancelled>(s.flow.state.value)
    }
  }

  @Test
  fun `9 - pockej - pocka, nepocita se jako nejasne a neni ano`() = runTest {
    for (q in listOf("počkej", "počkejte chvilku", "ano počkejte chvilku", "moment")) {
      val s = Setup(this, q, "ano")
      withTimeout(120_000) { s.flow.run() }
      assertIs<FlowState.Done>(s.flow.state.value)
      assertTrue(s.voice.spoken.any { "počkám" in it.lowercase() }, "$q: ${s.voice.spoken}")
      assertFalse(s.voice.spoken.contains(Phrases(UserProfile()).onlyYesNo), q)
    }
    // „počkej ano“ samo nezaplatí – po počkání musí přijít ano.
    val s = Setup(this, "počkej ano", "ne")
    withTimeout(120_000) { s.flow.run() }
    assertTrue(s.bank.payments.isEmpty())
  }

  @Test
  fun `9 - ne ma prednost pred otazkou`() = runTest {
    val s = Setup(this, "ne, kolik to je")
    withTimeout(120_000) { s.flow.run() }
    assertIs<FlowState.Cancelled>(s.flow.state.value)
    assertTrue(s.bank.payments.isEmpty())
  }

  // ---------- #46: zakončení po varování před SMS ----------

  private val scamSms = "Vase zasilka ceka na doplatek 35 Kc. Zaplatte do 24 hodin na http://ceska-posta-doplatek.top/platba"

  private fun noQr() = object : PaymentQrReader { override suspend fun read(photo: Photo) = QrResult.NoQr }

  @Test
  fun `46 - SMS varovani a ne - zaverecna veta`() = runTest {
    val s = Setup(this, null, "ne", reader = noQr(), text = scamSms)
    withTimeout(120_000) { s.flow.smart() }
    assertIs<FlowState.ScamText>(s.flow.state.value)
    assertEquals(Phrases(UserProfile()).scamTextDeclined, s.voice.spoken.last())
  }

  @Test
  fun `46 - SMS varovani a ticho - zaverecna veta bez Dobre`() = runTest {
    val s = Setup(this, null, null, null, reader = noQr(), text = scamSms)
    withTimeout(120_000) { s.flow.smart() }
    assertEquals(Phrases(UserProfile()).scamTextDeclined.removePrefix("Dobře. "), s.voice.spoken.last())
  }

  @Test
  fun `46 - nahlaseny ucet a ticho - bez Dobre`() = runTest {
    val reported = FakeReportedAccounts()
    val voice = ScriptVoice(null, null).also { v -> v.now = { testScheduler.currentTime } }
    val flow =
        PaymentFlow(
            photos = SlowPhotos(300),
            reader = object : PaymentQrReader {
              override suspend fun read(photo: Photo) = QrResult.Found(DemoData.request(DemoData.Scenario.PARKING_SCAM, today))
            },
            guardian = Guardian(FakePaymentHistory(today), reported, { today }),
            voice = voice,
            authorizer = FakeAuthorizer(true),
            bank = FakeBank(delayMs = 10),
            phrases = Phrases(UserProfile(trustedContactDative = "Lence"), { today }),
            clock = { testScheduler.currentTime },
        )
    withTimeout(120_000) { flow.run() }
    assertIs<FlowState.Warned>(flow.state.value)
    assertEquals("Nic jsem nezaplatila.", voice.spoken.last())
  }

  // ---------- #33: CallingContact ví, po jakém varování se volá ----------

  @Test
  fun `33 - volani po SMS nese puvod varovani`() = runTest {
    val s = Setup(this, null, "ano", reader = noQr(), text = scamSms)
    withTimeout(120_000) { s.flow.smart() }
    val st = assertIs<FlowState.CallingContact>(s.flow.state.value)
    assertEquals(WarningKind.SCAM_TEXT, st.after)
  }

  // ---------- #38: opakované focení nesmí natáhnout ticho ----------

  @Test
  fun `38 - pomala fotka - odpoved do rozpoctu a Divam se jen jednou`() = runTest {
    for (ms in listOf(2_000L, 2_500L, 4_500L)) {
      val s = Setup(this, reader = noQr(), captureMs = ms)
      val t0 = testScheduler.currentTime
      withTimeout(120_000) { s.flow.smart() }
      val p = Phrases(UserProfile())
      val at = s.voice.spokenAt.first { it.second == p.nothingFound }.first - t0
      assertTrue(at <= PaymentFlow.QR_RETRY_BUDGET_MS + 1_000, "foto $ms ms: odpověď až v $at ms")
      assertEquals(1, s.voice.spoken.count { it == p.working }, "foto $ms ms: ${s.voice.spoken}")
    }
  }

  // ---------- #50: terminál po schválení / zamítnutí ----------

  @Test
  fun `50 - terminal schvaleno a zamitnuto - bez rady prilozte kartu`() = runTest {
    val approved = Setup(this, reader = noQr(), text = "ČÁSTKA 1 249,00 Kč\nSCHVÁLENO\nDěkujeme")
    withTimeout(120_000) { approved.flow.smart() }
    val a = approved.voice.spoken.last()
    assertTrue("schválen" in a, a)
    assertFalse("přiložte kartu" in a, a)

    val declined = Setup(this, reader = noQr(), text = "1 249,00 Kč\nZAMÍTNUTO")
    withTimeout(120_000) { declined.flow.smart() }
    val d = declined.voice.spoken.last()
    assertTrue("zamítnut" in d, d)
    assertFalse("přiložte kartu" in d, d)
  }
}
