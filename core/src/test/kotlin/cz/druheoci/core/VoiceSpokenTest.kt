package cz.druheoci.core

import kotlin.test.Test
import kotlin.test.assertEquals

class VoiceSpokenTest {
  @Test fun `George se cte anglicky a klic zustava z puvodniho textu`() {
    assertEquals("Potvrďte prosím platbu v Džordži.", VoiceText.spoken("Potvrďte prosím platbu v Georgi."))
    assertEquals("Aplikace Džordž.", VoiceText.spoken("Aplikace George."))
    assertEquals("Zaplatím Džordžem.", VoiceText.spoken("Zaplatím Georgem."))
    assertEquals("Georgina".let { VoiceText.spoken("Ahoj") }, "Ahoj")
    assertEquals(VoiceText.key("v Georgi"), VoiceText.key("v  Georgi"))
  }
}
