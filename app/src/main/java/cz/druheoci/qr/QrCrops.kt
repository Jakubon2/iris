package cz.druheoci.qr

import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Výřez fotky pro další pokus o čtení QR. [scale] > 1 = zvětšit (bilineárně), < 1 = zmenšit.
 * Souřadnice v pixelech nerotované bitmapy.
 */
data class QrCrop(
    val left: Int,
    val top: Int,
    val width: Int,
    val height: Int,
    val scale: Float,
    val label: String,
    /** Doostření po zvětšení (unsharp mask, viz [QrImageOps.sharpen]); 0 = bez. */
    val sharpen: Float = 0f,
) {
  val outWidth: Int get() = max(1, (width * scale).roundToInt())
  val outHeight: Int get() = max(1, (height * scale).roundToInt())
}

/**
 * Plán víceúrovňového čtení QR (čistý Kotlin, testovaný na JVM).
 *
 * Proč: snímek ze streamu brýlí má 504×896. QR 9 cm je čitelný jen zblízka – z dálky má modul QR
 * kolem 1–1,5 px a detektor ho v celém snímku nenajde. Zvětšený výřez středu (uživatel se na kód dívá)
 * dá detektoru víc pixelů na modul i větší podíl QR v obraze. U velkých fotek (Photo LARGE/FULL) bereme
 * výřezy v nativním rozlišení (posuvná mřížka) – ML Kit by celý velký snímek jinak sám zmenšil.
 *
 * Pořadí = priorita; čtení končí u prvního platebního QR (SPD*) nebo po vyčerpání časového rozpočtu.
 * Celý snímek v původní velikosti (první pokus) do plánu nepatří – ten dělá čtečka vždy.
 */
object QrCrops {
  /** Nad tímto delším rozměrem bereme fotku jako „velkou“ (Photo LARGE/FULL). */
  const val LARGE_IMAGE_SIDE = 1_500
  /** Cílový delší rozměr výřezu po zvětšení – víc už detektor nezrychlí ani nezlepší. */
  const val TARGET_SIDE = 1_400
  /** Výřez větší než tohle zmenšíme (ML Kit by stejně zmenšoval, jen pomaleji). */
  const val MAX_SIDE = 1_800
  const val MAX_UPSCALE = 4f
  /** Síla doostření zvětšených výřezů (JVM měření se ZXingem: 0,6–1,2 posune hranici o 5–25 px). */
  const val SHARPEN = 1.0f

  fun plan(width: Int, height: Int): List<QrCrop> {
    if (width < 16 || height < 16) return emptyList()
    return if (max(width, height) >= LARGE_IMAGE_SIDE) planLarge(width, height) else planSmall(width, height)
  }

  /** Malý snímek (stream 504×896, 720×1280): zvětšené výřezy středu, pak mřížka. */
  private fun planSmall(w: Int, h: Int): List<QrCrop> =
      buildList {
        // Střed dvakrát: bez doostření a s ním (podle měření pomáhá každé v jiném případě).
        val half = center(w, h, 0.5f, "střed 1/2")
        add(half)
        add(half.copy(sharpen = SHARPEN, label = "střed 1/2 ostřený"))
        val third = center(w, h, 1f / 3f, "střed 1/3")
        add(third)
        add(third.copy(sharpen = SHARPEN, label = "střed 1/3 ostřený"))
        add(center(w, h, 0.7f, "střed 0,7"))
        // Mřížka 2×3 překrývajících se výřezů o polovině rozměru (QR mimo střed pohledu).
        addAll(grid(w, h, frac = 0.5f, cols = 2, rows = 3, label = "mřížka 1/2"))
        // Celý snímek zvětšený – poslední záchrana (QR přes velkou část snímku, ale rozmazaný).
        add(QrCrop(0, 0, w, h, scaleFor(w, h), "celek zvětšený"))
      }

  /**
   * Velká fotka (Photo LARGE/FULL, fotka telefonem): celek už přečetla čtečka, tady jen výřezy
   * v nativním rozlišení (zmenšené nanejvýš na [MAX_SIDE]) – střed a mřížka 3×3 s 50% překryvem.
   */
  private fun planLarge(w: Int, h: Int): List<QrCrop> =
      buildList {
        add(center(w, h, 0.5f, "střed 1/2"))
        add(center(w, h, 0.25f, "střed 1/4"))
        addAll(grid(w, h, frac = 0.5f, cols = 3, rows = 3, label = "mřížka 1/2"))
      }

  private fun center(w: Int, h: Int, frac: Float, label: String): QrCrop {
    val cw = (w * frac).roundToInt().coerceIn(1, w)
    val ch = (h * frac).roundToInt().coerceIn(1, h)
    return QrCrop((w - cw) / 2, (h - ch) / 2, cw, ch, scaleFor(cw, ch), label)
  }

  /** Mřížka výřezů [frac]×rozměr rozprostřená rovnoměrně od okraje k okraji (překryv podle cols/rows). */
  private fun grid(w: Int, h: Int, frac: Float, cols: Int, rows: Int, label: String): List<QrCrop> {
    val cw = (w * frac).roundToInt().coerceIn(1, w)
    val ch = (h * frac).roundToInt().coerceIn(1, h)
    val out = ArrayList<QrCrop>(cols * rows)
    // Střed řádku/sloupce napřed – QR bývá spíš uprostřed než v rohu.
    for (r in order(rows)) for (c in order(cols)) {
      val x = if (cols == 1) (w - cw) / 2 else ((w - cw) * c) / (cols - 1)
      val y = if (rows == 1) (h - ch) / 2 else ((h - ch) * r) / (rows - 1)
      out += QrCrop(x, y, cw, ch, scaleFor(cw, ch), "$label [$c,$r]")
    }
    return out
  }

  /** Indexy 0 until n seřazené od středu ke krajům. */
  private fun order(n: Int): List<Int> {
    val mid = (n - 1) / 2f
    return (0 until n).sortedBy { kotlin.math.abs(it - mid) }
  }

  /** Zvětšení výřezu na ~[TARGET_SIDE] (max [MAX_UPSCALE]×), velký výřez naopak zmenšit na [MAX_SIDE]. */
  fun scaleFor(cw: Int, ch: Int): Float {
    val side = max(cw, ch).toFloat()
    return when {
      side > MAX_SIDE -> MAX_SIDE / side
      side >= TARGET_SIDE -> 1f
      else -> (TARGET_SIDE / side).coerceAtMost(MAX_UPSCALE)
    }
  }
}
