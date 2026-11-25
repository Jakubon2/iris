package cz.druheoci.ui

import android.view.KeyEvent
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.invisibleToUser
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import cz.druheoci.flow.MainViewModel

/**
 * Skrytý ovladač dema (pojistka na pódium, porota ho nevidí):
 * dlouhý stisk levého horního rohu = Ano, pravého horního = Ne.
 * Hlasitost nahoru/dolů v demo režimu = Ano/Ne přes [DemoKeys.handle] (volá MainActivity.onKeyDown).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun BoxScope.HiddenDemoCorners(vm: MainViewModel) {
  val haptic = LocalHapticFeedback.current
  @Composable
  fun corner(align: Alignment, action: () -> Unit) {
    Box(
        Modifier.align(align)
            .size(88.dp)
            .semantics { invisibleToUser() }
            .combinedClickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {},
                onLongClick = {
                  haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                  action()
                },
            ))
  }
  corner(Alignment.TopStart) { Bridge.yes(vm) }
  corner(Alignment.TopEnd) { Bridge.no(vm) }
}

/** Hardwarová tlačítka hlasitosti v demo režimu: nahoru = Ano, dolů = Ne. Vrací true = událost spotřebována. */
object DemoKeys {
  fun handle(keyCode: Int, vm: MainViewModel): Boolean {
    if (!vm.settings.value.demoMode) return false
    return when (keyCode) {
      KeyEvent.KEYCODE_VOLUME_UP -> {
        Bridge.yes(vm)
        true
      }
      KeyEvent.KEYCODE_VOLUME_DOWN -> {
        Bridge.no(vm)
        true
      }
      else -> false
    }
  }
}

/** Modifier pro titulek „Druhé oči“: dvojklik = spustit (jako ťuknutí na brýle). */
@OptIn(ExperimentalFoundationApi::class)
fun Modifier.demoDoubleTapStart(vm: MainViewModel): Modifier =
    this.combinedClickable(
        interactionSource = MutableInteractionSource(),
        indication = null,
        onClick = {},
        onDoubleClick = { Bridge.tap(vm) },
    )
