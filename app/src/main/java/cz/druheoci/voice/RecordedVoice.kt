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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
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
 * 3. ElevenLabs online – jen když [cloudAllowed] (demo účet + přepínač + klíč, viz CloudVoicePolicy), čeká se až 3 s;
 *    co nestihne, doběhne na pozadí do cache.
 * Když některá věta chybí, vrátí null a mluví místní TTS (celý text jedním hlasem, ne napůl).
 *
 * Do ElevenLabs jde jen text věty, nikdy data přihlášeného účtu (CloudVoicePolicy pouští jen demo účet)
 * a nikdy text přečtený z fotky (VoiceIO.speakPrivate → clipsFor(cloudOk = false)).
 */
class RecordedVoice(
    private val context: Context,
    private val apiKey: String,
    private val voiceId: String,
    private val model: String,
) {
  /** Nastavuje MainViewModel: přepínač „Hlas ElevenLabs (online)“ a demo účet. */
  @Volatile var cloudAllowed: () -> Boolean = { false }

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
   * [cloudOk] = false: soukromý text z fotky (dopis, SMS, cedule) – jen nahrávka nebo cache, nikdy síť ani zápis
   * do cache; chybí-li věta, mluví hned místní TTS (bez 3 s čekání).
   */
  suspend fun clipsFor(text: String, cloudOk: Boolean = true): List<Clip>? {
    index.fileFor(text)?.let { return listOf(Clip.Asset("voice/$it")) }
    val sentences = VoiceText.sentences(text)
    if (sentences.isEmpty()) return null
    val known = sentences.map { local(it) }
    if (known.all { it != null }) return known.filterNotNull()
    if (!cloudOk) return null
    if (!cloudAllowed() || apiKey.isBlank() || voiceId.isBlank()) {
      Log.i(TAG, "hlas: ${sentences.size - known.count { it != null }} vět bez nahrávky – mluví místní hlas")
      return null
    }
    val t0 = System.currentTimeMillis()
    // Stahování běží v [bg]: když nestihne [ONLINE_TIMEOUT_MS], doběhne do cache a příště už mluví Jana.
    val jobs = sentences.mapIndexed { i, s -> if (known[i] != null) null else inFlight(s) }
    val fetched =
        withTimeoutOrNull(ONLINE_TIMEOUT_MS) {
          sentences.indices.map { i -> known[i] ?: jobs[i]?.await()?.let { Clip.Cached(it) } }
        }
    val ms = System.currentTimeMillis() - t0
    if (fetched == null || fetched.any { it == null }) {
      Log.i(TAG, "hlas: ElevenLabs nestihl ($ms ms), mluví místní hlas")
      return null
    }
    Log.i(TAG, "hlas: ElevenLabs ${sentences.size - known.count { it != null }} vět za $ms ms")
    return fetched.filterNotNull()
  }

  private val bg = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private val pending = java.util.concurrent.ConcurrentHashMap<String, Deferred<File?>>()

  /** Jedno stahování na větu, i když ji chce víc míst najednou. */
  private fun inFlight(sentence: String): Deferred<File?> =
      pending.computeIfAbsent(VoiceText.key(sentence)) { key ->
        bg.async { fetch(sentence, FETCH_HTTP_TIMEOUT_MS).also { pending.remove(key) } }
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
   * (bez limitu pro živou větu). Volá „Připravit demo“ – na pódiu pak hrají bez sítě. Vrací (nově staženo, chyb).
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
    /** Jak dlouho čeká věta na ElevenLabs, než promluví místní hlas (flash model typicky 0,4–1 s). */
    const val ONLINE_TIMEOUT_MS = 3_000L
    /** HTTP limit stahování na pozadí – doběhne do cache i po [ONLINE_TIMEOUT_MS]. */
    const val FETCH_HTTP_TIMEOUT_MS = 10_000L
    const val SENTENCE_PAUSE_MS = 180L
    private const val PREFETCH_TIMEOUT_MS = 20_000L
    private const val PREFETCH_MODEL = "eleven_multilingual_v2"
    private val WARNING = Regex("Pozor|Doporučuji neplatit|podvodn|nikdy neplatila|ještě neplatila|neověřuje|zavolat|Volám", RegexOption.IGNORE_CASE)
  }
}
