package cz.druheoci.ui

import androidx.compose.ui.unit.sp
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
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
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DateRange
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import cz.druheoci.core.FlowState
import cz.druheoci.core.GlassesState
import cz.druheoci.flow.CameraMode
import cz.druheoci.flow.MainViewModel
import cz.druheoci.glasses.DatGlasses
import cz.druheoci.glasses.GlassesIssue
import cz.druheoci.ui.theme.IrisTheme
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
  HOME("Domů", Icons.Outlined.Home),
  HISTORY("Aktivita", Icons.Outlined.DateRange),
  SETTINGS("Nastavení", Icons.Outlined.Settings),
}

@OptIn(ExperimentalCoroutinesApi::class)
@Composable
fun MainScreen(vm: MainViewModel, callbacks: AppCallbacks) {
  val profile by vm.profile.collectAsState()
  val settings by vm.settings.collectAsState()
  val signUrl by vm.csasSignUrl.collectAsState()
  var csasLogin by remember { mutableStateOf(false) }

  IrisTheme(largeText = profile.largeText, highContrast = profile.highContrast) {
    val session = vm.csas
    val pendingSign = signUrl
    // Krok průvodce přežije přihlášení do Spořitelny (CsasLoginScreen průvodce na chvíli nahradí).
    val onboardingStep = rememberSaveable { mutableIntStateOf(0) }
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
      !profile.onboardingDone -> Onboarding(vm, callbacks, onCsasLogin = { csasLogin = true }, stepState = onboardingStep)
      TutorialNav.open -> TutorialScreen(vm, callbacks) { TutorialNav.open = false }
      settings.demoMode -> DemoScreen(vm)
      else -> {
        val navState by remember(vm) { vm.flow.flatMapLatest { it.state } }.collectAsState(initial = FlowState.Idle)
        val calling by vm.calling.collectAsState()
        val decision = calling || isDecision(navState)
        // Tři záložky jako stránky: ťuknutí na lištu i přejetí prstem doleva/doprava.
        val pager = rememberPagerState(initialPage = Tab.HOME.ordinal) { Tab.entries.size }
        val scope = rememberCoroutineScope()
        val current = Tab.entries[pager.targetPage]
        // Otevřený detail Aktivity odjede se stránkou a zavře se, až se ustálí jiná záložka (LaunchedEffect níže).
        fun goTo(t: Tab) {
          scope.launch { pager.animateScrollToPage(t.ordinal) }
        }
        // Rozhodnutí je vždy na Domů (bez lišty a bez přejíždění) – okamžitě, bez animace.
        SideEffect { if (decision && pager.currentPage != Tab.HOME.ordinal) pager.requestScrollToPage(Tab.HOME.ordinal) }
        // Detail z Aktivity zavřít, jakmile uživatel odejde na jinou záložku.
        LaunchedEffect(pager.settledPage) { if (pager.settledPage != Tab.HISTORY.ordinal) ActivityNav.close() }
        // Systémové Zpět na Aktivitě (bez otevřeného detailu) vede na Domů.
        BackHandler(enabled = !decision && pager.settledPage == Tab.HISTORY.ordinal && ActivityNav.openKey == null) { goTo(Tab.HOME) }
          Scaffold(
              containerColor = MaterialTheme.colorScheme.background,
              bottomBar = {
                if (!decision) NavigationBar(containerColor = MaterialTheme.colorScheme.surface, tonalElevation = 0.dp) {
                  val sem = LocalSemantic.current
                  Tab.entries.forEach { t ->
                    NavigationBarItem(
                        selected = current == t,
                        onClick = { goTo(t) },
                        icon = { Icon(t.icon, contentDescription = null) },
                        label = { Text(t.label, style = MaterialTheme.typography.labelMedium) },
                        colors =
                            androidx.compose.material3.NavigationBarItemDefaults.colors(
                                indicatorColor = sem.accent,
                                selectedIconColor = sem.onAccent,
                                selectedTextColor = MaterialTheme.colorScheme.onSurface,
                                unselectedIconColor = sem.muted,
                                unselectedTextColor = sem.muted,
                            ),
                    )
                  }
                }
              },
          ) { padding ->
            HorizontalPager(
                state = pager,
                modifier = Modifier.fillMaxSize().padding(padding),
                userScrollEnabled = !decision && ActivityNav.openKey == null,
                key = { Tab.entries[it].name },
                verticalAlignment = Alignment.Top,
            ) { page ->
              Box(Modifier.fillMaxSize()) {
                when (Tab.entries[page]) {
                  Tab.HOME ->
                      HomeScreen(
                          vm,
                          callbacks,
                          onCsasLogin = { csasLogin = true },
                          onOpenSettings = { goTo(Tab.SETTINGS) },
                          onOpenActivity = { goTo(Tab.HISTORY) },
                          onOpenEvent = { e ->
                            ActivityNav.open(activityKey(e), fromHome = true)
                            goTo(Tab.HISTORY)
                          },
                      )
                  Tab.HISTORY -> HistoryScreen(vm, onBack = { goTo(Tab.HOME) })
                  Tab.SETTINGS -> SettingsScreen(vm, callbacks, onCsasLogin = { csasLogin = true })
                }
              }
            }
          }
      }
    }
    TutorialOffer(profile.onboardingDone)
  }
}

@OptIn(ExperimentalCoroutinesApi::class)
@Composable
fun HomeScreen(
    vm: MainViewModel,
    callbacks: AppCallbacks,
    onCsasLogin: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenActivity: () -> Unit = {},
    onOpenEvent: (cz.druheoci.history.HistoryEvent) -> Unit = {},
) {
  val profile by vm.profile.collectAsState()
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
  // Riziko z posledního posouzení – Warned ho nenese, obrazovka „Proč“ ho potřebuje.
  var lastRisk by remember { mutableStateOf<cz.druheoci.core.RiskAssessment?>(null) }
  (state as? FlowState.Assessed)?.let { lastRisk = it.risk }
  (state as? FlowState.Asking)?.let { lastRisk = it.risk }

  // Karta ↔ obrazovka rozhodnutí: prolnutí 150 ms (spec §12). Odcházející obrazovka drží svůj poslední stav.
  IrisCrossfade(state, key = { isDecision(it) }) { shown ->
    if (isDecision(shown)) {
      DecisionScreen(
          state = shown,
          lastRisk = lastRisk,
          captions = captions,
          contactDative = profile.contactDative,
          feminine = profile.feminine,
          listening = listen == ListenState.LISTENING,
          onAnswer = vm::answer,
          onCall = vm::callContact,
          onReport = vm::reportFraud,
          onSms = vm.smsToContact()?.let { i -> { callbacks.openActivity(i) } }.takeIf { lastAlert != null },
          onClose = vm::stop,
      )
    } else {
      HomeContent(
          vm = vm,
          callbacks = callbacks,
          state = shown,
          onCsasLogin = onCsasLogin,
          onOpenSettings = onOpenSettings,
          onOpenActivity = onOpenActivity,
          onOpenEvent = onOpenEvent,
          listen = listen,
          partial = partial,
          voiceError = voiceError,
      )
    }
  }
}

/** Domů bez rozhodnutí: pozdrav, stav, karta Iris, akce a poslední aktivita. */
@Composable
private fun HomeContent(
    vm: MainViewModel,
    callbacks: AppCallbacks,
    state: FlowState,
    onCsasLogin: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenActivity: () -> Unit,
    onOpenEvent: (cz.druheoci.history.HistoryEvent) -> Unit,
    listen: ListenState,
    partial: String?,
    voiceError: String?,
) {
  val profile by vm.profile.collectAsState()
  val running by vm.running.collectAsState()
  val spoken = Bridge.spoken(state)
  val interacting = running || state !is FlowState.Idle

  Box(Modifier.fillMaxSize()) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      Header(profile.userName, Modifier.demoDoubleTapStart(vm))
      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            "Dobrý den, ${profile.userName.ifBlank { "vítejte" }}",
            style = MaterialTheme.typography.displayMedium,
            modifier = Modifier.semantics { heading() },
        )
        DaySummaryLine(vm)
      }
      StatusRow(vm, onCsasLogin, onOpenSettings)
      GlassesBanner(vm, callbacks)
      SampleModeBanner(vm, compact = interacting)

      IrisCard(
          vm = vm,
          state = state,
          spoken = spoken,
          running = running,
          interacting = interacting,
          listening = listen == ListenState.LISTENING,
          preparing = listen == ListenState.PREPARING,
          partial = partial,
          voiceError = if (listen == ListenState.ERROR) voiceError else null,
          contactDative = profile.contactDative,
          feminine = profile.feminine,
      )

      Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        IrisSecondary("Zeptat se banky", vm::askBank, Modifier.weight(1f), compact = true)
        IrisSecondary("Ranní přehled", { Bridge.briefing(vm) }, Modifier.weight(1f), compact = true)
      }
      if (!interacting && !vm.practiceActive.collectAsState().value) TutorialHomeCard { TutorialNav.open = true }
      RecentActivity(vm, onOpenActivity, onOpenEvent)
      Spacer(Modifier.height(8.dp))
    }
    HiddenDemoCorners(vm)
  }
}

/** Zdroj fotky vpravo nahoře v kartě Iris (návrh: brýle „Ray-Ban Meta“, jinak „Kamera telefonu“). */
@Composable
private fun glassesLabel(vm: MainViewModel): String {
  val settings by vm.settings.collectAsState()
  val glasses by vm.glasses.state.collectAsState()
  if (vm.practiceActive.collectAsState().value) return "Cvičení"
  return when (settings.camera) {
    CameraMode.GLASSES ->
        when (glasses) {
          GlassesState.READY -> "Ray-Ban Meta"
          GlassesState.CONNECTING, GlassesState.REGISTERING -> "Připojuji brýle…"
          else -> "Kamera telefonu"
        }
    CameraMode.MOCK_GLASSES -> "Simulované brýle"
    CameraMode.PHONE_CAMERA -> "Kamera telefonu"
    CameraMode.PHONE_SAMPLE -> "Ukázkový režim"
  }
}

/** Fotí se teď telefonem (brýle nejsou připravené nebo jsou vypnuté v Nastavení)? */
@Composable
private fun photosByPhone(vm: MainViewModel): Boolean {
  val settings by vm.settings.collectAsState()
  val glasses by vm.glasses.state.collectAsState()
  if (vm.practiceActive.collectAsState().value) return false
  return settings.camera == CameraMode.PHONE_CAMERA || settings.camera == CameraMode.GLASSES && glasses != GlassesState.READY
}

/**
 * Zdroj fotky vpravo nahoře v kartě Iris: ikona + [glassesLabel]. Váha 1 jako stav vlevo – při velkém
 * písmu se zalomí popisek, ne slovo „Připravená“.
 */
@Composable
private fun androidx.compose.foundation.layout.RowScope.GlassesSource(vm: MainViewModel) {
  val s = LocalSemantic.current
  // Ukázkový režim hlásí červený pruh nad kartou – podruhé ho neopakovat.
  if (vm.settings.collectAsState().value.camera == CameraMode.PHONE_SAMPLE && !vm.practiceActive.collectAsState().value) return
  val phone = photosByPhone(vm)
  Row(Modifier.weight(1f), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
    Icon(
        androidx.compose.ui.res.painterResource(if (phone) cz.druheoci.R.drawable.ic_act_smartphone else cz.druheoci.R.drawable.ic_act_glasses),
        contentDescription = null,
        tint = s.mutedOnInverse,
        modifier = Modifier.padding(end = 6.dp).size(18.dp),
    )
    Text(glassesLabel(vm), style = MaterialTheme.typography.bodyMedium, color = s.mutedOnInverse, modifier = Modifier.weight(1f, fill = false))
  }
}

/**
 * Problém s brýlemi – na Domů jediné místo (návrh `.banner.warn`, 02-tok-platby „brýle nepřipojené“):
 * jantarový podklad, ikona, krátký nadpis a věta, akce jako textový odkaz (žádné velké oranžové tlačítko).
 * Hlavní akce „Podívat se“ v kartě Iris zůstává největším prvkem obrazovky.
 */
@Composable
private fun GlassesBanner(vm: MainViewModel, callbacks: AppCallbacks) {
  val settings by vm.settings.collectAsState()
  val issue by vm.glassesIssue.collectAsState()
  val current = issue ?: return
  if (settings.camera != CameraMode.GLASSES && settings.camera != CameraMode.MOCK_GLASSES) return
  GlassesIssueBanner(current) { callbacks.fixGlasses(current) }
}

@Composable
internal fun GlassesIssueBanner(current: GlassesIssue, onFix: () -> Unit) {
  data class B(val title: String, val body: String, val action: String?, val retry: Boolean = false)
  val b =
      when (current) {
        GlassesIssue.NOT_CONNECTED -> B("Brýle nepřipojené", "Zapněte je, nasaďte a zkontrolujte Bluetooth. Zkouším se připojit.", "Zkusit znovu", retry = true)
        GlassesIssue.NOT_REGISTERED -> B("Brýle nepropojené", "Propojte je s aplikací v Meta AI.", "Propojit v Meta AI")
        GlassesIssue.NO_PERMISSION -> B("Chybí přístup ke kameře brýlí", "Povolte ho v Meta AI.", "Povolit kameru")
        GlassesIssue.APP_UPDATE_REQUIRED -> B("Brýle potřebují aktualizaci", "Aktualizace aplikace v brýlích se otevře v Meta AI.", "Aktualizovat")
        GlassesIssue.GLASSES_APP_UNREACHABLE -> B("Brýle neodpovídají", "Vypněte je a zapněte. Když to nepomůže, aktualizujte je v Meta AI. Zkouším se připojit.", "Aktualizovat")
        GlassesIssue.FIRMWARE_UPDATE_REQUIRED -> B("Brýle potřebují aktualizaci", "Software brýlí je potřeba aktualizovat.", "Aktualizovat")
        GlassesIssue.THERMAL -> B("Brýle jsou přehřáté", "Nechte je chvíli vychladnout.", null)
        GlassesIssue.BATTERY_LOW -> B("Brýle mají slabou baterii", "Dejte je nabít do pouzdra.", null)
      }
  val s = LocalSemantic.current
  Row(
      Modifier.fillMaxWidth()
          .background(s.warnContainer, MaterialTheme.shapes.medium)
          .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = if (b.action != null) 4.dp else 14.dp),
      horizontalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    val bt = current == GlassesIssue.NOT_CONNECTED || current == GlassesIssue.NOT_REGISTERED
    Icon(
        if (bt) androidx.compose.ui.res.painterResource(cz.druheoci.R.drawable.ic_act_bluetooth_off)
        else androidx.compose.ui.graphics.vector.rememberVectorPainter(Icons.Outlined.Warning),
        contentDescription = null,
        tint = s.warn,
        modifier = Modifier.size(22.dp),
    )
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
      Text(b.title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.semantics { heading() })
      Text(b.body, style = MaterialTheme.typography.bodyMedium, color = s.muted)
      b.action?.let { label ->
        Row(
            Modifier.defaultMinSize(minHeight = 56.dp)
                .clip(MaterialTheme.shapes.small)
                .clickable(role = Role.Button, onClick = onFix),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
          Icon(
              if (b.retry) Icons.Outlined.Refresh else Icons.AutoMirrored.Outlined.KeyboardArrowRight,
              contentDescription = null,
              tint = s.muted,
              modifier = Modifier.size(18.dp),
          )
        }
      }
    }
  }
}

/** Souhrn dne pod pozdravem (z Přehledu, bez zůstatku účtu). */
@Composable
private fun DaySummaryLine(vm: MainViewModel) {
  val events by vm.historyStore.events.collectAsState()
  val day = cz.druheoci.history.DaySummary.sentence(events)
  Text(
      if (day == "Dnes zatím nic.") "Iris hlídá vaše platby. $day" else day,
      style = MaterialTheme.typography.bodyLarge,
      color = LocalSemantic.current.muted,
  )
}

/**
 * Karta Iris (`.ic.glow`): tmavá plocha s kruhy z rohu, stav Iris, co dělá a hlavní akce.
 * Průběžné stavy toku (spec §7); rozhodnutí a výsledky jsou v [DecisionScreen].
 */
@Composable
private fun IrisCard(
    vm: MainViewModel,
    state: FlowState,
    spoken: Pair<String, String>?,
    running: Boolean,
    interacting: Boolean,
    listening: Boolean,
    preparing: Boolean,
    partial: String?,
    voiceError: String?,
    contactDative: String,
    feminine: Boolean,
) {
  val s = LocalSemantic.current
  val m = cardModel(state, contactDative, feminine)
  val (status, title, body) =
      when {
        spoken != null -> Triple("Iris mluví", spoken.first, spoken.second)
        listening -> Triple("Poslouchám", "Mluvte teď", partial?.takeIf { it.isNotBlank() }?.let { "„$it“" } ?: "Zeptejte se, nebo řekněte ano či ne.")
        preparing -> Triple("Moment", "Chvilku, zapínám mikrofon…", "Počkejte na tón.")
        voiceError != null -> Triple("Neslyšela jsem", "Zkuste to prosím znovu", voiceError)
        state is FlowState.Idle && !running && photosByPhone(vm) ->
            Triple("Připravená", "Namiřte telefon na platbu a klepněte na Podívat se.", "Do té doby fotím kamerou telefonu.")
        state is FlowState.Idle && !running ->
            Triple("Připravená", "Ťukněte na brýle a podívejte se na platbu.", "Podívejte se na QR kód, fakturu nebo dopis, nebo se rovnou na něco zeptejte.")
        state is FlowState.BankAnswer -> Triple("Odpověď banky", state.text, "Zdroj: ${state.sourceLabel}")
        state is FlowState.Failed -> Triple("Něco se nepovedlo", state.message, null)
        state is FlowState.Cancelled -> Triple("Zrušeno", "Nic se nezaplatilo.", null)
        state is FlowState.AwaitingBankSignature -> Triple("Čekám na banku", "Potvrďte platbu v Georgi", m.request?.let { "${irisAmount(it.amountMinor)} · ${it.recipientName ?: "účet … " + cz.druheoci.core.Iban.last4(it.iban)}" })
        else -> Triple("Pracuji", m.title, m.body)
      }
  val glow =
      when {
        state is FlowState.Failed || voiceError != null -> cz.druheoci.ui.theme.Iris.AmberOnDark
        else -> s.accent
      }
  // Kruhy podle toho, co Iris dělá (spec §6): dýchá v klidu, plyne při práci.
  val rings = rememberRingAnim(ringMotionOf(state, listening))
  Column(
      Modifier.fillMaxWidth()
          .background(s.inverse, MaterialTheme.shapes.medium)
          .clip(MaterialTheme.shapes.medium)
          .irisRings(1.08f, -0.14f, 13.dp, Color.White.copy(alpha = 0.055f), glow, 0.42f, anim = rings)
          .semantics(mergeDescendants = true) { liveRegion = androidx.compose.ui.semantics.LiveRegionMode.Polite }
          .padding(20.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      // Tečka stavu: dýchá s září (IDLE), pulzuje (LOOK), pinguje se signálem (CHECK).
      Box(
          Modifier.size(18.dp).graphicsLayer {
            val d = rings.value.dotScale
            scaleX = d
            scaleY = d
          },
          contentAlignment = Alignment.Center,
      ) {
        Box(
            Modifier.matchParentSize()
                .graphicsLayer {
                  val f = rings.value
                  scaleX = f.haloScale
                  scaleY = f.haloScale
                  alpha = f.haloAlpha
                }
                .background(glow.copy(alpha = 0.25f), CircleShape))
        Box(Modifier.size(9.dp).background(glow, CircleShape))
      }
      Text(status, style = MaterialTheme.typography.titleMedium, color = s.onInverse, modifier = Modifier.padding(start = 8.dp).weight(1f))
      GlassesSource(vm)
    }
    // Nový text najede zdola a rozsvítí se (240 ms); průběžný přepis při poslechu se mění bez animace.
    val text = CardText(title, body)
    if (LocalReduceMotion.current) {
      CardTexts(text)
    } else {
      val lift = with(LocalDensity.current) { 4.dp.roundToPx() }
      AnimatedContent(
          targetState = text,
          modifier = Modifier.fillMaxWidth(),
          transitionSpec = {
            ((fadeIn(tween(240, easing = SwapEasing)) + slideInVertically(tween(240, easing = SwapEasing)) { lift }) togetherWith
                fadeOut(tween(90))) using SizeTransform(clip = false)
          },
          contentKey = { it.title },
          label = "irisCardText",
      ) { t ->
        // Odcházející text TalkBack už nečte (karta je živá oblast).
        CardTexts(t, if (t.title != title) Modifier.clearAndSetSemantics {} else Modifier)
      }
    }
    Spacer(Modifier.height(6.dp))
    if (running || interacting && state !is FlowState.Idle && spoken == null && state !is FlowState.BankAnswer && state !is FlowState.Failed && state !is FlowState.Cancelled) {
      OutlinedButtonOnDark(if (running) "Zastavit" else "Zavřít") { vm.stop() }
    } else {
      Button(
          onClick = { Bridge.tap(vm) },
          modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 56.dp).semantics {
            contentDescription = "Podívat se. Podívejte se na QR kód, fakturu nebo dopis, nebo se rovnou na něco zeptejte."
          },
          shape = MaterialTheme.shapes.small,
          colors = ButtonDefaults.buttonColors(containerColor = s.accent, contentColor = s.onAccent),
      ) {
        Icon(androidx.compose.ui.res.painterResource(cz.druheoci.R.drawable.ic_act_photo_camera), contentDescription = null, modifier = Modifier.padding(end = 10.dp).size(24.dp))
        Text("Podívat se", style = MaterialTheme.typography.labelLarge.copy(fontSize = MaterialTheme.typography.titleLarge.fontSize))
      }
    }
  }
}

private data class CardText(val title: String, val body: String?)

@Composable
private fun CardTexts(t: CardText, modifier: Modifier = Modifier) {
  val s = LocalSemantic.current
  Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
    Text(t.title, style = MaterialTheme.typography.headlineMedium, color = s.onInverse)
    t.body?.let { Text(it, style = MaterialTheme.typography.bodyLarge, color = s.mutedOnInverse) }
  }
}

@Composable
private fun OutlinedButtonOnDark(text: String, onClick: () -> Unit) {
  androidx.compose.material3.OutlinedButton(
      onClick = onClick,
      modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 56.dp),
      shape = MaterialTheme.shapes.small,
      border = androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(alpha = 0.35f)),
      colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
  ) {
    Text(text, style = MaterialTheme.typography.labelLarge.copy(fontSize = MaterialTheme.typography.titleLarge.fontSize))
  }
}

/** Poslední aktivita na Domů (2 řádky, každý otevře detail) s odkazem „Vše“ na záložku Aktivita. */
@Composable
private fun RecentActivity(vm: MainViewModel, onOpenActivity: () -> Unit, onOpenEvent: (cz.druheoci.history.HistoryEvent) -> Unit) {
  val events by vm.historyStore.events.collectAsState()
  if (events.isEmpty()) return
  val s = LocalSemantic.current
  Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      Text("Poslední aktivita", style = MaterialTheme.typography.titleMedium, color = s.muted, modifier = Modifier.weight(1f).semantics { heading() })
      androidx.compose.material3.TextButton(onClick = onOpenActivity) {
        Text("Vše", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onBackground)
      }
    }
    Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface, MaterialTheme.shapes.medium)) {
      events.take(2).forEachIndexed { i, e ->
        if (i > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(s.line))
        RecentRow(e) { onOpenEvent(e) }
      }
    }
  }
}

@Composable
private fun RecentRow(e: cz.druheoci.history.HistoryEvent, onClick: () -> Unit) {
  val s = LocalSemantic.current
  val (word, color) =
      when (e.type) {
        cz.druheoci.history.EventType.PAID -> "Zaplaceno" to s.muted
        cz.druheoci.history.EventType.STOPPED -> "Zastaveno" to s.danger
        cz.druheoci.history.EventType.REPORTED -> "Nahlášeno" to s.danger
        cz.druheoci.history.EventType.DUPLICATE -> "Dvojí platba" to s.warn
        cz.druheoci.history.EventType.UNUSUAL -> "Upozornění" to s.warn
        cz.druheoci.history.EventType.CANCELLED -> "Zrušeno" to s.muted
        cz.druheoci.history.EventType.BANK_QUESTION -> "Dotaz" to s.muted
        cz.druheoci.history.EventType.SCAM_TEXT -> "Podezřelá zpráva" to s.warn
      }
  val icon =
      when (e.type) {
        cz.druheoci.history.EventType.PAID -> Icons.Outlined.Check
        cz.druheoci.history.EventType.BANK_QUESTION -> Icons.Outlined.Info
        cz.druheoci.history.EventType.CANCELLED -> Icons.Outlined.Close
        else -> Icons.Outlined.Warning
      }
  val title = e.label ?: word
  val sub = listOfNotNull("${e.at.dayOfMonth}. ${e.at.monthValue}.", e.detail ?: e.accountLast4?.let { "účet … $it" }).joinToString(" · ")
  Row(
      Modifier.fillMaxWidth()
          .defaultMinSize(minHeight = 64.dp)
          .clip(MaterialTheme.shapes.medium)
          .clickable(role = Role.Button, onClickLabel = "Otevřít detail", onClick = onClick)
          .semantics(mergeDescendants = true) {}
          .padding(16.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    Box(Modifier.size(40.dp).background(MaterialTheme.colorScheme.surfaceContainerHigh, MaterialTheme.shapes.small), contentAlignment = Alignment.Center) {
      Icon(icon, contentDescription = null, tint = if (color == s.muted) MaterialTheme.colorScheme.onSurface else color, modifier = Modifier.size(20.dp))
    }
    Column(Modifier.weight(1f)) {
      Text(title, style = MaterialTheme.typography.titleSmall.copy(fontSize = MaterialTheme.typography.bodyLarge.fontSize), maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
      Text(sub, style = MaterialTheme.typography.bodySmall, color = s.muted, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
    }
    Column(horizontalAlignment = Alignment.End) {
      e.amountMinor?.let {
        val sign = if (e.type == cz.druheoci.history.EventType.PAID) "−" else ""
        Text(sign + irisAmount(it), style = MaterialTheme.typography.titleSmall.copy(fontSize = MaterialTheme.typography.bodyLarge.fontSize))
      }
      Text(word, style = MaterialTheme.typography.bodySmall, color = color)
    }
  }
}

@Composable
private fun Header(userName: String, titleModifier: Modifier = Modifier) {
  val dark = false // Iris je vždy světlá
  Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
    androidx.compose.foundation.Image(
        androidx.compose.ui.res.painterResource(if (dark) cz.druheoci.R.drawable.ic_iris_logo_inverse else cz.druheoci.R.drawable.ic_iris_logo),
        contentDescription = "Iris",
        modifier = titleModifier.height(32.dp),
    )
    Spacer(Modifier.weight(1f))
    Box(
        Modifier.size(44.dp).background(MaterialTheme.colorScheme.surfaceContainerHigh, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
      Text(userName.trim().take(1).uppercase().ifBlank { "?" }, style = MaterialTheme.typography.titleMedium)
    }
  }
}

/** Značka Iris (symbol Roh). [inverse] = verze pro tmavou plochu (limetkové tělo). */
@Composable
fun IrisMark(size: androidx.compose.ui.unit.Dp = 28.dp, inverse: Boolean = false) {
  androidx.compose.foundation.Image(
      androidx.compose.ui.res.painterResource(
          if (inverse) cz.druheoci.R.drawable.ic_iris_symbol_inverse else cz.druheoci.R.drawable.ic_iris_symbol),
      contentDescription = null,
      modifier = Modifier.size(size),
  )
}

private enum class Health { OK, BUSY, PROBLEM, OFF }

@Composable
private fun StatusRow(vm: MainViewModel, onCsasLogin: () -> Unit, onOpenSettings: () -> Unit) {
  val voiceError by vm.voiceError.collectAsState()
  val loggedIn by (vm.csas?.loggedIn ?: remember { MutableStateFlow(false) }).collectAsState()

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
    // Vše v pořádku = žádné čipy. Brýle tu nejsou: problém ukazuje jen GlassesBanner, zdroj fotky karta Iris.
    if (vHealth != Health.OK) StatusChip(null, vLabel, vHealth, onOpenSettings)
    if (bHealth != Health.OK && bHealth != Health.OFF) StatusChip(Icons.Filled.AccountBox, bLabel, bHealth) { if (vm.csas != null && !loggedIn) onCsasLogin() else onOpenSettings() }
  }
}

@Composable
private fun StatusChip(icon: ImageVector?, label: String, health: Health, onClick: () -> Unit) {
  val s = LocalSemantic.current
  val (bg, fg) =
      when (health) {
        Health.OK -> s.okContainer to s.accent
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
        GlassesIssue.APP_UPDATE_REQUIRED, GlassesIssue.GLASSES_APP_UNREACHABLE, GlassesIssue.FIRMWARE_UPDATE_REQUIRED -> "Aktualizovat"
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
