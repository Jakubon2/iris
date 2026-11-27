package cz.druheoci.core

import cz.druheoci.core.fake.FakeAccountData
import cz.druheoci.core.fake.FakeAuthorizer
import cz.druheoci.core.fake.FakeBank
import cz.druheoci.core.fake.FakeExchangeRates
import cz.druheoci.core.fake.FakePaymentHistory
import cz.druheoci.core.fake.FakePhotoSource
import cz.druheoci.core.fake.FakeReportedAccounts
import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest

class TerminalAmountTest {
  private val today = LocalDate.of(2026, 11, 28)
  private val now = LocalDateTime.of(2026, 11, 28, 10, 30)

  private fun amount(text: String) = assertNotNull(TerminalAmount.find(text), text).amountMinor

  @Test
  fun `typicke displeje terminalu`() {
    assertEquals(124_900, amount("CZK 1 249,00\nPřiložte kartu"))
    assertEquals(124_900, amount("1249,00 Kč\nVložte kartu"))
    assertEquals(24_950, amount("ČÁSTKA: 249,50 CZK\nZadejte PIN"))
    assertEquals(124_900, amount("PLATBA 1.249,00 CZK\nBezkontaktně přiložte kartu"))
    assertEquals(8_900, amount("Celkem 89 Kč"))
    assertEquals(34_900, amount("TOTAL CZK 349.00"))
    assertEquals(12_000, amount("120,- Kč"))
    assertEquals(124_900, amount("KČ 1 249,00"))
  }

  @Test
  fun `pokyn terminalu a PIN`() {
    val r = assertNotNull(TerminalAmount.find("ČÁSTKA: 249,50 CZK\nZadejte PIN"))
    assertTrue(r.cardCue)
    assertTrue(r.pinCue)
    val c = assertNotNull(TerminalAmount.find("CZK 1 249,00\nPřiložte kartu"))
    assertTrue(c.cardCue)
    assertFalse(c.pinCue)
    assertFalse(assertNotNull(TerminalAmount.find("Celkem 89 Kč")).cardCue)
  }

  @Test
  fun `vic castek - celkem vyhrava, jinak nejvetsi`() {
    assertEquals(34_900, amount("Mezisoučet 300,00 Kč\nSleva 20,00 Kč\nCELKEM 349,00 Kč\nPřiložte kartu"))
    assertEquals(50_000, amount("Spropitné 20,00 Kč\n500,00 Kč\nPřiložte kartu"))
    assertEquals(24_950, amount("Částka\n249,50 CZK\nPřiložte kartu"))
  }

  @Test
  fun `data, casy, telefony a VS se neberou`() {
    assertEquals(34_900, amount("27.11.2026 14:32\nTel. 603 123 456\nVS 7788990011\nCelkem 349,00 Kč"))
    assertNull(TerminalAmount.find("27.11.2026 14:32\nPřiložte kartu"))
  }

  @Test
  fun `dopis s datem a VS neni terminal`() {
    val letter =
        """
        ČEZ Prodej, a.s.
        Duhová 1/425, 140 53 Praha 4
        Vyúčtování elektřiny za období 2025/2026
        Vážená paní,
        zasíláme vyúčtování dodávky elektřiny.
        Doplatek k úhradě: 1 200,00 Kč
        Datum splatnosti: 15.12.2026
        Variabilní symbol: 7788990011
        """.trimIndent()
    assertNull(TerminalAmount.find(letter))
  }

  @Test
  fun `dlouha uctenka neni terminal`() {
    val receipt =
        """
        Potraviny U Nádraží
        IČO 12345678
        Rohlík 4 x 3,90 Kč 15,60 Kč
        Mléko 1 l 24,90 Kč
        Máslo 59,90 Kč
        Chléb 45,00 Kč
        Sýr 89,00 Kč
        Jablka 32,50 Kč
        Mezisoučet 266,90 Kč
        DPH 12 % 28,60 Kč
        CELKEM 266,90 Kč
        Platba kartou
        Děkujeme za nákup
        27.11.2026 14:32
        """.trimIndent()
    assertNull(TerminalAmount.find(receipt))
  }

  @Test
  fun `cizi mena zustava cenovce`() {
    assertNull(TerminalAmount.find("€ 12,50"))
    assertNull(TerminalAmount.find("Káva € 3,50 / 90 Kč"))
    assertNotNull(PriceTag.find("€ 12,50"))
  }

  @Test
  fun `bez castky nic`() {
    assertNull(TerminalAmount.find("Přiložte kartu"))
    assertNull(TerminalAmount.find("Zadejte PIN"))
    assertNull(TerminalAmount.find(""))
    assertNull(TerminalAmount.find(null))
  }

  @Test
  fun `otazky na terminal`() {
    assertTrue(TerminalAmount.isQuestion("Kolik ukazuje terminál?"))
    assertTrue(TerminalAmount.isQuestion("kolik mám zaplatit"))
    assertTrue(TerminalAmount.isQuestion("Kolik to stojí?"))
    assertFalse(TerminalAmount.isQuestion("kolik mám na účtu"))
    assertFalse(TerminalAmount.isQuestion("co jsem naposledy platila"))
    assertFalse(TerminalAmount.isQuestion(null))
  }

  // ---- tok ----

  private class Voice(private val reply: String?) : VoiceIO {
    val spoken = mutableListOf<String>()

    override suspend fun tone(tone: Tone) {}

    override suspend fun speak(text: String, slow: Boolean) {
      spoken += text
    }

    override suspend fun listen(timeoutMs: Long): Heard {
      delay(1_500)
      return reply?.let { IntentClassifier.classify(listOf(it)) } ?: Heard(VoiceIntent.TIMEOUT)
    }

    override fun stop() {}
  }

  private class FixedText(private val text: String?) : TextReader {
    override suspend fun text(photo: Photo) = text
  }

  private val noQr =
      object : PaymentQrReader {
        override suspend fun read(photo: Photo) = QrResult.NoQr
      }

  private fun flow(voice: VoiceIO, text: String?, bank: FakeBank = FakeBank(delayMs = 10)) =
      PaymentFlow(
          photos = FakePhotoSource(),
          reader = noQr,
          guardian = Guardian(FakePaymentHistory(today), FakeReportedAccounts(), { today }),
          voice = voice,
          authorizer = FakeAuthorizer(true),
          bank = bank,
          phrases = Phrases(UserProfile(), { today }),
          accountData = FakeAccountData { today },
          now = { now },
          rates = FakeExchangeRates(),
          textReader = FixedText(text),
      )

  @Test
  fun `tuknuti na terminal - rekne castku a radu, nic neplati`() = runTest {
    val v = Voice(null)
    val bank = FakeBank(delayMs = 10)
    val f = flow(v, "CZK 1 249,00\nPřiložte kartu", bank)
    f.smart()
    val s = assertIs<FlowState.Spoken>(f.state.value)
    assertEquals("Částka na terminálu", s.title)
    assertEquals("Terminál ukazuje ${Czech.amount(124_900)}. Když částka souhlasí, přiložte kartu.", s.text)
    assertTrue(v.spoken.any { it.contains("Terminál ukazuje") }, v.spoken.toString())
    assertTrue(bank.payments.isEmpty())
  }

  @Test
  fun `otazka kolik mam zaplatit u terminalu - odpovi terminal, ne platby na uctu`() = runTest {
    val f = flow(Voice("kolik mám zaplatit"), "ČÁSTKA: 249,50 CZK\nZadejte PIN")
    f.smart()
    val s = assertIs<FlowState.Spoken>(f.state.value)
    assertEquals("Částka na terminálu", s.title)
    assertTrue(s.text.endsWith("Když částka souhlasí, zadejte PIN."), s.text)
  }

  @Test
  fun `otazka kolik ukazuje terminal na pokladne bez pokynu`() = runTest {
    val f = flow(Voice("kolik ukazuje terminál"), "Celkem 89 Kč")
    f.smart()
    val s = assertIs<FlowState.Spoken>(f.state.value)
    assertEquals("Částka na terminálu", s.title)
  }

  @Test
  fun `otazka na ucet u terminalu - odpovi ucet`() = runTest {
    val f = flow(Voice("kolik mám na účtu"), "CZK 1 249,00\nPřiložte kartu")
    f.smart()
    assertIs<FlowState.BankAnswer>(f.state.value)
  }
}
