package cz.druheoci.core

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.withTimeoutOrNull

/** Stavy toku platby. Viz CLAUDE.md, sekce Stavový automat. */
sealed interface FlowState {
  data object Idle : FlowState

  data object Listening : FlowState

  data object Capturing : FlowState

  data class Assessed(val request: PaymentRequest, val risk: RiskAssessment) : FlowState

  /** Čeká na odpověď. buttonsOnly = hlasu jsme dvakrát nerozuměli, rozhodují tlačítka. */
  data class Asking(val request: PaymentRequest, val risk: RiskAssessment, val buttonsOnly: Boolean) : FlowState

  data class AwaitingBiometric(val request: PaymentRequest) : FlowState

  data class Paying(val request: PaymentRequest) : FlowState

  data class Done(val request: PaymentRequest, val transactionId: String) : FlowState

  /** Strážce zastavil platbu (nahlášený účet). Nikdy nevede k platbě. */
  data class Warned(val request: PaymentRequest) : FlowState

  data object Cancelled : FlowState

  data class Failed(val message: String) : FlowState
}

enum class Speaker { APP, USER }

/** Řádek titulků pro demo režim na projektoru. */
data class CaptionLine(val speaker: Speaker, val text: String, val warning: Boolean = false)

/**
 * Orchestrace jedné interakce: ťuknutí → fotka → QR → Strážce → hlas → otisk → banka.
 * Čistý Kotlin, testovatelný nad fakes. ViewModel v :app ho jen drží a zobrazuje.
 */
class PaymentFlow(
    private val photos: PhotoSource,
    private val reader: PaymentQrReader,
    private val guardian: Guardian,
    private val voice: VoiceIO,
    private val authorizer: Authorizer,
    private val bank: Bank,
    private val phrases: Phrases,
    private val captureTimeoutMs: Long = 8_000,
    private val listenTimeoutMs: Long = 6_000,
) {
  private val _state = MutableStateFlow<FlowState>(FlowState.Idle)
  val state: StateFlow<FlowState> = _state.asStateFlow()

  private val _captions = MutableStateFlow<List<CaptionLine>>(emptyList())
  val captions: StateFlow<List<CaptionLine>> = _captions.asStateFlow()

  private val buttonAnswers = Channel<VoiceIntent>(Channel.CONFLATED)
  private var job: Job? = null

  val isRunning: Boolean get() = job?.isActive == true

  /** Ťuknutí: když nic neběží, spustí interakci; když běží, zastaví ji. */
  fun onTap(scope: CoroutineScope) {
    if (isRunning) {
      stop()
    } else {
      job = scope.launch { run() }
    }
  }

  fun stop() {
    job?.cancel()
    voice.stop()
    _state.value = FlowState.Idle
  }

  /** Odpověď tlačítkem na displeji. Funguje vždy, i když zrovna posloucháme hlas. */
  fun answer(intent: VoiceIntent) {
    buttonAnswers.trySend(intent)
  }

  suspend fun run() {
    _captions.value = emptyList()
    while (buttonAnswers.tryReceive().isSuccess) Unit // zahodit staré odpovědi
    try {
      runInternal()
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      fail("Něco se pokazilo. Zkuste to prosím znovu.")
    }
  }

  private suspend fun runInternal() {
    _state.value = FlowState.Listening
    voice.tone(Tone.LISTENING)
    say(phrases.listening)

    _state.value = FlowState.Capturing
    val photo = withTimeoutOrNull(captureTimeoutMs) { photos.capture() }
    if (photo == null) return fail(phrases.noPhoto)

    val request =
        when (val qr = reader.read(photo)) {
          is QrResult.Found -> qr.request
          QrResult.NoQr -> return fail(phrases.noQr)
          is QrResult.NotPayment -> return fail(phrases.notPayment)
          is QrResult.Invalid -> return fail(phrases.invalid)
        }
    voice.tone(Tone.GOT_IT)
    if (request.amountMinor == null || request.amountMinor <= 0) return fail(phrases.noAmount)

    val risk = guardian.assess(request)
    _state.value = FlowState.Assessed(request, risk)

    if (risk.level == RiskLevel.REPORTED) {
      voice.tone(Tone.WARNING)
      say(phrases.warning(), slow = true, warning = true)
      _state.value = FlowState.Warned(request)
      return
    }
    if (risk.level == RiskLevel.UNUSUAL_AMOUNT) voice.tone(Tone.WARNING)

    if (!askForConsent(request, risk)) {
      say(phrases.cancelled)
      _state.value = FlowState.Cancelled
      return
    }

    _state.value = FlowState.AwaitingBiometric(request)
    say(phrases.beforeBiometric(request))
    if (!authorizer.authorize(request)) {
      say(phrases.notConfirmed)
      _state.value = FlowState.Cancelled
      return
    }

    _state.value = FlowState.Paying(request)
    when (val result = bank.pay(request)) {
      is PaymentResult.Paid -> {
        voice.tone(Tone.SUCCESS)
        say(phrases.paid)
        _state.value = FlowState.Done(request, result.transactionId)
      }
      is PaymentResult.Rejected -> fail(phrases.rejected(result.reason))
    }
  }

  /** true = uživatel souhlasí. Zvládá „zopakuj“, „podrobnosti“ a nejasné odpovědi. */
  private suspend fun askForConsent(request: PaymentRequest, risk: RiskAssessment): Boolean {
    val question = phrases.question(request, risk)
    var unclear = 0
    var prompt = question
    repeat(MAX_TURNS) {
      val buttonsOnly = unclear >= 2
      _state.value = FlowState.Asking(request, risk, buttonsOnly)
      say(prompt, warning = risk.level == RiskLevel.UNUSUAL_AMOUNT)
      val heard = if (buttonsOnly) Heard(buttonAnswers.receive()) else listenOrButton()
      heard.text?.let { addCaption(CaptionLine(Speaker.USER, it)) }
      when (heard.intent) {
        VoiceIntent.YES -> return true
        VoiceIntent.NO, VoiceIntent.CANCEL -> return false
        VoiceIntent.REPEAT -> prompt = question
        VoiceIntent.DETAILS -> prompt = phrases.details(request) + " " + question
        VoiceIntent.UNCLEAR, VoiceIntent.TIMEOUT, VoiceIntent.BALANCE, VoiceIntent.SPENDING -> {
          unclear++
          prompt = if (unclear >= 2) phrases.useButtons else phrases.onlyYesNo
        }
      }
    }
    return false
  }

  /** Závod mezi hlasem a tlačítkem na displeji: vyhrává, co přijde dřív. */
  private suspend fun listenOrButton(): Heard = coroutineScope {
    val byVoice = async { voice.listen(listenTimeoutMs) }
    val byButton = async { Heard(buttonAnswers.receive()) }
    val (fromButton, heard) = select {
      byVoice.onAwait { false to it }
      byButton.onAwait { true to it }
    }
    byVoice.cancel()
    byButton.cancel()
    if (fromButton) voice.stop()
    heard
  }

  private suspend fun say(text: String, slow: Boolean = false, warning: Boolean = false) {
    addCaption(CaptionLine(Speaker.APP, text, warning))
    voice.speak(text, slow)
  }

  private suspend fun fail(message: String) {
    voice.tone(Tone.ERROR)
    say(message)
    _state.value = FlowState.Failed(message)
  }

  private fun addCaption(line: CaptionLine) {
    _captions.update { (it + line).takeLast(MAX_CAPTIONS) }
  }

  companion object {
    private const val MAX_TURNS = 6
    private const val MAX_CAPTIONS = 12
  }
}
