package cz.druheoci.core

import java.text.Normalizer

/** Lokální rozpoznání záměru z přepisu řeči podle klíčových slov. Žádné LLM, žádná síť. */
object IntentClassifier {
  private val CANCEL = setOf("zrusit", "zrus", "stop", "konec", "prestan")
  private val NO = setOf("ne", "nechci", "nezaplatit", "neplatit", "neplat", "nikoliv", "nesouhlasim")
  private val REPEAT = setOf("zopakuj", "zopakujte", "opakuj", "znovu", "coze", "jeste jednou")
  private val DETAILS = setOf("podrobnosti", "detail", "detaily", "kdo", "vic", "informace")
  private val BALANCE = setOf("zustatek", "zustatku", "kolik mam", "na uctu", "stav uctu")
  private val SPENDING =
      setOf("utratil", "utratila", "utratila jsem", "utrata", "utraty", "vydaje", "vydaju", "kolik jsem zaplatil", "kolik jsem zaplatila", "kolik jsem platil", "kolik jsem platila")
  private val ATM = setOf("bankomat", "bankomatu", "bankomaty", "vybrat penize", "hotovost", "hotovosti")
  private val YES = setOf("ano", "jo", "jojo", "zaplatit", "zaplat", "zaplatte", "potvrzuji", "potvrdit", "souhlasim", "plat")

  fun classify(text: String?): VoiceIntent {
    if (text.isNullOrBlank()) return VoiceIntent.UNCLEAR
    val norm = normalize(text)
    val words = norm.split(Regex("[^a-z]+")).filter { it.isNotEmpty() }.toSet()
    fun has(set: Set<String>) = set.any { if (' ' in it) norm.contains(it) else it in words }
    return when {
      has(CANCEL) -> VoiceIntent.CANCEL
      has(NO) -> VoiceIntent.NO
      has(ATM) -> VoiceIntent.ATM
      has(SPENDING) -> VoiceIntent.SPENDING
      has(BALANCE) -> VoiceIntent.BALANCE
      has(REPEAT) -> VoiceIntent.REPEAT
      has(DETAILS) -> VoiceIntent.DETAILS
      has(YES) -> VoiceIntent.YES
      else -> VoiceIntent.UNCLEAR
    }
  }

  /** Rozpoznávač vrací několik hypotéz; bereme první, které rozumíme. */
  fun classify(hypotheses: List<String>): Heard {
    for (h in hypotheses) {
      val i = classify(h)
      if (i != VoiceIntent.UNCLEAR) return Heard(i, h, hypotheses)
    }
    return Heard(VoiceIntent.UNCLEAR, hypotheses.firstOrNull(), hypotheses)
  }

  fun normalize(text: String): String =
      Normalizer.normalize(text.lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "")
}
