package cz.druheoci.core

import java.text.Normalizer

/**
 * Porovná jméno příjemce z QR kódu se jménem majitele účtu v registru (kontrakt v2).
 *
 * Normalizace: bez diakritiky, malá písmena, bez právních forem (s.r.o., a.s., z.s.…) a titulů
 * (Ing., MUDr., Ph.D.…), bez interpunkce, seřazené tokeny (pořadí jména a příjmení nehraje roli).
 *
 * - [NameMatch.MATCH]: stejný počet tokenů a každý sedí – přesně, nebo s jedním překlepem
 *   (Damerau-Levenshtein ≤ 1) u tokenů od [TYPO_MIN_LENGTH] znaků.
 * - [NameMatch.CLOSE_MATCH]: jméno z QR je zkrácenou verzí jména v registru – všechny jeho tokeny jsou
 *   PŘESNĚ v registru („O2“ × „O2 Czech Republic“). Jméno z registru se smí říct nahlas.
 * - [NameMatch.NO_MATCH]: cokoli jiného. Jméno z registru se NIKDY neříká.
 * - [NameMatch.UNAVAILABLE]: jedno z jmen chybí nebo po normalizaci nic nezbyde.
 *
 * Úmyslně přísné: „Jan Novák“ × „Jana Nováková“ i „Tomáš Černý“ × „Tomáš Černík“ jsou jiné osoby.
 * Jaro-Winkler se ukázal jako příliš benevolentní (viz PayeeNameMatcherTest).
 */
object PayeeNameMatcher {
  const val TYPO_MIN_LENGTH = 4

  fun check(qrName: String?, registeredName: String?): NameCheck {
    if (qrName.isNullOrBlank() || registeredName.isNullOrBlank()) return NameCheck(NameMatch.UNAVAILABLE)
    val a = tokens(qrName)
    val b = tokens(registeredName)
    if (a.isEmpty() || b.isEmpty()) return NameCheck(NameMatch.UNAVAILABLE)
    return when (classify(a, b)) {
      NameMatch.MATCH -> NameCheck(NameMatch.MATCH)
      NameMatch.CLOSE_MATCH -> NameCheck(NameMatch.CLOSE_MATCH, registeredName.trim())
      else -> NameCheck(NameMatch.NO_MATCH)
    }
  }

  /** Podíl tokenů kratšího jména, které mají protějšek v delším (0–1) – pro evaluaci. */
  fun similarity(x: String, y: String): Double {
    val a = tokens(x)
    val b = tokens(y)
    if (a.isEmpty() || b.isEmpty()) return 0.0
    val (short, long) = if (a.size <= b.size) a to b else b to a
    return pair(short, long, typos = true).toDouble() / long.size
  }

  private fun classify(a: List<String>, b: List<String>): NameMatch {
    if (a == b) return NameMatch.MATCH
    if (a.size == b.size && pair(a, b, typos = true) == a.size) return NameMatch.MATCH
    // CLOSE_MATCH hlavně když QR jméno je zkratkou jména v registru („O2“ × „O2 Czech Republic“).
    // Obráceně (QR přidává slova) jen o jedno slovo k víceslovnému jménu („Kavárna Slunce Praha“ × „Kavárna Slunce“).
    // „O2 Czech Republic Petr Novák“ na účtu „Petr Novák“ = vydávání se za firmu → NO_MATCH.
    // U CLOSE_MATCH Iris přečte jméno z registru, takže uživatel slyší, komu doopravdy platí.
    if (a.size < b.size && pair(a, b, typos = false) == a.size) return NameMatch.CLOSE_MATCH
    if (b.size >= 2 && a.size == b.size + 1 && pair(b, a, typos = false) == b.size) return NameMatch.CLOSE_MATCH
    return NameMatch.NO_MATCH
  }

  /** Kolik tokenů z [xs] má (každý jiný) protějšek v [ys]. */
  private fun pair(xs: List<String>, ys: List<String>, typos: Boolean): Int {
    val used = BooleanArray(ys.size)
    var n = 0
    // Nejdřív přesné shody, pak překlepy – ať překlep „nesebere“ token, který má přesný protějšek.
    val pending = xs.toMutableList()
    for (x in xs) {
      val j = ys.indices.firstOrNull { !used[it] && ys[it] == x } ?: continue
      used[j] = true
      pending.remove(x)
      n++
    }
    if (typos) {
      for (x in pending) {
        val j = ys.indices.firstOrNull { !used[it] && closeToken(x, ys[it]) } ?: continue
        used[j] = true
        n++
      }
    }
    return n
  }

  private fun closeToken(x: String, y: String): Boolean =
      minOf(x.length, y.length) >= TYPO_MIN_LENGTH && damerau(x, y) <= 1

  private val LEGAL_FORMS =
      listOf(
          "spol s r o", "spol s ro", "s r o", "sro", "a s", "as", "z s", "zs", "v o s", "vos", "k s", "ks",
          "o p s", "ops", "z u", "zu", "s p", "sp", "se", "druzstvo", "gmbh", "ltd", "inc", "llc")
  private val TITLES =
      setOf("ing", "mgr", "bc", "mudr", "judr", "phdr", "rndr", "paeddr", "mvdr", "mga", "ingarch", "phd", "thd", "csc",
          "drsc", "dis", "doc", "prof", "dr", "mba", "llm", "pan", "pani")

  internal fun tokens(name: String): List<String> {
    var s = Normalizer.normalize(name, Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "").lowercase()
    s = s.replace(Regex("\\b(ph|th)\\.\\s*d\\b\\.?")) { " ${it.groupValues[1]}d " }
    s = s.replace('&', ' ').replace(Regex("[^a-z0-9]+"), " ").trim()
    if (s in LEGAL_FORMS) return emptyList()
    // Právní formy na konci jména („energie praha a s“, „novak spol s r o“).
    var changed = true
    while (changed) {
      changed = false
      for (f in LEGAL_FORMS) {
        if (s.endsWith(" $f")) {
          s = s.removeSuffix(" $f").trim()
          changed = true
        }
      }
    }
    return s.split(' ').filter { it.isNotBlank() && it !in TITLES }.sorted()
  }

  /** Damerau-Levenshtein (optimal string alignment). */
  internal fun damerau(a: String, b: String): Int {
    val d = Array(a.length + 1) { IntArray(b.length + 1) }
    for (i in 0..a.length) d[i][0] = i
    for (j in 0..b.length) d[0][j] = j
    for (i in 1..a.length) {
      for (j in 1..b.length) {
        val cost = if (a[i - 1] == b[j - 1]) 0 else 1
        d[i][j] = minOf(d[i - 1][j] + 1, d[i][j - 1] + 1, d[i - 1][j - 1] + cost)
        if (i > 1 && j > 1 && a[i - 1] == b[j - 2] && a[i - 2] == b[j - 1]) d[i][j] = minOf(d[i][j], d[i - 2][j - 2] + 1)
      }
    }
    return d[a.length][b.length]
  }
}
