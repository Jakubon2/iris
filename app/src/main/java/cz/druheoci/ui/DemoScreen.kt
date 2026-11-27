package cz.druheoci.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import cz.druheoci.core.CaptionLine
import cz.druheoci.core.Czech
import cz.druheoci.core.FlowState
import cz.druheoci.core.GlassesState
import cz.druheoci.core.Iban
import cz.druheoci.core.PaymentRequest
import cz.druheoci.core.PaymentSource
import cz.druheoci.core.RiskAssessment
import cz.druheoci.core.RiskLevel
import cz.druheoci.core.ScamReason
import cz.druheoci.core.Speaker
import cz.druheoci.core.WarningKind
import cz.druheoci.core.VoiceIntent
import cz.druheoci.flow.CameraMode
import cz.druheoci.flow.MainViewModel
import cz.druheoci.ui.theme.DemoAccent
import cz.druheoci.ui.theme.DemoBackground
import cz.druheoci.ui.theme.Geist
import cz.druheoci.ui.theme.Iris
import cz.druheoci.ui.theme.IrisTheme
import cz.druheoci.voice.ListenState
import kotlin.math.max
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flatMapLatest

/*
 * Projektor (Iris, docs/design/iris/03-projektor.html). Porota musí vidět, co se stalo:
 * pruh výsledku nahoře (7 % výšky), vlevo logo / karta stavu, vpravo poslední dvě věty titulků
 * zarovnané dolů, dole ovládací lišta. Na výšku (záloha) jeden sloupec.
 * Vlastní composables (bez Components.kt / NewCards.kt), ať projektor nezávisí na vzhledu Domů.
 */

/** Data obrazovky projektoru – vše, co se kreslí, bez ViewModelu (kvůli snímkům). */
internal data class ProjectorUi(
    val state: FlowState,
    val captions: List<CaptionLine>,
    val userName: String = "Marie",
    val feminine: Boolean = true,
    val contactDative: String = "Lence",
    val listening: Boolean = false,
    val preparing: Boolean = false,
    val partial: String? = null,
    val running: Boolean = false,
    val glasses: GlassesState = GlassesState.READY,
    /** Název vzorového obrázku, když se nečte kamera (CameraMode.PHONE_SAMPLE); null = brýle / telefon. */
    val sampleTitle: String? = null,
)

internal class ProjectorActions(
    val startStop: () -> Unit = {},
    val concept: () -> Unit = {},
    val exitDemo: () -> Unit = {},
    val answer: (VoiceIntent) -> Unit = {},
    val logo: Modifier = Modifier,
)

@OptIn(ExperimentalCoroutinesApi::class)
@Composable
fun DemoScreen(vm: MainViewModel) {
  val profile by vm.profile.collectAsState()
  val settings by vm.settings.collectAsState()
  val running by vm.running.collectAsState()
  val stateFlow = remember(vm) { vm.flow.flatMapLatest { it.state } }
  val captionsFlow = remember(vm) { vm.flow.flatMapLatest { it.captions } }
  val state by stateFlow.collectAsState(initial = FlowState.Idle)
  val captions by captionsFlow.collectAsState(initial = emptyList())
  val listen by vm.listenState.collectAsState()
  val partial by vm.partialText.collectAsState()
  val glasses by vm.glasses.state.collectAsState()

  val ui =
      ProjectorUi(
          state = state,
          captions = captions,
          userName = profile.userName,
          feminine = profile.feminine,
          contactDative = profile.contactDative,
          listening = listen == ListenState.LISTENING,
          preparing = listen == ListenState.PREPARING,
          partial = partial,
          running = running,
          glasses = glasses,
          sampleTitle = if (settings.camera == CameraMode.PHONE_SAMPLE) settings.scenario.title else null,
      )
  val actions =
      ProjectorActions(
          startStop = { if (vm.running.value) vm.stop() else Bridge.tap(vm) },
          concept = { cz.druheoci.ui.concept.ConceptNav.open = true },
          exitDemo = { vm.update { it.copy(demoMode = false) } },
          answer = vm::answer,
          logo = Modifier.demoDoubleTapStart(vm),
      )
  ProjectorScreen(ui, actions) { HiddenDemoCorners(vm) }
}

// ---------- barvy projektoru (03-projektor.html) ----------

private object P {
  val Bg = DemoBackground // #0F1113
  val Lime = DemoAccent // #C6FF1A
  val Ink = Iris.Ink
  val Red = Color(0xFFC8241A)
  val DeepRed = Color(0xFF8E1A12)
  val Amber = Color(0xFFE8862A)
  val AmberGlow = Color(0xFFFFA64D)
  val Muted = Color(0xFFA9AFB8)
  val CtlText = Color(0xFFCFD8DC)
  val Warn = Color(0xFFFFB4AA)
  val TagRedText = Color(0xFFFFB4AA)
  val TagRedBg = Color(0x2EFF5A4D)
  val TagAmberText = Color(0xFFFFC48A)
  val TagAmberBg = Color(0x2EFFA64D)
  val SampleAmber = Color(0xFFFFB067)
}

private enum class Glow(val color: Color, val a0: Float, val a1: Float) {
  LIME(P.Lime, 0.32f, 0.08f),
  RED(P.Red, 0.45f, 0.12f),
  AMBER(P.AmberGlow, 0.40f, 0.10f),
}

private data class Banner(val text: String, val bg: Color, val fg: Color, val icon: ImageVector)

/**
 * Kruhy z pravého horního rohu (krok 18, bílá 5 %) a záře barvy stavu přes celé plátno.
 * S [anim] se hýbou podle stavu jako karta Iris (spec §6); hodnoty se čtou až při kreslení.
 */
private fun Modifier.projectorRings(glow: Glow, anim: RingAnim? = null): Modifier =
    drawBehind {
      drawRect(P.Bg)
      drawIrisRings(
          center = Offset(size.width, 0f),
          step = 18.dp.toPx(),
          line = Color.White.copy(alpha = 0.05f),
          glow = glow.color,
          glowAlpha = glow.a0,
          glowRadius = null,
          anim = anim,
          glowMid = glow.a1,
      )
    }

/** Rozměry odvozené z plátna. Na šířku z mockupu v cqw (1 u = 1 % šířky), na výšku z úzkého pásu. */
private class Dims(val wide: Boolean, w: Dp, h: Dp) {
  private val u = if (wide) w / 100 else w / 31.6f // na výšku: 1 cqw mockupu ≈ šířka / 31,6
  val padH = if (wide) u * 3.5f else u * 1.6f
  val padV = if (wide) u * 3f else u * 1.6f
  val gap = if (wide) u * 2f else u * 1.2f
  val colGap = u * 4f
  val logo = if (wide) u * 3.8f else u * 3f
  val logoText = if (wide) u * 4.4f else u * 3.4f
  val stat = if (wide) u * 1.6f else u * 1.3f
  val cardPadH = if (wide) u * 2.4f else u * 1.5f
  val cardPadV = if (wide) u * 2.2f else u * 1.4f
  val cardTitle = if (wide) u * 2.4f else u * 1.7f
  val amount = if (wide) u * 5.2f else u * 3.2f
  val body = if (wide) u * 1.8f else u * 1.15f
  val bigBody = if (wide) u * 3f else u * 2f // odpověď banky / text dopisu
  val tagH = if (wide) u * 3f else u * 2.2f
  val tag = if (wide) u * 1.45f else u * 1.05f

  /** Titulky: na šířku ≥ 4 % výšky (spec §10), na výšku 3 % (záloha podle mockupu). */
  val caption = if (wide) maxOf(u * 2.5f, h * 0.042f) else maxOf(u * 1.7f, h * 0.03f)
  val wait = if (wide) u * 3.4f else u * 2.2f
  val listen = if (wide) u * 1.9f else u * 1.4f

  /** Pruh výsledku: 7 % výšky, text se zmenší, aby se vešel na jeden řádek. */
  val barH = h * 0.07f
  val barText = if (wide) h * 0.05f else minOf(h * 0.045f, u * 2.2f)
  val barPadH = if (wide) u * 3.5f else u * 1.6f
  val ctlText = if (wide) maxOf(u * 1.35f, 14.dp) else 14.dp
  val sample = if (wide) u * 1.55f else 12.dp
}

@Composable
private fun Dp.asSp(): TextUnit = with(LocalDensity.current) { this@asSp.toSp() }

private fun base(size: TextUnit, color: Color, weight: FontWeight = FontWeight.Normal, lh: Float = 1.3f, ls: Float = 0f) =
    TextStyle(
        fontFamily = Geist,
        fontSize = size,
        fontWeight = weight,
        color = color,
        lineHeight = (size.value * lh).sp,
        letterSpacing = ls.em,
        lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
    )

@Composable
internal fun ProjectorScreen(ui: ProjectorUi, actions: ProjectorActions, overlay: @Composable BoxScope.() -> Unit = {}) {
  val state = ui.state
  val nameMismatch = remember(ui.captions) { isNameMismatch(ui.captions) }
  val banner = banner(state)
  val glow =
      when {
        banner != null && banner.bg != P.Lime -> Glow.RED
        state is FlowState.Failed -> Glow.AMBER
        else -> Glow.LIME
      }
  IrisTheme(largeText = true, dark = true) {
    // Jeden zdroj kruhů po celou dobu toku: dívám se → kontroluji → clona → poslech → otisk → vlna.
    val rings = rememberRingAnim(ringMotionOf(state, ui.listening))
    Box(Modifier.fillMaxSize().projectorRings(glow, rings)) {
      BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding()) {
        val wide = maxWidth > 720.dp && maxWidth > maxHeight
        val d = Dims(wide, maxWidth, maxHeight)
        Column(Modifier.fillMaxSize()) {
          ui.sampleTitle?.let { SampleStripe(it, d) }
          banner?.let { ResultBar(it, d) }
          Box(Modifier.fillMaxWidth().weight(1f).clipToBounds()) {
            if (wide) {
              Row(
                  Modifier.fillMaxSize().padding(horizontal = d.padH, vertical = d.padV),
                  horizontalArrangement = Arrangement.spacedBy(d.colGap),
              ) {
                Column(
                    Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(d.gap),
                ) {
                  LeftColumn(ui, actions, d, banner != null, nameMismatch)
                }
                // Titulky zarovnané dolů a odscrollované na konec – nejnovější věta je vždy vidět.
                val capScroll = rememberScrollState()
                LaunchedEffect(ui.captions.size, ui.captions.lastOrNull()?.text) { capScroll.scrollTo(capScroll.maxValue) }
                LaunchedEffect(capScroll.maxValue) { capScroll.scrollTo(capScroll.maxValue) }
                Column(
                    Modifier.weight(1f).fillMaxHeight().verticalScroll(capScroll),
                    verticalArrangement = Arrangement.spacedBy(d.gap * 0.8f, Alignment.Bottom),
                ) {
                  CaptionsBlock(ui, d)
                }
              }
            } else {
              val scroll = rememberScrollState()
              LaunchedEffect(ui.captions.size, ui.captions.lastOrNull()?.text, state) { scroll.scrollTo(scroll.maxValue) }
              LaunchedEffect(scroll.maxValue) { scroll.scrollTo(scroll.maxValue) }
              Column(
                  Modifier.fillMaxSize().verticalScroll(scroll).padding(horizontal = d.padH, vertical = d.padV),
                  verticalArrangement = Arrangement.spacedBy(d.gap),
              ) {
                LeftColumn(ui, actions, d, banner != null, nameMismatch)
                // Na projektoru (na šířku) bez tlačítek – odpovídá se hlasem, záloha je skrytý ovladač.
                if (state is FlowState.Asking) ProjectorAnswerButtons(actions.answer)
                CaptionsBlock(ui, d)
              }
            }
          }
          ControlBar(ui.running, actions, d)
        }
      }
      overlay()
    }
  }
}

private fun banner(state: FlowState): Banner? =
    when (state) {
      is FlowState.Done -> Banner("PLATBA ODESLÁNA", P.Lime, P.Ink, Icons.Filled.CheckCircle)
      // Warned = REPORTED i NAME_MISMATCH (v demu se chová jako zastavená platba → červená, spec §13).
      is FlowState.Warned -> Banner("PLATBA ZASTAVENA", P.Red, Color.White, HandIcon)
      // Volání po varování: banner podle toho, co se varovalo (audit #33 – u SMS a hovoru žádná platba nebyla).
      is FlowState.CallingContact ->
          when (state.after) {
            WarningKind.PAYMENT -> Banner("PLATBA ZASTAVENA", P.Red, Color.White, HandIcon)
            WarningKind.SCAM_TEXT -> Banner("PODVODNÁ ZPRÁVA", P.Red, Color.White, SmsFailedIcon)
            WarningKind.SCAM_CALL -> Banner("PODVODNÝ HOVOR", P.Red, Color.White, HandIcon)
          }
      is FlowState.Reported -> Banner("PODVOD NAHLÁŠEN", P.DeepRed, Color.White, FlagIcon)
      is FlowState.ScamText -> Banner("PODVODNÁ ZPRÁVA", P.Red, Color.White, SmsFailedIcon)
      is FlowState.ScamCall -> Banner("PODVODNÝ HOVOR", P.Red, Color.White, HandIcon)
      else -> null
    }

/** Warned nenese RiskLevel – jméno nesedí poznáme z varovné věty (Phrases.nameMismatchWarning). */
private fun isNameMismatch(captions: List<CaptionLine>): Boolean {
  val t = captions.lastOrNull { it.warning && it.speaker == Speaker.APP }?.text?.lowercase() ?: return false
  return "někomu jinému" in t || "jméno" in t
}

@Composable
private fun ResultBar(b: Banner, d: Dims) {
  val size = d.barText.asSp()
  Row(
      Modifier.fillMaxWidth()
          .heightIn(min = d.barH)
          .background(b.bg)
          .padding(horizontal = d.barPadH, vertical = 4.dp)
          .semantics(mergeDescendants = true) {
            liveRegion = LiveRegionMode.Assertive
            heading()
          },
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(d.barText * 0.35f),
  ) {
    Icon(b.icon, contentDescription = null, tint = b.fg, modifier = Modifier.size(d.barText * 1.05f))
    // Jeden řádek, nikdy useknutý: písmo se zmenší, aby se nápis vešel (portrét).
    BasicText(
        b.text,
        modifier = Modifier.weight(1f),
        style = base(size, b.fg, FontWeight.Medium, lh = 1.05f, ls = 0.01f),
        maxLines = 1,
        softWrap = false,
        autoSize = TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = size, stepSize = 0.5.sp),
    )
  }
}

/** Ukázkový režim (vzorový obrázek místo kamery): tenký šrafovaný jantarový pás úplně nahoře. */
@Composable
private fun SampleStripe(title: String, d: Dims) {
  val h = max(d.sample.value * 2.45f, 28f).dp
  Box(
      Modifier.fillMaxWidth().height(h).drawBehind {
        drawRect(P.Ink)
        val stripe = h.toPx() * 0.24f
        clipRect {
          var x = -size.height
          while (x < size.width + size.height) {
            drawLine(P.SampleAmber, Offset(x, size.height), Offset(x + size.height, 0f), strokeWidth = stripe)
            x += stripe * 2.8f
          }
        }
      },
      contentAlignment = Alignment.Center,
  ) {
    Box(Modifier.fillMaxHeight().background(P.SampleAmber).padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
      Text(
          buildAnnotatedString {
            withStyle(SpanStyle(fontWeight = FontWeight.Medium)) { append("UKÁZKOVÝ REŽIM") }
            append(" · Nečtu kameru – obrázek „$title“")
          },
          style = base(d.sample.asSp(), P.Ink, lh = 1.2f),
          maxLines = 1,
          overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
private fun LeftColumn(ui: ProjectorUi, actions: ProjectorActions, d: Dims, hasBanner: Boolean, nameMismatch: Boolean) {
  val state = ui.state
  // Když je nahoře pruh, logo a nadpis karty se schovají – jen by ho opakovaly.
  if (!hasBanner) {
    Row(
        actions.logo,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(d.logo * 0.3f),
    ) {
      IrisMark(d.logo, inverse = true)
      Text("iris", style = base(d.logoText.asSp(), Color.White, FontWeight.Medium, lh = 1f, ls = -0.035f))
    }
    if (state is FlowState.Idle) GlassesStatus(ui, d)
  }
  StepRail(state, d)
  if (ui.listening || ui.preparing) ListenPill(ui, d)
  val model = projectorCard(state, ui, nameMismatch)
  if (model != null) ProjectorCard(model, d, showTitle = !hasBanner)
}

/**
 * Časová osa interakce: porota bez zvuku vidí, kde Iris je (ťuknutí → fotka → ověření → otázka → otisk → odesláno).
 * U varování končí červeným „Neplatit“. Jen pro platební stavy; jinde nic.
 */
@Composable
private fun StepRail(state: FlowState, d: Dims) {
  // Volání po SMS / hovoru nemá platební osu (žádná fotka platby, žádné ověření účtu).
  if (state is FlowState.CallingContact && state.after != WarningKind.PAYMENT) return
  val warn = state is FlowState.Warned || state is FlowState.CallingContact || state is FlowState.Reported
  val steps = if (warn) listOf("Ťuknutí", "Fotka", "Ověření", "Neplatit") else listOf("Ťuknutí", "Fotka", "Ověření", "Otázka", "Otisk", "Odesláno")
  val current =
      when (state) {
        is FlowState.Listening, is FlowState.Capturing -> 1
        is FlowState.Assessed -> 2
        is FlowState.Asking -> 3
        is FlowState.AwaitingBiometric, is FlowState.Paying, is FlowState.AwaitingBankSignature -> 4
        is FlowState.Done -> 6
        else -> if (warn) 3 else return
      }
  val size = d.stat.asSp()
  FlowRow(
      horizontalArrangement = Arrangement.spacedBy(d.stat * 0.5f),
      verticalArrangement = Arrangement.spacedBy(d.stat * 0.4f),
      itemVerticalAlignment = Alignment.CenterVertically,
  ) {
    steps.forEachIndexed { i, label ->
      val color =
          when {
            warn && i == steps.lastIndex -> P.Red
            i < current || (state is FlowState.Done) -> P.Lime
            i == current -> Color.White
            else -> P.Muted.copy(alpha = 0.55f)
          }
      if (i > 0) Text("→", style = base(size, P.Muted.copy(alpha = 0.6f)))
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(d.stat * 0.35f)) {
        Box(Modifier.size(d.stat * 0.55f).background(color, CircleShape))
        Text(label, style = base(size, color, if (i == current || (warn && i == steps.lastIndex)) FontWeight.Medium else FontWeight.Normal, lh = 1.2f))
      }
    }
  }
}

@Composable
private fun GlassesStatus(ui: ProjectorUi, d: Dims) {
  val (dot, text) =
      when {
        ui.sampleTitle != null -> P.SampleAmber to "Vzorový obrázek místo brýlí"
        ui.glasses == GlassesState.READY -> P.Lime to "Brýle připojené · Ray-Ban Meta"
        ui.glasses == GlassesState.CONNECTING || ui.glasses == GlassesState.REGISTERING -> P.SampleAmber to "Připojuji brýle…"
        else -> P.SampleAmber to "Brýle: čekám na připojení"
      }
  Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(d.stat * 0.55f)) {
    Box(Modifier.size(d.stat * 0.5f).background(dot, CircleShape))
    Text(text, style = base(d.stat.asSp(), P.Muted))
  }
}

@Composable
private fun ListenPill(ui: ProjectorUi, d: Dims) {
  val h = d.listen * 2.3f
  Row(
      Modifier.heightIn(min = h)
          .background(P.Lime.copy(alpha = 0.12f), RoundedCornerShape(d.listen * 0.37f))
          .padding(horizontal = d.listen * 0.85f, vertical = d.listen * 0.3f)
          .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(d.listen * 0.6f),
  ) {
    // Statická vlnka (žádná nekonečná animace – snímky i pódium stabilní).
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(d.listen * 0.17f)) {
      val alpha = if (ui.listening) 1f else 0.4f
      for (f in floatArrayOf(0.32f, 0.71f, 1f, 0.54f, 0.86f, 0.39f, 0.25f)) {
        Box(Modifier.width(d.listen * 0.17f).height(d.listen * 1.47f * f).background(P.Lime.copy(alpha = alpha), RoundedCornerShape(2.dp)))
      }
    }
    val label = if (ui.listening) "Mluvte teď" else "Chvilku, zapínám mikrofon…"
    Text(
        buildAnnotatedString {
          withStyle(SpanStyle(color = P.Lime, fontWeight = FontWeight.Medium)) { append(label) }
          ui.partial?.takeIf { ui.listening && it.isNotBlank() }?.let { append("  „$it“") }
        },
        style = base(d.listen.asSp(), Color.White, lh = 1.2f),
        maxLines = 2,
    )
  }
}

// ---------- karta stavu ----------

private enum class TagTone { OK, RED, AMBER, N }

private data class Tag(val text: String, val tone: TagTone)

private data class ProjCard(
    val title: String? = null,
    val request: PaymentRequest? = null,
    val payeeNote: String? = null,
    val lines: List<String> = emptyList(),
    val tags: List<Tag> = emptyList(),
    /** Velký text (odpověď banky, dopis) místo částky. */
    val big: String? = null,
    val label: String? = null,
    val sms: String? = null,
    val smsDomain: String? = null,
)

private fun projectorCard(state: FlowState, ui: ProjectorUi, nameMismatch: Boolean): ProjCard? {
  val platila = if (ui.feminine) "platila" else "platil"
  val title = { cardModel(state, ui.contactDative, ui.feminine).title }
  return when (state) {
    FlowState.Idle -> null
    FlowState.Listening -> ProjCard(title())
    FlowState.Capturing -> ProjCard(title(), lines = listOf("Držte papír v klidu, asi na délku dlaně."))
    is FlowState.Assessed -> ProjCard(title(), state.request, tags = riskTags(state.risk, state.request, platila))
    is FlowState.Asking -> ProjCard(title(), state.request, tags = riskTags(state.risk, state.request, platila))
    is FlowState.AwaitingBiometric -> ProjCard(title(), state.request)
    is FlowState.Paying -> ProjCard(title(), state.request)
    is FlowState.AwaitingBankSignature -> ProjCard(title(), state.request)
    is FlowState.Done -> ProjCard(title(), state.request, tags = listOf(Tag("Doklad ${state.transactionId}", TagTone.N)))
    is FlowState.Warned ->
        if (nameMismatch)
            ProjCard(
                title(),
                state.request,
                payeeNote = "(jméno z QR kódu)",
                lines = listOf("Nic se nezaplatilo."),
                tags = listOf(Tag("Jméno nesedí s údaji banky", TagTone.RED)),
            )
        else
            ProjCard(
                title(),
                state.request,
                lines = listOf("Nic se nezaplatilo."),
                tags = listOf(Tag("Nahlášený účet", TagTone.RED), Tag("Nikdy jste ne$platila", TagTone.N)),
            )
    is FlowState.CallingContact ->
        ProjCard(title(), lines = listOf(if (state.after == WarningKind.PAYMENT) "Nic se nezaplatilo." else "Volám ${state.name}."))
    is FlowState.Reported ->
        ProjCard(title(), state.request, tags = listOf(Tag("Nahlášeno bance", TagTone.N), Tag("Nic se nezaplatilo", TagTone.N)))
    is FlowState.BankAnswer -> ProjCard(big = state.text, lines = listOf("Zdroj: ${state.sourceLabel}"))
    is FlowState.Spoken -> ProjCard(state.title, big = state.text)
    is FlowState.ScamText ->
        ProjCard(
            label = "Zpráva",
            sms = state.summary,
            smsDomain = state.verdict.domain,
            tags =
                state.verdict.reasons.distinct().map { Tag(reasonLabel(it), TagTone.RED) } +
                    listOfNotNull(
                        state.verdict.domain
                            ?.takeIf { !state.summary.contains(it, ignoreCase = true) }
                            ?.let { Tag("Odkaz: $it", TagTone.N) }),
        )
    is FlowState.ScamCall -> ProjCard(big = state.text, tags = listOf(Tag("Zavěste", TagTone.RED), Tag("Nic se nezaplatilo", TagTone.N)))
    FlowState.Cancelled -> ProjCard(title(), lines = listOf("Nic se nezaplatilo."))
    is FlowState.Failed -> ProjCard(state.message)
  }
}

private fun reasonLabel(r: ScamReason): String =
    when (r) {
      ScamReason.LOOKALIKE_DOMAIN -> "Napodobuje banku"
      ScamReason.SHORT_LINK -> "Zkrácený odkaz"
      ScamReason.UNKNOWN_LINK -> "Neznámý odkaz"
      ScamReason.URGENCY -> "Tlačí na čas"
      ScamReason.ASKS_LOGIN -> "Chce přihlášení"
      ScamReason.SAFE_ACCOUNT -> "„Bezpečný účet“"
      ScamReason.ML_SCORE -> "Podezřelý text"
    }

private fun dm(date: java.time.LocalDate) = "${date.dayOfMonth}. ${date.monthValue}."

private fun riskTags(risk: RiskAssessment, req: PaymentRequest, platila: String): List<Tag> {
  val tags = mutableListOf<Tag>()
  when (risk.level) {
    RiskLevel.KNOWN -> {
      tags += Tag(if (risk.paidMonthly) "Platíte každý měsíc" else "Známý příjemce", TagTone.OK)
      risk.lastPaid?.let { tags += Tag("Naposledy ${dm(it.date)}", TagTone.N) }
    }
    RiskLevel.NEW_RECIPIENT ->
        tags += risk.verified?.let { Tag("Ověřený transparentní účet: ${it.name}", TagTone.OK) } ?: Tag("Nový příjemce", TagTone.AMBER)
    RiskLevel.UNUSUAL_AMOUNT -> {
      tags += Tag("Neobvyklá částka", TagTone.AMBER)
      risk.typicalAmountMinor?.let { tags += Tag("Obvykle ${Czech.amountForDisplay(it)}", TagTone.N) }
    }
    RiskLevel.DUPLICATE -> tags += Tag("Už zaplaceno" + (risk.duplicateOf?.let { " ${dm(it.date)}" } ?: ""), TagTone.AMBER)
    RiskLevel.NAME_MISMATCH -> tags += Tag("Jméno nesedí s údaji banky", TagTone.RED)
    RiskLevel.REPORTED -> {
      tags += Tag("Nahlášený účet", TagTone.RED)
      tags += Tag("Nikdy jste ne$platila", TagTone.N)
    }
  }
  if (req.source == PaymentSource.INVOICE_TEXT) tags += Tag("Přečteno z textu faktury", TagTone.AMBER)
  return tags
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProjectorCard(m: ProjCard, d: Dims, showTitle: Boolean) {
  val shape = RoundedCornerShape(d.cardPadV * 0.45f)
  Column(
      Modifier.fillMaxWidth()
          .background(Color.White.copy(alpha = 0.05f), shape)
          .border(1.dp, Color.White.copy(alpha = 0.10f), shape)
          .padding(horizontal = d.cardPadH, vertical = d.cardPadV)
          .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
  ) {
    val bodyStyle = base(d.body.asSp(), P.Muted, lh = 1.35f)
    if (showTitle && m.title != null) {
      Text(m.title, style = base(d.cardTitle.asSp(), Color.White, FontWeight.Medium, lh = 1.2f, ls = -0.01f))
      Spacer(Modifier.height(d.body * 0.55f))
    }
    m.label?.let {
      Text(it, style = base(d.body.asSp() * 0.85f, P.Muted))
      Spacer(Modifier.height(d.body * 0.45f))
    }
    m.request?.let { req ->
      Text(
          Czech.amountForDisplay(req.amountMinor ?: 0, req.currency).replace(",00", ""), // projektor: 1 249 Kč
          style = base(d.amount.asSp(), Color.White, FontWeight.Medium, lh = 1.05f, ls = -0.035f),
          maxLines = 1,
      )
      Spacer(Modifier.height(d.body * 0.55f))
      Text(
          buildAnnotatedString {
            withStyle(SpanStyle(color = Color.White, fontWeight = FontWeight.Medium)) { append(req.recipientName ?: "Příjemce neuveden") }
            m.payeeNote?.let { append(" $it") }
            append(" · účet … ${Iban.last4(req.iban)}")
          },
          style = bodyStyle,
      )
    }
    m.big?.let { Text(it, style = base(d.bigBody.asSp(), Color.White, FontWeight.Medium, lh = 1.25f, ls = -0.015f)) }
    m.sms?.let { sms ->
      Text(highlightDomain("„$sms“", m.smsDomain), style = base(d.body.asSp() * 1.08f, Color.White, lh = 1.4f))
    }
    for (l in m.lines) {
      Spacer(Modifier.height(d.body * 0.55f))
      Text(l, style = bodyStyle)
    }
    if (m.tags.isNotEmpty()) {
      Spacer(Modifier.height(d.body * 0.9f))
      FlowRow(horizontalArrangement = Arrangement.spacedBy(d.tag * 0.55f), verticalArrangement = Arrangement.spacedBy(d.tag * 0.55f)) {
        m.tags.forEach { ProjectorTag(it, d) }
      }
    }
  }
}

private fun highlightDomain(text: String, domain: String?) =
    buildAnnotatedString {
      val dom = domain?.takeIf { it.isNotBlank() }
      val i = dom?.let { text.indexOf(it, ignoreCase = true) } ?: -1
      if (dom == null || i < 0) {
        append(text)
        return@buildAnnotatedString
      }
      append(text.substring(0, i))
      withStyle(SpanStyle(color = P.TagRedText, background = P.TagRedBg)) { append(text.substring(i, i + dom.length)) }
      append(text.substring(i + dom.length))
    }

@Composable
private fun ProjectorTag(t: Tag, d: Dims) {
  val (bg, fg) =
      when (t.tone) {
        TagTone.OK -> P.Lime to P.Ink
        TagTone.RED -> P.TagRedBg to P.TagRedText
        TagTone.AMBER -> P.TagAmberBg to P.TagAmberText
        TagTone.N -> Color.White.copy(alpha = 0.09f) to Color.White
      }
  Row(
      Modifier.heightIn(min = d.tagH)
          .background(bg, RoundedCornerShape(d.tagH * 0.18f))
          .padding(horizontal = d.tag * 0.75f, vertical = d.tag * 0.2f),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(d.tag * 0.4f),
  ) {
    when (t.tone) {
      TagTone.OK -> Icon(Icons.Filled.CheckCircle, null, tint = fg, modifier = Modifier.size(d.tag * 1.2f))
      TagTone.RED, TagTone.AMBER -> Icon(Icons.Filled.Warning, null, tint = fg, modifier = Modifier.size(d.tag * 1.2f))
      TagTone.N -> Unit
    }
    Text(t.text, style = base(d.tag.asSp(), fg, FontWeight.Medium, lh = 1.2f))
  }
}

// ---------- titulky ----------

/** Poslední dvě věty; „Iris:“ limetkově, věta bíle, uživatel šedě, varování světle červeně. */
@Composable
private fun CaptionsBlock(ui: ProjectorUi, d: Dims) {
  if (ui.captions.isEmpty()) {
    if (ui.state is FlowState.Idle) Text("Ťukněte na brýle…", style = base(d.wait.asSp(), P.Muted, lh = 1.2f, ls = -0.02f))
    return
  }
  val style = base(d.caption.asSp(), Color.White, lh = 1.3f, ls = -0.01f)
  for (line in ui.captions.takeLast(2)) {
    val user = line.speaker == Speaker.USER
    val who = if (user) ui.userName.ifBlank { "Vy" } else "Iris"
    val color =
        when {
          user -> P.Muted
          line.warning -> P.Warn
          else -> Color.White
        }
    Text(
        buildAnnotatedString {
          withStyle(SpanStyle(color = if (user) P.Muted else P.Lime, fontWeight = FontWeight.Medium)) { append("$who:") }
          append(" ")
          withStyle(SpanStyle(color = color)) { append(line.text) }
        },
        style = style,
    )
  }
}

// ---------- ovládání ----------

@Composable
private fun ProjectorAnswerButtons(onAnswer: (VoiceIntent) -> Unit) {
  Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
    androidx.compose.material3.Button(
        onClick = { onAnswer(VoiceIntent.YES) },
        modifier = Modifier.weight(1f).defaultMinSize(minHeight = 56.dp),
        shape = RoundedCornerShape(8.dp),
        colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = P.Lime, contentColor = P.Ink),
    ) {
      Text("Ano", style = base(18.sp, P.Ink, FontWeight.Medium, lh = 1.2f))
    }
    androidx.compose.material3.OutlinedButton(
        onClick = { onAnswer(VoiceIntent.NO) },
        modifier = Modifier.weight(1f).defaultMinSize(minHeight = 56.dp),
        shape = RoundedCornerShape(8.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(alpha = 0.4f)),
    ) {
      Text("Ne", style = base(18.sp, Color.White, FontWeight.Medium, lh = 1.2f))
    }
  }
}

@Composable
private fun ControlBar(running: Boolean, actions: ProjectorActions, d: Dims) {
  val text = d.ctlText.asSp()
  Row(
      Modifier.fillMaxWidth().background(Color.Black.copy(alpha = 0.28f)).padding(horizontal = 16.dp, vertical = 6.dp),
      horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
      verticalAlignment = Alignment.CenterVertically,
  ) {
    // Koncept v bance je jen v Nastavení (Iris je samostatná aplikace); konec dema jen nenápadný křížek.
    TextButton(
        onClick = actions.exitDemo,
        modifier = Modifier.defaultMinSize(minHeight = 48.dp).semantics { contentDescription = "Ukončit demo" },
    ) {
      Text("×", style = base(text, P.CtlText.copy(alpha = 0.35f), lh = 1.2f), maxLines = 1)
    }
    androidx.compose.material3.Button(
        onClick = actions.startStop,
        modifier = Modifier.defaultMinSize(minHeight = 48.dp),
        shape = RoundedCornerShape(8.dp),
        colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = P.Lime, contentColor = P.Ink),
    ) {
      Text(if (running) "Zastavit" else "Spustit", style = base(text, P.Ink, FontWeight.Medium, lh = 1.2f), maxLines = 1)
    }
  }
}

// ---------- ikony (material-icons-core je nemá; cesty z Material Icons, 24×24) ----------

private fun icon(name: String, path: String): ImageVector =
    ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).addPath(addPathNodes(path), fill = SolidColor(Color.Black)).build()

/** front_hand / pan_tool – zastavená platba. */
private val HandIcon: ImageVector by lazy {
  icon(
      "Hand",
      "M23,5.5V20c0,2.2-1.8,4-4,4h-7.3c-1.08,0-2.1-0.43-2.85-1.19L1,14.83c0,0,1.26-1.23,1.3-1.25c0.22-0.19,0.49-0.29,0.79-0.29" +
          "c0.22,0,0.42,0.06,0.6,0.16C3.73,13.46,8,15.91,8,15.91V4c0-0.83,0.67-1.5,1.5-1.5S11,3.17,11,4v7h1V1.5C12,0.67,12.67,0,13.5,0" +
          "S15,0.67,15,1.5V11h1V2.5C16,1.67,16.67,1,17.5,1S19,1.67,19,2.5V11h1V5.5C20,4.67,20.67,4,21.5,4S23,4.67,23,5.5z")
}

/** flag – podvod nahlášen. */
private val FlagIcon: ImageVector by lazy { icon("Flag", "M14.4,6L14,4H5v17h2v-7h5.6l0.4,2h7V6z") }

/** sms_failed – podvodná zpráva. */
private val SmsFailedIcon: ImageVector by lazy {
  icon(
      "SmsFailed",
      "M20,2H4c-1.1,0-1.99,0.9-1.99,2L2,22l4-4h14c1.1,0,2-0.9,2-2V4c0-1.1-0.9-2-2-2zM13,14h-2v-2h2v2zM13,10h-2V6h2v4z")
}
