package cz.druheoci.qr

import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

/** Šedotónový obraz (jas 0–255) – výřezy pro QR děláme nad ním, ne nad Bitmapou (rychlé a testovatelné na JVM). */
class Luma(val width: Int, val height: Int, val px: ByteArray) {
  init {
    require(px.size >= width * height)
  }

  fun at(x: Int, y: Int): Int = px[min(max(y, 0), height - 1) * width + min(max(x, 0), width - 1)].toInt() and 0xFF
}

/**
 * Operace nad jasem pro víceúrovňové čtení QR (čistý Kotlin, bez Androidu).
 * Výstup pro ML Kit je NV21 (jas + neutrální chroma), viz [toNv21].
 */
object QrImageOps {
  /** ARGB pixely (Bitmap.getPixels) → jas (BT.601, celočíselně). */
  fun luma(argb: IntArray, width: Int, height: Int): Luma {
    val out = ByteArray(width * height)
    for (i in 0 until width * height) {
      val c = argb[i]
      val r = (c shr 16) and 0xFF
      val g = (c shr 8) and 0xFF
      val b = c and 0xFF
      out[i] = ((77 * r + 150 * g + 29 * b) shr 8).toByte()
    }
    return Luma(width, height, out)
  }

  /**
   * Výřez [c] převzorkovaný na sudé rozměry (NV21 je chce sudé). Zvětšení bilineárně, zmenšení
   * průměrem plochy. [sharpen] > 0 přidá po zvětšení doostření (unsharp mask 3×3) – zvětšený
   * rozmazaný QR má po něm ostřejší hrany modulů.
   */
  fun crop(src: Luma, c: QrCrop, sharpen: Float = c.sharpen): Luma {
    val ow = max(2, c.outWidth and 1.inv())
    val oh = max(2, c.outHeight and 1.inv())
    val sx = c.width.toDouble() / ow
    val sy = c.height.toDouble() / oh
    val out = ByteArray(ow * oh)
    if (sx <= 1.0 && sy <= 1.0) {
      for (y in 0 until oh) {
        val fy = c.top + (y + 0.5) * sy - 0.5
        val iy = floor(fy).toInt()
        val ay = fy - iy
        for (x in 0 until ow) {
          val fx = c.left + (x + 0.5) * sx - 0.5
          val ix = floor(fx).toInt()
          val ax = fx - ix
          val v =
              (src.at(ix, iy) * (1 - ax) + src.at(ix + 1, iy) * ax) * (1 - ay) +
                  (src.at(ix, iy + 1) * (1 - ax) + src.at(ix + 1, iy + 1) * ax) * ay
          out[y * ow + x] = (v + 0.5).toInt().coerceIn(0, 255).toByte()
        }
      }
    } else {
      // Zmenšení: průměr bloku zdrojových pixelů (bez aliasingu, který by rozbil moduly QR).
      for (y in 0 until oh) {
        val y0 = c.top + (y * sy).toInt()
        val y1 = max(y0 + 1, c.top + ((y + 1) * sy).toInt())
        for (x in 0 until ow) {
          val x0 = c.left + (x * sx).toInt()
          val x1 = max(x0 + 1, c.left + ((x + 1) * sx).toInt())
          var s = 0
          for (yy in y0 until y1) for (xx in x0 until x1) s += src.at(xx, yy)
          out[y * ow + x] = (s / ((y1 - y0) * (x1 - x0))).toByte()
        }
      }
    }
    val img = Luma(ow, oh, out)
    return if (sharpen > 0f && sx < 1.0) sharpen(img, sharpen) else img
  }

  /** Unsharp mask s jádrem 3×3: v + amount·(v − průměr okolí). */
  fun sharpen(src: Luma, amount: Float): Luma {
    val w = src.width
    val h = src.height
    val out = ByteArray(w * h)
    val a = (amount * 256).toInt()
    for (y in 0 until h) for (x in 0 until w) {
      val v = src.at(x, y)
      var s = 0
      for (dy in -1..1) for (dx in -1..1) s += src.at(x + dx, y + dy)
      val blur = s / 9
      out[y * w + x] = (v + ((v - blur) * a shr 8)).coerceIn(0, 255).toByte()
    }
    return Luma(w, h, out)
  }

  /** NV21 pro InputImage.fromByteArray: jas + polovina roviny neutrální chroma (128). Rozměry sudé. */
  fun toNv21(img: Luma): ByteArray {
    val n = img.width * img.height
    val out = ByteArray(n + n / 2)
    System.arraycopy(img.px, 0, out, 0, n)
    java.util.Arrays.fill(out, n, out.size, 128.toByte())
    return out
  }
}
