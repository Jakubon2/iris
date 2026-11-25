package cz.druheoci.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cz.druheoci.core.CaptionLine
import cz.druheoci.core.Czech
import cz.druheoci.core.FlowState
import cz.druheoci.core.GlassesState
import cz.druheoci.core.Iban
import cz.druheoci.core.PastPayment
import cz.druheoci.core.PaymentRequest
import cz.druheoci.core.PaymentSource
import cz.druheoci.core.RiskAssessment
import cz.druheoci.core.RiskLevel
import cz.druheoci.core.Speaker
import cz.druheoci.core.Timing
import cz.druheoci.core.VoiceIntent
import cz.druheoci.core.fake.DemoData
import cz.druheoci.flow.CameraMode
import cz.druheoci.flow.MainViewModel
import java.time.LocalDate
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flatMapLatest

// Barvy s kontrastem ≥ 4.5:1 na bílém i na světlém podkladu karty (persona je slabozraká).
private val Green = Color(0xFF14612F)
private val Orange = Color(0xFF7A4500)
private val Red = Color(0xFF9B1C14)
private val Ink = Color(0xFF101817)
private val Accent = Color(0xFF0B5C55)

private const val CONTACT = "Lence"

private val AppColors =
    lightColorScheme(
        primary = Accent,
        onPrimary = Color.White,
        surface = Color.White,
        onSurface = Ink,
        surfaceVariant = Color(0xFFEAF0EF),
        onSurfaceVariant = Color(0xFF34423F),
    )

/** Stav pro UI: tok platby + simulovaný hovor spuštěný tlačítkem po skončení toku. */
private sealed interface Shown

@OptIn(ExperimentalCoroutinesApi::class)
@Composable
fun MainScreen(vm: MainViewModel, onRegisterGlasses: () -> Unit, onConnectGlasses: () -> Unit) {
  val settings by vm.settings.collectAsState()
  val running by vm.running.collectAsState()
  val calling by vm.calling.collectAsState()
  // Tok se při změně nastavení sestaví znovu, proto flatMapLatest.
  val stateFlow = remember(vm) { vm.flow.flatMapLatest { it.state } }
  val captionsFlow = remember(vm) { vm.flow.flatMapLatest { it.captions } }
  val flowState by stateFlow.collectAsState(initial = FlowState.Idle)
  val captions by captionsFlow.collectAsState(initial = emptyList())
  val state: FlowState = if (calling) FlowState.CallingContact(CONTACT) else flowState
  var csasLogin by remember { mutableStateOf(false) }
  val csasLoggedIn by (vm.csas?.loggedIn ?: remember { kotlinx.coroutines.flow.MutableStateFlow(false) }).collectAsState()

  MaterialTheme(colorScheme = AppColors) {
    val session = vm.csas
    val signUrl by vm.csasSignUrl.collectAsState()
    val pendingSign = signUrl
    if (pendingSign != null) {
      CsasSignScreen(url = pendingSign, onClose = vm::onCsasSignClosed)
    } else if (csasLogin && session != null) {
      CsasLoginScreen(
          session = session,
          onCode = {
            vm.onCsasCode(it)
            csasLogin = false
          },
          onClose = { csasLogin = false },
      )
    } else if (settings.demoMode) {
      DemoScreen(
          captions = captions,
          state = state,
          running = running,
          onTap = { if (running) vm.stop() else vm.button.tap() },
          onAnswer = vm::answer,
          onExit = { vm.update { it.copy(demoMode = false) } },
      )
    } else {
      Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
        Column(
            Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
          Text(
              "Druhé oči",
              fontSize = 30.sp,
              fontWeight = FontWeight.ExtraBold,
              color = Ink,
              modifier = Modifier.semantics { heading() },
          )
          GlassesLine(vm, settings.camera)
          if (session != null) {
            CsasConnectRow(session, csasLoggedIn) { csasLogin = true }
          } else {
            Text("Spořitelna: v tomto buildu chybí přihlašovací údaje (local.properties) – platí demo banka.", fontSize = 16.sp)
          }
          MainButton(running) { if (running) vm.stop() else vm.button.tap() }
          StateCard(state)
          Actions(state, vm)
          Captions(captions, dark = false)
          OutlinedButton(
              onClick = vm::askBank,
              modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 64.dp),
          ) {
            Text("Zeptat se banky: zůstatek a výdaje", fontSize = 20.sp, modifier = Modifier.padding(vertical = 8.dp))
          }
          DeveloperSection(vm, onRegisterGlasses, onConnectGlasses)
        }
      }
    }
  }
}

@Composable
private fun MainButton(running: Boolean, onClick: () -> Unit) {
  Button(
      onClick = onClick,
      modifier =
          Modifier.fillMaxWidth().defaultMinSize(minHeight = 120.dp).semantics {
            contentDescription =
                if (running) "Zastavit. Ukončí právě probíhající kontrolu nebo platbu."
                else "Spustit. Podívejte se na QR kód nebo fakturu, aplikace ji přečte a zkontroluje."
          },
      shape = RoundedCornerShape(24.dp),
      colors = ButtonDefaults.buttonColors(containerColor = if (running) Red else Accent),
  ) {
    Text(
        if (running) "Zastavit" else "Spustit",
        fontSize = 32.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(vertical = 12.dp),
    )
  }
}

@Composable
private fun GlassesLine(vm: MainViewModel, camera: CameraMode) {
  val glasses by vm.glasses.state.collectAsState()
  val error by vm.glasses.lastError.collectAsState()
  val text =
      when (camera) {
        CameraMode.PHONE_SAMPLE -> "Režim: vzorový obrázek (bez brýlí)"
        CameraMode.PHONE_CAMERA -> "Režim: kamera telefonu"
        CameraMode.MOCK_GLASSES -> "Simulované brýle: ${glassesLabel(glasses)}"
        CameraMode.GLASSES ->
            "Brýle: ${glassesLabel(glasses)}" +
                if (glasses != GlassesState.READY) ". Bez brýlí použiji kameru telefonu." else ""
      }
  Column(Modifier.semantics(mergeDescendants = true) {}, verticalArrangement = Arrangement.spacedBy(2.dp)) {
    Text(text, fontSize = 18.sp, color = Ink)
    if (camera == CameraMode.GLASSES || camera == CameraMode.MOCK_GLASSES) {
      error?.let { Text(it, color = Red, fontSize = 16.sp) }
    }
  }
}

private fun glassesLabel(s: GlassesState) =
    when (s) {
      GlassesState.NOT_REGISTERED -> "nezaregistrované v Meta AI"
      GlassesState.REGISTERING -> "registruji…"
      GlassesState.NO_PERMISSION -> "chybí povolení kamery"
      GlassesState.CONNECTING -> "připojuji…"
      GlassesState.READY -> "připojené"
      GlassesState.ERROR -> "chyba"
    }

private data class CardModel(
    val title: String,
    val request: PaymentRequest? = null,
    val risk: RiskAssessment? = null,
    val tone: CardTone = CardTone.NEUTRAL,
    val body: String? = null,
)

private enum class CardTone { NEUTRAL, OK, WARN, DANGER }

private fun cardModel(state: FlowState): CardModel =
    when (state) {
      FlowState.Idle -> CardModel("Připraveno. Stiskněte Spustit a podívejte se na QR kód nebo fakturu.")
      FlowState.Listening -> CardModel("Poslouchám…")
      FlowState.Capturing -> CardModel("Dívám se…")
      is FlowState.Assessed -> CardModel("Kontroluji příjemce…", state.request, state.risk, toneOf(state.risk))
      is FlowState.Asking ->
          CardModel(
              if (state.buttonsOnly) "Odpovězte tlačítkem Ano nebo Ne" else "Zaplatit? Řekněte ano, nebo ne.",
              state.request,
              state.risk,
              toneOf(state.risk),
          )
      is FlowState.AwaitingBiometric -> CardModel("Přiložte prst k senzoru", state.request)
      is FlowState.Paying -> CardModel("Platím…", state.request)
      is FlowState.AwaitingBankSignature -> CardModel("Potvrďte platbu v Georgi", state.request)
      is FlowState.Done -> CardModel("Zaplaceno", state.request, tone = CardTone.OK, body = "Doklad ${state.transactionId}")
      is FlowState.Warned ->
          CardModel(
              "Platba zastavena",
              state.request,
              tone = CardTone.DANGER,
              body = "Tomuto účtu jste nikdy neplatila a jiní klienti ho nahlásili jako podvodný.",
          )
      is FlowState.Reported ->
          CardModel("Podvod nahlášen. Děkujeme.", state.request, tone = CardTone.OK, body = "Tento účet Strážce příště zastaví hned.")
      is FlowState.CallingContact -> CardModel("Volám ${state.name}…", tone = CardTone.OK)
      is FlowState.BankAnswer -> CardModel(state.text, body = "Zdroj: ${state.sourceLabel}")
      FlowState.Cancelled -> CardModel("Zrušeno. Nic se nezaplatilo.")
      is FlowState.Failed -> CardModel(state.message, tone = CardTone.WARN)
      else -> CardModel("…")
    }

private fun toneOf(risk: RiskAssessment): CardTone =
    when (risk.level) {
      RiskLevel.KNOWN -> CardTone.OK
      RiskLevel.NEW_RECIPIENT, RiskLevel.UNUSUAL_AMOUNT, RiskLevel.DUPLICATE -> CardTone.WARN
      RiskLevel.REPORTED -> CardTone.DANGER
    }

@Composable
private fun StateCard(state: FlowState, big: Boolean = false) {
  val m = cardModel(state)
  val (container, border) =
      when (m.tone) {
        CardTone.OK -> Color(0xFFE3F3E8) to Green
        CardTone.WARN -> Color(0xFFFFF1DC) to Orange
        CardTone.DANGER -> Color(0xFFFDE4E1) to Red
        CardTone.NEUTRAL -> MaterialTheme.colorScheme.surfaceVariant to Ink
      }
  val live = if (m.tone == CardTone.DANGER) LiveRegionMode.Assertive else LiveRegionMode.Polite
  Card(
      Modifier.fillMaxWidth().semantics(mergeDescendants = true) { liveRegion = live },
      colors = CardDefaults.cardColors(containerColor = container),
  ) {
    Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Text(
          m.title,
          fontWeight = FontWeight.Bold,
          fontSize = if (big) 40.sp else 24.sp,
          lineHeight = if (big) 46.sp else 30.sp,
          color = if (m.tone == CardTone.NEUTRAL) Ink else border,
      )
      m.request?.let { PaymentInfo(it, big) }
      m.risk?.let { RiskChip(it, big) }
      m.risk?.verified?.let { Chip("Ověřený transparentní účet: ${it.name}", Green, big) }
      m.request?.takeIf { it.source == PaymentSource.INVOICE_TEXT }?.let {
        Chip("Přečteno z textu faktury – zkontrolujte údaje", Orange, big)
      }
      m.body?.let { Text(it, fontSize = if (big) 28.sp else 18.sp, color = Ink) }
    }
  }
}

@Composable
private fun PaymentInfo(req: PaymentRequest, big: Boolean) {
  val amount = Czech.amountForDisplay(req.amountMinor ?: 0, req.currency)
  Text(
      amount,
      fontSize = if (big) 64.sp else 40.sp,
      fontWeight = FontWeight.ExtraBold,
      color = Ink,
      modifier = Modifier.semantics { contentDescription = Czech.amount(req.amountMinor ?: 0, req.currency) },
  )
  Text(
      req.recipientName?.let { "$it (jméno z dokladu, banka ho neověřuje)" } ?: "Příjemce neuveden",
      fontSize = if (big) 30.sp else 20.sp,
      color = Ink,
  )
  val last4 = Iban.last4(req.iban)
  Text(
      "Účet končící $last4" + (req.variableSymbol?.let { " · VS $it" } ?: ""),
      fontSize = if (big) 26.sp else 18.sp,
      color = Ink,
      modifier =
          Modifier.semantics {
            contentDescription =
                "Účet končící ${Czech.digits(last4)}" + (req.variableSymbol?.let { ", variabilní symbol ${Czech.digits(it)}" } ?: "")
          },
  )
}

@Composable
private fun RiskChip(risk: RiskAssessment, big: Boolean) {
  val (label, color) =
      when (risk.level) {
        RiskLevel.KNOWN -> (if (risk.paidMonthly) "Strážce: známý příjemce, platíte měsíčně" else "Strážce: známý příjemce") to Green
        RiskLevel.NEW_RECIPIENT -> "Strážce: nový příjemce" to Orange
        RiskLevel.UNUSUAL_AMOUNT ->
            "Strážce: neobvyklá částka" +
                (risk.typicalAmountMinor?.let { ", obvykle ${Czech.amountForDisplay(it)}" } ?: "") to Orange
        RiskLevel.DUPLICATE -> "Strážce: už zaplaceno ${whenPaid(risk.duplicateOf)}" to Orange
        RiskLevel.REPORTED -> "Strážce: nahlášený účet, neplatit" to Red
      }
  Chip(label, color, big)
}

private fun whenPaid(p: PastPayment?): String {
  p ?: return ""
  val today = LocalDate.now()
  val day =
      when (p.date) {
        today -> "dnes"
        today.minusDays(1) -> "včera"
        else -> "${p.date.dayOfMonth}. ${p.date.monthValue}."
      }
  val time = p.time?.let { " v %d:%02d".format(it.hour, it.minute) } ?: ""
  return day + time
}

@Composable
private fun Chip(label: String, color: Color, big: Boolean) {
  Box(
      Modifier.background(color.copy(alpha = 0.14f), RoundedCornerShape(50))
          .padding(horizontal = 14.dp, vertical = 6.dp)) {
        Text(label, color = color, fontWeight = FontWeight.Bold, fontSize = if (big) 26.sp else 17.sp)
      }
}

/** Tlačítka podle stavu: Ano/Ne při otázce; po varování Zavolat a Nahlásit. */
@Composable
private fun Actions(state: FlowState, vm: MainViewModel) {
  when (state) {
    is FlowState.Asking -> AnswerButtons(vm::answer)
    is FlowState.Warned -> WarnedButtons(vm::callContact, vm::reportFraud)
    else -> Unit
  }
}

@Composable
private fun AnswerButtons(onAnswer: (VoiceIntent) -> Unit, big: Boolean = true) {
  val minH = if (big) 88.dp else 64.dp
  val size = if (big) 30.sp else 24.sp
  Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
    Button(
        onClick = { onAnswer(VoiceIntent.YES) },
        modifier =
            Modifier.weight(1f).defaultMinSize(minHeight = minH).semantics {
              contentDescription = "Ano, zaplatit. Potom potvrdíte otiskem prstu."
            },
        colors = ButtonDefaults.buttonColors(containerColor = Green),
    ) {
      Text("Ano", fontSize = size, fontWeight = FontWeight.Bold)
    }
    Button(
        onClick = { onAnswer(VoiceIntent.NO) },
        modifier = Modifier.weight(1f).defaultMinSize(minHeight = minH).semantics { contentDescription = "Ne, nezaplatit" },
        colors = ButtonDefaults.buttonColors(containerColor = Red),
    ) {
      Text("Ne", fontSize = size, fontWeight = FontWeight.Bold)
    }
  }
}

@Composable
private fun WarnedButtons(onCall: () -> Unit, onReport: () -> Unit) {
  Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    Button(
        onClick = onCall,
        modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 80.dp),
        colors = ButtonDefaults.buttonColors(containerColor = Accent),
    ) {
      Text("Zavolat $CONTACT", fontSize = 26.sp, fontWeight = FontWeight.Bold)
    }
    OutlinedButton(onClick = onReport, modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 72.dp)) {
      Text("Nahlásit podvod bance", fontSize = 22.sp, color = Red, fontWeight = FontWeight.Bold)
    }
  }
}

@Composable
private fun Captions(lines: List<CaptionLine>, dark: Boolean, big: Boolean = false) {
  if (lines.isEmpty()) return
  val base = if (dark) Color.White else Ink
  val muted = if (dark) Color(0xFFCFD8DC) else Color(0xFF34423F)
  val size = if (big) 30.sp else 18.sp
  Column(verticalArrangement = Arrangement.spacedBy(if (big) 14.dp else 6.dp)) {
    if (!dark) Text("Co zaznělo", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = Ink, modifier = Modifier.semantics { heading() })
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
private fun DeveloperSection(vm: MainViewModel, onRegisterGlasses: () -> Unit, onConnectGlasses: () -> Unit) {
  var open by rememberSaveable { mutableStateOf(false) }
  Spacer(Modifier.height(8.dp))
  TextButton(
      onClick = { open = !open },
      modifier =
          Modifier.defaultMinSize(minHeight = 48.dp).semantics {
            stateDescription = if (open) "rozbaleno" else "sbaleno"
          },
  ) {
    Text(if (open) "Pro vývojáře ▲" else "Pro vývojáře ▼", fontSize = 18.sp)
  }
  if (!open) return
  val s by vm.settings.collectAsState()
  val voice by vm.voiceStatus.collectAsState()
  val timings by vm.timings.collectAsState()
  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Text(voice, fontSize = 15.sp)
    Text("Data účtu: ${vm.accountData.sourceLabel}", fontSize = 15.sp)
    Label("Zdroj obrazu")
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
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
    Label("Scénář (vzorový obrázek a simulované brýle)")
    DemoData.Scenario.entries.forEach { sc ->
      FilterChip(selected = s.scenario == sc, onClick = { vm.update { it.copy(scenario = sc) } }, label = { Text(sc.title) })
    }
    Toggle("Číst QR z fotky (ML Kit)", s.realQrReader) { v -> vm.update { it.copy(realQrReader = v) } }
    Toggle("Bez QR číst text faktury (OCR)", s.readInvoices) { v -> vm.update { it.copy(readInvoices = v) } }
    Toggle("Hlas (TTS a rozpoznávání)", s.voice) { v -> vm.update { it.copy(voice = v) } }
    Toggle("Otisk prstu", s.biometric) { v -> vm.update { it.copy(biometric = v) } }
    Toggle("Demo režim (titulky pro projektor)", s.demoMode) { v -> vm.update { it.copy(demoMode = v) } }
    Toggle("Demo poloha: Brandejsovo nám., Praha 6", s.demoLocation) { v -> vm.update { it.copy(demoLocation = v) } }
    if (vm.csas != null) {
      Toggle("Platit přes API Spořitelny (sandbox)", s.payViaCsas) { v -> vm.update { it.copy(payViaCsas = v) } }
    }
    OutlinedTextField(
        value = s.contactPhone,
        onValueChange = { v -> vm.update { it.copy(contactPhone = v) } },
        label = { Text("Telefon pro „Zavolat $CONTACT“ (prázdné = jen simulace)") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
    LatencyPanel(timings)
    Text("Prototyp. Banka je vždy falešná, nikdy se neplatí skutečné peníze.", fontSize = 14.sp)
  }
}

@Composable
private fun LatencyPanel(timings: List<Timing>) {
  Label("Latence poslední interakce")
  if (timings.isEmpty()) {
    Text("Zatím nic změřeno.", fontSize = 15.sp)
    return
  }
  timings.forEach { t ->
    Row(Modifier.fillMaxWidth()) {
      Text(t.phase, Modifier.weight(1f), fontSize = 15.sp)
      Text("${t.ms} ms", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = if (t.ms > 1500) Red else Ink)
    }
  }
}

@Composable
private fun Label(text: String) {
  Text(text, style = MaterialTheme.typography.labelLarge, modifier = Modifier.semantics { heading() })
}

@Composable
private fun Toggle(label: String, value: Boolean, onChange: (Boolean) -> Unit) {
  Row(
      Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp).semantics(mergeDescendants = true) {},
      verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(label, Modifier.weight(1f), fontSize = 16.sp)
    Switch(checked = value, onCheckedChange = onChange)
  }
}

/** Projektor: velká karta výsledku + titulky. Porota musí vidět, co se stalo, ne jen číst text. */
@Composable
private fun DemoScreen(
    captions: List<CaptionLine>,
    state: FlowState,
    running: Boolean,
    onTap: () -> Unit,
    onAnswer: (VoiceIntent) -> Unit,
    onExit: () -> Unit,
) {
  Box(Modifier.fillMaxSize().background(Color(0xFF0F1716)).safeDrawingPadding()) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
      if (state is FlowState.Warned) {
        Box(Modifier.fillMaxWidth().background(Color(0xFFC62828)).padding(vertical = 22.dp, horizontal = 24.dp)) {
          Text(
              "PLATBA ZASTAVENA",
              color = Color.White,
              fontSize = 52.sp,
              fontWeight = FontWeight.ExtraBold,
              modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive },
          )
        }
      }
      if (state is FlowState.Done) {
        Box(Modifier.fillMaxWidth().background(Color(0xFF1B7F3F)).padding(vertical = 22.dp, horizontal = 24.dp)) {
          Text("ZAPLACENO", color = Color.White, fontSize = 52.sp, fontWeight = FontWeight.ExtraBold)
        }
      }
      Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
        Text("Druhé oči", color = Color(0xFF5CC8BC), fontSize = 24.sp, fontWeight = FontWeight.Bold)
        if (state !is FlowState.Idle) StateCard(state, big = true)
        if (captions.isEmpty()) Text("Ťukněte na brýle…", color = Color(0xFFCFD8DC), fontSize = 34.sp)
        Captions(captions, dark = true, big = true)
        if (state is FlowState.Asking) AnswerButtons(onAnswer, big = false)
        Spacer(Modifier.height(72.dp))
      }
    }
    Row(Modifier.align(Alignment.BottomEnd).padding(16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      TextButton(onClick = onExit, modifier = Modifier.defaultMinSize(minHeight = 48.dp)) {
        Text("Ukončit demo", color = Color(0xFFCFD8DC))
      }
      Button(onClick = onTap, modifier = Modifier.defaultMinSize(minHeight = 48.dp)) { Text(if (running) "Zastavit" else "Spustit") }
    }
  }
}
