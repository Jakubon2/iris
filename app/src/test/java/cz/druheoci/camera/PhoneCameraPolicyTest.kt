package cz.druheoci.camera

import cz.druheoci.camera.PhoneCameraPolicy.Unavailable
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneCameraPolicyTest {
  @Test
  fun `kamera jde jen s opravnenim a aplikaci na obrazovce`() {
    assertNull(PhoneCameraPolicy.unavailable(permissionGranted = true, inForeground = true))
    assertEquals(Unavailable.NOT_FOREGROUND, PhoneCameraPolicy.unavailable(permissionGranted = true, inForeground = false))
    assertEquals(Unavailable.NO_PERMISSION, PhoneCameraPolicy.unavailable(permissionGranted = false, inForeground = true))
    // Bez oprávnění nepomůže ani otevřená aplikace – oprávnění má přednost.
    assertEquals(Unavailable.NO_PERMISSION, PhoneCameraPolicy.unavailable(permissionGranted = false, inForeground = false))
  }

  @Test
  fun `kazdy duvod ma ceskou vetu a nikdy nerika ze fotku porizuji bryle`() {
    Unavailable.entries.forEach { r ->
      val s = PhoneCameraPolicy.sentence(r)
      assertTrue(s, s.isNotBlank() && s.endsWith("."))
      assertTrue(s, "Kamer" in s)
      assertTrue(s, "Brýle" !in s)
    }
    assertTrue("otevřete Iris" in PhoneCameraPolicy.sentence(Unavailable.NOT_FOREGROUND))
  }

  @Test
  fun `fotka po zaostreni se vejde do zalohy za bryle`() {
    // PaymentFlow dává záloze po 6,5 s brýlí aspoň 3,5 s (10 s celkem): start kamery + zaostření + fotka.
    assertTrue(PhoneCameraPolicy.FOCUS_MS in 800L..1_500L)
    assertTrue(PhoneCameraPolicy.NO_ANALYSIS_WARMUP_MS + PhoneCameraPolicy.FOCUS_MS < 3_000L)
  }
}
