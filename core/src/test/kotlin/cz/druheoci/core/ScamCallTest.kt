package cz.druheoci.core

import cz.druheoci.core.fake.FakeAccountData
import cz.druheoci.core.fake.FakeActions
import cz.druheoci.core.fake.FakeAuthorizer
import cz.druheoci.core.fake.FakeBank
import cz.druheoci.core.fake.FakePaymentHistory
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
import kotlinx.coroutines.test.runTest

/** „Volá mi banka, je to pravda?“ – Iris varuje před podvodným hovorem a nabídne zavolat blízké osobě. */
class ScamCallTest {
  private val today = LocalDate.of(2026, 11, 28)

  private val positives =
      listOf(
          "volá mi banka",
          "Volá mi banka, je to pravda?",
          "volá mi někdo z banky, je to pravda",
          "mám na telefonu bankéře",
          "volá mi policie, že mám převést peníze",
          "chtějí po mně číslo karty",
          "chtějí abych si nainstaloval aplikaci",
          "bankéř mi říká ať převedu peníze",
          "někdo mi volá ze spořitelny",
          "chtějí po mně PIN",
          "mám převést peníze na bezpečný účet",
      )

  private val negatives =
      listOf("zavolej Lence", "kolik jsem utratila za telefon", "zůstatek", "kolik mám na účtu",
          // audit #11, #19: uživatel volá sám, mění PIN, bankomat chce PIN
          "potřebuju volat do banky", "volala jsem do spořitelny kvůli kartě", "bankomat chce PIN", "chtěla bych změnit PIN",
          "jaký je telefon do banky, chci volat", "volala jsem do banky", "kolik mám na bezpečnostním účtu")

  @Test
  fun `rozpozna podvodny hovor`() {
    for (q in positives) {
      val r = BankQuestionParser.parse(q, today)
      assertIs<BankQuestion.Faq>(r, q)
      assertTrue(r.id in BankFaq.scamCallIds, "$q → ${r.id}")
    }
  }

  @Test
  fun `nebere bezne vety`() {
    for (q in negatives) {
      val r = BankQuestionParser.parse(q, today)
      assertFalse(r is BankQuestion.Faq && r.id in BankFaq.scamCallIds, "$q → $r")
    }
  }

  @Test
  fun `veta s blizkou osobou i bez ni`() {
    val with = Phrases(UserProfile(trustedContactDative = "Lence")).scamCall()
    assertTrue(with.startsWith("Pozor. Banka ani policie"), with)
    assertTrue(with.endsWith("Chcete zavolat Lence?"), with)
    val without = Phrases(UserProfile(trustedContactDative = null)).scamCall()
    assertTrue(without.endsWith("zavolejte bance sami, na číslo ze zadní strany karty."), without)
    assertFalse("Chcete zavolat" in without)
    assertFalse("bezpečné" in with)
  }

  /** Hlas, který vrátí dané texty jako přepis (první = otázka, další = odpovědi). */
  private class Voice(vararg replies: String?) : VoiceIO {
    private val queue = ArrayDeque(replies.toList())
    val spoken = mutableListOf<String>()
    val tones = mutableListOf<Tone>()
    val slow = mutableListOf<Boolean>()

    override suspend fun tone(tone: Tone) {
      tones += tone
    }

    override suspend fun speak(text: String, slow: Boolean) {
      spoken += text
      this.slow += slow
    }

    override suspend fun listen(timeoutMs: Long): Heard {
      delay(100)
      val r = queue.removeFirstOrNull() ?: return Heard(VoiceIntent.TIMEOUT)
      return IntentClassifier.classify(listOf(r))
    }

    override fun stop() {}
  }

  private class Env(val voice: Voice, contact: String? = "Lence") {
    val actions = FakeActions()
    val bank = FakeBank(delayMs = 10)
    val flow =
        PaymentFlow(
            photos = FakePhotoSource(),
            reader = object : PaymentQrReader {
              override suspend fun read(photo: Photo) = QrResult.NoQr
            },
            guardian = Guardian(FakePaymentHistory(LocalDate.of(2026, 11, 28)), FakeReportedAccounts(), { LocalDate.of(2026, 11, 28) }),
            voice = voice,
            authorizer = FakeAuthorizer(true),
            bank = bank,
            phrases = Phrases(UserProfile(trustedContactDative = contact), { LocalDate.of(2026, 11, 28) }),
            accountData = FakeAccountData { LocalDate.of(2026, 11, 28) },
            now = { LocalDateTime.of(2026, 11, 28, 10, 30) },
            actions = actions,
        )
  }

  @Test
  fun `otazka varuje a zavolej Lence opravdu vola`() = runTest {
    val e = Env(Voice("Volá mi banka, je to pravda?", "zavolej Lence"))
    e.flow.askBank()
    val warning = e.voice.spoken.first { it.startsWith("Pozor. Banka ani policie") }
    assertTrue(Tone.WARNING in e.voice.tones)
    assertFalse(e.voice.slow[e.voice.spoken.indexOf(warning)], "varování normálním tempem (pomalé bylo moc dlouhé)")
    assertTrue(e.flow.captions.value.any { it.warning && it.text == warning })
    assertEquals(FlowState.CallingContact("Lence", WarningKind.SCAM_CALL), e.flow.state.value)
    assertEquals(1, e.actions.calls)
    assertTrue(e.bank.payments.isEmpty())
  }

  @Test
  fun `ne znamena nevolat a nic neplatit`() = runTest {
    val e = Env(Voice("bankéř mi říká ať převedu peníze", "ne"))
    e.flow.askBank()
    assertIs<FlowState.ScamCall>(e.flow.state.value)
    assertEquals(0, e.actions.calls)
    assertEquals(Phrases(UserProfile()).scamCallDeclined, e.voice.spoken.last())
    assertTrue(e.bank.payments.isEmpty())
  }

  @Test
  fun `bez blizke osoby jen poradi zavolat bance`() = runTest {
    val e = Env(Voice("volá mi policie, že mám převést peníze"), contact = null)
    e.flow.askBank()
    val s = assertIs<FlowState.ScamCall>(e.flow.state.value)
    assertTrue(s.text.endsWith("na číslo ze zadní strany karty."), s.text)
    assertEquals(0, e.actions.calls)
    assertTrue(e.bank.payments.isEmpty())
  }

  @Test
  fun `chytre tuknuti s otazkou tez varuje`() = runTest {
    val e = Env(Voice("chtějí po mně číslo karty", "ne"))
    e.flow.smart()
    assertTrue(e.voice.spoken.any { it.startsWith("Pozor. Banka ani policie") }, e.voice.spoken.toString())
    assertTrue(e.bank.payments.isEmpty())
    assertEquals(0, e.actions.calls)
  }
}
