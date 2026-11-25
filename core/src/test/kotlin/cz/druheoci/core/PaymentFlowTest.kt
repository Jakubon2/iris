package cz.druheoci.core

import cz.druheoci.core.fake.ConsoleVoiceIO
import cz.druheoci.core.fake.DemoData
import cz.druheoci.core.fake.FakeAccountData
import cz.druheoci.core.fake.FakeActions
import cz.druheoci.core.fake.FakeAuthorizer
import cz.druheoci.core.fake.FakeBank
import cz.druheoci.core.fake.FakePaymentHistory
import cz.druheoci.core.fake.FakePaymentQrReader
import cz.druheoci.core.fake.FakePhotoSource
import cz.druheoci.core.fake.FakeReportedAccounts
import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest

class PaymentFlowTest {
  private val today = LocalDate.of(2026, 11, 25)
  private val now = LocalDateTime.of(2026, 11, 25, 13, 5)

  /** Brýle v daném stavu, fotka trvá captureMs. */
  private class TestPhotos(state: GlassesState = GlassesState.READY, private val captureMs: Long = 300) : PhotoSource {
    override val state: StateFlow<GlassesState> = MutableStateFlow(state)
    var captures = 0

    override suspend fun capture(): Photo {
      captures++
      delay(captureMs)
      return Photo(ByteArray(0), 0)
    }
  }

  private inner class Setup(
      scenario: DemoData.Scenario,
      answers: List<VoiceIntent>,
      approve: Boolean = true,
      reader: PaymentQrReader? = null,
      photos: PhotoSource = FakePhotoSource(),
      fallback: PhotoSource? = null,
      val history: FakePaymentHistory = FakePaymentHistory(today),
      clock: () -> Long = { System.currentTimeMillis() },
      profile: UserProfile = UserProfile(),
  ) {
    val voice = ConsoleVoiceIO(ArrayDeque(answers), log = {})
    val bank = FakeBank()
    val actions = FakeActions()
    val qr = FakePaymentQrReader(scenario) { today }
    val flow =
        PaymentFlow(
            photos = photos,
            reader = reader ?: qr,
            guardian = Guardian(history, FakeReportedAccounts(), { today }),
            voice = voice,
            authorizer = FakeAuthorizer(approve),
            bank = bank,
            phrases = Phrases(profile, { today }),
            fallbackPhotos = fallback,
            actions = actions,
            accountData = FakeAccountData { today },
            history = history,
            clock = clock,
            now = { now },
        )
  }

  private fun TestScope.virtualClock(): () -> Long = { testScheduler.currentTime }

  @Test
  fun `scena A - znama platba se zaplati`() = runTest {
    val s = Setup(DemoData.Scenario.O2, listOf(VoiceIntent.YES))
    s.flow.run()
    assertIs<FlowState.Done>(s.flow.state.value)
    assertEquals(1, s.bank.payments.size)
    assertEquals("Zaplaceno. Najdete to v Georgi.", s.voice.spoken.last())
    assertEquals(listOf(Tone.LISTENING, Tone.GOT_IT, Tone.SUCCESS), s.voice.tones)
  }

  @Test
  fun `scena B - varovani a ano znamena zavolat blizke, nikdy platbu`() = runTest {
    val s = Setup(DemoData.Scenario.PARKING_SCAM, listOf(VoiceIntent.YES))
    s.flow.run()
    assertEquals(FlowState.CallingContact("Lence"), s.flow.state.value)
    assertEquals(1, s.actions.calls)
    assertTrue(s.bank.payments.isEmpty())
    assertTrue(Tone.WARNING in s.voice.tones)
    assertTrue(s.flow.captions.value.any { it.warning })
    assertEquals("Volám Lence.", s.voice.spoken.last())
  }

  @Test
  fun `scena B - varovani a ne`() = runTest {
    val s = Setup(DemoData.Scenario.PARKING_SCAM, listOf(VoiceIntent.NO))
    s.flow.run()
    assertIs<FlowState.Warned>(s.flow.state.value)
    assertEquals(0, s.actions.calls)
    assertTrue(s.bank.payments.isEmpty())
    assertEquals("Dobře. Nic jsem nezaplatila.", s.voice.spoken.last())
  }

  @Test
  fun `bez blizke osoby se po varovani neposloucha`() = runTest {
    val s = Setup(DemoData.Scenario.PARKING_SCAM, emptyList(), profile = UserProfile(trustedContactDative = null))
    s.flow.run()
    assertIs<FlowState.Warned>(s.flow.state.value)
    assertTrue(s.voice.spoken.last().endsWith("Doporučuji neplatit."))
  }

  @Test
  fun `nahlaseni podvodu z varovani`() = runTest {
    val s = Setup(DemoData.Scenario.PARKING_SCAM, emptyList())
    val voice = ConsoleVoiceIO(listenDelayMs = 60_000, log = {})
    val flow =
        PaymentFlow(
            FakePhotoSource(), s.qr, Guardian(s.history, FakeReportedAccounts(), { today }), voice,
            FakeAuthorizer(), s.bank, Phrases(UserProfile(), { today }), actions = s.actions)
    val job = launch { flow.run() }
    advanceTimeBy(5_000) // čeká na odpověď „Chcete zavolat Lence?“ (hlas odpoví až za 60 s)
    assertIs<FlowState.Warned>(flow.state.value)
    flow.reportFraud()
    advanceUntilIdle()
    assertIs<FlowState.Reported>(flow.state.value)
    assertEquals(1, s.actions.reported.size)
    assertEquals("Děkuji, účet jsem nahlásila bance.", voice.spoken.last())
    assertFalse(job.isActive)
  }

  @Test
  fun `ne znamena zruseno`() = runTest {
    val s = Setup(DemoData.Scenario.HANDYMAN, listOf(VoiceIntent.NO))
    s.flow.run()
    assertIs<FlowState.Cancelled>(s.flow.state.value)
    assertTrue(s.bank.payments.isEmpty())
  }

  @Test
  fun `bez otisku se neplati`() = runTest {
    val s = Setup(DemoData.Scenario.O2, listOf(VoiceIntent.YES), approve = false)
    s.flow.run()
    assertIs<FlowState.Cancelled>(s.flow.state.value)
    assertTrue(s.bank.payments.isEmpty())
  }

  @Test
  fun `zopakuj a podrobnosti a pak ano`() = runTest {
    val s = Setup(DemoData.Scenario.O2, listOf(VoiceIntent.REPEAT, VoiceIntent.DETAILS, VoiceIntent.YES))
    s.flow.run()
    assertIs<FlowState.Done>(s.flow.state.value)
    assertTrue(s.voice.spoken.any { it.startsWith("Účet končí") })
  }

  @Test
  fun `dvakrat nejasne prepne na tlacitka`() = runTest {
    val s = Setup(DemoData.Scenario.O2, listOf(VoiceIntent.UNCLEAR, VoiceIntent.UNCLEAR))
    val job = launch { s.flow.run() }
    advanceUntilIdle()
    val st = assertIs<FlowState.Asking>(s.flow.state.value)
    assertTrue(st.buttonsOnly)
    s.flow.answer(VoiceIntent.YES)
    advanceUntilIdle()
    assertIs<FlowState.Done>(s.flow.state.value)
    job.cancel()
  }

  @Test
  fun `zadny QR kod`() = runTest {
    val reader = object : PaymentQrReader { override suspend fun read(photo: Photo) = QrResult.NoQr }
    val s = Setup(DemoData.Scenario.O2, emptyList(), reader = reader)
    s.flow.run()
    val f = assertIs<FlowState.Failed>(s.flow.state.value)
    assertTrue(f.message.startsWith("QR kód nevidím"))
  }

  @Test
  fun `QR bez castky`() = runTest {
    val req = DemoData.request(DemoData.Scenario.O2, today).copy(amountMinor = null)
    val reader = object : PaymentQrReader { override suspend fun read(photo: Photo) = QrResult.Found(req) }
    val s = Setup(DemoData.Scenario.O2, emptyList(), reader = reader)
    s.flow.run()
    assertEquals("QR kód neobsahuje částku. Zaplaťte prosím v Georgi.", (s.flow.state.value as FlowState.Failed).message)
  }

  @Test
  fun `pomale foceni rekne Moment diva se pred otazkou`() = runTest {
    val s = Setup(DemoData.Scenario.O2, listOf(VoiceIntent.YES), photos = TestPhotos(captureMs = 2_500), clock = virtualClock())
    s.flow.run()
    assertIs<FlowState.Done>(s.flow.state.value)
    val moment = s.voice.spoken.indexOf("Moment, dívám se.")
    val question = s.voice.spoken.indexOfFirst { it.startsWith("Platba tisíc") }
    assertTrue(moment in 0 until question, s.voice.spoken.toString())
    assertEquals(1, s.voice.spoken.count { it == "Moment, dívám se." })
    assertEquals(2_500L, s.flow.timings.value.first { it.phase == "fotka" }.ms)
  }

  @Test
  fun `rychle foceni nerika Moment`() = runTest {
    val s = Setup(DemoData.Scenario.O2, listOf(VoiceIntent.YES), photos = TestPhotos(captureMs = 300), clock = virtualClock())
    s.flow.run()
    assertFalse("Moment, dívám se." in s.voice.spoken)
  }

  @Test
  fun `bryle nepripojene - foti se telefonem`() = runTest {
    val glasses = TestPhotos(GlassesState.CONNECTING)
    val phone = TestPhotos()
    val s = Setup(DemoData.Scenario.O2, listOf(VoiceIntent.YES), photos = glasses, fallback = phone)
    s.flow.run()
    assertIs<FlowState.Done>(s.flow.state.value)
    assertEquals(0, glasses.captures)
    assertEquals(1, phone.captures)
    assertTrue("Brýle nejsou připojené, fotím telefonem." in s.voice.spoken)
  }

  @Test
  fun `bryle nepripojene bez zalohy - jasna chyba`() = runTest {
    val s = Setup(DemoData.Scenario.O2, emptyList(), photos = TestPhotos(GlassesState.NOT_REGISTERED))
    s.flow.run()
    val f = assertIs<FlowState.Failed>(s.flow.state.value)
    assertTrue(f.message.startsWith("Brýle nejsou připojené. Připojte je v aplikaci"))
  }

  @Test
  fun `dvoji platba - druhe zaplaceni stejne slozenky se hlida`() = runTest {
    val history = FakePaymentHistory(today)
    val first = Setup(DemoData.Scenario.O2, listOf(VoiceIntent.YES), history = history)
    first.flow.run()
    assertIs<FlowState.Done>(first.flow.state.value)

    val second = Setup(DemoData.Scenario.O2, listOf(VoiceIntent.NO), history = history)
    second.flow.run()
    assertIs<FlowState.Cancelled>(second.flow.state.value)
    val question = second.voice.spoken.first { it.startsWith("Pozor. Tuto platbu") }
    assertEquals(
        "Pozor. Tuto platbu tisíc dvě stě čtyřicet devět korun jste už zaplatila dnes v 13:05. Opravdu zaplatit znovu?",
        question)
    assertTrue(Tone.WARNING in second.voice.tones)
  }

  @Test
  fun `mereni latence`() = runTest {
    val s = Setup(DemoData.Scenario.O2, listOf(VoiceIntent.YES), clock = virtualClock())
    s.flow.run()
    val phases = s.flow.timings.value.map { it.phase }
    for (p in listOf("ťuknutí → první věta", "fotka", "čtení QR", "Strážce", "ťuknutí → otázka", "odpověď uživatele", "otisk", "banka")) {
      assertTrue(p in phases, "chybí fáze $p: $phases")
    }
    assertEquals(800L, s.flow.timings.value.first { it.phase == "banka" }.ms)
  }

  @Test
  fun `faktura z textu rekne odkud udaje jsou a konec uctu`() = runTest {
    val req = DemoData.request(DemoData.Scenario.O2, today).copy(source = PaymentSource.INVOICE_TEXT, variableSymbol = "999")
    val reader = object : PaymentQrReader { override suspend fun read(photo: Photo) = QrResult.Found(req) }
    val s = Setup(DemoData.Scenario.O2, listOf(VoiceIntent.YES), reader = reader)
    s.flow.run()
    assertIs<FlowState.Done>(s.flow.state.value)
    assertTrue("Faktura nemá QR kód, údaje jsem přečetla z textu." in s.voice.spoken)
    val q = s.voice.spoken.first { it.startsWith("Platba tisíc") }
    assertTrue("Účet končí sedm osm devět nula." in q, q)
  }

  @Test
  fun `dotaz na zustatek`() = runTest {
    val s = Setup(DemoData.Scenario.O2, listOf(VoiceIntent.BALANCE))
    s.flow.askBank()
    val a = assertIs<FlowState.BankAnswer>(s.flow.state.value)
    assertEquals("Na účtu máte dvacet tři tisíc čtyři sta korun.", a.text)
    assertEquals("demo data", a.sourceLabel)
  }

  @Test
  fun `dotaz na utratu tento mesic`() = runTest {
    val s = Setup(DemoData.Scenario.O2, listOf(VoiceIntent.SPENDING))
    s.flow.askBank()
    val a = assertIs<FlowState.BankAnswer>(s.flow.state.value)
    assertTrue(a.text.startsWith("Tento měsíc jste zaplatila "), a.text)
    assertTrue("Nejvíc" in a.text, a.text)
  }

  @Test
  fun `dotaz na banku - napoprve nerozumi, napodruhe zustatek`() = runTest {
    val s = Setup(DemoData.Scenario.O2, listOf(VoiceIntent.UNCLEAR, VoiceIntent.BALANCE))
    s.flow.askBank()
    assertIs<FlowState.BankAnswer>(s.flow.state.value)
    assertTrue(s.voice.spoken.any { it.startsWith("Nerozuměla jsem. Můžete se zeptat") }, s.voice.spoken.toString())
  }

  @Test
  fun `dotaz na banku - nerozumim`() = runTest {
    val s = Setup(DemoData.Scenario.O2, listOf(VoiceIntent.UNCLEAR, VoiceIntent.TIMEOUT))
    s.flow.askBank()
    assertIs<FlowState.Cancelled>(s.flow.state.value)
    assertTrue(s.voice.spoken.last().startsWith("Tomu nerozumím."))
  }

  @Test
  fun `pomale bryle - po 3 s vyfoti telefon`() = runTest {
    val slowGlasses = TestPhotos(GlassesState.READY, captureMs = 20_000)
    val phone = TestPhotos(GlassesState.READY, captureMs = 200)
    val s = Setup(DemoData.Scenario.O2, listOf(VoiceIntent.YES), photos = slowGlasses, fallback = phone, clock = virtualClock())
    s.flow.run()
    assertIs<FlowState.Done>(s.flow.state.value)
    assertEquals(1, phone.captures)
    assertTrue(s.flow.timings.value.any { it.phase == "brýle nestihly → telefon" && it.ms in 3_000..3_500 })
  }

  @Test
  fun `rychle bryle - telefon se nepouzije`() = runTest {
    val glasses = TestPhotos(GlassesState.READY, captureMs = 800)
    val phone = TestPhotos(GlassesState.READY, captureMs = 200)
    val s = Setup(DemoData.Scenario.O2, listOf(VoiceIntent.YES), photos = glasses, fallback = phone, clock = virtualClock())
    s.flow.run()
    assertIs<FlowState.Done>(s.flow.state.value)
    assertEquals(0, phone.captures)
  }
}
