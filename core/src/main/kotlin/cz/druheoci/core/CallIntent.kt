package cz.druheoci.core

/**
 * Chce uživatel po varování zavolat blízké osobě? Zvlášť od [IntentClassifier], protože „zavolat“ jinde
 * neznamená souhlas s platbou. Bere v úvahu všechny hypotézy rozpoznávače.
 */
object CallIntent {
  private val CALL = Regex("""(?<![a-z])(za)?vol(at|ej|ejte|ejme|ame|ani|al|ala)(?![a-z])|(?<![a-z])(zavolat|zavolej|zavolejte|volat|volej|volejte|zavola|zavolam)(?![a-z])""")
  private val REFUSAL = Regex("""(?<![a-z])(ne|nevolej|nevolejte|nevolat|nechci|nemusis|nemusite|neni treba|zrus|zrusit|stop)(?![a-z])""")

  fun wants(heard: Heard, contactDative: String): Boolean {
    val texts = (listOfNotNull(heard.text) + heard.alternatives).map(IntentClassifier::normalize)
    if (texts.any { CALL.containsMatchIn(it) }) return true
    // Jméno blízké osoby („Lence“, „Lenku“, „Lenka“) – kmen z dativu, aspoň 3 písmena.
    val stem = IntentClassifier.normalize(contactDative).trim().take(3)
    val first = texts.firstOrNull().orEmpty()
    if (stem.length == 3 && !REFUSAL.containsMatchIn(first) &&
        texts.any { t -> t.split(Regex("[^a-z]+")).any { it.startsWith(stem) } }) return true
    return heard.intent == VoiceIntent.YES
  }
}
