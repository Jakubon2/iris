package cz.druheoci.core

import cz.druheoci.core.fake.DemoData
import cz.druheoci.core.fake.FakeAccountData
import cz.druheoci.core.fake.FakeActions
import cz.druheoci.core.fake.FakeAtmFinder
import cz.druheoci.core.fake.FakeAuthorizer
import cz.druheoci.core.fake.FakeBank
import cz.druheoci.core.fake.FakeExchangeRates
import cz.druheoci.core.fake.FakePayeeRegistry
import cz.druheoci.core.fake.FakePaymentHistory
import cz.druheoci.core.fake.FakePaymentQrReader
import cz.druheoci.core.fake.FakePhotoSource
import cz.druheoci.core.fake.FakeReportedAccounts
import cz.druheoci.core.fake.FakeVerifiedAccounts
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.runTest

/**
 * Seznam vět pro nahrávky hlasu (tools/voice). Projde všechny demo scénáře přes [PaymentFlow] s fakes
 * a posbírá všechno, co by aplikace řekla – po větách, stejně jako je přehrává :app ([VoiceText.sentences]).
 *
 * Věty závislé na dni a čase (data, „naposledy v říjnu“, pozdrav, částky z demo účtu) se poznají tak, že
 * se export pustí pro několik dní a hodin: do `phrases.txt` jdou jen věty, které vyjdou vždy stejně.
 * Varianty pro den pitche (so 28. 11. 2026 dopoledne) jdou zvlášť do `phrases-dated.txt`.
 *
 * Bez vlastnosti `iris.phrases.dir` jen ověří, že export běží. Zápis: `./gradlew :core:exportVoicePhrases`.
 */
class VoicePhrasesExport {
  private val pitch = LocalDateTime.of(2026, 11, 28, 10, 30)
  private val runs = listOf(pitch, LocalDateTime.of(2026, 11, 27, 16, 40), LocalDateTime.of(2027, 2, 9, 20, 15))

  /** Věty mimo PaymentFlow (MainViewModel: zkouška hlasu). */
  private val extra = listOf("Vyzkoušíme hlas. Po tónu řekněte ano.")

  private val bankQuestions =
      listOf(
          "Co umíš?", "Kolik mám na účtu?", "kolik jsem tento měsíc utratila", "Kolik jsem minulý měsíc utratila za jídlo?",
          "kolik jsem utratila v lékárně", "kolik jsem zaplatila O2", "přišel mi důchod?", "co jsem naposledy platila",
          "jaká byla největší platba tento měsíc", "co mě čeká k zaplacení", "kde je nejbližší bankomat", "kolik je euro",
          "kolik je dolar", "kolik jsem letos utratila", "kolik jsem utratila za benzín", "jaký je počasí",
      )

  @Test
  fun `export vet pro nahravky`() = runTest {
    val perRun = runs.map { collect(it) }
    val stable = perRun.reduce { a, b -> a intersect b }
    val dated = perRun.first() - stable
    assertTrue(stable.size > 40, "málo vět: ${stable.size}")
    assertTrue(Phrases(UserProfile()).paid.let { p -> VoiceText.sentences(p).all { it in stable } })
    val dir = System.getProperty("iris.phrases.dir") ?: return@runTest
    File(dir).mkdirs()
    File(dir, "phrases.txt").writeText(stable.sorted().joinToString("\n", postfix = "\n"))
    File(dir, "phrases-dated.txt").writeText(dated.sorted().joinToString("\n", postfix = "\n"))
    println("Věty: ${stable.size} stálých, ${dated.size} závislých na dni → $dir")
  }

  private suspend fun collect(now: LocalDateTime): Set<String> {
    val today = now.toLocalDate()
    val user = UserProfile()
    val phrases = Phrases(user) { today }
    val texts = mutableListOf<String>()
    texts += extra

    // Všechny pevné věty z Phrases (gettery bez parametrů vracející String) – i ty, které tok neřekne v testu.
    for (m in Phrases::class.java.methods) {
      if (m.parameterCount == 0 && m.returnType == String::class.java && m.name.startsWith("get")) {
        (m.invoke(phrases) as String?)?.let { texts += it }
      }
    }
    texts += phrases.warning()
    user.trustedContactDative?.let { texts += phrases.calling(it); texts += phrases.callRetry(it) }
    texts += BankAnswers(user) { today }.help
    // Podvodná zpráva (LinkGuard): varování pro každý důvod, s blízkou osobou i bez ní. Časté otázky (BankFaq).
    for (r in ScamReason.entries) {
      val v = TextVerdict(true, listOf(r), "example.cz", 0.9)
      texts += phrases.scamText(v)
      texts += Phrases(UserProfile(trustedContactDative = null)) { today }.scamText(v)
    }
    texts += BankFaq.entries.map { it.answer }
    // Podvodný hovor („volá mi banka“): s blízkou osobou i bez ní.
    texts += phrases.scamCall()
    texts += Phrases(UserProfile(trustedContactDative = null)) { today }.scamCall()

    for (s in DemoData.Scenario.entries) {
      val req = DemoData.request(s, today)
      val risk =
          Guardian(FakePaymentHistory(today), FakeReportedAccounts(), { today }, FakeVerifiedAccounts(), FakePayeeRegistry())
              .assess(req)
      texts += phrases.details(req, risk)
      texts += phrases.beforeBiometric(req, risk)
      texts += phrases.pullOutPhone(req, risk)
      texts += phrases.nameMismatchWarning(req)
      val answers =
          listOf(
              listOf(Heard(VoiceIntent.YES, "ano")),
              listOf(Heard(VoiceIntent.NO, "ne")),
              listOf(Heard(VoiceIntent.DETAILS, "podrobnosti"), Heard(VoiceIntent.YES, "ano")),
              listOf(Heard(VoiceIntent.REPEAT, "zopakuj"), Heard(VoiceIntent.CANCEL, "zrušit")),
              listOf(Heard(VoiceIntent.UNCLEAR, "hm"), Heard(VoiceIntent.YES, "ano")),
          )
      for (a in answers) {
        texts += Env(now, a, scenario = s).spoken { it.run() }
        texts += Env(now, listOf(Heard(VoiceIntent.TIMEOUT)) + a, scenario = s).spoken { it.smart() }
      }
      texts += Env(now, listOf(Heard(VoiceIntent.YES, "ano")), scenario = s, approve = false).spoken { it.run() }
      texts += Env(now, listOf(Heard(VoiceIntent.YES, "ano")), scenario = s, funds = false).spoken { it.run() }
      texts += Env(now, listOf(Heard(VoiceIntent.YES, "ano")), scenario = s, bankLimit = 0).spoken { it.run() }
      texts += Env(now, listOf(Heard(VoiceIntent.YES, "ano")), scenario = s, phoneAway = true).spoken { it.run() }
      // Dvojí platba: stejná historie, podruhé DUPLICATE.
      val history = FakePaymentHistory(today)
      texts += Env(now, listOf(Heard(VoiceIntent.YES, "ano")), scenario = s, history = history).spoken { it.run() }
      texts += Env(now, listOf(Heard(VoiceIntent.YES, "ano")), scenario = s, history = history).spoken { it.run() }
    }

    // Otázky na banku: chytré ťuknutí bez QR i tlačítko „Zeptat se banky“.
    for (q in bankQuestions) {
      val heard = listOf(Heard(VoiceIntent.UNCLEAR, q, listOf(q)))
      texts += Env(now, heard, qr = QrResult.NoQr).spoken { it.smart() }
      texts += Env(now, heard + heard).spoken { it.askBank() }
    }
    texts += Env(now, listOf(Heard(VoiceIntent.UNCLEAR, "hm"), Heard(VoiceIntent.UNCLEAR, "hm"))).spoken { it.askBank() }

    // Ranní přehled.
    for (stopped in listOf(0, 1, 3)) texts += Env(now, emptyList()).spoken { it.briefing(stopped) }

    // Chyby.
    texts += Env(now, emptyList(), qr = QrResult.NoQr).spoken { it.run() }
    texts += Env(now, emptyList(), qr = QrResult.NotPayment("x")).spoken { it.run() }
    texts += Env(now, emptyList(), qr = QrResult.Invalid("x", "crc")).spoken { it.run() }
    texts += Env(now, listOf(Heard(VoiceIntent.TIMEOUT)), qr = QrResult.NoQr).spoken { it.smart() }
    texts += Env(now, emptyList(), throwOnRead = true).spoken { it.run() }
    texts += Env(now, emptyList(), photos = Photos(GlassesState.CONNECTING)).spoken { it.run() }
    texts += Env(now, listOf(Heard(VoiceIntent.YES, "ano")), photos = Photos(GlassesState.CONNECTING), fallback = FakePhotoSource()).spoken { it.run() }
    texts += Env(now, emptyList(), photos = Photos(GlassesState.READY, photo = false)).spoken { it.run() }

    // Jen celé věty (getter trustedContactDative vrací „Lence“ – to se samo neříká).
    return texts.flatMap { VoiceText.sentences(it) }.filter { it.last() in ".?!:…" }.toSet()
  }

  private class Photos(state: GlassesState, private val photo: Boolean = true) : PhotoSource {
    override val state: StateFlow<GlassesState> = MutableStateFlow(state)

    override suspend fun capture(): Photo? = if (photo) Photo(ByteArray(0), 0) else null
  }

  /** Hlas, který věty jen zapisuje a odpovídá připravenými [Heard]. */
  private class RecordingVoice(answers: List<Heard>) : VoiceIO {
    private val queue = ArrayDeque(answers)
    val spoken = mutableListOf<String>()

    override suspend fun tone(tone: Tone) {}

    override suspend fun speak(text: String, slow: Boolean) {
      spoken += text
    }

    override suspend fun listen(timeoutMs: Long): Heard = queue.removeFirstOrNull() ?: Heard(VoiceIntent.NO, "ne")

    override fun stop() {}
  }

  private inner class Env(
      private val now: LocalDateTime,
      answers: List<Heard>,
      private val scenario: DemoData.Scenario = DemoData.Scenario.O2,
      private val qr: QrResult? = null,
      private val approve: Boolean = true,
      private val funds: Boolean? = true,
      private val bankLimit: Long = 5_000_000,
      private val phoneAway: Boolean = false,
      private val history: FakePaymentHistory = FakePaymentHistory(now.toLocalDate()),
      private val throwOnRead: Boolean = false,
      private val photos: PhotoSource = Photos(GlassesState.READY),
      private val fallback: PhotoSource? = null,
  ) {
    private val voice = RecordingVoice(answers)

    suspend fun spoken(block: suspend (PaymentFlow) -> Unit): List<String> {
      val today = now.toLocalDate()
      val reader =
          object : PaymentQrReader {
            override suspend fun read(photo: Photo): QrResult {
              if (throwOnRead) error("test")
              return qr ?: FakePaymentQrReader(scenario) { today }.read(photo)
            }
          }
      val flow =
          PaymentFlow(
              photos = photos,
              reader = reader,
              guardian = Guardian(history, FakeReportedAccounts(), { today }, FakeVerifiedAccounts(), FakePayeeRegistry()),
              voice = voice,
              authorizer = FakeAuthorizer(approve),
              bank = FakeBank(limitMinor = bankLimit, delayMs = 0),
              phrases = Phrases(UserProfile()) { today },
              fallbackPhotos = fallback,
              actions = FakeActions(),
              accountData = FakeAccountData { today },
              history = history,
              clock = { 0L },
              now = { now },
              location = { DEMO_LOCATION },
              atmFinder = FakeAtmFinder(),
              fundsCheck = object : FundsCheck { override suspend fun hasFunds(request: PaymentRequest) = funds },
              rates = FakeExchangeRates(),
              phoneAway = { phoneAway },
          )
      block(flow)
      return voice.spoken
    }
  }

  companion object {
    private val DEMO_LOCATION = 50.1358 to 14.3765
  }
}
