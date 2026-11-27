package cz.druheoci.ui

import android.content.Intent
import android.provider.Settings as AndroidSettings
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import cz.druheoci.R
import cz.druheoci.core.GlassesState
import cz.druheoci.core.Timing
import cz.druheoci.core.fake.DemoData
import cz.druheoci.flow.CameraMode
import cz.druheoci.flow.MainViewModel
import cz.druheoci.profile.guessDative
import cz.druheoci.ui.activity.Badge
import cz.druheoci.ui.activity.FilterChipIris
import cz.druheoci.ui.activity.Glyph
import cz.druheoci.ui.activity.GlyphIcon
import cz.druheoci.ui.activity.GroupLabel
import cz.druheoci.ui.activity.ListCard
import cz.druheoci.ui.activity.RadioRow
import cz.druheoci.ui.activity.RowDivider
import cz.druheoci.ui.activity.ScreenTitle
import cz.druheoci.ui.activity.Segmented
import cz.druheoci.ui.activity.SetRow
import cz.druheoci.ui.activity.SubTopBar
import cz.druheoci.ui.activity.SwitchRow
import cz.druheoci.ui.theme.LocalSemantic
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

/**
 * Nastavení ve vzhledu Iris (mockup `docs/design/iris/06-nastaveni.html`): skupiny jako bílé karty s řádky,
 * přepínače, segmentové volby, profil a blízká osoba v podobrazovkách. Hlas a „Pro vývojáře“ jsou v samostatné podobrazovce
 * za malým odkazem úplně dole – běžný uživatel je nevidí.
 */
@Composable
fun SettingsScreen(vm: MainViewModel, callbacks: AppCallbacks, onCsasLogin: () -> Unit) {
  var sub by rememberSaveable { mutableIntStateOf(SUB_NONE) }
  when (sub) {
    SUB_PROFILE -> {
      BackHandler { sub = SUB_NONE }
      ProfileEdit(vm) { sub = SUB_NONE }
      return
    }
    SUB_CONTACT -> {
      BackHandler { sub = SUB_NONE }
      ContactEdit(vm) { sub = SUB_NONE }
      return
    }
    SUB_DEV -> {
      BackHandler { sub = SUB_NONE }
      DeveloperScreen(vm, callbacks) { sub = SUB_NONE }
      return
    }
  }

  val p by vm.profile.collectAsState()
  val s by vm.settings.collectAsState()
  val sem = LocalSemantic.current
  val snackbar = remember { SnackbarHostState() }
  val scope = rememberCoroutineScope()
  // Krátká hláška dole (mini pop-up); TalkBack ji přečte (liveRegion).
  val popup: (String) -> Unit = { msg ->
    scope.launch {
      snackbar.currentSnackbarData?.dismiss()
      snackbar.showSnackbar(msg, duration = SnackbarDuration.Short)
    }
  }
  Box(Modifier.fillMaxSize()) {
  Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
    ScreenTitle("Nastavení")

    // Profil
    ListCard {
      Row(
          Modifier.fillMaxWidth()
              .defaultMinSize(minHeight = 64.dp)
              .clickable(role = Role.Button, onClickLabel = "Upravit profil") { sub = SUB_PROFILE }
              .semantics(mergeDescendants = true) {}
              .padding(16.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(14.dp),
      ) {
        Box(Modifier.size(44.dp).background(sem.line, CircleShape), contentAlignment = Alignment.Center) {
          Text(p.userName.trim().take(1).uppercase().ifEmpty { "?" }, style = MaterialTheme.typography.titleMedium)
        }
        Column(Modifier.weight(1f)) {
          Text(p.userName.ifBlank { "Vaše jméno" }, style = MaterialTheme.typography.titleSmall)
          Text(
              "Oslovení: ${if (p.feminine) "„zaplatila jste“" else "„zaplatil jste“"}",
              style = MaterialTheme.typography.bodySmall,
              color = sem.muted,
          )
        }
        Chevron()
      }
    }

    GroupLabel("Výuka")
    ListCard {
      SetRow(
          "Co Iris umí",
          "5 krátkých lekcí s hlasem a cvičením. Projít znovu kdykoli.",
          Glyph.Res(R.drawable.ic_act_glasses),
          onClick = { TutorialNav.open = true },
      ) { Chevron() }
    }

    GroupLabel("Blízká osoba a rodinný dohled")
    ListCard {
      val name = p.contactName.ifBlank { "Blízká osoba" }
      val hint =
          listOfNotNull(
                  p.contactDative.takeIf { it.isNotBlank() }?.let { "Volat: $it" },
                  p.contactPhone.takeIf { it.isNotBlank() } ?: "jen ukázka hovoru",
              )
              .joinToString(" · ")
      SetRow(name, hint, Glyph.Vector(Icons.Outlined.Person), onClick = { sub = SUB_CONTACT }) { Chevron() }
      RowDivider()
      SwitchRow(
          "Upozornit blízkou osobu",
          p.familyAlerts,
          "Když Iris zastaví podezřelou platbu, ${p.contactName.ifBlank { "blízká osoba" }} dostane upozornění.",
          Glyph.Vector(Icons.Outlined.Notifications),
      ) { v -> vm.updateProfile { it.copy(familyAlerts = v) } }
    }

    GroupLabel("Platby hlasem")
    ListCard {
      Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
        val limit = Bridge.voiceLimit(s)
        Text("Platby hlasem bez otisku do:", style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(bottom = 10.dp))
        Segmented(
            options = listOf(0, 200, 500, 1000),
            selected = limit ?: 0,
            label = { kc -> if (kc == 0) "Vždy otisk" else if (kc == 1000) "1 000 Kč" else "$kc Kč" },
            enabled = limit != null,
        ) { kc -> Bridge.setVoiceLimit(vm, kc) }
        Text(
            "Jen známým příjemcům. Nahlášené, nové a neobvyklé platby vždy s otiskem prstu." +
                if (limit == null) " (Funkce se zapne v příští verzi.)" else "",
            style = MaterialTheme.typography.bodySmall,
            color = sem.muted,
            modifier = Modifier.padding(top = 10.dp),
        )
      }
    }

    GroupLabel("Na pozadí")
    ListCard {
      val running = Bridge.serviceState(vm)?.collectAsState()?.value
      val setter = callbacks.setBackgroundService
      SwitchRow(
          "Fungovat i se zhasnutým telefonem",
          running ?: false,
          when {
            setter == null -> "Zatím nezapojeno – aplikace musí být na obrazovce."
            running == true -> "Běží. Ťuknutí na brýle funguje i s telefonem v kapse."
            else -> "Ťuknutí na brýle bude fungovat i s telefonem v kapse (trvalé oznámení)."
          },
          Glyph.Res(R.drawable.ic_act_smartphone),
      ) { v -> setter?.invoke(v) }
    }

    GroupLabel("Přístupnost")
    ListCard {
      SwitchRow("Pomalejší řeč", p.slowSpeech, glyph = Glyph.Res(R.drawable.ic_act_graphic_eq)) { v -> vm.updateProfile { it.copy(slowSpeech = v) } }
      RowDivider()
      SwitchRow("Velké písmo", p.largeText, glyph = Glyph.Res(R.drawable.ic_act_text_size)) { v -> vm.updateProfile { it.copy(largeText = v) } }
      RowDivider()
      SwitchRow("Vysoký kontrast", p.highContrast, glyph = Glyph.Res(R.drawable.ic_act_contrast)) { v -> vm.updateProfile { it.copy(highContrast = v) } }
      RowDivider()
      SwitchRow("Vibrace při varování", p.haptics, "Výrazné vibrace, když Iris zastaví platbu.", Glyph.Res(R.drawable.ic_act_vibration)) { v ->
        vm.updateProfile { it.copy(haptics = v) }
      }
    }

    GroupLabel("Účet České spořitelny")
    ListCard {
      val session = vm.csas
      val loggedIn by (session?.loggedIn ?: remember { MutableStateFlow(false) }).collectAsState()
      val bank = Glyph.Res(R.drawable.ic_act_bank)
      when {
        session == null -> SetRow("Demo banka", "V tomto buildu chybí přístup k API Spořitelny – platí demo banka.", bank, role = null)
        loggedIn -> {
          SetRow("Připojeno (sandbox)", "Zůstatek, výdaje a platby jdou přes API Spořitelny.", bank, role = null)
          RowDivider()
          SetRow("Odpojit účet", glyph = Glyph.Res(R.drawable.ic_act_link), onClick = session::logout)
        }
        else ->
            SetRow("Připojit účet Spořitelny", "Teď platí demo banka.", Glyph.Res(R.drawable.ic_act_link), onClick = onCsasLogin) { Chevron() }
      }
    }

    GroupLabel("Brýle")
    ListCard {
      Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
        Text("Zdroj obrazu", style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(bottom = 10.dp))
        val main = listOf(CameraMode.GLASSES, CameraMode.PHONE_CAMERA)
        Segmented(main, s.camera.takeIf { it in main }, { it.label }) { m -> vm.update { it.copy(camera = m) } }
      }
      Box(Modifier.padding(horizontal = 16.dp)) { IssueBanner(vm, callbacks) }
      RowDivider()
      val gState by vm.glasses.state.collectAsState()
      val regFlag by vm.glasses.isRegistered.collectAsState()
      val connected = gState == GlassesState.READY
      val registered = regFlag || connected || gState == GlassesState.CONNECTING
      SetRow(
          "Propojit v Meta AI",
          if (registered) "Iris je propojená." else null,
          Glyph.Res(R.drawable.ic_act_link),
          onClick = {
            if (registered) {
              popup("Iris je už propojená v Meta AI.")
            } else {
              callbacks.registerGlasses()
              popup("Otevírám aplikaci Meta AI…")
            }
          },
      ) {
        GlyphIcon(Glyph.Res(R.drawable.ic_act_open_in_new), sem.muted, 20.dp)
      }
      RowDivider()
      GlassesConnectRow(
          connected = connected,
          connecting = gState == GlassesState.CONNECTING,
          onClick = {
            if (connected) {
              popup("Brýle jsou připojené.")
            } else {
              callbacks.connectGlasses()
              popup(if (registered) "Připojuji brýle…" else "Připojuji brýle… Nejdřív ale propojte Iris v Meta AI.")
            }
          },
      )
    }

    Text(
        "Iris – prototyp z hackathonu. Peníze se neposílají naostro, platby jsou demo nebo sandbox banky.",
        style = MaterialTheme.typography.bodySmall,
        color = sem.muted,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(top = 32.dp, bottom = 16.dp, start = 8.dp, end = 8.dp),
    )

    DeveloperLink { sub = SUB_DEV }
    Spacer(Modifier.height(8.dp))
  }
  SnackbarHost(
      snackbar,
      Modifier.align(Alignment.BottomCenter).padding(horizontal = 16.dp, vertical = 12.dp),
  ) { data ->
    Snackbar(
        data,
        shape = MaterialTheme.shapes.small,
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
    )
  }
  }
}

private const val SUB_NONE = 0
private const val SUB_PROFILE = 1
private const val SUB_CONTACT = 2
private const val SUB_DEV = 3

@Composable
private fun Chevron() {
  Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = null, tint = LocalSemantic.current.muted, modifier = Modifier.size(22.dp))
}

/** „Připojit brýle“; připojené brýle = zelená ikona brýlí a text „Brýle připojené“. */
@Composable
private fun GlassesConnectRow(connected: Boolean, connecting: Boolean, onClick: () -> Unit) {
  val sem = LocalSemantic.current
  Row(
      Modifier.fillMaxWidth()
          .defaultMinSize(minHeight = 56.dp)
          .clickable(role = Role.Button, onClick = onClick)
          .semantics(mergeDescendants = true) {}
          .padding(horizontal = 16.dp, vertical = 14.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    GlyphIcon(Glyph.Res(R.drawable.ic_act_glasses), if (connected) sem.ok else MaterialTheme.colorScheme.onSurface, 21.dp)
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
      Text(
          if (connected) "Brýle připojené" else "Připojit brýle",
          style = MaterialTheme.typography.titleSmall,
          color = if (connected) sem.ok else MaterialTheme.colorScheme.onSurface,
      )
      val hint =
          when {
            connected -> "Stačí ťuknout na brýle."
            connecting -> "Připojuji…"
            else -> null
          }
      hint?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = sem.muted) }
    }
    Chevron()
  }
}

/** Nenápadný odkaz do vývojářské podobrazovky: drobný text, ale dotyková plocha 48 dp. */
@Composable
private fun DeveloperLink(onClick: () -> Unit) {
  Box(
      Modifier.fillMaxWidth()
          .defaultMinSize(minHeight = 48.dp)
          .clickable(role = Role.Button, onClickLabel = "Otevřít", onClick = onClick)
          .semantics { contentDescription = "Pro vývojáře" },
      contentAlignment = Alignment.Center,
  ) {
    Text("Pro vývojáře", style = MaterialTheme.typography.labelSmall, color = LocalSemantic.current.muted.copy(alpha = 0.7f))
  }
}

// ---------- podobrazovky ----------

@Composable
private fun SubPage(title: String, intro: String, onBack: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
  Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
    SubTopBar(title, onBack)
    Text(
        intro,
        style = MaterialTheme.typography.bodyMedium,
        color = LocalSemantic.current.muted,
        modifier = Modifier.padding(top = 8.dp, bottom = 20.dp),
    )
    content()
    PrimaryButton("Uložit", onBack, Modifier.padding(top = 20.dp))
    Spacer(Modifier.height(24.dp))
  }
}

@Composable
private fun IrisField(value: String, label: String, modifier: Modifier = Modifier, onChange: (String) -> Unit) {
  OutlinedTextField(
      value = value,
      onValueChange = onChange,
      label = { Text(label) },
      singleLine = true,
      shape = MaterialTheme.shapes.small,
      colors =
          OutlinedTextFieldDefaults.colors(
              focusedBorderColor = MaterialTheme.colorScheme.onSurface,
              unfocusedBorderColor = MaterialTheme.colorScheme.outline,
              focusedLabelColor = LocalSemantic.current.muted,
              unfocusedLabelColor = LocalSemantic.current.muted,
              focusedContainerColor = MaterialTheme.colorScheme.surface,
              unfocusedContainerColor = MaterialTheme.colorScheme.surface,
              cursorColor = MaterialTheme.colorScheme.onSurface,
          ),
      modifier = modifier.fillMaxWidth(),
  )
}

@Composable
private fun ProfileEdit(vm: MainViewModel, onBack: () -> Unit) {
  val p by vm.profile.collectAsState()
  SubPage("Profil", "Jméno a oslovení používá Iris, když mluví do brýlí.", onBack) {
    IrisField(p.userName, "Vaše jméno") { v -> vm.updateProfile { it.copy(userName = v) } }
    GroupLabel("Jak vás má aplikace oslovovat")
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      FilterChipIris("„zaplatila jste“", p.feminine) { vm.updateProfile { it.copy(feminine = true) } }
      FilterChipIris("„zaplatil jste“", !p.feminine) { vm.updateProfile { it.copy(feminine = false) } }
    }
  }
}

@Composable
private fun ContactEdit(vm: MainViewModel, onBack: () -> Unit) {
  val p by vm.profile.collectAsState()
  val sem = LocalSemantic.current
  SubPage(
      "Blízká osoba",
      "Když Iris zastaví podezřelou platbu, nabídne vám zavolat blízké osobě a pošle jí upozornění.",
      onBack,
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
      IrisField(p.contactName, "Jméno (např. Lenka)") { v -> vm.updateProfile { it.copy(contactName = v, contactDative = guessDative(v)) } }
      IrisField(p.contactDative, "Komu volat? (3. pád, např. Lence)") { v -> vm.updateProfile { it.copy(contactDative = v) } }
      IrisField(p.contactPhone, "Telefon (prázdné = jen ukázka hovoru)") { v -> vm.updateProfile { it.copy(contactPhone = v) } }
    }
    ListCard(Modifier.padding(top = 16.dp)) {
      SwitchRow(
          "Upozornit blízkou osobu",
          p.familyAlerts,
          "Když Iris zastaví podezřelou platbu, ${p.contactName.ifBlank { "blízká osoba" }} dostane upozornění.",
          Glyph.Vector(Icons.Outlined.Notifications),
      ) { v -> vm.updateProfile { it.copy(familyAlerts = v) } }
    }
    val who = p.contactName.ifBlank { "Blízká osoba" }
    val me = p.userName.ifBlank { "Uživatel" }
    GroupLabel("Co $who dostane (ukázka)")
    ListCard {
      Row(Modifier.padding(16.dp).semantics(mergeDescendants = true) {}, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        IrisMark(size = 24.dp, inverse = false)
        Column {
          Text("$me: Iris zastavila platbu", style = MaterialTheme.typography.titleSmall)
          Text(
              "Iris zastavila platbu na podezřelý účet. $me nic nezaplatil${if (p.feminine) "a" else ""}.",
              style = MaterialTheme.typography.bodyMedium,
              color = sem.muted,
              modifier = Modifier.padding(top = 2.dp),
          )
        }
      }
    }
  }
}

// ---------- tlačítka ----------

@Composable
private fun PrimaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, sub: String? = null) {
  Button(
      onClick = onClick,
      modifier = modifier.fillMaxWidth().defaultMinSize(minHeight = 50.dp),
      shape = MaterialTheme.shapes.small,
      colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
  ) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(vertical = 4.dp)) {
      Text(text, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
      sub?.let { Text(it, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 1.dp)) }
    }
  }
}

@Composable
private fun SmallSecondary(text: String, onClick: () -> Unit) {
  OutlinedButton(
      onClick = onClick,
      modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp),
      shape = MaterialTheme.shapes.small,
      colors = ButtonDefaults.outlinedButtonColors(containerColor = MaterialTheme.colorScheme.surface),
  ) {
    Text(text, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface, textAlign = TextAlign.Center)
  }
}

// ---------- pro vývojáře ----------

/** Podobrazovka „Pro vývojáře“: skupina Hlas a vše vývojářské (Připravit demo, scénář, latence…). */
@Composable
private fun DeveloperScreen(vm: MainViewModel, callbacks: AppCallbacks, onBack: () -> Unit) {
  Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
    SubTopBar("Pro vývojáře", onBack)
    VoiceGroup(vm, callbacks)
    DeveloperSection(vm)
    Spacer(Modifier.height(24.dp))
  }
}

@Composable
private fun VoiceGroup(vm: MainViewModel, callbacks: AppCallbacks) {
  val sem = LocalSemantic.current
  GroupLabel("Hlas")
  ListCard {
    val voice by vm.voiceStatus.collectAsState()
    SetRow(voice, glyph = Glyph.Res(R.drawable.ic_act_graphic_eq), role = null)
    RowDivider()
    val st by vm.settings.collectAsState()
    SwitchRow(
        "Hlas ElevenLabs (online)",
        st.cloudVoice,
        if (vm.cloudVoiceConfigured) "Přirozenější hlas pro věty bez nahrávky. Jen s demo účtem nebo sandboxem Spořitelny, jinak hlas telefonu."
        else "V sestavení chybí klíč ElevenLabs – mluví hlas telefonu.",
    ) { v -> vm.update { it.copy(cloudVoice = v) } }
    RowDivider()
    SetRow(
        "Nastavení rozpoznávání řeči",
        glyph = Glyph.Res(R.drawable.ic_act_graphic_eq),
        onClick = { callbacks.openActivity(Intent(AndroidSettings.ACTION_VOICE_INPUT_SETTINGS)) },
    ) {
      GlyphIcon(Glyph.Res(R.drawable.ic_act_open_in_new), sem.muted, 20.dp)
    }
  }
}

@Composable
private fun DeveloperSection(vm: MainViewModel) {
  val s by vm.settings.collectAsState()
  val timings by vm.timings.collectAsState()
  val sem = LocalSemantic.current

  GroupLabel("Vývojářské")
  ListCard {
    SetRow("Data účtu", role = null) { Text(vm.accountData.sourceLabel, style = MaterialTheme.typography.labelMedium, color = sem.muted) }
  }

  GroupLabel("Zdroj obrazu (vše)")
  ListCard {
    CameraMode.entries.forEachIndexed { i, m ->
      if (i > 0) RowDivider()
      RadioRow(m.label, s.camera == m) { vm.update { it.copy(camera = m) } }
    }
  }

  GroupLabel("Scénář (vzorový obrázek a simulované brýle)")
  ListCard {
    DemoData.Scenario.entries.forEachIndexed { i, sc ->
      if (i > 0) RowDivider()
      RadioRow(sc.title, s.scenario == sc) { vm.update { it.copy(scenario = sc) } }
    }
  }

  GroupLabel("Části aplikace")
  ListCard {
    SwitchRow("Číst QR z fotky (ML Kit)", s.realQrReader) { v -> vm.update { it.copy(realQrReader = v) } }
    RowDivider()
    SwitchRow("Bez QR číst text faktury (OCR)", s.readInvoices) { v -> vm.update { it.copy(readInvoices = v) } }
    RowDivider()
    SwitchRow("Hlas (TTS a rozpoznávání)", s.voice) { v -> vm.update { it.copy(voice = v) } }
    RowDivider()
    SwitchRow(
        "Mikrofon brýlí (experiment)",
        s.glassesMic,
        "Vypnuto: zvuk do brýlí v plné kvalitě, poslouchá telefon. Zapnuto: telefonní Bluetooth, horší zvuk.",
    ) { v -> vm.update { it.copy(glassesMic = v) } }
    RowDivider()
    SwitchRow("Otisk prstu", s.biometric) { v -> vm.update { it.copy(biometric = v) } }
    RowDivider()
    SwitchRow("Demo režim (titulky pro projektor)", s.demoMode) { v -> vm.update { it.copy(demoMode = v) } }
    RowDivider()
    SwitchRow("Demo poloha: Brandejsovo nám., Praha 6", s.demoLocation) { v -> vm.update { it.copy(demoLocation = v) } }
    if (vm.csas != null) {
      RowDivider()
      SwitchRow("Platit přes API Spořitelny (sandbox)", s.payViaCsas) { v -> vm.update { it.copy(payViaCsas = v) } }
    }
  }

  LatencyPanel(timings)

  Column(Modifier.padding(top = 20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
    PrimaryButton("Připravit demo", vm::prepareDemo, sub = "vynulovat platby, vždy otisk, mikrofon telefonu, hlas Jany")
    vm.voicePrewarm.collectAsState().value?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
    SmallSecondary("Znovu spustit průvodce", vm::restartOnboarding)
    SmallSecondary("Statistika zkoušek") { StatsNav.open = true }
    SmallSecondary("Smazat přehled", vm.historyStore::clear)
  }
}

@Composable
private fun LatencyPanel(timings: List<Timing>) {
  val sem = LocalSemantic.current
  GroupLabel("Latence poslední interakce")
  ListCard {
    if (timings.isEmpty()) {
      Text("Zatím nic změřeno.", style = MaterialTheme.typography.bodyMedium, color = sem.muted, modifier = Modifier.padding(16.dp))
      return@ListCard
    }
    timings.forEachIndexed { i, t ->
      if (i > 0) HorizontalDivider(Modifier.padding(horizontal = 16.dp), thickness = 1.dp, color = sem.line)
      Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}.padding(horizontal = 16.dp, vertical = 12.dp)) {
        Text(t.phase, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = sem.muted)
        val slow = t.ms > 1500
        Text(
            "${t.ms.toString().reversed().chunked(3).joinToString(" ").reversed()} ms" + if (slow) " · pomalé" else "",
            style = MaterialTheme.typography.labelMedium,
            color = if (slow) sem.warn else MaterialTheme.colorScheme.onSurface,
        )
      }
    }
  }
}
