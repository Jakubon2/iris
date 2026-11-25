package cz.druheoci.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cz.druheoci.core.CaptionLine
import cz.druheoci.core.Czech
import cz.druheoci.core.FlowState
import cz.druheoci.core.Iban
import cz.druheoci.core.PaymentRequest
import cz.druheoci.core.RiskAssessment
import cz.druheoci.core.RiskLevel
import cz.druheoci.core.Speaker
import cz.druheoci.core.VoiceIntent
import cz.druheoci.core.fake.DemoData
import cz.druheoci.flow.CameraMode
import cz.druheoci.flow.MainViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flatMapLatest

private val Green = Color(0xFF1D7A3E)
private val Orange = Color(0xFF9A5A00)
private val Red = Color(0xFFB3261E)

@OptIn(ExperimentalCoroutinesApi::class)
@Composable
fun MainScreen(vm: MainViewModel, onRegisterGlasses: () -> Unit, onConnectGlasses: () -> Unit) {
  val settings by vm.settings.collectAsState()
  val running by vm.running.collectAsState()
  // Tok se při změně nastavení sestaví znovu, proto flatMapLatest.
  val stateFlow = remember(vm) { vm.flow.flatMapLatest { it.state } }
  val captionsFlow = remember(vm) { vm.flow.flatMapLatest { it.captions } }
  val state by stateFlow.collectAsState(initial = FlowState.Idle)
  val captions by captionsFlow.collectAsState(initial = emptyList())

  MaterialTheme {
    if (settings.demoMode) {
      DemoScreen(
          captions = captions,
          state = state,
          running = running,
          onTap = { if (running) vm.stop() else vm.button.tap() },
          onAnswer = vm::answer,
          onExit = { vm.update { it.copy(demoMode = false) } },
      )
    } else {
      Surface(Modifier.fillMaxSize()) {
        Column(
            Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
          Text("Druhé oči", fontSize = 30.sp, fontWeight = FontWeight.ExtraBold)
          StatusBlock(vm)
          Button(
              onClick = { if (running) vm.stop() else vm.button.tap() },
              modifier = Modifier.fillMaxWidth().height(96.dp),
              shape = RoundedCornerShape(20.dp),
              colors = ButtonDefaults.buttonColors(containerColor = if (running) Red else MaterialTheme.colorScheme.primary),
          ) {
            Text(if (running) "Zastavit" else "Spustit (ťuknutí)", fontSize = 24.sp, fontWeight = FontWeight.Bold)
          }
          StateCard(state)
          if (state is FlowState.Asking) AnswerButtons(vm::answer, big = true)
          Captions(captions, dark = false)
          SettingsBlock(vm, onRegisterGlasses, onConnectGlasses)
        }
      }
    }
  }
}

@Composable
private fun StatusBlock(vm: MainViewModel) {
  val glasses by vm.glasses.state.collectAsState()
  val error by vm.glasses.lastError.collectAsState()
  val voice by vm.voiceStatus.collectAsState()
  Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
    Text("Brýle: ${glassesLabel(glasses)}", style = MaterialTheme.typography.bodyMedium)
    error?.let { Text(it, color = Red, style = MaterialTheme.typography.bodySmall) }
    Text(voice, style = MaterialTheme.typography.bodySmall)
  }
}

private fun glassesLabel(s: cz.druheoci.core.GlassesState) =
    when (s) {
      cz.druheoci.core.GlassesState.NOT_REGISTERED -> "nezaregistrováno v Meta AI"
      cz.druheoci.core.GlassesState.REGISTERING -> "registruji…"
      cz.druheoci.core.GlassesState.NO_PERMISSION -> "chybí povolení kamery"
      cz.druheoci.core.GlassesState.CONNECTING -> "připojuji…"
      cz.druheoci.core.GlassesState.READY -> "připojeno"
      cz.druheoci.core.GlassesState.ERROR -> "chyba"
    }

@Composable
private fun StateCard(state: FlowState) {
  val (title, req, risk) =
      when (state) {
        FlowState.Idle -> Triple("Připraveno. Ťukněte a podívejte se na QR kód.", null, null)
        FlowState.Listening -> Triple("Poslouchám…", null, null)
        FlowState.Capturing -> Triple("Fotím…", null, null)
        is FlowState.Assessed -> Triple("Kontroluji příjemce", state.request, state.risk)
        is FlowState.Asking -> Triple("Čekám na odpověď", state.request, state.risk)
        is FlowState.AwaitingBiometric -> Triple("Přiložte prst", state.request, null)
        is FlowState.Paying -> Triple("Platím…", state.request, null)
        is FlowState.Done -> Triple("Zaplaceno · ${state.transactionId}", state.request, null)
        is FlowState.Warned -> Triple("Platba zastavena Strážcem", state.request, null)
        FlowState.Cancelled -> Triple("Zrušeno", null, null)
        is FlowState.Failed -> Triple(state.message, null, null)
      }
  val container =
      when (state) {
        is FlowState.Done -> Green.copy(alpha = 0.15f)
        is FlowState.Warned, is FlowState.Failed -> Red.copy(alpha = 0.12f)
        else -> MaterialTheme.colorScheme.surfaceVariant
      }
  Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = container)) {
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
      Text(title, fontWeight = FontWeight.SemiBold, fontSize = 18.sp)
      if (req != null) PaymentInfo(req)
      if (risk != null) RiskChip(risk)
      if (state is FlowState.Warned) RiskChip(null, reported = true)
    }
  }
}

@Composable
private fun PaymentInfo(req: PaymentRequest) {
  Text(Czech.amountForDisplay(req.amountMinor ?: 0, req.currency), fontSize = 32.sp, fontWeight = FontWeight.Bold)
  Text(req.recipientName?.let { "$it (jméno z QR, neověřené)" } ?: "Příjemce neuveden")
  Text("Účet končící ${Iban.last4(req.iban)}" + (req.variableSymbol?.let { " · VS $it" } ?: ""))
}

@Composable
private fun RiskChip(risk: RiskAssessment?, reported: Boolean = false) {
  val level = if (reported) RiskLevel.REPORTED else risk?.level ?: return
  val (label, color) =
      when (level) {
        RiskLevel.KNOWN -> (if (risk?.paidMonthly == true) "Známý příjemce · platíte měsíčně" else "Známý příjemce") to Green
        RiskLevel.NEW_RECIPIENT -> "Nový příjemce" to Orange
        RiskLevel.UNUSUAL_AMOUNT -> "Neobvyklá částka" to Orange
        RiskLevel.DUPLICATE -> "Už zaplaceno" to Orange
        RiskLevel.REPORTED -> "Nahlášený účet · neplatit" to Red
      }
  Box(Modifier.background(color.copy(alpha = 0.15f), RoundedCornerShape(50)).padding(horizontal = 12.dp, vertical = 4.dp)) {
    Text(label, color = color, fontWeight = FontWeight.SemiBold)
  }
}

@Composable
private fun AnswerButtons(onAnswer: (VoiceIntent) -> Unit, big: Boolean) {
  val h = if (big) 72.dp else 56.dp
  Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
    Button(
        onClick = { onAnswer(VoiceIntent.YES) },
        modifier = Modifier.weight(1f).height(h),
        colors = ButtonDefaults.buttonColors(containerColor = Green),
    ) {
      Text("Ano", fontSize = 22.sp)
    }
    Button(
        onClick = { onAnswer(VoiceIntent.NO) },
        modifier = Modifier.weight(1f).height(h),
        colors = ButtonDefaults.buttonColors(containerColor = Red),
    ) {
      Text("Ne", fontSize = 22.sp)
    }
  }
}

@Composable
private fun Captions(lines: List<CaptionLine>, dark: Boolean, big: Boolean = false) {
  val base = if (dark) Color.White else MaterialTheme.colorScheme.onSurface
  val muted = if (dark) Color(0xFFB0BEC5) else MaterialTheme.colorScheme.onSurfaceVariant
  val size = if (big) 30.sp else 16.sp
  Column(verticalArrangement = Arrangement.spacedBy(if (big) 14.dp else 6.dp)) {
    for (line in lines) {
      val who = if (line.speaker == Speaker.APP) "Druhé oči" else "Marie"
      val color =
          when {
            line.warning -> if (dark) Color(0xFFFF8A80) else Red
            line.speaker == Speaker.USER -> muted
            else -> base
          }
      Text("$who: ${line.text}", color = color, fontSize = size, lineHeight = size * 1.25f)
    }
  }
}

@Composable
private fun SettingsBlock(vm: MainViewModel, onRegisterGlasses: () -> Unit, onConnectGlasses: () -> Unit) {
  val s by vm.settings.collectAsState()
  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Spacer(Modifier.height(8.dp))
    Text("Nastavení", fontWeight = FontWeight.Bold, fontSize = 20.sp)
    Text("Kamera", style = MaterialTheme.typography.labelLarge)
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
      CameraMode.entries.forEach { m ->
        FilterChip(selected = s.camera == m, onClick = { vm.update { it.copy(camera = m) } }, label = { Text(m.label) })
      }
    }
    if (s.camera == CameraMode.GLASSES) {
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = onRegisterGlasses) { Text("Zaregistrovat v Meta AI") }
        Button(onClick = onConnectGlasses) { Text("Připojit brýle") }
      }
    }
    if (s.camera == CameraMode.MOCK_GLASSES) Button(onClick = onConnectGlasses) { Text("Připojit brýle") }
    Text("Scénář (vzorový obrázek a simulované brýle)", style = MaterialTheme.typography.labelLarge)
    DemoData.Scenario.entries.forEach { sc ->
      FilterChip(
          selected = s.scenario == sc,
          onClick = { vm.update { it.copy(scenario = sc) } },
          label = { Text(sc.title) },
      )
    }
    Toggle("Číst QR z fotky (ML Kit)", s.realQrReader) { v -> vm.update { it.copy(realQrReader = v) } }
    Toggle("Hlas (TTS a rozpoznávání)", s.voice) { v -> vm.update { it.copy(voice = v) } }
    Toggle("Otisk prstu", s.biometric) { v -> vm.update { it.copy(biometric = v) } }
    Toggle("Demo režim (titulky pro projektor)", s.demoMode) { v -> vm.update { it.copy(demoMode = v) } }
    Text(
        "Prototyp. Banka je vždy falešná, nikdy se neplatí skutečné peníze.",
        style = MaterialTheme.typography.bodySmall,
    )
  }
}

@Composable
private fun Toggle(label: String, value: Boolean, onChange: (Boolean) -> Unit) {
  Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
    Text(label, Modifier.weight(1f))
    Switch(checked = value, onCheckedChange = onChange)
  }
}

@Composable
private fun DemoScreen(
    captions: List<CaptionLine>,
    state: FlowState,
    running: Boolean,
    onTap: () -> Unit,
    onAnswer: (VoiceIntent) -> Unit,
    onExit: () -> Unit,
) {
  Box(Modifier.fillMaxSize().background(Color(0xFF0F1716)).safeDrawingPadding().padding(24.dp)) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(16.dp)) {
      Text("Druhé oči", color = Color(0xFF5CC8BC), fontSize = 22.sp, fontWeight = FontWeight.Bold)
      if (captions.isEmpty()) Text("Ťukněte na brýle…", color = Color(0xFFB0BEC5), fontSize = 30.sp)
      Captions(captions, dark = true, big = true)
      if (state is FlowState.Asking) AnswerButtons(onAnswer, big = false)
    }
    Row(Modifier.align(Alignment.BottomEnd), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      TextButton(onClick = onExit) { Text("Ukončit demo", color = Color(0xFFB0BEC5)) }
      Button(onClick = onTap) { Text(if (running) "Zastavit" else "Spustit") }
    }
  }
}
