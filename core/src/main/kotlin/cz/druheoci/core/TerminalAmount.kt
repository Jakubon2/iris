package cz.druheoci.core

import java.text.Normalizer

/**
 * „Kolik ukazuje terminál?“ – částka v korunách na displeji platebního terminálu nebo pokladny (z OCR).
 * Pro nevidomé a slabozraké: při placení kartou nevidí částku a musí věřit prodavači.
 *
 * Dvě síly nálezu:
 * - [Reading.cardCue] = na displeji je jasný pokyn terminálu (přiložte/vložte kartu, PIN, bezkontaktně).
 *   V toku jde PŘED [LetterSummarizer] – ten by z řádku „Přiložte kartu“ udělal odesílatele dopisu.
 * - bez pokynu (jen „Celkem 89 Kč“ / „TOTAL CZK 349.00“ / krátký text s jednou částkou) jde PO dopisu,
 *   aby dopis s částkou zůstal dopisem. Cizí měna (cenovka) se jako slabý nález nebere – zůstává [PriceTag].
 *
 * Dlouhé texty (dopisy, účtenky s položkami) terminál nejsou. Částka vždy s korunami (CZK/Kč/,-), takže data,
 * časy, telefony, IBAN a VS se neberou.
 */
object TerminalAmount {
  data class Reading(val amountMinor: Long, val cardCue: Boolean, val pinCue: Boolean)

  private const val NUM = """(\d{1,3}(?:[ .  ]\d{3})+|\d{1,7})(?:[.,](\d{2}))?"""
  private val CUR_AFTER = Regex("""(?<![\d.,])$NUM\s*(?:,-|CZK|K[čcČC])(?!\p{L})""", RegexOption.IGNORE_CASE)
  // Za částkou nesmí pokračovat „,249.00“ (anglický formát, audit #24).
  private val CUR_BEFORE = Regex("""(?<!\p{L})(?:CZK|K[čcČC])\s*:?\s*$NUM(?![\d]|[.,]\d)""", RegexOption.IGNORE_CASE)
  /** „1,249.00“ → „1249.00“: čárka jako oddělovač tisíců jen s tečkou a haléři za ní. */
  private val EN_THOUSANDS = Regex("""(?<![\d.,])(\d{1,3}(?:,\d{3})+)\.(\d{2})(?![\d])""")

  /** Jen skutečné pokyny terminálu – holé „kartu“ nebo „přiložte“ bývá v dopisech (audit #26). */
  private val CARD_CUES =
      listOf("prilozte kart", "vlozte kart", "zadejte pin", "pin:", "bezkontakt", "contactless",
          "insert card", "tap card", "present card", "enter pin", "prilozte telefon", "prilozte mobil")
  /** Výsledná částka (vyhraje nad mezisoučtem a „částkou“ před spropitným, audit #23). */
  private val TOTAL_LABELS = listOf("celkem", "total", "k uhrade", "k zaplaceni", "suma")
  private val LABELS = TOTAL_LABELS + listOf("castka", "amount", "platba")
  /** Znaky dopisu / faktury – bez pokynu terminálu pak nejde o displej. */
  private val LETTER_MARKS = listOf("variabilni", "splatnost", "vazen", "cislo uctu", "iban", "dodavatel", "odberatel")
  private val QUESTIONS =
      listOf("terminal", "ukazuje", "na displeji", "na pokladne", "kolik mam zaplatit", "kolik zaplatim", "kolik platim",
          "kolik to stoji", "kolik to je", "kolik to dela", "jaka je castka", "jakou castku", "kolik chteji",
          // audit #53
          "kolik mam platit", "kolik stoji", "kolik se plati", "kolik chce", "kolik mam dat", "kolik to bude")

  private const val MAX_LINES_CARD = 8
  private const val MAX_LINES_LABEL = 6
  private const val MAX_LINES_BARE = 4

  private data class Hit(val minor: Long, val line: Int)

  fun find(text: String?): Reading? {
    if (text.isNullOrBlank()) return null
    val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
    if (lines.isEmpty()) return null
    val norm = lines.map { plain(it) }
    val all = norm.joinToString("\n")
    val hits = lines.flatMapIndexed { i, l -> amountsIn(l).map { Hit(it, i) } }
    if (hits.isEmpty()) return null
    val pinCue = Regex("""\bpin\b""").containsMatchIn(all)
    val cardCue = CARD_CUES.any { all.contains(it) }
    fun labelledBy(labels: List<String>) =
        hits.filter { h -> labels.any { norm[h.line].contains(it) || norm.getOrNull(h.line - 1)?.contains(it) == true } }
    val labelled = labelledBy(LABELS)
    // Celkem > částka; z více celkových částek ta poslední (pod spropitným bývá výsledek).
    val best = labelledBy(TOTAL_LABELS).lastOrNull() ?: labelled.lastOrNull() ?: hits.maxBy { it.minor }
    val distinct = hits.map { it.minor }.distinct().size
    val ok =
        when {
          cardCue -> lines.size <= MAX_LINES_CARD && LETTER_MARKS.none { all.contains(it) }
          PriceTag.find(text) != null -> false
          LETTER_MARKS.any { all.contains(it) } -> false
          labelled.isNotEmpty() -> lines.size <= MAX_LINES_LABEL && distinct <= 3
          else -> lines.size <= MAX_LINES_BARE && distinct == 1
        }
    if (!ok || best.minor <= 0) return null
    return Reading(best.minor, cardCue, pinCue)
  }

  /** „Kolik ukazuje terminál?“, „kolik mám zaplatit“ – otázka na částku před očima, ne na účet. */
  fun isQuestion(heard: String?): Boolean {
    if (heard.isNullOrBlank()) return false
    val n = plain(heard)
    return QUESTIONS.any { n.contains(it) }
  }

  private fun amountsIn(raw: String): List<Long> {
    val line = EN_THOUSANDS.replace(raw) { m -> m.groupValues[1].replace(",", "") + "." + m.groupValues[2] }
    val out = mutableListOf<Pair<IntRange, Long>>()
    for (re in listOf(CUR_AFTER, CUR_BEFORE)) {
      for (m in re.findAll(line)) {
        if (out.any { it.first.first <= m.range.last && m.range.first <= it.first.last }) continue
        minor(m.groupValues[1], m.groupValues[2])?.let { out += m.range to it }
      }
    }
    return out.sortedBy { it.first.first }.map { it.second }
  }

  private fun minor(whole: String, cents: String): Long? {
    val w = whole.filter { it.isDigit() }.toLongOrNull() ?: return null
    if (w > 9_999_999) return null
    return w * 100 + (cents.toLongOrNull() ?: 0)
  }

  private fun plain(s: String): String =
      Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD).replace(Regex("""\p{M}+"""), "")
}

/**
 * Obrazovka bankomatu (audit #27): nabídka, výběr částky, poplatek, „Vložte kartu“. Jinak by se z nabídky stal
 * „dopis“ a z poplatku „terminál, přiložte kartu“. Jen krátké texty se silným znakem bankomatu.
 */
object AtmScreen {
  sealed interface Reading {
    /** „Poplatek za výběr 40 Kč. Pokračovat?“ */
    data class Fee(val amountMinor: Long, val asksContinue: Boolean) : Reading

    /** „Vyberte částku: 500, 1 000, 2 000, Jiná částka“ */
    data class Amounts(val amountsMinor: List<Long>, val other: Boolean) : Reading

    /** Nabídka nebo pokyn – řádky tak, jak jsou. */
    data class Menu(val items: List<String>) : Reading
  }

  private val STRONG =
      listOf("vyber hotovosti", "vyberte castku", "jina castka", "poplatek za vyber", "vyjmete kartu", "odeberte kartu",
          "vlozte kartu", "zustatek na uctu", "dobiti telefonu", "vyberte transakci", "vyberte sluzbu", "prevezmete hotovost",
          "odeberte hotovost")
  private const val MAX_LINES = 8
  private val AMOUNT = Regex("""(?<![\d.,])(\d{1,3}(?:[ .  ]\d{3})+|\d{2,6})(?:[.,]\d{2}|,-)?\s*(?:K[čc]|CZK)?(?![\d])""", RegexOption.IGNORE_CASE)

  fun find(text: String?): Reading? {
    if (text.isNullOrBlank()) return null
    val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
    if (lines.isEmpty() || lines.size > MAX_LINES) return null
    val norm = lines.map { plain(it) }
    val all = norm.joinToString("\n")
    if (STRONG.none { all.contains(it) }) return null
    // Dopis nebo faktura, která o výběru jen mluví, bankomat není.
    if (listOf("vazen", "splatnost", "variabilni", "dodavatel", "iban").any { all.contains(it) }) return null
    val feeLine = norm.indexOfFirst { it.contains("poplatek") }
    if (feeLine >= 0) {
      val fee = amountIn(lines[feeLine]) ?: lines.getOrNull(feeLine + 1)?.let { amountIn(it) }
      if (fee != null) return Reading.Fee(fee, all.contains("pokracovat") || Regex("""\bano\b""").containsMatchIn(all))
    }
    val amounts = lines.filter { l -> plain(l).count { it.isLetter() } <= 3 }.mapNotNull { amountIn(it) }
    if (amounts.size >= 2) return Reading.Amounts(amounts, all.contains("jina castka"))
    return Reading.Menu(lines)
  }

  private fun amountIn(line: String): Long? {
    val m = AMOUNT.find(line) ?: return null
    val whole = m.groupValues[1].filter { it.isDigit() }.toLongOrNull() ?: return null
    return whole * 100
  }

  private fun plain(s: String): String =
      Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD).replace(Regex("""\p{M}+"""), "")
}
