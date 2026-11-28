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
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

/** Tlačítko v režimu Kamera telefonu: rovnou kamera – bez poslechu, bez „Moment.“ a „Moment, dívám se.“. */
class SmartNoListenTest {
  private val today = LocalDate.of(2026, 11, 25)

  private class Reader(private val found: PaymentRequest) : PaymentQrReader {
    override suspend fun read(photo: Photo): QrResult = QrResult.Found(found)
  }

  @Test
  fun `bez poslechu jde rovnou na fotku a prvni odpoved patri otazce Zaplatit`() = runTest {
    val lines = mutableListOf<String>()
    val bank = FakeBank()
    val phrases = Phrases(UserProfile(), { today })
    val flow =
        PaymentFlow(
            photos = FakePhotoSource(),
            reader = Reader(DemoData.request(DemoData.Scenario.O2, today)),
            guardian = Guardian(FakePaymentHistory(today), FakeReportedAccounts(), { today }),
            // Jediné „ano“: kdyby tok poslouchal při fotce, spotřeboval by ho a platba by neproběhla.
            voice = ConsoleVoiceIO(ArrayDeque(listOf(VoiceIntent.YES)), log = { lines += it }),
            authorizer = FakeAuthorizer(true),
            bank = bank,
            phrases = phrases,
            actions = FakeActions(),
            accountData = FakeAccountData { today },
            history = FakePaymentHistory(today),
        )
    flow.smart(listen = false)
    assertEquals(1, bank.payments.size)
    assertTrue(lines.none { phrases.moment.isNotBlank() && it.contains(phrases.moment) && !it.contains("Zaplat") }, lines.toString())
    assertTrue(lines.none { it.contains(phrases.working) }, lines.toString())
  }
}
