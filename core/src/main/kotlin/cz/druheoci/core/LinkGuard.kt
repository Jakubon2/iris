package cz.druheoci.core

import java.text.Normalizer

/**
 * Falešný odkaz v SMS nebo dopisu (kontrakt v2). Čistá pravidla + volitelné ML skóre od JayJaye.
 *
 * Text přichází z OCR fotky, takže bývá poškozený: mezery uvnitř adresy („csas -overeni. com“), chybějící
 * „https://“, čárka místo tečky. Proto se adresa hledá podle koncovky domény, ne podle schématu.
 *
 * Verdikt nikdy neznamená „je to bezpečné“ – jen „nenašla jsem nic podezřelého“.
 */
object LinkGuard {

  /**
   * Oficiální domény (a jejich subdomény). Seznam ČS ověří Krab u mentorů. Ostatní instituce jsou tu jen proto,
   * aby jejich skutečné domény nebyly „podvržené“ – chyba v seznamu vede k falešnému poplachu, ne k „bezpečné“.
   */
  val OFFICIAL: Set<String> =
      setOf(
          "csas.cz", "erstegroup.com",
          "kb.cz", "csob.cz", "moneta.cz", "airbank.cz", "fio.cz", "rb.cz", "mbank.cz", "unicreditbank.cz",
          "cnb.cz", "gov.cz", "policie.cz", "ceskaposta.cz", "postaonline.cz", "zasilkovna.cz", "ppl.cz", "dpd.cz",
          // Běžné instituce a firmy, které posílají skutečné SMS s odkazem (audit #21). Jen dlouhé názvy nebo celé domény –
          // krátké („benu“, „alza“) by přes „o jedno písmeno vedle“ dělaly z cizích domén podvržené.
          "mojedatovaschranka.cz", "vzp.cz", "cez.cz", "eon.cz", "pre.cz", "o2.cz", "t-mobile.cz", "vodafone.cz",
          "drmax.cz", "seznam.cz", "cssz.cz", "mpsv.cz", "financnisprava.cz", "uradprace.cz",
      )

  /** Jména značek, za které se podvodníci vydávají. Doména se značkou, která není oficiální = podvržená. */
  private val BRANDS =
      listOf(
          "csas", "sporitelna", "ceskasporitelna", "george", "erste",
          "komercni", "csob", "moneta", "airbank", "fiobank", "raiffeisen", "mbank", "unicredit",
          "ceskaposta", "posta", "zasilkovna", "ppl", "dpd", "policie", "cnb", "narodnibanka",
      )

  /**
   * Značky, které jsou zároveň běžným kusem českých slov („kompostarna“, „postavme“, „ersteigern“, „georgetown“) –
   * jen jako samostatné slovo v doméně („posta-doplatek“, „george-login“), ne jako podřetězec.
   */
  private val WORD_ONLY_BRANDS = setOf("posta", "erste", "george")

  private val SHORTENERS =
      setOf(
          "bit.ly", "tinyurl.com", "t.ly", "is.gd", "cutt.ly", "rb.gy", "shorturl.at", "ow.ly", "goo.gl", "tiny.cc",
          "s.id", "t.co", "v.gd", "shorturl.com", "bl.ink", "rebrand.ly",
      )

  private const val TLDS =
      "cz|com|net|org|eu|sk|info|online|site|xyz|top|app|io|me|ly|gd|at|co|cc|id|link|live|shop|club|support|help|" +
          "pro|biz|icu|vip|website|page|click|ru|cn|example"

  /** Koncovky, u kterých se smí spojit mezera před tečkou („csas. cz“). U info/me/at… by to lepilo věty. */
  private const val LOOSE_TLDS = "cz|com|net|org|eu|sk|online|site|xyz|top|ly|link|live|shop|app|click|example"

  private val DOMAIN = Regex("""(?<![a-z0-9@-])((?:[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?\.)+(?:$TLDS))(?![a-z0-9])""")

  private val URGENCY =
      listOf(
          "do 24 hodin", "do 48 hodin", "do 24h", "ihned", "okamzite", "neprodlene", "zablokovan", "zablokujeme",
          "blokovan", "pozastaven", "posledni upozorneni", "vyprsi", "omezen", "zruseni uctu", "zrusen ucet",
          "nedokoncen", "jeste dnes", "nejpozdeji dnes", "hrozi", "pokuta", "exekuc",
      )

  private val ASKS_LOGIN =
      listOf(
          "prihlaste", "prihlasit se", "prihlaseni", "overte", "overit", "overeni", "aktualizujte", "potvrdte udaje",
          "zadejte", "vyplnte", "pin", "heslo", "cislo karty", "cvv", "udaje karty", "prihlasovaci",
          "doplatte", "uhradte poplatek",
      )

  /**
   * Opravdu citlivé údaje. Obecné „ověřte“ / „přihlaste se“ s neznámým odkazem posílá i lékárna nebo datová schránka –
   * samo o sobě to podvod nedělá (audit #21).
   */
  private val CREDENTIALS =
      listOf("pin", "heslo", "cislo karty", "cvv", "udaje karty", "udaje z karty", "prihlasovaci", "potvrdte udaje",
          "doplatte", "uhradte poplatek")

  /** Výhra (audit #45): s neznámým odkazem podvod i bez ML modelu. */
  private val PRIZE = listOf("vyhral", "gratulujeme", "vyzvednete si", "vyhru", "vyherce")

  /** Telefonní číslo ve zprávě („zavolejte na linku 777 123 456“) – podvod přes zpětné volání (audit #45). */
  private val PHONE = Regex("""(?<!\d)(?:\+?420\s?)?\d{3}\s?\d{3}\s?\d{3}(?!\d)""")
  private val CALLBACK_TOPIC = listOf("bank", "polici", "uct", "kart", "transakc", "sporitel")
  private val CALL_WORDS = listOf("zavolejte", "volejte", "kontaktujte", "linku", "lince", "volat")

  /** Krátké výrazy jen jako celé slovo: „pin“ není „pinzeta“, „cvv“ není součást jiného slova. */
  private val WHOLE_WORD = setOf("pin", "cvv")

  private val SAFE_ACCOUNT =
      listOf(
          "bezpecny ucet", "bezpecneho uctu", "bezpecnem uctu", "bezpecnou schranku", "chraneny ucet",
          "chraneneho uctu", "prevedte uspory", "prevedte penize", "prevedte prostredky", "prevedte vsechny",
      )

  /** Nad tímto ML skóre je text podezřelý sám o sobě; nad [ML_SUPPORT] pomůže k verdiktu s jiným důvodem. */
  private const val ML_ALONE = 0.8
  private const val ML_SUPPORT = 0.5

  fun check(text: String, scorer: ScamTextScorer = ScamTextScorer.NONE): TextVerdict {
    val plain = normalize(text)
    val domains = domains(plain)
    val reasons = linkedSetOf<ScamReason>()

    var worst: String? = null
    var worstRank = -1
    for (d in domains) {
      val (reason, rank) =
          when {
            isOfficial(d) -> null to 0
            d in SHORTENERS -> ScamReason.SHORT_LINK to 2
            isLookalike(d) -> ScamReason.LOOKALIKE_DOMAIN to 3
            else -> ScamReason.UNKNOWN_LINK to 1
          }
      reason?.let { reasons += it }
      if (rank > worstRank) {
        worst = d
        worstRank = rank
      }
    }

    val urgency = URGENCY.any { it in plain }
    fun mentions(word: String) =
        Regex(if (word in WHOLE_WORD) """(?<![a-z])${Regex.escape(word)}(?![a-z])""" else """(?<![a-z])${Regex.escape(word)}""").containsMatchIn(plain)
    val login = ASKS_LOGIN.any(::mentions)
    val credentials = CREDENTIALS.any(::mentions)
    // „Na vašem účtu proběhla podezřelá transakce. Neprodleně kontaktujte naši linku 777 123 456.“
    val prize = PRIZE.any { it in plain }
    val callback =
        domains.isEmpty() && urgency && PHONE.containsMatchIn(plain) && CALL_WORDS.any { it in plain } && CALLBACK_TOPIC.any { it in plain }
    val safeAccount = SAFE_ACCOUNT.any { it in plain }
    if (urgency || (prize && ScamReason.UNKNOWN_LINK in reasons)) reasons += ScamReason.URGENCY
    if (login) reasons += ScamReason.ASKS_LOGIN
    if (safeAccount) reasons += ScamReason.SAFE_ACCOUNT

    val ml = runCatching { scorer.score(text) }.getOrDefault(0.0).coerceIn(0.0, 1.0)
    if (ml >= ML_SUPPORT) reasons += ScamReason.ML_SCORE

    val unknownLink = ScamReason.UNKNOWN_LINK in reasons
    val suspicious =
        ScamReason.LOOKALIKE_DOMAIN in reasons ||
            ScamReason.SHORT_LINK in reasons && (urgency || login || ml >= ML_SUPPORT) ||
            safeAccount ||
            unknownLink && (urgency || credentials || prize) ||
            callback ||
            urgency && login && domains.none { isOfficial(it) } ||
            ml >= ML_ALONE ||
            ml >= ML_SUPPORT && (unknownLink || urgency || login)

    val rules =
        listOf(
                ScamReason.LOOKALIKE_DOMAIN to 0.9,
                ScamReason.SAFE_ACCOUNT to 0.9,
                ScamReason.SHORT_LINK to 0.5,
                ScamReason.UNKNOWN_LINK to 0.3,
                ScamReason.URGENCY to 0.3,
                ScamReason.ASKS_LOGIN to 0.3,
            )
            .filter { it.first in reasons }
            .fold(0.0) { acc, (_, w) -> 1 - (1 - acc) * (1 - w) }
    val score = maxOf(ml, rules).let { if (suspicious) maxOf(it, 0.7) else minOf(it, 0.49) }

    // Jen důvody, které k verdiktu přispěly; u nepodezřelého textu se nic nehlásí.
    val shown = if (suspicious) reasons.toList() else emptyList()
    return TextVerdict(suspicious, shown, worst, score)
  }

  /** Všechny domény v textu (malými písmeny, bez „www.“), v pořadí výskytu, bez opakování. */
  fun domains(text: String): List<String> {
    val plain = if (text.any { it.isUpperCase() || it.code > 127 }) normalize(text) else text
    return DOMAIN.findAll(plain).map { it.groupValues[1].removePrefix("www.") }.distinct().toList()
  }

  fun isOfficial(domain: String): Boolean = OFFICIAL.any { domain == it || domain.endsWith(".$it") }

  /**
   * Podvržená doména: obsahuje jméno značky (i s číslicemi místo písmen: „c5as“, „sp0ritelna“), nebo je
   * o jedno písmeno vedle oficiální („csass.cz“, „cass.cz“), a přitom není oficiální.
   */
  fun isLookalike(domain: String): Boolean {
    if (isOfficial(domain)) return false
    val labels = domain.split('.')
    // Dlouhé značky hledat ve slepeném těle („sporitelna-bezpecnost“), krátké jen jako samostatné slovo.
    val separated = deLeet(labels.dropLast(1).joinToString("-"))
    val squashed = separated.replace("-", "")
    if (BRANDS.any { brand -> if (brand.length >= 5 && brand !in WORD_ONLY_BRANDS) brand in squashed else isWord(separated, brand) }) return true
    val main = labels.getOrNull(labels.size - 2) ?: return false
    return OFFICIAL.any { off ->
      val offMain = off.substringBeforeLast('.').substringAfterLast('.')
      offMain.length >= 4 && main != offMain && editDistanceAtMostOne(deLeet(main).replace("-", ""), offMain)
    }
  }

  /** Krátká značka (csas, ppl, dpd, cnb) jen jako samostatné slovo v doméně, ať „apple“ není „ppl“. */
  private fun isWord(separated: String, brand: String): Boolean =
      Regex("""(?<![a-z])$brand(?![a-z])""").containsMatchIn(separated.replace(Regex("[0-9]"), "-"))

  private fun deLeet(s: String) =
      s.map {
            when (it) {
              '0' -> 'o'
              '1' -> 'l'
              '3' -> 'e'
              '4' -> 'a'
              '5' -> 's'
              '7' -> 't'
              else -> it
            }
          }
          .joinToString("")

  private fun editDistanceAtMostOne(a: String, b: String): Boolean {
    if (a == b) return true
    if (kotlin.math.abs(a.length - b.length) > 1) return false
    var i = 0
    var j = 0
    var edits = 0
    while (i < a.length && j < b.length) {
      if (a[i] == b[j]) {
        i++
        j++
        continue
      }
      if (++edits > 1) return false
      when {
        a.length > b.length -> i++
        a.length < b.length -> j++
        // Prohozená sousední písmena („cssa“) počítat jako jednu chybu.
        i + 1 < a.length && j + 1 < b.length && a[i] == b[j + 1] && a[i + 1] == b[j] -> {
          i += 2
          j += 2
        }
        else -> {
          i++
          j++
        }
      }
    }
    return edits + (a.length - i) + (b.length - j) <= 1
  }

  /**
   * Malá písmena, bez diakritiky, opravy typických chyb OCR v adresách: mezery kolem „://“, „/“ a tečky před
   * koncovkou, čárka místo tečky před koncovkou, mezera kolem pomlčky uvnitř domény.
   */
  internal fun normalize(text: String): String {
    var s = Normalizer.normalize(text.lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "")
    s = s.replace(Regex("""h\s*t\s*t\s*p\s*(s?)\s*:\s*/\s*/\s*"""), "http$1://")
    s = s.replace(Regex("""\bw\s*w\s*w\s*[.,]\s*"""), "www.")
    s = s.replace(Regex("""([a-z0-9])\s*[.,]\s*($LOOSE_TLDS)(?![a-z0-9])"""), "$1.$2")
    s = s.replace(Regex("""([a-z0-9])\s*-\s*([a-z0-9][a-z0-9-]*\.(?:$TLDS))(?![a-z0-9])"""), "$1-$2")
    s = s.replace(Regex("""([a-z0-9])-\s+([a-z0-9][a-z0-9-]*\.(?:$TLDS))(?![a-z0-9])"""), "$1-$2")
    s = s.replace(Regex("""\s+"""), " ")
    return s
  }
}
