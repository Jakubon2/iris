package cz.druheoci.ui

import androidx.compose.ui.unit.sp
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.AccountBox
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import cz.druheoci.core.FlowState
import cz.druheoci.core.GlassesState
import cz.druheoci.flow.CameraMode
import cz.druheoci.flow.MainViewModel
import cz.druheoci.glasses.DatGlasses
import cz.druheoci.glasses.GlassesIssue
import cz.druheoci.ui.theme.DruheOciTheme
import cz.druheoci.ui.theme.LocalSemantic
import cz.druheoci.voice.ListenState
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest

/** Věci, které umí jen aktivita (systémová oprávnění, Meta AI, otevření jiné aplikace). */
data class AppCallbacks(
    val requestPermissions: () -> Unit,
    val grantedPermissions: StateFlow<Set<String>>,
    val allPermissions: List<String>,
    val registerGlasses: () -> Unit,
    val connectGlasses: () -> Unit,
    val fixGlasses: (GlassesIssue) -> Unit,
    val openActivity: (Intent) -> Unit,
    /** Služba na pozadí (ťuknutí na brýle i se zhasnutým telefonem). null = zatím nezapojeno. */
    val setBackgroundService: ((Boolean) -> Unit)? = null,
)

enum class Tab(val label: String, val icon: ImageVector) {
  HOME("Domů", Icons.Filled.Home),
  HISTORY("Přehled", Icons.AutoMirrored.Filled.List),
  SETTINGS("Nastavení", Icons.Filled.Settings),
}

@OptIn(ExperimentalCoroutinesApi::class)
@Composable
fun MainScreen(vm: MainViewModel, callbacks: AppCallbacks) {
  val profile by vm.profile.collectAsState()
  val settings by vm.settings.collectAsState()
  val signUrl by vm.csasSignUrl.collectAsState()
  var csasLogin by remember { mutableStateOf(false) }
  var tab by rememberSaveable { mutableStateOf(Tab.HOME) }

  DruheOciTheme(largeText = profile.largeText, highContrast = profile.highContrast) {
    val session = vm.csas
    val pendingSign = signUrl
    when {
      pendingSign != null -> CsasSignScreen(url = pendingSign, onClose = vm::onCsasSignClosed)
      csasLogin && session != null ->
          CsasLoginScreen(
              session = session,
              onCode = {
                vm.onCsasCode(it)
                csasLogin = false
              },
              onClose = { csasLogin = false },
          )
      StatsNav.open -> StatsScreen(vm)
      cz.druheoci.ui.concept.ConceptNav.open -> cz.druheoci.ui.concept.BankConceptScreen(vm)
      !profile.onboardingDone -> Onboarding(vm, callbacks, onCsasLogin = { csasLogin = true })
      settings.demoMode -> DemoScreen(vm)
      else ->
          Scaffold(
              containerColor = MaterialTheme.colorScheme.background,
              bottomBar = {
                NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                  Tab.entries.forEach { t ->
                    NavigationBarItem(
                        selected = tab == t,
                        onClick = { tab = t },
                        icon = { Icon(t.icon, contentDescription = null) },
                        label = { Text(t.label, style = MaterialTheme.typography.labelMedium) },
                    )
                  }
                }
              },
          ) { padding ->
            Box(Modifier.fillMaxSize().padding(padding)) {
              when (tab) {
                Tab.HOME -> HomeScreen(vm, callbacks, onCsasLogin = { csasLogin = true }, onOpenSettings = { tab = Tab.SETTINGS })
                Tab.HISTORY -> HistoryScreen(vm)
                Tab.SETTINGS -> SettingsScreen(vm, callbacks, onCsasLogin = { csasLogin = true })
              }
            }
          }
    }
  }
}

@OptIn(ExperimentalCoroutinesApi::class)
@Composable
fun HomeScreen(vm: MainViewModel, callbacks: AppCallbacks, onCsasLogin: () -> Unit, onOpenSettings: () -> Unit) {
  val profile by vm.profile.collectAsState()
  val running by vm.running.collectAsState()
  val calling by vm.calling.collectAsState()
  val stateFlow = remember(vm) { vm.flow.flatMapLatest { it.state } }
  val captionsFlow = remember(vm) { vm.flow.flatMapLatest { it.captions } }
  val flowState by stateFlow.collectAsState(initial = FlowState.Idle)
  val captions by captionsFlow.collectAsState(initial = emptyList())
  val listen by vm.listenState.collectAsState()
  val partial by vm.partialText.collectAsState()
  val voiceError by vm.voiceError.collectAsState()
  val lastAlert by vm.lastAlert.collectAsState()
  val state: FlowState = if (calling) FlowState.CallingContact(profile.contactDative) else flowState
  val spoken = Bridge.spoken(state)

  // Akce, na které uživatel musí odpovědět (Ano/Ne, Zavolat/Nahlásit), jsou ukotvené dole –
  // vždy vidět bez scrollování, i při velkém písmu.
  val hasStickyActions = state is FlowState.Asking || state is FlowState.Warned
  val interacting = running || state !is FlowState.Idle

  Box(Modifier.fillMaxSize()) {
  Column(
      Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 16.dp),
      verticalArrangement = Arrangement.spacedBy(18.dp),
  ) {
    Header(profile.userName, Modifier.demoDoubleTapStart(vm))
    StatusRow(vm, callbacks, onCsasLogin, onOpenSettings)
    IssueBanner(vm, callbacks)
    SampleModeBanner(vm, compact = interacting)

    // Během interakce je výsledek nahoře a tlačítko Zastavit kompaktní pod ním.
    if (!interacting) MainActionButton(running = false, compact = false) { Bridge.tap(vm) }

    ListenIndicator(
        listening = listen == ListenState.LISTENING,
        preparing = listen == ListenState.PREPARING,
        partial = partial,
        error = if (listen == ListenState.ERROR) voiceError else null,
    )

    if (interacting) {
      if (spoken != null) SpokenCard(spoken.first, spoken.second)
      else StateCard(cardModel(state, profile.contactDative, profile.feminine))
      MainActionButton(running = running, compact = true) { if (running) vm.stop() else Bridge.tap(vm) }
    } else {
      if (spoken != null) SpokenCard(spoken.first, spoken.second)
      else StateCard(cardModel(state, profile.contactDative, profile.feminine))
    }

    SecondaryButton("Zeptat se banky", vm::askBank)
    Text(
        "Nebo stačí ťuknout a zeptat se: „Kolik mám na účtu?“, „Kolik jsem tento měsíc utratila za jídlo?“, „Kde je bankomat?“",
        style = MaterialTheme.typography.bodyMedium,
        color = LocalSemantic.current.muted,
    )
    SecondaryButton("Ranní přehled", onClick = { Bridge.briefing(vm) })
    GestureHelp()
    Captions(captions, profile.userName)
    // Místo pro ukotvené akce dole, aby nezakryly obsah.
    Spacer(Modifier.height(if (hasStickyActions) 220.dp else 8.dp))
  }
  if (hasStickyActions) {
    androidx.compose.material3.Surface(
        modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 3.dp,
        shadowElevation = 8.dp,
    ) {
      Column(Modifier.padding(horizontal = 20.dp, vertical = 12.dp)) {
        when (state) {
          is FlowState.Asking -> AnswerButtons(vm::answer)
          is FlowState.Warned ->
              WarnedButtons(
                  profile.contactDative,
                  onCall = vm::callContact,
                  onReport = vm::reportFraud,
                  onSms = vm.smsToContact()?.let { i -> { callbacks.openActivity(i) } }.takeIf { lastAlert != null },
              )
          else -> Unit
        }
      }
    }
  }
  HiddenDemoCorners(vm)
  }
}

@Composable
private fun Header(userName: String, titleModifier: Modifier = Modifier) {
  Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
    Box(
        Modifier.size(48.dp).background(MaterialTheme.colorScheme.primary, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
      EyesMark(MaterialTheme.colorScheme.onPrimary)
    }
    Column {
      Text("Druhé oči", style = MaterialTheme.typography.headlineLarge, modifier = titleModifier.semantics { heading() })
      Text("Dobrý den, ${userName.ifBlank { "vítejte" }}", style = MaterialTheme.typography.bodyLarge, color = LocalSemantic.current.muted)
    }
  }
}

/** Jednoduchá značka: dvě oči (vlastní logo produktu). */
@Composable
fun EyesMark(color: Color, size: androidx.compose.ui.unit.Dp = 28.dp) {
  androidx.compose.foundation.Canvas(Modifier.size(size)) {
    val r = this.size.width * 0.17f
    val y = this.size.height / 2
    drawCircle(color, r, androidx.compose.ui.geometry.Offset(this.size.width * 0.3f, y))
    drawCircle(color, r, androidx.compose.ui.geometry.Offset(this.size.width * 0.7f, y))
  }
}

@Composable
private fun MainActionButton(running: Boolean, compact: Boolean, onClick: () -> Unit) {
  val s = LocalSemantic.current
  // Výstražné tlačítko vždy tmavě červené s bílým textem (v tmavém motivu je s.danger světle růžová).
  val dangerButton = if (s.danger.luminance() > 0.4f) Color(0xFFB3261E) else s.danger
  Button(
      onClick = onClick,
      modifier =
          Modifier.fillMaxWidth().defaultMinSize(minHeight = if (compact) 64.dp else 132.dp).semantics {
            contentDescription =
                if (running) "Zastavit. Ukončí právě probíhající kontrolu."
                else "Ťukněte na brýle nebo sem. Podívejte se na QR kód, fakturu nebo dopis, nebo se rovnou na něco zeptejte."
          },
      shape = MaterialTheme.shapes.extraLarge,
      colors =
          if (running) ButtonDefaults.buttonColors(containerColor = dangerButton, contentColor = Color.White)
          else ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
  ) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
      Text(
          if (running) "Zastavit" else "Ťukněte na brýle nebo sem",
          style = if (compact) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineMedium,
          textAlign = androidx.compose.ui.text.style.TextAlign.Center,
      )
      if (!running && !compact)
          Text(
              "Podívejte se na QR kód, dopis, nebo se zeptejte",
              style = MaterialTheme.typography.bodyLarge,
              textAlign = androidx.compose.ui.text.style.TextAlign.Center,
          )
    }
  }
}

private enum class Health { OK, BUSY, PROBLEM, OFF }

@Composable
private fun StatusRow(vm: MainViewModel, callbacks: AppCallbacks, onCsasLogin: () -> Unit, onOpenSettings: () -> Unit) {
  val settings by vm.settings.collectAsState()
  val glasses by vm.glasses.state.collectAsState()
  val issue by vm.glassesIssue.collectAsState()
  val voiceError by vm.voiceError.collectAsState()
  val loggedIn by (vm.csas?.loggedIn ?: remember { MutableStateFlow(false) }).collectAsState()

  val (gLabel, gHealth) =
      when (settings.camera) {
        CameraMode.GLASSES ->
            when {
              issue != null -> "Brýle: vyžadují pozornost" to Health.PROBLEM
              glasses == GlassesState.READY -> "Brýle připojené" to Health.OK
              glasses == GlassesState.CONNECTING || glasses == GlassesState.REGISTERING -> "Brýle: připojuji" to Health.BUSY
              else -> "Brýle nepřipojené" to Health.PROBLEM
            }
        CameraMode.MOCK_GLASSES -> "Simulované brýle" to Health.OK
        CameraMode.PHONE_CAMERA -> "Kamera telefonu" to Health.OK
        CameraMode.PHONE_SAMPLE -> "Ukázkový režim" to Health.OFF
      }
  val (vLabel, vHealth) = if (voiceError != null) "Hlas: problém" to Health.PROBLEM else "Hlas připraven" to Health.OK
  val (bLabel, bHealth) =
      when {
        vm.csas == null -> "Demo banka" to Health.OFF
        loggedIn -> "Spořitelna připojena" to Health.OK
        else -> "Připojit Spořitelnu" to Health.PROBLEM
      }
  @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
  androidx.compose.foundation.layout.FlowRow(
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    StatusChip(Icons.Filled.Face, gLabel, gHealth) {
      issue?.let(callbacks.fixGlasses) ?: if (settings.camera == CameraMode.GLASSES && glasses != GlassesState.READY) callbacks.connectGlasses() else onOpenSettings()
    }
    StatusChip(null, vLabel, vHealth, onOpenSettings)
    StatusChip(Icons.Filled.AccountBox, bLabel, bHealth) { if (vm.csas != null && !loggedIn) onCsasLogin() else onOpenSettings() }
  }
}

@Composable
private fun StatusChip(icon: ImageVector?, label: String, health: Health, onClick: () -> Unit) {
  val s = LocalSemantic.current
  val (bg, fg) =
      when (health) {
        Health.OK -> s.okContainer to s.ok
        Health.BUSY -> MaterialTheme.colorScheme.surfaceContainerHigh to MaterialTheme.colorScheme.onSurface
        Health.PROBLEM -> s.warnContainer to s.warn
        Health.OFF -> MaterialTheme.colorScheme.surfaceContainerHigh to s.muted
      }
  Row(
      Modifier.background(bg, MaterialTheme.shapes.large)
          .clickable(role = Role.Button, onClick = onClick)
          .defaultMinSize(minHeight = 48.dp)
          .padding(horizontal = 14.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    if (icon != null) Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(20.dp))
    else MicGlyph(fg, Modifier.size(20.dp))
    Text(label, style = MaterialTheme.typography.labelLarge, color = fg)
  }
}

/** Banner s problémem brýlí a jedním tlačítkem na opravu. */
@Composable
fun IssueBanner(vm: MainViewModel, callbacks: AppCallbacks) {
  val settings by vm.settings.collectAsState()
  val issue by vm.glassesIssue.collectAsState()
  val current = issue ?: return
  if (settings.camera != CameraMode.GLASSES && settings.camera != CameraMode.MOCK_GLASSES) return
  val action =
      when (current) {
        GlassesIssue.APP_UPDATE_REQUIRED, GlassesIssue.FIRMWARE_UPDATE_REQUIRED -> "Aktualizovat"
        GlassesIssue.NOT_REGISTERED -> "Propojit v Meta AI"
        GlassesIssue.NO_PERMISSION -> "Povolit kameru"
        GlassesIssue.NOT_CONNECTED -> "Zkusit znovu"
        GlassesIssue.THERMAL, GlassesIssue.BATTERY_LOW -> null
      }
  val s = LocalSemantic.current
  Card(
      Modifier.fillMaxWidth(),
      colors = CardDefaults.cardColors(containerColor = s.warnContainer),
      shape = MaterialTheme.shapes.large,
  ) {
    Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Icon(Icons.Filled.Warning, contentDescription = null, tint = s.warn)
        Text(DatGlasses.messageFor(current), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
      }
      if (settings.camera == CameraMode.GLASSES) {
        Text("Do té doby fotím kamerou telefonu.", style = MaterialTheme.typography.bodyMedium, color = s.muted)
      }
      action?.let { BigButton(it, { callbacks.fixGlasses(current) }, color = s.warn, minHeight = 56.dp) }
    }
  }
}


/** Ukázkový režim čte uložený obrázek scénáře, ne kameru – musí být na první pohled vidět. */
@Composable
private fun SampleModeBanner(vm: MainViewModel, compact: Boolean = false) {
  val settings by vm.settings.collectAsState()
  if (settings.camera != CameraMode.PHONE_SAMPLE) return
  androidx.compose.material3.Surface(
      color = Color(0xFFB3261E),
      contentColor = Color.White,
      shape = androidx.compose.foundation.shape.RoundedCornerShape(14.dp),
      modifier = Modifier.fillMaxWidth(),
  ) {
    // Kompaktní jednořádkový pruh (během interakce jen štítek), aby nevytlačil výsledek dolů.
    Row(
        Modifier.padding(horizontal = 14.dp, vertical = if (compact) 6.dp else 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Column(Modifier.weight(1f)) {
        Text("UKÁZKOVÝ REŽIM", fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, fontSize = 16.sp)
        if (!compact) Text("Nečtu kameru – obrázek „${settings.scenario.title}“.", fontSize = 14.sp, maxLines = 2)
      }
      if (!compact)
          androidx.compose.material3.TextButton(
              onClick = { vm.update { it.copy(camera = CameraMode.GLASSES) } },
              colors = androidx.compose.material3.ButtonDefaults.textButtonColors(contentColor = Color.White),
          ) { Text("Na brýle") }
    }
  }
}
