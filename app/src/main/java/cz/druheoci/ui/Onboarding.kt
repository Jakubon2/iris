package cz.druheoci.ui

import android.Manifest
import android.content.Intent
import android.provider.Settings as AndroidSettings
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBox
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import cz.druheoci.core.GlassesState
import cz.druheoci.flow.CameraMode
import cz.druheoci.flow.MainViewModel
import cz.druheoci.profile.guessDative
import cz.druheoci.ui.theme.LocalSemantic
import cz.druheoci.voice.ListenState
import kotlinx.coroutines.flow.MutableStateFlow

private const val STEPS = 6

/** Průvodce prvním spuštěním. Každý krok jde přeskočit; vrátit se k němu jde v Nastavení. */
@Composable
fun Onboarding(vm: MainViewModel, callbacks: AppCallbacks, onCsasLogin: () -> Unit) {
  var step by rememberSaveable { mutableIntStateOf(0) }
  val next: () -> Unit = { if (step < STEPS - 1) step += 1 else vm.completeOnboarding() }
  Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 24.dp, vertical = 16.dp)) {
      Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        StepDots(step)
        Spacer(Modifier.weight(1f))
        TextButton(onClick = vm::completeOnboarding) { Text("Přeskočit průvodce", style = MaterialTheme.typography.labelLarge) }
      }
      Column(
          Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top = 12.dp),
          verticalArrangement = Arrangement.spacedBy(18.dp),
      ) {
        when (step) {
          0 -> Welcome()
          1 -> Privacy()
          2 -> Permissions(callbacks)
          3 -> GlassesStep(vm, callbacks)
          4 -> VoiceStep(vm, callbacks)
          else -> ContactStep(vm, onCsasLogin)
        }
      }
      Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 12.dp)) {
        BigButton(if (step == STEPS - 1) "Hotovo, začít" else "Pokračovat", next)
        Row(Modifier.fillMaxWidth()) {
          if (step > 0) TextButton(onClick = { step-- }) { Text("Zpět", style = MaterialTheme.typography.labelLarge) }
          Spacer(Modifier.weight(1f))
          if (step in 2 until STEPS - 1) TextButton(onClick = next) { Text("Tento krok přeskočit", style = MaterialTheme.typography.labelLarge) }
        }
      }
    }
  }
}

@Composable
private fun StepDots(step: Int) {
  Row(
      horizontalArrangement = Arrangement.spacedBy(6.dp),
      modifier = Modifier.semantics(mergeDescendants = true) { contentDescription = "Krok ${step + 1} z $STEPS" },
  ) {
    repeat(STEPS) { i ->
      Box(
          Modifier.height(8.dp).width(if (i == step) 28.dp else 8.dp).background(
              if (i <= step) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
              RoundedCornerShape(50),
          ))
    }
  }
}

@Composable
private fun Hero(icon: ImageVector?, title: String, text: String) {
  Box(
      Modifier.size(88.dp).background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
      contentAlignment = Alignment.Center,
  ) {
    if (icon != null) Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(44.dp))
    else EyesMark(MaterialTheme.colorScheme.primary, 52.dp)
  }
  Text(title, style = MaterialTheme.typography.displaySmall, modifier = Modifier.semantics { heading() })
  Text(text, style = MaterialTheme.typography.bodyLarge)
}

@Composable
private fun Bullet(icon: ImageVector, text: String) {
  Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.Top) {
    Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(28.dp))
    Text(text, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
  }
}

@Composable
private fun Welcome() {
  Hero(null, "Vítejte v Druhých očích", "Strážce vašich plateb, který vidí, co vidíte vy, a řekne vám to do ucha.")
  Bullet(Icons.Filled.Face, "Podíváte se na složenku nebo fakturu a ťuknete na brýle. Nic nepřepisujete.")
  Bullet(Icons.Filled.CheckCircle, "Strážce zkontroluje příjemce podle vaší historie plateb a řekne, jestli je vše v pořádku.")
  Bullet(Icons.Filled.Warning, "Podvodný QR kód nebo podezřelý účet zastaví dřív, než cokoli zaplatíte.")
  Bullet(Icons.Filled.Lock, "Platbu vždy potvrzujete vy – hlasem a otiskem prstu.")
}

@Composable
private fun Privacy() {
  Hero(Icons.Filled.Lock, "Vaše soukromí", "Druhé oči nic nesledují na pozadí.")
  Bullet(Icons.Filled.Face, "Kamera a mikrofon se zapnou jen po ťuknutí nebo stisknutí tlačítka.")
  Bullet(Icons.Filled.Lock, "Fotky se neukládají. QR kód i kontrola příjemce běží přímo v telefonu.")
  Bullet(Icons.Filled.AccountBox, "Údaje o účtu nikam neposíláme – ani k umělé inteligenci.")
  Bullet(Icons.Filled.Person, "Blízká osoba dostane upozornění jen tehdy, když Strážce zastaví podezřelou platbu.")
}

@Composable
private fun Permissions(callbacks: AppCallbacks) {
  val granted by callbacks.grantedPermissions.collectAsState()
  Hero(Icons.Filled.CheckCircle, "Oprávnění", "Aby Druhé oči fungovaly, potřebují tyto přístupy. Telefon se na každý zeptá zvlášť.")
  val items =
      listOf(
          Manifest.permission.BLUETOOTH_CONNECT to "Zařízení v okolí – spojení s brýlemi",
          Manifest.permission.RECORD_AUDIO to "Mikrofon – odpověď „ano“ nebo „ne“",
          Manifest.permission.CAMERA to "Kamera – když nemáte brýle, vyfotí doklad telefon",
          Manifest.permission.ACCESS_FINE_LOCATION to "Poloha – „Kde je nejbližší bankomat?“",
          "android.permission.POST_NOTIFICATIONS" to "Oznámení – upozornění pro blízkou osobu",
      ).filter { it.first in callbacks.allPermissions }
  items.forEach { (perm, label) ->
    val ok = perm in granted
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
      Icon(
          if (ok) Icons.Filled.CheckCircle else Icons.Filled.Warning,
          contentDescription = if (ok) "povoleno" else "zatím nepovoleno",
          tint = if (ok) LocalSemantic.current.ok else LocalSemantic.current.muted,
      )
      Text(label, style = MaterialTheme.typography.bodyLarge)
    }
  }
  if (items.any { it.first !in granted }) BigButton("Povolit", callbacks.requestPermissions, color = MaterialTheme.colorScheme.secondary)
  else Pill("Vše povoleno", Tone.OK, icon = Icons.Filled.CheckCircle)
}

@Composable
private fun GlassesStep(vm: MainViewModel, callbacks: AppCallbacks) {
  val settings by vm.settings.collectAsState()
  val state by vm.glasses.state.collectAsState()
  val issue by vm.glassesIssue.collectAsState()
  Hero(Icons.Filled.Face, "Připojení brýlí", "Brýle Meta se propojí přes aplikaci Meta AI. Ta musí být v telefonu nainstalovaná a brýle spárované.")
  val status =
      when {
        issue != null -> "Brýle vyžadují pozornost" to Tone.WARN
        state == GlassesState.READY -> "Brýle jsou připojené" to Tone.OK
        state == GlassesState.CONNECTING || state == GlassesState.REGISTERING -> "Připojuji…" to Tone.NEUTRAL
        else -> "Brýle zatím nejsou připojené" to Tone.NEUTRAL
      }
  Pill(status.first, status.second, icon = if (status.second == Tone.OK) Icons.Filled.CheckCircle else null)
  IssueBanner(vm, callbacks)
  BigButton("1. Propojit v Meta AI", {
    vm.update { it.copy(camera = CameraMode.GLASSES) }
    callbacks.registerGlasses()
  })
  BigButton("2. Připojit brýle a povolit kameru", {
    vm.update { it.copy(camera = CameraMode.GLASSES) }
    callbacks.connectGlasses()
  })
  SecondaryButton(
      if (settings.camera == CameraMode.PHONE_CAMERA) "✓ Používám kameru telefonu" else "Nemám brýle – použít kameru telefonu",
      { vm.update { it.copy(camera = CameraMode.PHONE_CAMERA) } },
  )
}

@Composable
private fun VoiceStep(vm: MainViewModel, callbacks: AppCallbacks) {
  val listen by vm.listenState.collectAsState()
  val partial by vm.partialText.collectAsState()
  val error by vm.voiceError.collectAsState()
  val result by vm.voiceTest.collectAsState()
  val running by vm.running.collectAsState()
  Hero(null, "Vyzkoušíme hlas", "Druhé oči se zeptají a vy odpovíte. Po krátkém tónu řekněte nahlas „ano“.")
  ListenIndicator(
      listening = listen == ListenState.LISTENING,
      preparing = listen == ListenState.PREPARING,
      partial = partial,
      error = if (listen == ListenState.ERROR) error else null,
  )
  BigButton(if (running) "Poslouchám…" else "Spustit test hlasu", { if (!running) vm.testVoice() })
  result?.let { Pill(it, if (it.contains("funguje")) Tone.OK else Tone.WARN) }
  Text(
      "Když vás aplikace neslyší, zkontrolujte, že je v telefonu stažená čeština pro rozpoznávání řeči. Odpovídat můžete i tlačítky Ano/Ne.",
      style = MaterialTheme.typography.bodyMedium,
      color = LocalSemantic.current.muted,
  )
  SecondaryButton("Nastavení rozpoznávání řeči", onClick = { callbacks.openActivity(Intent(AndroidSettings.ACTION_VOICE_INPUT_SETTINGS)) })
}

@Composable
private fun ContactStep(vm: MainViewModel, onCsasLogin: () -> Unit) {
  val p by vm.profile.collectAsState()
  val session = vm.csas
  val loggedIn by (session?.loggedIn ?: remember { MutableStateFlow(false) }).collectAsState()
  Hero(Icons.Filled.Person, "Kdo vám pomůže", "Když Strážce zastaví podezřelou platbu, nabídne vám zavolat blízké osobě a pošle jí upozornění.")
  OutlinedTextField(
      value = p.userName,
      onValueChange = { v -> vm.updateProfile { it.copy(userName = v) } },
      label = { Text("Vaše jméno") },
      singleLine = true,
      modifier = Modifier.fillMaxWidth(),
  )
  OutlinedTextField(
      value = p.contactName,
      onValueChange = { v -> vm.updateProfile { it.copy(contactName = v, contactDative = guessDative(v)) } },
      label = { Text("Blízká osoba (např. dcera Lenka)") },
      singleLine = true,
      modifier = Modifier.fillMaxWidth(),
  )
  OutlinedTextField(
      value = p.contactPhone,
      onValueChange = { v -> vm.updateProfile { it.copy(contactPhone = v) } },
      label = { Text("Její telefon (nepovinné)") },
      singleLine = true,
      modifier = Modifier.fillMaxWidth(),
  )
  Spacer(Modifier.height(4.dp))
  SectionTitle("Účet v bance")
  when {
    session == null -> Text("Tato verze používá demo banku.", style = MaterialTheme.typography.bodyLarge)
    loggedIn -> Pill("Účet České spořitelny připojen", Tone.OK, icon = Icons.Filled.CheckCircle)
    else -> {
      Text("Připojením účtu Strážce uvidí vaši historii plateb a odpoví na dotazy o zůstatku.", style = MaterialTheme.typography.bodyLarge)
      SecondaryButton("Připojit účet České spořitelny", onCsasLogin)
    }
  }
}
