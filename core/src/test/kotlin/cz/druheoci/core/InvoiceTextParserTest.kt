package cz.druheoci.core

import cz.druheoci.core.fake.DemoData
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class InvoiceTextParserTest {
  /** Text strany 3 z print/rekvizity.html, jak ho rozseká OCR (řádky). */
  private val handyman =
      """
      DEMO – FIKTIVNÍ DOKLAD, HACKATHON
      Faktura – daňový doklad č. 2026-1125
      Datum vystavení 25. 11. 2026 · Datum splatnosti 9. 12. 2026
      Dodavatel
      Instalatér Novák (fiktivní)
      Dlouhá 5
      130 00 Praha 3
      IČO 00000000 · neplátce DPH
      Odběratel
      Marie Dvořáková
      Položky
      Oprava kohoutku v kuchyni – práce
      2 h
      1 800,00 Kč
      Kartuše a těsnění
      1 ks
      1 200,00 Kč
      Doprava
      500,00 Kč
      Celkem k úhradě
      3 500,00 Kč
      Účet
      19-4455667788/0100
      Var. symbol
      20261125
      """
          .trimIndent()

  /** Strana 4 (elektřina) bez QR a bez IBAN – jen číslo účtu. */
  private val energy =
      """
      Vyúčtování dodávky elektřiny
      Fiktivní dodavatel „Energie Praha“ · Zúčtovací období 11/2025 – 10/2026
      Měsíční zálohy obvykle kolem 1 200 Kč.
      Spotřeba za období
      26 400,00 Kč
      Uhrazené zálohy
      −14 400,00 Kč
      Doplatek k úhradě
      12 000,00 Kč
      Účet
      7788990011/0300
      Var. symbol
      880011
      """
          .trimIndent()

  /** Strana 1 (telefon) s IBAN, jednotlivé položky a celkem k úhradě. */
  private val phone =
      """
      Vyúčtování telekomunikačních služeb
      Zúčtovací období 1. 11. 2026 – 30. 11. 2026 · Číslo vyúčtování 2026-11-0042
      Mobilní tarif – neomezené volání, 20 GB dat
      11/2026
      699,00 Kč
      Pevný internet 250 Mb/s
      11/2026
      450,00 Kč
      Celkem k úhradě
      1 249,00 Kč
      IBAN
      CZ07 0800 0000 0012 3456 7890
      Var. symbol
      2611
      Splatnost
      30. 11. 2026
      """
          .trimIndent()

  @Test
  fun `faktura remeslnika`() {
    val r = assertNotNull(InvoiceTextParser.parse(handyman))
    assertEquals(DemoData.HANDYMAN_IBAN, r.iban)
    assertEquals(350_000L, r.amountMinor)
    assertEquals("20261125", r.variableSymbol)
    assertEquals(LocalDate.of(2026, 12, 9), r.dueDate)
    assertEquals("Instalatér Novák (fiktivní)", r.recipientName)
    assertEquals(PaymentSource.INVOICE_TEXT, r.source)
  }

  @Test
  fun `kusy nejsou konstantni symbol`() {
    assertNull(InvoiceTextParser.parse(handyman)!!.constantSymbol)
  }

  @Test
  fun `elektrina - doplatek k uhrade a ucet bez IBAN`() {
    val r = assertNotNull(InvoiceTextParser.parse(energy))
    assertEquals(DemoData.ENERGY_IBAN, r.iban)
    assertEquals(1_200_000L, r.amountMinor)
    assertEquals("880011", r.variableSymbol)
  }

  @Test
  fun `telefon - IBAN s mezerami, celkem k uhrade ne polozka, splatnost na dalsim radku`() {
    val r = assertNotNull(InvoiceTextParser.parse(phone))
    assertEquals(DemoData.O2_IBAN, r.iban)
    assertEquals(124_900L, r.amountMinor)
    assertEquals("2611", r.variableSymbol)
    assertEquals(LocalDate.of(2026, 11, 30), r.dueDate)
  }

  @Test
  fun `mesic a rok neni cislo uctu`() {
    assertNull(InvoiceTextParser.parse("Období 11/2026\nCelkem k úhradě 450,00 Kč"))
  }

  @Test
  fun `OCR zameni nulu za O`() {
    val r = assertNotNull(InvoiceTextParser.parse("Číslo účtu: 77889900l1/O3OO\nK úhradě: 12 OOO,00 Kč"))
    assertEquals(DemoData.ENERGY_IBAN, r.iban)
    assertEquals(1_200_000L, r.amountMinor)
  }

  @Test
  fun `formaty castky`() {
    fun amount(s: String) = InvoiceTextParser.parse("Účet 1234567890/0800\n$s")?.amountMinor
    assertEquals(124_900L, amount("K úhradě: 1 249,00 Kč"))
    assertEquals(124_900L, amount("K úhradě 1.249,00"))
    assertEquals(124_900L, amount("Částka 1249 Kč"))
    assertEquals(1_200_000L, amount("Celkem 12 000,-"))
    assertEquals(4_550L, amount("Celkem k úhradě: 45,50 CZK"))
  }

  @Test
  fun `prednost ma k uhrade pred celkem`() {
    val r = InvoiceTextParser.parse("Účet 1234567890/0800\nCelkem bez DPH 1 000,00 Kč\nCelkem k úhradě 1 210,00 Kč")
    assertEquals(121_000L, r?.amountMinor)
  }

  @Test
  fun `predcisli uctu`() {
    val r = assertNotNull(InvoiceTextParser.parse("Bankovní spojení: 19 - 4455667788 / 0100\nK úhradě 3 500,00 Kč"))
    assertEquals(DemoData.HANDYMAN_IBAN, r.iban)
  }

  @Test
  fun `VS na stejnem radku a konstantni symbol s dvojteckou`() {
    val r = assertNotNull(InvoiceTextParser.parse("Účet 1234567890/0800\nVS: 2611  KS: 0308\nK úhradě 100,00 Kč"))
    assertEquals("2611", r.variableSymbol)
    assertEquals("0308", r.constantSymbol)
  }

  @Test
  fun `bez uctu nebo bez castky je null`() {
    assertNull(InvoiceTextParser.parse("Celkem k úhradě 1 249,00 Kč"))
    assertNull(InvoiceTextParser.parse("Účet 1234567890/0800\nDěkujeme za nákup"))
    assertNull(InvoiceTextParser.parse(""))
  }

  @Test
  fun `neplatny IBAN se ignoruje a pouzije se cislo uctu`() {
    val r = assertNotNull(InvoiceTextParser.parse("IBAN CZ00 0800 0000 0012 3456 7890\nÚčet 1234567890/0800\nK úhradě 10,00 Kč"))
    assertEquals(DemoData.O2_IBAN, r.iban)
  }

  @Test
  fun `datum vedle castky neni castka`() {
    val r = InvoiceTextParser.parse("Účet 1234567890/0800\nK úhradě do 30. 11. 2026\n1 249,00 Kč")
    assertEquals(124_900L, r?.amountMinor)
  }
}
