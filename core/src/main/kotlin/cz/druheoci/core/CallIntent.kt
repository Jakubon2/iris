package cz.druheoci.core

/**
 * Chce uživatel po varování zavolat blízké osobě? Zvlášť od [IntentClassifier], protože „zavolat“ jinde
 * neznamená souhlas s platbou. Bere v úvahu všechny hypotézy rozpoznávače.
 *
 * Pořadí (audit #17): zápor v kterékoli hypotéze → nevolat („ne, zavolám jí sama“, „ano, ale nevolej“).
 * Pak „zavolej bance“ → [Decision.BANK] (Iris nevolá, poradí číslo z karty). Pak „zavolat“ / jméno / ano
 * jen z nejlepší hypotézy.
 */
object CallIntent {
  enum class Decision { CALL, BANK, NONE }

  private val CALL = Regex("""(?<![a-z])(za)?vol(at|ej|ejte|ejme|ame|ani|al|ala)(?![a-z])|(?<![a-z])(zavolat|zavolej|zavolejte|volat|volej|volejte|zavola|zavolam)(?![a-z])""")
  private val REFUSAL =
      Regex(
          """(?<![a-z])(ne+|nene|nevolej|nevolejte|nevolat|nechci|nemusis|nemusite|neni treba|zrus|zrusit|stop|sama|sam|uz jsem|nikomu|pozdeji|nebudu)(?![a-z])""")
  /** Uživatel chce volat bance, ne blízké osobě. */
  private val BANK = Regex("""(?<![a-z])(bank[a-z]*|bance|bankou)(?![a-z])""")
  /** Krátký souhlas k hovoru navíc k [VoiceIntent.YES] (audit #47) – „prosím“ jen bez otázky („co prosím“). */
  private val PLEASE = Regex("""(?<![a-z])prosim(?![a-z])""")
  private val QUESTION = Regex("""(?<![a-z])(co|coze|jak|kdo|proc)(?![a-z])""")

  fun wants(heard: Heard, contactDative: String): Boolean = decide(heard, contactDative) == Decision.CALL

  fun decide(heard: Heard, contactDative: String): Decision {
    val texts = (listOfNotNull(heard.text) + heard.alternatives).map(IntentClassifier::normalize).distinct()
    if (heard.intent == VoiceIntent.NO || heard.intent == VoiceIntent.CANCEL) return Decision.NONE
    if (texts.any { REFUSAL.containsMatchIn(it) }) return Decision.NONE
    // Nejlepší hypotéza: pořadí rozpoznávače (alternatives[0]), jinak text.
    val first = (heard.alternatives.firstOrNull() ?: heard.text)?.let(IntentClassifier::normalize).orEmpty()
    if (BANK.containsMatchIn(first)) return Decision.BANK
    if (CALL.containsMatchIn(first)) return Decision.CALL
    // Jméno blízké osoby („Lence“, „Lenku“, „Lenka“): kmen z dativu (aspoň 3 písmena) a slovo nejvýš
    // dlouhé jako dativ – „lenost“ ani „lenivý“ nejsou Lenka.
    val name = IntentClassifier.normalize(contactDative).trim()
    val stem = name.take(3)
    if (stem.length == 3 && first.split(Regex("[^a-z]+")).any { it.startsWith(stem) && it.length <= name.length })
        return Decision.CALL
    if (heard.intent == VoiceIntent.YES) return Decision.CALL
    if (PLEASE.containsMatchIn(first) && !QUESTION.containsMatchIn(first)) return Decision.CALL
    return Decision.NONE
  }
}
