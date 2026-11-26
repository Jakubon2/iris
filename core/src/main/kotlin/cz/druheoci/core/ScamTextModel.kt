package cz.druheoci.core

import java.text.Normalizer
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.sqrt

/**
 * ML skóre podvodného textu (SMS, dopis z OCR) – kontrakt v2, [ScamTextScorer].
 *
 * Znakové n-gramy 2–4 v rámci slov, sublineární TF × IDF, L2 normalizace, logistická regrese.
 * Váhy trénuje `tools/ml/train.py` na syntetické sadě (viz `tools/ml/README.md`) a exportuje do
 * `core/src/main/resources/scam_model.json`. Normalizace a rysy tady musí přesně odpovídat Pythonu –
 * hlídá to ScamTextModelTest proti `tools/ml/parity.tsv`.
 *
 * Skóre je jen jeden ze signálů pro LinkGuard ([ScamReason.ML_SCORE]); samo nikdy neříká „bezpečné“.
 */
class ScamTextModel(
    /** Rozhodovací práh: skóre ≥ threshold = podezřelé. Zvolený při tréninku (5-fold CV). */
    val threshold: Double,
    private val bias: Double,
    /** n-gram → [idf, váha]. */
    private val features: Map<String, DoubleArray>,
    private val minN: Int = 2,
    private val maxN: Int = 4,
) : ScamTextScorer {

  val featureCount: Int get() = features.size

  override fun score(text: String): Double {
    val counts = ngrams(normalize(text), minN, maxN)
    var sumSq = 0.0
    var dot = 0.0
    // Stejné pořadí sčítání jako v Pythonu (pořadí prvního výskytu n-gramu).
    for ((gram, count) in counts) {
      val f = features[gram] ?: continue
      val v = (1.0 + ln(count.toDouble())) * f[0]
      sumSq += v * v
      dot += v * f[1]
    }
    val norm = sqrt(sumSq)
    var z = bias
    if (norm > 0.0) z += dot / norm
    return sigmoid(z)
  }

  fun isSuspicious(text: String): Boolean = score(text) >= threshold

  companion object {
    const val RESOURCE = "/scam_model.json"
    private const val ALLOWED = ".:/@-_?=&%+"

    /**
     * NFD, bez diakritiky (Mn), ASCII malá písmena, číslice → '0', povolená interpunkce zůstává,
     * vše ostatní → mezera, sloučené mezery. Zrcadlo `normalize()` v train.py.
     */
    fun normalize(text: String): String {
      val nfd = Normalizer.normalize(text, Normalizer.Form.NFD)
      val sb = StringBuilder(nfd.length)
      for (c in nfd) {
        if (Character.getType(c) == Character.NON_SPACING_MARK.toInt()) continue
        when {
          c in 'A'..'Z' -> sb.append(c + 32)
          c in 'a'..'z' -> sb.append(c)
          c in '0'..'9' -> sb.append('0')
          ALLOWED.indexOf(c) >= 0 -> sb.append(c)
          else -> sb.append(' ')
        }
      }
      return sb.split(' ').filter { it.isNotEmpty() }.joinToString(" ")
    }

    /** Znakové n-gramy v rámci slov, slovo obalené mezerami. Zachovává pořadí prvního výskytu. */
    fun ngrams(norm: String, minN: Int = 2, maxN: Int = 4): Map<String, Int> {
      val counts = LinkedHashMap<String, Int>()
      if (norm.isEmpty()) return counts
      for (word in norm.split(' ')) {
        val p = " $word "
        for (n in minN..maxN) {
          for (i in 0..p.length - n) {
            val g = p.substring(i, i + n)
            counts[g] = (counts[g] ?: 0) + 1
          }
        }
      }
      return counts
    }

    private fun sigmoid(z: Double): Double =
        if (z >= 0) 1.0 / (1.0 + exp(-z))
        else {
          val e = exp(z)
          e / (1.0 + e)
        }

    /** Model z JSONu (formát z train.py). Vyhodí výjimku při chybném formátu. */
    fun parse(json: String): ScamTextModel {
      @Suppress("UNCHECKED_CAST")
      val root = MiniJson(json).parse() as Map<String, Any?>
      require((root["version"] as Number).toInt() == 1) { "neznámá verze modelu" }
      val ngram = root["ngram"] as List<*>
      @Suppress("UNCHECKED_CAST")
      val raw = root["features"] as Map<String, Any?>
      val features = HashMap<String, DoubleArray>(raw.size * 2)
      for ((gram, v) in raw) {
        val pair = v as List<*>
        features[gram] = doubleArrayOf((pair[0] as Number).toDouble(), (pair[1] as Number).toDouble())
      }
      return ScamTextModel(
          threshold = (root["threshold"] as Number).toDouble(),
          bias = (root["bias"] as Number).toDouble(),
          features = features,
          minN = (ngram[0] as Number).toInt(),
          maxN = (ngram[1] as Number).toInt(),
      )
    }

    /** Model z classpath, null když chybí nebo je poškozený. Nikdy nevyhodí výjimku. */
    fun load(): ScamTextModel? =
        try {
          ScamTextModel::class.java.getResourceAsStream(RESOURCE)?.use { input ->
            parse(input.readBytes().toString(Charsets.UTF_8))
          }
        } catch (e: Exception) {
          null
        }

    private val default: ScamTextScorer by lazy { load() ?: ScamTextScorer.NONE }

    /** Výchozí skórovač: model z resources, nebo [ScamTextScorer.NONE], když model není. Načte se jednou. */
    fun loadDefault(): ScamTextScorer = default
  }
}

/** Minimální JSON parser jen pro scam_model.json (objekty, pole, řetězce, čísla, true/false/null). */
private class MiniJson(private val s: String) {
  private var i = 0

  fun parse(): Any? {
    val v = value()
    ws()
    require(i == s.length) { "nečekaný znak na pozici $i" }
    return v
  }

  private fun ws() {
    while (i < s.length && s[i].isWhitespace()) i++
  }

  private fun value(): Any? {
    ws()
    require(i < s.length) { "neočekávaný konec" }
    return when (val c = s[i]) {
      '{' -> obj()
      '[' -> arr()
      '"' -> str()
      't' -> lit("true", true)
      'f' -> lit("false", false)
      'n' -> lit("null", null)
      else -> if (c == '-' || c.isDigit()) num() else throw IllegalArgumentException("znak '$c' na $i")
    }
  }

  private fun lit(word: String, v: Any?): Any? {
    require(s.startsWith(word, i)) { "očekáváno $word na $i" }
    i += word.length
    return v
  }

  private fun obj(): Map<String, Any?> {
    val m = LinkedHashMap<String, Any?>()
    i++ // {
    ws()
    if (s[i] == '}') return m.also { i++ }
    while (true) {
      ws()
      val k = str()
      ws()
      require(s[i] == ':') { "očekávána ':' na $i" }
      i++
      m[k] = value()
      ws()
      when (s[i++]) {
        ',' -> continue
        '}' -> return m
        else -> throw IllegalArgumentException("očekávána ',' nebo '}' na ${i - 1}")
      }
    }
  }

  private fun arr(): List<Any?> {
    val l = ArrayList<Any?>()
    i++ // [
    ws()
    if (s[i] == ']') return l.also { i++ }
    while (true) {
      l.add(value())
      ws()
      when (s[i++]) {
        ',' -> continue
        ']' -> return l
        else -> throw IllegalArgumentException("očekávána ',' nebo ']' na ${i - 1}")
      }
    }
  }

  private fun str(): String {
    require(s[i] == '"') { "očekáván řetězec na $i" }
    i++
    val sb = StringBuilder()
    while (true) {
      val c = s[i++]
      when (c) {
        '"' -> return sb.toString()
        '\\' -> {
          when (val e = s[i++]) {
            '"' -> sb.append('"')
            '\\' -> sb.append('\\')
            '/' -> sb.append('/')
            'b' -> sb.append('\b')
            'f' -> sb.append('\u000C')
            'n' -> sb.append('\n')
            'r' -> sb.append('\r')
            't' -> sb.append('\t')
            'u' -> {
              sb.append(s.substring(i, i + 4).toInt(16).toChar())
              i += 4
            }
            else -> throw IllegalArgumentException("escape \\$e na $i")
          }
        }
        else -> sb.append(c)
      }
    }
  }

  private fun num(): Double {
    val start = i
    while (i < s.length && (s[i].isDigit() || s[i] in "+-.eE")) i++
    return s.substring(start, i).toDouble()
  }
}
