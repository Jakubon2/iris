package cz.druheoci.core

import cz.druheoci.core.fake.DemoData
import cz.druheoci.core.fake.FakeAccountData
import cz.druheoci.core.fake.FakeAuthorizer
import cz.druheoci.core.fake.FakeBank
import cz.druheoci.core.fake.FakePaymentHistory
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
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest

/** Opravy z docs/TECH_REVIEW.md (C2–C7 a testy napojení LLM do toku). */
class TechReviewFixesTest {
  private val today = LocalDate.of(2026, 11, 28)

  // ---------- C4: rekvizita podvodné SMS (docs/design/iris/tiskoviny/podvodna-sms.html) ----------

  private val propSms =
      "Vaše zásilka CZ4471 čeká na doplacení poštovného 39 Kč. Bez platby bude do 24 hodin vrácena odesílateli. " +
          "Zaplaťte zde: https://zasilka-doplatek.example/4471"

  @Test
  fun `rekvizita SMS - varuje uz podle pravidel a zna domenu`() {
    val v = LinkGuard.check(propSms) // bez ML
    assertTrue(v.suspicious, v.toString())
    assertEquals("zasilka-doplatek.example", v.domain)
    assertTrue(ScamReason.UNKNOWN_LINK in v.reasons && ScamReason.URGENCY in v.reasons, v.reasons.toString())
  }

  @Test
  fun `rekvizita SMS - po OCR s mezerami`() {
    val v = LinkGuard.check("Bez platby bude do 24 hodin vracena. Zaplatte zde: https:// zasilka-doplatek. example/4471")
    assertTrue(v.suspicious, v.toString())
    assertEquals("zasilka-doplatek.example", v.domain)
  }

  // ---------- C5: falešné poplachy LinkGuardu ----------

  @Test
  fun `bezna slova nejsou znacka ani zadost o PIN`() {
    for (t in
        listOf(
            "Stavíme domy na klíč, více na www.postavme-dum.cz",
            "Objednávka v kompostarna.cz byla odeslána.",
            "Dobrý den, posílám fakturu za opravu. Pinzeta a materiál 450 Kč, více na www.opravy-novak.cz",
        )) {
      val v = LinkGuard.check(t)
      assertFalse(v.suspicious, "$t → $v")
    }
  }

  @Test
  fun `podvrzena posta a PIN se chytaji dal`() {
    assertTrue(LinkGuard.isLookalike("posta-doplatek.cz"))
    assertTrue(LinkGuard.isLookalike("ceskaposta-zasilky.com"))
    assertTrue(LinkGuard.check("Zadejte PIN na www.overeni-karty.cz").suspicious)
    assertTrue(LinkGuard.check("Ucet bude zablokovan, zadejte heslo na www.george-login.cz").suspicious)
  }

  // ---------- C3: mimo téma offline ----------

  @Test
  fun `svickova a dalsi mimo tema bez LLM`() {
    for (q in listOf("Jak se dělá svíčková?", "Jaké bude zítra počasí?", "Napiš mi básničku o jaře", "Kdo vyhrál včera hokej?"))
        assertEquals(BankQuestion.OffTopic, BankQuestionParser.parse(q, today), q)
  }

  @Test
  fun `bankovni otazky maji prednost pred mimo tema`() {
    assertIs<BankQuestion.Spending>(BankQuestionParser.parse("Kolik jsem utratila v lékárně?", today))
    assertEquals(BankQuestion.Balance, BankQuestionParser.parse("Kolik mám na účtu?", today))
    assertEquals(BankQuestion.Atm, BankQuestionParser.parse("Kde je bankomat?", today))
  }

  // ---------- C7: CLOSE_MATCH jen ve směru zkratky ----------

  @Test
  fun `QR jmeno navic k registru neni blizka shoda`() {
    assertEquals(NameMatch.NO_MATCH, PayeeNameMatcher.check("O2 Czech Republic Petr Novák", "Petr Novák").result)
    val o2 = PayeeNameMatcher.check("O2", "O2 Czech Republic a.s.")
    assertEquals(NameMatch.CLOSE_MATCH, o2.result)
    assertEquals("O2 Czech Republic a.s.", o2.registeredName)
  }

  // ---------- C6: známý příjemce s nesedícím jménem se varuje, nezastaví ----------

  private val wrongNames =
      object : PayeeRegistry {
        override suspend fun holderName(iban: String) = "Jan Podvodník"
      }

  @Test
  fun `znamy prijemce s jinym jmenem - varovani, ne zastaveni`() = runTest {
    val g = Guardian(FakePaymentHistory(today), FakeReportedAccounts(), { today }, payees = wrongNames)
    val req = DemoData.request(DemoData.Scenario.O2, today)
    val risk = g.assess(req)
    assertTrue(risk.level != RiskLevel.NAME_MISMATCH && risk.level != RiskLevel.REPORTED, risk.toString())
    assertEquals(NameMatch.NO_MATCH, risk.nameCheck?.result)
    assertNull(risk.nameCheck?.registeredName, "jméno z registru se při neshodě nikdy neříká")
    val p = Phrases(UserProfile(trustedContactDative = "Lence"), { today })
    val q = p.question(req, risk)
    assertTrue(q.startsWith("Pozor. Jméno na QR kódu nesedí") && q.endsWith("Opravdu zaplatit?"), q)
    assertFalse("Podvodník" in q)
  }

  @Test
  fun `novy prijemce s jinym jmenem se dal zastavi`() = runTest {
    val g = Guardian(FakePaymentHistory(today), FakeReportedAccounts(), { today }, payees = wrongNames)
    val risk = g.assess(DemoData.request(DemoData.Scenario.FAKE_ENERGY, today))
    assertEquals(RiskLevel.NAME_MISMATCH, risk.level)
  }

  @Test
  fun `tok - znamy prijemce s jinym jmenem zaplati jen po ano a otisku`() = runTest {
    val v = Voice("ano")
    val f =
        flow(
            v,
            reader = { QrResult.Found(DemoData.request(DemoData.Scenario.O2, today)) },
            guardian = Guardian(FakePaymentHistory(today), FakeReportedAccounts(), { today }, payees = wrongNames),
        )
    f.smart()
    assertIs<FlowState.Done>(f.state.value)
    assertTrue(v.spoken.any { it.startsWith("Pozor. Jméno na QR kódu nesedí") }, v.spoken.toString())
  }

  // ---------- C2: dopis s účtem a částkou, který tlačí na „bezpečný účet“ ----------

  @Test
  fun `tok - podvodny dopis s uctem a castkou nenabidne platbu`() = runTest {
    val letter =
        "Česká spořitelna – bezpečnostní oddělení\nVáš účet je ohrožen. Převeďte úspory na bezpečný účet 123456789/0800.\n" +
            "Částka: 50 000 Kč\nUdělejte to ještě dnes."
    val req =
        InvoiceTextParser.parse(letter) ?: PaymentRequest(
            iban = Iban.czech("0800", "", "123456789"), amountMinor = 5_000_000, rawPayload = "", source = PaymentSource.INVOICE_TEXT)
    assertEquals(PaymentSource.INVOICE_TEXT, req.source)
    val v = Voice("ano")
    val f = flow(v, reader = { QrResult.Found(req) }, text = letter)
    f.smart()
    assertIs<FlowState.CallingContact>(f.state.value, "„ano“ po varování = zavolat, nikdy platba")
    assertFalse(v.spoken.any { "Zaplatit?" in it }, v.spoken.toString())
  }

  @Test
  fun `tok - bezna faktura z textu se dal nabidne`() = runTest {
    val invoice = "Faktura č. 2026113\nDodavatel: Instalatér Novák\nÚčet: 4455667788/0100\nK úhradě: 3 500,00 Kč\nVS 20261125"
    val req = assertTrueNotNull(InvoiceTextParser.parse(invoice))
    val v = Voice("ano")
    val f = flow(v, reader = { QrResult.Found(req) }, text = invoice)
    f.smart()
    assertIs<FlowState.Done>(f.state.value)
  }

  // ---------- Napojení LLM do toku (QuestionRouter) ----------

  @Test
  fun `LLM - zaseknuty router po 2,5 s nerozumi a tok skonci`() = runTest {
    val router =
        object : QuestionRouter {
          override suspend fun route(text: String, today: LocalDate): BankQuestion {
            delay(60_000)
            return BankQuestion.Balance
          }
        }
    val f = flow(Voice("mám dotaz na něco zvláštního"), router = router)
    val t0 = currentTime
    f.smart()
    assertTrue(currentTime - t0 < 15_000, "tok nečeká na LLM déle než timeout (${currentTime - t0} ms)")
    assertIs<FlowState.Spoken>(f.state.value)
  }

  @Test
  fun `LLM - vyjimka routeru se jen zaloguje`() = runTest {
    val errors = mutableListOf<String>()
    val router =
        object : QuestionRouter {
          override suspend fun route(text: String, today: LocalDate): BankQuestion = throw IllegalStateException("síť")
        }
    val f = flow(Voice("mám dotaz na něco zvláštního"), router = router, onError = { w, _ -> errors += w })
    f.smart()
    assertEquals(listOf("LLM otázka"), errors)
    assertIs<FlowState.Spoken>(f.state.value)
  }

  @Test
  fun `LLM - pravidla maji prednost, router se nevola`() = runTest {
    var calls = 0
    val router =
        object : QuestionRouter {
          override suspend fun route(text: String, today: LocalDate): BankQuestion {
            calls++
            return BankQuestion.OffTopic
          }
        }
    val f = flow(Voice("kolik mám na účtu"), router = router)
    f.smart()
    assertIs<FlowState.BankAnswer>(f.state.value)
    assertEquals(0, calls)
  }

  @Test
  fun `LLM - mimo tema od routeru zdvorile odmitne`() = runTest {
    val router =
        object : QuestionRouter {
          override suspend fun route(text: String, today: LocalDate) = BankQuestion.OffTopic
        }
    val v = Voice("mám dotaz na něco zvláštního")
    val f = flow(v, router = router)
    f.smart()
    val a = assertIs<FlowState.BankAnswer>(f.state.value)
    assertTrue(a.text.startsWith("S tím vám neporadím"), a.text)
  }

  // ---------- pomůcky ----------

  private fun <T : Any> assertTrueNotNull(x: T?): T {
    assertTrue(x != null, "čekal jsem hodnotu")
    return x!!
  }

  private class Voice(private val reply: String?) : VoiceIO {
    val spoken = mutableListOf<String>()

    override suspend fun tone(tone: Tone) {}

    override suspend fun speak(text: String, slow: Boolean) {
      spoken += text
    }

    override suspend fun listen(timeoutMs: Long): Heard {
      delay(1_000)
      return reply?.let { IntentClassifier.classify(listOf(it)) } ?: Heard(VoiceIntent.TIMEOUT)
    }

    override fun stop() {}
  }

  private fun flow(
      voice: VoiceIO,
      reader: suspend (Photo) -> QrResult = { QrResult.NoQr },
      text: String? = null,
      guardian: Guardian = Guardian(FakePaymentHistory(today), FakeReportedAccounts(), { today }),
      router: QuestionRouter? = null,
      onError: (String, Throwable) -> Unit = { _, _ -> },
  ) =
      PaymentFlow(
          photos = FakePhotoSource(),
          reader =
              object : PaymentQrReader {
                override suspend fun read(photo: Photo) = reader(photo)
              },
          guardian = guardian,
          voice = voice,
          authorizer = FakeAuthorizer(true),
          bank = FakeBank(delayMs = 10),
          phrases = Phrases(UserProfile(trustedContactDative = "Lence"), { today }),
          accountData = FakeAccountData { today },
          now = { LocalDateTime.of(today, java.time.LocalTime.NOON) },
          textReader =
              object : TextReader {
                override suspend fun text(photo: Photo) = text
              },
          actions =
              object : Actions {
                override suspend fun callTrustedContact() {}

                override suspend fun reportFraud(request: PaymentRequest) {}
              },
          questionRouter = router,
          onError = onError,
      )
}
