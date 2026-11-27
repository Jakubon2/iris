package cz.druheoci.core

import cz.druheoci.core.fake.ConsoleVoiceIO
import cz.druheoci.core.fake.DemoData
import cz.druheoci.core.fake.FakeAccountData
import cz.druheoci.core.fake.FakeAtmFinder
import cz.druheoci.core.fake.FakeAuthorizer
import cz.druheoci.core.fake.FakeBank
import cz.druheoci.core.fake.FakePaymentHistory
import cz.druheoci.core.fake.FakePaymentQrReader
import cz.druheoci.core.fake.FakePhotoSource
import cz.druheoci.core.fake.FakeReportedAccounts
import cz.druheoci.core.fake.FakeVerifiedAccounts
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

class VerifiedAndAtmTest {
  private val today = LocalDate.of(2026, 11, 25)
  private val phrases = Phrases(UserProfile(), { today })

  private fun guardian(verified: VerifiedAccounts? = FakeVerifiedAccounts(), reported: Set<String> = DemoData.reported) =
      Guardian(FakePaymentHistory(today), FakeReportedAccounts(reported), { today }, verified)

  @Test
  fun `demo sbirka ma validni IBAN`() {
    assertTrue(Iban.isValid(DemoData.CHARITY_IBAN))
  }

  @Test
  fun `sbirka je novy prijemce ale overeny`() = runTest {
    val r = guardian().assess(DemoData.request(DemoData.Scenario.CHARITY, today))
    assertEquals(RiskLevel.NEW_RECIPIENT, r.level)
    assertEquals(DemoData.CHARITY_NAME, r.verified?.name)
  }

  @Test
  fun `overeny ucet - banka smi rict majitele`() = runTest {
    val req = DemoData.request(DemoData.Scenario.CHARITY, today)
    val q = phrases.question(req, guardian().assess(req))
    assertEquals(
        "Platba pět set korun na transparentní účet Nadační fond Evy Matějkové. Majitele účtu ověřila banka. Zaplatit?", q)
  }

  @Test
  fun `nahlaseny ma prednost i pred overenym`() = runTest {
    val req = DemoData.request(DemoData.Scenario.CHARITY, today)
    val r = guardian(reported = setOf(DemoData.CHARITY_IBAN)).assess(req)
    assertEquals(RiskLevel.REPORTED, r.level)
    assertTrue(phrases.question(req, r).startsWith("Pozor."))
  }

  @Test
  fun `neovereny ucet - beze zmeny`() = runTest {
    val req = DemoData.request(DemoData.Scenario.HANDYMAN, today)
    val r = guardian().assess(req)
    assertNull(r.verified)
    assertTrue(phrases.question(req, r).startsWith("Platba tři tisíce pět set korun na účet, kterému jste ještě neplatila."))
  }

  @Test
  fun `chyba registru neshodi Strazce`() = runTest {
    val broken = object : VerifiedAccounts {
      override suspend fun lookup(iban: String): VerifiedAccount? = error("síť")
    }
    val r = guardian(broken).assess(DemoData.request(DemoData.Scenario.CHARITY, today))
    assertEquals(RiskLevel.NEW_RECIPIENT, r.level)
    assertNull(r.verified)
  }

  @Test
  fun `vzdalenost slovy`() {
    assertEquals("hned vedle", Czech.distance(5))
    assertEquals("asi padesát metrů", Czech.distance(40))
    assertEquals("asi dvě stě padesát metrů", Czech.distance(240))
    assertEquals("asi tři sta padesát metrů", Czech.distance(340))
    assertEquals("asi kilometr", Czech.distance(1200))
    assertEquals("asi dva kilometry", Czech.distance(2400))
    assertEquals("asi pět kilometrů", Czech.distance(4800))
  }

  @Test
  fun `veta o bankomatu`() {
    val a = Atm("Česká spořitelna", "Brandejsovo náměstí 496/8", "Praha 6", 240, true, true, "nonstop")
    assertEquals(
        "Nejbližší bankomat pro nevidomé je asi dvě stě padesát metrů, Brandejsovo náměstí 496/8, Praha 6. Otevřeno nonstop.",
        phrases.atm(a))
    assertEquals(
        "Nejbližší bankomat je asi kilometr, Lodžská 850/6, Praha 8. Otevřeno denně 07:00–22:00. Teď je zavřeno.",
        phrases.atm(Atm("ČS", "Lodžská 850/6", "Praha 8", 1100, false, false, "denně 07:00–22:00")))
  }

  @Test
  fun `zamer bankomat`() {
    assertEquals(VoiceIntent.ATM, IntentClassifier.classify("kde je nejbližší bankomat"))
    assertEquals(VoiceIntent.ATM, IntentClassifier.classify("potřebuju vybrat peníze"))
    assertEquals(VoiceIntent.ATM, IntentClassifier.classify("kde vezmu hotovost"))
    assertEquals(VoiceIntent.BALANCE, IntentClassifier.classify("kolik mám na účtu"))
  }

  private fun flow(answer: VoiceIntent, location: (suspend () -> Pair<Double, Double>?)?, finder: AtmFinder?) =
      ConsoleVoiceIO(ArrayDeque(listOf(answer)), log = {}).let { voice ->
        voice to
            PaymentFlow(
                photos = FakePhotoSource(),
                reader = FakePaymentQrReader(DemoData.Scenario.O2) { today },
                guardian = guardian(),
                voice = voice,
                authorizer = FakeAuthorizer(true),
                bank = FakeBank(),
                phrases = phrases,
                accountData = FakeAccountData { today },
                location = location,
                atmFinder = finder,
            )
      }

  @Test
  fun `dotaz na bankomat`() = runTest {
    val (voice, f) = flow(VoiceIntent.ATM, { 50.1336 to 14.3765 }, FakeAtmFinder())
    f.askBank()
    val a = assertIs<FlowState.BankAnswer>(f.state.value)
    assertTrue(a.text.startsWith("Nejbližší bankomat pro nevidomé je asi dvě stě padesát metrů"), a.text)
    assertEquals("Places API České spořitelny", a.sourceLabel)
    assertEquals(a.text, voice.spoken.last())
  }

  @Test
  fun `bankomat bez polohy`() = runTest {
    val (voice, f) = flow(VoiceIntent.ATM, { null }, FakeAtmFinder())
    f.askBank()
    assertIs<FlowState.Failed>(f.state.value)
    assertEquals("Nevím, kde jste. Zapněte prosím v telefonu polohu a povolte ji pro Iris.", voice.spoken.last())
  }

  @Test
  fun `zadny bankomat v okoli`() = runTest {
    val (voice, f) = flow(VoiceIntent.ATM, { 50.0 to 14.0 }, FakeAtmFinder(null))
    f.askBank()
    assertEquals("V okolí jsem žádný bankomat nenašla.", voice.spoken.last())
  }

  @Test
  fun `tok platby na sbirku rekne overene jmeno`() = runTest {
    val voice = ConsoleVoiceIO(ArrayDeque(listOf(VoiceIntent.YES)), log = {})
    val bank = FakeBank()
    val f =
        PaymentFlow(
            photos = FakePhotoSource(),
            reader = FakePaymentQrReader(DemoData.Scenario.CHARITY) { today },
            guardian = guardian(),
            voice = voice,
            authorizer = FakeAuthorizer(true),
            bank = bank,
            phrases = phrases,
        )
    f.run()
    assertIs<FlowState.Done>(f.state.value)
    assertTrue(voice.spoken.any { "Majitele účtu ověřila banka" in it })
    assertEquals(1, bank.payments.size)
  }
}
