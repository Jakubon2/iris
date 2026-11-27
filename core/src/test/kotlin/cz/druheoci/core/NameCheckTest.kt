package cz.druheoci.core

import cz.druheoci.core.fake.CompositePayeeRegistry
import cz.druheoci.core.fake.ConsoleVoiceIO
import cz.druheoci.core.fake.DemoData
import cz.druheoci.core.fake.FakeAccountData
import cz.druheoci.core.fake.FakeActions
import cz.druheoci.core.fake.FakeAuthorizer
import cz.druheoci.core.fake.FakeBank
import cz.druheoci.core.fake.FakePayeeRegistry
import cz.druheoci.core.fake.FakePaymentHistory
import cz.druheoci.core.fake.FakePaymentQrReader
import cz.druheoci.core.fake.FakePhotoSource
import cz.druheoci.core.fake.FakeReportedAccounts
import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest

/** Kontrakt v2: ověření jména příjemce ve Strážci, větách a toku (scénář FAKE_ENERGY). */
private fun registry(f: suspend (String) -> String?): PayeeRegistry =
    object : PayeeRegistry {
      override suspend fun holderName(iban: String) = f(iban)
    }

class NameCheckTest {
  private val today = LocalDate.of(2026, 11, 25)
  private val phrases = Phrases(UserProfile(), { today })

  private fun guardian(payees: PayeeRegistry? = FakePayeeRegistry(), reported: Set<String> = DemoData.reported) =
      Guardian(FakePaymentHistory(DemoData.history(today)), FakeReportedAccounts(reported), { today }, null, payees)

  private suspend fun assess(s: DemoData.Scenario, g: Guardian = guardian()) = g.assess(DemoData.request(s, today))

  @Test
  fun `kazdy scenar dava ocekavanou uroven i s registrem jmen`() = runTest {
    for (s in DemoData.Scenario.entries) {
      if (s == DemoData.Scenario.CHARITY) continue // NEW_RECIPIENT; ověření přes transparentní účty jinde
      assertEquals(s.expected, assess(s).level, s.name)
    }
  }

  @Test
  fun `FAKE_ENERGY - jmeno nesedi a jmeno z registru se nikdy nevraci`() = runTest {
    val r = assess(DemoData.Scenario.FAKE_ENERGY)
    assertEquals(RiskLevel.NAME_MISMATCH, r.level)
    assertEquals(NameMatch.NO_MATCH, r.nameCheck?.result)
    assertNull(r.nameCheck?.registeredName)
  }

  @Test
  fun `nahlaseny ucet ma prednost a registr se ani nevola`() = runTest {
    var calls = 0
    val counting = registry { calls++; "Někdo úplně jiný" }
    val r = assess(DemoData.Scenario.PARKING_SCAM, guardian(counting))
    assertEquals(RiskLevel.REPORTED, r.level)
    assertEquals(0, calls)
  }

  @Test
  fun `chyba nebo pomaly registr neshodi platbu`() = runTest {
    val broken = registry { throw IllegalStateException("registr nedostupný") }
    val r = assess(DemoData.Scenario.HANDYMAN, guardian(broken))
    assertEquals(RiskLevel.NEW_RECIPIENT, r.level)
    assertEquals(NameMatch.UNAVAILABLE, r.nameCheck?.result)

    val slow = registry { delay(5_000); "Petr Kolář" }
    val r2 = assess(DemoData.Scenario.FAKE_ENERGY, guardian(slow))
    assertEquals(RiskLevel.NEW_RECIPIENT, r2.level)
    assertEquals(NameMatch.UNAVAILABLE, r2.nameCheck?.result)
  }

  @Test
  fun `bez registru nebo bez jmena v QR se neoveruje`() = runTest {
    assertNull(assess(DemoData.Scenario.FAKE_ENERGY, guardian(null)).nameCheck)
    val noName = DemoData.request(DemoData.Scenario.FAKE_ENERGY, today).copy(recipientName = null)
    val r = guardian().assess(noName)
    assertNull(r.nameCheck)
    assertEquals(RiskLevel.NEW_RECIPIENT, r.level)
  }

  @Test
  fun `slozeny registr bere prvni nalezene jmeno a prezije chybu zdroje`() = runTest {
    val broken = registry { throw RuntimeException() }
    val empty = registry { null }
    val reg = CompositePayeeRegistry(listOf(broken, empty, FakePayeeRegistry()))
    assertEquals("Petr Kolář", reg.holderName(DemoData.FAKE_ENERGY_IBAN))
    assertNull(reg.holderName(DemoData.CHARITY_IBAN.replace("6189422", "6189423")))
  }

  @Test
  fun `veta pri nesedicim jmenu nerika komu ucet patri`() = runTest {
    val req = DemoData.request(DemoData.Scenario.FAKE_ENERGY, today)
    val q = phrases.question(req, assess(DemoData.Scenario.FAKE_ENERGY))
    assertTrue(q.startsWith("Pozor."), q)
    assertTrue("Energie Plus" in q, q)
    assertFalse("Kolář" in q, q)
    assertFalse("Zaplatit?" in q, q)
    assertTrue(q.endsWith("Chcete zavolat Lence?"), q)
  }

  @Test
  fun `novy prijemce se sedicim jmenem dostane vetu navic, scena A se nemeni`() = runTest {
    val handyman = phrases.question(DemoData.request(DemoData.Scenario.HANDYMAN, today), assess(DemoData.Scenario.HANDYMAN))
    assertTrue("Jméno odpovídá účtu. Zaplatit?" in handyman, handyman)

    val o2Req = DemoData.request(DemoData.Scenario.O2, today)
    val withRegistry = phrases.question(o2Req, assess(DemoData.Scenario.O2))
    val without = phrases.question(o2Req, assess(DemoData.Scenario.O2, guardian(null)))
    assertEquals(without, withRegistry)
  }

  @Test
  fun `blizka shoda smi rict jmeno z registru`() = runTest {
    val reg = registry { "Instalatér Novák a syn s.r.o." }
    val r = assess(DemoData.Scenario.HANDYMAN, guardian(reg))
    assertEquals(NameMatch.CLOSE_MATCH, r.nameCheck?.result)
    val q = phrases.question(DemoData.request(DemoData.Scenario.HANDYMAN, today), r)
    assertTrue("Účet je vedený na jméno Instalatér Novák a syn s.r.o. Zaplatit?" in q, q)
  }

  @Test
  fun `tok FAKE_ENERGY - varovani, nabidka zavolat, nikdy platba`() = runTest {
    val history = FakePaymentHistory(today)
    val voice = ConsoleVoiceIO(ArrayDeque(listOf(VoiceIntent.YES)), log = {})
    val bank = FakeBank()
    val actions = FakeActions()
    val flow =
        PaymentFlow(
            photos = FakePhotoSource(),
            reader = FakePaymentQrReader(DemoData.Scenario.FAKE_ENERGY) { today },
            guardian = Guardian(history, FakeReportedAccounts(), { today }, null, FakePayeeRegistry()),
            voice = voice,
            authorizer = FakeAuthorizer(true),
            bank = bank,
            phrases = phrases,
            actions = actions,
            accountData = FakeAccountData { today },
            history = history,
            now = { LocalDateTime.of(2026, 11, 25, 13, 5) },
        )
    flow.run()
    assertIs<FlowState.CallingContact>(flow.state.value)
    assertTrue(bank.payments.isEmpty())
    assertEquals(1, actions.calls)
    assertTrue(Tone.WARNING in voice.tones)
    assertTrue(voice.spoken.any { "jméno majitele účtu nesedí" in it })
  }
}
