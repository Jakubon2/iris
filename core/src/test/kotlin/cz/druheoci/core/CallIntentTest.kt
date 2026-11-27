package cz.druheoci.core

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
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

/** Po varování: „zavolat Lence“ musí opravdu volat (dřív jen „ano“). */
class CallIntentTest {
  private val today = LocalDate.of(2026, 11, 25)

  private fun heard(vararg texts: String) = IntentClassifier.classify(texts.toList())

  @Test
  fun `zavolat Lence a podobne vety chteji hovor`() {
    for (t in listOf("zavolat Lence", "zavolej Lence", "Zavolejte jí", "jo zavolej", "ano", "Lence", "volej Lenku", "ano, zavolat")) {
      assertTrue(CallIntent.wants(heard(t), "Lence"), t)
    }
  }

  @Test
  fun `odmitnuti a nejasne nevolaji`() {
    for (t in listOf("ne", "nevolej", "ne, nevolejte", "nechci", "nic", "co prosím")) {
      assertFalse(CallIntent.wants(heard(t), "Lence"), t)
    }
  }

  private class TextVoice(private val replies: ArrayDeque<String?>) : VoiceIO {
    val spoken = mutableListOf<String>()

    override suspend fun tone(tone: Tone) {}

    override suspend fun speak(text: String, slow: Boolean) {
      spoken += text
    }

    override suspend fun listen(timeoutMs: Long): Heard {
      val r = replies.removeFirstOrNull() ?: return Heard(VoiceIntent.TIMEOUT)
      return IntentClassifier.classify(listOf(r))
    }

    override fun stop() {}
  }

  private fun flow(vararg replies: String?): Triple<PaymentFlow, FakeActions, TextVoice> {
    val voice = TextVoice(ArrayDeque(replies.toList()))
    val actions = FakeActions()
    val f =
        PaymentFlow(
            photos = FakePhotoSource(),
            reader = FakePaymentQrReader(DemoData.Scenario.PARKING_SCAM) { today },
            guardian = Guardian(FakePaymentHistory(today), FakeReportedAccounts(), { today }),
            voice = voice,
            authorizer = FakeAuthorizer(true),
            bank = FakeBank(),
            phrases = Phrases(UserProfile(), { today }),
            actions = actions,
            accountData = FakeAccountData { today },
            history = FakePaymentHistory(today),
        )
    return Triple(f, actions, voice)
  }

  @Test
  fun `scena B - zavolat Lence hlasem opravdu vola`() = runTest {
    val (f, actions, voice) = flow("zavolat Lence")
    f.run()
    assertEquals(1, actions.calls)
    assertEquals(FlowState.CallingContact("Lence"), f.state.value)
    assertEquals("Volám Lence.", voice.spoken.last())
  }

  @Test
  fun `scena B - nejasna odpoved, Iris se zepta znovu a pak vola`() = runTest {
    val (f, actions, voice) = flow("hmm", "ano")
    f.run()
    assertTrue(voice.spoken.any { it.startsWith("Mám zavolat Lence?") })
    assertEquals(1, actions.calls)
  }

  @Test
  fun `scena B - ne nevola a nikdy neplati`() = runTest {
    val (f, actions, voice) = flow("ne")
    f.run()
    assertEquals(0, actions.calls)
    assertEquals("Dobře. Nic jsem nezaplatila.", voice.spoken.last())
  }
}
