package cz.druheoci.ui

import android.content.Context
import android.view.accessibility.AccessibilityManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import cz.druheoci.core.FlowState
import cz.druheoci.core.fake.DemoData
import cz.druheoci.flow.MainViewModel
import cz.druheoci.ui.theme.LocalSemantic
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flatMapLatest

// =====================================================================================================
// „Co Iris umí“ – výuka pro starší uživatele: 5 krátkých lekcí, na obrazovce velkým písmem a nahlas hlasem Iris.
// Lekce 1–3 mají bezpečné cvičení (vzorový obrázek + demo banka, viz MainViewModel.startPractice).
// Nic se neposouvá samo, každá lekce se dá zopakovat, celá výuka projít znovu.
// =====================================================================================================

/** Otevření výuky z Domů, z Nastavení a z nabídky po průvodci (stejně jako StatsNav). */
object TutorialNav {
  var open by mutableStateOf(false)
}

/** Postup výuky (hotové lekce, nabídka po průvodci) – jen v telefonu, SharedPreferences. */
class TutorialProgress(context: Context) {
  private val prefs = context.getSharedPreferences("tutorial", Context.MODE_PRIVATE)

  var done: Set<Int> by mutableStateOf(prefs.getStringSet(KEY_DONE, emptySet()).orEmpty().mapNotNull { it.toIntOrNull() }.toSet())
    private set

  val offered: Boolean get() = prefs.getBoolean(KEY_OFFERED, false)

  fun markDone(index: Int) {
    if (index in done) return
    done = done + index
    prefs.edit().putStringSet(KEY_DONE, done.map { it.toString() }.toSet()).apply()
  }

  fun markOffered() = prefs.edit().putBoolean(KEY_OFFERED, true).apply()

  /** Kde začít: první neprojitá lekce, po projití všech znovu od začátku. */
  fun startIndex(count: Int): Int = (0 until count).firstOrNull { it !in done } ?: 0

  private companion object {
    const val KEY_DONE = "done"
    const val KEY_OFFERED = "offered"
  }
}

internal enum class PracticeKind { PAY, SCAM, BANK }

internal enum class LessonTone { LIME, RED, INK }

internal data class Lesson(
    val title: String,
    val sentences: List<String>,
    val steps: List<Pair<KitGlyph, String>>,
    val emblem: KitGlyph,
    val tone: LessonTone,
    val practice: PracticeKind? = null,
) {
  /** Co Iris řekne nahlas – nadpis a stejné věty jako na obrazovce (do ~30 s). */
  val spoken: String get() = (listOf("$title.") + sentences).joinToString(" ")
}

/** Texty lekcí. [contactDative] = „Lence“ z profilu, [feminine] = oslovení „platila“. */
internal fun tutorialLessons(contactDative: String, feminine: Boolean): List<Lesson> {
  val whom = contactDative.ifBlank { "blízké osobě" }
  val paid = if (feminine) "platila" else "platil"
  return listOf(
      Lesson(
          "Zaplatit složenku",
          listOf(
              "Ťukněte na brýle a podívejte se na QR kód na složence.",
              "Iris řekne, komu a kolik platíte, a zeptá se: Zaplatit?",
              "Řekněte „ano“ a potvrďte otiskem prstu v telefonu.",
          ),
          listOf(KitGlyph.TOUCH to "Ťuknout", KitGlyph.EYE to "Podívat se", KitGlyph.MIC to "„Ano“", KitGlyph.FINGERPRINT to "Otisk prstu"),
          KitGlyph.GLASSES,
          LessonTone.LIME,
          PracticeKind.PAY,
      ),
      Lesson(
          "Varování před podvodem",
          listOf(
              "Když QR kód vede na podezřelý účet, Iris platbu zastaví.",
              "Řekne vám proč a nabídne: Chcete zavolat $whom?",
              "Taková platba se nezaplatí.",
          ),
          listOf(KitGlyph.EYE to "Podezřelý QR", KitGlyph.SHIELD_X to "Iris zastaví", KitGlyph.PHONE to "Zavolat $whom"),
          KitGlyph.SHIELD_X,
          LessonTone.RED,
          PracticeKind.SCAM,
      ),
      Lesson(
          "Zeptat se banky",
          listOf(
              "Ťukněte na brýle dvakrát. Iris řekne: Ptejte se.",
              "Zeptejte se třeba: Kolik mám na účtu? Co jsem naposledy $paid? Kde je bankomat?",
              "Když nevíte, zeptejte se: Co umíš?",
          ),
          listOf(KitGlyph.TOUCH to "2× ťuknout", KitGlyph.MIC to "Zeptat se", KitGlyph.BANK to "Odpověď"),
          KitGlyph.BANK,
          LessonTone.LIME,
          PracticeKind.BANK,
      ),
      Lesson(
          "Dopis a cenovka",
          listOf(
              "Ťukněte a podívejte se na dopis. Iris vám ho krátce shrne.",
              "Cenu v cizí měně, třeba v eurech, přepočítá na koruny.",
          ),
          listOf(KitGlyph.EYE to "Dopis", KitGlyph.MIC to "Shrnutí", KitGlyph.CASH to "Cena v korunách"),
          KitGlyph.EYE,
          LessonTone.LIME,
      ),
      Lesson(
          "Zastavit",
          listOf(
              "Iris kdykoli zastavíte dalším ťuknutím na brýle.",
              "Bez vašeho otisku prstu se nikdy nic nezaplatí.",
          ),
          listOf(KitGlyph.TOUCH to "Ťuknout znovu", KitGlyph.BLOCK to "Zastaveno", KitGlyph.FINGERPRINT to "Bez otisku nic"),
          KitGlyph.FINGERPRINT,
          LessonTone.INK,
      ),
  )
}

private fun talkBackOn(context: Context): Boolean =
    runCatching { context.getSystemService(AccessibilityManager::class.java)?.isTouchExplorationEnabled == true }.getOrDefault(false)

/** Výuka „Co Iris umí“ přes celou obrazovku. */
@Composable
fun TutorialScreen(vm: MainViewModel, callbacks: AppCallbacks, onClose: () -> Unit) {
  val context = LocalContext.current
  val progress = remember { TutorialProgress(context) }
  val profile by vm.profile.collectAsState()
  val practice by vm.practiceActive.collectAsState()
  val lessons = remember(profile.contactDative, profile.feminine) { tutorialLessons(profile.contactDative, profile.feminine) }
  var index by rememberSaveable { mutableIntStateOf(progress.startIndex(lessons.size)) }
  // S TalkBackem čte lekci čtečka; Iris mluví jen na „Zopakovat“, ať se dva hlasy nepřekrývají.
  val talkBack = remember { talkBackOn(context) }

  DisposableEffect(Unit) {
    onDispose {
      vm.stopSpeaking()
      vm.endPractice()
    }
  }
  LaunchedEffect(index) {
    delay(350)
    if (!talkBack) vm.speakTutorial(lessons[index].spoken)
  }

  if (practice) {
    BackHandler { vm.endPractice() }
    PracticeView(vm, callbacks)
    return
  }

  val close = {
    vm.stopSpeaking()
    onClose()
  }
  BackHandler { if (index > 0) index -= 1 else close() }
  LessonPage(
      lesson = lessons[index],
      index = index,
      count = lessons.size,
      done = progress.done,
      onClose = close,
      onReplay = { vm.speakTutorial(lessons[index].spoken) },
      onBack = { if (index > 0) index -= 1 else close() },
      onNext = {
        progress.markDone(index)
        if (index < lessons.lastIndex) index += 1 else close()
      },
      onPractice = { kind ->
        progress.markDone(index)
        vm.startPractice(
            when (kind) {
              PracticeKind.PAY -> DemoData.Scenario.O2
              PracticeKind.SCAM -> DemoData.Scenario.PARKING_SCAM
              PracticeKind.BANK -> null
            })
      },
  )
}

@Composable
internal fun LessonPage(
    lesson: Lesson,
    index: Int,
    count: Int,
    done: Set<Int>,
    onClose: () -> Unit,
    onReplay: () -> Unit,
    onBack: () -> Unit,
    onNext: () -> Unit,
    onPractice: (PracticeKind) -> Unit,
) {
  val s = LocalSemantic.current
  val scroll = rememberScrollState()
  LaunchedEffect(index) { scroll.scrollTo(0) }
  val body = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Normal, lineHeight = MaterialTheme.typography.headlineSmall.fontSize * 1.4f)
  Column(
      Modifier.fillMaxSize()
          .background(MaterialTheme.colorScheme.background)
          .safeDrawingPadding()
          .verticalScroll(scroll)
          .padding(horizontal = 20.dp, vertical = 12.dp),
      verticalArrangement = Arrangement.spacedBy(20.dp),
  ) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      IconButton(onClick = onClose, modifier = Modifier.size(56.dp)) {
        Icon(Icons.Outlined.Close, contentDescription = "Zavřít výuku", modifier = Modifier.size(26.dp))
      }
      Text("Co Iris umí", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f).padding(start = 4.dp))
      Text("Lekce ${index + 1} z $count", style = MaterialTheme.typography.titleMedium, color = s.muted)
    }
    LessonDots(index, count, done)
    Illustration(lesson)
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
      Text(
          lesson.title,
          style = MaterialTheme.typography.headlineLarge,
          color = MaterialTheme.colorScheme.onBackground,
          modifier =
              Modifier.semantics {
                heading()
                liveRegion = LiveRegionMode.Polite
                contentDescription = "Lekce ${index + 1} z $count: ${lesson.title}"
              },
      )
      lesson.sentences.forEach { Text(it, style = body, color = MaterialTheme.colorScheme.onBackground) }
    }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
      lesson.practice?.let { kind ->
        Button(
            onClick = { onPractice(kind) },
            modifier =
                Modifier.fillMaxWidth().defaultMinSize(minHeight = 60.dp).semantics {
                  contentDescription = "Vyzkoušet. Cvičení na vzorovém obrázku, nic se nezaplatí."
                },
            shape = MaterialTheme.shapes.small,
            colors = ButtonDefaults.buttonColors(containerColor = s.accent, contentColor = s.onAccent),
        ) {
          Icon(Icons.Outlined.PlayArrow, contentDescription = null, modifier = Modifier.padding(end = 10.dp).size(24.dp))
          Text("Vyzkoušet", style = MaterialTheme.typography.labelLarge.copy(fontSize = MaterialTheme.typography.titleLarge.fontSize))
        }
        Text(
            when (kind) {
              PracticeKind.PAY -> "Cvičení na vzorové složence. Nic se nezaplatí."
              PracticeKind.SCAM -> "Cvičení na vzorovém parkovacím automatu. Nic se nezaplatí."
              PracticeKind.BANK -> "Cvičení s ukázkovým účtem. Iris po tónu poslouchá."
            },
            style = MaterialTheme.typography.bodyLarge,
            color = s.muted,
        )
      }
      IrisSecondary("Zopakovat", onReplay, description = "Zopakovat. Iris lekci přečte znovu.", icon = Icons.Outlined.Refresh)
      Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        IrisSecondary("Zpět", onBack, Modifier.weight(1f), description = if (index == 0) "Zpět, zavřít výuku" else "Zpět na předchozí lekci")
        IrisPrimary(if (index == count - 1) "Hotovo" else "Další", onNext, Modifier.weight(1f), description = if (index == count - 1) "Hotovo, zavřít výuku" else "Další lekce")
      }
    }
    Spacer(Modifier.height(8.dp))
  }
}

/** Pět dílků postupu: aktuální grafit, hotové limetka (jen výplň), ostatní linka. Význam nese „Lekce X z 5“. */
@Composable
private fun LessonDots(index: Int, count: Int, done: Set<Int>) {
  val s = LocalSemantic.current
  Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
    repeat(count) { i ->
      val color =
          when {
            i == index -> MaterialTheme.colorScheme.onBackground
            i in done -> s.accent
            else -> MaterialTheme.colorScheme.outline
          }
      Box(Modifier.weight(1f).height(5.dp).background(color, CircleShape))
    }
  }
}

/** Obrázek lekce: světlý panel s kruhy z rohu (jediný zdroj kruhů na obrazovce), znak a kroky. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Illustration(lesson: Lesson) {
  val s = LocalSemantic.current
  val dark = false // Iris je vždy světlá
  val (bg, fg) =
      when (lesson.tone) {
        LessonTone.LIME -> s.accent to s.onAccent
        LessonTone.RED -> s.dangerContainer to s.danger
        LessonTone.INK -> s.inverse to s.accent
      }
  Column(
      Modifier.fillMaxWidth()
          .clip(MaterialTheme.shapes.medium)
          .background(MaterialTheme.colorScheme.surface)
          .kitCornerRings(dark)
          .semantics(mergeDescendants = true) { contentDescription = "Postup: " + lesson.steps.joinToString(", ") { it.second } }
          .padding(20.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(16.dp),
  ) {
    KitEmblem(bg = bg, fg = fg, size = 72.dp, ringColor = if (lesson.tone == LessonTone.LIME) MaterialTheme.colorScheme.onSurface else fg) {
      KitIcon(lesson.emblem, tint = fg, size = 36.dp)
    }
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
      lesson.steps.forEachIndexed { i, (glyph, label) ->
        Row(
            Modifier.background(MaterialTheme.colorScheme.surfaceContainerHigh, MaterialTheme.shapes.small)
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Box(Modifier.size(22.dp).background(MaterialTheme.colorScheme.onSurface, CircleShape), contentAlignment = Alignment.Center) {
            Text("${i + 1}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.surface)
          }
          KitIcon(glyph, size = 20.dp)
          Text(label, style = MaterialTheme.typography.titleSmall)
        }
      }
    }
  }
}

/** Cvičení: pruh „Cvičení – nic se nezaplatí“ a nad ním skutečný tok (Domů / obrazovka rozhodnutí). */
@OptIn(ExperimentalCoroutinesApi::class)
@Composable
private fun PracticeView(vm: MainViewModel, callbacks: AppCallbacks) {
  val running by vm.running.collectAsState()
  val calling by vm.calling.collectAsState()
  val state by remember(vm) { vm.flow.flatMapLatest { it.state } }.collectAsState(initial = FlowState.Idle)
  var seenActive by remember { mutableStateOf(false) }
  // Po skončení interakce (stav Idle, např. „Hotovo“ na obrazovce výsledku) zpět na lekci.
  LaunchedEffect(running, state, calling) {
    if (running || calling || state !is FlowState.Idle) seenActive = true
    else if (seenActive) {
      delay(400)
      vm.endPractice()
    }
  }
  val doubleTap by vm.practiceDoubleTap.collectAsState()
  Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).safeDrawingPadding()) {
    PracticeBanner(onEnd = vm::endPractice)
    // Cvičení se nespustí samo: čeká na ťuknutí na brýle (otázka = dvakrát). Tlačítko jen bez brýlí.
    if (!seenActive) PracticeHint(doubleTap, onTry = { if (doubleTap) vm.onDoubleTap() else vm.onTap() })
    Box(Modifier.weight(1f)) { HomeScreen(vm, callbacks, onCsasLogin = {}, onOpenSettings = {}) }
  }
}

@Composable
internal fun PracticeHint(doubleTap: Boolean, onTry: () -> Unit) {
  val s = LocalSemantic.current
  Column(
      Modifier.fillMaxWidth()
          .background(s.accent.copy(alpha = 0.18f))
          .padding(horizontal = 20.dp, vertical = 16.dp)
          .semantics { liveRegion = LiveRegionMode.Polite },
      verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Text(
        if (doubleTap) "Teď ťukněte na brýle dvakrát rychle za sebou." else "Teď ťukněte na brýle.",
        style = MaterialTheme.typography.headlineSmall,
        color = MaterialTheme.colorScheme.onBackground,
    )
    Text(
        if (doubleTap) "Iris řekne „Ptejte se“ a vy se zeptejte, třeba: Kolik mám na účtu?"
        else "Iris se podívá na vzorový obrázek a řekne, co vidí.",
        style = MaterialTheme.typography.bodyLarge,
        color = s.muted,
    )
    androidx.compose.material3.TextButton(onClick = onTry, modifier = Modifier.defaultMinSize(minHeight = 48.dp)) {
      Text("Nemám brýle – vyzkoušet v telefonu", style = MaterialTheme.typography.labelLarge)
    }
  }
}

@Composable
internal fun PracticeBanner(onEnd: () -> Unit) {
  val s = LocalSemantic.current
  Row(
      Modifier.fillMaxWidth()
          .background(s.inverse)
          .padding(horizontal = 20.dp, vertical = 10.dp)
          .semantics(mergeDescendants = true) {},
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Box(Modifier.size(12.dp).background(s.accent, CircleShape))
    Text(
        "Cvičení – nic se nezaplatí",
        style = MaterialTheme.typography.titleLarge,
        color = s.onInverse,
        modifier = Modifier.weight(1f),
    )
    androidx.compose.material3.OutlinedButton(
        onClick = onEnd,
        modifier = Modifier.defaultMinSize(minHeight = 56.dp),
        shape = MaterialTheme.shapes.small,
        border = androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(alpha = 0.35f)),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = s.onInverse),
    ) {
      Text("Zpět na lekci", style = MaterialTheme.typography.labelLarge)
    }
  }
}

/** Malá karta „Co Iris umí“ na Domů (pod kartou Iris). */
@Composable
fun TutorialHomeCard(onOpen: () -> Unit) {
  val context = LocalContext.current
  val progress = remember { TutorialProgress(context) }
  val s = LocalSemantic.current
  val total = 5
  val done = progress.done.count { it in 0 until total }
  val sub =
      when {
        done == 0 -> "5 krátkých lekcí. Iris vám je přečte."
        done < total -> "Hotovo $done z $total lekcí. Pokračovat."
        else -> "Všech $total lekcí hotovo. Projít znovu."
      }
  Row(
      Modifier.fillMaxWidth()
          .clip(MaterialTheme.shapes.medium)
          .background(MaterialTheme.colorScheme.surface)
          .clickable(role = Role.Button, onClickLabel = "Otevřít výuku", onClick = onOpen)
          .semantics(mergeDescendants = true) {}
          .defaultMinSize(minHeight = 64.dp)
          .padding(16.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    KitTile(bg = s.accent, size = 40.dp) {
      androidx.compose.foundation.Image(
          painterResource(cz.druheoci.R.drawable.ic_act_glasses),
          contentDescription = null,
          colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(s.onAccent),
          modifier = Modifier.size(22.dp),
      )
    }
    Column(Modifier.weight(1f)) {
      Text("Co Iris umí", style = MaterialTheme.typography.titleSmall.copy(fontSize = MaterialTheme.typography.bodyLarge.fontSize))
      Text(sub, style = MaterialTheme.typography.bodyMedium, color = s.muted)
    }
    Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = null, tint = s.muted)
  }
}

/**
 * Jednorázová nabídka po dokončení průvodce: „Chcete si vyzkoušet, co Iris umí?“.
 * Ukáže se jen tehdy, když uživatel průvodce prošel teď (ne při každém startu) a ještě nebyla nabídnuta.
 */
@Composable
fun TutorialOffer(onboardingDone: Boolean) {
  val context = LocalContext.current
  val progress = remember { TutorialProgress(context) }
  var sawOnboarding by remember { mutableStateOf(false) }
  var show by remember { mutableStateOf(false) }
  LaunchedEffect(onboardingDone) {
    if (!onboardingDone) sawOnboarding = true
    else if (sawOnboarding && !progress.offered) show = true
  }
  if (!show) return
  val dismiss = {
    progress.markOffered()
    show = false
  }
  AlertDialog(
      onDismissRequest = dismiss,
      containerColor = MaterialTheme.colorScheme.surface,
      shape = MaterialTheme.shapes.medium,
      title = { Text("Chcete si vyzkoušet, co Iris umí?", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.semantics { heading() }) },
      text = {
        Text(
            "Pět krátkých lekcí, každá do půl minuty. Iris vám je přečte nahlas. Při cvičení se nic nezaplatí.",
            style = MaterialTheme.typography.bodyLarge,
        )
      },
      confirmButton = {
        IrisPrimary("Ano, vyzkoušet", {
          dismiss()
          TutorialNav.open = true
        }, Modifier, compact = true)
      },
      dismissButton = { IrisSecondary("Teď ne", dismiss, Modifier, compact = true) },
  )
}
