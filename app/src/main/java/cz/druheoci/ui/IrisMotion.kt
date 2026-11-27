package cz.druheoci.ui

import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.withInfiniteAnimationFrameNanos
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.using
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import cz.druheoci.core.FlowState
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/*
 * Pohyb kruhů Iris (spec §6): „Klid dýchá, práce plyne.“
 * Kruhy na tmavých plochách (karta Iris, hero rozhodnutí, projektor) ukazují, co Iris právě dělá.
 * Matematika je port funkcí P(), Smooth a drawRings ze schváleného náhledu pohybu (spec §6.1).
 */

/**
 * Pohyb kruhů. [settle] = za kolik sekund je jednorázový pohyb hotový (smyčky běží, dokud trvá stav).
 *
 * | Pohyb | Co dělá | Časování |
 * |---|---|---|
 * | STILL | nic (beze změny) | – |
 * | IDLE | kruhy stojí, záře pomalu dýchá (0,72 → 1, poloměr 0,88 → 1) | 4,8 s |
 * | LOOK | kruhy plynou dovnitř a zjasní (×1,7), záře se stáhne na 0,68, limetkový zaostřovací kruh 0,8 → 0,14 | 1,4 s/krok, náběh 0,4 s |
 * | CHECK | kruhy stojí (×1,4), záře 0,85, dva limetkové signály od zdroje ven (0,06 → 0,86, posun 0,5) | 1,2 s |
 * | LISTEN | kruhy pomalu plynou ven, záře dýchá ±15 % | 2,4 s/krok |
 * | WORK | pomalé plynutí ven | 3 s/krok |
 * | OPEN | clona se otevře: rozestup 0,55 → 1 (easeOutCubic), záře 0 → 1, znak 0,85 → 1 | 700 ms |
 * | DONE | OPEN + jedna vlna od znaku ven | vlna 900 ms od 150 ms |
 * | CLOSE | clona cvakne: rozestup 1 + 0,6·e^(−8t)·cos(13,9t), znak 1 − 0,3·totéž, záře 0 → 1 | záře 150 ms, ~600 ms |
 */
enum class RingMotion(internal val settle: Float) {
  STILL(0.5f),
  IDLE(Float.POSITIVE_INFINITY),
  LOOK(Float.POSITIVE_INFINITY),
  CHECK(Float.POSITIVE_INFINITY),
  LISTEN(Float.POSITIVE_INFINITY),
  WORK(Float.POSITIVE_INFINITY),
  // Doby jako v náhledu: ASK = OPEN 0,8 s → LISTEN, WARN = CLOSE 0,6 s → LISTEN.
  OPEN(0.8f),
  DONE(1.05f),
  CLOSE(0.6f);

  /** Jednorázová clona; smyčka, která po ní přijde (OPEN → LISTEN), počká, až doběhne. */
  internal val entry: Boolean
    get() = this == OPEN || this == DONE || this == CLOSE
}

/**
 * Pohyb kruhů podle stavu toku a mikrofonu.
 *
 * | Stav toku | mikrofon neposlouchá | mikrofon poslouchá |
 * |---|---|---|
 * | Idle, BankAnswer, Spoken, Cancelled, Failed | IDLE | LISTEN |
 * | Listening | LISTEN | LISTEN |
 * | Capturing („Dívám se“) | LOOK | LOOK (dívání má přednost) |
 * | Assessed („Kontroluji příjemce“) | CHECK | CHECK |
 * | Asking (limetka i jantar), ScamText bez podezření | OPEN | OPEN → LISTEN |
 * | AwaitingBiometric, Paying, AwaitingBankSignature | WORK | LISTEN |
 * | Done („Zaplaceno“) | DONE | DONE → LISTEN |
 * | Warned, Reported, ScamText podezřelý (červená) | CLOSE | CLOSE → LISTEN |
 * | CallingContact | STILL | LISTEN |
 *
 * „A → LISTEN“: clona nejdřív doběhne, pak kruhy navážou plynutím (viz [RingAnim]).
 */
fun ringMotionOf(state: FlowState, listening: Boolean): RingMotion =
    when {
      state is FlowState.Capturing -> RingMotion.LOOK
      state is FlowState.Assessed -> RingMotion.CHECK
      listening || state is FlowState.Listening -> RingMotion.LISTEN
      state is FlowState.Asking -> RingMotion.OPEN
      state is FlowState.AwaitingBiometric || state is FlowState.Paying || state is FlowState.AwaitingBankSignature -> RingMotion.WORK
      state is FlowState.Done -> RingMotion.DONE
      state is FlowState.Warned || state is FlowState.Reported -> RingMotion.CLOSE
      state is FlowState.ScamText -> if (state.verdict.suspicious) RingMotion.CLOSE else RingMotion.OPEN
      state is FlowState.CallingContact -> RingMotion.STILL
      // Idle, BankAnswer, Spoken, Cancelled, Failed: Iris je připravená.
      else -> RingMotion.IDLE
    }

/**
 * Jeden snímek pohybu. Klidové hodnoty = statické kruhy (jako dřív).
 * [phase] posun kruhů o zlomek kroku, [spread] násobek kroku, [glow]/[glowR] násobek jasu a poloměru záře,
 * [lineK] násobek jasu linek, [emblem] měřítko znaku, [ripple] vlna 0..1 (−1 = žádná),
 * [hl0f]/[hl0a] a [hl1f]/[hl1a] zvýrazněné kruhy (podíl nejvzdálenější vzdálenosti, alfa),
 * [dotScale]/[haloScale]/[haloAlpha] stavová tečka na kartě Iris.
 */
@Immutable
data class RingFrame(
    val phase: Float = 0f,
    val spread: Float = 1f,
    val glow: Float = 1f,
    val glowR: Float = 1f,
    val lineK: Float = 1f,
    val emblem: Float = 1f,
    val ripple: Float = -1f,
    val hl0f: Float = 0f,
    val hl0a: Float = 0f,
    val hl1f: Float = 0f,
    val hl1a: Float = 0f,
    val dotScale: Float = 1f,
    val haloScale: Float = 1f,
    val haloAlpha: Float = 1f,
) {
  companion object {
    val Rest = RingFrame()
  }
}

private val TAU = (2 * PI).toFloat()
private val PI_F = PI.toFloat()

private fun frac(x: Float) = x - floor(x)

private fun clamp01(x: Float) = x.coerceIn(0f, 1f)

private fun easeOut(x: Float): Float {
  val y = 1f - x
  return 1f - y * y * y
}

private fun easeInOut(x: Float): Float =
    if (x < 0.5f) 4f * x * x * x
    else {
      val y = -2f * x + 2f
      1f - y * y * y / 2f
    }

/** CSS `ease-out` (ping tečky v náhledu). */
private val CssEaseOut = CubicBezierEasing(0f, 0f, 0.58f, 1f)

/** Náběh textu na kartě (CSS `ease-out`, 240 ms). */
internal val SwapEasing = CssEaseOut

private fun opening(t: Float): RingFrame {
  val e = easeOut(clamp01(t / 0.7f))
  return RingFrame(spread = 0.55f + 0.45f * e, glow = e, emblem = 0.85f + 0.15f * e)
}

/** Port P(m, t) z náhledu: hodnoty pohybu [m] v čase [t] (s) od začátku pohybu. */
internal fun ringFrame(m: RingMotion, t: Float): RingFrame =
    when (m) {
      RingMotion.STILL -> RingFrame.Rest
      RingMotion.IDLE -> {
        val b = 0.5f - 0.5f * cos(TAU * t / 4.8f)
        // Tečka dýchá s září (CSS breath: 0,85 → 1,1, průhlednost 0,6 → 1, 2,4 s tam a zpět).
        RingFrame(glow = 0.72f + 0.28f * b, glowR = 0.88f + 0.12f * b, haloScale = 0.85f + 0.25f * b, haloAlpha = 0.6f + 0.4f * b)
      }
      RingMotion.LOOK -> {
        val inn = easeOut(clamp01(t / 0.4f))
        val u = frac(t / 1.4f)
        RingFrame(
            phase = 1f - u,
            lineK = 1f + 0.7f * inn,
            glowR = 1f - 0.32f * inn,
            glow = 1f + 0.15f * sin(TAU * u) * inn,
            hl0f = 0.8f - 0.66f * easeInOut(u),
            hl0a = 0.34f * sin(PI_F * u) * inn,
            // Tečka pulzuje v rytmu kroku (CSS pulse: 1 → 1,18, 0,7 s tam a zpět).
            dotScale = 1f + 0.18f * (0.5f - 0.5f * cos(TAU * t / 1.4f)),
        )
      }
      RingMotion.CHECK -> {
        val u0 = frac(t / 1.2f)
        val u1 = frac(t / 1.2f + 0.5f)
        // Tečka „pinguje“ se signálem (CSS ping: 0,6 → 1,6, průhlednost 1 → 0, 1,2 s).
        val ping = CssEaseOut.transform(u0)
        RingFrame(
            lineK = 1.4f,
            glowR = 0.85f,
            glow = 1f + 0.1f * sin(TAU * t / 1.2f),
            hl0f = 0.06f + 0.8f * easeOut(u0),
            hl0a = 0.28f * (1f - u0) * clamp01(u0 / 0.08f),
            hl1f = 0.06f + 0.8f * easeOut(u1),
            hl1a = 0.28f * (1f - u1) * clamp01(u1 / 0.08f),
            haloScale = 0.6f + ping,
            haloAlpha = 1f - ping,
        )
      }
      RingMotion.LISTEN -> RingFrame(phase = frac(t / 2.4f), glow = 1f + 0.15f * sin(TAU * t / 2.4f))
      RingMotion.WORK -> RingFrame(phase = frac(t / 3f))
      RingMotion.OPEN -> opening(t)
      RingMotion.DONE -> {
        val r = (t - 0.15f) / 0.9f
        opening(t).copy(ripple = if (r in 0f..1f) r else -1f)
      }
      RingMotion.CLOSE -> {
        val d = exp(-8f * t) * cos(13.9f * t)
        RingFrame(spread = 1f + 0.6f * d, glow = clamp01(t / 0.15f), emblem = 1f - 0.3f * d)
      }
    }

/** Čas, ve kterém jsou jednorázové pohyby přesně v klidu (konec smyčky). */
private const val SETTLED_T = 60f

private fun seconds(ns: Long): Float = ns / 1_000_000_000f

/**
 * Stav pohybu kruhů jedné plochy. [value] se čte až při kreslení (drawBehind, graphicsLayer),
 * takže animace jen překresluje, nerekomponuje.
 *
 * Plynulost mezi pohyby (port Smooth z náhledu): kruhy zůstanou na místě (posun fáze) a jas linek
 * i poloměr záře se dolévají s časovou konstantou ~110 ms. Nedokončená clona (OPEN/CLOSE/DONE)
 * doběhne, než naváže smyčka (OPEN → LISTEN jako ASK v náhledu).
 */
@Stable
class RingAnim internal constructor(first: RingMotion?) {
  // První snímek hned v hodnotách prvního pohybu (OPEN začíná zavřený), ať clona neblikne.
  var value: RingFrame by
      mutableStateOf(first?.let { ringFrame(it, 0f).copy(phase = 0f, lineK = 1f, glowR = 1f) } ?: RingFrame.Rest)
    private set

  private var key: RingMotion? = null
  private var keyStart = 0L
  private var lastFrame = -1L
  private var off = 0f
  private var lastPhase = 0f
  private var lineKs = 1f
  private var glowRs = 1f

  /** Omezený pohyb: vše v klidové poloze, žádná smyčka. */
  internal fun rest() {
    key = null
    lastFrame = -1L
    off = 0f
    lastPhase = 0f
    lineKs = 1f
    glowRs = 1f
    value = RingFrame.Rest
  }

  /** Přehrává [target], dokud ho nezruší změna pohybu (LaunchedEffect); jednorázový pohyb skončí sám. */
  internal suspend fun play(target: RingMotion) {
    // Smyčky přes withInfiniteAnimationFrameNanos: v testech je InfiniteAnimationPolicy zastaví.
    val infinite = target.settle == Float.POSITIVE_INFINITY
    while (true) {
      val running =
          if (infinite) withInfiniteAnimationFrameNanos { tick(target, it) } else withFrameNanos { tick(target, it) }
      if (!running) return
    }
  }

  private fun tick(target: RingMotion, now: Long): Boolean {
    val dt = if (lastFrame < 0L) 0f else seconds(now - lastFrame).coerceIn(0f, 0.1f)
    lastFrame = now
    val cur = key
    val eff =
        if (cur != null && cur != target && cur.entry && !target.entry && seconds(now - keyStart) < cur.settle) cur
        else target
    val fresh = eff != cur
    if (fresh) {
      key = eff
      keyStart = now
    }
    val t = seconds(now - keyStart)
    var p = ringFrame(eff, t)
    if (fresh) off = lastPhase - p.phase
    val settled = eff == target && t >= target.settle
    if (settled) p = ringFrame(target, SETTLED_T)
    val phase = frac(p.phase + off)
    lastPhase = phase
    val k = if (settled) 1f else 1f - exp(-dt * 9f)
    lineKs += (p.lineK - lineKs) * k
    glowRs += (p.glowR - glowRs) * k
    value = p.copy(phase = phase, lineK = lineKs, glowR = glowRs)
    return !settled
  }
}

/** Pohyb kruhů pro [motion]; při změně pohybu naváže plynule. Při omezeném pohybu vše v klidu. */
@Composable
fun rememberRingAnim(motion: RingMotion): RingAnim {
  val reduce = LocalReduceMotion.current
  val anim = remember { RingAnim(if (reduce) null else motion) }
  LaunchedEffect(anim, motion, reduce) { if (reduce) anim.rest() else anim.play(motion) }
  return anim
}

/**
 * Kruhy a záře Iris z jednoho bodu (spec §6), volitelně v pohybu ([anim]). Port drawRings z náhledu:
 * poloměr k-tého kruhu = (k + phase) · krok · spread, nejvnitřnější kruh se plynule zprůhlední;
 * záře × glow / glowR; zvýrazněné kruhy a vlna jen v barvě stavu [glow].
 * [glowMid] ≠ null = záře projektoru (alfa [glowAlpha] v 0 %, [glowMid] v 22 %, nula od 42 % vzdálenosti).
 */
internal fun DrawScope.drawIrisRings(
    center: Offset,
    step: Float,
    line: Color,
    glow: Color?,
    glowAlpha: Float,
    glowRadius: Float?,
    anim: RingAnim?,
    glowMid: Float? = null,
    rippleFrom: Float = 0f,
) {
  val f = anim?.value ?: RingFrame.Rest
  val w = size.width
  val h = size.height
  val far =
      max(
          max(hypot(center.x, center.y), hypot(w - center.x, center.y)),
          max(hypot(center.x, h - center.y), hypot(w - center.x, h - center.y)),
      )
  if (glow != null && f.glow > 0f) {
    if (glowMid != null) {
      val r = far * f.glowR
      if (r > 0.5f)
          drawRect(
              Brush.radialGradient(
                  0f to glow.copy(alpha = min(1f, glowAlpha * f.glow)),
                  0.22f to glow.copy(alpha = min(1f, glowMid * f.glow)),
                  0.42f to glow.copy(alpha = 0f),
                  center = center,
                  radius = r,
              ))
    } else {
      val r = (glowRadius ?: (far * 0.58f)) * f.glowR
      if (r > 0.5f)
          drawCircle(
              Brush.radialGradient(listOf(glow.copy(alpha = min(1f, glowAlpha * f.glow)), glow.copy(alpha = 0f)), center = center, radius = r),
              radius = r,
              center = center,
          )
    }
  }
  val s = step * f.spread
  if (s > 0.5f) {
    val la = line.alpha * f.lineK
    val stroke = Stroke(1.dp.toPx())
    var k = 0
    while (k < 600) {
      val r = (k + f.phase) * s
      if (r > far) break
      if (r >= 0.5f) drawCircle(line.copy(alpha = min(1f, la * min(1f, r / step))), radius = r, center = center, style = stroke)
      k++
    }
  }
  if (glow != null) {
    val hs = Stroke(1.5.dp.toPx())
    if (f.hl0a >= 0.004f) drawCircle(glow.copy(alpha = min(1f, f.hl0a)), radius = f.hl0f * far, center = center, style = hs)
    if (f.hl1a >= 0.004f) drawCircle(glow.copy(alpha = min(1f, f.hl1a)), radius = f.hl1f * far, center = center, style = hs)
    if (f.ripple >= 0f) {
      val r = rippleFrom + f.ripple * (far - rippleFrom)
      drawCircle(glow.copy(alpha = 0.65f * (1f - f.ripple)), radius = r, center = center, style = Stroke(2.dp.toPx()))
    }
  }
}

// ---------- omezený pohyb ----------

/**
 * true = bez pohybu: kruhy, vlna a přechody v klidové poloze, žádné smyčky.
 * [cz.druheoci.ui.theme.IrisTheme] sem přidá systémové „Odstranit animace“ ([systemReduceMotion]);
 * snímky (Roborazzi) poskytují true, ať jsou deterministické.
 */
val LocalReduceMotion = staticCompositionLocalOf { false }

/** Systémové „Odstranit animace“ (Settings.Global.ANIMATOR_DURATION_SCALE == 0); sleduje změny. */
@Composable
fun systemReduceMotion(): Boolean {
  val resolver = LocalContext.current.applicationContext.contentResolver
  var off by remember(resolver) { mutableStateOf(animatorsOff(resolver)) }
  DisposableEffect(resolver) {
    val observer =
        object : ContentObserver(Handler(Looper.getMainLooper())) {
          override fun onChange(selfChange: Boolean) {
            off = animatorsOff(resolver)
          }
        }
    runCatching {
      resolver.registerContentObserver(Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE), false, observer)
    }
    onDispose { runCatching { resolver.unregisterContentObserver(observer) } }
  }
  return off
}

private fun animatorsOff(resolver: android.content.ContentResolver): Boolean =
    runCatching { Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }.getOrDefault(false)

// ---------- přechody ----------

/**
 * Prolnutí obsahu při změně [key] (karta ↔ obrazovka rozhodnutí, spec §12: 150 ms).
 * Odcházející obsah drží svůj poslední stav; při stejném klíči se obsah jen aktualizuje.
 * Při omezeném pohybu bez přechodu.
 */
@Composable
fun <T> IrisCrossfade(target: T, key: (T) -> Any?, durationMs: Int = 150, content: @Composable (T) -> Unit) {
  if (LocalReduceMotion.current) {
    content(target)
    return
  }
  AnimatedContent(
      targetState = target,
      transitionSpec = { (fadeIn(tween(durationMs)) togetherWith fadeOut(tween(durationMs))) using null },
      contentKey = key,
      label = "irisCrossfade",
  ) {
    content(it)
  }
}
