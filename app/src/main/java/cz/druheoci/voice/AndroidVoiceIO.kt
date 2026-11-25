package cz.druheoci.voice

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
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
          _status.value = "Český hlas připraven."
          ttsReady.complete(true)
        }
      }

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
  fun beginInteraction() {
    usingSco = routeToBluetooth()
    val attrs =
        AudioAttributes.Builder()
            .setUsage(if (usingSco) AudioAttributes.USAGE_VOICE_COMMUNICATION else AudioAttributes.USAGE_ASSISTANT)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()
    tts.setAudioAttributes(attrs)
    _status.value = if (usingSco) "Mikrofon a zvuk: Bluetooth (brýle)." else "Mikrofon a zvuk: telefon."
  }

  fun endInteraction() {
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
    val (type, ms) =
        when (tone) {
          Tone.LISTENING -> ToneGenerator.TONE_PROP_BEEP to 150
          Tone.GOT_IT -> ToneGenerator.TONE_PROP_ACK to 200
          Tone.WARNING -> ToneGenerator.TONE_CDMA_HIGH_L to 700
          Tone.SUCCESS -> ToneGenerator.TONE_PROP_BEEP2 to 300
          Tone.ERROR -> ToneGenerator.TONE_PROP_NACK to 300
        }
    val stream = if (usingSco) AudioManager.STREAM_VOICE_CALL else AudioManager.STREAM_MUSIC
    val gen = ToneGenerator(stream, 90)
    try {
      gen.startTone(type, ms)
      delay(ms + 80L)
    } finally {
      gen.release()
    }
  }

  override suspend fun speak(text: String, slow: Boolean) {
    if (!ttsReady.await()) return
    tts.setSpeechRate(if (slow) 0.75f else 0.85f)
    tts.playSilentUtterance(300, TextToSpeech.QUEUE_ADD, null)
    val id = UUID.randomUUID().toString()
    suspendCancellableCoroutine { cont ->
      pending[id] = cont
      cont.invokeOnCancellation {
        pending.remove(id)
        tts.stop()
      }
      tts.speak(text, TextToSpeech.QUEUE_ADD, Bundle(), id)
    }
  }

  override suspend fun listen(timeoutMs: Long): Heard {
    if (!SpeechRecognizer.isRecognitionAvailable(context)) return Heard(VoiceIntent.UNCLEAR, null)
    return withContext(Dispatchers.Main) {
      withTimeoutOrNull(timeoutMs + 4_000) { recognizeOnce(timeoutMs) } ?: Heard(VoiceIntent.TIMEOUT)
    }
  }

  private suspend fun recognizeOnce(timeoutMs: Long): Heard = suspendCancellableCoroutine { cont ->
    val sr = SpeechRecognizer.createSpeechRecognizer(context)
    recognizer = sr
    fun finish(h: Heard) {
      if (cont.isActive) cont.resume(h)
      sr.destroy()
      if (recognizer === sr) recognizer = null
    }
    sr.setRecognitionListener(
        object : RecognitionListener {
          override fun onResults(results: Bundle) {
            val list = results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
            finish(IntentClassifier.classify(list))
          }

          override fun onError(error: Int) {
            val intent =
                when (error) {
                  SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> VoiceIntent.TIMEOUT
                  else -> VoiceIntent.UNCLEAR
                }
            Log.i(TAG, "rozpoznávání: chyba $error")
            finish(Heard(intent))
          }

          override fun onReadyForSpeech(params: Bundle?) {}

          override fun onBeginningOfSpeech() {}

          override fun onRmsChanged(rmsdB: Float) {}

          override fun onBufferReceived(buffer: ByteArray?) {}

          override fun onEndOfSpeech() {}

          override fun onPartialResults(partialResults: Bundle?) {}

          override fun onEvent(eventType: Int, params: Bundle?) {}
        })
    val intent =
        Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
          putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
          putExtra(RecognizerIntent.EXTRA_LANGUAGE, "cs-CZ")
          putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
          putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
          putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1_200L)
          putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, timeoutMs.coerceAtMost(4_000))
        }
    cont.invokeOnCancellation {
      sr.cancel()
      sr.destroy()
    }
    sr.startListening(intent)
  }

  override fun stop() {
    tts.stop()
    recognizer?.cancel()
  }

  fun shutdown() {
    endInteraction()
    tts.shutdown()
  }

  companion object {
    private const val TAG = "DruheOci"
    private val CZECH = Locale.forLanguageTag("cs-CZ")
  }
}
