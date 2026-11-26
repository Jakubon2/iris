package cz.druheoci.core

import cz.druheoci.core.fake.DemoData
import cz.druheoci.core.fake.FakePaymentHistory
import cz.druheoci.core.fake.FakeReportedAccounts
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

class GuardianAndPhrasesTest {
  private val today = LocalDate.of(2026, 11, 25)
  private val guardian = Guardian(FakePaymentHistory(today), FakeReportedAccounts(), { today })
  private val phrases = Phrases(UserProfile(), { today })

  @Test
  fun `kazdy demo scenar ma ocekavanou uroven`() = runTest {
    // NAME_MISMATCH potřebuje registr jmen (kontrakt v2) – bez něj by FAKE_ENERGY byl jen nový příjemce.
    val withNames =
        Guardian(FakePaymentHistory(today), FakeReportedAccounts(), { today }, null, cz.druheoci.core.fake.FakePayeeRegistry())
    for (s in DemoData.Scenario.entries) {
      assertEquals(s.expected, withNames.assess(DemoData.request(s, today)).level, s.name)
    }
  }

  @Test
  fun `O2 se plati mesicne a typicka castka je median`() = runTest {
    val r = guardian.assess(DemoData.request(DemoData.Scenario.O2, today))
    assertTrue(r.paidMonthly)
    assertEquals(124_900L, r.typicalAmountMinor)
  }

  @Test
  fun `nahlaseny ucet ma prednost i pred historii`() = runTest {
    val g = Guardian(FakePaymentHistory(today), FakeReportedAccounts(setOf(DemoData.O2_IBAN)), { today })
    assertEquals(RiskLevel.REPORTED, g.assess(DemoData.request(DemoData.Scenario.O2, today)).level)
  }

  @Test
  fun `hranice neobvykle castky je presne trojnasobek`() = runTest {
    val base = DemoData.request(DemoData.Scenario.O2, today)
    assertEquals(RiskLevel.KNOWN, guardian.assess(base.copy(amountMinor = 3 * 124_900)).level)
    assertEquals(RiskLevel.UNUSUAL_AMOUNT, guardian.assess(base.copy(amountMinor = 3 * 124_900 + 1)).level)
  }

  @Test
  fun `stara historie neni mesicni platba`() = runTest {
    val old = listOf(1L, 2L, 3L).map { PastPayment(DemoData.O2_IBAN, 124_900, today.minusMonths(6 + it)) }
    val g = Guardian(FakePaymentHistory(old), FakeReportedAccounts(emptySet()), { today })
    val r = g.assess(DemoData.request(DemoData.Scenario.O2, today))
    assertEquals(RiskLevel.KNOWN, r.level)
    assertFalse(r.paidMonthly)
    assertEquals(today.minusMonths(7), r.lastPaid?.date)
  }

  @Test
  fun `median`() {
    assertEquals(null, Guardian.median(emptyList()))
    assertEquals(5L, Guardian.median(listOf(9, 1, 5)))
    assertEquals(4L, Guardian.median(listOf(1, 3, 5, 9)))
  }

  @Test
  fun `castky slovy`() {
    assertEquals("tisíc dvě stě čtyřicet devět korun", Czech.amount(124_900))
    assertEquals("osmdesát korun", Czech.amount(8_000))
    assertEquals("jedna koruna", Czech.amount(100))
    assertEquals("dvě koruny", Czech.amount(200))
    assertEquals("pět korun", Czech.amount(500))
    assertEquals("dvanáct tisíc korun", Czech.amount(1_200_000))
    assertEquals("tři tisíce pět set korun", Czech.amount(350_000))
    assertEquals("dvacet dva tisíc korun", Czech.amount(2_200_000))
    assertEquals("dva miliony korun", Czech.amount(200_000_000))
    assertEquals("čtyřicet pět korun padesát haléřů", Czech.amount(4_550))
    assertEquals("nula korun jeden haléř", Czech.amount(1))
    assertEquals("sto jedenáct korun dva haléře", Czech.amount(11_102))
  }

  @Test
  fun `castka pro displej a cislice`() {
    assertEquals("1 249,00 Kč", Czech.amountForDisplay(124_900))
    assertEquals("80,00 Kč", Czech.amountForDisplay(8_000))
    assertEquals("pět tři devět devět", Czech.digits("5399"))
  }

  @Test
  fun `vety pro vsechny urovne`() = runTest {
    fun q(s: DemoData.Scenario) = DemoData.request(s, today).let { kotlinx.coroutines.runBlocking { phrases.question(it, guardian.assess(it)) } }
    assertEquals(
        "Platba tisíc dvě stě čtyřicet devět korun pro O2. Tomuto účtu platíte každý měsíc. Zaplatit?",
        q(DemoData.Scenario.O2))
    assertTrue(q(DemoData.Scenario.HANDYMAN).startsWith("Platba tři tisíce pět set korun na účet, kterému jste ještě neplatila."))
    assertTrue("obvykle platíte kolem" in q(DemoData.Scenario.ENERGY_UNUSUAL))
    val warning = q(DemoData.Scenario.PARKING_SCAM)
    assertTrue(warning.startsWith("Pozor. Tomuto účtu jste nikdy neplatila a jiní klienti ho nahlásili"))
    assertTrue(warning.endsWith("Chcete zavolat Lence?"))
  }

  @Test
  fun `varovani nikdy netvrdi komu ucet patri`() {
    val w = phrases.warning()
    listOf("nepatří", "patří", "město", "podvodník").forEach { assertFalse(it in w, it) }
  }

  @Test
  fun `muzsky rod`() {
    val p = Phrases(UserProfile("Karel", feminine = false, trustedContactDative = null), { today })
    assertEquals(
        "Pozor. Tomuto účtu jste nikdy neplatil a jiní klienti ho nahlásili jako podvodný. Doporučuji neplatit.",
        p.warning())
  }

  @Test
  fun `zamery z prepisu reci`() {
    val cases =
        mapOf(
            "Ano" to VoiceIntent.YES,
            "jo, zaplať" to VoiceIntent.YES,
            "ano zaplatit" to VoiceIntent.YES,
            "Ne" to VoiceIntent.NO,
            "ne, nezaplatit" to VoiceIntent.NO,
            "ano... vlastně ne" to VoiceIntent.NO,
            "zrušit" to VoiceIntent.CANCEL,
            "Zopakuj to" to VoiceIntent.REPEAT,
            "cože?" to VoiceIntent.REPEAT,
            "kdo to je" to VoiceIntent.DETAILS,
            "podrobnosti" to VoiceIntent.DETAILS,
            "hmm" to VoiceIntent.UNCLEAR,
            "" to VoiceIntent.UNCLEAR,
        )
    for ((text, expected) in cases) assertEquals(expected, IntentClassifier.classify(text), text)
    assertEquals(VoiceIntent.YES, IntentClassifier.classify(listOf("ano no", "ano")).intent)
  }
}

class DuplicateAndIntentTest {
  private val today = LocalDate.of(2026, 11, 25)

  private fun guardian(extra: List<PastPayment>) =
      Guardian(FakePaymentHistory(DemoData.history(today) + extra), FakeReportedAccounts(), { today })

  @Test
  fun `stejna castka a VS do 45 dni je dvoji platba`() = runTest {
    val req = DemoData.request(DemoData.Scenario.O2, today)
    val paid = PastPayment(req.iban, req.amountMinor!!, today.minusDays(20), "O2", "2611")
    val r = guardian(listOf(paid)).assess(req)
    assertEquals(RiskLevel.DUPLICATE, r.level)
    assertEquals(paid, r.duplicateOf)
  }

  @Test
  fun `jiny VS nebo starsi nez 45 dni neni dvoji platba`() = runTest {
    val req = DemoData.request(DemoData.Scenario.O2, today)
    assertEquals(RiskLevel.KNOWN, guardian(listOf(PastPayment(req.iban, 124_900, today.minusDays(3), variableSymbol = "2610"))).assess(req).level)
    assertEquals(RiskLevel.KNOWN, guardian(listOf(PastPayment(req.iban, 124_900, today.minusDays(46), variableSymbol = "2611"))).assess(req).level)
  }

  @Test
  fun `bez VS se dvoji platba hlida jen 7 dni`() = runTest {
    val req = DemoData.request(DemoData.Scenario.O2, today).copy(variableSymbol = null)
    assertEquals(RiskLevel.KNOWN, guardian(emptyList()).assess(req).level) // měsíční historie O2 bez VS
    assertEquals(RiskLevel.DUPLICATE, guardian(listOf(PastPayment(req.iban, 124_900, today.minusDays(2)))).assess(req).level)
  }

  @Test
  fun `nahlaseny ma prednost pred dvoji platbou`() = runTest {
    val req = DemoData.request(DemoData.Scenario.PARKING_SCAM, today)
    val r = guardian(listOf(PastPayment(req.iban, req.amountMinor!!, today))).assess(req)
    assertEquals(RiskLevel.REPORTED, r.level)
  }

  @Test
  fun `kdy zaplaceno`() {
    assertEquals("dnes v 9:07", Czech.whenPaid(today, java.time.LocalTime.of(9, 7), today))
    assertEquals("včera", Czech.whenPaid(today.minusDays(1), null, today))
    assertEquals("12. listopadu", Czech.whenPaid(LocalDate.of(2026, 11, 12), null, today))
  }

  @Test
  fun `dotazy na banku`() {
    assertEquals(VoiceIntent.BALANCE, IntentClassifier.classify("Kolik mám na účtu?"))
    assertEquals(VoiceIntent.BALANCE, IntentClassifier.classify("jaký je můj zůstatek"))
    assertEquals(VoiceIntent.SPENDING, IntentClassifier.classify("kolik jsem tento měsíc utratila"))
    assertEquals(VoiceIntent.SPENDING, IntentClassifier.classify("Kolik jsem zaplatila?"))
    assertEquals(VoiceIntent.SPENDING, IntentClassifier.classify("moje výdaje"))
    assertEquals(VoiceIntent.DETAILS, IntentClassifier.classify("kdo to je"))
    assertEquals(VoiceIntent.YES, IntentClassifier.classify("ano zaplatit"))
  }

  @Test
  fun `velke a zaporne castky ze sandboxu`() {
    assertEquals("dvanáct milionů tři sta čtyřicet pět tisíc šest set sedmdesát osm korun", Czech.amount(1_234_567_800))
    assertEquals("miliarda korun", Czech.amount(100_000_000_000))
    assertEquals("dvě miliardy korun", Czech.amount(200_000_000_000))
    assertEquals("minus pět set korun", Czech.amount(-50_000))
  }
}
