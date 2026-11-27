package cz.druheoci.core

/**
 * „Přečti mi to“: OCR text z fotky, který není platba, dopis, cenovka ani podezřelá zpráva, Iris přečte nahlas.
 * Čistě lokálně – text nikdy nejde do sítě ani do LLM.
 *
 * Vyčistí OCR (spojí rozlámané řádky do vět, zahodí řádky ze symbolů a šumu, sloučí mezery) a zkrátí na
 * [MAX_SENTENCES] věty / [MAX_CHARS] znaků, aby se to dalo poslouchat.
 */
object ReadAloud {
  const val MAX_SENTENCES = 3
  const val MAX_CHARS = 250
  const val MIN_LETTERS = 15

  data class Result(val text: String, val truncated: Boolean)

  /** Čitelný text pro hlas, nebo null, když na fotce nic čitelného není. */
  fun prepare(raw: String?): Result? {
    val clean = clean(raw ?: return null)
    if (clean.count { it.isLetter() } < MIN_LETTERS) return null
    val sentences = sentences(clean)
    val out = mutableListOf<String>()
    var length = 0
    for (s in sentences) {
      if (out.size == MAX_SENTENCES) break
      val add = if (out.isEmpty()) s.length else s.length + 1
      if (length + add > MAX_CHARS) {
        if (out.isEmpty()) out += cut(s)
        break
      }
      out += s
      length += add
    }
    return Result(out.joinToString(" "), truncated = out.size < sentences.size || out.first() != sentences.first())
  }

  /** Spojí řádky do souvislého textu, zahodí šum. Konec řádku bez interpunkce = věta pokračuje. */
  fun clean(raw: String): String {
    val lines = raw.lines().map { it.replace(Regex("""\s+"""), " ").trim() }.filter { readable(it) }
    val sb = StringBuilder()
    for (line in lines) {
      when {
        sb.isEmpty() -> sb.append(line)
        sb.endsWith("-") && sb.length >= 2 && sb[sb.length - 2].isLetter() && line.first().isLowerCase() -> {
          sb.setLength(sb.length - 1) // rozdělené slovo „plat-\nba“
          sb.append(line)
        }
        sb.last() in ".!?:" -> sb.append(' ').append(line)
        // Nový řádek s velkým písmenem po řádku bez interpunkce = nadpis / položka – oddělit tečkou.
        line.first().isUpperCase() && sb.last().isLetterOrDigit() && endsLikeHeading(sb) -> sb.append(". ").append(line)
        else -> sb.append(' ').append(line)
      }
    }
    return sb.toString().replace(Regex("""\s+"""), " ").replace(Regex("""\s+([.,!?:;])"""), "$1").trim()
  }

  /**
   * Řádek, který dává smysl číst: aspoň dvě písmena a písmena tvoří aspoň polovinu znaků – nebo datum, čas,
   * otevírací doba či telefon („Po–Pá 9:00–17:00“, „12. 12. 2026 v 19:00“, „Info: 777 123 456“, audit #28).
   */
  private fun readable(line: String): Boolean {
    val visible = line.count { !it.isWhitespace() }
    val letters = line.count { it.isLetter() }
    if (letters >= 2 && letters * 2 >= visible) return true
    val alnum = line.count { it.isLetterOrDigit() }
    return USEFUL_NUMBERS.containsMatchIn(line) && alnum * 3 >= visible * 2
  }

  /** Čas, datum, telefon. */
  private val USEFUL_NUMBERS =
      Regex("""\b\d{1,2}[:.]\d{2}\b|\b\d{1,2}\.\s?\d{1,2}\.(?:\s?\d{4})?|(?<!\d)(?:\+?420\s?)?\d{3}\s?\d{3}\s?\d{3}(?!\d)""")

  /** Předchozí řádek byl krátký (nadpis, položka na displeji) – další řádek s velkým písmenem je nová věta. */
  private fun endsLikeHeading(sb: StringBuilder): Boolean {
    val lastLine = sb.substring(maxOf(0, sb.lastIndexOfAny(charArrayOf('.', '!', '?', ':')) + 1)).trim()
    return lastLine.split(' ').size <= 4
  }

  /** Věty. Za „15.“ následovaným číslem („15. 12. 2026“) věta nekončí – je to datum (audit #28). */
  private fun sentences(text: String): List<String> {
    val parts = mutableListOf<String>()
    var start = 0
    for (m in SPLIT.findAll(text)) {
      val before = text.substring(start, m.range.first)
      val next = text.getOrNull(m.range.last + 1)
      if (next != null && next.isDigit() && DAY_DOT.containsMatchIn(before)) continue
      parts += text.substring(start, m.range.first)
      start = m.range.last + 1
    }
    parts += text.substring(start)
    return parts.map { it.trim() }.filter { it.isNotEmpty() }.map { if (it.last() in ".!?…") it else "$it." }
  }

  private val SPLIT = Regex("""(?<=[.!?])\s+(?=\p{Lu}|\d|„)""")
  private val DAY_DOT = Regex("""(?:^|[\s(–-])\d{1,2}\.$""")

  /** Příliš dlouhá první věta: useknout na celém slově. */
  private fun cut(s: String): String {
    val head = s.take(MAX_CHARS)
    val space = head.lastIndexOf(' ')
    return (if (space > MAX_CHARS / 2) head.take(space) else head).trimEnd(',', ';', ':', '-', ' ') + "…"
  }
}

/**
 * „Přečti mi to“, „co tam je napsáno“, „co je to za dopis“, „kolik to stojí“ – otázka na to, co je na fotce (audit #1).
 * Offline, bez LLM: odpoví fotka (dopis → cenovka → přečtení), ne „s tím vám neporadím“.
 */
object PhotoQuestion {
  /** Jednoznačně o fotce. */
  private val STRONG =
      listOf("precti", "prectete", "precist", "predcti", "predctete", "napsan", "co tam je", "co je tam", "co tam stoji",
          "co tam pise", "co tam pisou", "co mi pisou", "co je to za", "co to je za", "co to je zac", "o cem to je",
          "o co jde", "co vidis", "co vidite", "podivej se na", "podivejte se na", "je to podvod", "je to pravda",
          "je to pravi", "kolik tam je", "co na tom je", "co na tom stoji", "v korunach", "na korun")
  /** O fotce, jen když to není bankovní otázka („kolik stojí O2“ je otázka na platby). */
  private val WEAK = listOf("kolik to stoji", "kolik stoji", "kolik to je", "kolik to dela", "co to je", "co je to")

  fun matches(hypotheses: List<String>, today: java.time.LocalDate): Boolean {
    val norm = hypotheses.filter { it.isNotBlank() }.map { " ${BankQuestionParser.normalize(it)} " }
    if (norm.isEmpty()) return false
    if (norm.any { n -> STRONG.any { n.contains(" $it") } }) return true
    if (norm.none { n -> WEAK.any { n.contains(" $it") } }) return false
    val q = BankQuestionParser.parseBest(hypotheses, today)
    return q == BankQuestion.Unknown || q == BankQuestion.OffTopic
  }
}
