package cz.druheoci.voice

import android.content.Context
import android.content.Intent
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import cz.druheoci.core.VoiceText
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import cz.druheoci.core.Heard
import cz.druheoci.core.IntentClassifier
import cz.druheoci.core.Tone
import cz.druheoci.core.VoiceIO
import cz.druheoci.core.VoiceIntent
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.resume
import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Český hlas přes Android TTS a SpeechRecognizer.
 *
 * Bluetooth: [beginInteraction] přepne komunikační zařízení na mikrofon brýlí (SCO/HFP) jednou
 * na celou interakci, [endInteraction] ho vrátí. Přepnutí trvá 0,5–1,5 s, proto ne pro každou větu.
 * OVĚŘIT na skutečných brýlích, že SpeechRecognizer opravdu poslouchá jejich mikrofon (M1b).
 */
class AndroidVoiceIO(private val context: Context) : VoiceIO {
  private val audio = context.getSystemService(AudioManager::class.java)
  private val ttsReady = CompletableDeferred<Boolean>()
  private val pending = ConcurrentHashMap<String, CancellableContinuation<Unit>>()
  private var recognizer: SpeechRecognizer? = null
  private var usingSco = false

  private val _status = MutableStateFlow("Hlas se připravuje…")
  /** Stav pro ladicí panel (který mikrofon, jestli je český hlas). */
  val status: StateFlow<String> = _status

  private val _listenState = MutableStateFlow(ListenState.IDLE)
  /** Stav poslechu pro UI. */
  val listenState: StateFlow<ListenState> = _listenState

  private val _partialText = MutableStateFlow<String?>(null)
  /** Průběžný přepis toho, co uživatel říká (a nakonec výsledek). */
  val partialText: StateFlow<String?> = _partialText

  private val _lastErrorText = MutableStateFlow<String?>(null)
  /** Poslední chyba rozpoznávání česky, s radou co udělat. null = bez chyby. */
  val lastErrorText: StateFlow<String?> = _lastErrorText

  private val mainHandler = Handler(Looper.getMainLooper())

  /** Trvalý kanál pro tóny + ticho, které drží Bluetooth vzhůru; audio focus na celou interakci. */
  private val output = AudioOutput(context)

  /** Ztlumené systémové streamy kvůli pípnutí rozpoznávače Google (earcon). */
  @Volatile private var earconsMuted = false

  /** SCO je zapnuté, ale ještě nevíme, jestli je zařízení opravdu aktivní. */
  @Volatile private var scoPending = false

  private val tts: TextToSpeech =
      TextToSpeech(context.applicationContext) { code ->
        if (code != TextToSpeech.SUCCESS) {
          _status.value = "TTS se nespustil."
          ttsReady.complete(false)
          return@TextToSpeech
        }
        val r = tts.setLanguage(CZECH)
        if (r == TextToSpeech.LANG_MISSING_DATA || r == TextToSpeech.LANG_NOT_SUPPORTED) {
          _status.value = "Chybí český hlas. Nainstalujte ho v Nastavení → Převod textu na řeč."
          ttsReady.complete(false)
        } else {
          val v = pickBestCzechVoice()
          _status.value = if (v != null) "Český hlas připraven (${v.name})." else "Český hlas připraven."
          ttsReady.complete(true)
        }
      }

  /**
   * Nejlepší místní český hlas: nainstalovaný, bez sítě (síťové hlasy mají prodlevu a na pódiu nemusí být Wi-Fi),
   * nejvyšší kvalita, pak nejnižší latence. Když žádný nevyhovuje, zůstane výchozí hlas jazyka.
   */
  private fun pickBestCzechVoice(): android.speech.tts.Voice? =
      runCatching {
            tts.voices
                .orEmpty()
                .filter { it.locale.language == "cs" && !it.isNetworkConnectionRequired }
                .filterNot { TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED in it.features.orEmpty() }
                .maxWithOrNull(compareBy<android.speech.tts.Voice> { it.quality }.thenByDescending { it.latency })
                ?.also { v ->
                  tts.voice = v
                  Log.i(TAG, "hlas: místní ${v.name} (kvalita ${v.quality}, latence ${v.latency})")
                }
          }
          .getOrNull()

  /** Nahrávky a ElevenLabs (viz [RecordedVoice]); null = jen místní TTS. Nastavuje MainViewModel. */
  @Volatile var recorded: RecordedVoice? = null

  init {
    tts.setOnUtteranceProgressListener(
        object : UtteranceProgressListener() {
          override fun onStart(id: String) {}

          override fun onDone(id: String) {
            pending.remove(id)?.resume(Unit)
          }

          @Deprecated("Deprecated in Java")
          override fun onError(id: String) {
            pending.remove(id)?.resume(Unit)
          }

          override fun onStop(id: String, interrupted: Boolean) {
            pending.remove(id)?.resume(Unit)
          }
        })
  }

  /** Zavolat při ťuknutí: přepne zvuk na brýle (pokud jsou připojené jako Bluetooth headset). */
  /**
   * false (výchozí) = řeč do brýlí v plné kvalitě (Bluetooth A2DP), poslouchá mikrofon telefonu.
   * true = experimentální mikrofon brýlí přes SCO (telefonní kvalita, přepnutí zvuku).
   */
  @Volatile var useGlassesMic: Boolean = false

  /** Bluetooth potřebuje chvilku po probuzení, jinak je první věta („Moment.“) potichu / useknutá. */
  @Volatile private var warmUntil = 0L

  fun beginInteraction() {
    output.begin()
    warmUntil = System.currentTimeMillis() + WARMUP_MS
    if (!useGlassesMic) {
      usingSco = false
      scoPending = false
      applyAudioAttributes()
      _status.value = "Zvuk: brýle/sluchátka, mikrofon: telefon."
      return
    }
    // Mikrofon brýlí až při prvním poslechu: první věta a fotka z brýlí proběhnou v kvalitním A2DP
    // (přepnutí do SCO pozastaví kameru i session brýlí).
    usingSco = false
    scoPending = false
    scoWanted = true
    applyAudioAttributes()
    _status.value = "Zvuk: brýle, mikrofon brýlí se zapne při poslechu."
  }

  @Volatile private var scoWanted = false

  /** Kdy se naposledy měnila zvuková trasa (přepnutí do SCO a zpět posílá z brýlí falešné pauzy). */
  @Volatile var lastRouteChangeMs = 0L
    private set

  override val switchesAudioRoute: Boolean
    get() = useGlassesMic

  private fun switchToGlassesMicIfWanted() {
    if (!scoWanted || usingSco) return
    scoWanted = false
    lastRouteChangeMs = System.currentTimeMillis()
    usingSco = routeToBluetooth()
    scoPending = usingSco
    applyAudioAttributes()
    _status.value = if (usingSco) "Mikrofon a zvuk: Bluetooth (brýle)." else "Mikrofon a zvuk: telefon."
  }

  private fun applyAudioAttributes() {
    output.setVoiceCall(usingSco)
    tts.setAudioAttributes(output.currentAttributes)
  }

  /**
   * Počká, až je Bluetooth (SCO) opravdu aktivní (max 1,5 s). Jinak by se usekl začátek věty
   * a rozpoznávač by dostal ticho. Když se nepodaří, vrátí zvuk do telefonu.
   */
  private suspend fun ensureRoute() {
    if (!scoPending) return
    val start = System.currentTimeMillis()
    while (System.currentTimeMillis() - start < SCO_WAIT_MS) {
      if (scoActive()) {
        scoPending = false
        lastRouteChangeMs = System.currentTimeMillis()
        _status.value = "Mikrofon a zvuk: Bluetooth (brýle)."
        Log.i(TAG, "LATENCE Bluetooth SCO aktivní: ${System.currentTimeMillis() - start} ms")
        delay(SCO_SETTLE_MS)
        return
      }
      delay(100)
    }
    scoPending = false
    Log.w(TAG, "Bluetooth SCO se do ${SCO_WAIT_MS} ms neaktivovalo → telefon")
    fallBackToPhone("Bluetooth se nepřipojil, zvuk i mikrofon jsou v telefonu.")
  }

  private fun scoActive(): Boolean =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        audio.communicationDevice?.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO
      } else {
        @Suppress("DEPRECATION") audio.isBluetoothScoOn
      }

  private fun fallBackToPhone(statusText: String) {
    releaseSco()
    applyAudioAttributes()
    _status.value = statusText
  }

  /** Konec interakce: SCO vrátit hned, kanál s tichem a focus pustit až po ~2 s. */
  fun endInteraction() {
    scoWanted = false
    if (usingSco) lastRouteChangeMs = System.currentTimeMillis()
    releaseSco()
    output.endLater()
  }

  private fun releaseSco() {
    if (!usingSco) return
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
      audio.clearCommunicationDevice()
    } else {
      @Suppress("DEPRECATION") audio.stopBluetoothSco()
      @Suppress("DEPRECATION") audio.isBluetoothScoOn = false
    }
    audio.mode = AudioManager.MODE_NORMAL
    usingSco = false
  }

  private fun routeToBluetooth(): Boolean =
      try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
          val bt = audio.availableCommunicationDevices.firstOrNull { it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO }
          if (bt != null) {
            audio.mode = AudioManager.MODE_IN_COMMUNICATION
            audio.setCommunicationDevice(bt)
          } else false
        } else {
          @Suppress("DEPRECATION")
          if (audio.isBluetoothScoAvailableOffCall) {
            audio.mode = AudioManager.MODE_IN_COMMUNICATION
            @Suppress("DEPRECATION") audio.startBluetoothSco()
            @Suppress("DEPRECATION") audio.isBluetoothScoOn = true
            true
          } else false
        }
      } catch (e: Exception) {
        Log.w(TAG, "Bluetooth SCO selhal", e)
        false
      }

  override suspend fun tone(tone: Tone) {
    ensureRoute()
    val pcm =
        when (tone) {
          Tone.LISTENING -> Tones.listening
          Tone.GOT_IT -> Tones.gotIt
          Tone.WARNING -> Tones.warning
          Tone.SUCCESS -> Tones.success
          Tone.ERROR -> Tones.error
        }
    output.play(pcm)
  }

  override suspend fun speak(text: String, slow: Boolean) = speak(text, slow, cloudOk = true)

  /** Text z fotky: nahrávka nebo místní TTS, nikdy ElevenLabs (audit #34). */
  override suspend fun speakPrivate(text: String, slow: Boolean) = speak(text, slow, cloudOk = false)

  private suspend fun speak(text: String, slow: Boolean, cloudOk: Boolean) {
    val clips = recorded?.let { r -> runCatching { r.clipsFor(text, cloudOk) }.getOrNull() }
    ensureRoute()
    (warmUntil - System.currentTimeMillis()).takeIf { it > 0 }?.let { delay(it) }
    var rest = text
    if (clips != null) {
      val failed = recorded!!.play(clips, slow, usingSco)
      if (failed < 0) return
      rest = if (clips.size == 1) text else VoiceText.sentences(text).drop(failed).joinToString(" ")
    }
    speakLocal(rest, slow)
  }

  /** Místní TTS: tempo 1,0 (pomalu 0,8), věty zvlášť s krátkou pauzou mezi nimi. */
  private suspend fun speakLocal(text: String, slow: Boolean) {
    if (!ttsReady.await()) return
    val sentences = VoiceText.sentences(text).ifEmpty { return }
    tts.setSpeechRate(if (slow) 0.8f else 1.0f)
    tts.playSilentUtterance(150, TextToSpeech.QUEUE_ADD, null)
    val id = UUID.randomUUID().toString()
    suspendCancellableCoroutine { cont ->
      pending[id] = cont
      cont.invokeOnCancellation {
        pending.remove(id)
        tts.stop()
      }
      sentences.forEachIndexed { i, s ->
        if (i > 0) tts.playSilentUtterance(SENTENCE_PAUSE_MS, TextToSpeech.QUEUE_ADD, null)
        tts.speak(VoiceText.spoken(s), TextToSpeech.QUEUE_ADD, Bundle(), if (i == sentences.lastIndex) id else null)
      }
    }
  }

  override suspend fun listen(timeoutMs: Long): Heard {
    if (!SpeechRecognizer.isRecognitionAvailable(context)) {
      setError("V telefonu není dostupné rozpoznávání řeči (aplikace Google / Speech Services).")
      return Heard(VoiceIntent.UNCLEAR, null)
    }
    switchToGlassesMicIfWanted()
    ensureRoute()
    _partialText.value = null
    _lastErrorText.value = null
    val deadline = System.currentTimeMillis() + timeoutMs + LISTEN_GRACE_MS
    val plan = recognizerPlan()
    var planIndex = 0
    var config = plan[0]
    var attempt = 1
    try {
      while (true) {
        val left = deadline - System.currentTimeMillis()
        if (left <= 0) return Heard(VoiceIntent.TIMEOUT).also { _listenState.value = ListenState.IDLE }
        val outcome =
            withContext(Dispatchers.Main) { withTimeoutOrNull(left) { recognizeOnce(timeoutMs, config) } }
                ?: return Heard(VoiceIntent.TIMEOUT).also { _listenState.value = ListenState.IDLE }
        when (outcome) {
          is Outcome.Result -> {
            _listenState.value = ListenState.HEARD
            return outcome.heard
          }
          is Outcome.Failure -> {
            val partial = _partialText.value
            if ((outcome.code == SpeechRecognizer.ERROR_NO_MATCH || outcome.code in NETWORK_ERRORS) && !partial.isNullOrBlank()) {
              Log.i(TAG, "rozpoznávání: ${errorName(outcome.code)}, ale průběžně zachyceno – použiji přepis")
              _listenState.value = ListenState.HEARD
              return IntentClassifier.classify(listOf(partial))
            }
            Log.i(TAG, "rozpoznávání: pokus $attempt, chyba ${outcome.code} ${errorName(outcome.code)} po ${outcome.elapsedMs} ms (posloucháno: ${outcome.wasListening})")
            val early = outcome.elapsedMs < EARLY_ERROR_MS || !outcome.wasListening
            if (attempt < MAX_ATTEMPTS && (early || outcome.code in RETRYABLE)) {
              if (outcome.code in AUDIO_ERRORS && usingSco) {
                Log.i(TAG, "rozpoznávání: chyba zvuku přes Bluetooth → zkouším mikrofon telefonu")
                fallBackToPhone("Mikrofon brýlí nefungoval, poslouchám telefonem.")
              }
              // Další služba z plánu (jazyková chyba = tahle služba češtinu neumí); když už žádná není,
              // jazyková chyba je konečná, jiné rané chyby zkusíme na stejné službě znovu.
              val langError = outcome.code == ERR_LANGUAGE_NOT_SUPPORTED || outcome.code == ERR_LANGUAGE_UNAVAILABLE
              // Chyba sítě (slabá Wi-Fi): rovnou offline rozpoznávání, ne další online služba (audit #31).
              val offline = plan.indexOfFirst { it.preferOffline }
              if (outcome.code in NETWORK_ERRORS && offline > planIndex) {
                Log.i(TAG, "rozpoznávání: chyba sítě → zkouším offline rozpoznávání")
                planIndex = offline
              } else if (planIndex + 1 < plan.size) planIndex++ else if (langError) return finalFailure(outcome)
              config = plan[planIndex]
              attempt++
              continue
            }
            return finalFailure(outcome)
          }
        }
      }
    } finally {
      if (_listenState.value == ListenState.PREPARING || _listenState.value == ListenState.LISTENING) {
        _listenState.value = ListenState.IDLE
      }
    }
  }

  /**
   * Pořadí rozpoznávačů. Na Pixelu je výchozí služba „Speech Services“ v telefonu, která češtinu
   * nemusí mít staženou (chyba 12). Rozpoznávač aplikace Google umí češtinu online.
   */
  private fun recognizerPlan(): List<RecognizerConfig> {
    val services =
        context.packageManager
            .queryIntentServices(Intent(android.speech.RecognitionService.SERVICE_INTERFACE), 0)
            .map { android.content.ComponentName(it.serviceInfo.packageName, it.serviceInfo.name) }
    val google = services.filter { it.packageName == GOOGLE_APP }
    val others = services.filter { it.packageName != GOOGLE_APP }
    Log.i(TAG, "rozpoznávání: služby ${services.joinToString { it.packageName }}")
    val plan = mutableListOf<RecognizerConfig>()
    google.forEach { plan += RecognizerConfig(preferOffline = false, onDevice = false, component = it) }
    plan += RecognizerConfig(preferOffline = false, onDevice = false)
    others.forEach { plan += RecognizerConfig(preferOffline = false, onDevice = false, component = it) }
    plan += RecognizerConfig(preferOffline = true, onDevice = false)
    return plan.distinct()
  }

  /** Druhý pokus: online místo offline, on-device při chybějícím jazyce, telefon místo Bluetooth při chybě zvuku. */
  private fun nextConfig(current: RecognizerConfig, code: Int): RecognizerConfig {
    if (code in AUDIO_ERRORS && usingSco) {
      Log.i(TAG, "rozpoznávání: chyba zvuku přes Bluetooth → zkouším mikrofon telefonu")
      fallBackToPhone("Mikrofon brýlí nefungoval, poslouchám telefonem.")
    }
    val langError = code == ERR_LANGUAGE_NOT_SUPPORTED || code == ERR_LANGUAGE_UNAVAILABLE
    val onDevice =
        langError && !current.onDevice && Build.VERSION.SDK_INT >= 33 &&
            SpeechRecognizer.isOnDeviceRecognitionAvailable(context)
    return RecognizerConfig(preferOffline = false, onDevice = onDevice)
  }

  private fun finalFailure(f: Outcome.Failure): Heard {
    val intent =
        when (f.code) {
          SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> VoiceIntent.TIMEOUT
          SpeechRecognizer.ERROR_NO_MATCH -> VoiceIntent.UNCLEAR
          else -> {
            setError(errorText(f.code))
            VoiceIntent.UNCLEAR
          }
        }
    if (intent != VoiceIntent.UNCLEAR || f.code == SpeechRecognizer.ERROR_NO_MATCH) {
      _listenState.value = ListenState.IDLE
    }
    return Heard(intent)
  }

  private fun setError(text: String) {
    _lastErrorText.value = text
    _listenState.value = ListenState.ERROR
  }

  private data class RecognizerConfig(val preferOffline: Boolean, val onDevice: Boolean, val component: android.content.ComponentName? = null)

  private sealed interface Outcome {
    data class Result(val heard: Heard) : Outcome

    data class Failure(val code: Int, val elapsedMs: Long, val wasListening: Boolean) : Outcome
  }

  private suspend fun recognizeOnce(timeoutMs: Long, config: RecognizerConfig): Outcome =
      suspendCancellableCoroutine { cont ->
        _listenState.value = ListenState.PREPARING
        val sr =
            if (config.onDevice && Build.VERSION.SDK_INT >= 33) SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
            else if (config.component != null) SpeechRecognizer.createSpeechRecognizer(context, config.component)
            else SpeechRecognizer.createSpeechRecognizer(context)
        recognizer = sr
        val startedAt = System.currentTimeMillis()
        var listening = false
        fun finish(o: Outcome) {
          unmuteEarcons()
          if (cont.isActive) cont.resume(o)
          runCatching { sr.destroy() } // může přijít i po zrušení, které ho už zničilo
          if (recognizer === sr) recognizer = null
        }
        sr.setRecognitionListener(
            object : RecognitionListener {
              override fun onReadyForSpeech(params: Bundle?) {
                listening = true
                _listenState.value = ListenState.LISTENING
                // Pípnutí rozpoznávače Google dohraje (ztlumené), pak teprve náš tón „mluvte teď“.
                mainHandler.postDelayed(
                    {
                      unmuteEarcons()
                      if (listening && recognizer === sr) output.enqueue(Tones.speakNow)
                    },
                    EARCON_GUARD_MS)
              }

              override fun onResults(results: Bundle) {
                val list = results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
                if (list.isEmpty()) {
                  finish(Outcome.Failure(SpeechRecognizer.ERROR_NO_MATCH, System.currentTimeMillis() - startedAt, listening))
                } else {
                  _partialText.value = list.first()
                  finish(Outcome.Result(IntentClassifier.classify(list)))
                }
              }

              override fun onError(error: Int) {
                finish(Outcome.Failure(error, System.currentTimeMillis() - startedAt, listening))
              }

              override fun onPartialResults(partialResults: Bundle?) {
                partialResults
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                    ?.takeIf { it.isNotBlank() }
                    ?.let { _partialText.value = it }
              }

              override fun onEndOfSpeech() {
                // Krátký tón „slyšela jsem“ – uživatel ví, že může přestat mluvit.
                output.enqueue(Tones.heard)
              }

              override fun onBeginningOfSpeech() {}

              override fun onRmsChanged(rmsdB: Float) {}

              override fun onBufferReceived(buffer: ByteArray?) {}

              override fun onEvent(eventType: Int, params: Bundle?) {}
            })
        val intent =
            Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
              putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
              putExtra(RecognizerIntent.EXTRA_LANGUAGE, "cs-CZ")
              putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "cs-CZ")
              putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, config.preferOffline)
              putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
              putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
              putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1_200L)
              putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1_000L)
              putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, timeoutMs.coerceAtMost(1_500))
            }
        cont.invokeOnCancellation {
          // Handler zrušení může běžet na jiném vlákně; SpeechRecognizer smí jen na hlavním (jinak výjimka).
          mainHandler.post {
            unmuteEarcons()
            runCatching { sr.cancel() }
            runCatching { sr.destroy() }
          }
        }
        Log.i(TAG, "rozpoznávání: start (služba=${config.component?.packageName ?: if (config.onDevice) "on-device" else "výchozí"}, offline=${config.preferOffline}, bluetooth=$usingSco)")
        muteEarcons()
        try {
          sr.startListening(intent)
        } catch (e: Exception) {
          Log.w(TAG, "rozpoznávání: start selhal (${e.javaClass.simpleName})")
          finish(Outcome.Failure(SpeechRecognizer.ERROR_CLIENT, System.currentTimeMillis() - startedAt, false))
        }
      }

  /**
   * Rozpoznávač aplikace Google při startu pípne systémovým zvukem a ztlumí ostatní audio.
   * Na tu chvíli ztlumíme notifikační a systémový stream (naše řeč a tóny jdou přes USAGE_ASSISTANT,
   * tedy jinudy, takže je to neovlivní). Obnova je zaručená v [unmuteEarcons] (konec, chyba, zrušení).
   */
  private fun muteEarcons() {
    if (earconsMuted) return
    try {
      for (st in EARCON_STREAMS) audio.adjustStreamVolume(st, AudioManager.ADJUST_MUTE, 0)
      earconsMuted = true
      Log.i(TAG, "zvuk: earcon ztlumen")
    } catch (e: Exception) {
      Log.w(TAG, "zvuk: earcon nejde ztlumit (${e.javaClass.simpleName})")
    }
  }

  private fun unmuteEarcons() {
    if (!earconsMuted) return
    earconsMuted = false
    for (st in EARCON_STREAMS) runCatching { audio.adjustStreamVolume(st, AudioManager.ADJUST_UNMUTE, 0) }
    Log.i(TAG, "zvuk: earcon obnoven")
  }

  override fun stop() {
    runCatching { tts.stop() }
    // Zastavení z jiného vlákna (služba, MediaSession) – rozpoznávač jen na hlavním vlákně.
    val r = recognizer
    mainHandler.post {
      runCatching { r?.cancel() }
      unmuteEarcons()
    }
    _listenState.value = ListenState.IDLE
  }

  fun shutdown() {
    releaseSco()
    unmuteEarcons()
    output.shutdown()
    tts.shutdown()
  }

  companion object {
    private const val TAG = "Iris"
    private const val WARMUP_MS = 400L
    private const val SENTENCE_PAUSE_MS = 220L
    private const val GOOGLE_APP = "com.google.android.googlequicksearchbox"
    private val CZECH = Locale.forLanguageTag("cs-CZ")
    private const val MAX_ATTEMPTS = 4
    private const val EARLY_ERROR_MS = 1_000L
    private const val LISTEN_GRACE_MS = 4_000L
    private const val SCO_WAIT_MS = 1_500L
    private const val SCO_SETTLE_MS = 250L
    /** Jak dlouho po onReadyForSpeech nechat ztlumené pípnutí Googlu doznít. */
    private const val EARCON_GUARD_MS = 300L
    private val EARCON_STREAMS = intArrayOf(AudioManager.STREAM_NOTIFICATION, AudioManager.STREAM_SYSTEM)

    // Konstanty z API 31+ jako čísla, ať jdou porovnat i na starších verzích.
    private const val ERR_SERVER_DISCONNECTED = 11
    private const val ERR_LANGUAGE_NOT_SUPPORTED = 12
    private const val ERR_LANGUAGE_UNAVAILABLE = 13

    private val AUDIO_ERRORS = setOf(SpeechRecognizer.ERROR_AUDIO, SpeechRecognizer.ERROR_CLIENT)
    private val RETRYABLE =
        setOf(
            ERR_LANGUAGE_UNAVAILABLE,
            ERR_LANGUAGE_NOT_SUPPORTED,
            SpeechRecognizer.ERROR_CLIENT,
            SpeechRecognizer.ERROR_RECOGNIZER_BUSY,
            ERR_SERVER_DISCONNECTED,
            SpeechRecognizer.ERROR_AUDIO,
            SpeechRecognizer.ERROR_NETWORK,
            SpeechRecognizer.ERROR_NETWORK_TIMEOUT,
            SpeechRecognizer.ERROR_SERVER,
        )
    private val NETWORK_ERRORS =
        setOf(SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT, SpeechRecognizer.ERROR_SERVER, ERR_SERVER_DISCONNECTED)

    fun errorName(code: Int): String =
        when (code) {
          SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "NETWORK_TIMEOUT"
          SpeechRecognizer.ERROR_NETWORK -> "NETWORK"
          SpeechRecognizer.ERROR_AUDIO -> "AUDIO"
          SpeechRecognizer.ERROR_SERVER -> "SERVER"
          SpeechRecognizer.ERROR_CLIENT -> "CLIENT"
          SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "SPEECH_TIMEOUT"
          SpeechRecognizer.ERROR_NO_MATCH -> "NO_MATCH"
          SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "RECOGNIZER_BUSY"
          SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "INSUFFICIENT_PERMISSIONS"
          10 -> "TOO_MANY_REQUESTS"
          ERR_SERVER_DISCONNECTED -> "SERVER_DISCONNECTED"
          ERR_LANGUAGE_NOT_SUPPORTED -> "LANGUAGE_NOT_SUPPORTED"
          ERR_LANGUAGE_UNAVAILABLE -> "LANGUAGE_UNAVAILABLE"
          14 -> "CANNOT_CHECK_SUPPORT"
          15 -> "CANNOT_LISTEN_TO_DOWNLOAD_EVENTS"
          else -> "UNKNOWN"
        }

    /** Česky a s radou, co udělat. */
    fun errorText(code: Int): String =
        when (code) {
          ERR_LANGUAGE_NOT_SUPPORTED, ERR_LANGUAGE_UNAVAILABLE ->
              "Rozpoznávání češtiny není v telefonu stažené. Nastavení → Systém → Jazyky → Rozpoznávání řeči na zařízení → přidat češtinu. Zatím odpovídejte tlačítky."
          SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Aplikace nemá povolený mikrofon. Povolte ho v Nastavení aplikace."
          SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT, SpeechRecognizer.ERROR_SERVER, ERR_SERVER_DISCONNECTED ->
              "Rozpoznávání řeči potřebuje internet nebo staženou češtinu. Zkontrolujte připojení."
          SpeechRecognizer.ERROR_AUDIO -> "Mikrofon nejde použít. Zkuste brýle odpojit a znovu připojit, nebo odpovídejte tlačítky."
          SpeechRecognizer.ERROR_RECOGNIZER_BUSY, SpeechRecognizer.ERROR_CLIENT, 10 ->
              "Rozpoznávání řeči je zaneprázdněné. Zkuste to za chvíli, nebo odpovídejte tlačítky."
          else -> "Rozpoznávání řeči selhalo (${errorName(code)}). Odpovídejte prosím tlačítky."
        }
  }
}
