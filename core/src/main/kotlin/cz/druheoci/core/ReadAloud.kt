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

  /** Řádek, který dává smysl číst: aspoň dvě písmena a písmena tvoří aspoň polovinu znaků. */
  private fun readable(line: String): Boolean {
    val visible = line.count { !it.isWhitespace() }
    val letters = line.count { it.isLetter() }
    return letters >= 2 && letters * 2 >= visible
  }

  /** Předchozí řádek byl krátký (nadpis, položka na displeji) – další řádek s velkým písmenem je nová věta. */
  private fun endsLikeHeading(sb: StringBuilder): Boolean {
    val lastLine = sb.substring(maxOf(0, sb.lastIndexOfAny(charArrayOf('.', '!', '?', ':')) + 1)).trim()
    return lastLine.split(' ').size <= 4
  }

  private fun sentences(text: String): List<String> =
      text.split(Regex("""(?<=[.!?])\s+(?=\p{Lu}|\d|„)"""))
          .map { it.trim() }
          .filter { it.isNotEmpty() }
          .map { if (it.last() in ".!?…") it else "$it." }

  /** Příliš dlouhá první věta: useknout na celém slově. */
  private fun cut(s: String): String {
    val head = s.take(MAX_CHARS)
    val space = head.lastIndexOf(' ')
    return (if (space > MAX_CHARS / 2) head.take(space) else head).trimEnd(',', ';', ':', '-', ' ') + "…"
  }
}
