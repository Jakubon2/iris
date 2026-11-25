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
)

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
)

interface PaymentHistory {
  suspend fun paymentsTo(iban: String): List<PastPayment>
}

interface ReportedAccounts {
  suspend fun isReported(iban: String): Boolean
}

enum class RiskLevel { KNOWN, NEW_RECIPIENT, UNUSUAL_AMOUNT, REPORTED }

data class RiskAssessment(
    val level: RiskLevel,
    /** Poslední platba na tento účet, pro větu „platila jste v říjnu“. */
    val lastPaid: PastPayment?,
    /** Medián minulých plateb na tento účet. */
    val typicalAmountMinor: Long?,
    val paidMonthly: Boolean,
)

// ---------- hlas (C) ----------

enum class Tone { LISTENING, GOT_IT, WARNING, SUCCESS, ERROR }

/** Záměr z odpovědi. Pojmenováno VoiceIntent, aby se to nepletlo s android.content.Intent. */
enum class VoiceIntent { YES, NO, REPEAT, DETAILS, CANCEL, UNCLEAR, TIMEOUT }

/** Co uživatel řekl (pro titulky) a jak jsme to pochopili. */
data class Heard(val intent: VoiceIntent, val text: String? = null)

interface VoiceIO {
  suspend fun tone(tone: Tone)

  /** Vrátí se až po dořečení. slow = varování (pomalejší tempo). */
  suspend fun speak(text: String, slow: Boolean = false)

  suspend fun listen(timeoutMs: Long = 6_000): Heard

  /** Okamžitě přeruší řeč i naslouchání (ťuknutí během řeči). */
  fun stop()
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
}

// ---------- uživatel ----------

data class UserProfile(
    val name: String = "Marie",
    /** Ovlivňuje tvary „platila/platil“. */
    val feminine: Boolean = true,
    /** Komu nabídnout zavolat při varování, např. „Lence“ (3. pád). */
    val trustedContactDative: String? = "Lence",
)
