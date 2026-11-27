package cz.druheoci.core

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
import kotlin.test.assertTrue
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest

class LinkGuardTest {
  private val today = LocalDate.of(2026, 11, 27)

  // ---------- podvodné zprávy (styl veřejných varování bank a policie, vymyšlené adresy) ----------

  private val scams =
      listOf(
          "Vazeny kliente, Vas ucet byl zablokovan. Overte svou totoznost do 24 hodin na https://csas-overeni.com/login",
          "Česká spořitelna: Zaznamenali jsme podezřelou platbu. Přihlaste se na www.sporitelna-bezpecnost.online",
          "George: vas pristup bude omezen. Aktualizujte udaje: http://george-csas.info",
          "Vase zasilka ceka na doplaceni 29 Kc. Doplatte zde: bit.ly/3xYzAb",
          "Ceska posta: zasilku nelze dorucit. Uhradte poplatek: ceskaposta-dorucovani.top",
          "Dobrý den, volám z bezpečnostního oddělení. Převeďte úspory na bezpečný účet, číslo vám pošleme.",
          "Upozorneni: Vase karta bude zablokovana. Zadejte cislo karty a CVV na cssa.cz/karta",
          "Policie CR: Vas ucet je pouzit k podvodu, prevedte penize na chraneny ucet ihned.",
          // Poškozené OCR: mezery v adrese, chybí https, čárka místo tečky.
          "Vas ucet byl pozastaven. Prihlaste se: https : // csas -overeni. com /login",
          "Posledni upozorneni! Overte ucet na www , c5as-klient , cz",
          "Vas ucet bude zrusen. Potvrdte udaje na secure-login-banka.xyz",
          "Kartu jsme docasne zablokovali. Odblokujte ji: tinyurl.com/odblokovat ihned",
      )

  // ---------- běžné zprávy, na které se varovat NESMÍ ----------

  private val legit =
      listOf(
          "Platba kartou 523,00 CZK v LIDL Praha. Disponibilni zustatek 12 430,50 CZK. Ceska sporitelna",
          "Kod pro potvrzeni platby 750 CZK: 482913. Nikomu ho nesdelujte.",
          "Na vas ucet prisla platba 18 500,00 CZK od CSSZ.",
          "Vas vypis za rijen je pripraven v Georgi. Prihlaste se na george.csas.cz",
          "Pripominame splatnost faktury O2 do 15. 12. Podrobnosti na www.o2.cz",
          "Zasilka c. 123456 bude dorucena zitra. Sledujte ji na www.zasilkovna.cz",
          "Dobry den, zitra v 10:00 mate objednanou prohlidku u MUDr. Novakove.",
          "Mila babi, prijedeme v nedeli na obed. Pa Lenka",
          "ČEZ: Vyúčtování elektřiny je k dispozici na www.cez.cz. Přeplatek vám vrátíme na účet.",
          "Kurz eura dnes 24,30 Kč. Více na www.cnb.cz",
      )

  @Test
  fun `podvodne zpravy - varuje u vsech`() {
    val missed = scams.filterNot { LinkGuard.check(it).suspicious }
    assertTrue(missed.isEmpty(), "nevaroval u: $missed")
  }

  @Test
  fun `bezne zpravy - nevaruje`() {
    val alarms = legit.filter { LinkGuard.check(it).suspicious }.map { it to LinkGuard.check(it).reasons }
    assertTrue(alarms.isEmpty(), "falešný poplach: $alarms")
  }

  @Test
  fun `adresy z poskozeneho OCR`() {
    assertEquals(listOf("csas-overeni.com"), LinkGuard.domains(LinkGuard.normalize("https : // csas -overeni. com /login")))
    assertEquals(listOf("c5as-klient.cz"), LinkGuard.domains(LinkGuard.normalize("www , c5as-klient , cz")))
    assertEquals(listOf("george.csas.cz"), LinkGuard.domains("prihlaste se na george.csas.cz."))
    assertEquals(emptyList(), LinkGuard.domains(LinkGuard.normalize("Zaplaťte 1 500,- Kč do 15. 12. 2026, děkujeme.")))
  }

  @Test
  fun `podvrzene domeny`() {
    assertTrue(LinkGuard.isLookalike("csas-overeni.com"))
    assertTrue(LinkGuard.isLookalike("sp0ritelna.cz"))
    assertTrue(LinkGuard.isLookalike("cssa.cz"))
    assertTrue(LinkGuard.isLookalike("csass.cz"))
    assertTrue(LinkGuard.isLookalike("ppl-zasilka.com"))
    assertFalse(LinkGuard.isLookalike("csas.cz"))
    assertFalse(LinkGuard.isLookalike("george.csas.cz"))
    assertFalse(LinkGuard.isLookalike("apple.com"), "„ppl“ uvnitř slova není značka")
    assertFalse(LinkGuard.isLookalike("o2.cz"))
  }

  @Test
  fun `duvody a domena ve verdiktu`() {
    val v = LinkGuard.check(scams[0])
    assertTrue(ScamReason.LOOKALIKE_DOMAIN in v.reasons)
    assertTrue(ScamReason.URGENCY in v.reasons)
    assertEquals("csas-overeni.com", v.domain)
    assertTrue(v.score >= 0.7)
    val ok = LinkGuard.check(legit[3])
    assertFalse(ok.suspicious)
    assertTrue(ok.reasons.isEmpty())
    assertTrue(ok.score < 0.5)
  }

  @Test
  fun `ML skore samo i jako podpora`() {
    val text = "Dobry den, mate nevyzvednutou vyhru, ozvete se nam."
    assertFalse(LinkGuard.check(text).suspicious)
    assertTrue(LinkGuard.check(text) { 0.9 }.suspicious)
    assertTrue(ScamReason.ML_SCORE in LinkGuard.check(text) { 0.9 }.reasons)
    // Střední skóre samo nestačí, s neznámým odkazem ano.
    assertFalse(LinkGuard.check(text) { 0.6 }.suspicious)
    assertTrue(LinkGuard.check("$text Vice na vyhra-dnes.cz") { 0.6 }.suspicious)
    // Rozbitý model nesmí shodit kontrolu.
    assertTrue(LinkGuard.check(scams[0]) { error("model") }.suspicious)
  }

  @Test
  fun `veta varovani - nikdy bezpecne, vzdy cesta ven, bez adresy`() {
    val withContact = Phrases(UserProfile(trustedContactDative = "Lence"), { today })
    val without = Phrases(UserProfile(trustedContactDative = null), { today })
    for (s in scams) {
      val v = LinkGuard.check(s)
      for (p in listOf(withContact, without)) {
        val t = p.scamText(v)
        assertTrue(t.startsWith("Pozor"), t)
        assertFalse("bezpečn" in t.lowercase() && "bezpečný účet" !in t, t)
        v.domain?.let { d -> assertFalse(d in t, "věta nečte adresu: $t") }
        assertTrue("zavolat Lence" in t || "zavolejte do banky" in t, t)
      }
    }
    assertFalse("bezpečné" in withContact.textNothingSuspicious)
  }

  // ---------- tok: chytré ťuknutí na fotku SMS ----------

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

  private fun flow(voice: VoiceIO, text: String?, actions: Actions? = null) =
      PaymentFlow(
          photos = FakePhotoSource(),
          reader = object : PaymentQrReader {
            override suspend fun read(photo: Photo) = QrResult.NoQr
          },
          guardian = Guardian(FakePaymentHistory(today), FakeReportedAccounts(), { today }),
          voice = voice,
          authorizer = FakeAuthorizer(true),
          bank = FakeBank(delayMs = 10),
          phrases = Phrases(UserProfile(trustedContactDative = "Lence"), { today }),
          accountData = FakeAccountData { today },
          now = { LocalDateTime.of(today, java.time.LocalTime.NOON) },
          textReader = object : TextReader {
            override suspend fun text(photo: Photo) = text
          },
          actions = actions,
      )

  @Test
  fun `tok - falesna SMS varuje a nabidne zavolat`() = runTest {
    var called = false
    val actions =
        object : Actions {
          override suspend fun callTrustedContact() {
            called = true
          }

          override suspend fun reportFraud(request: PaymentRequest) {}
        }
    val v = Voice("ano")
    val f = flow(v, scams[0], actions)
    f.smart()
    assertTrue(v.spoken.any { it.startsWith("Pozor, tahle zpráva") }, v.spoken.toString())
    assertIs<FlowState.CallingContact>(f.state.value)
    assertTrue(called)
  }

  @Test
  fun `tok - falesna SMS ma prednost pred otazkou`() = runTest {
    val v = Voice("je to pravda")
    val f = flow(v, scams[1])
    f.smart()
    assertIs<FlowState.ScamText>(f.state.value)
  }

  @Test
  fun `tok - bezna SMS s odkazem nevaruje a nerika bezpecne`() = runTest {
    val v = Voice(null)
    val f = flow(v, "Mila babi, fotky z vylet jsou na www.rajce.net, pa Lenka")
    f.smart()
    val s = assertIs<FlowState.Spoken>(f.state.value)
    assertTrue(s.text.startsWith("Nenašla jsem v tom nic podezřelého"), s.text)
  }

  @Test
  fun `prichozi SMS - podezrela varuje s uvodem, bezna se jen posoudi`() = runTest {
    val v = Voice(null)
    val f = flow(v, null)
    val ok = f.checkText(legit[0])
    assertFalse(ok.suspicious)
    assertEquals(FlowState.Idle, f.state.value, "posouzení samo nic neříká")
    val bad = f.checkText(scams[3])
    assertTrue(bad.suspicious)
    f.warnIncomingText(bad)
    assertEquals("Právě vám přišla zpráva.", v.spoken.first())
    assertTrue(v.spoken[1].startsWith("Pozor, tahle zpráva"), v.spoken.toString())
    assertIs<FlowState.ScamText>(f.state.value)
  }

  @Test
  fun `tok - otazka na banku bez fotky textu funguje dal`() = runTest {
    val f = flow(Voice("kolik mám na účtu"), "Mila babi, prijedeme v nedeli.")
    f.smart()
    assertIs<FlowState.BankAnswer>(f.state.value)
  }
}
