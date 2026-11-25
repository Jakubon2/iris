package cz.druheoci.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import cz.druheoci.core.Czech
import cz.druheoci.flow.MainViewModel
import cz.druheoci.history.EventType
import cz.druheoci.history.HistoryEvent
import cz.druheoci.ui.theme.LocalSemantic
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/** Přehled: co Strážce udělal – zaplacené a zastavené platby, dotazy na banku. */
@Composable
fun HistoryScreen(vm: MainViewModel) {
  val events by vm.historyStore.events.collectAsState()
  val summary = remember(events) { vm.historyStore.summary() }
  LazyColumn(
      Modifier.fillMaxSize().padding(horizontal = 20.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    item {
      Text(
          "Přehled",
          style = MaterialTheme.typography.headlineLarge,
          modifier = Modifier.padding(top = 16.dp).semantics { heading() },
      )
    }
    item { SummaryCard(summary.stopped, summary.protectedMinor, summary.paid, summary.paidMinor) }
    if (events.isEmpty()) {
      item {
        Text(
            "Zatím tu nic není. Až zkontrolujete první platbu, uvidíte ji tady.",
            style = MaterialTheme.typography.bodyLarge,
            color = LocalSemantic.current.muted,
            modifier = Modifier.padding(vertical = 24.dp),
        )
      }
    }
    items(events) { EventRow(it) }
    item { Box(Modifier.padding(8.dp)) }
  }
}

@Composable
private fun SummaryCard(stopped: Int, protectedMinor: Long, paid: Int, paidMinor: Long) {
  val s = LocalSemantic.current
  Card(
      Modifier.fillMaxWidth(),
      colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
      shape = MaterialTheme.shapes.large,
  ) {
    Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
      Text("Tento měsíc", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
      Text(
          if (stopped == 0) "Strážce zatím nemusel nic zastavit."
          else "Strážce zastavil ${if (stopped == 1) "jednu" else Czech.number(stopped.toLong(), Czech.Gender.FEMININE)} ${Czech.form(stopped.toLong(), "podezřelou platbu", "podezřelé platby", "podezřelých plateb")}",
          style = MaterialTheme.typography.headlineSmall,
          color = MaterialTheme.colorScheme.onPrimaryContainer,
      )
      if (protectedMinor > 0) {
        Text(
            "Ochránil ${Czech.amountForDisplay(protectedMinor)}",
            style = MaterialTheme.typography.displaySmall,
            color = s.ok,
        )
      }
      Text(
          "Zaplaceno: $paid× · ${Czech.amountForDisplay(paidMinor)}",
          style = MaterialTheme.typography.bodyLarge,
          color = MaterialTheme.colorScheme.onPrimaryContainer,
      )
    }
  }
}

private val TIME = DateTimeFormatter.ofPattern("H:mm")

@Composable
private fun EventRow(e: HistoryEvent) {
  val s = LocalSemantic.current
  val (icon, color) =
      when (e.type) {
        EventType.PAID -> Icons.Filled.CheckCircle to s.ok
        EventType.STOPPED, EventType.DUPLICATE -> Icons.Filled.Warning to s.danger
        EventType.REPORTED -> Icons.Filled.CheckCircle to s.ok
        EventType.UNUSUAL -> Icons.Filled.Warning to s.warn
        EventType.CANCELLED -> Icons.Filled.Close to s.muted
        EventType.BANK_QUESTION -> Icons.Filled.Info to MaterialTheme.colorScheme.primary
      }
  val today = LocalDate.now()
  val day =
      when (e.at.toLocalDate()) {
        today -> "Dnes"
        today.minusDays(1) -> "Včera"
        else -> "${e.at.dayOfMonth}. ${e.at.monthValue}."
      }
  Card(
      Modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
      colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
      shape = MaterialTheme.shapes.medium,
  ) {
    Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.Top) {
      Box(Modifier.size(40.dp).background(color.copy(alpha = 0.14f), CircleShape), contentAlignment = Alignment.Center) {
        Icon(icon, contentDescription = null, tint = color)
      }
      Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(e.type.title, style = MaterialTheme.typography.titleMedium)
        val parts =
            listOfNotNull(
                e.amountMinor?.let { Czech.amountForDisplay(it) },
                e.label,
                e.accountLast4?.let { "účet\u00A0…\u2060$it" },
            )
        if (parts.isNotEmpty()) Text(parts.joinToString(" · "), style = MaterialTheme.typography.bodyLarge)
        e.detail?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = s.muted) }
        Text("$day ${e.at.format(TIME)}", style = MaterialTheme.typography.bodySmall, color = s.muted)
      }
    }
  }
}
