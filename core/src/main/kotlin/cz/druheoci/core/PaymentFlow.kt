package cz.druheoci.core

import java.time.LocalDateTime
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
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

  /**
   * Čeká na odpověď. buttonsOnly = hlasu jsme dvakrát nerozuměli, obrazovka zdůrazní tlačítka.
   * Hlas se ale poslouchá dál (audit #4) – rozhoduje, co přijde dřív.
   */
  data class Asking(val request: PaymentRequest, val risk: RiskAssessment, val buttonsOnly: Boolean) : FlowState

  data class AwaitingBiometric(val request: PaymentRequest) : FlowState

  data class Paying(val request: PaymentRequest) : FlowState

  /** Banka čeká na potvrzení platby klientem (podpis v Georgi). */
  data class AwaitingBankSignature(val request: PaymentRequest) : FlowState

  data class Done(val request: PaymentRequest, val transactionId: String) : FlowState

  /** Strážce zastavil platbu (nahlášený účet). Nikdy nevede k platbě. Čeká se na „Chcete zavolat…?“. */
  data class Warned(val request: PaymentRequest) : FlowState

  /**
   * Po varování uživatel chtěl zavolat blízké osobě (name = 3. pád, např. „Lence“).
   * after = po jakém varování (projektor: u SMS a hovoru nebyla žádná platba).
   */
  data class CallingContact(val name: String, val after: WarningKind = WarningKind.PAYMENT) : FlowState

  /** Uživatel nahlásil účet jako podvodný. */
  data class Reported(val request: PaymentRequest) : FlowState

  /** Odpověď na dotaz „Kolik mám na účtu?“ apod. sourceLabel = odkud data jsou (sandbox ČS / demo data). */
  data class BankAnswer(val text: String, val sourceLabel: String) : FlowState

  /** Odpověď bez platby: ranní přehled, shrnutí dopisu, cenovka, „nic jsem nenašla“. */
  data class Spoken(val title: String, val text: String) : FlowState

  /** V textu (SMS, dopis) je podezřelý odkaz nebo nátlak (kontrakt v2). Nikdy nevede k platbě. */
  data class ScamText(val verdict: TextVerdict, val summary: String) : FlowState

  /** „Volá mi banka / policie, je to pravda?“: varování před podvodným hovorem. Nikdy nevede k platbě. */
  data class ScamCall(val text: String) : FlowState

  data object Cancelled : FlowState

  data class Failed(val message: String) : FlowState
}

enum class Speaker { APP, USER }

/** Po jakém varování Iris nabízí zavolat blízké osobě. */
enum class WarningKind { PAYMENT, SCAM_TEXT, SCAM_CALL }

/** Řádek titulků pro demo režim na projektoru. */
data class CaptionLine(val speaker: Speaker, val text: String, val warning: Boolean = false)

/**
 * Orchestrace jedné interakce: ťuknutí → fotka → QR → Strážce → hlas → otisk → banka.
 * Čistý Kotlin, testovatelný nad fakes. ViewModel v :app ho jen drží a zobrazuje.
 *
 * @param fallbackPhotos fotí se jím, když [photos] (brýle) nejsou READY (typicky kamera telefonu).
 * @param actions co se stane po varování (zavolat blízké, nahlásit podvod).
 * @param accountData zdroj pro [askBank] (ČS sandbox nebo demo data). Data účtu nikam neodcházejí.
 * @param history kam se zapisují zaplacené platby (hlídání dvojí platby). Má být stejná, jakou má [guardian].
 * @param clock ms pro měření latence ([timings]).
 * @param now datum a čas pro záznam zaplacené platby.
 */
class PaymentFlow(
    private val photos: PhotoSource,
    private val reader: PaymentQrReader,
    private val guardian: Guardian,
    private val voice: VoiceIO,
    private val authorizer: Authorizer,
    private val bank: Bank,
    private val phrases: Phrases,
    private val captureTimeoutMs: Long = 10_000,
    /** Limit fotky bez poslechu (kamera telefonu z tlačítka čeká na člověka: QR kód / Vyfotit / Zrušit). */
    private val cameraWaitTimeoutMs: Long = captureTimeoutMs,
    private val listenTimeoutMs: Long = 6_000,
    private val fallbackPhotos: PhotoSource? = null,
    private val actions: Actions? = null,
    private val accountData: AccountData? = null,
    private val history: PaymentHistory? = null,
    private val clock: () -> Long = { System.currentTimeMillis() },
    private val now: () -> LocalDateTime = { LocalDateTime.now() },
    /** Poloha (lat, lng) pro „Kde je bankomat?“; null = poloha nedostupná. */
    private val location: (suspend () -> Pair<Double, Double>?)? = null,
    private val atmFinder: AtmFinder? = null,
    /** Kontrola dostatku peněz před otázkou; null = nekontroluje se. */
    private val fundsCheck: FundsCheck? = null,
    /** Kurzy měn pro „Kolik je euro?“; null = „Kurzy teď nemám k dispozici.“ */
    private val rates: ExchangeRates? = null,
    /** OCR text fotky (dopisy, cenovky) pro chytré ťuknutí; null = jen QR/faktury. */
    private val textReader: TextReader? = null,
    /** Malé platby známým příjemcům jen hlasem (výchozí vypnuto = vždy otisk). */
    private val confirmPolicy: ConfirmPolicy = ConfirmPolicy(),
    /** true = telefon není v ruce (aplikace na pozadí / zamčeno) → říct „Vytáhněte telefon…“. */
    private val phoneAway: () -> Boolean = { false },
    /** Jak dlouho při chytrém ťuknutí poslouchat otázku souběžně s focením. */
    private val smartListenMs: Long = 4_000,
    /** AI asistent (kontrakt v2): jen když pravidla vrátí Unknown; dostane jen text otázky. null = bez LLM. */
    private val questionRouter: QuestionRouter? = null,
    /** Kolik nejvýš čekat na [questionRouter], pak zůstane Unknown. */
    private val routerTimeoutMs: Long = 2_500,
    /** ML skóre podvodných textů (JayJay) pro LinkGuard; výchozí nic nehodnotí. */
    private val scamScorer: ScamTextScorer = ScamTextScorer.NONE,
    /** Diagnostika: výjimky, které skončí obecnou hláškou (do logcatu v :app). */
    private val onError: (String, Throwable) -> Unit = { _, _ -> },
) {
  private val _state = MutableStateFlow<FlowState>(FlowState.Idle)
  val state: StateFlow<FlowState> = _state.asStateFlow()

  private val _captions = MutableStateFlow<List<CaptionLine>>(emptyList())
  val captions: StateFlow<List<CaptionLine>> = _captions.asStateFlow()

  /** Změřené fáze poslední interakce (ms). Do logu je píše :app. */
  private val _timings = MutableStateFlow<List<Timing>>(emptyList())
  val timings: StateFlow<List<Timing>> = _timings.asStateFlow()

  private val buttonAnswers = Channel<VoiceIntent>(Channel.CONFLATED)
  private var job: Job? = null

  /** Korutina, ve které právě běží run() nebo askBank() – aby šla zrušit z reportFraud()/stop(). */
  @Volatile private var activeJob: Job? = null

  val isRunning: Boolean get() = job?.isActive == true || activeJob?.isActive == true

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
    activeJob?.cancel()
    voice.stop()
    _state.value = FlowState.Idle
  }

  /** Odpověď tlačítkem na displeji. Funguje vždy, i když zrovna posloucháme hlas. */
  fun answer(intent: VoiceIntent) {
    buttonAnswers.trySend(intent)
  }

  suspend fun run() = interaction {
    try {
      runInternal()
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      onError("interakce", e)
      fail("Něco se pokazilo. Zkuste to prosím znovu.")
    }
  }

  /**
   * Chytré ťuknutí: „Moment.“ a SOUČASNĚ fotka + poslech. QR/faktura má přednost (platba),
   * jinak otázka na banku, jinak dopis, jinak cenovka v cizí měně, jinak „nic jsem nenašla“.
   *
   * @param listen false = rovnou kamera bez poslechu a bez „Moment.“ (tlačítko v režimu Kamera telefonu:
   *   člověk chce fotit, ne mluvit; stav hned [FlowState.Capturing]).
   */
  suspend fun smart(listen: Boolean = true) = interaction {
    try {
      smartInternal(listen)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      onError("interakce", e)
      fail("Něco se pokazilo. Zkuste to prosím znovu.")
    }
  }

  /** Ranní přehled (při prvním připojení brýlí za den nebo z nastavení). */
  suspend fun briefing(stoppedThisWeek: Int) = interaction {
    try {
      val text = Briefing.build(phrases.profile, now(), accountData, stoppedThisWeek)
      _state.value = FlowState.Spoken("Ranní přehled", text)
      voice.tone(Tone.GOT_IT)
      say(text)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      onError("banka", e)
      fail(phrases.bankUnavailable)
    }
  }

  /**
   * Nahlášení podvodného účtu (tlačítko u varování nebo u otázky). Zruší běžící interakci,
   * zavolá [Actions.reportFraud] a poděkuje.
   */
  suspend fun reportFraud() {
    val request =
        when (val s = _state.value) {
          is FlowState.Warned -> s.request
          is FlowState.Asking -> s.request
          is FlowState.Assessed -> s.request
          else -> return
        }
    activeJob?.takeIf { it != coroutineContext[Job] }?.cancel()
    voice.stop()
    actions?.reportFraud(request)
    _state.value = FlowState.Reported(request)
    say(phrases.fraudReported)
  }

  /**
   * Dotaz na banku („Kolik mám na účtu?“, „Kolik jsem tento měsíc utratila?“).
   * Samostatná interakce z tlačítka „Zeptat se banky“. Odpovědi skládají šablony v telefonu, žádné LLM.
   */
  suspend fun askBank() = interaction {
    try {
      askBankInternal()
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      onError("banka", e)
      fail(phrases.bankUnavailable)
    }
  }

  /** Příchozí SMS (app/.../sms/): jen posouzení, nic neříká. Varovat pak přes [warnIncomingText]. */
  fun checkText(text: String): TextVerdict = LinkGuard.check(text, scamScorer)

  /** Podezřelá příchozí SMS: „Právě vám přišla zpráva.“ + varování a nabídka zavolat. Nikdy nevede k platbě. */
  suspend fun warnIncomingText(verdict: TextVerdict) = interaction {
    try {
      say(phrases.incomingSms)
      warnScamText(verdict)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      onError("sms", e)
    }
  }

  private suspend fun interaction(block: suspend () -> Unit) {
    activeJob = coroutineContext[Job]
    _captions.value = emptyList()
    _timings.value = emptyList()
    while (buttonAnswers.tryReceive().isSuccess) Unit // zahodit staré odpovědi
    block()
  }

  private suspend fun askBankInternal() {
    _state.value = FlowState.Listening
    voice.tone(Tone.LISTENING)
    say(phrases.askBankPrompt)
    val today = now().toLocalDate()
    var heard = listenOrButton()
    heard.text?.let { addCaption(CaptionLine(Speaker.USER, it)) }
    var question = understand(heard, today)
    // Nejasná odpověď nebo nepochopená otázka: jednou poradit, na co se lze ptát, a poslouchat znovu.
    if (question == BankQuestion.Unknown) {
      say(phrases.askBankRetry)
      heard = listenOrButton()
      heard.text?.let { addCaption(CaptionLine(Speaker.USER, it)) }
      question = understand(heard, today)
    }
    if (question == BankQuestion.Unknown) {
      say(phrases.bankNotUnderstood)
      _state.value = FlowState.Cancelled
      return
    }
    answerQuestion(question)
  }

  private suspend fun answerQuestion(question: BankQuestion) {
    when (question) {
      BankQuestion.Unknown -> return
      BankQuestion.Atm -> return answerAtm()
      is BankQuestion.Faq -> if (question.id in BankFaq.scamCallIds) return warnScamCall()
      is BankQuestion.ExchangeRate -> {
        val tr = clock()
        val czk = runCatching { rates?.czkFor(question.currency) }.getOrNull()
        record("kurz", clock() - tr)
        val text = bankAnswers.exchangeRate(question.currency, czk)
        _state.value = FlowState.BankAnswer(text, "Kurzy České spořitelny")
        say(text)
        return
      }
      BankQuestion.Help -> {
        val text = bankAnswers.help
        _state.value = FlowState.BankAnswer(text, "Iris")
        say(text)
        return
      }
      else -> Unit
    }
    val data = accountData ?: return fail(phrases.bankUnavailable)
    val tq = clock()
    val text = bankAnswers.answer(question, data)
    record("odpověď banky", clock() - tq)
    _state.value = FlowState.BankAnswer(text, data.sourceLabel)
    say(text)
  }

  private val bankAnswers by lazy { BankAnswers(phrases.profile) { now().toLocalDate() } }

  /** Text (všechny hypotézy) → otázka; když text nic neříká, záložně podle hrubého záměru z klasifikátoru. */
  private suspend fun understand(heard: Heard, today: java.time.LocalDate): BankQuestion {
    val texts = (listOfNotNull(heard.text) + heard.alternatives).distinct()
    val q = BankQuestionParser.parseBest(texts, today)
    if (q != BankQuestion.Unknown) return q
    val coarse =
        when (heard.intent) {
          VoiceIntent.BALANCE -> BankQuestion.Balance
          VoiceIntent.SPENDING -> BankQuestion.Spending(null)
          VoiceIntent.ATM -> BankQuestion.Atm
          else -> BankQuestion.Unknown
        }
    if (coarse != BankQuestion.Unknown) return coarse
    return routeWithLlm(texts.firstOrNull { it.isNotBlank() }, today)
  }

  /** LLM jen při Unknown a neprázdném textu; chyba nebo timeout → Unknown. Do LLM jde jen přepis otázky. */
  private suspend fun routeWithLlm(text: String?, today: java.time.LocalDate): BankQuestion {
    val router = questionRouter ?: return BankQuestion.Unknown
    if (text.isNullOrBlank()) return BankQuestion.Unknown
    val t = clock()
    val routed =
        try {
          withTimeoutOrNull(routerTimeoutMs) { router.route(text, today) }
        } catch (e: CancellationException) {
          throw e
        } catch (e: Exception) {
          onError("LLM otázka", e)
          null
        }
    record("LLM otázka", clock() - t)
    return routed ?: BankQuestion.Unknown
  }

  /** „Kde je bankomat?“ – preferuje bankomat pro nevidomé (persona), data z ČS Places API. */
  private suspend fun answerAtm() {
    val finder = atmFinder ?: return fail(phrases.bankUnavailable)
    val pos = location?.invoke() ?: return fail(phrases.noLocation)
    val t = clock()
    val atm = finder.nearest(pos.first, pos.second, forBlind = true) ?: return fail(phrases.noAtm)
    record("bankomat", clock() - t)
    val text = phrases.atm(atm)
    _state.value = FlowState.BankAnswer(text, "Places API České spořitelny")
    say(text)
  }

  private suspend fun runInternal() {
    val t0 = clock()
    _state.value = FlowState.Listening
    voice.tone(Tone.LISTENING)
    say(phrases.listening)
    record("ťuknutí → první věta", clock() - t0)

    val source = photoSource() ?: return
    _state.value = FlowState.Capturing
    val qr = captureAndRead(source) ?: return
    val request =
        when (qr) {
          is QrResult.Found -> qr.request
          QrResult.NoQr -> return fail(phrases.noQr)
          is QrResult.NotPayment -> return fail(phrases.notPayment)
          is QrResult.Invalid -> return fail(phrases.invalid)
        }
    proceedWithPayment(request, t0)
  }

  /** Brýle nepřipojené: buď kamera telefonu, nebo jasná chyba (ne „brýle nepořídily fotku“). null = ohlášená chyba. */
  private suspend fun photoSource(announce: Boolean = true): PhotoSource? =
      if (photos.state.value == GlassesState.READY) photos
      else if (fallbackPhotos != null) {
        // Z tlačítka bez poslechu člověk míří telefonem – nemluvit mu do toho o brýlích.
        if (announce) say(phrases.disconnected)
        fallbackPhotos
      } else {
        fail(phrases.glassesNotConnected)
        null
      }

  /**
   * Fotka z brýlí; když do [GLASSES_FAST_MS] nepřijde (nebo selže), okamžitě vyfotí telefon (pokud je
   * k dispozici). Na pódiu nesmí být 8 s ticha kvůli pomalému startu kamery brýlí.
   */
  private suspend fun captureWithFallback(source: PhotoSource, waitForPerson: Boolean = false): Photo? {
    val fallback = fallbackPhotos
    if (source !== photos || fallback == null) {
      val limit = if (waitForPerson) cameraWaitTimeoutMs else captureTimeoutMs
      return withTimeoutOrNull(limit) { runCatching { source.capture() }.getOrNull() }
    }
    val t0 = clock()
    val fromGlasses = withTimeoutOrNull(GLASSES_FAST_MS) { runCatching { source.capture() }.getOrNull() }
    if (fromGlasses != null) return fromGlasses
    record("brýle nestihly → telefon", clock() - t0)
    val left = (captureTimeoutMs - (clock() - t0)).coerceAtLeast(1_500)
    return withTimeoutOrNull(left) { runCatching { fallback.capture() }.getOrNull() }
  }

  private suspend fun smartInternal(listen: Boolean = true) {
    val t0 = clock()
    _state.value = if (listen) FlowState.Listening else FlowState.Capturing
    val today = now().toLocalDate()
    val source = photoSource(announce = listen) ?: return

    coroutineScope {
      // Fotka startuje HNED po ťuknutí – souběžně s tónem a „Moment.“ (dřív až po dořečení, ~1 s navíc).
      val tc = clock()
      val photoJob = async { captureWithFallback(source, waitForPerson = !listen) }
      if (listen) {
        voice.tone(Tone.LISTENING)
        if (phrases.moment.isNotBlank()) say(phrases.moment)
        record("ťuknutí → první slovo", clock() - t0)
      }
      _state.value = FlowState.Capturing
      // Poslech souběžně s fotkou. Bez tlačítek (tlačítka patří k otázkám „Zaplatit?“).
      // Mikrofon brýlí (přepnutí Bluetooth) pozastaví kameru brýlí → nejdřív dofotit, pak poslouchat.
      if (listen && voice.switchesAudioRoute) photoJob.join()
      // Bez poslechu (kamera telefonu z tlačítka): nikdo nemluví, člověk míří telefonem – nic neříkat.
      val listening: Deferred<Heard?> =
          if (listen) async { runCatching { voice.listen(smartListenMs) }.getOrNull() } else CompletableDeferred(null)
      // Žádné dlouhé ticho: když uživatel nic neřekl a fotka ještě není, ozvat se („Moment, dívám se.“).
      // Bez poslechu se neozývat: kamera čeká na člověka, „Moment, dívám se.“ by ho popoháněla.
      val workingSaid = AtomicBoolean(!listen)
      val filler = launch {
        val heard = listening.await()
        if (photoJob.isActive && heard?.text.isNullOrBlank() && workingSaid.compareAndSet(false, true)) say(phrases.working)
      }
      var photo = photoJob.await()
      filler.cancel()
      record("fotka", clock() - tc)
      suspend fun readQr(p: Photo?): QrResult? =
          p?.let {
            val tr = clock()
            runCatching { reader.read(it) }.getOrNull().also { record("čtení QR", clock() - tr) }
          }
      var qr = readQr(photo)
      // Druhý a třetí pokus: první snímek bývá rozmazaný (hlava se ještě hýbe) nebo QR z dálky nepřečte.
      // Jen když na fotce nic není (žádný QR, skoro žádný text) a uživatel nemluví – otázce ani dopisu to nebere čas.
      // Každý pokus jen do zbytku rozpočtu (audit #38: dřív až ~9 s ticha) a „Dívám se.“ nejvýš jednou.
      var attempt = 1
      var retryFiller: Job? = null
      // Bez poslechu (kamera telefonu) se znovu nefotí: kamera fotila až po QR kódu v náhledu, nové
      // otevření kamery by obrazovku jen seklo.
      val attempts = if (listen) QR_ATTEMPTS else 1
      while (photo != null && qr is QrResult.NoQr && attempt < attempts && !spoke(listening) && !hasDocumentText(photo)) {
        val left = QR_RETRY_BUDGET_MS - (clock() - tc)
        if (left < QR_RETRY_MIN_MS) break
        attempt++
        if (retryFiller == null && workingSaid.compareAndSet(false, true)) retryFiller = launch { say(phrases.working) }
        val next = withTimeoutOrNull(left) { captureWithFallback(source) } ?: break
        photo = next
        qr = readQr(next)
        record("QR pokus $attempt", clock() - tc)
      }
      retryFiller?.join()

      // 1) Platba má přednost – poslech hned ukončit.
      if (qr is QrResult.Found) {
        listening.cancel()
        voice.stop()
        if (qr.request.source == PaymentSource.INVOICE_TEXT) {
          // Platba přečtená z textu (dopis, SMS): nejdřív LinkGuard. Dopis, který tlačí na „bezpečný účet“
          // nebo posílá odkaz, nesmí skončit otázkou „Zaplatit?“. OCR text má reader v cache.
          val ocr = photo?.let { p -> runCatching { textReader?.text(p) }.getOrNull() }
          val verdict = ocr?.takeIf { it.isNotBlank() }?.let { runCatching { LinkGuard.check(it, scamScorer) }.getOrNull() }
          if (verdict?.suspicious == true) {
            record("ťuknutí → varování SMS", clock() - t0)
            warnScamText(verdict)
            return@coroutineScope
          }
        }
        val letter = if (qr.request.source == PaymentSource.INVOICE_TEXT) photo?.let { letterOf(it) } else null
        letter?.let { say(LetterSummarizer.describe(it, today), private = true) }
        // Skutečný QR na podvodném dopisu / SMS („převeďte úspory na bezpečný účet“): text kolem QR projde
        // LinkGuardem souběžně se Strážcem (audit #18). Scéna A nečeká déle než [QR_TEXT_CHECK_MS].
        val scamCheck =
            if (qr.request.source == PaymentSource.QR && textReader != null && photo != null) {
              val p = photo
              async {
                val tt = clock()
                runCatching { textReader.text(p) }.getOrNull()?.takeIf { it.isNotBlank() }
                    ?.let { runCatching { LinkGuard.check(it, scamScorer) }.getOrNull() }
                    .also { record("text u QR", clock() - tt) }
              }
            } else null
        proceedWithPayment(qr.request, t0, invoiceAnnounced = letter != null, scamCheck = scamCheck)
        scamCheck?.cancel() // fail() před kontrolou (např. bez částky)
        return@coroutineScope
      }

      // Text z fotky (OCR) souběžně s doposloucháním – pro falešné odkazy, dopisy a cenovky.
      val textJob = async { photo?.let { p -> runCatching { textReader?.text(p) }.getOrNull() } }

      // 2) Otázka na banku. Podezřelá zpráva na fotce má ale přednost („Je to pravda?“ u falešné SMS).
      val heard = listening.await()
      heard?.text?.let { addCaption(CaptionLine(Speaker.USER, it)) }
      val text = textJob.await()
      val verdict = text?.takeIf { it.isNotBlank() }?.let { runCatching { LinkGuard.check(it, scamScorer) }.getOrNull() }
      if (verdict?.suspicious == true) {
        record("ťuknutí → varování SMS", clock() - t0)
        warnScamText(verdict)
        return@coroutineScope
      }
      // „Kolik ukazuje terminál?“ / „Kolik mám zaplatit?“ s terminálem před očima: fotka má přednost
      // (jinak by „kolik mám zaplatit“ skončilo u plateb, které čekají na účtu).
      val terminal = TerminalAmount.find(text)
      if (terminal != null && TerminalAmount.isQuestion(heard?.text)) return@coroutineScope speakTerminal(terminal, t0, text)
      // Co fotka umí říct sama (vše lokálně): bankomat, terminál, dopis/účtenka, cenovka, čitelný text.
      val atm = AtmScreen.find(text)
      val letter = LetterSummarizer.parse(text)
      val prices = PriceTag.findAll(text).let { all -> all.filter { it.price.currency == all.firstOrNull()?.price?.currency } }
      val readable = ReadAloud.prepare(text)?.takeIf { verdict?.domain == null }
      val photoAnswers = atm != null || terminal != null || letter != null || prices.isNotEmpty() || readable != null
      // „Přečti mi to“, „co je to za dopis“, „kolik to stojí“ s textem na fotce: odpoví fotka, ne LLM (audit #1).
      val texts = heard?.let { (listOfNotNull(it.text) + it.alternatives).distinct() }.orEmpty()
      val aboutPhoto = !text.isNullOrBlank() && PhotoQuestion.matches(texts, today)
      val question = if (aboutPhoto) BankQuestion.Unknown else heard?.let { understand(it, today) } ?: BankQuestion.Unknown
      // „Mimo téma“ (od pravidel i od LLM) nesmí přebít fotku, na které je co říct.
      if (question != BankQuestion.Unknown && !(question == BankQuestion.OffTopic && photoAnswers)) {
        record("ťuknutí → odpověď", clock() - t0)
        answerQuestion(question)
        return@coroutineScope
      }

      // QR, který není platební / je poškozený – srozumitelná hláška.
      if (qr is QrResult.NotPayment) return@coroutineScope fail(phrases.notPayment)
      if (qr is QrResult.Invalid) return@coroutineScope fail(phrases.invalid)

      // 3) Bankomat (nabídka, poplatek) – jinak by z nabídky byl „dopis“ a z poplatku „terminál“ (audit #27).
      // Obecnou nabídku bez částek přečte ReadAloud („Je tam napsáno…“); bankomat ji řekne, jen když by z ní byl „dopis“
      // nebo je na přečtení moc krátká („Vložte kartu“).
      atm?.takeIf { it !is AtmScreen.Reading.Menu || letter != null || readable == null }?.let { a ->
        val sentence =
            when (a) {
              is AtmScreen.Reading.Fee -> phrases.atmFee(a.amountMinor, a.asksContinue)
              is AtmScreen.Reading.Amounts -> phrases.atmAmounts(a.amountsMinor, a.other)
              is AtmScreen.Reading.Menu -> phrases.atmMenu(a.items)
            }
        _state.value = FlowState.Spoken("Bankomat", sentence)
        voice.tone(Tone.GOT_IT)
        say(sentence)
        return@coroutineScope
      }
      // 4) Terminál s pokynem („Přiložte kartu“, PIN) před dopisem – dopis by z pokynu udělal odesílatele.
      if (terminal?.cardCue == true) return@coroutineScope speakTerminal(terminal, t0, text)
      // 5) Dopis / dokument / účtenka, 6) částka na pokladně bez pokynu (až po dopisu), 7) cenovka v cizí měně, 8) přečtení textu.
      letter?.let { l ->
        val summary = LetterSummarizer.describe(l, today)
        _state.value = FlowState.Spoken(if (l.receipt) "Účtenka" else "Dopis", summary)
        voice.tone(Tone.GOT_IT)
        say(summary, private = true)
        return@coroutineScope
      }
      if (terminal != null) return@coroutineScope speakTerminal(terminal, t0, text)
      if (prices.isNotEmpty()) {
        val rate = runCatching { rates?.czkFor(prices.first().price.currency) }.getOrNull()
        val sentence = PriceTag.sentence(prices, rate)
        _state.value = FlowState.Spoken("Cena v korunách", sentence)
        voice.tone(Tone.GOT_IT)
        say(sentence, private = true)
        return@coroutineScope
      }
      if (photo == null && heard == null) return@coroutineScope fail(phrases.noPhoto)
      // 5) Přečti mi to: čitelný text bez odkazu (cedule, displej bankomatu, návod) Iris přečte. Jen lokálně.
      readable?.let { r ->
        val sentence = phrases.readAloud(r.text, r.truncated)
        _state.value = FlowState.Spoken("Přečteno", sentence)
        voice.tone(Tone.GOT_IT)
        say(sentence, private = true)
        return@coroutineScope
      }
      // Odkaz bez podezřelých znaků: nikdy „je to bezpečné“, jen „nic podezřelého“.
      if (verdict?.domain != null) {
        _state.value = FlowState.Spoken("Zpráva bez varování", phrases.textNothingSuspicious)
        say(phrases.textNothingSuspicious)
        return@coroutineScope
      }
      _state.value = FlowState.Spoken("Nic nenalezeno", phrases.nothingFound)
      say(phrases.nothingFound)
    }
  }

  /** „Terminál ukazuje tisíc dvě stě čtyřicet devět korun. Když částka souhlasí, přiložte kartu.“ Nic neplatí. */
  private suspend fun speakTerminal(t: TerminalAmount.Reading, t0: Long, ocr: String?) {
    record("ťuknutí → částka na terminálu", clock() - t0)
    // Po schválení / zamítnutí už žádná rada „přiložte kartu“ (audit #50).
    val hint =
        when (terminalStatus(ocr)) {
          TerminalStatus.DECLINED -> phrases.terminalDeclined
          TerminalStatus.APPROVED -> phrases.terminalApproved
          TerminalStatus.PENDING -> if (t.pinCue) phrases.terminalEnterPin else phrases.terminalTapCard
        }
    val text = "${phrases.terminalAmount(t.amountMinor)} $hint"
    _state.value = FlowState.Spoken("Částka na terminálu", text)
    voice.tone(Tone.GOT_IT)
    say(text)
  }

  private enum class TerminalStatus { PENDING, APPROVED, DECLINED }

  /** Výsledek platby na displeji terminálu. „Děkujeme“ jen tehdy, když terminál nežádá kartu ani PIN. */
  private fun terminalStatus(ocr: String?): TerminalStatus {
    if (ocr.isNullOrBlank()) return TerminalStatus.PENDING
    val words = IntentClassifier.normalize(ocr).split(Regex("[^a-z]+")).filter { it.isNotEmpty() }
    fun any(vararg stems: String) = words.any { w -> stems.any { w.startsWith(it) } }
    return when {
      any("zamitnut", "odmitnut", "declined", "neuspesn", "neprovedeno", "failed") -> TerminalStatus.DECLINED
      any("schvalen", "prijato", "approved", "zaplaceno", "uspesn", "provedeno") -> TerminalStatus.APPROVED
      any("dekujeme") && !any("prilozte", "vlozte", "zadejte", "pin", "kartu") -> TerminalStatus.APPROVED
      else -> TerminalStatus.PENDING
    }
  }

  private fun spoke(listening: Deferred<Heard?>): Boolean =
      listening.isCompleted && runCatching { listening.getCompleted() }.getOrNull()?.text.isNullOrBlank().not()

  /** Na fotce je dopis / SMS / cenovka (OCR už má reader v cache) – nefotit znovu, zpracovat text. */
  private suspend fun hasDocumentText(photo: Photo): Boolean {
    val text = runCatching { textReader?.text(photo) }.getOrNull() ?: return false
    // Displej terminálu je krátký, ale je to cíl – nefotit znovu.
    return text.count { it.isLetterOrDigit() } >= DOCUMENT_MIN_CHARS || TerminalAmount.find(text) != null
  }

  private suspend fun letterOf(photo: Photo): LetterSummarizer.Letter? =
      runCatching { textReader?.text(photo) }.getOrNull()?.let { LetterSummarizer.parse(it) }

  /** Společná část platby: Strážce → otázka → potvrzení → banka. */
  private suspend fun proceedWithPayment(
      request: PaymentRequest,
      t0: Long,
      invoiceAnnounced: Boolean = false,
      /** LinkGuard nad textem kolem QR (běží souběžně); podezřelý text = varování místo „Zaplatit?“. */
      scamCheck: Deferred<TextVerdict?>? = null,
  ) {
    voice.tone(Tone.GOT_IT)
    if (request.amountMinor == null || request.amountMinor <= 0) return fail(phrases.noAmount)

    // Strážce a kontrola zůstatku souběžně (rychlost: obojí může jít po síti).
    val (risk, enough) =
        coroutineScope {
          val tg = clock()
          val riskAsync = async { guardian.assess(request).also { record("Strážce", clock() - tg) } }
          val fundsAsync =
              async {
                val funds = fundsCheck ?: return@async null
                val tf = clock()
                // Banka max FUNDS_TIMEOUT_MS: první dotaz po obnově tokenu ČS trval na hardwaru 15 s a uživatel
                // celou dobu čekal v tichu. Po timeoutu = nevíme (null), pokračuje se.
                withTimeoutOrNull(FUNDS_TIMEOUT_MS) { runCatching { funds.hasFunds(request) }.getOrNull() }
                    .also { record("kontrola zůstatku", clock() - tf) }
              }
          riskAsync.await() to fundsAsync.await()
        }
    _state.value = FlowState.Assessed(request, risk)

    if (risk.level == RiskLevel.REPORTED) return warnAndOfferCall(request)
    // Kontrakt v2: nesedící jméno se v demu chová jako nahlášený účet – nikdy nenabídne platbu.
    if (risk.level == RiskLevel.NAME_MISMATCH) return warnAndOfferCall(request, phrases.nameMismatchWarning(request))
    // Text kolem QR: jen silné důvody (bezpečný účet, podvržená doména, ML ≥ 0,8), ať účet O2 s www.o2.cz projde.
    val textVerdict = scamCheck?.let { withTimeoutOrNull(QR_TEXT_CHECK_MS) { it.await() } }
    scamCheck?.cancel() // nestihlo = OCR už nezdržuje otázku ani nezatěžuje telefon
    if (textVerdict != null && isStrongScam(textVerdict)) {
      record("ťuknutí → varování SMS", clock() - t0)
      return warnScamText(textVerdict)
    }
    if (risk.level == RiskLevel.UNUSUAL_AMOUNT || risk.level == RiskLevel.DUPLICATE || phrases.isKnownNameMismatch(risk))
        voice.tone(Tone.WARNING)
    if (request.source == PaymentSource.INVOICE_TEXT && !invoiceAnnounced) say(phrases.invoiceFromText)
    if (enough == false) return fail(phrases.insufficientFunds)

    record("ťuknutí → otázka", clock() - t0)
    when (askForConsent(request, risk)) {
      ConsentResult.YES -> Unit
      ConsentResult.NO -> {
        say(phrases.cancelled)
        _state.value = FlowState.Cancelled
        return
      }
      ConsentResult.GAVE_UP -> {
        _state.value = FlowState.Cancelled
        return
      }
    }

    if (confirmPolicy.voiceOnly(request, risk)) {
      say(phrases.voiceConfirmed)
    } else {
      _state.value = FlowState.AwaitingBiometric(request)
      val sign = if (phoneAway()) phrases.pullOutPhone(request, risk) else phrases.beforeBiometric(request, risk)
      say(sign, private = fromQr(sign, request))
      val ta = clock()
      val authorized = authorizer.authorize(request)
      record("otisk", clock() - ta)
      if (!authorized) {
        // Stav nejdřív: obrazovka nesmí během věty dál ukazovat „Přiložte prst“ (výzva k otisku vs. „nebyla potvrzena“).
        _state.value = FlowState.Cancelled
        say(phrases.notConfirmed)
        return
      }
    }

    _state.value = FlowState.Paying(request)
    val tb = clock()
    val result =
        bank.pay(request) {
          _state.value = FlowState.AwaitingBankSignature(request)
          say(phrases.confirmInGeorge)
        }
    record("banka", clock() - tb)
    when (result) {
      is PaymentResult.Paid -> {
        val at = now()
        history?.record(
            PastPayment(
                iban = Iban.normalize(request.iban),
                amountMinor = request.amountMinor,
                date = at.toLocalDate(),
                name = request.recipientName,
                variableSymbol = request.variableSymbol,
                time = at.toLocalTime().withSecond(0).withNano(0),
            ))
        voice.tone(Tone.SUCCESS)
        say(phrases.paid(result.transactionId))
        _state.value = FlowState.Done(request, result.transactionId)
      }
      is PaymentResult.Rejected -> fail(phrases.rejected(result.reason))
    }
  }

  /**
   * Fotka + čtení QR. Když to trvá déle než [WORKING_AFTER_MS], řekne „Moment, dívám se.“ –
   * jen jednou a další věta počká, až dořekne. null = už ohlášená chyba.
   */
  private suspend fun captureAndRead(source: PhotoSource): QrResult? = coroutineScope {
    val started = AtomicBoolean(false)
    val filler = launch {
      delay(WORKING_AFTER_MS)
      started.set(true)
      say(phrases.working)
    }
    val tc = clock()
    val photo = captureWithFallback(source)
    record("fotka", clock() - tc)
    val result =
        if (photo == null) null
        else {
          val tr = clock()
          reader.read(photo).also { record("čtení QR", clock() - tr) }
        }
    if (started.get()) filler.join() else filler.cancel()
    if (photo == null) fail(phrases.noPhoto)
    result
  }

  /** Varování Strážce a nabídka zavolat blízké osobě. Platba se nikdy nenabídne. */
  private suspend fun warnAndOfferCall(request: PaymentRequest, text: String = phrases.warning()) {
    voice.tone(Tone.WARNING)
    say(text, warning = true)
    _state.value = FlowState.Warned(request)
    val contact = phrases.trustedContactDative ?: return
    closeAfterWarning(offerCall(contact, WarningKind.PAYMENT), phrases.noPaymentMade)
  }

  /** Podezřelá zpráva (LinkGuard): varování pomalu, nabídka zavolat blízké osobě. Nikdy nevede k platbě. */
  private suspend fun warnScamText(verdict: TextVerdict) {
    val text = phrases.scamText(verdict)
    _state.value = FlowState.ScamText(verdict, text)
    voice.tone(Tone.WARNING)
    say(text, warning = true)
    val contact = phrases.trustedContactDative ?: return
    // Audit #46: dřív po „ne“ ticho – Marie nevěděla, jestli ji Iris slyšela.
    closeAfterWarning(offerCall(contact, WarningKind.SCAM_TEXT), phrases.scamTextDeclined)
  }

  /** Podvodný hovor („volá mi banka“): varování pomalu, nabídka zavolat blízké osobě. Nikdy nevede k platbě. */
  private suspend fun warnScamCall() {
    val text = phrases.scamCall()
    _state.value = FlowState.ScamCall(text)
    voice.tone(Tone.WARNING)
    say(text, warning = true)
    val contact = phrases.trustedContactDative ?: return
    closeAfterWarning(offerCall(contact, WarningKind.SCAM_CALL), phrases.scamCallDeclined)
  }

  private enum class CallOutcome { CALLED, DECLINED, SILENT }

  /** Zakončení varování bez volání. Na ticho bez „Dobře.“ (nikdo nic neřekl). */
  private suspend fun closeAfterWarning(outcome: CallOutcome, declined: String) {
    when (outcome) {
      CallOutcome.CALLED -> Unit
      CallOutcome.DECLINED -> say(declined)
      CallOutcome.SILENT -> say(declined.removePrefix("Dobře. "))
    }
  }

  /**
   * Po varování: „Chcete zavolat Lence?“. Stačí „ano“, ale i „zavolej Lence“, „zavolat“, „Lence“ (dřív jen „ano“ –
   * „zavolat Lence“ skončilo jako nejasné a nic se nestalo). Nejasná odpověď = jednou se zeptat znovu.
   * Vrací CALLED i tehdy, když Iris poradila zavolat bance sami – pak už žádná závěrečná věta.
   */
  private suspend fun offerCall(contact: String, after: WarningKind): CallOutcome {
    var heard = listenOrButton()
    heard.text?.let { addCaption(CaptionLine(Speaker.USER, it)) }
    var decision = CallIntent.decide(heard, contact)
    if (decision == CallIntent.Decision.NONE && heard.intent == VoiceIntent.UNCLEAR && !heard.text.isNullOrBlank()) {
      say(phrases.callRetry(contact))
      heard = listenOrButton()
      heard.text?.let { addCaption(CaptionLine(Speaker.USER, it)) }
      decision = CallIntent.decide(heard, contact)
    }
    // „Zavolej bance“: Iris bance nevolá a nevolá ani blízké osobě – poradí číslo z karty (audit #17).
    if (decision == CallIntent.Decision.BANK) {
      say(phrases.callBankYourself)
      return CallOutcome.CALLED
    }
    if (decision != CallIntent.Decision.CALL) {
      return if (heard.intent == VoiceIntent.TIMEOUT) CallOutcome.SILENT else CallOutcome.DECLINED
    }
    _state.value = FlowState.CallingContact(contact, after)
    say(phrases.calling(contact))
    actions?.callTrustedContact()
    return CallOutcome.CALLED
  }

  /** Co znamená odpověď na „Zaplatit?“ – záměr z IntentClassifier, upřesněný podle slov (audit #9). */
  private enum class Consent { YES, NO, REPEAT, DETAILS, INFO, WAIT, SILENCE, UNCLEAR }

  private fun consentOf(heard: Heard): Consent {
    when (heard.intent) {
      VoiceIntent.NO, VoiceIntent.CANCEL -> return Consent.NO // „ne“ má vždy přednost (bezpečný směr)
      VoiceIntent.TIMEOUT -> if (heard.text.isNullOrBlank()) return Consent.SILENCE
      else -> Unit
    }
    val texts = (listOfNotNull(heard.text) + heard.alternatives).filter { it.isNotBlank() }
    val words = texts.map { t -> IntentClassifier.normalize(t).split(Regex("[^a-z]+")).filter { it.isNotEmpty() } }
    fun anyWord(set: Set<String>) = words.any { ws -> ws.any { it in set } }
    // „počkej ano“, „ano, počkejte chvilku“: ještě se nerozhodla – počkat, nikdy to nebrat jako ano.
    if (anyWord(WAIT_WORDS)) return Consent.WAIT
    // „kolik to je“, „jo, ale komu to jde“: otázka, ne souhlas. Odpověď: částka a konec účtu.
    if (anyWord(QUESTION_WORDS)) return Consent.INFO
    // „co?“, „prosím?“, „jak?“ samotné = nezaslechla otázku.
    if (words.firstOrNull()?.let { it.size in 1..2 && it.all { w -> w in REPEAT_WORDS } } == true) return Consent.REPEAT
    return when (heard.intent) {
      VoiceIntent.YES -> Consent.YES
      VoiceIntent.REPEAT -> Consent.REPEAT
      VoiceIntent.DETAILS -> Consent.DETAILS
      VoiceIntent.TIMEOUT -> Consent.SILENCE
      else -> Consent.UNCLEAR
    }
  }

  /** Výsledek otázky „Zaplatit?“. GAVE_UP = bez odpovědi; věta „nic se nezaplatilo“ už zazněla. */
  private enum class ConsentResult { YES, NO, GAVE_UP }

  /**
   * „Zaplatit?“ – hlas i tlačítka v každém kole (audit #4: dřív po dvou nejasných jen tlačítka bez časového
   * limitu). Ticho se nepočítá jako nejasná odpověď, jen se otázka zopakuje; po ~[CONSENT_SILENCE_MS] ticha
   * nebo po [MAX_TURNS] kolech Iris platbu zruší a řekne, že se nic nezaplatilo.
   */
  private suspend fun askForConsent(request: PaymentRequest, risk: RiskAssessment): ConsentResult {
    val question = phrases.question(request, risk)
    var unclear = 0
    var silentMs = 0L
    var prompt = question
    val warning = risk.level == RiskLevel.UNUSUAL_AMOUNT || risk.level == RiskLevel.DUPLICATE || phrases.isKnownNameMismatch(risk)
    repeat(MAX_TURNS) {
      _state.value = FlowState.Asking(request, risk, buttonsOnly = unclear >= 2)
      say(prompt, warning = warning, private = fromQr(prompt, request))
      val tl = clock()
      val heard = listenOrButton()
      record("odpověď uživatele", clock() - tl)
      heard.text?.let { addCaption(CaptionLine(Speaker.USER, it)) }
      when (consentOf(heard)) {
        Consent.YES -> return ConsentResult.YES
        Consent.NO -> return ConsentResult.NO
        Consent.REPEAT -> prompt = question
        Consent.DETAILS -> prompt = phrases.details(request, risk) + " " + question
        Consent.INFO -> prompt = phrases.consentInfo(request)
        Consent.WAIT -> prompt = phrases.consentWait
        Consent.SILENCE -> {
          silentMs += listenTimeoutMs
          if (silentMs >= CONSENT_SILENCE_MS) {
            say(phrases.noAnswerCancelled)
            return ConsentResult.GAVE_UP
          }
          prompt = question
        }
        Consent.UNCLEAR -> {
          unclear++
          prompt = if (unclear >= 2) phrases.useButtons else phrases.onlyYesNo
        }
      }
    }
    say(if (silentMs > 0 && unclear == 0) phrases.noAnswerCancelled else phrases.notUnderstoodCancelled)
    return ConsentResult.GAVE_UP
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

  /** private = text z fotky (dopis, SMS, cedule, jméno/zpráva z QR): nikdy do online hlasu (audit #34). */
  private suspend fun say(text: String, slow: Boolean = false, warning: Boolean = false, private: Boolean = false) {
    addCaption(CaptionLine(Speaker.APP, text, warning))
    if (private) voice.speakPrivate(text, slow) else voice.speak(text, slow)
  }

  /** Věta obsahuje jméno nebo zprávu přečtenou z QR / faktury. */
  private fun fromQr(text: String, request: PaymentRequest): Boolean =
      listOfNotNull(request.recipientName, request.message).any { it.isNotBlank() && it in text }

  /** U skutečného QR stačí k varování jen silný důvod – běžná faktura s odkazem na web dodavatele projde. */
  private fun isStrongScam(v: TextVerdict): Boolean =
      v.suspicious &&
          (ScamReason.SAFE_ACCOUNT in v.reasons || ScamReason.LOOKALIKE_DOMAIN in v.reasons || v.score >= QR_TEXT_ML_MIN)

  private suspend fun fail(message: String) {
    voice.tone(Tone.ERROR)
    say(message)
    _state.value = FlowState.Failed(message)
  }

  private fun addCaption(line: CaptionLine) {
    _captions.update { (it + line).takeLast(MAX_CAPTIONS) }
  }

  private fun record(phase: String, ms: Long) {
    _timings.update { it + Timing(phase, ms) }
  }

  companion object {
    private const val MAX_TURNS = 6
    /** Po kolika ms ticha u „Zaplatit?“ Iris platbu zruší (audit #4). */
    const val CONSENT_SILENCE_MS = 18_000L
    /** Další fotka QR jen tehdy, když do konce rozpočtu zbývá aspoň tolik (audit #38). */
    const val QR_RETRY_MIN_MS = 1_500L
    private val WAIT_WORDS = setOf("pockej", "pockejte", "moment", "momentik", "chvilku", "chvilicku", "vydrz", "vydrzte", "pomalu")
    private val QUESTION_WORDS =
        setOf("kolik", "komu", "kam", "kdo", "castka", "castku", "ucet", "uctu", "cislo", "stoji", "kdy", "proc", "odkud")
    private val REPEAT_WORDS = setOf("co", "coze", "prosim", "jak", "jakze", "pardon", "promin", "prominte")
    private const val MAX_CAPTIONS = 12
    const val WORKING_AFTER_MS = 1_200L
    /** Kamera brýlí se po startu rozjíždí až ~4 s; telefon je jen záloha (často v kapse). */
    const val GLASSES_FAST_MS = 6_500L
    /** Kolik fotek nejvýš zkusit, než Iris řekne „nic jsem nenašla“. */
    const val QR_ATTEMPTS = 3
    /** Další fotka jen do této doby od ťuknutí. */
    const val QR_RETRY_BUDGET_MS = 5_000L
    /** Od kolika písmen/číslic je na fotce dokument (dopis, SMS) a další fotka se nedělá. */
    const val DOCUMENT_MIN_CHARS = 40
    /** Kontrola zůstatku v bance nesmí zdržet otázku ani varování. */
    const val FUNDS_TIMEOUT_MS = 700L
    /** Kolik nejvýš čekat na OCR + LinkGuard textu kolem skutečného QR (běží souběžně se Strážcem). */
    const val QR_TEXT_CHECK_MS = 900L
    /** ML skóre, od kterého text kolem QR sám o sobě zastaví platbu. */
    const val QR_TEXT_ML_MIN = 0.8
  }
}
