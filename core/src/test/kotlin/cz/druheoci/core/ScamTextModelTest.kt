package cz.druheoci.core

import java.io.File
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlin.test.fail

/** ScamTextModel: parita s Pythonem (tools/ml/parity.tsv) a zdravý rozum na pár zjevných textech. */
class ScamTextModelTest {
  private val model: ScamTextModel = assertNotNull(ScamTextModel.load(), "chybí scam_model.json v resources")

  /** Gradle spouští testy :core s pracovním adresářem core/, z IDE to bývá kořen repa. */
  private fun parityFile(): File =
      listOf(File("../tools/ml/parity.tsv"), File("tools/ml/parity.tsv")).firstOrNull { it.isFile }
          ?: fail("nenalezen tools/ml/parity.tsv (pracovní adresář ${File(".").absolutePath})")

  @Test
  fun parityWithPython() {
    val rows =
        parityFile().readLines(Charsets.UTF_8).filter { it.isNotEmpty() && !it.startsWith("#") }
    assertTrue(rows.size >= 20, "parity.tsv má jen ${rows.size} řádků")
    for (line in rows) {
      val tab = line.indexOf('\t')
      val expected = line.substring(0, tab).toDouble()
      val text = line.substring(tab + 1)
      val actual = model.score(text)
      assertTrue(abs(actual - expected) < 1e-6, "parita: Python $expected, Kotlin $actual pro „$text“")
    }
  }

  @Test
  fun modelLoadsWithThreshold() {
    assertEquals(4000, model.featureCount)
    assertTrue(model.threshold in 0.2..0.9, "práh ${model.threshold}")
    assertTrue(ScamTextModel.loadDefault() is ScamTextModel)
    assertSame(ScamTextModel.loadDefault(), ScamTextModel.loadDefault())
  }

  @Test
  fun obviousScamAboveThreshold() {
    val texts =
        listOf(
            "Váš účet v George byl zablokován. Ověřte svou totožnost do 24 hodin na georqe-cs.net/overeni",
            "Česká pošta: zásilka čeká na doplatek 42 Kč, zaplaťte kartou na posta-zasilka-cz.com",
            "Dobrý den, tady bezpečnostní oddělení banky. Převeďte své úspory na bezpečný účet, nikomu o tom neříkejte.",
        )
    for (t in texts) assertTrue(model.isSuspicious(t), "nezachytil podvod (${model.score(t)}): $t")
  }

  @Test
  fun legitBelowThreshold() {
    val texts =
        listOf(
            "Ahoj, v kolik přijdeš na oběd?",
            "Na účet Vám přišla platba 28 300 Kč od zaměstnavatele. Zůstatek 31 420 Kč.",
            "Platba kartou 312 Kč v Billa Praha byla provedena.",
            "Váš ověřovací kód je 552 019. Kód nikomu nesdělujte.",
        )
    for (t in texts) assertTrue(!model.isSuspicious(t), "falešný poplach (${model.score(t)}): $t")
  }

  @Test
  fun scoreIsProbabilityAndEmptyIsSafe() {
    for (t in listOf("", "   ", "😀", "x")) {
      val s = model.score(t)
      assertTrue(s in 0.0..1.0 && s < model.threshold, "„$t“ → $s")
    }
  }

  @Test
  fun normalizationMatchesTrainingRules() {
    assertEquals("vas ucet: georqe-cs.net/0000", ScamTextModel.normalize("  VÁŠ   účet:\tgeorqe-cs.net/2026 "))
    assertEquals("ahoj jak se mas", ScamTextModel.normalize("Ahoj, jak se máš!"))
    assertEquals("kod? ano", ScamTextModel.normalize("KÓD? «ano»"))
    assertEquals(mapOf(" a" to 1, "a " to 1, " a " to 1), ScamTextModel.ngrams("a"))
  }

  @Test
  fun brokenJsonFailsParseButNotLoad() {
    val ex = runCatching { ScamTextModel.parse("{\"version\":1,\"features\":") }
    assertTrue(ex.isFailure)
    val tiny =
        ScamTextModel.parse(
            """{"version":1,"ngram":[2,4],"threshold":0.5,"bias":0.0,"features":{"ab":[1.0,2.0],"xé":[1,1]}}""")
    assertEquals(2, tiny.featureCount)
    assertEquals(0.5, tiny.score("zz"), 1e-12)
  }
}
