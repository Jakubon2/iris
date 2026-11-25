package cz.druheoci.ui

import android.content.Intent
import android.provider.Settings as AndroidSettings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import cz.druheoci.core.Timing
import cz.druheoci.core.fake.DemoData
import cz.druheoci.flow.CameraMode
import cz.druheoci.flow.MainViewModel
import cz.druheoci.profile.guessDative
import cz.druheoci.ui.theme.LocalSemantic
import kotlinx.coroutines.flow.MutableStateFlow

@Composable
fun SettingsScreen(vm: MainViewModel, callbacks: AppCallbacks, onCsasLogin: () -> Unit) {
  val p by vm.profile.collectAsState()
  val s by vm.settings.collectAsState()
  Column(
      Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 16.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp),
  ) {
    Text("Nastavení", style = MaterialTheme.typography.headlineLarge, modifier = Modifier.semantics { heading() })

    Section("Profil") {
      OutlinedTextField(
          value = p.userName,
          onValueChange = { v -> vm.updateProfile { it.copy(userName = v) } },
          label = { Text("Vaše jméno") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
      )
      Text("Jak vás má aplikace oslovovat", style = MaterialTheme.typography.bodyMedium)
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(selected = p.feminine, onClick = { vm.updateProfile { it.copy(feminine = true) } }, label = { Text("„zaplatila jste“") })
        FilterChip(selected = !p.feminine, onClick = { vm.updateProfile { it.copy(feminine = false) } }, label = { Text("„zaplatil jste“") })
      }
    }

    Section("Blízká osoba a rodinný dohled") {
      OutlinedTextField(
          value = p.contactName,
          onValueChange = { v -> vm.updateProfile { it.copy(contactName = v, contactDative = guessDative(v)) } },
          label = { Text("Jméno (např. Lenka)") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
      )
      OutlinedTextField(
          value = p.contactDative,
          onValueChange = { v -> vm.updateProfile { it.copy(contactDative = v) } },
          label = { Text("Komu volat? (3. pád, např. Lence)") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
      )
      OutlinedTextField(
          value = p.contactPhone,
          onValueChange = { v -> vm.updateProfile { it.copy(contactPhone = v) } },
          label = { Text("Telefon (prázdné = jen ukázka hovoru)") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
      )
      Toggle(
          "Upozornit blízkou osobu",
          p.familyAlerts,
          "Když Strážce zastaví podezřelou platbu, ${p.contactName.ifBlank { "blízká osoba" }} dostane upozornění.",
      ) { v -> vm.updateProfile { it.copy(familyAlerts = v) } }
    }

    Section("Platby hlasem") {
      val limit = Bridge.voiceLimit(s)
      Text(
          "Platby hlasem bez otisku do:",
          style = MaterialTheme.typography.titleSmall,
      )
      FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        listOf(0, 200, 500, 1000).forEach { kc ->
          FilterChip(
              selected = (limit ?: 500) == kc,
              enabled = limit != null,
              onClick = { Bridge.setVoiceLimit(vm, kc) },
              label = { Text(if (kc == 0) "Vždy otisk" else "$kc Kč") },
          )
        }
      }
      Text(
          "Jen známým příjemcům. Nahlášené, nové a neobvyklé platby vždy s otiskem prstu." +
              if (limit == null) " (Funkce se zapne v příští verzi.)" else "",
          style = MaterialTheme.typography.bodyMedium,
          color = LocalSemantic.current.muted,
      )
    }

    Section("Na pozadí") {
      val running = Bridge.serviceState(vm)?.collectAsState()?.value
      val setter = callbacks.setBackgroundService
      Toggle(
          "Fungovat i se zhasnutým telefonem",
          running ?: false,
          when {
            setter == null -> "Zatím nezapojeno – aplikace musí být na obrazovce."
            running == true -> "Běží. Ťuknutí na brýle funguje i s telefonem v kapse."
            else -> "Ťuknutí na brýle bude fungovat i s telefonem v kapse (trvalé oznámení)."
          },
      ) { v -> setter?.invoke(v) }
    }

    Section("Přístupnost") {
      Toggle("Pomalejší řeč", p.slowSpeech) { v -> vm.updateProfile { it.copy(slowSpeech = v) } }
      Toggle("Velké písmo", p.largeText) { v -> vm.updateProfile { it.copy(largeText = v) } }
      Toggle("Vysoký kontrast", p.highContrast) { v -> vm.updateProfile { it.copy(highContrast = v) } }
      Toggle("Vibrace při varování", p.haptics, "Výrazné vibrace, když Strážce zastaví platbu.") { v ->
        vm.updateProfile { it.copy(haptics = v) }
      }
    }

    Section("Koncept: Strážce v bankovní aplikaci") {
      Text("Ukázka, jak by Strážce žil jako funkce bankovní aplikace (např. George). Jen koncept.", style = MaterialTheme.typography.bodyLarge)
      BigButton("Otevřít koncept", { cz.druheoci.ui.concept.ConceptNav.open = true })
    }

    Section("Účet České spořitelny") {
      val session = vm.csas
      val loggedIn by (session?.loggedIn ?: remember { MutableStateFlow(false) }).collectAsState()
      when {
        session == null -> Text("V tomto buildu chybí přístup k API Spořitelny – platí demo banka.", style = MaterialTheme.typography.bodyLarge)
        loggedIn -> {
          Text("Připojeno (sandbox). Zůstatek, výdaje a platby jdou přes API Spořitelny.", style = MaterialTheme.typography.bodyLarge)
          SecondaryButton("Odpojit účet", session::logout)
        }
        else -> BigButton("Připojit účet Spořitelny", onCsasLogin)
      }
    }

    Section("Brýle") {
      Text("Zdroj obrazu", style = MaterialTheme.typography.titleSmall)
      FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        listOf(CameraMode.GLASSES, CameraMode.PHONE_CAMERA).forEach { m ->
          FilterChip(selected = s.camera == m, onClick = { vm.update { it.copy(camera = m) } }, label = { Text(m.label) })
        }
      }
      IssueBanner(vm, callbacks)
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        SecondaryButton("Propojit v Meta AI", callbacks.registerGlasses, Modifier.weight(1f))
        SecondaryButton("Připojit brýle", callbacks.connectGlasses, Modifier.weight(1f))
      }
    }

    Section("Hlas") {
      val voice by vm.voiceStatus.collectAsState()
      Text(voice, style = MaterialTheme.typography.bodyLarge)
      SecondaryButton("Nastavení rozpoznávání řeči", onClick = {
        callbacks.openActivity(Intent(AndroidSettings.ACTION_VOICE_INPUT_SETTINGS))
      })
    }

    DeveloperSection(vm, callbacks)

    Text(
        "Druhé oči – prototyp z hackathonu. Peníze se neposílají naostro, platby jsou demo nebo sandbox banky.",
        style = MaterialTheme.typography.bodySmall,
        color = LocalSemantic.current.muted,
    )
  }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
  Card(
      Modifier.fillMaxWidth(),
      colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
      shape = MaterialTheme.shapes.large,
  ) {
    Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
      SectionTitle(title)
      content()
    }
  }
}

@Composable
private fun DeveloperSection(vm: MainViewModel, callbacks: AppCallbacks) {
  var open by rememberSaveable { mutableStateOf(false) }
  TextButton(
      onClick = { open = !open },
      modifier = Modifier.semantics { stateDescription = if (open) "rozbaleno" else "sbaleno" },
  ) {
    Text(if (open) "Pro vývojáře ▲" else "Pro vývojáře ▼", style = MaterialTheme.typography.titleMedium)
  }
  if (!open) return
  val s by vm.settings.collectAsState()
  val timings by vm.timings.collectAsState()
  Section("Pro vývojáře") {
    Text("Data účtu: ${vm.accountData.sourceLabel}", style = MaterialTheme.typography.bodyMedium)
    Text("Zdroj obrazu (vše)", style = MaterialTheme.typography.titleSmall)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
      CameraMode.entries.forEach { m ->
        FilterChip(selected = s.camera == m, onClick = { vm.update { it.copy(camera = m) } }, label = { Text(m.label) })
      }
    }
    Text("Scénář (vzorový obrázek a simulované brýle)", style = MaterialTheme.typography.titleSmall)
    DemoData.Scenario.entries.forEach { sc ->
      FilterChip(selected = s.scenario == sc, onClick = { vm.update { it.copy(scenario = sc) } }, label = { Text(sc.title) })
    }
    Toggle("Číst QR z fotky (ML Kit)", s.realQrReader) { v -> vm.update { it.copy(realQrReader = v) } }
    Toggle("Bez QR číst text faktury (OCR)", s.readInvoices) { v -> vm.update { it.copy(readInvoices = v) } }
    Toggle("Hlas (TTS a rozpoznávání)", s.voice) { v -> vm.update { it.copy(voice = v) } }
    Toggle(
        "Mikrofon brýlí (experiment)",
        s.glassesMic,
        "Vypnuto: zvuk do brýlí v plné kvalitě, poslouchá telefon. Zapnuto: telefonní Bluetooth, horší zvuk.",
    ) { v -> vm.update { it.copy(glassesMic = v) } }
    Toggle("Otisk prstu", s.biometric) { v -> vm.update { it.copy(biometric = v) } }
    Toggle("Demo režim (titulky pro projektor)", s.demoMode) { v -> vm.update { it.copy(demoMode = v) } }
    Toggle("Demo poloha: Brandejsovo nám., Praha 6", s.demoLocation) { v -> vm.update { it.copy(demoLocation = v) } }
    if (vm.csas != null) Toggle("Platit přes API Spořitelny (sandbox)", s.payViaCsas) { v -> vm.update { it.copy(payViaCsas = v) } }
    LatencyPanel(timings)
    androidx.compose.material3.Button(
        onClick = vm::prepareDemo,
        modifier = Modifier.fillMaxWidth(),
    ) { Text("Připravit demo (vynulovat platby, vždy otisk, mikrofon telefonu)") }
    SecondaryButton("Znovu spustit průvodce", vm::restartOnboarding)
    SecondaryButton("Statistika zkoušek", { StatsNav.open = true })
    SecondaryButton("Smazat přehled", vm.historyStore::clear)
  }
}

@Composable
private fun LatencyPanel(timings: List<Timing>) {
  Text("Latence poslední interakce", style = MaterialTheme.typography.titleSmall)
  if (timings.isEmpty()) {
    Text("Zatím nic změřeno.", style = MaterialTheme.typography.bodyMedium)
    return
  }
  val s = LocalSemantic.current
  timings.forEach { t ->
    Row(Modifier.fillMaxWidth()) {
      Text(t.phase, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
      Text("${t.ms} ms", style = MaterialTheme.typography.labelLarge, color = if (t.ms > 1500) s.danger else MaterialTheme.colorScheme.onSurface)
    }
  }
}
