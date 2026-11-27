package cz.druheoci.core

import cz.druheoci.core.fake.FakeAuthorizer
import cz.druheoci.core.fake.FakeBank
import cz.druheoci.core.fake.FakePaymentHistory
import cz.druheoci.core.fake.FakePhotoSource
import cz.druheoci.core.fake.FakeReportedAccounts
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

class ReadAloudTest {
  private val today = LocalDate.of(2026, 11, 27)

  // ---------- čištění a zkrácení ----------

  @Test
  fun `spoji rozlamane radky do vety`() {
    val r = assertNotNull(ReadAloud.prepare("Prosíme, nevstupujte do\nprostoru za\npřepážkou."))
    assertEquals("Prosíme, nevstupujte do prostoru za přepážkou.", r.text)
    assertFalse(r.truncated)
  }

  @Test
  fun `rozdelene slovo pres radek`() {
    val r = assertNotNull(ReadAloud.prepare("Otevírací doba po-\nbočky je od osmi do pěti."))
    assertEquals("Otevírací doba pobočky je od osmi do pěti.", r.text)
  }

  @Test
  fun `zahodi sum a sloucí mezery`() {
    val r = assertNotNull(ReadAloud.prepare("|||  ### ~~\nVložte    kartu.\n*** 1234 5678 ***\n=/=\\\nZadejte PIN."))
    assertEquals("Vložte kartu. Zadejte PIN.", r.text)
  }

  @Test
  fun `kratke radky displeje jsou samostatne vety`() {
    val r = assertNotNull(ReadAloud.prepare("Vložte kartu\nZadejte PIN\nVyberte částku"))
    assertEquals("Vložte kartu. Zadejte PIN. Vyberte částku.", r.text)
  }

  @Test
  fun `nic citelneho vrati null`() {
    assertNull(ReadAloud.prepare(null))
    assertNull(ReadAloud.prepare(""))
    assertNull(ReadAloud.prepare("### 12 34 ###\n---"))
    assertNull(ReadAloud.prepare("EXIT\nOK"))
  }

  @Test
  fun `nejvys tri vety`() {
    val r = assertNotNull(ReadAloud.prepare("První věta tady. Druhá věta tady. Třetí věta tady. Čtvrtá věta tady."))
    assertEquals("První věta tady. Druhá věta tady. Třetí věta tady.", r.text)
    assertTrue(r.truncated)
  }

  @Test
  fun `nejvys 250 znaku`() {
    val long = "Tohle je hodně dlouhá věta o ničem, která se pořád táhne a táhne dál a dál, až to nikoho nebaví poslouchat. "
    val r = assertNotNull(ReadAloud.prepare(long.repeat(3)))
    assertTrue(r.text.length <= ReadAloud.MAX_CHARS, r.text)
    assertTrue(r.truncated)
    assertEquals(2, r.text.split(". ").size)
  }

  @Test
  fun `prilis dlouha prvni veta se usekne na slove`() {
    val r = assertNotNull(ReadAloud.prepare(("slovo ".repeat(80)).trim()))
    assertTrue(r.text.length <= ReadAloud.MAX_CHARS + 1, r.text)
    assertTrue(r.text.endsWith("slovo…"), r.text)
    assertTrue(r.truncated)
  }

  @Test
  fun `veta s pokracovanim`() {
    val p = Phrases(UserProfile()) { today }
    assertEquals("Je tam napsáno: Ahoj světe.", p.readAloud("Ahoj světe.", false))
    assertEquals("Je tam napsáno: Ahoj světe. Dál je toho víc, ukažte mi to blíž.", p.readAloud("Ahoj světe.", true))
  }

  // ---------- chytré ťuknutí ----------

  private class SilentVoice : VoiceIO {
    val spoken = mutableListOf<String>()

    override suspend fun tone(tone: Tone) {}

    override suspend fun speak(text: String, slow: Boolean) {
      spoken += text
    }

    override suspend fun listen(timeoutMs: Long) = Heard(VoiceIntent.TIMEOUT)

    override fun stop() {}
  }

  private class FixedText(private val text: String?) : TextReader {
    override suspend fun text(photo: Photo) = text
  }

  private fun flow(voice: VoiceIO, text: String?, bank: FakeBank) =
      PaymentFlow(
          photos = FakePhotoSource(),
          reader = object : PaymentQrReader {
            override suspend fun read(photo: Photo) = QrResult.NoQr
          },
          guardian = Guardian(FakePaymentHistory(today), FakeReportedAccounts(), { today }),
          voice = voice,
          authorizer = FakeAuthorizer(true),
          bank = bank,
          phrases = Phrases(UserProfile()) { today },
          textReader = FixedText(text),
      )

  @Test
  fun `displej bankomatu precte nahlas a nic neplati`() = runTest {
    val v = SilentVoice()
    val bank = FakeBank(delayMs = 0)
    val f = flow(v, "Vložte kartu.\nZadejte PIN.\nVyberte částku.", bank)
    f.smart()
    val s = assertIs<FlowState.Spoken>(f.state.value)
    assertEquals("Přečteno", s.title)
    assertEquals("Je tam napsáno: Vložte kartu. Zadejte PIN. Vyberte částku.", s.text)
    assertTrue(v.spoken.any { it == s.text }, v.spoken.toString())
    assertTrue(bank.payments.isEmpty())
  }

  @Test
  fun `odkaz se necte - zustava nic podezreleho`() = runTest {
    val v = SilentVoice()
    val f = flow(v, "Váš balík čeká na vyzvednutí. Podrobnosti najdete na www.example.cz", FakeBank(delayMs = 0))
    f.smart()
    val s = assertIs<FlowState.Spoken>(f.state.value)
    assertEquals("Zpráva bez varování", s.title)
  }
}
