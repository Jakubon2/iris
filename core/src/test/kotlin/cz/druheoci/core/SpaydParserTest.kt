package cz.druheoci.core

import cz.druheoci.core.fake.DemoData
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SpaydParserTest {
  private val iban = DemoData.O2_IBAN

  private fun found(raw: String) = assertIs<QrResult.Found>(SpaydParser.parse(raw)).request

  @Test
  fun `demo IBANy jsou validni`() {
    listOf(DemoData.O2_IBAN, DemoData.PARKING_SCAM_IBAN, DemoData.HANDYMAN_IBAN, DemoData.ENERGY_IBAN).forEach {
      assertTrue(Iban.isValid(it), it)
      assertEquals(24, it.length)
    }
  }

  @Test
  fun `znamy validni IBAN z dokumentace CNB`() {
    assertTrue(Iban.isValid("CZ65 0800 0000 1920 0014 5399"))
    assertTrue(!Iban.isValid("CZ65 0800 0000 1920 0014 5398"))
  }

  @Test
  fun `uplna platba`() {
    val r = found("SPD*1.0*ACC:$iban+GIBACZPX*AM:1249.00*CC:CZK*RN:O2*MSG:Vyuctovani*X-VS:2611*X-KS:0308*X-SS:7*DT:20261130")
    assertEquals(iban, r.iban)
    assertEquals("GIBACZPX", r.bic)
    assertEquals(124_900L, r.amountMinor)
    assertEquals("CZK", r.currency)
    assertEquals("O2", r.recipientName)
    assertEquals("Vyuctovani", r.message)
    assertEquals("2611", r.variableSymbol)
    assertEquals("0308", r.constantSymbol)
    assertEquals("7", r.specificSymbol)
    assertEquals(LocalDate.of(2026, 11, 30), r.dueDate)
  }

  @Test
  fun `poradi poli je libovolne a neznama pole se ignoruji`() {
    val r = found("SPD*1.0*X-FOO:bar*AM:80*ACC:$iban*CRC32:1234ABCD*")
    assertEquals(8_000L, r.amountMinor)
    assertEquals("CZK", r.currency)
  }

  @Test
  fun `castka bez Double`() {
    assertEquals(45_050L, found("SPD*1.0*ACC:$iban*AM:450.5").amountMinor)
    assertEquals(1L, found("SPD*1.0*ACC:$iban*AM:0.01").amountMinor)
    assertEquals(999_999_999L, found("SPD*1.0*ACC:$iban*AM:9999999.99").amountMinor)
  }

  @Test
  fun `chybejici castka je null`() {
    assertNull(found("SPD*1.0*ACC:$iban").amountMinor)
  }

  @Test
  fun `procentove kodovani vcetne hvezdicky a UTF-8`() {
    val r = found("SPD*1.0*ACC:$iban*MSG:A%2AB*RN:Kav%C3%A1rna")
    assertEquals("A*B", r.message)
    assertEquals("Kavárna", r.recipientName)
  }

  @Test
  fun `diakritika primo v QR`() {
    assertEquals("Parkování Praha", found("SPD*1.0*ACC:$iban*RN:Parkování Praha").recipientName)
  }

  @Test
  fun `IBAN s mezerami a malymi pismeny`() {
    val spaced = iban.lowercase().chunked(4).joinToString(" ")
    assertEquals(iban, found("SPD*1.0*ACC:$spaced").iban)
  }

  @Test
  fun `ne-SPAYD QR`() {
    assertIs<QrResult.NotPayment>(SpaydParser.parse("https://example.com"))
    assertIs<QrResult.NotPayment>(SpaydParser.parse(""))
  }

  @Test
  fun `chybne vstupy`() {
    val bad =
        listOf(
            "SPD*ACC:$iban" to "verze",
            "SPD*1.0*AM:100" to "účet",
            "SPD*1.0*ACC:CZ0000000000000000000000" to "IBAN",
            "SPD*1.0*ACC:$iban*AM:12,50" to "částka",
            "SPD*1.0*ACC:$iban*AM:1.234" to "částka",
            "SPD*1.0*ACC:$iban*AM:-5" to "částka",
            "SPD*1.0*ACC:$iban*X-VS:12AB" to "symbol",
            "SPD*1.0*ACC:$iban*X-VS:12345678901" to "symbol",
            "SPD*1.0*ACC:$iban*DT:20261340" to "datum",
            "SPD*1.0*ACC:$iban*MSG:%ZZ" to "kódování",
            "SPD*1.0*ACC:$iban*nesmysl" to "pole",
            "SPD*1.0*ACC:$iban*CC:KORUNY" to "měna",
        )
    for ((raw, why) in bad) assertIs<QrResult.Invalid>(SpaydParser.parse(raw), "$why: $raw")
  }

  @Test
  fun `build a parse jsou inverzni pro vsechny demo scenare`() {
    val today = LocalDate.of(2026, 11, 25)
    for (s in DemoData.Scenario.entries) {
      val req = DemoData.request(s, today)
      assertEquals(req, found(req.rawPayload), s.name)
    }
  }
}
