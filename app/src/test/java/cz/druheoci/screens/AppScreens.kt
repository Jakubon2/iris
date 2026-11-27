package cz.druheoci.screens

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import cz.druheoci.core.VoiceIntent
import cz.druheoci.core.fake.DemoData
import cz.druheoci.flow.CameraMode
import cz.druheoci.flow.MainViewModel
import cz.druheoci.history.EventType
import cz.druheoci.history.HistoryEvent
import cz.druheoci.ui.MainScreen
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * Snímky obrazovek se skutečným ViewModelem a demo daty (bez hardwaru, bez sítě rozhodující pro vzhled).
 * Spuštění: ./gradlew :app:recordRoborazziDebug  → docs/screenshots/<varianta>_<obrazovka>.png
 */
abstract class AppScreens(private val variant: String) {
  @get:Rule val rule = createComposeRule()

  /** Demo nastavení: vzorový obrázek, falešná čtečka QR, tichý hlas (odpovídá se tlačítky), bez otisku. */
  private fun vm(scenario: DemoData.Scenario = DemoData.Scenario.O2, onboarded: Boolean = true): MainViewModel {
    val vm = newVm()
    if (onboarded) vm.completeOnboarding()
    vm.update {
      it.copy(
          camera = CameraMode.PHONE_SAMPLE,
          scenario = scenario,
          realQrReader = false,
          voice = false,
          biometric = false,
          morningBriefing = false,
          payViaCsas = false,
      )
    }
    idle()
    return vm
  }

  private fun show(vm: MainViewModel) {
    rule.setShotContent { MainScreen(vm, fakeCallbacks()) }
    rule.waitForIdle()
  }

  private fun shot(name: String) = rule.shot("${variant}_$name")

  private fun step(ms: Long) {
    repeat((ms / 250).toInt().coerceAtLeast(1)) {
      idle(250)
      rule.waitForIdle()
    }
  }

  /** Čeká (i na skutečný čas – Strážce se ptá veřejného API ČS na pozadí), až tok dojde do stavu. */
  private fun waitFor(vm: MainViewModel, wallMs: Long = 15_000, ok: (cz.druheoci.core.FlowState) -> Boolean) {
    val end = System.currentTimeMillis() + wallMs
    while (System.currentTimeMillis() < end && !ok(vm.flow.value.state.value)) {
      idle(100)
      Thread.sleep(40)
    }
    step(500)
  }

  @Test fun home() {
    show(vm())
    shot("01_domu")
  }

  /** Domů se souhrnem dne (dnešní platby z Přehledu). */
  @Test fun homeToday() {
    val vm = vm()
    val now = java.time.LocalDateTime.now().withHour(12)
    listOf(
            HistoryEvent(EventType.PAID, now.minusHours(2), 124_900, "O2", "7890"),
            HistoryEvent(EventType.STOPPED, now.minusHours(1), 8_000, "Parkování Praha", "2233", "Nahlášený účet"),
        )
        .forEach { runCatching { vm.historyStore.add(it) } }
    show(vm)
    shot("01b_domu_dnes")
  }

  /** Domů se zdrojem brýle, které nejsou připojené (stav jen v kartě Iris, zásah jedním řádkem). */
  @Test fun homeGlasses() {
    val vm = vm()
    vm.update { it.copy(camera = CameraMode.GLASSES) }
    idle()
    show(vm)
    step(500)
    shot("01c_domu_bryle")
  }

  @Test fun askingKnown() {
    val vm = vm(DemoData.Scenario.O2)
    show(vm)
    vm.onTap()
    waitFor(vm) { it is cz.druheoci.core.FlowState.Asking }
    shot("02_otazka_O2")
  }

  @Test fun warnedScam() {
    val vm = vm(DemoData.Scenario.PARKING_SCAM)
    show(vm)
    vm.onTap()
    waitFor(vm) { it is cz.druheoci.core.FlowState.Warned }
    shot("03_varovani_podvod")
  }

  @Test fun done() {
    val vm = vm(DemoData.Scenario.O2)
    show(vm)
    vm.onTap()
    waitFor(vm) { it is cz.druheoci.core.FlowState.Asking }
    vm.answer(VoiceIntent.YES)
    waitFor(vm) { it is cz.druheoci.core.FlowState.Done }
    shot("04_zaplaceno")
  }

  @Test fun briefing() {
    val vm = vm()
    show(vm)
    vm.briefingNow()
    waitFor(vm) { it is cz.druheoci.core.FlowState.Spoken }
    shot("05_ranni_prehled")
  }

  @Test fun onboarding() {
    val vm = vm(onboarded = false)
    show(vm)
    for (i in 1..7) {
      shot("06_pruvodce_$i")
      val next = if (i == 7) "Hotovo, začít" else "Pokračovat"
      if (i < 7) runCatching { rule.onNodeWithText(next).performClick() }
      rule.waitForIdle()
    }
  }

  @Test fun settings() {
    show(vm())
    rule.onNodeWithText("Nastavení").performClick()
    rule.waitForIdle()
    shot("07_nastaveni")
  }

  @Test fun history() {
    val vm = vm()
    val now = java.time.LocalDateTime.now()
    listOf(
            HistoryEvent(EventType.PAID, now.minusHours(1), 124_900, "O2", "7890"),
            HistoryEvent(EventType.STOPPED, now.minusMinutes(30), 8_000, "Parkování Praha", "2233", "Nahlášený účet"),
            HistoryEvent(EventType.BANK_QUESTION, now.minusMinutes(10), detail = "Na účtu máte dvacet tři tisíc čtyři sta korun."),
        )
        .forEach { runCatching { vm.historyStore.add(it) } }
    show(vm)
    rule.onNodeWithText("Aktivita").performClick()
    rule.waitForIdle()
    shot("08_prehled")
  }

  @Test fun stats() {
    val vm = vm()
    show(vm)
    cz.druheoci.ui.StatsNav.open = true
    rule.waitForIdle()
    shot("09_statistika")
    cz.druheoci.ui.StatsNav.open = false
  }

  @Test fun concept() {
    val vm = vm()
    show(vm)
    cz.druheoci.ui.concept.ConceptNav.open = true
    rule.waitForIdle()
    step(1_000)
    shot("10_koncept_prehled")
    runCatching { rule.onAllNodesWithText("Iris").onFirst().performClick() }
    rule.waitForIdle()
    shot("11_koncept_iris")
    runCatching { rule.onNodeWithText("Nastavení").performClick() }
    rule.waitForIdle()
    shot("12_koncept_nastaveni")
    cz.druheoci.ui.concept.ConceptNav.open = false
  }

  /** Karta „Co Iris umí“ na Domů (jen světlá varianta). */
  @Test fun tutorialCard() {
    org.junit.Assume.assumeTrue(variant == "light")
    show(vm())
    shot("13_vyuka_karta_domu")
  }

  /** Výuka, lekce 1 „Zaplatit složenku“ (jen světlá varianta). */
  @Test fun tutorialLesson1() {
    org.junit.Assume.assumeTrue(variant == "light")
    val vm = vm()
    cz.druheoci.ui.TutorialNav.open = true
    show(vm)
    step(500)
    shot("14_vyuka_lekce1")
    cz.druheoci.ui.TutorialNav.open = false
  }
}

@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w411dp-h923dp-420dpi")
class PhoneLight : AppScreens("light")

@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w411dp-h923dp-night-420dpi")
class PhoneDark : AppScreens("dark")

@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "w411dp-h923dp-420dpi", fontScale = 1.6f)
class PhoneLargeText : AppScreens("bigfont")
