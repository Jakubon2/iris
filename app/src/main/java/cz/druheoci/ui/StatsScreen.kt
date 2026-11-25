package cz.druheoci.ui

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cz.druheoci.flow.MainViewModel
import cz.druheoci.stats.Attempt
import cz.druheoci.stats.AttemptOutcome
import cz.druheoci.stats.StatsSummary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Otevírá se z Nastavení → Pro vývojáře; MainScreen ji zobrazí přes celou obrazovku. */
object StatsNav {
  var open by mutableStateOf(false)
}

private val OkColor = Color(0xFF1D7A3E)
private val WarnColor = Color(0xFF9A5A00)
private val BadColor = Color(0xFFB3261E)

@Composable
fun StatsScreen(vm: MainViewModel) {
  val attempts by vm.rehearsalStats.attempts.collectAsState()
  val summary = StatsSummary.of(attempts)
  val context = LocalContext.current
  BackHandler { StatsNav.open = false }
  Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
    Column(
        Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        TextButton(onClick = { StatsNav.open = false }) { Text("‹ Zpět") }
        Text("Statistika zkoušek", fontSize = 26.sp, fontWeight = FontWeight.Bold, modifier = Modifier.semantics { heading() })
      }
      if (summary.total == 0) {
        Text("Zatím žádné pokusy. Každá interakce (ťuknutí, otázka na banku) se započítá automaticky.", fontSize = 18.sp)
      }
      BigNumber("Úspěšnost", "${summary.success}/${summary.total}", "${summary.successPct} %", colorFor(summary.successPct))
      BigNumber(
          "Bez zásahu",
          "${summary.clean}/${summary.total}",
          "hlasem, bez „nerozuměla jsem“ a bez tlačítek",
          colorFor(if (summary.total == 0) 0 else summary.clean * 100 / summary.total),
      )
      Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Text("Latence", fontWeight = FontWeight.Bold, fontSize = 20.sp)
          LatencyRow("Ťuknutí → otázka / odpověď", summary.questionMedian, summary.questionP90)
          LatencyRow("Fotka z brýlí", summary.photoMedian, summary.photoP90)
          Text(
              "Nejhorší ticho: " + (summary.worstSilence?.let { "${StatsSummary.secs(it)} s" } ?: "–"),
              fontSize = 17.sp,
              color = if ((summary.worstSilence ?: 0) > 3_000) BadColor else MaterialTheme.colorScheme.onSurface,
          )
        }
      }
      Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Text("Podle scénáře", fontWeight = FontWeight.Bold, fontSize = 20.sp)
          summary.byKind.filterValues { it.second > 0 }.forEach { (k, v) ->
            Text("${k.label}: ${v.first}/${v.second}", fontSize = 17.sp)
          }
          if (summary.byKind.values.all { it.second == 0 }) Text("–", fontSize = 17.sp)
        }
      }
      Button(
          onClick = {
            val send =
                Intent(Intent.ACTION_SEND).apply {
                  type = "text/plain"
                  putExtra(Intent.EXTRA_TEXT, summary.pitchText())
                }
            runCatching { context.startActivity(Intent.createChooser(send, "Sdílet souhrn")) }
          },
          enabled = summary.total > 0,
          modifier = Modifier.fillMaxWidth(),
      ) { Text("Sdílet souhrn") }
      if (summary.total > 0) Text(summary.pitchText(), fontSize = 16.sp)
      Text("Posledních 20 pokusů", fontWeight = FontWeight.Bold, fontSize = 20.sp)
      attempts.takeLast(20).reversed().forEach { AttemptRow(it) }
      OutlinedButton(onClick = { vm.rehearsalStats.clear() }, modifier = Modifier.fillMaxWidth()) { Text("Vynulovat statistiku") }
    }
  }
}

private fun colorFor(pct: Int) = when {
  pct >= 90 -> OkColor
  pct >= 70 -> WarnColor
  else -> BadColor
}

@Composable
private fun BigNumber(label: String, value: String, sub: String, color: Color) {
  Card(Modifier.fillMaxWidth()) {
    Column(Modifier.padding(16.dp)) {
      Text(label, fontSize = 18.sp)
      Text(value, fontSize = 44.sp, fontWeight = FontWeight.ExtraBold, color = color)
      Text(sub, fontSize = 16.sp)
    }
  }
}

@Composable
private fun LatencyRow(label: String, median: Long?, p90: Long?) {
  Text(
      "$label: medián ${median?.let { StatsSummary.secs(it) + " s" } ?: "–"}, 90 % do ${p90?.let { StatsSummary.secs(it) + " s" } ?: "–"}",
      fontSize = 17.sp,
  )
}

@Composable
private fun AttemptRow(a: Attempt) {
  val (label, color) =
      when {
        a.outcome == AttemptOutcome.SUCCESS && a.clean -> "Úspěch" to OkColor
        a.outcome == AttemptOutcome.SUCCESS -> "Úspěch se zásahem" to WarnColor
        a.outcome == AttemptOutcome.FAIL -> "Neúspěch" to BadColor
        else -> "Přerušeno" to Color.Gray
      }
  val time = SimpleDateFormat("d. M. HH:mm", Locale.forLanguageTag("cs-CZ")).format(Date(a.atMs))
  Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
    Box(Modifier.background(color.copy(alpha = 0.15f), RoundedCornerShape(50)).padding(horizontal = 10.dp, vertical = 4.dp)) {
      Text(label, color = color, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
    }
    Column(Modifier.weight(1f)) {
      Text("${a.kind.label} · $time", fontSize = 16.sp)
      Text(
          listOfNotNull(
                  a.questionMs?.let { "otázka ${StatsSummary.secs(it)} s" },
                  a.photoMs?.let { "fotka ${StatsSummary.secs(it)} s" },
                  a.unclearCount.takeIf { it > 0 }?.let { "nerozuměla ${it}×" },
                  a.detail.takeIf { a.outcome == AttemptOutcome.FAIL },
              )
              .joinToString(" · "),
          fontSize = 14.sp,
      )
    }
  }
}
