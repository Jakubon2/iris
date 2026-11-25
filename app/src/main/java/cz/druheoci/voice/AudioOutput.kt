package cz.druheoci.voice

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.util.Log
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.math.PI
import kotlin.math.min
import kotlin.math.sin
import kotlinx.coroutines.delay

/**
 * Jeden trvalý zvukový kanál na celou interakci:
 * - **Ticho udržuje Bluetooth vzhůru.** A2DP v brýlích po chvíli ticha „usne“ a další zvuk se probouzí
 *   s cvaknutím a ztlumeným začátkem. Dokud běží interakce, hrajeme neslyšitelné ticho.
 * - **Tóny** se míchají do stejného kanálu (žádné přepínání streamů, žádné ToneGenerator kliky).
 * - **Audio focus** jednou na celou interakci (GAIN_TRANSIENT), ne pro každou větu – Spotify apod.
 *   se pozastaví jednou a po konci se vrátí.
 */
class AudioOutput(context: Context) {
  private val audio = context.getSystemService(AudioManager::class.java)

  @Volatile private var attributes: AudioAttributes = assistantAttributes()
  @Volatile private var track: AudioTrack? = null
  @Volatile private var running = false
  private var thread: Thread? = null
  private val queue = ConcurrentLinkedQueue<ShortArray>()
  private var focusRequest: AudioFocusRequest? = null
  @Volatile private var stopAt = 0L
  private val lock = Any()

  /** Atributy pro TTS i tóny – stejné, aby šly stejnou cestou (A2DP do brýlí, nebo SCO). */
  fun setVoiceCall(voiceCall: Boolean) {
    val next = if (voiceCall) voiceCallAttributes() else assistantAttributes()
    if (next.usage == attributes.usage) return
    attributes = next
    synchronized(lock) {
      if (running) {
        // Přestavět kanál na nové atributy (SCO ↔ A2DP).
        stopNow()
        startLocked()
      }
    }
  }

  val currentAttributes: AudioAttributes get() = attributes

  /** Začátek interakce: focus + ticho (pokud už neběží z předchozí interakce). */
  fun begin() {
    synchronized(lock) {
      stopAt = 0L
      requestFocus()
      if (!running) startLocked()
    }
  }

  /** Konec interakce: kanál a focus pustit až po ~2 s (další věta hned po sobě nebude znovu budit BT). */
  fun endLater(delayMs: Long = END_DELAY_MS) {
    synchronized(lock) { stopAt = System.currentTimeMillis() + delayMs }
  }

  fun shutdown() {
    synchronized(lock) {
      stopNow()
      abandonFocus()
    }
  }

  /** Zahraje tón a počká na jeho konec. */
  suspend fun play(pcm: ShortArray) {
    enqueue(pcm)
    delay(pcm.size * 1000L / SAMPLE_RATE + 40)
  }

  /** Zahraje tón bez čekání (z callbacků rozpoznávače). */
  fun enqueue(pcm: ShortArray) {
    synchronized(lock) {
      if (!running) {
        // Tón mimo interakci (např. test v průvodci): krátce rozběhnout kanál.
        startLocked()
        stopAt = System.currentTimeMillis() + END_DELAY_MS
      }
    }
    queue.add(pcm)
  }

  private fun startLocked() {
    val minBuf = AudioTrack.getMinBufferSize(SAMPLE_RATE, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
    val t =
        try {
          AudioTrack.Builder()
              .setAudioAttributes(attributes)
              .setAudioFormat(
                  AudioFormat.Builder()
                      .setSampleRate(SAMPLE_RATE)
                      .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                      .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                      .build())
              .setTransferMode(AudioTrack.MODE_STREAM)
              .setBufferSizeInBytes(maxOf(minBuf, CHUNK * 2 * 4))
              .build()
        } catch (e: Exception) {
          Log.w(TAG, "zvuk: kanál nejde vytvořit (${e.javaClass.simpleName})")
          return
        }
    track = t
    running = true
    t.play()
    Log.i(TAG, "zvuk: BT udržován (ticho běží)")
    thread =
        Thread({ loop(t) }, "druheoci-audio").apply {
          isDaemon = true
          start()
        }
  }

  private fun loop(t: AudioTrack) {
    val silence = ShortArray(CHUNK)
    try {
      while (running && track === t) {
        val due = stopAt
        if (due != 0L && System.currentTimeMillis() >= due && queue.isEmpty()) {
          synchronized(lock) {
            if (stopAt != 0L && System.currentTimeMillis() >= stopAt && queue.isEmpty()) {
              stopNow()
              abandonFocus()
            }
          }
          break
        }
        val pcm = queue.poll()
        if (pcm != null) t.write(pcm, 0, pcm.size) else t.write(silence, 0, silence.size)
      }
    } catch (e: Exception) {
      Log.w(TAG, "zvuk: smyčka skončila (${e.javaClass.simpleName})")
    }
  }

  private fun stopNow() {
    running = false
    val t = track
    track = null
    queue.clear()
    t?.let {
      runCatching { it.pause() }
      runCatching { it.flush() }
      runCatching { it.release() }
      Log.i(TAG, "zvuk: kanál zastaven")
    }
  }

  private fun requestFocus() {
    if (focusRequest != null) return
    val req =
        AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
            .setAudioAttributes(assistantAttributes())
            .setWillPauseWhenDucked(false)
            .setOnAudioFocusChangeListener { change -> Log.i(TAG, "zvuk: focus změna $change") }
            .build()
    val r = audio.requestAudioFocus(req)
    focusRequest = req
    Log.i(TAG, "zvuk: focus získán (${if (r == AudioManager.AUDIOFOCUS_REQUEST_GRANTED) "ano" else "ne: $r"})")
  }

  private fun abandonFocus() {
    val req = focusRequest ?: return
    audio.abandonAudioFocusRequest(req)
    focusRequest = null
    Log.i(TAG, "zvuk: focus vrácen")
  }

  companion object {
    private const val TAG = "DruheOci"
    const val SAMPLE_RATE = 24_000
    private const val CHUNK = SAMPLE_RATE / 50 // 20 ms
    private const val END_DELAY_MS = 2_000L

    fun assistantAttributes(): AudioAttributes =
        AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ASSISTANT)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()

    fun voiceCallAttributes(): AudioAttributes =
        AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()
  }
}

/** Krátké příjemné tóny: sinus + slabá druhá harmonická, obálka attack/release bez kliků. */
object Tones {
  private const val RATE = AudioOutput.SAMPLE_RATE
  private const val AMP = 0.32

  private fun note(freq: Double, ms: Int, attackMs: Int = 12, releaseMs: Int = 20, amp: Double = AMP): ShortArray {
    val n = RATE * ms / 1000
    val a = RATE * attackMs / 1000
    val r = RATE * releaseMs / 1000
    return ShortArray(n) { i ->
      val env =
          when {
            i < a -> i.toDouble() / a
            i > n - r -> (n - i).toDouble() / r
            else -> 1.0
          }
      val t = i.toDouble() / RATE
      val v = sin(2 * PI * freq * t) * 0.85 + sin(4 * PI * freq * t) * 0.15
      (v * env * amp * Short.MAX_VALUE).toInt().toShort()
    }
  }

  private fun gap(ms: Int) = ShortArray(RATE * ms / 1000)

  private fun chord(freqs: List<Double>, ms: Int): ShortArray {
    val parts = freqs.map { note(it, ms, attackMs = 15, releaseMs = 60, amp = AMP / freqs.size * 1.6) }
    return ShortArray(parts.minOf { it.size }) { i -> parts.sumOf { p -> p[i].toInt() }.coerceIn(-32767, 32767).toShort() }
  }

  private fun concat(vararg parts: ShortArray): ShortArray {
    val out = ShortArray(parts.sumOf { it.size })
    var o = 0
    for (p in parts) {
      p.copyInto(out, o)
      o += p.size
    }
    return out
  }

  /** Interakce začala („poslouchám“): dvojtón nahoru. */
  val listening: ShortArray by lazy { concat(note(659.3, 80), gap(15), note(880.0, 110)) }

  /** „Mluvte teď“ – zřetelný, ale krátký dvojtón nahoru (vyšší než listening). */
  val speakNow: ShortArray by lazy { concat(note(880.0, 70), gap(20), note(1174.7, 110)) }

  /** „Slyšela jsem“ po konci řeči. */
  val heard: ShortArray by lazy { note(1318.5, 60, attackMs = 8, releaseMs = 25, amp = AMP * 0.7) }

  /** „Mám to“ (QR nalezen). */
  val gotIt: ShortArray by lazy { note(1046.5, 90) }

  /** Varování: dva nižší, delší tóny. */
  val warning: ShortArray by lazy { concat(note(440.0, 220, releaseMs = 40), gap(70), note(349.2, 340, releaseMs = 80)) }

  /** Úspěch: rozložený akord nahoru a souzvuk. */
  val success: ShortArray by lazy {
    concat(note(523.3, 80), note(659.3, 80), note(784.0, 80), chord(listOf(523.3, 659.3, 784.0, 1046.5), 260))
  }

  /** Chyba: dva tóny dolů. */
  val error: ShortArray by lazy { concat(note(523.3, 140), gap(20), note(392.0, 200, releaseMs = 50)) }

  /** Délka tónu v ms (pro testy/log). */
  fun ms(pcm: ShortArray): Long = min(Long.MAX_VALUE, pcm.size * 1000L / RATE)
}
