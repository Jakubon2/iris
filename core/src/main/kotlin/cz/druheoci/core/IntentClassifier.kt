package cz.druheoci.core

import java.text.Normalizer

/** Lokální rozpoznání záměru z přepisu řeči podle klíčových slov. Žádné LLM, žádná síť. */
object IntentClassifier {
  private val CANCEL = setOf("zrusit", "zrus", "stop", "konec", "prestan")
  private val NO =
      setOf("ne", "nechci", "nezaplatit", "neplatit", "neplat", "nikoliv", "nesouhlasim", "nebudu", "nechtej", "nepotvrzuji", "nepotvrzuju")
  /** Zdvořilé zápory (audit #3): „nezaplaťte“, „neplatím“, „nene“, „neee“. */
  private val NO_WORD = Regex("""ne(za)?plat(te|im|it|me|)|ne+|(ne){2,}""")
  private val REPEAT = setOf("zopakuj", "zopakujte", "opakuj", "znovu", "coze", "jeste jednou")
  private val DETAILS = setOf("podrobnosti", "detail", "detaily", "kdo", "vic", "informace")
  private val BALANCE = setOf("zustatek", "zustatku", "kolik mam", "na uctu", "stav uctu")
  private val SPENDING =
      setOf("utratil", "utratila", "utratila jsem", "utrata", "utraty", "vydaje", "vydaju", "kolik jsem zaplatil", "kolik jsem zaplatila", "kolik jsem platil", "kolik jsem platila")
  private val ATM = setOf("bankomat", "bankomatu", "bankomaty", "vybrat penize", "hotovost", "hotovosti")
  private val YES =
      setOf(
          "ano", "jo", "jojo", "zaplatit", "zaplat", "zaplatte", "potvrzuji", "potvrdit", "souhlasim", "plat",
          // Běžné „ano“ seniorky (audit #36). Zápor („ne dobře“, „určitě ne“) vyhraje dřív přes NO.
          "jasne", "dobre", "urcite", "okej", "ok", "potvrzuju", "klidne")
  /** „anoo“, „annno“ – protažená samohláska. */
  private val YES_WORD = Regex("""an+o+""")
  /** Slovo se záporem („nevím“, „nezaplaťte“) – YES z nižší hypotézy pak neplatí. */
  private val NEGATED = Regex("""ne[a-z]+""")

  fun classify(text: String?): VoiceIntent {
    if (text.isNullOrBlank()) return VoiceIntent.UNCLEAR
    val norm = normalize(text)
    val words = norm.split(Regex("[^a-z]+")).filter { it.isNotEmpty() }.toSet()
    fun has(set: Set<String>) = set.any { if (' ' in it) norm.contains(it) else it in words }
    return when {
      has(CANCEL) -> VoiceIntent.CANCEL
      has(NO) || words.any { NO_WORD.matches(it) } -> VoiceIntent.NO
      has(ATM) -> VoiceIntent.ATM
      has(SPENDING) -> VoiceIntent.SPENDING
      has(BALANCE) -> VoiceIntent.BALANCE
      has(REPEAT) -> VoiceIntent.REPEAT
      has(DETAILS) -> VoiceIntent.DETAILS
      has(YES) || words.any { YES_WORD.matches(it) } -> VoiceIntent.YES
      else -> VoiceIntent.UNCLEAR
    }
  }

  /**
   * Rozpoznávač vrací několik hypotéz (nejlepší první). Zápor má přednost (audit #3): když kterákoli hypotéza
   * zní NO/CANCEL, je to NO/CANCEL – [„nezaplaťte“, „zaplaťte“] nesmí být souhlas. YES z nižší hypotézy platí,
   * jen když žádná hypotéza neobsahuje zápor ([„nevím“, „ano vím“] = nejasné). Jinak první, které rozumíme.
   */
  fun classify(hypotheses: List<String>): Heard {
    val intents = hypotheses.map { classify(it) }
    intents.withIndex().firstOrNull { it.value == VoiceIntent.CANCEL || it.value == VoiceIntent.NO }?.let {
      return Heard(it.value, hypotheses[it.index], hypotheses)
    }
    val negated = hypotheses.any { h -> normalize(h).split(Regex("[^a-z]+")).any { NEGATED.matches(it) } }
    for ((i, intent) in intents.withIndex()) {
      if (intent == VoiceIntent.UNCLEAR) continue
      if (intent == VoiceIntent.YES && i > 0 && negated) break
      return Heard(intent, hypotheses[i], hypotheses)
    }
    return Heard(VoiceIntent.UNCLEAR, hypotheses.firstOrNull(), hypotheses)
  }

  fun normalize(text: String): String =
      Normalizer.normalize(text.lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "")
}
