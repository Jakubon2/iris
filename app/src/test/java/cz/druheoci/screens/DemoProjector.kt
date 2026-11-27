package cz.druheoci.screens

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import cz.druheoci.core.CaptionLine
import cz.druheoci.core.FlowState
import cz.druheoci.core.GlassesState
import cz.druheoci.core.PastPayment
import cz.druheoci.core.PaymentRequest
import cz.druheoci.core.RiskAssessment
import cz.druheoci.core.RiskLevel
import cz.druheoci.core.ScamReason
import cz.druheoci.core.Speaker
import cz.druheoci.core.TextVerdict
import cz.druheoci.core.VoiceIntent
import cz.druheoci.core.fake.DemoData
import cz.druheoci.flow.CameraMode
import cz.druheoci.flow.MainViewModel
import cz.druheoci.ui.MainScreen
import cz.druheoci.ui.ProjectorActions
import cz.druheoci.ui.ProjectorScreen
import cz.druheoci.ui.ProjectorUi
import java.time.LocalDate
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

private val O2 = PaymentRequest(iban = "CZ6508000000192000147890", amountMinor = 124_900, recipientName = "O2", rawPayload = "")
private val PARK = PaymentRequest(iban = "CZ6508000000192000142233", amountMinor = 8_000, recipientName = "Parkování Praha", rawPayload = "")
private val ENERGY = PaymentRequest(iban = "CZ6508000000002400184821", amountMinor = 320_000, recipientName = "Energie Plus", rawPayload = "")

private const val ASK = "Platba tisíc dvě stě čtyřicet devět korun pro O2. Tomuto účtu platíte každý měsíc. Zaplatit?"
private const val FINGER = "Platba tisíc dvě stě čtyřicet devět korun. Přiložte prst k telefonu. Uvidíte tam stejnou částku."
private const val WARN =
    "Pozor. Tomuto účtu jste nikdy neplatila a jiní klienti ho nahlásili jako podvodný. Doporučuji neplatit. Chcete zavolat Lence?"
private const val MISMATCH = "Pozor. Na QR kódu je uvedeno Energie Plus, ale účet patří někomu jinému. Doporučuji neplatit. Chcete zavolat Lence?"
private const val SMS_WARN = "Pozor. Tahle zpráva má znaky podvodu: neznámý odkaz a nátlak na čas. Na odkaz neklikejte. Chcete zavolat Lence?"
private const val SMS =
    "Vaše zásilka CZ4471 čeká na doplacení poštovného 39 Kč. Bez platby bude do 24 hodin vrácena odesílateli. " +
        "Zaplaťte zde: zasilka-doplatek.example/4471"

private fun app(t: String, warning: Boolean = false) = CaptionLine(Speaker.APP, t, warning)

/** Všechny stavy projektoru bez ViewModelu (kvůli stavům, které demo scénáře neumí, např. ScamText). */
private fun stateShots(): List<Pair<String, ProjectorUi>> {
  val known = RiskAssessment(RiskLevel.KNOWN, PastPayment(O2.iban, 124_900, LocalDate.of(2026, 10, 15)), 124_900, true)
  return listOf(
      "01_klid" to ProjectorUi(FlowState.Idle, emptyList()),
      "02_otazka" to ProjectorUi(FlowState.Asking(O2, known, false), listOf(app(ASK)), listening = true),
      "03_otisk" to ProjectorUi(FlowState.AwaitingBiometric(O2), listOf(CaptionLine(Speaker.USER, "Ano."), app(FINGER)), running = true),
      "04_zaplaceno" to ProjectorUi(FlowState.Done(O2, "FAKE-7C1E09A2"), listOf(app(FINGER), app("Platba odeslána. Najdete ji v Georgi."))),
      "05_zastaveno" to ProjectorUi(FlowState.Warned(PARK), listOf(app(WARN, true)), running = true),
      "06_nahlaseno" to ProjectorUi(FlowState.Reported(PARK), listOf(app(WARN, true), app("Děkuji, účet jsem nahlásila bance."))),
      "07_podvodna_zprava" to
          ProjectorUi(
              FlowState.ScamText(
                  TextVerdict(true, listOf(ScamReason.UNKNOWN_LINK, ScamReason.URGENCY), "zasilka-doplatek.example", 0.9), SMS),
              listOf(app(SMS_WARN, true)),
              running = true),
      "08_jmeno_nesedi" to ProjectorUi(FlowState.Warned(ENERGY), listOf(app(MISMATCH, true)), running = true),
      "09_ukazkovy_rezim" to
          ProjectorUi(FlowState.Idle, emptyList(), glasses = GlassesState.NOT_REGISTERED, sampleTitle = "Složenka O2 (známý příjemce)"),
      "10_odpoved_banky" to
          ProjectorUi(
              FlowState.BankAnswer("Na účtu máte 24 318 Kč.", "demo data"),
              listOf(CaptionLine(Speaker.USER, "Kolik mám na účtu?"), app("Na účtu máte dvacet čtyři tisíc tři sta osmnáct korun."))),
      "11_volam" to ProjectorUi(FlowState.CallingContact("Lence"), listOf(CaptionLine(Speaker.USER, "Ano."), app("Volám Lence."))),
      "12_chyba" to ProjectorUi(FlowState.Failed("Nic jsem nenašla."), listOf(app("Nic jsem nenašla. Zkuste to znovu."))),
  )
}

/** Projektor na šířku (1920×1080). */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w960dp-h540dp-land-xhdpi")
class DemoProjector {
  @get:Rule val rule = createComposeRule()

  private fun vm(s: DemoData.Scenario): MainViewModel =
      newVm().also { vm ->
        vm.completeOnboarding()
        vm.update {
          it.copy(camera = CameraMode.PHONE_SAMPLE, scenario = s, realQrReader = false, voice = false,
              biometric = false, morningBriefing = false, payViaCsas = false, demoMode = true)
        }
        idle()
      }

  private fun waitFor(vm: MainViewModel, ok: (FlowState) -> Boolean) {
    val end = System.currentTimeMillis() + 15_000
    while (System.currentTimeMillis() < end && !ok(vm.flow.value.state.value)) {
      idle(100)
      Thread.sleep(40)
    }
    repeat(4) { idle(250); rule.waitForIdle() }
  }

  @Test fun idleScreen() {
    val vm = vm(DemoData.Scenario.O2)
    rule.setShotContent { MainScreen(vm, fakeCallbacks()) }
    rule.shot("demo_01_klid")
  }

  @Test fun warned() {
    val vm = vm(DemoData.Scenario.PARKING_SCAM)
    rule.setShotContent { MainScreen(vm, fakeCallbacks()) }
    vm.onTap()
    waitFor(vm) { it is FlowState.Warned }
    rule.shot("demo_02_platba_zastavena")
  }

  @Test fun done() {
    val vm = vm(DemoData.Scenario.O2)
    rule.setShotContent { MainScreen(vm, fakeCallbacks()) }
    vm.onTap()
    waitFor(vm) { it is FlowState.Asking }
    rule.shot("demo_03_otazka")
    vm.answer(VoiceIntent.YES)
    waitFor(vm) { it is FlowState.Done }
    rule.shot("demo_04_zaplaceno")
  }

  @Test fun allStates() {
    var ui by androidx.compose.runtime.mutableStateOf(stateShots().first().second)
    rule.setShotContent { ProjectorScreen(ui, ProjectorActions()) }
    for ((name, s) in stateShots()) {
      ui = s
      rule.shot("projektor_$name")
    }
  }
}

/** Záloha: telefon na výšku (Pixel). PLATBA ZASTAVENA se nesmí useknout. */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w411dp-h914dp-port-xxhdpi")
class DemoProjectorPortrait {
  @get:Rule val rule = createComposeRule()

  @Test fun allStates() {
    var ui by androidx.compose.runtime.mutableStateOf(stateShots().first().second)
    rule.setShotContent { ProjectorScreen(ui, ProjectorActions()) }
    for ((name, s) in stateShots()) {
      ui = s
      rule.shot("projektor_vysku_$name")
    }
  }
}
