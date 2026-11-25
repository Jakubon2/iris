package cz.druheoci.ui

import android.util.Log
import cz.druheoci.core.FlowState
import cz.druheoci.core.VoiceIntent
import cz.druheoci.flow.MainViewModel
import cz.druheoci.flow.Settings
import kotlinx.coroutines.flow.StateFlow

/**
 * Most mezi UI a novým API ve ViewModelu / core (chytré ťuknutí, gesta, ranní přehled, FlowState.Spoken,
 * limit plateb hlasem, služba na pozadí). UI volá jen tohle; když nové API ještě neexistuje,
 * použije se rozumná náhrada, takže build i demo fungují v každém stavu.
 */
object Bridge {
  private const val TAG = "DruheOci"

  /** 1× ťuknutí: podívat se nebo se zeptat (vm.onTap – chytré ťuknutí). */
  fun tap(vm: MainViewModel) = vm.onTap()

  /** 2× ťuknutí: zopakovat / zeptat se banky. Náhrada: zeptat se banky. */
  fun doubleTap(vm: MainViewModel) {
    if (!call(vm, "onDoubleTap")) vm.askBank()
  }

  /** 3× ťuknutí: zrušit. Náhrada: stop. */
  fun tripleTap(vm: MainViewModel) {
    if (!call(vm, "onTripleTap")) vm.stop()
  }

  /** Ranní přehled. Bez nového API: dotaz na banku (zůstatek). */
  fun briefing(vm: MainViewModel) {
    if (!call(vm, "briefingNow")) vm.askBank()
  }

  fun hasBriefing(vm: MainViewModel): Boolean = has(vm, "briefingNow")

  /** FlowState.Spoken(title, text) → (title, text), jinak null. */
  fun spoken(state: FlowState): Pair<String, String>? {
    if (state::class.java.simpleName != "Spoken") return null
    return runCatching {
          val c = state::class.java
          (c.getMethod("getTitle").invoke(state) as String) to (c.getMethod("getText").invoke(state) as String)
        }
        .getOrNull()
  }

  /** Limit plateb hlasem bez otisku v Kč (0 = vypnuto); null = funkce ve ViewModelu zatím není. */
  fun voiceLimit(s: Settings): Int? =
      runCatching { s::class.java.getMethod("getVoiceOnlyLimitKc").invoke(s) as Int }.getOrNull()

  fun setVoiceLimit(vm: MainViewModel, kc: Int) {
    vm.update { s ->
      runCatching {
            // data class copy přes konstruktor: zkopírovat všechny komponenty a nahradit jednu.
            val c = s::class.java
            val fields = c.declaredFields.filter { !java.lang.reflect.Modifier.isStatic(it.modifiers) }
            val ctor = c.declaredConstructors.first { it.parameterCount == fields.size }
            val args =
                fields.map { f ->
                  f.isAccessible = true
                  if (f.name == "voiceOnlyLimitKc") kc else f.get(s)
                }
            ctor.newInstance(*args.toTypedArray()) as Settings
          }
          .getOrElse {
            Log.w(TAG, "limit plateb hlasem zatím nejde nastavit: ${it.javaClass.simpleName}")
            s
          }
    }
  }

  /** Stav služby na pozadí, pokud ji ViewModel vystavuje (`serviceRunning`/`backgroundService`). */
  @Suppress("UNCHECKED_CAST")
  fun serviceState(vm: MainViewModel): StateFlow<Boolean>? =
      listOf("getServiceRunning", "getBackgroundService", "getBackgroundRunning").firstNotNullOfOrNull { name ->
        runCatching { vm::class.java.getMethod(name).invoke(vm) as? StateFlow<Boolean> }.getOrNull()
      }

  /** Skrytý ovladač dema. */
  fun yes(vm: MainViewModel) = vm.answer(VoiceIntent.YES)

  fun no(vm: MainViewModel) = vm.answer(VoiceIntent.NO)

  private fun has(vm: MainViewModel, name: String) = runCatching { vm::class.java.getMethod(name) }.isSuccess

  private fun call(vm: MainViewModel, name: String): Boolean =
      runCatching { vm::class.java.getMethod(name).invoke(vm) }.isSuccess
}
