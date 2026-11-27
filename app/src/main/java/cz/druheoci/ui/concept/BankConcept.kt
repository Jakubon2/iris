package cz.druheoci.ui.concept

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import cz.druheoci.core.AccountTransaction
import cz.druheoci.core.Balance
import cz.druheoci.core.Czech
import cz.druheoci.core.GlassesState
import cz.druheoci.flow.MainViewModel
import cz.druheoci.history.EventType
import cz.druheoci.history.HistoryEvent
import cz.druheoci.ui.IrisMark
import cz.druheoci.ui.KitDivider
import cz.druheoci.ui.KitGlyph
import cz.druheoci.ui.KitIcon
import cz.druheoci.ui.KitList
import cz.druheoci.ui.KitOutlineButton
import cz.druheoci.ui.KitTile
import cz.druheoci.ui.theme.LocalSemantic
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter

/**
 * Koncept: Iris jako funkce v bankovní aplikaci (např. George), mockup `11-drobnosti.html`.
 * Barvy a písmo z tématu Iris – bez loga, názvu a vizuální identity skutečné banky.
 * Štítek „KONCEPT“ je vždy vidět, aby to nikdo nezaměnil za aplikaci banky.
 */
object ConceptNav {
  /** Otevřeno odkudkoli (Nastavení, demo režim); MainScreen ho zobrazí přes celou obrazovku. */
  var open by mutableStateOf(false)
}

private enum class ConceptTab(val label: String) {
  HOME("Přehled"),
  GUARD("Iris"),
  SETTINGS("Nastavení"),
}

@Composable
fun BankConceptScreen(vm: MainViewModel, onClose: () -> Unit = { ConceptNav.open = false }) {
  var tab by rememberSaveable { mutableStateOf(ConceptTab.HOME) }
  BackHandler { if (tab != ConceptTab.HOME) tab = ConceptTab.HOME else onClose() }
  val s = LocalSemantic.current
  val cs = MaterialTheme.colorScheme
  Scaffold(
      containerColor = cs.background,
      topBar = { ConceptHeader(onClose) },
      bottomBar = {
        NavigationBar(containerColor = cs.surface, tonalElevation = 0.dp) {
          ConceptTab.entries.forEach { t ->
            val tint = if (tab == t) s.onAccent else s.muted
            NavigationBarItem(
                selected = tab == t,
                onClick = { tab = t },
                icon = {
                  when (t) {
                    ConceptTab.HOME -> Icon(Icons.Outlined.Home, contentDescription = null, tint = tint)
                    ConceptTab.GUARD -> KitIcon(KitGlyph.SHIELD, tint = tint, size = 24.dp)
                    ConceptTab.SETTINGS -> Icon(Icons.Outlined.Settings, contentDescription = null, tint = tint)
                  }
                },
                label = { Text(t.label, style = MaterialTheme.typography.labelMedium) },
                colors =
                    NavigationBarItemDefaults.colors(
                        indicatorColor = s.accent,
                        selectedTextColor = cs.onSurface,
                        unselectedTextColor = s.muted,
                    ),
            )
          }
        }
      },
  ) { pad ->
    Box(Modifier.padding(pad).fillMaxSize()) {
      when (tab) {
        ConceptTab.HOME -> HomeTab(vm, onGuard = { tab = ConceptTab.GUARD }, onSettings = { tab = ConceptTab.SETTINGS })
        ConceptTab.GUARD -> GuardTab(vm)
        ConceptTab.SETTINGS -> SettingsTab(vm)
      }
    }
  }
}

@Composable
private fun ConceptHeader(onClose: () -> Unit) {
  val s = LocalSemantic.current
  Column(Modifier.fillMaxWidth().background(s.inverse).safeDrawingPadding()) {
    // Štítek je vždy vidět – nejde o aplikaci banky.
    Box(Modifier.fillMaxWidth().background(s.warnContainer).padding(horizontal = 20.dp, vertical = 7.dp)) {
      Text("KONCEPT – není aplikace České spořitelny", color = s.warn, style = MaterialTheme.typography.labelMedium)
    }
    Row(Modifier.padding(horizontal = 4.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
      TextButton(onClick = onClose) {
        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = null, tint = s.onInverse)
        Spacer(Modifier.width(10.dp))
        Text("Iris", color = s.onInverse, style = MaterialTheme.typography.bodyLarge)
      }
      Spacer(Modifier.weight(1f))
      Text(
          "Koncept integrace (např. do George)",
          color = s.mutedOnInverse,
          style = MaterialTheme.typography.bodySmall,
          textAlign = TextAlign.End,
          modifier = Modifier.padding(end = 16.dp).weight(1f, fill = false),
      )
    }
  }
}

@Composable
private fun ScreenTitle(text: String, modifier: Modifier = Modifier) {
  Text(
      text,
      style = MaterialTheme.typography.headlineLarge,
      color = MaterialTheme.colorScheme.onBackground,
      modifier = modifier.semantics { heading() },
  )
}

/** Bílá karta (`.p11-card`). */
@Composable
private fun Card(content: @Composable () -> Unit) {
  KitList { Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) { content() } }
}

// ---------------- 1. Přehled ----------------

@Composable
private fun HomeTab(vm: MainViewModel, onGuard: () -> Unit, onSettings: () -> Unit) {
  val profile by vm.profile.collectAsState()
  val events by vm.historyStore.events.collectAsState()
  val s = LocalSemantic.current
  val cs = MaterialTheme.colorScheme
  var balance by remember { mutableStateOf<Balance?>(null) }
  var txs by remember { mutableStateOf<List<AccountTransaction>>(emptyList()) }
  LaunchedEffect(events.size) {
    balance = runCatching { vm.accountData.balance() }.getOrNull()
    val today = LocalDate.now()
    txs =
        runCatching { vm.accountData.transactions(today.minusDays(30), today) }
            .getOrDefault(emptyList())
            .sortedByDescending { it.date }
            .take(5)
  }
  val month = YearMonth.now()
  val stopped =
      events.count {
        YearMonth.from(it.at) == month &&
            (it.type == EventType.STOPPED || it.type == EventType.REPORTED || it.type == EventType.DUPLICATE)
      }

  Column(
      Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 22.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    ScreenTitle("Dobrý den, ${profile.userName}", Modifier.padding(bottom = 8.dp))
    // Karta účtu
    KitList {
      Column(Modifier.padding(horizontal = 20.dp, vertical = 18.dp)) {
        Text("Osobní účet", style = MaterialTheme.typography.bodyMedium, color = s.muted)
        val amount = balance?.let { Czech.amountForDisplay(it.availableMinor, it.currency) } ?: "…"
        Text(
            amount,
            style = MaterialTheme.typography.displayMedium,
            modifier =
                Modifier.padding(top = 6.dp, bottom = 4.dp).semantics {
                  contentDescription = balance?.let { "Zůstatek " + Czech.amount(it.availableMinor, it.currency) } ?: "Načítám zůstatek"
                },
        )
        Text(vm.accountData.sourceLabel, style = MaterialTheme.typography.bodyMedium, color = s.muted)
      }
    }
    // Karta Iris: jantarová, když tento měsíc něco zastavila.
    Surface(
        color = if (stopped > 0) s.warnContainer else cs.surface,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onGuard),
    ) {
      Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        KitTile(bg = if (stopped > 0) cs.surface else cs.surfaceVariant) {
          KitIcon(if (stopped > 0) KitGlyph.SHIELD else KitGlyph.SHIELD_CHECK, tint = if (stopped > 0) s.warn else cs.onSurface)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
          Text("Iris – hlídání plateb", style = MaterialTheme.typography.titleSmall)
          Text(
              if (stopped > 0) "Tento měsíc zastavila ${pluralPayments(stopped)}." else "Tento měsíc nebylo třeba nic zastavit.",
              style = MaterialTheme.typography.bodyMedium,
              color = if (stopped > 0) cs.onSurface.copy(alpha = 0.8f) else s.muted,
          )
        }
        Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = null, tint = s.muted)
      }
    }
    // Zkratky – stejně vysoké dlaždice.
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Max)) {
      Shortcut("Platba", KitGlyph.CASH, Modifier.weight(1f).fillMaxHeight()) {}
      Shortcut("Iris", KitGlyph.SHIELD, Modifier.weight(1f).fillMaxHeight(), onGuard)
      Shortcut("Brýle a sluchátka", KitGlyph.GLASSES, Modifier.weight(1f).fillMaxHeight(), onSettings)
    }
    // Pohyby
    Text(
        "Poslední pohyby",
        style = MaterialTheme.typography.labelLarge,
        color = s.muted,
        modifier = Modifier.padding(top = 12.dp).semantics { heading() },
    )
    KitList {
      if (txs.isEmpty()) Text("Zatím žádné pohyby.", Modifier.padding(16.dp), color = s.muted, style = MaterialTheme.typography.bodyMedium)
      txs.forEachIndexed { i, tx ->
        if (i > 0) KitDivider()
        TxRow(tx)
      }
    }
  }
}

@Composable
private fun Shortcut(label: String, glyph: KitGlyph, modifier: Modifier, onClick: () -> Unit) {
  Surface(
      color = MaterialTheme.colorScheme.surface,
      shape = MaterialTheme.shapes.medium,
      modifier = modifier.defaultMinSize(minHeight = 96.dp).clickable(role = Role.Button, onClick = onClick),
  ) {
    Column(
        Modifier.padding(horizontal = 8.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      KitTile { KitIcon(glyph) }
      Text(label, style = MaterialTheme.typography.labelMedium, maxLines = 2, textAlign = TextAlign.Center)
    }
  }
}

private val dayFmt = DateTimeFormatter.ofPattern("d. M.")

@Composable
private fun TxRow(tx: AccountTransaction) {
  val outgoing = tx.amountMinor < 0
  val s = LocalSemantic.current
  Row(
      Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = 16.dp, vertical = 12.dp).semantics(mergeDescendants = true) {},
      verticalAlignment = Alignment.CenterVertically,
  ) {
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
      Text(tx.counterparty ?: "Platba", style = MaterialTheme.typography.titleSmall, maxLines = 1)
      Text(tx.date.format(dayFmt) + (tx.category?.let { " · $it" } ?: ""), style = MaterialTheme.typography.bodySmall, color = s.muted)
    }
    Text(
        (if (outgoing) "−" else "+") + Czech.amountForDisplay(kotlin.math.abs(tx.amountMinor)),
        style = MaterialTheme.typography.titleSmall,
        color = if (outgoing) MaterialTheme.colorScheme.onSurface else s.ok,
    )
  }
}

// ---------------- 2. Aktivita Iris ----------------

@Composable
private fun GuardTab(vm: MainViewModel) {
  val events by vm.historyStore.events.collectAsState()
  val s = LocalSemantic.current
  val guardEvents =
      events.filter {
        it.type == EventType.STOPPED || it.type == EventType.REPORTED || it.type == EventType.DUPLICATE || it.type == EventType.UNUSUAL
      }
  var open by remember { mutableStateOf<HistoryEvent?>(null) }
  Column(
      Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 22.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    ScreenTitle("Aktivita Iris")
    Text(
        "Platby, které Iris zastavila nebo u kterých upozornila. Rozhodnutí je vždy na vás.",
        style = MaterialTheme.typography.bodyLarge,
        color = s.muted,
        modifier = Modifier.padding(bottom = 8.dp),
    )
    if (guardEvents.isEmpty()) {
      KitList { Text("Zatím žádné podezřelé platby.", Modifier.padding(16.dp), style = MaterialTheme.typography.bodyLarge) }
    }
    guardEvents.forEach { e -> GuardRow(e, expanded = open == e, onToggle = { open = if (open == e) null else e }) }
  }
}

/** Řádek aktivity; detail (důvod, „Nahlásit podvod“) se rozbalí přímo v kartě. */
@Composable
private fun GuardRow(e: HistoryEvent, expanded: Boolean, onToggle: () -> Unit) {
  val s = LocalSemantic.current
  val cs = MaterialTheme.colorScheme
  var reported by remember(e) { mutableStateOf(e.type == EventType.REPORTED) }
  val danger = e.type == EventType.STOPPED || e.type == EventType.REPORTED
  val fg = if (danger) s.danger else s.warn
  KitList {
    Row(
        Modifier.fillMaxWidth()
            .clickable(role = Role.Button, onClick = onToggle)
            .padding(16.dp)
            .semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
      KitTile(bg = if (danger) s.dangerContainer else s.warnContainer) {
        KitIcon(
            when (e.type) {
              EventType.UNUSUAL -> KitGlyph.TREND
              EventType.DUPLICATE -> KitGlyph.WARNING
              else -> KitGlyph.BLOCK
            },
            tint = fg,
        )
      }
      Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(e.label ?: "Platba", style = MaterialTheme.typography.titleSmall, maxLines = 2)
        Text(metaLine(e), style = MaterialTheme.typography.bodySmall, color = s.muted)
      }
      Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        e.amountMinor?.let { Text(Czech.amountForDisplay(it), style = MaterialTheme.typography.titleSmall) }
        Text(statusWord(e.type), style = MaterialTheme.typography.labelMedium, color = fg)
      }
    }
    if (expanded) {
      KitDivider()
      Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Top) {
          Icon(Icons.Outlined.Info, contentDescription = null, tint = fg, modifier = Modifier.size(22.dp))
          Text("Proč: " + reasonFor(e), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        }
        if (reported) Text("Účet je nahlášený bance. Děkujeme.", style = MaterialTheme.typography.bodyLarge, color = s.ok)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
          if (!reported && e.type != EventType.UNUSUAL) {
            // Výstražné tlačítko vždy tmavě červené s bílým textem (i v tmavém motivu).
            Button(
                onClick = { reported = true },
                shape = MaterialTheme.shapes.small,
                colors = ButtonDefaults.buttonColors(containerColor = cz.druheoci.ui.theme.Iris.Red, contentColor = androidx.compose.ui.graphics.Color.White),
                modifier = Modifier.weight(1f).defaultMinSize(minHeight = 50.dp),
            ) {
              Text("Nahlásit podvod", style = MaterialTheme.typography.labelLarge)
            }
          }
          KitOutlineButton("Zavřít", onToggle, modifier = Modifier.weight(1f))
        }
      }
    }
  }
}

private fun statusWord(t: EventType) =
    when (t) {
      EventType.STOPPED -> "Zastaveno"
      EventType.REPORTED -> "Nahlášeno"
      EventType.DUPLICATE -> "Dvojí platba"
      EventType.UNUSUAL -> "Neobvyklá částka"
      else -> ""
    }

private val tsFmt = DateTimeFormatter.ofPattern("d. M. H:mm")

private fun metaLine(e: HistoryEvent): String =
    listOfNotNull(e.at.format(tsFmt), e.accountLast4?.let { "účet … $it" }).joinToString(" · ")

private fun reasonFor(e: HistoryEvent): String =
    e.detail
        ?: when (e.type) {
          EventType.STOPPED, EventType.REPORTED -> "Účet nahlásili jiní klienti a vy jste mu nikdy neplatila."
          EventType.DUPLICATE -> "Stejnou platbu (účet, částka, variabilní symbol) jste už zaplatila."
          EventType.UNUSUAL -> "Neobvyklá částka – tomuto příjemci obvykle platíte mnohem méně."
          else -> "—"
        }

private fun pluralPayments(n: Int) =
    when (n) {
      1 -> "1 podezřelou platbu"
      in 2..4 -> "$n podezřelé platby"
      else -> "$n podezřelých plateb"
    }

// ---------------- 3. Nastavení › Brýle a sluchátka › Iris ----------------

@Composable
private fun IrisSwitch(checked: Boolean, onChange: (Boolean) -> Unit) {
  val s = LocalSemantic.current
  Switch(
      checked = checked,
      onCheckedChange = onChange,
      colors =
          SwitchDefaults.colors(
              checkedTrackColor = MaterialTheme.colorScheme.primary,
              checkedThumbColor = s.accent,
              checkedBorderColor = MaterialTheme.colorScheme.primary,
          ),
  )
}

@Composable
private fun SettingsTab(vm: MainViewModel) {
  val settings by vm.settings.collectAsState()
  val profile by vm.profile.collectAsState()
  val glasses by vm.glasses.state.collectAsState()
  val s = LocalSemantic.current
  val cs = MaterialTheme.colorScheme
  var irisOn by rememberSaveable { mutableStateOf(true) }
  Column(
      Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 22.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Text("Nastavení › Brýle a sluchátka", style = MaterialTheme.typography.bodySmall, color = s.muted)
    ScreenTitle("Iris", Modifier.padding(bottom = 8.dp))

    Card {
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        IrisMark(36.dp)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
          Text("Iris – hlídání plateb", style = MaterialTheme.typography.titleSmall)
          Text("Ověří příjemce dřív, než zaplatíte, a řekne vám to do ucha.", style = MaterialTheme.typography.bodyMedium, color = s.muted)
        }
        IrisSwitch(irisOn) { irisOn = it }
      }
    }

    Card {
      Text("Připojené zařízení", style = MaterialTheme.typography.titleSmall)
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        KitTile { KitIcon(KitGlyph.GLASSES) }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
          Text("Ray-Ban Meta", style = MaterialTheme.typography.bodyLarge)
          Text(
              when (glasses) {
                GlassesState.READY -> "Připojeno"
                GlassesState.CONNECTING, GlassesState.REGISTERING -> "Připojuji…"
                else -> "Nepřipojeno"
              },
              style = MaterialTheme.typography.bodyMedium,
              color = s.muted,
          )
        }
      }
    }

    Card {
      Text("Platby hlasem bez otisku", style = MaterialTheme.typography.titleSmall)
      Row(Modifier.fillMaxWidth().background(cs.surfaceVariant, MaterialTheme.shapes.small).padding(4.dp).selectableGroup()) {
        listOf(0 to "Vždy otisk", 200 to "200 Kč", 500 to "500 Kč", 1000 to "1 000 Kč").forEach { (kc, label) ->
          val selected = settings.voiceOnlyLimitKc == kc
          Box(
              Modifier.weight(1f)
                  .heightIn(min = 44.dp)
                  .background(if (selected) cs.surface else cs.surfaceVariant, MaterialTheme.shapes.extraSmall)
                  .selectable(selected = selected, role = Role.RadioButton) { vm.update { it.copy(voiceOnlyLimitKc = kc) } }
                  .padding(horizontal = 4.dp, vertical = 6.dp),
              contentAlignment = Alignment.Center,
          ) {
            Text(
                label,
                style = MaterialTheme.typography.labelMedium,
                color = if (selected) cs.onSurface else s.muted,
                textAlign = TextAlign.Center,
            )
          }
        }
      }
      Text("Jen známým příjemcům. Nahlášené, nové a neobvyklé platby vždy s otiskem prstu.", style = MaterialTheme.typography.bodySmall, color = s.muted)
    }

    Card {
      Text("Blízká osoba", style = MaterialTheme.typography.titleSmall)
      Text(
          profile.contactName.ifBlank { "Nenastaveno" } + (profile.contactPhone.takeIf { it.isNotBlank() }?.let { " · $it" } ?: ""),
          style = MaterialTheme.typography.bodyLarge,
      )
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            "Rodinný dohled – upozornit, když Iris zastaví platbu",
            style = MaterialTheme.typography.bodyMedium,
            color = s.muted,
            modifier = Modifier.weight(1f),
        )
        IrisSwitch(profile.familyAlerts) { v -> vm.updateProfile { it.copy(familyAlerts = v) } }
      }
    }

    Card {
      Text("Jak to funguje", style = MaterialTheme.typography.titleSmall)
      Step("1", "Ťukněte na brýle a podívejte se na QR kód, fakturu nebo dopis – nebo se zeptejte.")
      Step("2", "Iris ověří příjemce podle vaší historie a seznamu nahlášených účtů.")
      Step("3", "Platbu potvrdíte hlasem a otiskem prstu v telefonu.")
    }
  }
}

@Composable
private fun Step(n: String, text: String) {
  Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
    Box(
        Modifier.size(24.dp).background(MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.shapes.extraSmall),
        contentAlignment = Alignment.Center,
    ) {
      Text(n, style = MaterialTheme.typography.labelMedium)
    }
    Text(text, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
  }
}
