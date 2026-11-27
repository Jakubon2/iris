package cz.druheoci.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class VoiceTextTest {
  @Test
  fun `normalizace slouci mezery a orizne`() {
    assertEquals("Zaplaceno. Najdete to v Georgi.", VoiceText.normalize("  Zaplaceno.  Najdete  to\nv Georgi. "))
  }

  @Test
  fun `klic je sha1 normalizovaneho textu`() {
    // sha1("Ptejte se.") – stejný výsledek dává Python: hashlib.sha1("Ptejte se.".encode()).hexdigest()
    assertEquals(VoiceText.key("Ptejte se."), VoiceText.key("  Ptejte   se. "))
    assertEquals(40, VoiceText.key("Ptejte se.").length)
    assertEquals("a9993e364706816aba3e25717850c26c9cd0d89d", VoiceText.key("abc"))
  }

  @Test
  fun `deleni na vety`() {
    assertEquals(
        listOf("Pozor.", "Tomuto účtu obvykle platíte kolem tisíc korun.", "Opravdu zaplatit?"),
        VoiceText.sentences("Pozor. Tomuto účtu obvykle platíte kolem tisíc korun. Opravdu zaplatit?"))
    // datum se nedělí
    assertEquals(listOf("Splatnost 10. 12.", "Zaplatit?"), VoiceText.sentences("Splatnost 10. 12. Zaplatit?"))
    assertEquals(listOf("Ptejte se."), VoiceText.sentences("Ptejte se."))
    assertTrue(VoiceText.sentences("   ").isEmpty())
  }

  @Test
  fun `index hleda podle normalizovaneho textu`() {
    val idx = VoiceIndex(mapOf("Zaplaceno.  Najdete to v Georgi." to "abc.mp3"))
    assertEquals("abc.mp3", idx.fileFor(" Zaplaceno. Najdete to v Georgi."))
    assertNull(idx.fileFor("Platba zrušena."))
    assertNull(VoiceIndex.EMPTY.fileFor("Zaplaceno."))
  }

  @Test
  fun `hlas do cloudu jen s demo uctem, zapnutym nastavenim a klicem`() {
    assertTrue(CloudVoicePolicy.allowed(settingOn = true, accountIsDemo = true, apiKey = "k", voiceId = "v"))
    assertFalse(CloudVoicePolicy.allowed(settingOn = true, accountIsDemo = false, apiKey = "k", voiceId = "v"))
    assertFalse(CloudVoicePolicy.allowed(settingOn = false, accountIsDemo = true, apiKey = "k", voiceId = "v"))
    assertFalse(CloudVoicePolicy.allowed(settingOn = true, accountIsDemo = true, apiKey = "", voiceId = "v"))
    assertFalse(CloudVoicePolicy.allowed(settingOn = true, accountIsDemo = true, apiKey = "k", voiceId = " "))
  }
}
