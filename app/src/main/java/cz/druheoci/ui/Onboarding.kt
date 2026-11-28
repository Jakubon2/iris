package cz.druheoci.ui

import android.Manifest
import android.content.Intent
import android.provider.Settings as AndroidSettings
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import cz.druheoci.R
import cz.druheoci.core.GlassesState
import cz.druheoci.flow.CameraMode
import cz.druheoci.flow.MainViewModel
import cz.druheoci.profile.guessDative
import cz.druheoci.ui.theme.Iris
import cz.druheoci.ui.theme.LocalSemantic
import cz.druheoci.voice.ListenState
import kotlin.math.hypot
import kotlinx.coroutines.flow.MutableStateFlow

private const val STEPS = 7

/**
 * Průvodce prvním spuštěním (mockup `docs/design/iris/08-pruvodce.html`). Sedm kroků se stejnou kostrou:
 * nahoře zpět, tečky postupu a „Přeskočit průvodce“, dole „Pokračovat“ a u kroků 3–6 „Tento krok přeskočit“.
 * Kruhy z rohu jen na uvítací obrazovce. Vrátit se k průvodci jde v Nastavení.
 */
@Composable
fun Onboarding(
    vm: MainViewModel,
    callbacks: AppCallbacks,
    onCsasLogin: () -> Unit,
    // Krok drží volající (MainScreen): přihlášení do Spořitelny průvodce dočasně nahradí, a kdyby byl
    // krok jen tady, po návratu by průvodce začal od začátku.
    stepState: androidx.compose.runtime.MutableIntState = rememberSaveable { mutableIntStateOf(0) },
) {
  var step by stepState
  val next: () -> Unit = { if (step < STEPS - 1) step += 1 else vm.completeOnboarding() }
  val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
  Box(
      Modifier.fillMaxSize()
          .background(MaterialTheme.colorScheme.background)
          .then(if (step == 0) Modifier.kitCornerRings(dark) else Modifier)) {
    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 20.dp)) {
      Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        if (step > 0) {
          IconButton(onClick = { step-- }, modifier = Modifier.padding(end = 4.dp)) {
            Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Zpět", tint = MaterialTheme.colorScheme.onBackground)
          }
        }
        StepDots(step)
        Spacer(Modifier.weight(1f))
        TextButton(onClick = vm::completeOnboarding) {
          Text("Přeskočit průvodce", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onBackground)
        }
      }
      Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(bottom = 16.dp)) {
        Text(
            "Krok ${step + 1} z $STEPS",
            style = MaterialTheme.typography.bodySmall,
            color = LocalSemantic.current.muted,
            modifier = Modifier.padding(top = 16.dp),
        )
        when (step) {
          0 -> Welcome()
          1 -> Privacy()
          2 -> Permissions(callbacks)
          3 -> GlassesStep(vm, callbacks)
          4 -> VoiceStep(vm, callbacks)
          5 -> ContactStep(vm)
          else -> AccountStep(vm, onCsasLogin)
        }
      }
      Column(Modifier.padding(top = 8.dp, bottom = 12.dp)) {
        KitPrimaryButton(if (step == STEPS - 1) "Hotovo, začít" else "Pokračovat", next)
        if (step in 2 until STEPS - 1) {
          TextButton(onClick = next, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
            Text("Tento krok přeskočit", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onBackground)
          }
        }
      }
    }
  }
}

@Composable
private fun StepDots(step: Int) {
  Row(
      horizontalArrangement = Arrangement.spacedBy(5.dp),
      verticalAlignment = Alignment.CenterVertically,
      modifier = Modifier.semantics(mergeDescendants = true) { contentDescription = "Krok ${step + 1} z $STEPS" },
  ) {
    repeat(STEPS) { i ->
      Box(
          Modifier.height(6.dp)
              .width(if (i == step) 22.dp else 6.dp)
              .background(
                  if (i <= step) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.outline,
                  RoundedCornerShape(50),
              ))
    }
  }
}

/** Nadpis a úvodní věta kroku. */
@Composable
private fun StepHead(title: String, lead: String) {
  Text(
      title,
      style = MaterialTheme.typography.headlineLarge,
      color = MaterialTheme.colorScheme.onBackground,
      modifier = Modifier.padding(top = 6.dp, bottom = 10.dp).semantics { heading() },
  )
  Text(
      lead,
      style = MaterialTheme.typography.bodyLarge,
      color = LocalSemantic.current.muted,
      modifier = Modifier.padding(bottom = 22.dp),
  )
}

/** Řádek „ikona + věta“ v bílém seznamu. */
@Composable
private fun PromiseRow(glyph: KitGlyph, text: String) {
  Row(
      Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
      horizontalArrangement = Arrangement.spacedBy(14.dp),
      verticalAlignment = Alignment.Top,
  ) {
    KitTile { KitIcon(glyph) }
    Text(text, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f).padding(top = 7.dp))
  }
}

@Composable
private fun PromiseList(items: List<Pair<KitGlyph, String>>) {
  KitList {
    items.forEachIndexed { i, (g, t) ->
      if (i > 0) KitDivider()
      PromiseRow(g, t)
    }
  }
}

// ---------- 1. Vítejte ----------

@Composable
private fun Welcome() {
  val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
  Column(Modifier.padding(top = 26.dp, bottom = 30.dp).semantics(mergeDescendants = true) { contentDescription = "Iris, concept for Česká spořitelna" }) {
    Image(
        painterResource(if (dark) R.drawable.ic_iris_logo_inverse else R.drawable.ic_iris_logo),
        contentDescription = null,
        modifier = Modifier.height(36.dp),
    )
    Text(
        "concept for Česká spořitelna",
        style = MaterialTheme.typography.bodySmall,
        color = LocalSemantic.current.muted,
        modifier = Modifier.padding(top = 6.dp),
    )
  }
  StepHead("Vítejte v Iris", "Hlídá vaše platby. Vidí, co vidíte vy, a řekne vám to do ucha.")
  PromiseList(
      listOf(
          KitGlyph.EYE to "Podíváte se na složenku nebo fakturu a ťuknete na brýle. Nic nepřepisujete.",
          KitGlyph.SHIELD_CHECK to "Iris zkontroluje příjemce podle vaší historie plateb a řekne, jestli je vše v pořádku.",
          KitGlyph.SHIELD_X to "Podvodný QR kód nebo podezřelý účet zastaví dřív, než cokoli zaplatíte.",
          KitGlyph.FINGERPRINT to "Platbu vždy potvrzujete vy – hlasem a otiskem prstu.",
      ))
}

// ---------- 2. Soukromí ----------

@Composable
private fun Privacy() {
  StepHead("Vaše soukromí", "Iris nic nesleduje na pozadí.")
  PromiseList(
      listOf(
          KitGlyph.TOUCH to "Kamera a mikrofon se zapnou jen po ťuknutí nebo stisknutí tlačítka.",
          KitGlyph.PHONE to "Fotky se neukládají. QR kód i kontrola příjemce běží přímo v telefonu.",
          KitGlyph.LOCK to "Údaje o účtu nikam neposíláme – ani k umělé inteligenci.",
          KitGlyph.PERSON to "Blízká osoba dostane upozornění jen tehdy, když Iris zastaví podezřelou platbu.",
      ))
}

// ---------- 3. Oprávnění ----------

private data class Perm(val id: String, val glyph: KitGlyph, val title: String, val sub: String)

@Composable
private fun Permissions(callbacks: AppCallbacks) {
  val granted by callbacks.grantedPermissions.collectAsState()
  val s = LocalSemantic.current
  // Velké písmo: stav pod názvem, jinak se název láme po slovech.
  val large = LocalDensity.current.fontScale >= 1.3f || MaterialTheme.typography.bodyMedium.fontSize.value > 15f
  StepHead("Oprávnění", "Aby Iris fungovala, potřebuje tyto přístupy. Telefon se na každý zeptá zvlášť.")
  val items =
      listOf(
              Perm(Manifest.permission.BLUETOOTH_CONNECT, KitGlyph.BLUETOOTH, "Zařízení v okolí", "Spojení s brýlemi"),
              Perm(Manifest.permission.RECORD_AUDIO, KitGlyph.MIC, "Mikrofon", "Odpověď „ano“ nebo „ne“"),
              Perm(Manifest.permission.CAMERA, KitGlyph.CAMERA, "Kamera", "Když nemáte brýle, vyfotí doklad telefon"),
              Perm(Manifest.permission.ACCESS_FINE_LOCATION, KitGlyph.PIN, "Poloha", "„Kde je nejbližší bankomat?“"),
              Perm("android.permission.POST_NOTIFICATIONS", KitGlyph.BELL, "Oznámení", "Upozornění pro blízkou osobu"),
          )
          .filter { it.id in callbacks.allPermissions }
  KitList {
    items.forEachIndexed { i, p ->
      if (i > 0) KitDivider()
      val ok = p.id in granted
      val status = if (ok) "povoleno" else "zatím nepovoleno"
      Row(
          Modifier.fillMaxWidth()
              .padding(horizontal = 16.dp, vertical = 12.dp)
              .semantics(mergeDescendants = true) { contentDescription = "${p.title}, ${p.sub}, $status" },
          horizontalArrangement = Arrangement.spacedBy(14.dp),
          verticalAlignment = Alignment.CenterVertically,
      ) {
        KitTile { KitIcon(p.glyph) }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
          val c = if (ok) s.ok else s.warn
          val statusChip: @Composable () -> Unit = {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Icon(if (ok) Icons.Outlined.Check else Icons.Outlined.Info, contentDescription = null, tint = c, modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(4.dp))
              Text(status, style = MaterialTheme.typography.labelMedium, color = c)
            }
          }
          if (large) {
            Text(p.title, style = MaterialTheme.typography.titleSmall)
            Text(p.sub, style = MaterialTheme.typography.bodySmall, color = s.muted)
            statusChip()
          } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Text(p.title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
              statusChip()
            }
            Text(p.sub, style = MaterialTheme.typography.bodySmall, color = s.muted)
          }
        }
      }
    }
  }
  Spacer(Modifier.height(12.dp))
  if (items.any { it.id !in granted }) KitOutlineButton("Povolit", callbacks.requestPermissions, glyph = KitGlyph.SHIELD)
  else KitNote("Vše povoleno", ok = true)
}

// ---------- 4. Brýle ----------

@Composable
private fun GlassesStep(vm: MainViewModel, callbacks: AppCallbacks) {
  val settings by vm.settings.collectAsState()
  val state by vm.glasses.state.collectAsState()
  val issue by vm.glassesIssue.collectAsState()
  val s = LocalSemantic.current
  StepHead("Připojení brýlí", "Brýle Meta se propojí přes aplikaci Meta AI. Ta musí být v telefonu nainstalovaná a brýle spárované.")
  val connecting = state == GlassesState.CONNECTING || state == GlassesState.REGISTERING
  val ready = state == GlassesState.READY
  KitList {
    Row(
        Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 18.dp).semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
      when {
        issue != null -> KitEmblem(s.warnContainer, s.warn) { KitIcon(KitGlyph.WARNING, tint = s.warn, size = 22.dp) }
        ready -> KitEmblem(s.inverse, s.accent, ringColor = MaterialTheme.colorScheme.onSurface) {
          Icon(Icons.Outlined.Check, contentDescription = null, tint = s.accent, modifier = Modifier.size(22.dp))
        }
        connecting -> KitEmblem(MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.onSurface) {
          CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 1.6.dp, color = MaterialTheme.colorScheme.onSurface)
        }
        else -> KitEmblem(MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.onSurface) { KitIcon(KitGlyph.GLASSES, size = 22.dp) }
      }
      Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            when {
              issue != null -> "Brýle vyžadují pozornost"
              ready -> "Brýle jsou připojené"
              connecting -> "Připojuji…"
              else -> "Brýle zatím nejsou připojené"
            },
            style = MaterialTheme.typography.titleMedium,
        )
        if (ready || connecting) Text("Ray-Ban Meta", style = MaterialTheme.typography.bodySmall, color = s.muted)
      }
    }
  }
  Spacer(Modifier.height(12.dp))
  IssueBanner(vm, callbacks)
  if (issue != null) Spacer(Modifier.height(12.dp))
  KitList {
    // 1. registrace v Meta AI – hotová, jakmile se brýle připojují nebo jsou připojené.
    GlassesActionRow(
        n = "1",
        title = "Propojit v Meta AI",
        sub = "Otevře aplikaci Meta AI",
        status =
            when {
              ready || state == GlassesState.CONNECTING || state == GlassesState.NO_PERMISSION -> RowStatus.DONE
              state == GlassesState.REGISTERING -> RowStatus.BUSY
              else -> RowStatus.GO
            },
    ) {
      vm.update { it.copy(camera = CameraMode.GLASSES) }
      callbacks.registerGlasses()
    }
    KitDivider()
    GlassesActionRow(
        n = "2",
        title = "Připojit brýle a povolit kameru",
        sub = "Brýle musí být zapnuté",
        status =
            when {
              ready -> RowStatus.DONE
              state == GlassesState.CONNECTING -> RowStatus.BUSY
              else -> RowStatus.GO
            },
    ) {
      vm.update { it.copy(camera = CameraMode.GLASSES) }
      callbacks.connectGlasses()
    }
  }
  if (!ready) {
    val phone = settings.camera == CameraMode.PHONE_CAMERA
    Row(
        Modifier.fillMaxWidth()
            .padding(top = 6.dp)
            .heightIn(min = 48.dp)
            .clip(MaterialTheme.shapes.small)
            .clickable { vm.update { it.copy(camera = CameraMode.PHONE_CAMERA) } }
            .padding(horizontal = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
      if (phone) Icon(Icons.Outlined.Check, contentDescription = null, tint = s.ok, modifier = Modifier.size(20.dp))
      else KitIcon(KitGlyph.CAMERA, size = 20.dp)
      Text(
          if (phone) "Používám kameru telefonu" else "Nemám brýle – použít kameru telefonu",
          style = MaterialTheme.typography.labelLarge,
          color = MaterialTheme.colorScheme.onBackground,
      )
    }
  }
}

private enum class RowStatus { GO, BUSY, DONE }

@Composable
private fun GlassesActionRow(n: String, title: String, sub: String, status: RowStatus, onClick: () -> Unit) {
  val s = LocalSemantic.current
  Row(
      Modifier.fillMaxWidth().defaultMinSize(minHeight = 64.dp).clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 14.dp),
      horizontalArrangement = Arrangement.spacedBy(14.dp),
      verticalAlignment = Alignment.CenterVertically,
  ) {
    KitTile { Text(n, style = MaterialTheme.typography.titleSmall) }
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
      Text(title, style = MaterialTheme.typography.titleSmall)
      Text(sub, style = MaterialTheme.typography.bodySmall, color = s.muted)
    }
    when (status) {
      RowStatus.DONE ->
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.Check, contentDescription = null, tint = s.ok, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text("hotovo", style = MaterialTheme.typography.labelMedium, color = s.ok)
          }
      RowStatus.BUSY ->
          CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 1.6.dp, color = MaterialTheme.colorScheme.onSurface)
      RowStatus.GO ->
          Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = null, tint = s.muted, modifier = Modifier.size(20.dp))
    }
  }
}

// ---------- 5. Hlas ----------

@Composable
private fun VoiceStep(vm: MainViewModel, callbacks: AppCallbacks) {
  val listen by vm.listenState.collectAsState()
  val partial by vm.partialText.collectAsState()
  val error by vm.voiceError.collectAsState()
  val result by vm.voiceTest.collectAsState()
  val running by vm.running.collectAsState()
  val s = LocalSemantic.current
  StepHead("Vyzkoušíme hlas", "Iris se zeptá a vy odpovíte. Po krátkém tónu řekněte nahlas „ano“.")
  val listening = listen == ListenState.LISTENING
  val preparing = listen == ListenState.PREPARING
  val failed = listen == ListenState.ERROR && error != null
  val done = !running && result != null
  Column(
      Modifier.fillMaxWidth().kitGlowPanel(MaterialTheme.shapes.medium).padding(20.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      KitDot(
          when {
            failed -> Iris.AmberOnDark
            listening -> s.accent
            done -> s.accent
            else -> Color(0xFF7C838D)
          },
          live = listening,
      )
      Text(
          when {
            failed -> "Neslyším"
            listening -> "Poslouchám"
            preparing -> "Připravuji mikrofon"
            running -> "Iris mluví"
            done -> "Hotovo"
            else -> "Test hlasu"
          },
          style = MaterialTheme.typography.labelMedium,
          color = s.onInverse,
      )
    }
    when {
      listening -> {
        KitWave()
        Text(
            partial?.takeIf { it.isNotBlank() }?.let { "„$it“" } ?: "Řekněte nahlas „ano“.",
            style = MaterialTheme.typography.bodyMedium,
            fontStyle = FontStyle.Italic,
            color = s.mutedOnInverse,
        )
      }
      failed -> Text(error.orEmpty(), style = MaterialTheme.typography.titleLarge, color = s.onInverse)
      done && !partial.isNullOrBlank() -> Text("„$partial“", style = MaterialTheme.typography.titleLarge, color = s.onInverse)
      else -> Text("„Vyzkoušíme hlas. Po tónu řekněte ano.“", style = MaterialTheme.typography.titleLarge, color = s.onInverse)
    }
  }
  Spacer(Modifier.height(12.dp))
  KitOutlineButton(if (running) "Poslouchám…" else "Spustit test hlasu", { if (!running) vm.testVoice() }, glyph = KitGlyph.MIC, enabled = !running)
  result?.let {
    Spacer(Modifier.height(12.dp))
    KitNote(it, ok = it.contains("funguje"))
  }
  Text(
      "Když vás aplikace neslyší, zkontrolujte, že je v telefonu stažená čeština pro rozpoznávání řeči. Odpovídat můžete i tlačítky Ano/Ne.",
      style = MaterialTheme.typography.bodyMedium,
      color = s.muted,
      modifier = Modifier.padding(top = 16.dp),
  )
  Row(
      Modifier.fillMaxWidth()
          .padding(top = 6.dp)
          .heightIn(min = 48.dp)
          .clip(MaterialTheme.shapes.small)
          .clickable { callbacks.openActivity(Intent(AndroidSettings.ACTION_VOICE_INPUT_SETTINGS)) }
          .padding(horizontal = 2.dp),
      horizontalArrangement = Arrangement.spacedBy(10.dp),
      verticalAlignment = Alignment.CenterVertically,
  ) {
    KitIcon(KitGlyph.MIC, size = 20.dp)
    Text("Nastavení rozpoznávání řeči", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onBackground)
  }
}

// ---------- 6. Blízká osoba ----------

@Composable
private fun ContactStep(vm: MainViewModel) {
  val p by vm.profile.collectAsState()
  StepHead("Kdo vám pomůže", "Když Iris zastaví podezřelou platbu, nabídne vám zavolat blízké osobě a pošle jí upozornění.")
  Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    KitField(p.userName, { v -> vm.updateProfile { it.copy(userName = v) } }, "Vaše jméno")
    KitField(
        p.contactName,
        { v -> vm.updateProfile { it.copy(contactName = v, contactDative = guessDative(v)) } },
        "Blízká osoba (např. dcera Lenka)",
    )
    KitField(p.contactPhone, { v -> vm.updateProfile { it.copy(contactPhone = v) } }, "Její telefon (nepovinné)", phone = true)
  }
}

@Composable
private fun KitField(value: String, onChange: (String) -> Unit, label: String, phone: Boolean = false) {
  OutlinedTextField(
      value = value,
      onValueChange = onChange,
      label = { Text(label) },
      singleLine = true,
      shape = MaterialTheme.shapes.small,
      keyboardOptions = if (phone) KeyboardOptions(keyboardType = KeyboardType.Phone) else KeyboardOptions.Default,
      colors =
          OutlinedTextFieldDefaults.colors(
              focusedContainerColor = MaterialTheme.colorScheme.surface,
              unfocusedContainerColor = MaterialTheme.colorScheme.surface,
              focusedBorderColor = MaterialTheme.colorScheme.onSurface,
              unfocusedBorderColor = MaterialTheme.colorScheme.outline,
              focusedLabelColor = LocalSemantic.current.muted,
              unfocusedLabelColor = LocalSemantic.current.muted,
              cursorColor = MaterialTheme.colorScheme.onSurface,
          ),
      modifier = Modifier.fillMaxWidth(),
  )
}

// ---------- 7. Účet v bance ----------

@Composable
private fun AccountStep(vm: MainViewModel, onCsasLogin: () -> Unit) {
  val session = vm.csas
  val loggedIn by (session?.loggedIn ?: remember { MutableStateFlow(false) }).collectAsState()
  val s = LocalSemantic.current
  when {
    session == null -> {
      StepHead("Účet v bance", "Tato verze používá demo banku.")
      KitList { KitInfoRow(KitGlyph.FLASK, "Demo banka", "Peníze se neposílají naostro, platby jsou demo nebo sandbox banky.") }
    }
    loggedIn -> {
      StepHead("Účet v bance", "Připojením účtu Iris uvidí vaši historii plateb a odpoví na dotazy o zůstatku.")
      KitNote("Účet České spořitelny připojen", ok = true)
      Spacer(Modifier.height(12.dp))
      KitList { KitInfoRow(KitGlyph.BANK, "Česká spořitelna", "Sandbox · historie plateb a dotazy hlasem") }
    }
    else -> {
      StepHead("Účet v bance", "Připojením účtu Iris uvidí vaši historii plateb a odpoví na dotazy o zůstatku.")
      KitList { KitInfoRow(KitGlyph.BANK, "Česká spořitelna", "Přihlášení v sandboxu") }
      Spacer(Modifier.height(12.dp))
      KitOutlineButton("Připojit účet České spořitelny", onCsasLogin, glyph = KitGlyph.LINK)
      Text(
          "Bez připojení platí demo banka. Peníze se neposílají naostro.",
          style = MaterialTheme.typography.bodyMedium,
          color = s.muted,
          modifier = Modifier.padding(top = 16.dp),
      )
    }
  }
}

// =====================================================================================================
// Sdílené prvky Iris pro průvodce, přihlášení k bance, statistiku a koncept (spec §6–7, iris.css).
// Prefix Kit, aby se nepletly s prvky v Components.kt.
// =====================================================================================================

/** Bílý seznam / karta (`.list`). Ve vysokém kontrastu s obrysem 1,5 dp. */
@Composable
internal fun KitList(modifier: Modifier = Modifier, color: Color = MaterialTheme.colorScheme.surface, content: @Composable ColumnScope.() -> Unit) {
  val s = LocalSemantic.current
  val shape = MaterialTheme.shapes.medium
  Surface(
      color = color,
      shape = shape,
      modifier = modifier.fillMaxWidth().then(if (s.highContrast) Modifier.border(1.5.dp, MaterialTheme.colorScheme.outline, shape) else Modifier),
  ) {
    Column(content = content)
  }
}

@Composable
internal fun KitDivider(modifier: Modifier = Modifier) {
  HorizontalDivider(modifier, thickness = 1.dp, color = LocalSemantic.current.line)
}

/** Čtvercová ikona v seznamu (`.ico`): 36 dp, zaoblení 8. */
@Composable
internal fun KitTile(
    bg: Color = MaterialTheme.colorScheme.surfaceVariant,
    size: Dp = 36.dp,
    content: @Composable BoxScope.() -> Unit,
) {
  Box(Modifier.size(size).background(bg, MaterialTheme.shapes.small), contentAlignment = Alignment.Center, content = content)
}

/** Řádek „ikona, název, popis“ (`.it`). */
@Composable
internal fun KitInfoRow(
    glyph: KitGlyph,
    title: String,
    sub: String?,
    modifier: Modifier = Modifier,
    trailing: (@Composable RowScope.() -> Unit)? = null,
) {
  Row(
      modifier.fillMaxWidth().defaultMinSize(minHeight = 64.dp).padding(horizontal = 16.dp, vertical = 14.dp),
      horizontalArrangement = Arrangement.spacedBy(14.dp),
      verticalAlignment = Alignment.CenterVertically,
  ) {
    KitTile { KitIcon(glyph) }
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
      Text(title, style = MaterialTheme.typography.titleSmall)
      sub?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = LocalSemantic.current.muted) }
    }
    trailing?.invoke(this)
  }
}

/** Primární tlačítko (`.btn.pri`): grafit, 50 dp, zaoblení 8. */
@Composable
internal fun KitPrimaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
  Button(
      onClick = onClick,
      enabled = enabled,
      shape = MaterialTheme.shapes.small,
      colors =
          ButtonDefaults.buttonColors(
              containerColor = MaterialTheme.colorScheme.primary,
              contentColor = MaterialTheme.colorScheme.onPrimary,
          ),
      modifier = modifier.fillMaxWidth().defaultMinSize(minHeight = 50.dp),
  ) {
    Text(text, style = MaterialTheme.typography.labelLarge)
  }
}

/** Sekundární tlačítko (`.btn.sec2`): bílé s obrysem. */
@Composable
internal fun KitOutlineButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    glyph: KitGlyph? = null,
    icon: ImageVector? = null,
    enabled: Boolean = true,
) {
  val fg = MaterialTheme.colorScheme.onSurface
  OutlinedButton(
      onClick = onClick,
      enabled = enabled,
      shape = MaterialTheme.shapes.small,
      border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
      colors =
          ButtonDefaults.outlinedButtonColors(
              containerColor = MaterialTheme.colorScheme.surface,
              contentColor = fg,
              disabledContainerColor = MaterialTheme.colorScheme.surface,
              disabledContentColor = LocalSemantic.current.muted,
          ),
      modifier = modifier.fillMaxWidth().defaultMinSize(minHeight = 50.dp),
  ) {
    val tint = if (enabled) fg else LocalSemantic.current.muted
    glyph?.let { KitIcon(it, tint = tint, size = 20.dp) }
    icon?.let { Icon(it, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp)) }
    if (glyph != null || icon != null) Spacer(Modifier.width(8.dp))
    Text(text, style = MaterialTheme.typography.labelLarge)
  }
}

/** Štítek přes celou šířku: grafitový s limetkovou fajfkou, nebo jantarový. */
@Composable
internal fun KitNote(text: String, ok: Boolean) {
  val s = LocalSemantic.current
  Row(
      Modifier.fillMaxWidth()
          .background(if (ok) s.inverse else s.warnContainer, MaterialTheme.shapes.small)
          .padding(horizontal = 14.dp, vertical = 12.dp),
      horizontalArrangement = Arrangement.spacedBy(10.dp),
      verticalAlignment = Alignment.CenterVertically,
  ) {
    Icon(
        if (ok) Icons.Outlined.CheckCircle else Icons.Outlined.Warning,
        contentDescription = null,
        tint = if (ok) s.accent else s.warn,
        modifier = Modifier.size(20.dp),
    )
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
        color = if (ok) s.onInverse else MaterialTheme.colorScheme.onSurface,
    )
  }
}

/** Stavový znak s kruhy (`.emb`): kruh s ikonou a dvěma soustřednými linkami (22 % a 10 %). */
@Composable
internal fun KitEmblem(
    bg: Color,
    fg: Color,
    size: Dp = 44.dp,
    ringColor: Color = fg,
    content: @Composable BoxScope.() -> Unit,
) {
  val r1 = if (size >= 56.dp) 12.dp else 9.dp
  val r2 = if (size >= 56.dp) 25.dp else 18.dp
  Box(
      Modifier.size(size + r2 * 2).drawBehind {
        val c = Offset(this.size.width / 2, this.size.height / 2)
        val base = size.toPx() / 2
        drawCircle(ringColor.copy(alpha = 0.22f), radius = base + r1.toPx(), center = c, style = Stroke(1.dp.toPx()))
        drawCircle(ringColor.copy(alpha = 0.10f), radius = base + r2.toPx(), center = c, style = Stroke(1.dp.toPx()))
      },
      contentAlignment = Alignment.Center,
  ) {
    Box(Modifier.size(size).background(bg, CircleShape), contentAlignment = Alignment.Center, content = content)
  }
}

/** Stavová tečka (`.dot`, `.dot.live`). */
@Composable
internal fun KitDot(color: Color, live: Boolean = false) {
  Box(
      Modifier.size(13.dp).drawBehind {
        val c = Offset(size.width / 2, size.height / 2)
        if (live) {
          drawCircle(color.copy(alpha = 0.10f), radius = 6.5.dp.toPx(), center = c)
          drawCircle(color.copy(alpha = 0.22f), radius = 5.dp.toPx(), center = c)
        }
        drawCircle(color, radius = 3.5.dp.toPx(), center = c)
      })
}

/** Vlna hlasu (`.wave`) – statická, limetková na tmavé. */
@Composable
internal fun KitWave(color: Color = LocalSemantic.current.accent) {
  Canvas(Modifier.size(width = 39.dp, height = 28.dp).semantics { contentDescription = "Poslouchám" }) {
    val heights = listOf(8, 18, 26, 14, 22, 10, 6)
    val w = 3.dp.toPx()
    val gap = 3.dp.toPx()
    heights.forEachIndexed { i, hDp ->
      val h = hDp.dp.toPx()
      val x = i * (w + gap) + w / 2
      drawLine(color, Offset(x, (size.height - h) / 2 + w / 2), Offset(x, (size.height + h) / 2 - w / 2), strokeWidth = w, cap = StrokeCap.Round)
    }
  }
}

/**
 * Kruhy z pravého horního rohu na světlé obrazovce (spec §6 „Úvod a průvodce“): střed 104 % / −4 %, krok 14 dp,
 * linka grafit 9 %, limetková záře 58 %, maska do 460 dp.
 */
internal fun Modifier.kitCornerRings(dark: Boolean): Modifier =
    drawBehind {
      val c = Offset(size.width * 1.04f, -size.height * 0.04f)
      val glow = 270.dp.toPx()
      val lime = Iris.Lime
      drawCircle(
          Brush.radialGradient(
              0f to lime.copy(alpha = if (dark) 0.30f else 0.58f),
              (130f / 270f) to lime.copy(alpha = if (dark) 0.08f else 0.20f),
              1f to lime.copy(alpha = 0f),
              center = c,
              radius = glow,
          ),
          radius = glow,
          center = c,
      )
      val line = if (dark) Color.White else Iris.Ink
      val base = if (dark) 0.07f else 0.09f
      val step = 14.dp.toPx()
      val full = 180.dp.toPx()
      val end = 460.dp.toPx()
      val stroke = Stroke(1.dp.toPx())
      var r = step
      while (r < end) {
        val mask = if (r <= full) 1f else 1f - (r - full) / (end - full)
        drawCircle(line.copy(alpha = base * mask), radius = r, center = c, style = stroke)
        r += step
      }
    }

/**
 * Tmavý panel se zářením a kruhy z rohu (`.glow`, spec §6 „Karta Iris, shrnutí měsíce“): střed 108 % / −14 %,
 * krok 13 dp, bílá 5,5 %, záře 42 % → 0 v 58 %.
 */
@Composable
internal fun Modifier.kitGlowPanel(shape: Shape, glowColor: Color = Iris.Lime): Modifier {
  val bg = LocalSemantic.current.inverse
  return this.clip(shape).background(bg).drawBehind { drawGlow(glowColor) }
}

private fun DrawScope.drawGlow(glowColor: Color) {
  val c = Offset(size.width * 1.08f, -size.height * 0.14f)
  val far = hypot(c.x, size.height - c.y)
  drawRect(
      Brush.radialGradient(
          0f to glowColor.copy(alpha = 0.42f),
          0.32f to glowColor.copy(alpha = 0.12f),
          0.58f to glowColor.copy(alpha = 0f),
          center = c,
          radius = far,
      ))
  val step = 13.dp.toPx()
  val stroke = Stroke(1.dp.toPx())
  var r = step
  while (r < far) {
    drawCircle(Color.White.copy(alpha = 0.055f), radius = r, center = c, style = stroke)
    r += step
  }
}

/** Ikony, které `material-icons-core` nemá (Material Symbols Outlined, tah ~1,6 na 24). */
internal enum class KitGlyph {
  EYE, SHIELD, SHIELD_CHECK, SHIELD_X, FINGERPRINT, TOUCH, PHONE, LOCK, PERSON,
  BLUETOOTH, MIC, CAMERA, PIN, BELL, GLASSES, BANK, FLASK, CHART, LINK, HOURGLASS, WARNING, TREND, BLOCK, CASH,
}

@Composable
internal fun KitIcon(glyph: KitGlyph, tint: Color = MaterialTheme.colorScheme.onSurface, size: Dp = 20.dp) {
  when (glyph) {
    KitGlyph.LOCK -> Icon(Icons.Outlined.Lock, contentDescription = null, tint = tint, modifier = Modifier.size(size))
    KitGlyph.PERSON -> Icon(Icons.Outlined.Person, contentDescription = null, tint = tint, modifier = Modifier.size(size))
    KitGlyph.PIN -> Icon(Icons.Outlined.LocationOn, contentDescription = null, tint = tint, modifier = Modifier.size(size))
    KitGlyph.BELL -> Icon(Icons.Outlined.Notifications, contentDescription = null, tint = tint, modifier = Modifier.size(size))
    KitGlyph.WARNING -> Icon(Icons.Outlined.Warning, contentDescription = null, tint = tint, modifier = Modifier.size(size))
    else -> Canvas(Modifier.size(size)) { drawGlyph(glyph, tint) }
  }
}

private fun DrawScope.drawGlyph(g: KitGlyph, color: Color) {
  val u = size.minDimension / 24f
  fun p(x: Float, y: Float) = Offset(x * u, y * u)
  val stroke = Stroke(width = 1.6f * u, cap = StrokeCap.Round, join = StrokeJoin.Round)
  fun path(block: Path.() -> Unit) = drawPath(Path().apply(block), color, style = stroke)
  fun line(x1: Float, y1: Float, x2: Float, y2: Float) = drawLine(color, p(x1, y1), p(x2, y2), strokeWidth = stroke.width, cap = StrokeCap.Round)
  fun circle(x: Float, y: Float, r: Float) = drawCircle(color, radius = r * u, center = p(x, y), style = stroke)
  fun Path.m(x: Float, y: Float) = moveTo(x * u, y * u)
  fun Path.l(x: Float, y: Float) = lineTo(x * u, y * u)
  fun Path.q(cx: Float, cy: Float, x: Float, y: Float) = quadraticTo(cx * u, cy * u, x * u, y * u)
  fun shield() = path {
    m(12f, 3f); l(19f, 5.8f); l(19f, 11.5f); q(19f, 18f, 12f, 21f); q(5f, 18f, 5f, 11.5f); l(5f, 5.8f); close()
  }
  fun arc(cx: Float, cy: Float, r: Float, start: Float, sweep: Float) =
      drawArc(color, start, sweep, false, topLeft = p(cx - r, cy - r), size = Size(2 * r * u, 2 * r * u), style = stroke)
  when (g) {
    KitGlyph.EYE -> {
      path { m(2f, 12f); q(12f, 2.5f, 22f, 12f); q(12f, 21.5f, 2f, 12f); close() }
      circle(12f, 12f, 3.2f)
    }
    KitGlyph.SHIELD -> shield()
    KitGlyph.SHIELD_CHECK -> {
      shield()
      path { m(9f, 12f); l(11.2f, 14.2f); l(15.2f, 10f) }
    }
    KitGlyph.SHIELD_X -> {
      shield()
      line(9.6f, 9.6f, 14.4f, 14.4f)
      line(14.4f, 9.6f, 9.6f, 14.4f)
    }
    KitGlyph.FINGERPRINT -> {
      arc(12f, 12f, 8.5f, 200f, 140f)
      arc(12f, 13f, 5.5f, 180f, 180f)
      line(6.5f, 13f, 6.5f, 17f)
      line(17.5f, 13f, 17.5f, 19f)
      arc(12f, 13f, 2.5f, 180f, 180f)
      line(9.5f, 13f, 9.5f, 20f)
      line(14.5f, 13f, 14.5f, 17f)
      line(12f, 13f, 12f, 21f)
    }
    KitGlyph.TOUCH -> {
      path { m(9.5f, 13f); l(9.5f, 6.5f); q(9.5f, 5f, 11f, 5f); q(12.5f, 5f, 12.5f, 6.5f); l(12.5f, 11f) }
      path { m(12.5f, 10.5f); l(17f, 11.5f); q(18.5f, 12f, 18.3f, 13.6f); l(17.5f, 19f); q(17.2f, 21f, 15f, 21f); l(12f, 21f); q(10.5f, 21f, 9.6f, 19.8f); l(6.3f, 15.6f); q(5.6f, 14.5f, 6.6f, 13.7f); q(7.6f, 13f, 8.6f, 13.9f); l(9.5f, 15f) }
      arc(11f, 6.5f, 4.5f, 160f, 220f)
    }
    KitGlyph.PHONE -> {
      drawRoundRect(color, topLeft = p(6.5f, 2.5f), size = Size(11f * u, 19f * u), cornerRadius = androidx.compose.ui.geometry.CornerRadius(2.2f * u), style = stroke)
      line(10.8f, 18.5f, 13.2f, 18.5f)
    }
    KitGlyph.BLUETOOTH -> path { m(7f, 7.5f); l(16.5f, 16.5f); l(12f, 21f); l(12f, 3f); l(16.5f, 7.5f); l(7f, 16.5f) }
    KitGlyph.MIC -> {
      drawRoundRect(color, topLeft = p(9f, 3f), size = Size(6f * u, 11f * u), cornerRadius = androidx.compose.ui.geometry.CornerRadius(3f * u), style = stroke)
      arc(12f, 11f, 6f, 0f, 180f)
      line(12f, 17f, 12f, 21f)
    }
    KitGlyph.CAMERA -> {
      path { m(3f, 8.5f); q(3f, 7f, 4.5f, 7f); l(8f, 7f); l(9.5f, 4.8f); l(14.5f, 4.8f); l(16f, 7f); l(19.5f, 7f); q(21f, 7f, 21f, 8.5f); l(21f, 17.5f); q(21f, 19f, 19.5f, 19f); l(4.5f, 19f); q(3f, 19f, 3f, 17.5f); close() }
      circle(12f, 12.8f, 3.6f)
    }
    KitGlyph.GLASSES -> {
      path { m(2.5f, 10f); l(10f, 10f); l(9.4f, 14.2f); q(9f, 16f, 7.2f, 16f); l(5.3f, 16f); q(3.5f, 16f, 3.1f, 14.2f); close() }
      path { m(21.5f, 10f); l(14f, 10f); l(14.6f, 14.2f); q(15f, 16f, 16.8f, 16f); l(18.7f, 16f); q(20.5f, 16f, 20.9f, 14.2f); close() }
      path { m(10f, 10.5f); q(12f, 9f, 14f, 10.5f) }
    }
    KitGlyph.BANK -> {
      path { m(3f, 9f); l(12f, 4f); l(21f, 9f); close() }
      line(6f, 11.5f, 6f, 17f)
      line(10f, 11.5f, 10f, 17f)
      line(14f, 11.5f, 14f, 17f)
      line(18f, 11.5f, 18f, 17f)
      line(3f, 20f, 21f, 20f)
    }
    KitGlyph.FLASK -> {
      line(8.5f, 3f, 15.5f, 3f)
      path { m(10f, 3f); l(10f, 9f); l(4.8f, 18.6f); q(4f, 21f, 6.5f, 21f); l(17.5f, 21f); q(20f, 21f, 19.2f, 18.6f); l(14f, 9f); l(14f, 3f) }
      line(7f, 15f, 17f, 15f)
    }
    KitGlyph.CHART -> {
      line(5f, 16f, 5f, 20f)
      line(9f, 14f, 9f, 20f)
      line(13f, 16f, 13f, 20f)
      line(17f, 12f, 17f, 20f)
      line(21f, 15f, 21f, 20f)
      path { m(4f, 11f); l(9f, 6f); l(13f, 9f); l(20f, 3.5f) }
    }
    KitGlyph.LINK -> {
      path { m(10f, 14f); q(8.5f, 12.5f, 10f, 11f); l(13f, 8f); q(16f, 5f, 18.5f, 7.5f); q(21f, 10f, 18f, 13f); l(16.5f, 14.5f) }
      path { m(14f, 10f); q(15.5f, 11.5f, 14f, 13f); l(11f, 16f); q(8f, 19f, 5.5f, 16.5f); q(3f, 14f, 6f, 11f); l(7.5f, 9.5f) }
    }
    KitGlyph.HOURGLASS -> {
      line(6f, 3f, 18f, 3f)
      line(6f, 21f, 18f, 21f)
      path { m(7.5f, 3f); l(7.5f, 6.5f); q(7.5f, 9f, 12f, 12f); q(16.5f, 15f, 16.5f, 17.5f); l(16.5f, 21f) }
      path { m(16.5f, 3f); l(16.5f, 6.5f); q(16.5f, 9f, 12f, 12f); q(7.5f, 15f, 7.5f, 17.5f); l(7.5f, 21f) }
    }
    KitGlyph.TREND -> {
      path { m(3f, 17f); l(9f, 11f); l(13f, 15f); l(21f, 7f) }
      path { m(15f, 7f); l(21f, 7f); l(21f, 13f) }
    }
    KitGlyph.BLOCK -> {
      circle(12f, 12f, 8.5f)
      line(6f, 6f, 18f, 18f)
    }
    KitGlyph.CASH -> {
      drawRoundRect(color, topLeft = p(5f, 6f), size = Size(16f * u, 11f * u), cornerRadius = androidx.compose.ui.geometry.CornerRadius(1.5f * u), style = stroke)
      circle(13f, 11.5f, 2.4f)
      path { m(3f, 9f); l(3f, 19f); l(18f, 19f) }
    }
    KitGlyph.LOCK, KitGlyph.PERSON, KitGlyph.PIN, KitGlyph.BELL, KitGlyph.WARNING -> Unit
  }
}
