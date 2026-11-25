package cz.druheoci.ui

import cz.druheoci.core.FlowState
import cz.druheoci.core.VoiceIntent
import cz.druheoci.flow.MainViewModel
import cz.druheoci.flow.Settings
import kotlinx.coroutines.flow.StateFlow

/** Tenká vrstva mezi UI a ViewModelem (přímá volání, bezpečné i pro R8). */
object Bridge {
  fun tap(vm: MainViewModel) = vm.onTap()

  fun doubleTap(vm: MainViewModel) = vm.onDoubleTap()

  fun tripleTap(vm: MainViewModel) = vm.onTripleTap()

  fun briefing(vm: MainViewModel) = vm.briefingNow()

  fun hasBriefing(@Suppress("UNUSED_PARAMETER") vm: MainViewModel): Boolean = true

  fun spoken(state: FlowState): Pair<String, String>? = (state as? FlowState.Spoken)?.let { it.title to it.text }

  fun voiceLimit(s: Settings): Int? = s.voiceOnlyLimitKc

  fun setVoiceLimit(vm: MainViewModel, kc: Int) = vm.update { it.copy(voiceOnlyLimitKc = kc) }

  fun serviceState(vm: MainViewModel): StateFlow<Boolean>? = vm.serviceRunning

  fun yes(vm: MainViewModel) = vm.answer(VoiceIntent.YES)

  fun no(vm: MainViewModel) = vm.answer(VoiceIntent.NO)
}
