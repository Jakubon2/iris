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
import kotlinx.coroutines.test.runTest

/** Kontrola dostatku peněz (FundsCheck) a podpis platby v bance (Bank.pay s onBankSignature). */
class FundsAndSignatureTest {
  private val today = LocalDate.of(2026, 11, 25)

  /** Banka, která chce podpis v Georgi: zavolá onBankSignature a pak zaplatí. */
  private class SigningBank(private val result: PaymentResult = PaymentResult.Paid("CS-1")) : Bank {
    var signatureRequested = 0
    val payments = mutableListOf<PaymentRequest>()

    override suspend fun pay(request: PaymentRequest): PaymentResult = pay(request) {}

    override suspend fun pay(request: PaymentRequest, onBankSignature: suspend () -> Unit): PaymentResult {
      signatureRequested++
      onBankSignature()
      if (result is PaymentResult.Paid) payments += request
      return result
    }
  }

  private fun flow(bank: Bank, voice: ConsoleVoiceIO, funds: FundsCheck? = null, approve: Boolean = true) =
      PaymentFlow(
          photos = FakePhotoSource(),
          reader = FakePaymentQrReader(DemoData.Scenario.O2) { today },
          guardian = Guardian(FakePaymentHistory(today), FakeReportedAccounts(), { today }),
          voice = voice,
          authorizer = FakeAuthorizer(approve),
          bank = bank,
          phrases = Phrases(UserProfile(), { today }),
          fundsCheck = funds,
      )

  private fun funds(answer: Boolean?) =
      object : FundsCheck {
        var calls = 0

        override suspend fun hasFunds(request: PaymentRequest): Boolean? {
          calls++
          return answer
        }
      }

  @Test
  fun `nedostatek penez - neptat se a nic nezaplatit`() = runTest {
    val voice = ConsoleVoiceIO(ArrayDeque(listOf(VoiceIntent.YES)), log = {})
    val bank = FakeBank()
    val f = flow(bank, voice, funds(false))
    f.run()
    val st = assertIs<FlowState.Failed>(f.state.value)
    assertEquals("Na účtu nemáte na tuto platbu dost peněz. Nic jsem nezaplatila.", st.message)
    assertTrue(bank.payments.isEmpty())
    assertTrue(voice.spoken.none { it.endsWith("Zaplatit?") }, "otázka se nesmí položit")
  }

  @Test
  fun `dost penez - normalni platba`() = runTest {
    val voice = ConsoleVoiceIO(ArrayDeque(listOf(VoiceIntent.YES)), log = {})
    val bank = FakeBank()
    val check = funds(true)
    val f = flow(bank, voice, check)
    f.run()
    assertIs<FlowState.Done>(f.state.value)
    assertEquals(1, check.calls)
    assertTrue(f.timings.value.any { it.phase == "kontrola zůstatku" })
  }

  @Test
  fun `nevime - pokracuje se`() = runTest {
    val voice = ConsoleVoiceIO(ArrayDeque(listOf(VoiceIntent.YES)), log = {})
    val f = flow(FakeBank(), voice, funds(null))
    f.run()
    assertIs<FlowState.Done>(f.state.value)
  }

  @Test
  fun `chyba kontroly - pokracuje se`() = runTest {
    val voice = ConsoleVoiceIO(ArrayDeque(listOf(VoiceIntent.YES)), log = {})
    val broken = object : FundsCheck { override suspend fun hasFunds(request: PaymentRequest): Boolean? = error("API spadlo") }
    val f = flow(FakeBank(), voice, broken)
    f.run()
    assertIs<FlowState.Done>(f.state.value)
  }

  @Test
  fun `podpis v Georgi - rekne potvrdte a pak zaplaceno`() = runTest {
    val voice = ConsoleVoiceIO(ArrayDeque(listOf(VoiceIntent.YES)), log = {})
    val bank = SigningBank()
    val f = flow(bank, voice)
    f.run()
    val done = assertIs<FlowState.Done>(f.state.value)
    assertEquals("CS-1", done.transactionId)
    assertEquals(1, bank.signatureRequested)
    val i = voice.spoken.indexOf("Potvrďte prosím platbu v Georgi.")
    assertTrue(i >= 0)
    assertEquals("Platba odeslána.", voice.spoken.last())
    assertTrue(i < voice.spoken.lastIndex)
  }

  @Test
  fun `podpis odmitnut - chyba s duvodem`() = runTest {
    val voice = ConsoleVoiceIO(ArrayDeque(listOf(VoiceIntent.YES)), log = {})
    val f = flow(SigningBank(PaymentResult.Rejected("Platba nebyla v Georgi potvrzena")), voice)
    f.run()
    val st = assertIs<FlowState.Failed>(f.state.value)
    assertTrue("Georgi" in st.message)
  }

  @Test
  fun `bez otisku se banka vubec nevola`() = runTest {
    val voice = ConsoleVoiceIO(ArrayDeque(listOf(VoiceIntent.YES)), log = {})
    val bank = SigningBank()
    val f = flow(bank, voice, approve = false)
    f.run()
    assertIs<FlowState.Cancelled>(f.state.value)
    assertEquals(0, bank.signatureRequested)
  }

  @Test
  fun `pomala kontrola zustatku nezdrzi otazku a plati se dal`() = runTest {
    val slow =
        object : FundsCheck {
          override suspend fun hasFunds(request: PaymentRequest): Boolean? {
            kotlinx.coroutines.delay(15_000) // první dotaz na ČS po obnově tokenu (viděno na hardwaru)
            return false
          }
        }
    val bank = SigningBank()
    val voice = ConsoleVoiceIO(ArrayDeque(listOf(VoiceIntent.YES)), log = {})
    val start = testScheduler.currentTime
    flow(bank, voice, slow).run()
    assertTrue(testScheduler.currentTime - start < 5_000, "čekalo se ${testScheduler.currentTime - start} ms")
    assertEquals(1, bank.payments.size)
  }
  @Test
  fun `otisk zamitnut - pri vete nebyla potvrzena uz neni vyzva k otisku`() = runTest {
    val console = ConsoleVoiceIO(ArrayDeque(listOf(VoiceIntent.YES)), log = {})
    lateinit var f: PaymentFlow
    var stateWhenSaid: FlowState? = null
    val voice =
        object : VoiceIO by console {
          override suspend fun speak(text: String, slow: Boolean) {
            if (text.startsWith("Platba nebyla potvrzena")) stateWhenSaid = f.state.value
            console.speak(text, slow)
          }
        }
    val bank = FakeBank()
    f =
        PaymentFlow(
            photos = FakePhotoSource(),
            reader = FakePaymentQrReader(DemoData.Scenario.O2) { today },
            guardian = Guardian(FakePaymentHistory(today), FakeReportedAccounts(), { today }),
            voice = voice,
            authorizer = FakeAuthorizer(false),
            bank = bank,
            phrases = Phrases(UserProfile(), { today }),
        )
    f.run()
    assertEquals(FlowState.Cancelled, f.state.value)
    assertEquals(FlowState.Cancelled, stateWhenSaid, "obrazovka nesmí při větě ukazovat „Přiložte prst“")
    assertTrue(bank.payments.isEmpty())
  }
}
