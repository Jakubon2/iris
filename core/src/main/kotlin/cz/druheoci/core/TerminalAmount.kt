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
  private val CUR_BEFORE = Regex("""(?<!\p{L})(?:CZK|K[čcČC])\s*:?\s*$NUM(?![\d])""", RegexOption.IGNORE_CASE)

  private val CARD_CUES =
      listOf("prilozte kart", "vlozte kart", "prilozte", "zadejte pin", "pin:", "bezkontakt", "contactless",
          "insert card", "tap card", "present card", "enter pin", "kartu")
  private val LABELS = listOf("celkem", "castka", "total", "amount", "k uhrade", "platba", "suma", "k zaplaceni")
  /** Znaky dopisu / faktury – bez pokynu terminálu pak nejde o displej. */
  private val LETTER_MARKS = listOf("variabilni", "splatnost", "vazen", "cislo uctu", "iban", "dodavatel", "odberatel")
  private val QUESTIONS =
      listOf("terminal", "ukazuje", "na displeji", "na pokladne", "kolik mam zaplatit", "kolik zaplatim", "kolik platim",
          "kolik to stoji", "kolik to je", "kolik to dela", "jaka je castka", "jakou castku", "kolik chteji")

  private const val MAX_LINES_CARD = 15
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
    val labelled = hits.filter { h -> LABELS.any { norm[h.line].contains(it) || norm.getOrNull(h.line - 1)?.contains(it) == true } }
    val best = labelled.firstOrNull() ?: hits.maxBy { it.minor }
    val distinct = hits.map { it.minor }.distinct().size
    val ok =
        when {
          cardCue -> lines.size <= MAX_LINES_CARD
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

  private fun amountsIn(line: String): List<Long> {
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
