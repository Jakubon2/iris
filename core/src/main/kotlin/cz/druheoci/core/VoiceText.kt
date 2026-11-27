package cz.druheoci.core

import java.security.MessageDigest

/**
 * Text pro hlas: normalizace, dělení na věty a klíč nahrávky (SHA-1).
 * Stejná pravidla používá export frází (test v :core), generátor nahrávek (tools/voice) i přehrávání v :app,
 * proto žijí tady.
 */
object VoiceText {
  private val SPACES = Regex("[\\s\\u00A0\\u202F]+")

  /** Ořízne a sloučí mezery (i pevné mezery z číslovek) do jedné obyčejné. */
  fun normalize(text: String): String = text.replace(SPACES, " ").trim()

  /**
   * Věty: dělí se za `.`, `?`, `!` nebo `…`, když následuje mezera a velké písmeno.
   * „Splatnost 10. 12.“ se tedy nerozdělí (za tečkou je číslice).
   */
  fun sentences(text: String): List<String> {
    val t = normalize(text)
    if (t.isEmpty()) return emptyList()
    val out = mutableListOf<String>()
    var start = 0
    var i = 0
    while (i < t.length) {
      val c = t[i]
      if ((c == '.' || c == '?' || c == '!' || c == '…') && i + 2 < t.length && t[i + 1] == ' ' && t[i + 2].isUpperCase()) {
        out += t.substring(start, i + 1).trim()
        start = i + 2
        i = start
        continue
      }
      i++
    }
    if (start < t.length) out += t.substring(start).trim()
    return out.filter { it.isNotEmpty() }
  }

  private val GEORGE = Regex("\\bGeorge\\b")
  private val GEORG = Regex("\\bGeorg(?=\\p{L}*\\b)")

  /**
   * Výslovnost pro hlas (ElevenLabs i místní TTS): George anglicky – „Džordž“, „v Džordži“.
   * Klíč nahrávky [key] se počítá z původního textu, tohle se použije jen při syntéze.
   */
  fun spoken(text: String): String = normalize(text).replace(GEORGE, "Džordž").replace(GEORG, "Džordž")

  /** Název nahrávky: SHA-1 normalizovaného textu, malými hex číslicemi (stejně jako Python hashlib.sha1). */
  fun key(text: String): String =
      MessageDigest.getInstance("SHA-1")
          .digest(normalize(text).toByteArray(Charsets.UTF_8))
          .joinToString("") { "%02x".format(it) }
}

/** Index nahrávek (normalizovaný text → soubor), z `assets/voice/index.json`. */
class VoiceIndex(entries: Map<String, String>) {
  private val files: Map<String, String> = entries.entries.associate { VoiceText.normalize(it.key) to it.value }

  val size: Int get() = files.size

  /** Soubor pro jednu větu (nebo celý text), null = nahrávka není. */
  fun fileFor(text: String): String? = files[VoiceText.normalize(text)]

  companion object {
    val EMPTY = VoiceIndex(emptyMap())
  }
}

/**
 * Kdy smí hlas jít do cloudu (ElevenLabs). CLAUDE.md: žádná data účtu do externích služeb.
 * Proto jen když:
 * - účet je demo (falešná data nebo sandbox ČS s testovacím klientem, nikdy ostrý účet Spořitelny),
 * - uživatel má zapnuté „Hlas ElevenLabs (online)“,
 * - v BuildConfig je klíč i hlas.
 * Jinak jen nahrávky v aplikaci, cache v telefonu a místní TTS.
 */
object CloudVoicePolicy {
  fun allowed(settingOn: Boolean, accountIsDemo: Boolean, apiKey: String, voiceId: String): Boolean =
      settingOn && accountIsDemo && apiKey.isNotBlank() && voiceId.isNotBlank()
}
