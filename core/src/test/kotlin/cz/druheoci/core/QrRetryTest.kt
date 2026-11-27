package cz.druheoci.core

import cz.druheoci.core.fake.ConsoleVoiceIO
import cz.druheoci.core.fake.DemoData
import cz.druheoci.core.fake.FakeAccountData
import cz.druheoci.core.fake.FakeActions
import cz.druheoci.core.fake.FakeAuthorizer
import cz.druheoci.core.fake.FakeBank
import cz.druheoci.core.fake.FakePaymentHistory
import cz.druheoci.core.fake.FakePhotoSource
import cz.druheoci.core.fake.FakeReportedAccounts
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.test.runTest

/** První fotka QR nepřečte (rozmazaná) – Iris vyfotí znovu, místo „Nic jsem nenašla“. */
class QrRetryTest {
  private val today = LocalDate.of(2026, 11, 25)

  private class FlakyReader(private val failFirst: Int, private val found: PaymentRequest) : PaymentQrReader {
    var reads = 0

    override suspend fun read(photo: Photo): QrResult = if (++reads <= failFirst) QrResult.NoQr else QrResult.Found(found)
  }

  private fun flow(reader: PaymentQrReader, bank: FakeBank) =
      PaymentFlow(
          photos = FakePhotoSource(),
          reader = reader,
          guardian = Guardian(FakePaymentHistory(today), FakeReportedAccounts(), { today }),
          voice = ConsoleVoiceIO(ArrayDeque(listOf(VoiceIntent.TIMEOUT, VoiceIntent.YES)), log = {}),
          authorizer = FakeAuthorizer(true),
          bank = bank,
          phrases = Phrases(UserProfile(), { today }),
          actions = FakeActions(),
          accountData = FakeAccountData { today },
          history = FakePaymentHistory(today),
      )

  @Test
  fun `druha fotka najde QR a platba probehne`() = runTest {
    val bank = FakeBank()
    val reader = FlakyReader(1, DemoData.request(DemoData.Scenario.O2, today))
    flow(reader, bank).smart()
    assertEquals(2, reader.reads)
    assertEquals(1, bank.payments.size)
  }

  @Test
  fun `nejvys tri fotky`() = runTest {
    val reader = FlakyReader(10, DemoData.request(DemoData.Scenario.O2, today))
    flow(reader, FakeBank()).smart()
    assertEquals(PaymentFlow.QR_ATTEMPTS, reader.reads)
  }
}
