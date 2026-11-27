package cz.druheoci.ui

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import cz.druheoci.flow.MainViewModel
import cz.druheoci.stats.Attempt
import cz.druheoci.stats.AttemptOutcome
import cz.druheoci.stats.StatsSummary
import cz.druheoci.ui.theme.Iris
import cz.druheoci.ui.theme.LocalSemantic
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Otevírá se z Nastavení → Pro vývojáře; MainScreen ji zobrazí přes celou obrazovku. */
object StatsNav {
  var open by mutableStateOf(false)
}

/** Cíl pro „ťuknutí → otázka“ (čárkovaná značka v grafu). */
private const val QUESTION_TARGET_MS = 5_000L

/**
 * Statistika zkoušek (mockup `docs/design/iris/11-drobnosti.html`). Barvy: ≥ 90 % limetka, 70–89 % jantar,
 * pod 70 % jantar se slovem „pod cílem“. Červená tu není, nejde o podvod.
 */
@Composable
fun StatsScreen(vm: MainViewModel) {
  val attempts by vm.rehearsalStats.attempts.collectAsState()
  val summary = StatsSummary.of(attempts)
  val context = LocalContext.current
  val s = LocalSemantic.current
  BackHandler { StatsNav.open = false }
  val share: () -> Unit = {
    val send =
        Intent(Intent.ACTION_SEND).apply {
          type = "text/plain"
          putExtra(Intent.EXTRA_TEXT, summary.pitchText())
        }
    runCatching { context.startActivity(Intent.createChooser(send, "Sdílet souhrn")) }
  }
  Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
    Column(Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
      Row(Modifier.fillMaxWidth().heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = { StatsNav.open = false }, modifier = Modifier.padding(start = 0.dp)) {
          Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Zpět", tint = MaterialTheme.colorScheme.onBackground)
        }
        Spacer(Modifier.weight(1f))
        if (summary.total > 0) {
          IconButton(onClick = share) {
            Icon(Icons.Outlined.Share, contentDescription = "Sdílet souhrn", tint = MaterialTheme.colorScheme.onBackground)
          }
        }
      }
      Text(
          "Statistika zkoušek",
          style = MaterialTheme.typography.headlineLarge,
          color = MaterialTheme.colorScheme.onBackground,
          modifier = Modifier.padding(top = 6.dp, bottom = 20.dp).semantics { heading() },
      )
      if (attempts.isEmpty()) {
        EmptyStats()
        return@Column
      }

      SummaryPanel(summary)

      Group("Latence")
      val counted = attempts.filter { it.outcome != AttemptOutcome.ABORTED }
      val first = counted.mapNotNull { it.firstWordMs }
      val firstMedian = StatsSummary.percentile(first, 50)
      val firstP90 = StatsSummary.percentile(first, 90)
      val scaleMs =
          maxOf(8_000L, listOfNotNull(summary.questionP90, summary.photoP90, firstP90).maxOrNull()?.let { ((it + 1_999) / 2_000) * 2_000 } ?: 0L)
      KitList {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
          LatencyRow("Ťuknutí → otázka / odpověď", summary.questionMedian, summary.questionP90, scaleMs, QUESTION_TARGET_MS)
          KitDivider()
          LatencyRow("Fotka z brýlí", summary.photoMedian, summary.photoP90, scaleMs)
          KitDivider()
          LatencyRow("Ťuknutí → první slovo", firstMedian, firstP90, scaleMs)
          Axis(scaleMs)
          KitDivider(Modifier.padding(top = 13.dp))
          val worst = summary.worstSilence
          Row(
              Modifier.fillMaxWidth().padding(vertical = 13.dp).semantics(mergeDescendants = true) {},
              verticalAlignment = Alignment.CenterVertically,
          ) {
            Text("Nejhorší ticho", style = MaterialTheme.typography.bodySmall, color = s.muted, modifier = Modifier.weight(1f))
            Text(
                worst?.let { "${StatsSummary.secs(it)} s" } ?: "–",
                style = MaterialTheme.typography.titleSmall,
                color = if ((worst ?: 0) > 3_000) s.warn else MaterialTheme.colorScheme.onSurface,
            )
          }
        }
      }

      Group("Podle scénáře")
      KitList {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 2.dp)) {
          summary.byKind.entries.forEachIndexed { i, (k, v) ->
            if (i > 0) KitDivider()
            Row(Modifier.fillMaxWidth().padding(vertical = 12.dp).semantics(mergeDescendants = true) {}) {
              Text(k.label, style = MaterialTheme.typography.bodyMedium, color = s.muted, modifier = Modifier.weight(1f))
              Text(if (v.second > 0) "${v.first}/${v.second}" else "–", style = MaterialTheme.typography.titleSmall)
            }
          }
        }
      }
      Spacer(Modifier.height(12.dp))
      KitOutlineButton("Sdílet souhrn", share, icon = Icons.Outlined.Share, enabled = summary.total > 0)

      Group("Posledních 20 pokusů")
      KitList {
        attempts.takeLast(20).reversed().forEachIndexed { i, a ->
          if (i > 0) KitDivider()
          AttemptRow(a)
        }
      }
      TextButton(onClick = { vm.rehearsalStats.clear() }, modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Text("Vynulovat statistiku", style = MaterialTheme.typography.labelLarge, color = s.muted)
      }
    }
  }
}

@Composable
private fun Group(title: String) {
  Text(
      title,
      style = MaterialTheme.typography.labelMedium,
      color = LocalSemantic.current.muted,
      modifier = Modifier.padding(top = 24.dp, bottom = 10.dp).semantics { heading() },
  )
}

@Composable
private fun EmptyStats() {
  val cs = MaterialTheme.colorScheme
  Column(Modifier.fillMaxWidth().padding(top = 64.dp, start = 12.dp, end = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
    KitEmblem(cs.surfaceVariant, cs.onSurface, size = 60.dp) { KitIcon(KitGlyph.CHART, size = 28.dp) }
    Spacer(Modifier.height(16.dp))
    Text(
        "Zatím žádné pokusy. Každá interakce (ťuknutí, otázka na banku) se započítá automaticky.",
        style = MaterialTheme.typography.bodyMedium,
        color = LocalSemantic.current.muted,
        textAlign = TextAlign.Center,
    )
  }
}

/** Barva čísla na tmavém panelu: limetka / jantar; pod 70 % navíc slovo „pod cílem“. */
private fun pctColor(pct: Int): Color = if (pct >= 90) Iris.Lime else Iris.AmberOnDark

private fun pokusu(n: Int) =
    when {
      n == 1 -> "1 pokus"
      n in 2..4 -> "$n pokusy"
      else -> "$n pokusů"
    }

@Composable
private fun SummaryPanel(summary: StatsSummary) {
  val s = LocalSemantic.current
  val cleanPct = if (summary.total == 0) 0 else (summary.clean * 100 + summary.total / 2) / summary.total
  Column(Modifier.fillMaxWidth().kitGlowPanel(MaterialTheme.shapes.medium).padding(20.dp)) {
    Text("Celkem · ${pokusu(summary.total)}", style = MaterialTheme.typography.bodySmall, color = s.mutedOnInverse)
    Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(28.dp)) {
      BigPct(summary.successPct, "Úspěšnost · ${summary.success}/${summary.total}", Modifier.weight(1f, fill = false))
      BigPct(cleanPct, "Bez zásahu · ${summary.clean}/${summary.total}", Modifier.weight(1f, fill = false))
    }
    HorizontalDivider(Modifier.padding(top = 18.dp), thickness = 1.dp, color = Color.White.copy(alpha = 0.10f))
    Text(
        "Bez zásahu = hlasem, bez „nerozuměla jsem“ a bez tlačítek.",
        style = MaterialTheme.typography.bodySmall,
        color = s.onInverse.copy(alpha = 0.85f),
        modifier = Modifier.padding(top = 14.dp),
    )
  }
}

@Composable
private fun BigPct(pct: Int, sub: String, modifier: Modifier) {
  val s = LocalSemantic.current
  Column(modifier.semantics(mergeDescendants = true) {}) {
    Text("$pct %", style = MaterialTheme.typography.displaySmall, color = pctColor(pct))
    Text(
        if (pct < 70) "$sub · pod cílem" else sub,
        style = MaterialTheme.typography.bodySmall,
        color = s.mutedOnInverse,
        modifier = Modifier.padding(top = 6.dp),
    )
  }
}

@Composable
private fun LatencyRow(label: String, median: Long?, p90: Long?, scaleMs: Long, targetMs: Long? = null) {
  val s = LocalSemantic.current
  val cs = MaterialTheme.colorScheme
  val value = "medián ${median?.let { StatsSummary.secs(it) + " s" } ?: "–"} · 90 % do ${p90?.let { StatsSummary.secs(it) + " s" } ?: "–"}"
  Column(Modifier.fillMaxWidth().padding(vertical = 13.dp).semantics(mergeDescendants = true) { contentDescription = "$label, $value" }) {
    Text(label, style = MaterialTheme.typography.bodySmall, color = s.muted)
    Text(value, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 2.dp))
    val track = cs.surfaceVariant
    val range = cs.outline
    val ink = cs.onSurface
    val tgtColor = s.muted
    Canvas(Modifier.fillMaxWidth().height(16.dp).padding(top = 5.dp)) {
      val h = 6.dp.toPx()
      val y = (size.height - h) / 2
      val r = CornerRadius(h / 2)
      fun x(ms: Long) = (ms.toFloat() / scaleMs).coerceIn(0f, 1f) * size.width
      drawRoundRect(track, topLeft = Offset(0f, y), size = Size(size.width, h), cornerRadius = r)
      p90?.let { drawRoundRect(range, topLeft = Offset(0f, y), size = Size(x(it), h), cornerRadius = r) }
      targetMs?.let {
        val tx = x(it)
        drawLine(
            tgtColor,
            Offset(tx, 0f),
            Offset(tx, size.height),
            strokeWidth = 1.5.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 2.dp.toPx())),
        )
      }
      median?.let {
        val w = 3.dp.toPx()
        val mh = 12.dp.toPx()
        drawRoundRect(ink, topLeft = Offset(x(it) - w / 2, (size.height - mh) / 2), size = Size(w, mh), cornerRadius = CornerRadius(w / 2))
      }
    }
  }
}

@Composable
private fun Axis(scaleMs: Long) {
  val steps = 4
  Row(Modifier.fillMaxWidth().padding(top = 0.dp)) {
    for (i in 0..steps) {
      val sec = scaleMs / 1000 * i / steps
      Text(
          if (i == 0 || i == steps) "$sec s" else "$sec",
          style = MaterialTheme.typography.labelSmall,
          color = LocalSemantic.current.muted,
          textAlign = if (i == 0) TextAlign.Start else if (i == steps) TextAlign.End else TextAlign.Center,
          modifier = Modifier.weight(1f),
      )
    }
  }
}

@Composable
private fun AttemptRow(a: Attempt) {
  val s = LocalSemantic.current
  val cs = MaterialTheme.colorScheme
  data class B(val label: String, val bg: Color, val fg: Color, val outline: Boolean = false)
  val b =
      when {
        a.outcome == AttemptOutcome.SUCCESS && a.clean -> B("Úspěch", s.inverse, s.accent)
        a.outcome == AttemptOutcome.SUCCESS -> B("Úspěch se zásahem", cs.surfaceVariant, cs.onSurface)
        a.outcome == AttemptOutcome.FAIL -> B("Neúspěch", s.warnContainer, s.warn)
        else -> B("Přerušeno", Color.Transparent, s.muted, outline = true)
      }
  val time = SimpleDateFormat("d. M. HH:mm", Locale.forLanguageTag("cs-CZ")).format(Date(a.atMs))
  val meta =
      listOfNotNull(
              a.questionMs?.let { "otázka ${StatsSummary.secs(it)} s" },
              a.photoMs?.let { "fotka ${StatsSummary.secs(it)} s" },
              a.unclearCount.takeIf { it > 0 }?.let { "nerozuměla ${it}×" },
              a.detail.takeIf { a.outcome == AttemptOutcome.FAIL && it.isNotBlank() },
          )
          .joinToString(" · ")
          .ifEmpty { "–" }
  Row(
      Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp).semantics(mergeDescendants = true) {},
      horizontalArrangement = Arrangement.spacedBy(12.dp),
      verticalAlignment = Alignment.Top,
  ) {
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
      Text("${a.kind.label} · $time", style = MaterialTheme.typography.titleSmall)
      Text(meta, style = MaterialTheme.typography.bodySmall, color = s.muted)
    }
    Box(
        Modifier.background(b.bg, MaterialTheme.shapes.extraSmall)
            .then(if (b.outline) Modifier.border(1.dp, cs.outline, MaterialTheme.shapes.extraSmall) else Modifier)
            .padding(horizontal = 9.dp, vertical = 4.dp)) {
      Text(b.label, style = MaterialTheme.typography.labelMedium, color = b.fg)
    }
  }
}
