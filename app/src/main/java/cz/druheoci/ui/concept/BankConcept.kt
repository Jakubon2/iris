package cz.druheoci.ui.concept

import androidx.compose.foundation.layout.height

import androidx.compose.foundation.layout.fillMaxHeight

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.lightColorScheme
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cz.druheoci.core.AccountTransaction
import cz.druheoci.core.Balance
import cz.druheoci.core.Czech
import cz.druheoci.core.GlassesState
import cz.druheoci.flow.MainViewModel
import cz.druheoci.history.EventType
import cz.druheoci.history.HistoryEvent
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter

/**
 * Koncept: Strážce plateb jako funkce v bankovní aplikaci (např. George).
 * Styl je jen INSPIROVANÝ moderním mobilním bankovnictvím – bez loga, názvu a vizuální identity
 * skutečné banky. Štítek „KONCEPT“ je vždy vidět, aby to nikdo nezaměnil za aplikaci banky.
 */
object ConceptNav {
  /** Otevřeno odkudkoli (Nastavení, demo režim); MainScreen ho zobrazí přes celou obrazovku. */
  var open by mutableStateOf(false)
}

private val Navy = Color(0xFF0B2A5B)
private val Blue = Color(0xFF1E5EC8)
private val SkyBg = Color(0xFFF2F6FC)
private val CardBg = Color(0xFFFFFFFF)
private val Muted = Color(0xFF51607A)
private val Good = Color(0xFF1B7F3F)
private val Warn = Color(0xFF9A5A00)
private val Bad = Color(0xFFB3261E)

private val ConceptColors =
    lightColorScheme(
        primary = Blue,
        onPrimary = Color.White,
        secondary = Navy,
        background = SkyBg,
        surface = CardBg,
        onSurface = Color(0xFF14213D),
        onBackground = Color(0xFF14213D),
        surfaceVariant = Color(0xFFE6EDF8),
    )

private enum class ConceptTab(val label: String, val icon: ImageVector) {
  HOME("Přehled", Icons.Filled.Home),
  GUARD("Strážce", Icons.Filled.Lock),
  SETTINGS("Nastavení", Icons.Filled.Settings),
}

@Composable
fun BankConceptScreen(vm: MainViewModel, onClose: () -> Unit = { ConceptNav.open = false }) {
  var tab by rememberSaveable { mutableStateOf(ConceptTab.HOME) }
  BackHandler { if (tab != ConceptTab.HOME) tab = ConceptTab.HOME else onClose() }
  MaterialTheme(colorScheme = ConceptColors) {
    Scaffold(
        containerColor = SkyBg,
        topBar = { ConceptHeader(onClose) },
        bottomBar = {
          NavigationBar(containerColor = CardBg) {
            ConceptTab.entries.forEach { t ->
              NavigationBarItem(
                  selected = tab == t,
                  onClick = { tab = t },
                  icon = { Icon(t.icon, contentDescription = null) },
                  label = { Text(t.label, fontSize = 15.sp) },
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
}

@Composable
private fun ConceptHeader(onClose: () -> Unit) {
  Column(Modifier.fillMaxWidth().background(Navy).safeDrawingPadding()) {
    // Štítek je vždy vidět – nejde o aplikaci banky.
    Box(Modifier.fillMaxWidth().background(Color(0xFFFFD54F)).padding(horizontal = 16.dp, vertical = 6.dp)) {
      Text(
          "KONCEPT – není aplikace České spořitelny",
          color = Color(0xFF3A2E00),
          fontWeight = FontWeight.Bold,
          fontSize = 14.sp,
      )
    }
    Row(Modifier.padding(horizontal = 8.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
      TextButton(onClick = onClose) {
        Icon(Icons.Filled.ArrowBack, contentDescription = null, tint = Color.White)
        Spacer(Modifier.width(6.dp))
        Text("Druhé oči", color = Color.White, fontSize = 16.sp)
      }
      Spacer(Modifier.weight(1f))
      Text(
          "Koncept integrace (např. do George)",
          color = Color(0xFFC9D8F2),
          fontSize = 13.sp,
          modifier = Modifier.padding(end = 12.dp),
      )
    }
  }
}

// ---------------- 1. Přehled ----------------

@Composable
private fun HomeTab(vm: MainViewModel, onGuard: () -> Unit, onSettings: () -> Unit) {
  val profile by vm.profile.collectAsState()
  val events by vm.historyStore.events.collectAsState()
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
      Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    Text(
        "Dobrý den, ${profile.userName}",
        fontSize = 26.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.semantics { heading() },
    )
    // Karta účtu
    Surface(color = Blue, contentColor = Color.White, shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth()) {
      Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Osobní účet", fontSize = 16.sp, color = Color(0xFFDCE7FA))
        val amount = balance?.let { Czech.amountForDisplay(it.availableMinor, it.currency) } ?: "…"
        Text(
            amount,
            fontSize = 34.sp,
            fontWeight = FontWeight.Bold,
            modifier =
                Modifier.semantics {
                  contentDescription = balance?.let { "Zůstatek " + Czech.amount(it.availableMinor, it.currency) } ?: "Načítám zůstatek"
                },
        )
        Text(vm.accountData.sourceLabel, fontSize = 13.sp, color = Color(0xFFDCE7FA))
      }
    }
    // Banner Strážce
    Surface(
        color = if (stopped > 0) Color(0xFFFFF1E6) else Color(0xFFE6F4EA),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth().clickable(onClick = onGuard),
    ) {
      Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Filled.Lock, contentDescription = null, tint = if (stopped > 0) Warn else Good, modifier = Modifier.size(32.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
          Text("Strážce plateb", fontWeight = FontWeight.Bold, fontSize = 17.sp)
          Text(
              if (stopped > 0) "Tento měsíc zastavil ${pluralPayments(stopped)}."
              else "Tento měsíc nebylo třeba nic zastavit.",
              fontSize = 15.sp,
              color = Muted,
          )
        }
      }
    }
    // Zkratky
    // Stejně vysoké dlaždice (IntrinsicSize.Max + fillMaxHeight).
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth().height(androidx.compose.foundation.layout.IntrinsicSize.Max)) {
      Shortcut("Platba", Icons.Filled.List, Modifier.weight(1f).fillMaxHeight()) {}
      Shortcut("Strážce plateb", Icons.Filled.Lock, Modifier.weight(1f).fillMaxHeight(), onGuard)
      Shortcut("Brýle a sluchátka", Icons.Filled.Face, Modifier.weight(1f).fillMaxHeight(), onSettings)
    }
    // Pohyby
    Text("Poslední pohyby", fontSize = 19.sp, fontWeight = FontWeight.Bold, modifier = Modifier.semantics { heading() })
    Surface(color = CardBg, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
      Column(Modifier.padding(vertical = 4.dp)) {
        if (txs.isEmpty()) Text("Zatím žádné pohyby.", Modifier.padding(16.dp), color = Muted)
        txs.forEach { tx -> TxRow(tx) }
      }
    }
  }
}

@Composable
private fun Shortcut(label: String, icon: ImageVector, modifier: Modifier, onClick: () -> Unit) {
  Surface(color = CardBg, shape = RoundedCornerShape(16.dp), modifier = modifier.defaultMinSize(minHeight = 96.dp).clickable(onClick = onClick)) {
    Column(Modifier.padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
      Box(Modifier.size(40.dp).background(Color(0xFFE6EDF8), CircleShape), contentAlignment = Alignment.Center) {
        Icon(icon, contentDescription = null, tint = Blue)
      }
      Text(label, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    }
  }
}

private val dayFmt = DateTimeFormatter.ofPattern("d. M.")

@Composable
private fun TxRow(tx: AccountTransaction) {
  val outgoing = tx.amountMinor < 0
  Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
    Column(Modifier.weight(1f)) {
      Text(tx.counterparty ?: "Platba", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
      Text(tx.date.format(dayFmt) + (tx.category?.let { " · $it" } ?: ""), fontSize = 13.sp, color = Muted)
    }
    Text(
        (if (outgoing) "−" else "+") + Czech.amountForDisplay(kotlin.math.abs(tx.amountMinor)),
        fontSize = 16.sp,
        fontWeight = FontWeight.Bold,
        color = if (outgoing) Color(0xFF14213D) else Good,
    )
  }
}

// ---------------- 2. Aktivita Strážce ----------------

@Composable
private fun GuardTab(vm: MainViewModel) {
  val events by vm.historyStore.events.collectAsState()
  val guardEvents =
      events.filter {
        it.type == EventType.STOPPED || it.type == EventType.REPORTED || it.type == EventType.DUPLICATE || it.type == EventType.UNUSUAL
      }
  var detail by remember { mutableStateOf<HistoryEvent?>(null) }
  Column(
      Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Text("Aktivita Strážce", fontSize = 24.sp, fontWeight = FontWeight.Bold, modifier = Modifier.semantics { heading() })
    Text("Platby, které Strážce zastavil nebo u kterých upozornil. Rozhodnutí je vždy na vás.", fontSize = 15.sp, color = Muted)
    if (guardEvents.isEmpty()) {
      Surface(color = Color(0xFFE6F4EA), shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
        Text("Zatím žádné podezřelé platby.", Modifier.padding(16.dp), fontSize = 16.sp)
      }
    }
    guardEvents.forEach { e ->
      Surface(color = CardBg, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth().clickable { detail = e }) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
          Icon(
              if (e.type == EventType.UNUSUAL) Icons.Filled.Warning else Icons.Filled.Lock,
              contentDescription = null,
              tint = colorFor(e.type),
              modifier = Modifier.size(28.dp),
          )
          Spacer(Modifier.width(12.dp))
          Column(Modifier.weight(1f)) {
            Text(e.type.title, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            Text(summaryLine(e), fontSize = 14.sp, color = Muted)
          }
        }
      }
    }
  }
  detail?.let { e -> GuardDetail(e, onClose = { detail = null }) }
}

@Composable
private fun GuardDetail(e: HistoryEvent, onClose: () -> Unit) {
  var reported by remember { mutableStateOf(e.type == EventType.REPORTED) }
  AlertDialog(
      onDismissRequest = onClose,
      title = { Text(e.type.title) },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text(summaryLine(e), fontSize = 16.sp)
          Text("Proč: " + reasonFor(e), fontSize = 16.sp)
          if (reported) Text("Účet je nahlášený bance. Děkujeme.", color = Good, fontSize = 16.sp)
        }
      },
      confirmButton = {
        if (!reported && e.type != EventType.UNUSUAL) {
          Button(onClick = { reported = true }, colors = ButtonDefaults.buttonColors(containerColor = Bad)) { Text("Nahlásit podvod") }
        } else {
          Button(onClick = onClose) { Text("Zavřít") }
        }
      },
      dismissButton = { if (!reported && e.type != EventType.UNUSUAL) TextButton(onClick = onClose) { Text("Zavřít") } },
  )
}

private fun colorFor(t: EventType) =
    when (t) {
      EventType.STOPPED, EventType.REPORTED -> Bad
      EventType.DUPLICATE, EventType.UNUSUAL -> Warn
      else -> Good
    }

private val tsFmt = DateTimeFormatter.ofPattern("d. M. HH:mm")

private fun summaryLine(e: HistoryEvent): String =
    listOfNotNull(
            e.amountMinor?.let { Czech.amountForDisplay(it) },
            e.label,
            e.accountLast4?.let { "účet …$it" },
            e.at.format(tsFmt),
        )
        .joinToString(" · ")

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

// ---------------- 3. Nastavení: Brýle a sluchátka → Strážce plateb ----------------

@Composable
private fun SettingsTab(vm: MainViewModel) {
  val settings by vm.settings.collectAsState()
  val profile by vm.profile.collectAsState()
  val glasses by vm.glasses.state.collectAsState()
  var guardOn by rememberSaveable { mutableStateOf(true) }
  Column(
      Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    Text("Nastavení › Brýle a sluchátka", fontSize = 14.sp, color = Muted)
    Text("Strážce plateb", fontSize = 24.sp, fontWeight = FontWeight.Bold, modifier = Modifier.semantics { heading() })

    Card {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
          Text("Strážce plateb", fontWeight = FontWeight.Bold, fontSize = 17.sp)
          Text("Ověří příjemce dřív, než zaplatíte, a řekne vám to do ucha.", fontSize = 14.sp, color = Muted)
        }
        Switch(checked = guardOn, onCheckedChange = { guardOn = it })
      }
    }

    Card {
      Text("Připojené zařízení", fontWeight = FontWeight.Bold, fontSize = 17.sp)
      Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Filled.Face, contentDescription = null, tint = Blue)
        Spacer(Modifier.width(10.dp))
        Column {
          Text("Ray-Ban Meta", fontSize = 16.sp)
          Text(
              when (glasses) {
                GlassesState.READY -> "Připojeno"
                GlassesState.CONNECTING, GlassesState.REGISTERING -> "Připojuji…"
                else -> "Nepřipojeno"
              },
              fontSize = 14.sp,
              color = if (glasses == GlassesState.READY) Good else Muted,
          )
        }
      }
    }

    Card {
      Text("Platby hlasem bez otisku", fontWeight = FontWeight.Bold, fontSize = 17.sp)
      Text("Jen známým příjemcům. Nahlášené, nové a neobvyklé platby vždy s otiskem prstu.", fontSize = 14.sp, color = Muted)
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(0 to "Vždy otisk", 200 to "200 Kč", 500 to "500 Kč", 1000 to "1 000 Kč").forEach { (kc, label) ->
          FilterChip(
              selected = settings.voiceOnlyLimitKc == kc,
              onClick = { vm.update { it.copy(voiceOnlyLimitKc = kc) } },
              label = { Text(label) },
          )
        }
      }
    }

    Card {
      Text("Blízká osoba", fontWeight = FontWeight.Bold, fontSize = 17.sp)
      Text(
          profile.contactName.ifBlank { "Nenastaveno" } + (profile.contactPhone.takeIf { it.isNotBlank() }?.let { " · $it" } ?: ""),
          fontSize = 16.sp,
      )
      Row(verticalAlignment = Alignment.CenterVertically) {
        Text("Rodinný dohled – upozornit, když Strážce zastaví platbu", fontSize = 14.sp, color = Muted, modifier = Modifier.weight(1f))
        Switch(checked = profile.familyAlerts, onCheckedChange = { v -> vm.updateProfile { it.copy(familyAlerts = v) } })
      }
    }

    Card {
      Text("Jak to funguje", fontWeight = FontWeight.Bold, fontSize = 17.sp)
      Step("1", "Ťukněte na brýle a podívejte se na QR kód, fakturu nebo dopis – nebo se zeptejte.")
      Step("2", "Strážce ověří příjemce podle vaší historie a seznamu nahlášených účtů.")
      Step("3", "Platbu potvrdíte hlasem a otiskem prstu v telefonu.")
    }
  }
}

@Composable
private fun Card(content: @Composable () -> Unit) {
  Surface(color = CardBg, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { content() }
  }
}

@Composable
private fun Step(n: String, text: String) {
  Row(verticalAlignment = Alignment.Top) {
    Box(Modifier.size(28.dp).background(Blue, CircleShape), contentAlignment = Alignment.Center) {
      Text(n, color = Color.White, fontWeight = FontWeight.Bold)
    }
    Spacer(Modifier.width(10.dp))
    Text(text, fontSize = 15.sp)
  }
}
