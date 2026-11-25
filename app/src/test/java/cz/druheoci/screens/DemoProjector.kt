package cz.druheoci.screens

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import cz.druheoci.core.FlowState
import cz.druheoci.core.VoiceIntent
import cz.druheoci.core.fake.DemoData
import cz.druheoci.flow.CameraMode
import cz.druheoci.flow.MainViewModel
import cz.druheoci.ui.MainScreen
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Demo obrazovka pro projektor (1920×1080). */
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
    rule.setContent { MainScreen(vm, fakeCallbacks()) }
    rule.shot("demo_01_klid")
  }

  @Test fun warned() {
    val vm = vm(DemoData.Scenario.PARKING_SCAM)
    rule.setContent { MainScreen(vm, fakeCallbacks()) }
    vm.onTap()
    waitFor(vm) { it is FlowState.Warned }
    rule.shot("demo_02_platba_zastavena")
  }

  @Test fun done() {
    val vm = vm(DemoData.Scenario.O2)
    rule.setContent { MainScreen(vm, fakeCallbacks()) }
    vm.onTap()
    waitFor(vm) { it is FlowState.Asking }
    rule.shot("demo_03_otazka")
    vm.answer(VoiceIntent.YES)
    waitFor(vm) { it is FlowState.Done }
    rule.shot("demo_04_zaplaceno")
  }
}
