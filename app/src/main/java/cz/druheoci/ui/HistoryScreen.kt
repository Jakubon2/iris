package cz.druheoci.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.foundation.layout.offset
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.IconButton
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cz.druheoci.R
import cz.druheoci.core.Czech
import cz.druheoci.flow.MainViewModel
import cz.druheoci.history.EventType
import cz.druheoci.history.HistoryEvent
import cz.druheoci.ui.activity.ActivityText
import cz.druheoci.ui.activity.ActivityText.Kind
import cz.druheoci.ui.activity.Badge
import cz.druheoci.ui.activity.Emblem
import cz.druheoci.ui.activity.FilterChipIris
import cz.druheoci.ui.activity.Glyph
import cz.druheoci.ui.activity.GlyphIcon
import cz.druheoci.ui.activity.GroupLabel
import cz.druheoci.ui.activity.IconSquare
import cz.druheoci.ui.activity.ListCard
import cz.druheoci.ui.activity.RowDivider
import cz.druheoci.ui.activity.SubTopBar
import cz.druheoci.ui.activity.irisRings
import cz.druheoci.ui.theme.LocalSemantic
import java.time.LocalDate
import java.time.YearMonth

/**
 * Aktivita (mockup `docs/design/iris/05-aktivita.html`): souhrn měsíce na tmavé kartě s kruhy z rohu,
 * filtry, události po dnech a detail s odpovědí na otázku Proč. Žádný zůstatek, účet jen „… 4821“.
 */
@Composable
fun HistoryScreen(vm: MainViewModel, onBack: () -> Unit = {}) {
  val events by vm.historyStore.events.collectAsState()
  val profile by vm.profile.collectAsState()
  val summary = remember(events) { vm.historyStore.summary() }
  var filter by rememberSaveable { mutableIntStateOf(0) }

  val open = ActivityNav.openKey?.let { k -> events.firstOrNull { activityKey(it) == k } }
  if (open != null) {
    // Detail otevřený z Domů se vrací na Domů, jinak na seznam Aktivity.
    val closeDetail = { if (ActivityNav.fromHome) onBack() else ActivityNav.close() }
    BackHandler(onBack = closeDetail)
    EventDetail(
        e = open,
        all = events,
        feminine = profile.feminine,
        contactDative = profile.contactDative,
        sourceLabel = remember { runCatching { vm.accountData.sourceLabel }.getOrNull() },
        onCall = vm::callContact,
        onBack = closeDetail,
    )
    return
  }

  val today = LocalDate.now()
  val shown =
      when (filter) {
        1 -> events.filter { it.type in STOPPED_TYPES }
        2 -> events.filter { it.type == EventType.PAID }
        else -> events
      }
  val groups = remember(shown, today) { shown.groupBy { it.at.toLocalDate() }.toList() }

  LazyColumn(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
    item { TitleWithBack("Aktivita", onBack) }
    if (events.isEmpty()) {
      item { EmptyState() }
      return@LazyColumn
    }
    item { MonthSummary(today, summary.stopped, summary.protectedMinor, summary.paid, summary.paidMinor) }
    item {
      FlowRow(
          Modifier.padding(top = 12.dp),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        listOf("Vše", "Zastavené", "Zaplacené").forEachIndexed { i, t -> FilterChipIris(t, filter == i) { filter = i } }
      }
    }
    if (shown.isEmpty()) {
      item {
        Text(
            if (filter == 1) "Tento měsíc nebylo co zastavit." else "Zatím žádné zaplacené platby.",
            style = MaterialTheme.typography.bodyMedium,
            color = LocalSemantic.current.muted,
            modifier = Modifier.padding(vertical = 28.dp),
        )
      }
    }
    groups.forEach { (day, list) ->
      item(key = "g$day") { GroupLabel(ActivityText.dayHeader(day, today)) }
      item(key = "l$day") {
        ListCard {
          list.forEachIndexed { i, e ->
            if (i > 0) RowDivider()
            EventRow(e) { ActivityNav.open(activityKey(e), fromHome = false) }
          }
        }
      }
    }
    item { Spacer(Modifier.height(24.dp)) }
  }
}

private val STOPPED_TYPES = setOf(EventType.STOPPED, EventType.REPORTED, EventType.DUPLICATE, EventType.SCAM_TEXT)

/** Klíč události pro otevření detailu (stejný na Domů i v Aktivitě). */
internal fun activityKey(e: HistoryEvent) = "${e.type}|${e.at}"

/** Otevřený detail Aktivity – sdílený, aby ho šlo otevřít i z „Poslední aktivity“ na Domů. */
object ActivityNav {
  var openKey by mutableStateOf<String?>(null)
    private set
  /** Detail otevřený z Domů: Zpět vede zpátky na Domů. */
  var fromHome by mutableStateOf(false)
    private set

  fun open(key: String, fromHome: Boolean) {
    this.fromHome = fromHome
    openKey = key
  }

  fun close() {
    openKey = null
    fromHome = false
  }
}

/** Nadpis záložky se šipkou zpět na Domů (dotyková plocha 48 dp). */
@Composable
private fun TitleWithBack(text: String, onBack: () -> Unit) {
  Row(
      Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 12.dp).offset(x = (-12).dp),
      verticalAlignment = Alignment.CenterVertically,
  ) {
    IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
      Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Zpět na Domů", tint = MaterialTheme.colorScheme.onBackground)
    }
    Text(
        text,
        style = MaterialTheme.typography.headlineLarge,
        color = MaterialTheme.colorScheme.onBackground,
        modifier = Modifier.padding(start = 4.dp).semantics { heading() },
    )
  }
}

// ---------- souhrn měsíce ----------

@Composable
private fun MonthSummary(today: LocalDate, stopped: Int, protectedMinor: Long, paid: Int, paidMinor: Long) {
  val s = LocalSemantic.current
  val stoppedWord = Czech.form(stopped.toLong(), "zastavená platba", "zastavené platby", "zastavených plateb")
  Column(
      Modifier.fillMaxWidth()
          .background(s.inverse, MaterialTheme.shapes.medium)
          // Záře a kruhy jen uvnitř karty – bez ořezu přetékaly do bílého pozadí.
          .clip(MaterialTheme.shapes.medium)
          .irisRings(cx = 1.08f, cy = -0.14f, step = 13.dp, line = s.onInverse.copy(alpha = 0.055f), glow = s.accent)
          .semantics(mergeDescendants = true) {}
          .padding(20.dp),
  ) {
    Text(ActivityText.monthName(today), style = MaterialTheme.typography.bodySmall, color = s.mutedOnInverse)
    FlowRow(
        Modifier.padding(top = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      SummaryNumber("$stopped", stoppedWord)
      SummaryNumber(ActivityText.kc(protectedMinor), "ochráněno")
    }
    HorizontalDivider(Modifier.padding(top = 18.dp), thickness = 1.dp, color = s.onInverse.copy(alpha = 0.10f))
    Text(
        "Zaplaceno přes Iris: $paid× · ${ActivityText.kc(paidMinor)}",
        style = MaterialTheme.typography.bodySmall,
        color = s.onInverse.copy(alpha = 0.85f),
        modifier = Modifier.padding(top = 14.dp),
    )
  }
}

@Composable
private fun SummaryNumber(n: String, label: String) {
  val s = LocalSemantic.current
  Column {
    Text(n, style = MaterialTheme.typography.displaySmall, color = s.onInverse, maxLines = 1)
    Text(label, style = MaterialTheme.typography.bodySmall, color = s.mutedOnInverse, modifier = Modifier.padding(top = 6.dp))
  }
}

// ---------- řádek události ----------

@Composable
private fun statusColor(k: Kind): Color {
  val s = LocalSemantic.current
  return when (k) {
    Kind.DANGER -> s.danger
    Kind.WARN -> s.warn
    Kind.OK, Kind.NEUTRAL -> s.muted
  }
}

@Composable
private fun EventRow(e: HistoryEvent, onClick: () -> Unit) {
  val s = LocalSemantic.current
  val title = ActivityText.title(e)
  val sub = listOfNotNull(ActivityText.time(e.at), ActivityText.reason(e)).joinToString(" · ")
  val amount = ActivityText.rowAmount(e)
  val (word, kind) = ActivityText.status(e.type)
  val spokenAmount = e.amountMinor?.takeIf { amount != null }?.let { Czech.amount(it) }
  Row(
      Modifier.fillMaxWidth()
          .defaultMinSize(minHeight = 64.dp)
          .clickable(role = Role.Button, onClickLabel = "Otevřít detail", onClick = onClick)
          .clearAndSetSemantics {
            contentDescription = listOfNotNull(title, spokenAmount, word.lowercase(), sub).joinToString(", ")
          }
          .padding(horizontal = 16.dp, vertical = 15.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    val glyph = ActivityText.categoryGlyph(e)
    IconSquare(glyph)
    Column(Modifier.weight(1f)) {
      Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
      Text(
          sub,
          style = MaterialTheme.typography.bodySmall,
          color = s.muted,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.padding(top = 2.dp),
      )
    }
    Column(horizontalAlignment = Alignment.End) {
      if (amount != null) Text(amount, style = MaterialTheme.typography.titleSmall, maxLines = 1)
      Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 2.dp)) {
        if (kind == Kind.OK) {
          Box(Modifier.size(7.dp).background(s.accent, CircleShape))
          Spacer(Modifier.size(5.dp))
        }
        Text(
            word,
            style =
                if (kind == Kind.DANGER || kind == Kind.WARN) MaterialTheme.typography.labelSmall.copy(fontSize = MaterialTheme.typography.bodySmall.fontSize)
                else MaterialTheme.typography.bodySmall,
            color = statusColor(kind),
            maxLines = 1,
        )
      }
    }
  }
}

// ---------- prázdný stav ----------

@Composable
private fun EmptyState() {
  val s = LocalSemantic.current
  Column(
      Modifier.fillMaxWidth().padding(top = 32.dp, bottom = 32.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Emblem(Glyph.Res(R.drawable.ic_act_history), MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.onSurface)
    Text(
        "Zatím tu nic není. Až zkontrolujete první platbu, uvidíte ji tady.",
        style = MaterialTheme.typography.bodyMedium,
        color = s.muted,
        textAlign = TextAlign.Center,
        modifier = Modifier.padding(top = 16.dp, start = 12.dp, end = 12.dp),
    )
  }
  ListCard {
    Row(
        Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}.padding(horizontal = 16.dp, vertical = 15.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
      IconSquare(Glyph.Res(R.drawable.ic_act_glasses), bg = s.inverse, tint = s.accent)
      Column(Modifier.weight(1f)) {
        Text("Jak začít", style = MaterialTheme.typography.titleSmall)
        Text(
            "Ťukněte na brýle a podívejte se na QR platbu, fakturu nebo dopis.",
            style = MaterialTheme.typography.bodySmall,
            color = s.muted,
            modifier = Modifier.padding(top = 2.dp),
        )
      }
    }
  }
}

// ---------- detail události ----------

private data class Why(val glyph: Glyph, val text: String)

@Composable
private fun EventDetail(
    e: HistoryEvent,
    all: List<HistoryEvent>,
    feminine: Boolean,
    contactDative: String,
    sourceLabel: String?,
    onCall: () -> Unit,
    onBack: () -> Unit,
) {
  val s = LocalSemantic.current
  val today = LocalDate.now()
  val a = if (feminine) "a" else ""
  // Zastavení a následné nahlášení stejného účtu = jeden detail (scéna B).
  val reported =
      e.type == EventType.STOPPED &&
          all.any {
            it.type == EventType.REPORTED && it.accountLast4 != null && it.accountLast4 == e.accountLast4 &&
                !it.at.isBefore(e.at) && it.at.isBefore(e.at.plusHours(2))
          }
  val (word, kind) = ActivityText.status(e.type)
  val (embBg, embFg) =
      when (kind) {
        Kind.OK -> s.inverse to s.accent
        Kind.DANGER -> s.dangerContainer to s.danger
        Kind.WARN -> s.warnContainer to s.warn
        Kind.NEUTRAL -> MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurface
      }
  val whyColor =
      when (kind) {
        Kind.OK -> MaterialTheme.colorScheme.tertiary
        Kind.DANGER -> s.danger
        Kind.WARN -> s.warn
        Kind.NEUTRAL -> MaterialTheme.colorScheme.onSurface
      }

  Column(
      Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
  ) {
    SubTopBar("Aktivita", onBack)
    Column(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
      Emblem(ActivityText.stateGlyph(e.type), embBg, embFg)
      Text(
          ActivityText.title(e),
          style = if (e.type == EventType.BANK_QUESTION) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineMedium,
          textAlign = TextAlign.Center,
          modifier = Modifier.padding(top = 10.dp, start = 12.dp, end = 12.dp).semantics { heading() },
      )
      if (e.amountMinor != null && e.type != EventType.BANK_QUESTION) {
        Text(ActivityText.kc(e.amountMinor), style = MaterialTheme.typography.displayMedium, modifier = Modifier.padding(top = 4.dp))
      }
      FlowRow(
          Modifier.padding(top = 10.dp),
          horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
          verticalArrangement = Arrangement.spacedBy(6.dp),
          itemVerticalAlignment = Alignment.CenterVertically,
      ) {
        val (bbg, bfg) =
            when (kind) {
              Kind.OK -> s.inverse to s.accent
              else -> embBg to (if (kind == Kind.NEUTRAL) MaterialTheme.colorScheme.onSurface else embFg)
            }
        Badge(if (e.type == EventType.BANK_QUESTION) "Dotaz na banku" else word, bbg, bfg)
        if (reported) {
          Badge("Nahlášeno", MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.onSurface, Glyph.Res(R.drawable.ic_act_flag))
        }
        Text(
            listOfNotNull(ActivityText.whenShort(e.at, today), ActivityText.source(e)).joinToString(" · "),
            style = MaterialTheme.typography.bodySmall,
            color = s.muted,
        )
      }
    }

    if (e.type == EventType.BANK_QUESTION) {
      e.detail?.let { answer ->
        GroupLabel("Odpověď Iris")
        ListCard { Text(answer, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(16.dp)) }
      }
      GroupLabel("Odkud to Iris ví")
      WhyList(
          listOfNotNull(
              sourceLabel?.let { Why(Glyph.Res(R.drawable.ic_act_bank), "Zdroj: $it.") },
              Why(Glyph.Res(R.drawable.ic_act_graphic_eq), "Částky spočítal telefon z vašich plateb."),
              Why(Glyph.Vector(Icons.Outlined.Lock), "Žádná data z účtu nejdou do AI."),
          ),
          MaterialTheme.colorScheme.tertiary,
      )
    } else if (e.type == EventType.SCAM_TEXT) {
      ScamMessageCard(e)
      GroupLabel("Proč Iris varovala")
      WhyList(
          ActivityText.scamReasons(e).map { Why(it.glyph, it.text) } +
              listOfNotNull(e.domain?.let { Why(Glyph.Vector(Icons.Outlined.Close), "Na odkaz neklikejte a nic nevyplňujte.") }),
          s.warn,
      )
      if (contactDative.isNotBlank()) CallButton(contactDative, onCall)
    } else {
      GroupLabel(
          when (e.type) {
            EventType.STOPPED -> "Proč Iris platbu zastavila"
            EventType.PAID -> "Proč Iris platbu pustila"
            EventType.DUPLICATE, EventType.UNUSUAL -> "Proč Iris varovala"
            else -> "Co se stalo"
          })
      WhyList(whyRows(e, reported, a), whyColor)

      val kv =
          listOfNotNull(
              e.accountLast4?.let { "Účet" to ActivityText.account(it) },
              e.label?.takeIf { it.isNotBlank() }?.let { "Jméno ${ActivityText.sourceLocative(e)}" to it },
              e.variableSymbol?.let { "Variabilní symbol" to it },
              e.message?.let { "Zpráva" to it },
          )
      if (kv.isNotEmpty()) {
        GroupLabel(ActivityText.detailsHeader(e))
        ListCard {
          kv.forEachIndexed { i, (k, v) ->
            if (i > 0) HorizontalDivider(Modifier.padding(horizontal = 16.dp), thickness = 1.dp, color = s.line)
            Row(
                Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}.padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              Text(k, style = MaterialTheme.typography.bodyMedium, color = s.muted, modifier = Modifier.weight(1f))
              Text(v, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.End)
            }
          }
        }
      }

      if ((e.type == EventType.STOPPED || e.type == EventType.REPORTED) && contactDative.isNotBlank()) {
        CallButton(contactDative, onCall)
      }
      if (e.type == EventType.PAID) {
        Text(
            "Platbu najdete v Georgi.",
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = MaterialTheme.typography.bodySmall.fontWeight),
            color = s.muted,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(top = 22.dp),
        )
      }
    }
    Spacer(Modifier.height(28.dp))
  }
}

/** Důvody „Proč“ jen z toho, co událost opravdu nese – nic si nedomýšlíme a nikdy neříkáme, komu účet patří. */
private fun whyRows(e: HistoryEvent, reported: Boolean, a: String): List<Why> {
  val d = e.detail?.trim().orEmpty()
  val rows = mutableListOf<Why>()
  val neverPaid = Why(Glyph.Res(R.drawable.ic_act_history), "Tomuto účtu jste nikdy neplatil$a.")
  when (e.type) {
    EventType.STOPPED -> {
      when {
        ActivityText.reportedAccount(e) ->
            rows += Why(Glyph.Res(R.drawable.ic_act_report), "Jiní klienti tento účet nahlásili jako podvodný.")
        ActivityText.nameMismatch(e) ->
            // Nikdy neříkáme, komu účet patří – jen že jméno nesedí.
            rows += Why(Glyph.Res(R.drawable.ic_act_person_alert), "Jméno ${ActivityText.sourceLocative(e)} nesedí s údaji banky k tomuto účtu.")
        d.isNotEmpty() -> rows += Why(Glyph.Res(R.drawable.ic_act_error), d)
      }
      if (e.neverPaidBefore == true) rows += neverPaid
      rows += Why(Glyph.Res(R.drawable.ic_act_hand), "Platba neodešla, nic jste nezaplatil$a.")
      if (reported) rows += Why(Glyph.Res(R.drawable.ic_act_flag), "Účet jste nahlásil$a bance.")
    }
    EventType.PAID -> {
      if (d.isNotEmpty()) rows += Why(Glyph.Res(R.drawable.ic_act_history), d)
      else if (e.neverPaidBefore == true) rows += Why(Glyph.Res(R.drawable.ic_act_history), "Tomuto účtu jste platil$a poprvé.")
      if (e.riskLevel == "KNOWN") rows += Why(Glyph.Res(R.drawable.ic_act_graphic_eq), "Částka odpovídá obvyklým platbám.")
      rows += Why(Glyph.Vector(Icons.Outlined.Check), "Platbu jste potvrdil$a.")
    }
    EventType.DUPLICATE -> {
      rows += Why(Glyph.Res(R.drawable.ic_act_copy), "Stejnou platbu už jste zaplatil$a.")
      if (d.isNotEmpty()) rows += Why(Glyph.Res(R.drawable.ic_act_history), d)
    }
    EventType.UNUSUAL -> {
      rows += Why(Glyph.Res(R.drawable.ic_act_trending_up), "Částka je jiná než obvykle u tohoto příjemce.")
      if (d.isNotEmpty()) rows += Why(Glyph.Res(R.drawable.ic_act_history), d)
    }
    EventType.CANCELLED -> {
      if (e.neverPaidBefore == true) rows += neverPaid
      rows += Why(Glyph.Vector(Icons.Outlined.Close), "Platbu jste zrušil$a, nic neodešlo.")
      if (d.isNotEmpty()) rows += Why(Glyph.Res(R.drawable.ic_act_error), d)
    }
    EventType.REPORTED -> {
      rows += Why(Glyph.Res(R.drawable.ic_act_flag), "Účet ${e.accountLast4?.let { ActivityText.account(it) + " " } ?: ""}jste nahlásil$a bance jako podezřelý.")
      if (d.isNotEmpty()) rows += Why(Glyph.Res(R.drawable.ic_act_error), d)
    }
    EventType.BANK_QUESTION, EventType.SCAM_TEXT -> Unit
  }
  return rows
}

@Composable
private fun CallButton(contactDative: String, onCall: () -> Unit) {
  Button(
      onClick = onCall,
      modifier = Modifier.fillMaxWidth().padding(top = 20.dp).defaultMinSize(minHeight = 50.dp),
      shape = MaterialTheme.shapes.small,
      colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
  ) {
    Icon(Icons.Outlined.Call, contentDescription = null, modifier = Modifier.size(20.dp))
    Spacer(Modifier.size(8.dp))
    Text("Zavolat $contactDative", style = MaterialTheme.typography.labelLarge)
  }
}

/** Podezřelá zpráva: co Iris přečetla a doména odkazu – zvýrazněná, ale neklikatelná. */
@Composable
private fun ScamMessageCard(e: HistoryEvent) {
  val s = LocalSemantic.current
  if (e.detail == null && e.domain == null) return
  Spacer(Modifier.height(16.dp))
  ListCard {
    Column(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}.padding(16.dp)) {
      Text("Zpráva z fotky", style = MaterialTheme.typography.bodySmall, color = s.muted)
      e.detail?.let { Text(it, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 4.dp)) }
      e.domain?.let {
        Text(
            "Odkaz: $it",
            style = MaterialTheme.typography.bodyLarge.copy(textDecoration = androidx.compose.ui.text.style.TextDecoration.Underline),
            color = s.warn,
            modifier = Modifier.padding(top = 6.dp),
        )
      }
    }
  }
}

@Composable
private fun WhyList(rows: List<Why>, iconColor: Color) {
  if (rows.isEmpty()) return
  ListCard {
    rows.forEachIndexed { i, r ->
      if (i > 0) HorizontalDivider(Modifier.padding(horizontal = 16.dp), thickness = 1.dp, color = LocalSemantic.current.line)
      Row(
          Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}.padding(horizontal = 16.dp, vertical = 13.dp),
          horizontalArrangement = Arrangement.spacedBy(12.dp),
          verticalAlignment = Alignment.Top,
      ) {
        Box(Modifier.padding(top = 1.dp)) { GlyphIcon(r.glyph, iconColor, 20.dp) }
        Text(r.text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
      }
    }
  }
}
