package cz.druheoci.core.fake

import cz.druheoci.core.Actions
import cz.druheoci.core.Authorizer
import cz.druheoci.core.Bank
import cz.druheoci.core.GlassesState
import cz.druheoci.core.Heard
import cz.druheoci.core.Iban
import cz.druheoci.core.PastPayment
import cz.druheoci.core.PaymentHistory
import cz.druheoci.core.PaymentQrReader
import cz.druheoci.core.PaymentRequest
import cz.druheoci.core.PaymentResult
import cz.druheoci.core.Photo
import cz.druheoci.core.PhotoSource
import cz.druheoci.core.QrResult
import cz.druheoci.core.ReportedAccounts
import cz.druheoci.core.Tone
import cz.druheoci.core.Trigger
import cz.druheoci.core.VoiceIO
import cz.druheoci.core.VoiceIntent
import java.time.LocalDate
import java.util.UUID
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow

/** Tlačítko v telefonu (a záloha, když ťuknutí na brýle nejde zachytit). */
class ButtonTrigger : Trigger {
  private val _taps = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
  override val taps: SharedFlow<Unit> = _taps

  fun tap() {
    _taps.tryEmit(Unit)
  }
}

/** Vrací pořád stejnou fotku (např. PNG z assets). */
class FakePhotoSource(private val bytes: () -> ByteArray = { ByteArray(0) }) : PhotoSource {
  override val state: StateFlow<GlassesState> = MutableStateFlow(GlassesState.READY)

  override suspend fun capture(): Photo {
    delay(300)
    return Photo(bytes(), System.currentTimeMillis())
  }
}

/** Ignoruje fotku a vrátí platbu zvoleného demo scénáře. */
class FakePaymentQrReader(
    var scenario: DemoData.Scenario = DemoData.Scenario.O2,
    private val today: () -> LocalDate = { LocalDate.now() },
) : PaymentQrReader {
  override suspend fun read(photo: Photo): QrResult = QrResult.Found(DemoData.request(scenario, today()))
}

/** Historie v paměti. record() přidává zaplacené platby (hlídání dvojí platby). */
class FakePaymentHistory(payments: List<PastPayment>) : PaymentHistory {
  constructor(today: LocalDate = LocalDate.now()) : this(DemoData.history(today))

  private val payments = java.util.Collections.synchronizedList(payments.toMutableList())

  override suspend fun paymentsTo(iban: String): List<PastPayment> {
    val n = Iban.normalize(iban)
    return synchronized(payments) { payments.filter { Iban.normalize(it.iban) == n } }
  }

  override suspend fun record(payment: PastPayment) {
    payments += payment
  }

  /** Vrátí historii do výchozího stavu demo dat (před pitchem – jinak O2 hlásí „už zaplaceno“). */
  fun reset(today: LocalDate = LocalDate.now()) {
    synchronized(payments) {
      payments.clear()
      payments += DemoData.history(today)
    }
  }
}

/** Akce po varování jen zaznamená (testy, režim bez telefonu). */
class FakeActions : Actions {
  var calls = 0
  val reported = mutableListOf<PaymentRequest>()

  override suspend fun callTrustedContact() {
    calls++
  }

  override suspend fun reportFraud(request: PaymentRequest) {
    reported += request
  }
}

class FakeReportedAccounts(private val ibans: Set<String> = DemoData.reported) : ReportedAccounts {
  override suspend fun isReported(iban: String): Boolean = Iban.normalize(iban) in ibans.map(Iban::normalize)
}

/**
 * Hlas bez zvuku: věty jen zapisuje, odpovědi bere ze scénáře (výchozí: „ano“ po 1 s).
 * Hodí se pro vývoj bez brýlí a pro testy.
 */
class ConsoleVoiceIO(
    private val answers: ArrayDeque<VoiceIntent> = ArrayDeque(),
    private val listenDelayMs: Long = 1_000,
    private val log: (String) -> Unit = { println(it) },
) : VoiceIO {
  val spoken = mutableListOf<String>()
  val tones = mutableListOf<Tone>()

  override suspend fun tone(tone: Tone) {
    tones += tone
  }

  override suspend fun speak(text: String, slow: Boolean) {
    spoken += text
    log("🔊 $text")
  }

  override suspend fun listen(timeoutMs: Long): Heard {
    delay(listenDelayMs)
    val intent = answers.removeFirstOrNull() ?: VoiceIntent.YES
    return Heard(intent, intent.name.lowercase())
  }

  override fun stop() {}
}

class FakeAuthorizer(var approve: Boolean = true) : Authorizer {
  override suspend fun authorize(request: PaymentRequest): Boolean = approve
}

/** Falešná banka: nikdy neplatí skutečné peníze. */
class FakeBank(private val limitMinor: Long = 5_000_000, private val delayMs: Long = 800) : Bank {
  val payments = mutableListOf<PaymentRequest>()

  override suspend fun pay(request: PaymentRequest): PaymentResult {
    delay(delayMs)
    val amount = request.amountMinor ?: return PaymentResult.Rejected("Chybí částka")
    if (amount > limitMinor) return PaymentResult.Rejected("Překročen denní limit")
    payments += request
    return PaymentResult.Paid("FAKE-" + UUID.randomUUID().toString().take(8).uppercase())
  }
}

/** Registr transparentních účtů pro vývoj bez klíče: jen demo sbírka. */
class FakeVerifiedAccounts(
    private val accounts: Map<String, String> = mapOf(DemoData.CHARITY_IBAN to DemoData.CHARITY_NAME),
) : cz.druheoci.core.VerifiedAccounts {
  override suspend fun lookup(iban: String): cz.druheoci.core.VerifiedAccount? {
    val n = Iban.normalize(iban)
    val name = accounts.entries.firstOrNull { Iban.normalize(it.key) == n }?.value ?: return null
    return cz.druheoci.core.VerifiedAccount(n, name, "demo data")
  }
}

/** Bankomat pro vývoj bez klíče: ČS, Brandejsovo náměstí (v sandboxu skutečně FOR_BLIND_ATM). */
class FakeAtmFinder(
    private val atm: cz.druheoci.core.Atm? =
        cz.druheoci.core.Atm("Česká spořitelna", "Brandejsovo náměstí 496/8", "Praha 6", 240, true, true, "nonstop"),
) : cz.druheoci.core.AtmFinder {
  override suspend fun nearest(lat: Double, lng: Double, forBlind: Boolean): cz.druheoci.core.Atm? = atm
}

/** Demo kurzy (haléře za 1 jednotku). Ve sandboxu ČS jsou kurzy z roku 2022, proto demo hodnoty. */
class FakeExchangeRates(
    private val rates: Map<String, Long> = mapOf("EUR" to 2_430, "USD" to 2_250, "GBP" to 2_870, "CHF" to 2_560, "PLN" to 570, "HUF" to 6)
) : cz.druheoci.core.ExchangeRates {
  override suspend fun czkFor(currency: String): Long? = rates[currency]
}
