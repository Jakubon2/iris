package cz.druheoci.core

import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * Evaluace textů za celý řetězec LinkGuard (pravidla) + ScamTextModel (ML) na SYNTETICKÉ sadě týmu
 * (tools/ml/data/scam.txt, legit.txt). Pozor: ML se na těchto větách trénovalo, čísla „pravidla + ML“ jsou
 * proto nadsazená – férové je číslo „jen pravidla“ (pravidla data neviděla) a odložená sada v docs/eval.md §2.
 * Výstup build/eval/texts.md.
 */
class EvalTextsTest {
  private fun lines(name: String) =
      listOf(File("../tools/ml/data/$name"), File("tools/ml/data/$name")).first { it.exists() }
          .readLines(Charsets.UTF_8).map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }

  @Test
  fun `evaluace textu LinkGuard a ML`() {
    val scam = lines("scam.txt")
    val legit = lines("legit.txt")
    val ml = ScamTextModel.load() ?: ScamTextScorer.NONE
    fun rate(xs: List<String>, scorer: ScamTextScorer) = xs.count { LinkGuard.check(it, scorer).suspicious }
    val rScam = rate(scam, ScamTextScorer.NONE)
    val rLegit = rate(legit, ScamTextScorer.NONE)
    val mScam = rate(scam, ml)
    val mLegit = rate(legit, ml)
    val report = buildString {
      appendLine("| Řetězec | Podvodné zachyceno | Běžné s falešným poplachem |")
      appendLine("|---|---:|---:|")
      appendLine("| jen pravidla LinkGuard | $rScam z ${scam.size} | $rLegit z ${legit.size} |")
      appendLine("| pravidla + ML (nadsazené, ML vidělo data) | $mScam z ${scam.size} | $mLegit z ${legit.size} |")
    }
    File("build/eval").mkdirs()
    File("build/eval/texts.md").writeText(report)
    println(report)
    assertTrue(scam.size >= 100 && legit.size >= 100)
    // Pojistka: pravidla nesmí dělat falešné poplachy u víc než 5 % běžných zpráv.
    assertTrue(rLegit * 20 <= legit.size, "pravidla: falešné poplachy $rLegit z ${legit.size}")
  }
}
