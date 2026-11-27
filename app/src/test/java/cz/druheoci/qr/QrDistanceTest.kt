package cz.druheoci.qr

import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.EncodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.ReaderException
import com.google.zxing.common.BitMatrix
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import cz.druheoci.core.fake.DemoData
import java.io.File
import java.time.LocalDate
import kotlin.math.floor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Čitelnost platebního QR „z dálky“: QR ze vzorového obrázku zmenšíme na N px ve snímku 504×896
 * (jako stream brýlí VideoQuality.MEDIUM), přidáme rozmazání a šum (komprese videa) a čteme
 *  - jen celý snímek (stav před změnou),
 *  - celý snímek + výřezy z [QrCrops.plan] (stav po změně).
 *
 * ML Kit na JVM neběží (nativní knihovna jen pro ARM), proto jako náhradu detektoru používáme ZXing.
 * Obraz je čistě v Kotlinu (šedotón), protože unit testy Androidu nemají java.awt.
 * Absolutní čísla se od ML Kitu liší, poměr před/po je ale orientační. Na telefonu změřit znovu.
 */
class QrDistanceTest {
  private val frameW = 504
  private val frameH = 896

  @Test
  fun planForStreamFrameIsInsideImageAndBounded() {
    val plan = QrCrops.plan(frameW, frameH)
    assertTrue(plan.isNotEmpty())
    assertTrue("plán má být krátký kvůli rozpočtu ~600 ms", plan.size <= 13)
    plan.forEach { c ->
      assertTrue(c.label, c.left >= 0 && c.top >= 0 && c.left + c.width <= frameW && c.top + c.height <= frameH)
      assertTrue(c.label, c.outWidth <= QrCrops.MAX_SIDE && c.outHeight <= QrCrops.MAX_SIDE)
      assertTrue(c.label, c.scale in 0.1f..QrCrops.MAX_UPSCALE)
    }
    // První je zvětšený střed (uživatel se dívá na kód).
    assertEquals("střed 1/2", plan.first().label)
    assertTrue(plan.first().scale > 2f)
  }

  @Test
  fun planForFullPhotoKeepsNativeCropsWithinLimits() {
    val plan = QrCrops.plan(3024, 4032)
    assertEquals("střed 1/2", plan.first().label)
    plan.forEach { c ->
      assertTrue(c.label, c.left >= 0 && c.top >= 0 && c.left + c.width <= 3024 && c.top + c.height <= 4032)
      assertTrue(c.label, maxOf(c.outWidth, c.outHeight) <= QrCrops.MAX_SIDE)
    }
    assertTrue(plan.size <= 11)
  }

  @Test
  fun tinyImagesHaveNoPlan() {
    assertTrue(QrCrops.plan(10, 10).isEmpty())
  }

  /** Výsledek jednoho měření: nejmenší čitelná strana QR (px) uprostřed a mimo střed. */
  private data class Result(val minCenter: Int, val minOff: Int, val rows: List<String>)

  private val sizes = listOf(140, 130, 120, 110, 100, 95, 90, 85, 80, 75, 70, 65, 60, 55, 50, 45, 40, 35, 30)

  /**
   * Hranice čitelnosti = nejmenší strana QR, od které nahoru se přečtou VŠECHNY velikosti
   * (jednotlivé menší „náhodné“ úspěchy se nepočítají). [sharpen] null = podle plánu.
   */
  private fun measure(useCrops: Boolean, sharpen: Float?, payload: String): Result {
    val matrix = qrMatrix(payload)
    val rows = mutableListOf<String>()
    var minC = Int.MAX_VALUE
    var minO = Int.MAX_VALUE
    var brokenC = false
    var brokenO = false
    for (size in sizes) {
      for ((name, cx, cy) in listOf(Triple("střed", 0.5, 0.5), Triple("mimo střed", 0.3, 0.64))) {
        val frame = degrade(frameWith(matrix, size, cx, cy))
        var hit: String? = if (decode(frame) != null) "celek" else null
        var tried = 0
        val t0 = System.nanoTime()
        if (hit == null && useCrops) {
          for (c in QrCrops.plan(frame.width, frame.height)) {
            tried++
            if (decode(QrImageOps.crop(frame, c, sharpen ?: c.sharpen)) != null) {
              hit = c.label
              break
            }
          }
        }
        val ms = (System.nanoTime() - t0) / 1_000_000
        if (name == "střed") {
          if (hit == null) brokenC = true else if (!brokenC) minC = size
        } else {
          if (hit == null) brokenO = true else if (!brokenO) minO = size
        }
        rows += "QR ${size}px $name: ${hit ?: "ne"} ($tried výřezů, $ms ms JVM/ZXing)"
      }
    }
    return Result(minC, minO, rows)
  }

  @Test
  fun smallerQrDecodesWithCrops() {
    val out = StringBuilder()
    var gained = false
    for (scenario in listOf(DemoData.Scenario.PARKING_SCAM, DemoData.Scenario.O2)) {
      val payload = DemoData.payload(scenario, LocalDate.of(2026, 11, 25))
      val modules = qrMatrix(payload).width - 8
      val before = measure(useCrops = false, sharpen = 0f, payload = payload)
      val after = measure(useCrops = true, sharpen = null, payload = payload)
      out.append("== $scenario: SPAYD ${payload.length} znaků, QR $modules modulů (+ okraj 4) ve snímku 504×896\n")
      for (sh in listOf(0f, 0.6f, 1.0f, 1.4f)) {
        val r = measure(useCrops = true, sharpen = sh, payload = payload)
        out.append("   (jen doostření $sh u všech výřezů: střed ${r.minCenter} px, mimo střed ${r.minOff} px)\n")
      }
      out.append("   PŘED (jen celek): střed ${before.minCenter} px, mimo střed ${before.minOff} px\n")
      out.append("   PO (celek + výřezy): střed ${after.minCenter} px, mimo střed ${after.minOff} px\n")
      after.rows.forEach { out.append("     ").append(it).append('\n') }
      assertTrue("výřezy musí číst aspoň to, co celek", after.minCenter <= before.minCenter)
      if (after.minCenter < before.minCenter) gained = true
    }
    println(out)
    File("build/qr-distance-report.txt").apply { parentFile.mkdirs() }.writeText(out.toString())
    assertTrue("výřezy mají přečíst menší QR než celý snímek:\n$out", gained)
  }

  // ---------- pomocné (šedotónový obraz v Kotlinu) ----------

  /** Zapisovatelný šedotónový obraz pro sestavení snímku (pak se zabalí do [Luma]). */
  private class Canvas(val w: Int, val h: Int) {
    val px = IntArray(w * h)
    operator fun get(x: Int, y: Int) = px[y.coerceIn(0, h - 1) * w + x.coerceIn(0, w - 1)]
    operator fun set(x: Int, y: Int, v: Int) { px[y * w + x] = v.coerceIn(0, 255) }
  }

  private fun qrMatrix(payload: String): BitMatrix =
      QRCodeWriter().encode(
          payload, BarcodeFormat.QR_CODE, 0, 0,
          mapOf(EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M, EncodeHintType.MARGIN to 4,
              EncodeHintType.CHARACTER_SET to "UTF-8"))

  /**
   * Snímek 504×896: šedé „pozadí“ v blocích, světlá cedulka a QR o straně [size] px (včetně okraje).
   * Každý pixel QR = průměr plochy modulů (supersampling 4×4) – jako optika z dálky.
   */
  private fun frameWith(m: BitMatrix, size: Int, cx: Double, cy: Double): Canvas {
    val f = Canvas(frameW, frameH)
    val rnd = java.util.Random(42)
    for (by in 0 until frameH step 8) for (bx in 0 until frameW step 8) {
      val v = 90 + rnd.nextInt(80)
      for (y in by until minOf(by + 8, frameH)) for (x in bx until minOf(bx + 8, frameW)) f[x, y] = v
    }
    val paper = (size * 1.3).toInt()
    val px0 = (frameW * cx - paper / 2).toInt()
    val py0 = (frameH * cy - paper / 2).toInt()
    for (y in py0 until py0 + paper) for (x in px0 until px0 + paper) f[x, y] = 232
    val x0 = (frameW * cx - size / 2).toInt()
    val y0 = (frameH * cy - size / 2).toInt()
    val n = m.width
    val ss = 4
    for (y in 0 until size) for (x in 0 until size) {
      var dark = 0
      for (sy in 0 until ss) for (sx in 0 until ss) {
        val mx = floor((x + (sx + 0.5) / ss) * n / size).toInt().coerceIn(0, n - 1)
        val my = floor((y + (sy + 0.5) / ss) * n / size).toInt().coerceIn(0, n - 1)
        if (m[mx, my]) dark++
      }
      // Černá na papíře není 0 a bílá není 255 (osvětlení automatu).
      f[x0 + x, y0 + y] = 232 - (dark * (232 - 40)) / (ss * ss)
    }
    return f
  }

  /** Komprese videa / rozostření: rozmazání 3×3 a šum ±8 (deterministický). */
  private fun degrade(src: Canvas): Luma {
    val out = ByteArray(src.w * src.h)
    val rnd = java.util.Random(7)
    for (y in 0 until src.h) for (x in 0 until src.w) {
      var s = 0
      for (dy in -1..1) for (dx in -1..1) {
        s += src[x + dx, y + dy] * (if (dx == 0 && dy == 0) 4 else if (dx == 0 || dy == 0) 2 else 1)
      }
      out[y * src.w + x] = (s / 16 + rnd.nextInt(17) - 8).coerceIn(0, 255).toByte()
    }
    return Luma(src.w, src.h, out)
  }

  private fun decode(img: Luma): String? {
    val source = PlanarYUVLuminanceSource(img.px, img.width, img.height, 0, 0, img.width, img.height, false)
    val hints = mapOf(DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE), DecodeHintType.TRY_HARDER to true)
    return try {
      MultiFormatReader().decode(BinaryBitmap(HybridBinarizer(source)), hints).text.takeIf { it.startsWith("SPD*") }
    } catch (e: ReaderException) {
      null
    }
  }
}
