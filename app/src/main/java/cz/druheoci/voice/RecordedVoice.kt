package cz.druheoci.voice

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.PlaybackParams
import android.util.Log
import cz.druheoci.core.VoiceIndex
import cz.druheoci.core.VoiceText
import java.io.File
import java.io.FileDescriptor
import java.net.HttpURLConnection
import java.net.URL
import kotlin.coroutines.resume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject

/**
 * Nahraný hlas (ElevenLabs). Pořadí pro každou větu:
 * 1. nahrávka v aplikaci (`assets/voice/index.json` + mp3, z `tools/voice/gen_elevenlabs.py`),
 * 2. cache v telefonu (`files/voice-cache/<sha1>.mp3`),
 * 3. ElevenLabs online – jen když [cloudAllowed] (demo účet + přepínač + klíč, viz CloudVoicePolicy), timeout 1,5 s.
 * Když některá věta chybí, vrátí null a mluví místní TTS (celý text jedním hlasem, ne napůl).
 *
 * Do ElevenLabs jde jen text věty, nikdy data přihlášeného účtu (CloudVoicePolicy pouští jen demo účet).
 */
class RecordedVoice(
    private val context: Context,
    private val apiKey: String,
    private val voiceId: String,
    private val model: String,
) {
  /** Nastavuje MainViewModel: přepínač „Hlas ElevenLabs (online)“ a demo účet. */
  @Volatile var cloudAllowed: () -> Boolean = { false }

  /**
   * Smí se při mluvení čekat na ElevenLabs (až [ONLINE_TIMEOUT_MS])? Po „Připravit demo“ ne: na pódiu hraje jen
   * nahrávka nebo cache, jinak hned místní hlas – žádné ticho navíc kvůli síti v sále. Předehřátí to neomezuje.
   */
  @Volatile var liveOnline: () -> Boolean = { true }

  private val index: VoiceIndex by lazy {
    runCatching {
          val json = JSONObject(context.assets.open("voice/index.json").bufferedReader().use { it.readText() })
          VoiceIndex(json.keys().asSequence().associateWith { json.getString(it) })
        }
        .getOrElse { VoiceIndex.EMPTY }
        .also { Log.i(TAG, "hlas: nahrávek v aplikaci ${it.size}") }
  }

  private val cacheDir by lazy { File(context.filesDir, "voice-cache").apply { mkdirs() } }

  val recordingsInApp: Int get() = index.size

  /** Zdroj pro jednu větu. */
  sealed interface Clip {
    data class Asset(val path: String) : Clip

    data class Cached(val file: File) : Clip
  }

  /**
   * Klipy pro celý text, nebo null (pak místní TTS). Nejdřív celý text jako jedna nahrávka, pak po větách;
   * chybějící věty se souběžně stáhnou z ElevenLabs (jen když je to povolené) s celkovým limitem [ONLINE_TIMEOUT_MS].
   */
  suspend fun clipsFor(text: String): List<Clip>? {
    index.fileFor(text)?.let { return listOf(Clip.Asset("voice/$it")) }
    val sentences = VoiceText.sentences(text)
    if (sentences.isEmpty()) return null
    val known = sentences.map { local(it) }
    if (known.all { it != null }) return known.filterNotNull()
    if (!cloudAllowed() || !liveOnline() || apiKey.isBlank() || voiceId.isBlank()) {
      Log.i(TAG, "hlas: ${sentences.size - known.count { it != null }} vět bez nahrávky – mluví místní hlas")
      return null
    }
    val t0 = System.currentTimeMillis()
    val fetched =
        withTimeoutOrNull(ONLINE_TIMEOUT_MS) {
          coroutineScope {
            sentences.mapIndexed { i, s -> async { known[i] ?: fetch(s)?.let { Clip.Cached(it) } } }.awaitAll()
          }
        }
    val ms = System.currentTimeMillis() - t0
    if (fetched == null || fetched.any { it == null }) {
      Log.i(TAG, "hlas: ElevenLabs nestihl ($ms ms), mluví místní hlas")
      return null
    }
    Log.i(TAG, "hlas: ElevenLabs ${sentences.size - known.count { it != null }} vět za $ms ms")
    return fetched.filterNotNull()
  }

  private fun local(sentence: String): Clip? {
    index.fileFor(sentence)?.let { return Clip.Asset("voice/$it") }
    val f = cacheFile(sentence)
    return if (f.length() > 0) Clip.Cached(f) else null
  }

  private fun cacheFile(sentence: String) = File(cacheDir, VoiceText.key(sentence) + ".mp3")

  /** Stáhne větu z ElevenLabs do cache. Tělo chyby se nečte ani neloguje. */
  private suspend fun fetch(sentence: String, timeoutMs: Long = ONLINE_TIMEOUT_MS, modelId: String = model): File? =
      withContext(Dispatchers.IO) {
        val target = cacheFile(sentence)
        val tmp = File(cacheDir, target.name + ".part")
        runCatching {
              val url = URL("https://api.elevenlabs.io/v1/text-to-speech/$voiceId?output_format=mp3_44100_128")
              val c = url.openConnection() as HttpURLConnection
              try {
                c.connectTimeout = timeoutMs.toInt()
                c.readTimeout = timeoutMs.toInt()
                c.requestMethod = "POST"
                c.doOutput = true
                c.setRequestProperty("xi-api-key", apiKey)
                c.setRequestProperty("Content-Type", "application/json")
                c.setRequestProperty("Accept", "audio/mpeg")
                val body =
                    JSONObject()
                        .put("text", VoiceText.normalize(sentence))
                        .put("model_id", modelId)
                        .put("language_code", "cs")
                        .put("voice_settings", settingsFor(sentence))
                c.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
                if (c.responseCode != 200) {
                  Log.w(TAG, "hlas: ElevenLabs HTTP ${c.responseCode}")
                  return@runCatching null
                }
                c.inputStream.use { inp -> tmp.outputStream().use { inp.copyTo(it) } }
                if (tmp.length() > 0 && tmp.renameTo(target)) target else null
              } finally {
                c.disconnect()
              }
            }
            .getOrElse {
              Log.w(TAG, "hlas: ElevenLabs ${it.javaClass.simpleName}")
              null
            }
            .also { if (it == null) tmp.delete() }
      }

  /** Stejné nastavení jako nahrávky v aplikaci (tools/voice/gen_elevenlabs.py): varování pomaleji a stabilněji. */
  private fun settingsFor(sentence: String): JSONObject {
    val warning = WARNING.containsMatchIn(sentence)
    return JSONObject()
        .put("stability", if (warning) 0.8 else 0.65)
        .put("similarity_boost", 0.8)
        .put("style", 0)
        .put("use_speaker_boost", true)
        .put("speed", if (warning) 0.88 else 0.95)
  }

  /**
   * Předehřátí: věty, které v aplikaci nejsou nahrané ani v cache, stáhne do cache kvalitním modelem
   * (bez limitu 1,5 s). Volá „Připravit demo“ – na pódiu pak hrají bez sítě. Vrací (nově staženo, chyb).
   */
  suspend fun prefetch(texts: Collection<String>): Pair<Int, Int> {
    if (!cloudAllowed() || apiKey.isBlank() || voiceId.isBlank()) return 0 to 0
    val missing = texts.flatMap { VoiceText.sentences(it) }.distinct().filter { local(it) == null }
    var ok = 0
    var failed = 0
    for (chunk in missing.chunked(4)) {
      coroutineScope { chunk.map { async { fetch(it, PREFETCH_TIMEOUT_MS, PREFETCH_MODEL) } }.awaitAll() }
          .forEach { if (it != null) ok++ else failed++ }
    }
    Log.i(TAG, "hlas: předehřátí – nově $ok, chyb $failed, už bylo ${texts.flatMap { VoiceText.sentences(it) }.distinct().size - missing.size}")
    return ok to failed
  }

  /**
   * Přehraje klipy za sebou; mezi větami krátká pauza. [slow] = 0,85× rychlost. Zrušení zastaví přehrávání.
   * Vrací index klipu, který se nepřehrál (zbytek pak řekne místní TTS), nebo -1 = vše přehráno.
   */
  suspend fun play(clips: List<Clip>, slow: Boolean, voiceCall: Boolean): Int {
    clips.forEachIndexed { i, clip ->
      if (i > 0) kotlinx.coroutines.delay(SENTENCE_PAUSE_MS)
      if (!playOne(clip, slow, voiceCall)) return i
    }
    return -1
  }

  private suspend fun playOne(clip: Clip, slow: Boolean, voiceCall: Boolean): Boolean {
    val mp = MediaPlayer()
    try {
      mp.setAudioAttributes(
          AudioAttributes.Builder()
              .setUsage(if (voiceCall) AudioAttributes.USAGE_VOICE_COMMUNICATION else AudioAttributes.USAGE_ASSISTANT)
              .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
              .build())
      when (clip) {
        is Clip.Asset -> context.assets.openFd(clip.path).use { mp.setDataSource(it.fileDescriptor, it.startOffset, it.length) }
        is Clip.Cached -> clip.file.inputStream().use { mp.setDataSource(it.fd as FileDescriptor) }
      }
      withContext(Dispatchers.IO) { mp.prepare() }
      if (slow) runCatching { mp.playbackParams = PlaybackParams().setSpeed(0.85f) }
      suspendCancellableCoroutine { cont ->
        mp.setOnCompletionListener { if (cont.isActive) cont.resume(Unit) }
        mp.setOnErrorListener { _, _, _ ->
          if (cont.isActive) cont.resume(Unit)
          true
        }
        cont.invokeOnCancellation { runCatching { mp.stop() } }
        mp.start()
      }
      return true
    } catch (e: kotlinx.coroutines.CancellationException) {
      throw e
    } catch (e: Exception) {
      Log.w(TAG, "hlas: přehrávání nahrávky selhalo (${e.javaClass.simpleName})")
      if (clip is Clip.Cached) clip.file.delete()
      return false
    } finally {
      runCatching { mp.release() }
    }
  }

  companion object {
    private const val TAG = "Iris"
    const val ONLINE_TIMEOUT_MS = 1_500L
    const val SENTENCE_PAUSE_MS = 180L
    private const val PREFETCH_TIMEOUT_MS = 20_000L
    private const val PREFETCH_MODEL = "eleven_multilingual_v2"
    private val WARNING = Regex("Pozor|Doporučuji neplatit|podvodn|nikdy neplatila|ještě neplatila|neověřuje|zavolat|Volám", RegexOption.IGNORE_CASE)
  }
}
