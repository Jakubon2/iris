package cz.druheoci.core

import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

// Kontrakt mezi částmi aplikace. Mění se jen dohodou celého týmu (viz CLAUDE.md).
// Tento modul nesmí záviset na Androidu, DAT, ML Kit ani ničem síťovém.

// ---------- spouštěč a brýle (A) ----------

/** Ťuknutí na brýle, tlačítko spouště na brýlích nebo tlačítko v telefonu. */
interface Trigger {
  val taps: Flow<Unit>
}

enum class GlassesState { NOT_REGISTERED, REGISTERING, NO_PERMISSION, CONNECTING, READY, ERROR }

/** Obrázek bez závislosti na Androidu: JPEG/PNG bajty. Aplikace si ho převede na Bitmap. */
class Photo(val bytes: ByteArray, val timestampMs: Long, val rotationDegrees: Int = 0)

interface PhotoSource {
  val state: StateFlow<GlassesState>

  /** Fotka na pokyn; null = nepodařilo se ji pořídit. */
  suspend fun capture(): Photo?
}

// ---------- QR Platba (B) ----------

data class PaymentRequest(
    val iban: String,
    val bic: String? = null,
    /** Haléře; null = částka v QR chybí. */
    val amountMinor: Long?,
    val currency: String = "CZK",
    /** RN – píše ho autor QR kódu, NENÍ to ověřený údaj. */
    val recipientName: String? = null,
    val message: String? = null,
    val variableSymbol: String? = null,
    val constantSymbol: String? = null,
    val specificSymbol: String? = null,
    val dueDate: LocalDate? = null,
    val rawPayload: String = "",
    /** Odkud platba pochází: QR Platba, nebo text faktury přečtený OCR (méně spolehlivé). */
    val source: PaymentSource = PaymentSource.QR,
)

enum class PaymentSource { QR, INVOICE_TEXT }

sealed interface QrResult {
  data class Found(val request: PaymentRequest) : QrResult

  data object NoQr : QrResult

  /** QR kód, ale ne platební. */
  data class NotPayment(val raw: String) : QrResult

  data class Invalid(val raw: String, val reason: String) : QrResult
}

interface PaymentQrReader {
  suspend fun read(photo: Photo): QrResult
}

// ---------- Strážce (B) ----------

data class PastPayment(
    val iban: String,
    val amountMinor: Long,
    val date: LocalDate,
    val name: String? = null,
    val variableSymbol: String? = null,
    /** Čas zaplacení (pro „zaplatila jste dnes v 13:05“), null u starší historie. */
    val time: java.time.LocalTime? = null,
)

interface PaymentHistory {
  suspend fun paymentsTo(iban: String): List<PastPayment>

  /** Zapíše provedenou platbu (pro hlídání dvojí platby). Výchozí: nic. */
  suspend fun record(payment: PastPayment) {}
}

interface ReportedAccounts {
  suspend fun isReported(iban: String): Boolean
}

/**
 * Priorita: REPORTED > NAME_MISMATCH > DUPLICATE > UNUSUAL_AMOUNT > NEW_RECIPIENT > KNOWN.
 * NAME_MISMATCH (kontrakt v2): jméno v QR nesedí se jménem majitele účtu v registru. V demu se chová
 * jako REPORTED – platbu nenabídne, nabídne zavolat blízké osobě.
 */
enum class RiskLevel { KNOWN, NEW_RECIPIENT, UNUSUAL_AMOUNT, DUPLICATE, NAME_MISMATCH, REPORTED }

data class RiskAssessment(
    val level: RiskLevel,
    /** Poslední platba na tento účet, pro větu „platila jste v říjnu“. */
    val lastPaid: PastPayment?,
    /** Medián minulých plateb na tento účet. */
    val typicalAmountMinor: Long?,
    val paidMonthly: Boolean,
    /** Stejná platba (účet + částka + VS) už byla zaplacena – kdy. */
    val duplicateOf: PastPayment? = null,
    /** Účet je ve veřejném registru (transparentní účet) – banka SMÍ říct, komu patří. */
    val verified: VerifiedAccount? = null,
    /** Ověření jména příjemce (kontrakt v2). null = neověřovalo se (registr chybí nebo QR jméno nemá). */
    val nameCheck: NameCheck? = null,
)

// ---------- ověření jména příjemce (kontrakt v2, JayJay) ----------

/** Výsledek porovnání jména z QR se jménem majitele účtu. */
enum class NameMatch { MATCH, CLOSE_MATCH, NO_MATCH, UNAVAILABLE }

/**
 * @param registeredName jméno z registru – vyplněné JEN u [NameMatch.CLOSE_MATCH] (smí se říct nahlas).
 *   Při [NameMatch.NO_MATCH] je vždy null: Strážce nikdy neříká, komu účet patří.
 */
data class NameCheck(val result: NameMatch, val registeredName: String? = null)

/** Registr jmen majitelů účtů (banka, transparentní účty, demo). */
interface PayeeRegistry {
  /** null = jméno nezjištěno. */
  suspend fun holderName(iban: String): String?
}

// ---------- falešný odkaz v textu (kontrakt v2, Poppy + JayJay) ----------

enum class ScamReason { LOOKALIKE_DOMAIN, SHORT_LINK, UNKNOWN_LINK, URGENCY, ASKS_LOGIN, SAFE_ACCOUNT, ML_SCORE }

data class TextVerdict(val suspicious: Boolean, val reasons: List<ScamReason>, val domain: String?, val score: Double)

/** Pravděpodobnost, že text je podvodný (0.0–1.0). */
fun interface ScamTextScorer {
  fun score(text: String): Double

  companion object {
    /** Výchozí implementace, dokud není model: nic nehodnotí. */
    val NONE: ScamTextScorer = ScamTextScorer { 0.0 }
  }
}

/** Účet z veřejného registru transparentních účtů. */
data class VerifiedAccount(val iban: String, val name: String, val source: String)

interface VerifiedAccounts {
  /** null = účet v registru není (nebo registr není dostupný). */
  suspend fun lookup(iban: String): VerifiedAccount?
}

// ---------- hlas (C) ----------

enum class Tone { LISTENING, GOT_IT, WARNING, SUCCESS, ERROR }

/** Záměr z odpovědi. Pojmenováno VoiceIntent, aby se to nepletlo s android.content.Intent. */
enum class VoiceIntent { YES, NO, REPEAT, DETAILS, CANCEL, UNCLEAR, TIMEOUT, BALANCE, SPENDING, ATM }

/** Co uživatel řekl (pro titulky) a jak jsme to pochopili. */
data class Heard(
    val intent: VoiceIntent,
    val text: String? = null,
    /** Všechny hypotézy rozpoznávače (nejlepší první) – pro porozumění otázkám na banku. */
    val alternatives: List<String> = emptyList(),
)

interface VoiceIO {
  suspend fun tone(tone: Tone)

  /** Vrátí se až po dořečení. slow = varování (pomalejší tempo). */
  suspend fun speak(text: String, slow: Boolean = false)

  /**
   * Soukromý text (přečtený z fotky: dopis, SMS, cedule, jméno z QR): nikdy do online hlasu (ElevenLabs)
   * ani do jeho cache – jen hotová nahrávka, jinak místní TTS. Výchozí = [speak] (hlasy bez cloudu).
   */
  suspend fun speakPrivate(text: String, slow: Boolean = false) = speak(text, slow)

  suspend fun listen(timeoutMs: Long = 6_000): Heard

  /** Okamžitě přeruší řeč i naslouchání (ťuknutí během řeči). */
  fun stop()

  /**
   * true = poslech přepíná Bluetooth do telefonního profilu (mikrofon brýlí). To na Ray-Ban Meta
   * pozastaví kameru brýlí → tok musí nejdřív vyfotit, teprve pak poslouchat.
   */
  val switchesAudioRoute: Boolean
    get() = false
}

// ---------- autorizace a banka (D) ----------

/** Otisk prstu v telefonu. true = uživatel platbu podepsal. */
interface Authorizer {
  suspend fun authorize(request: PaymentRequest): Boolean
}

sealed interface PaymentResult {
  data class Paid(val transactionId: String) : PaymentResult

  data class Rejected(val reason: String) : PaymentResult
}

interface Bank {
  suspend fun pay(request: PaymentRequest): PaymentResult

  /**
   * Platba, která může potřebovat podpis v bance (např. federovaná autorizace v Georgi).
   * Implementace zavolá [onBankSignature] ve chvíli, kdy čeká na potvrzení klientem, a vrátí se až
   * s konečným výsledkem. Výchozí: bez podpisu v bance.
   */
  suspend fun pay(request: PaymentRequest, onBankSignature: suspend () -> Unit): PaymentResult = pay(request)
}

/** Kontrola dostatku peněz na účtu před platbou. null = nevíme (pokračuje se). */
interface FundsCheck {
  suspend fun hasFunds(request: PaymentRequest): Boolean?
}

// ---------- akce mimo platbu (D) ----------

/** Co se stane po varování Strážce. Implementace v :app (simulovaný hovor, nahlášení). */
interface Actions {
  suspend fun callTrustedContact()

  suspend fun reportFraud(request: PaymentRequest)
}

// ---------- data účtu (ČS sandbox nebo fake) ----------

data class Balance(val availableMinor: Long, val currency: String = "CZK")

/** amountMinor: záporné = odchozí platba. */
data class AccountTransaction(
    val date: LocalDate,
    val amountMinor: Long,
    val counterparty: String? = null,
    val category: String? = null,
)

interface AccountData {
  /** Pro titulky a pitch: „API České spořitelny (sandbox)“ / „demo data“. */
  val sourceLabel: String

  suspend fun balance(): Balance

  suspend fun transactions(from: LocalDate, to: LocalDate): List<AccountTransaction>
}

// ---------- bankomaty (ČS Places API nebo fake) ----------

data class Atm(
    val name: String,
    val address: String,
    val city: String,
    val distanceM: Int,
    /** Bankomat s hlasovým výstupem pro nevidomé (flag FOR_BLIND_ATM). */
    val forBlind: Boolean,
    /** null = nevíme. */
    val openNow: Boolean?,
    /** Např. „nonstop“ nebo „denně 07:00–22:00“. */
    val hoursText: String?,
)

interface AtmFinder {
  /** Nejbližší bankomat; forBlind = preferovat bankomat pro nevidomé. */
  suspend fun nearest(lat: Double, lng: Double, forBlind: Boolean): Atm?
}

// ---------- kurzy (ČS Exchange rates API nebo fake) ----------

interface ExchangeRates {
  /** Kolik haléřů stojí 1 jednotka měny (EUR, USD…); null = neznámo. */
  suspend fun czkFor(currency: String): Long?
}

/** Rozpoznaný text na fotce (OCR) – pro dopisy a cenovky. null = žádný text / nedostupné. */
interface TextReader {
  suspend fun text(photo: Photo): String?
}

// ---------- měření latence ----------

/** Jedna změřená fáze interakce, např. „ťuknutí → první věta“. */
data class Timing(val phase: String, val ms: Long)

// ---------- uživatel ----------

data class UserProfile(
    val name: String = "Marie",
    /** Ovlivňuje tvary „platila/platil“. */
    val feminine: Boolean = true,
    /** Komu nabídnout zavolat při varování, např. „Lence“ (3. pád). */
    val trustedContactDative: String? = "Lence",
)
