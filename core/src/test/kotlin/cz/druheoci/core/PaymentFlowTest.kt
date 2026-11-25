package cz.druheoci.core

import cz.druheoci.core.fake.ConsoleVoiceIO
import cz.druheoci.core.fake.DemoData
import cz.druheoci.core.fake.FakeAuthorizer
import cz.druheoci.core.fake.FakeBank
import cz.druheoci.core.fake.FakePaymentHistory
import cz.druheoci.core.fake.FakePaymentQrReader
import cz.druheoci.core.fake.FakePhotoSource
import cz.druheoci.core.fake.FakeReportedAccounts
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest

class PaymentFlowTest {
  private val today = LocalDate.of(2026, 11, 25)

  private class Setup(
      scenario: DemoData.Scenario,
      answers: List<VoiceIntent>,
      today: LocalDate,
      approve: Boolean = true,
      reader: PaymentQrReader? = null,
  ) {
    val voice = ConsoleVoiceIO(ArrayDeque(answers), log = {})
    val bank = FakeBank()
    val authorizer = FakeAuthorizer(approve)
    val flow =
        PaymentFlow(
            photos = FakePhotoSource(),
            reader = reader ?: FakePaymentQrReader(scenario) { today },
            guardian = Guardian(FakePaymentHistory(today), FakeReportedAccounts(), { today }),
            voice = voice,
            authorizer = authorizer,
            bank = bank,
            phrases = Phrases(UserProfile(), { today }),
        )
  }

  @Test
  fun `scena A - znama platba se zaplati`() = runTest {
    val s = Setup(DemoData.Scenario.O2, listOf(VoiceIntent.YES), today)
    s.flow.run()
    assertIs<FlowState.Done>(s.flow.state.value)
    assertEquals(1, s.bank.payments.size)
    assertEquals("Zaplaceno. Najdete to v Georgi.", s.voice.spoken.last())
    assertEquals(listOf(Tone.LISTENING, Tone.GOT_IT, Tone.SUCCESS), s.voice.tones)
  }

  @Test
  fun `scena B - nahlaseny ucet se nikdy nezaplati`() = runTest {
    val s = Setup(DemoData.Scenario.PARKING_SCAM, listOf(VoiceIntent.YES), today)
    s.flow.run()
    assertIs<FlowState.Warned>(s.flow.state.value)
    assertTrue(s.bank.payments.isEmpty())
    assertTrue(Tone.WARNING in s.voice.tones)
    assertTrue(s.flow.captions.value.last().warning)
  }

  @Test
  fun `ne znamena zruseno`() = runTest {
    val s = Setup(DemoData.Scenario.HANDYMAN, listOf(VoiceIntent.NO), today)
    s.flow.run()
    assertIs<FlowState.Cancelled>(s.flow.state.value)
    assertTrue(s.bank.payments.isEmpty())
  }

  @Test
  fun `bez otisku se neplati`() = runTest {
    val s = Setup(DemoData.Scenario.O2, listOf(VoiceIntent.YES), today, approve = false)
    s.flow.run()
    assertIs<FlowState.Cancelled>(s.flow.state.value)
    assertTrue(s.bank.payments.isEmpty())
  }

  @Test
  fun `zopakuj a podrobnosti a pak ano`() = runTest {
    val s = Setup(DemoData.Scenario.O2, listOf(VoiceIntent.REPEAT, VoiceIntent.DETAILS, VoiceIntent.YES), today)
    s.flow.run()
    assertIs<FlowState.Done>(s.flow.state.value)
    assertTrue(s.voice.spoken.any { it.startsWith("Účet končí") })
  }

  @Test
  fun `dvakrat nejasne prepne na tlacitka`() = runTest {
    val s = Setup(DemoData.Scenario.O2, listOf(VoiceIntent.UNCLEAR, VoiceIntent.UNCLEAR), today)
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
    val s = Setup(DemoData.Scenario.O2, emptyList(), today, reader = reader)
    s.flow.run()
    val f = assertIs<FlowState.Failed>(s.flow.state.value)
    assertTrue(f.message.startsWith("QR kód nevidím"))
  }

  @Test
  fun `QR bez castky`() = runTest {
    val req = DemoData.request(DemoData.Scenario.O2, today).copy(amountMinor = null)
    val reader = object : PaymentQrReader { override suspend fun read(photo: Photo) = QrResult.Found(req) }
    val s = Setup(DemoData.Scenario.O2, emptyList(), today, reader = reader)
    s.flow.run()
    assertEquals("QR kód neobsahuje částku. Zaplaťte prosím v Georgi.", (s.flow.state.value as FlowState.Failed).message)
  }
}
