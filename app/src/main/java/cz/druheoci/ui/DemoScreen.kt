package cz.druheoci.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import cz.druheoci.core.FlowState
import cz.druheoci.flow.MainViewModel
import cz.druheoci.ui.theme.DemoAccent
import cz.druheoci.ui.theme.DemoBackground
import cz.druheoci.ui.theme.DruheOciTheme
import cz.druheoci.voice.ListenState
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flatMapLatest

/** Projektor: velký výsledek nahoře, karta platby a titulky. Porota musí vidět, co se stalo. */
@OptIn(ExperimentalCoroutinesApi::class)
@Composable
fun DemoScreen(vm: MainViewModel) {
  val profile by vm.profile.collectAsState()
  val running by vm.running.collectAsState()
  val stateFlow = remember(vm) { vm.flow.flatMapLatest { it.state } }
  val captionsFlow = remember(vm) { vm.flow.flatMapLatest { it.captions } }
  val state by stateFlow.collectAsState(initial = FlowState.Idle)
  val captions by captionsFlow.collectAsState(initial = emptyList())
  val listen by vm.listenState.collectAsState()
  val partial by vm.partialText.collectAsState()

  DruheOciTheme(largeText = true, dark = true) {
    Box(Modifier.fillMaxSize().background(DemoBackground).safeDrawingPadding()) {
      Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        val banner: Pair<String, Color>? =
            when (state) {
              is FlowState.Warned -> "PLATBA ZASTAVENA" to Color(0xFFC62828)
              is FlowState.Done -> "ZAPLACENO" to Color(0xFF1B7F3F)
              is FlowState.Reported -> "PODVOD NAHLÁŠEN" to Color(0xFF1B7F3F)
              else -> null
            }
        banner?.let { (text, color) ->
          Box(Modifier.fillMaxWidth().background(color).padding(vertical = 22.dp, horizontal = 28.dp)) {
            Text(
                text,
                color = Color.White,
                style = MaterialTheme.typography.displayLarge,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive },
            )
          }
        }
        val spoken = Bridge.spoken(state)
        // Na projektoru (na šířku) dva sloupce: vlevo výsledek, vpravo titulky.
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth()) {
          val wide = maxWidth > 720.dp
          val left: @Composable () -> Unit = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
              EyesMark(DemoAccent, 36.dp)
              Text(
                  "Druhé oči",
                  color = DemoAccent,
                  style = MaterialTheme.typography.headlineLarge,
                  modifier = Modifier.demoDoubleTapStart(vm),
              )
            }
            ListenIndicator(listen == ListenState.LISTENING, listen == ListenState.PREPARING, partial, null)
            if (spoken != null) SpokenCard(spoken.first, spoken.second, dark = true)
            else if (state !is FlowState.Idle) StateCard(cardModel(state, profile.contactDative, profile.feminine), big = true)
            if (state is FlowState.Asking) AnswerButtons(vm::answer, big = false)
          }
          val right: @Composable () -> Unit = {
            if (captions.isEmpty()) Text("Ťukněte na brýle…", color = Color(0xFFCFD8DC), style = MaterialTheme.typography.displaySmall)
            Captions(captions, profile.userName, dark = true, big = true)
          }
          if (wide) {
            Row(Modifier.padding(28.dp), horizontalArrangement = Arrangement.spacedBy(32.dp)) {
              Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(20.dp)) { left() }
              Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(20.dp)) { right() }
            }
          } else {
            Column(Modifier.padding(28.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
              left()
              right()
            }
          }
        }
        Spacer(Modifier.height(80.dp))
      }
      HiddenDemoCorners(vm)
      Row(Modifier.align(Alignment.BottomEnd).padding(16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        TextButton(onClick = { cz.druheoci.ui.concept.ConceptNav.open = true }, modifier = Modifier.defaultMinSize(minHeight = 48.dp)) {
          Text("Koncept v bance", color = Color(0xFFCFD8DC))
        }
        TextButton(onClick = { vm.update { it.copy(demoMode = false) } }, modifier = Modifier.defaultMinSize(minHeight = 48.dp)) {
          Text("Ukončit demo", color = Color(0xFFCFD8DC))
        }
        Button(
            onClick = { if (running) vm.stop() else Bridge.tap(vm) },
            modifier = Modifier.defaultMinSize(minHeight = 48.dp),
            colors = ButtonDefaults.buttonColors(containerColor = DemoAccent, contentColor = DemoBackground),
        ) {
          Text(if (running) "Zastavit" else "Spustit")
        }
      }
    }
  }
}
