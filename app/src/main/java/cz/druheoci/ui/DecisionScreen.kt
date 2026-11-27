package cz.druheoci.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DateRange
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import cz.druheoci.core.CaptionLine
import cz.druheoci.core.Czech
import cz.druheoci.core.FlowState
import cz.druheoci.core.Iban
import cz.druheoci.core.NameMatch
import cz.druheoci.core.PastPayment
import cz.druheoci.core.PaymentRequest
import cz.druheoci.core.RiskAssessment
import cz.druheoci.core.RiskLevel
import cz.druheoci.core.ScamReason
import cz.druheoci.core.Speaker
import cz.druheoci.core.VoiceIntent
import cz.druheoci.ui.theme.Iris
import cz.druheoci.ui.theme.LocalSemantic
import java.time.LocalDate
import kotlin.math.PI
import kotlin.math.cos

// ---------- motiv soustředných kruhů (spec §6) ----------

/**
 * Soustředné kruhy z jednoho bodu ([cx], [cy] jako podíl šířky/výšky) a záře barvy stavu.
 * Kreslí se za obsahem. Na obrazovce nejvýš jeden zdroj kruhů.
 *
 * Bez [anim] stojí. S [anim] se hýbou podle toho, co Iris dělá ([ringMotionOf], [rememberRingAnim]);
 * hodnoty se čtou až při kreslení, animace jen překresluje. [center] (px v souřadnicích plochy) přebije
 * [cx]/[cy], pokud nevrátí Offset.Unspecified (hero: střed znaku). [rippleFrom] = odkud vychází vlna (DONE).
 */
fun Modifier.irisRings(
    cx: Float,
    cy: Float,
    step: Dp,
    line: Color,
    glow: Color? = null,
    glowAlpha: Float = 0.42f,
    glowRadius: Dp? = null,
    anim: RingAnim? = null,
    center: (() -> Offset)? = null,
    rippleFrom: Dp = 0.dp,
): Modifier = drawBehind {
  val c = center?.invoke()?.takeIf { it.isSpecified } ?: Offset(size.width * cx, size.height * cy)
  drawIrisRings(c, step.toPx(), line, glow, glowAlpha, glowRadius?.toPx(), anim, rippleFrom = rippleFrom.toPx())
}

// ---------- obrazovka rozhodnutí ----------

/** Stavy, které se ukazují přes celou obrazovku (rozhodnutí a výsledky, spec §7). */
fun isDecision(state: FlowState): Boolean =
    when (state) {
      is FlowState.Asking,
      is FlowState.AwaitingBiometric,
      is FlowState.Paying,
      is FlowState.Done,
      is FlowState.Warned,
      is FlowState.CallingContact,
      is FlowState.Reported,
      is FlowState.ScamText,
      is FlowState.ScamCall -> true
      else -> false
    }

private enum class Hue { LIME, AMBER, RED }

private data class Reason(val icon: ImageVector, val text: String)

private data class Decision(
    val hue: Hue,
    val icon: ImageVector,
    val title: String,
    val subtitle: String?,
    val chip: String? = null,
    val sheetTitle: String,
    val reasons: List<Reason>,
    /** Komu (spec: komu → kolik → proč). Jméno z QR + poslední 4 číslice účtu, v hlavičce velce a bíle. */
    val payee: PaymentRequest? = null,
    /** Jedna věta „proč“ v hlavičce s barevnou tečkou – stejná, jakou Iris říká nahlas. */
    val verdict: String? = null,
)

/** Částka podle specu: „1 249 Kč“ (pevné mezery, haléře jen když nejsou nulové). */
fun irisAmount(minor: Long?, currency: String = "CZK"): String {
  if (minor == null) return "bez částky"
  val whole = (minor / 100).toString().reversed().chunked(3).joinToString(" ").reversed()
  val cents = minor % 100
  val c = if (currency == "CZK") "Kč" else currency
  return if (cents == 0L) "$whole $c" else "$whole,${cents.toString().padStart(2, '0')} $c"
}

private fun who(req: PaymentRequest) =
    listOfNotNull(req.recipientName, "účet … ${Iban.last4(req.iban)}").joinToString(" · ")

private fun day(d: LocalDate) = "${d.dayOfMonth}. ${d.monthValue}."

private fun paidWhen(p: PastPayment?): String {
  p ?: return ""
  val today = LocalDate.now()
  val d = when (p.date) { today -> "dnes"; today.minusDays(1) -> "včera"; else -> day(p.date) }
  return d + (p.time?.let { " v %d:%02d".format(it.hour, it.minute) } ?: "")
}

private fun docLine(req: PaymentRequest): Reason? {
  val parts = listOfNotNull(req.variableSymbol?.let { "VS $it" }, req.message, req.dueDate?.let { "splatnost ${day(it)}" })
  return if (parts.isEmpty()) null else Reason(Icons.Outlined.Email, parts.joinToString(" · "))
}

private fun riskReasons(req: PaymentRequest, risk: RiskAssessment?, feminine: Boolean): List<Reason> {
  val platila = if (feminine) "platila" else "platil"
  val out = mutableListOf<Reason>()
  if (risk == null) return listOfNotNull(docLine(req))
  when (risk.level) {
    RiskLevel.KNOWN -> {
      out += Reason(Icons.Outlined.DateRange, if (risk.paidMonthly) "Tomuto účtu platíte každý měsíc." else "Tomuto účtu už jste $platila.")
      risk.lastPaid?.let { last ->
        val typical = risk.typicalAmountMinor?.let { ", obvykle ${irisAmount(it)}" } ?: ""
        out += Reason(Icons.Outlined.Refresh, "Naposledy ${day(last.date)}$typical.")
      }
    }
    RiskLevel.NEW_RECIPIENT -> {
      out += Reason(Icons.Outlined.Info, "Tomuto účtu jste ještě ne$platila.")
      risk.verified?.let { out += Reason(Icons.Outlined.Check, "Ověřený transparentní účet: ${it.name}.") }
    }
    RiskLevel.UNUSUAL_AMOUNT -> {
      out += Reason(Icons.Outlined.Warning, "Částka je neobvykle vysoká.")
      risk.typicalAmountMinor?.let { out += Reason(Icons.Outlined.Refresh, "Obvykle platíte ${irisAmount(it)}.") }
    }
    RiskLevel.DUPLICATE -> out += Reason(Icons.Outlined.Refresh, "Stejnou platbu jste už $platila ${paidWhen(risk.duplicateOf)}.")
    RiskLevel.REPORTED -> {
      out += Reason(Icons.Outlined.Warning, "Jiní klienti tento účet nahlásili jako podvodný.")
      if (risk.lastPaid == null) out += Reason(Icons.Outlined.Refresh, "Tomuto účtu jste nikdy ne$platila.")
    }
    RiskLevel.NAME_MISMATCH -> {
      out += Reason(Icons.Outlined.Person, "Jméno na QR kódu nesedí s údaji banky k tomuto účtu.")
      if (risk.lastPaid == null) out += Reason(Icons.Outlined.Refresh, "Tomuto účtu jste nikdy ne$platila.")
    }
  }
  when (risk.nameCheck?.result) {
    NameMatch.NO_MATCH ->
        if (risk.level != RiskLevel.NAME_MISMATCH && risk.level != RiskLevel.REPORTED)
            out += Reason(Icons.Outlined.Person, "Jméno na QR kódu nesedí s údaji banky. Tomuto účtu jste ale už $platila.")
    NameMatch.MATCH -> if (risk.level == RiskLevel.NEW_RECIPIENT) out += Reason(Icons.Outlined.Check, "Jméno odpovídá účtu.")
    NameMatch.CLOSE_MATCH ->
        if (risk.level == RiskLevel.NEW_RECIPIENT)
            risk.nameCheck?.registeredName?.let { out += Reason(Icons.Outlined.Person, "Účet je vedený na jméno ${it.trimEnd('.')}.") }
    else ->
        if (req.recipientName != null && risk.verified == null && risk.level != RiskLevel.NAME_MISMATCH && risk.level != RiskLevel.KNOWN)
            out += Reason(Icons.Outlined.Info, "Jméno „${req.recipientName}“ je jen z QR kódu, banka ho neověřuje.")
  }
  docLine(req)?.let { out += it }
  return out
}

private fun hueOf(risk: RiskAssessment?): Hue =
    when (risk?.level) {
      RiskLevel.KNOWN -> if (risk.nameCheck?.result == NameMatch.NO_MATCH) Hue.AMBER else Hue.LIME
      RiskLevel.NEW_RECIPIENT -> if (risk.verified != null) Hue.LIME else Hue.AMBER
      RiskLevel.REPORTED -> Hue.RED
      null -> Hue.LIME
      else -> Hue.AMBER
    }

private fun scamReason(r: ScamReason): String =
    when (r) {
      ScamReason.LOOKALIKE_DOMAIN -> "Odkaz napodobuje známou adresu."
      ScamReason.SHORT_LINK -> "Zkrácený odkaz skrývá, kam vede."
      ScamReason.UNKNOWN_LINK -> "Neznámý odkaz."
      ScamReason.URGENCY -> "Zpráva tlačí na čas."
      ScamReason.ASKS_LOGIN -> "Chce přihlašovací údaje nebo kód."
      ScamReason.SAFE_ACCOUNT -> "Chce převod na „bezpečný účet“."
      ScamReason.ML_SCORE -> "Zpráva se podobá známým podvodům."
    }

private fun decisionOf(state: FlowState, lastRisk: RiskAssessment?, contact: String, feminine: Boolean, captions: List<CaptionLine>): Decision? {
  // Warned nenese riziko; když se posouzení nezachytilo, poznáme důvod z věty, kterou Iris řekla.
  val warnedFallback =
      RiskAssessment(
          level = if (captions.any { "patří někomu jinému" in it.text || "majitele účtu nesedí" in it.text }) RiskLevel.NAME_MISMATCH else RiskLevel.REPORTED,
          lastPaid = null,
          typicalAmountMinor = null,
          paidMonthly = false,
      )
  return when (state) {
      is FlowState.Asking ->
          Decision(
              hueOf(state.risk),
              if (hueOf(state.risk) == Hue.LIME) Icons.Outlined.Lock else Icons.Outlined.Warning,
              "Zaplatit ${irisAmount(state.request.amountMinor, state.request.currency)}?",
              null,
              sheetTitle = "Co Iris ví",
              reasons = riskReasons(state.request, state.risk, feminine),
              payee = state.request,
              verdict = riskReasons(state.request, state.risk, feminine).firstOrNull()?.text,
          )
      is FlowState.AwaitingBiometric ->
          Decision(Hue.LIME, Icons.Outlined.Lock, "Podepisujete ${irisAmount(state.request.amountMinor, state.request.currency)}", null,
              sheetTitle = "Potvrzení", reasons = listOf(Reason(Icons.Outlined.Lock, "Přiložte prst k telefonu. Bez otisku se nic nezaplatí.")),
              payee = state.request)
      is FlowState.Paying ->
          Decision(Hue.LIME, Icons.Outlined.Lock, "Odesílám ${irisAmount(state.request.amountMinor, state.request.currency)}", null,
              sheetTitle = "Potvrzení", reasons = emptyList(), payee = state.request)
      is FlowState.Done ->
          Decision(Hue.LIME, Icons.Outlined.Check, "Platba odeslána", irisAmount(state.request.amountMinor, state.request.currency),
              sheetTitle = "Doklad", reasons = listOf(Reason(Icons.Outlined.Email, if (state.transactionId.startsWith("ČS-")) "Doklad ${state.transactionId}. Platbu najdete v Georgi." else "Doklad ${state.transactionId}. Platbu najdete v Aktivitě.")),
              payee = state.request)
      is FlowState.Warned ->
          riskReasons(state.request, lastRisk?.takeIf { it.level == RiskLevel.REPORTED || it.level == RiskLevel.NAME_MISMATCH } ?: warnedFallback, feminine)
              .let { why ->
                Decision(Hue.RED, Icons.Outlined.Warning, "Neplaťte", irisAmount(state.request.amountMinor, state.request.currency),
                    chip = "Platbu vám nenabídnu. Nic se nezaplatilo.", sheetTitle = "Proč", reasons = why,
                    payee = state.request, verdict = why.firstOrNull()?.text)
              }
      is FlowState.CallingContact ->
          Decision(Hue.LIME, Icons.Outlined.Call, "Volám ${state.name.ifBlank { contact }}", null, sheetTitle = "Co se děje",
              reasons = listOf(Reason(Icons.Outlined.Info, "Nic se nezaplatilo.")))
      is FlowState.Reported ->
          Decision(Hue.LIME, Icons.Outlined.Check, "Podvod nahlášen", who(state.request), sheetTitle = "Co se stalo",
              reasons = listOf(Reason(Icons.Outlined.Check, "Děkujeme. Tento účet Iris příště zastaví hned."), Reason(Icons.Outlined.Info, "Nic se nezaplatilo.")))
      is FlowState.ScamText ->
          Decision(if (state.verdict.suspicious) Hue.RED else Hue.LIME,
              if (state.verdict.suspicious) Icons.Outlined.Warning else Icons.Outlined.Check,
              if (state.verdict.suspicious) "Zpráva má znaky podvodu" else "Nic podezřelého jsem nenašla",
              state.verdict.domain,
              chip = if (state.verdict.suspicious) "Na odkaz neklikejte" else null,
              sheetTitle = "Proč",
              reasons = state.verdict.reasons.distinct().map { Reason(Icons.Outlined.Warning, scamReason(it)) }
                  .ifEmpty { listOf(Reason(Icons.Outlined.Info, state.summary)) })
      is FlowState.ScamCall ->
          Decision(Hue.RED, Icons.Outlined.Warning, "Hovor má znaky podvodu", null, chip = "Zavěste", sheetTitle = "Proč",
              reasons = listOf(
                  Reason(Icons.Outlined.Warning, "Banka ani policie po vás nikdy nechce převést peníze, PIN ani kód z SMS."),
                  Reason(Icons.Outlined.Call, "Zavolejte bance sami, na číslo ze zadní strany karty.")))
      else -> null
    }
}

/**
 * Celoobrazovkové rozhodnutí: tmavé hero se stavovým znakem a kruhy, světlý list „Co Iris ví / Proč“,
 * bublina s větou Iris a tlačítka (spec §7, mockup 02-tok-platby).
 */
@Composable
fun DecisionScreen(
    state: FlowState,
    lastRisk: RiskAssessment?,
    captions: List<CaptionLine>,
    contactDative: String,
    feminine: Boolean,
    listening: Boolean,
    onAnswer: (VoiceIntent) -> Unit,
    onCall: () -> Unit,
    onReport: () -> Unit,
    onSms: (() -> Unit)?,
    onClose: () -> Unit,
) {
  val d = decisionOf(state, lastRisk, contactDative, feminine, captions) ?: return
  val s = LocalSemantic.current
  val hue =
      when (d.hue) {
        Hue.LIME -> Iris.Lime
        Hue.AMBER -> Iris.AmberOnDark
        Hue.RED -> Iris.Red
      }
  val onHue = if (d.hue == Hue.RED) Color.White else Iris.Ink
  val said = captions.lastOrNull { it.speaker == Speaker.APP }?.text
  val live = if (d.hue == Hue.RED) LiveRegionMode.Assertive else LiveRegionMode.Polite
  // Clona: Asking se otevře (OPEN), varování cvakne (CLOSE), Zaplaceno pošle vlnu (DONE), spec §6.
  val rings = rememberRingAnim(ringMotionOf(state, listening))
  // Kruhy vycházejí ze středu znaku (spec §6); poloha se měří, kreslení ji čte až při vykreslení.
  var heroOrigin by remember { mutableStateOf(Offset.Zero) }
  var emblemCenter by remember { mutableStateOf(Offset.Unspecified) }

  // Hmat: krátce = rozhodnutí/ověřeno, dlouze = pozor (pro toho, kdo displej nevidí).
  val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
  androidx.compose.runtime.LaunchedEffect(state::class, d.hue) {
    haptic.performHapticFeedback(
        if (d.hue == Hue.RED) androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress
        else androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
  }

  Column(Modifier.fillMaxSize().background(Iris.Ink)) {
    // ---- hero ----
    Box(
        Modifier.fillMaxWidth()
            .onGloballyPositioned { heroOrigin = it.positionInRoot() }
            // Záře a kruhy jen v hlavičce (nepřetékají pod list).
            .clipToBounds()
            .irisRings(
                0.5f, 0f, 18.dp, Color.White.copy(alpha = 0.065f), hue, 0.42f, 170.dp,
                anim = rings,
                center = { if (emblemCenter.isSpecified) emblemCenter - heroOrigin else Offset.Unspecified },
                rippleFrom = 62.dp,
            )
            .safeDrawingPadding()
            .padding(horizontal = 20.dp)
            .padding(top = 8.dp, bottom = 28.dp),
    ) {
      Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.fillMaxWidth().height(48.dp)) {
          IconButton(onClick = onClose, modifier = Modifier.align(Alignment.CenterStart).semantics { contentDescription = "Zavřít" }) {
            Icon(Icons.Outlined.Close, contentDescription = null, tint = Color.White)
          }
        }
        Box(
            Modifier.size(124.dp)
                .onGloballyPositioned { emblemCenter = it.localToRoot(Offset(it.size.width / 2f, it.size.height / 2f)) }
                .graphicsLayer {
                  val e = rings.value.emblem
                  scaleX = e
                  scaleY = e
                }
                .border(1.dp, hue.copy(alpha = 0.35f), CircleShape).padding(12.dp)
                .background(hue, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
          Icon(d.icon, contentDescription = null, tint = onHue, modifier = Modifier.size(44.dp))
        }
        Spacer(Modifier.height(24.dp))
        Text(
            d.title,
            style = MaterialTheme.typography.displayMedium,
            color = Color.White,
            textAlign = TextAlign.Center,
            modifier = Modifier.semantics { heading(); liveRegion = live },
        )
        d.subtitle?.let {
          Spacer(Modifier.height(8.dp))
          Text(it, style = MaterialTheme.typography.titleLarge, color = Iris.MutOnInverse, textAlign = TextAlign.Center)
        }
        // Komu: stejně čitelné jako částka – pro člověka s lupou je „komu“ důležitější než „kolik“.
        d.payee?.let { req ->
          Spacer(Modifier.height(14.dp))
          Text(
              req.recipientName ?: "Příjemce neuveden",
              style = MaterialTheme.typography.headlineMedium,
              color = Color.White,
              textAlign = TextAlign.Center,
          )
          Text(
              androidx.compose.ui.text.buildAnnotatedString {
                append("účet končící ")
                pushStyle(androidx.compose.ui.text.SpanStyle(fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, color = Color.White))
                append(Iban.last4(req.iban))
                pop()
              },
              style = MaterialTheme.typography.titleLarge,
              color = Color.White.copy(alpha = 0.86f),
              textAlign = TextAlign.Center,
          )
        }
        // Proč jednou větou, s barvou stavu (vždy i slovem, nikdy jen barvou).
        d.verdict?.let { v ->
          Spacer(Modifier.height(16.dp))
          Row(
              Modifier.background(Color.White.copy(alpha = 0.08f), RoundedCornerShape(12.dp)).padding(horizontal = 16.dp, vertical = 12.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Box(Modifier.size(14.dp).background(hue, CircleShape))
            Text(v, style = MaterialTheme.typography.titleMedium, color = Color.White)
          }
        }
        d.chip?.let {
          Spacer(Modifier.height(14.dp))
          Text(
              it,
              style = MaterialTheme.typography.labelLarge,
              color = Color.White,
              modifier = Modifier.background(Color.White.copy(alpha = 0.10f), RoundedCornerShape(8.dp))
                  .padding(horizontal = 14.dp, vertical = 8.dp),
          )
        }
      }
    }

    // ---- list ----
    Column(
        Modifier.weight(1f).fillMaxWidth()
            .background(MaterialTheme.colorScheme.background, RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp))
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      // Po varování (červené hero) Iris hned říká „Chcete zavolat …?“ – tlačítka musí být vidět bez posouvání,
      // proto jdou na začátek listu; důvody a bublina až pod nimi (u ostatních stavů pořadí podle specu §7).
      val actionsFirst = d.hue == Hue.RED
      // Po varování před SMS / hovorem Iris čeká na „Chcete zavolat…?“ stejně jako po zastavené platbě (audit #57).
      val awaitsAnswer =
          state is FlowState.Asking || state is FlowState.Warned || state is FlowState.ScamCall ||
              (state is FlowState.ScamText && state.verdict.suspicious)
      if (actionsFirst) {
        Actions(state, contactDative, onAnswer, onCall, onReport, onSms, onClose)
        if (listening && awaitsAnswer) Listening(state)
      }
      // Věta z hlavičky (verdict) se v listu neopakuje.
      val sheetReasons = if (d.verdict != null) d.reasons.drop(1) else d.reasons
      if (sheetReasons.isNotEmpty()) {
        Text(d.sheetTitle, style = MaterialTheme.typography.labelLarge, color = s.muted)
        Column(
            Modifier.fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface, MaterialTheme.shapes.medium)
                .then(if (s.highContrast) Modifier.border(1.5.dp, MaterialTheme.colorScheme.outline, MaterialTheme.shapes.medium) else Modifier)
                .padding(horizontal = 16.dp),
        ) {
          val reasonColor =
              when (d.hue) {
                Hue.LIME -> s.ok
                Hue.AMBER -> s.warn
                Hue.RED -> s.danger
              }
          sheetReasons.forEachIndexed { i, r ->
            if (i > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(s.line))
            Row(
                Modifier.fillMaxWidth().defaultMinSize(minHeight = 56.dp).padding(vertical = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
              Icon(r.icon, contentDescription = null, tint = reasonColor, modifier = Modifier.size(22.dp))
              Text(r.text, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
            }
          }
        }
      }
      said?.let { IrisSays(it) }
      if (!actionsFirst) {
        Actions(state, contactDative, onAnswer, onCall, onReport, onSms, onClose)
        if (listening && awaitsAnswer) Listening(state)
      }
    }
  }
}

/** Řádek „Poslouchám.“ s vlnou, když Iris čeká na odpověď hlasem. */
@Composable
private fun Listening(state: FlowState) {
  Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
    Waveform(MaterialTheme.colorScheme.onBackground, Modifier.size(width = 40.dp, height = 24.dp), animated = true)
    Text(
        if (state is FlowState.Asking) "Poslouchám. Stačí říct „ano“ nebo „ne“." else "Poslouchám.",
        style = MaterialTheme.typography.bodyMedium,
        color = LocalSemantic.current.muted,
    )
  }
}

/** Bublina „Iris: …“ – stejná věta, jakou Iris řekla nahlas. */
@Composable
fun IrisSays(text: String) {
  val s = LocalSemantic.current
  Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
    Box(Modifier.size(40.dp).background(s.accent, MaterialTheme.shapes.small), contentAlignment = Alignment.Center) {
      Waveform(s.onAccent, Modifier.size(width = 20.dp, height = 18.dp))
    }
    Text(
        androidx.compose.ui.text.buildAnnotatedString {
          pushStyle(androidx.compose.ui.text.SpanStyle(fontWeight = androidx.compose.ui.text.font.FontWeight.Medium))
          append("Iris: ")
          pop()
          append(text)
        },
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onBackground,
        modifier = Modifier.weight(1f),
    )
  }
}

private val WaveBars = listOf(0.35f, 0.75f, 1f, 0.6f, 0.9f, 0.45f, 0.25f)

/**
 * Zvuková vlna (ikona „Iris mluví“). Staticky, nebo [animated] při poslechu: sloupce se vlní
 * (výška 0,3 → 1, 1,2 s tam a zpět, posun 0,17 s na sloupec). Při omezeném pohybu vždy staticky.
 */
@Composable
fun Waveform(color: Color, modifier: Modifier, animated: Boolean = false) {
  val time: State<Float>? =
      if (animated && !LocalReduceMotion.current)
          rememberInfiniteTransition(label = "vlna")
              .animateFloat(0f, 2.4f, infiniteRepeatable(tween(2400, easing = LinearEasing)), label = "vlnaCas")
      else null
  androidx.compose.foundation.Canvas(modifier) {
    val t = time?.value
    val gap = size.width / WaveBars.size
    val w = gap * 0.45f
    WaveBars.forEachIndexed { i, h ->
      val x = gap * i + gap / 2
      val k = if (t == null) 1f else 0.3f + 0.7f * (0.5f - 0.5f * cos(PI.toFloat() * (t + 0.17f * i) / 1.2f))
      val bh = size.height * h * k
      drawLine(color, Offset(x, (size.height - bh) / 2), Offset(x, (size.height + bh) / 2), strokeWidth = w, cap = androidx.compose.ui.graphics.StrokeCap.Round)
    }
  }
}

@Composable
private fun Actions(
    state: FlowState,
    contact: String,
    onAnswer: (VoiceIntent) -> Unit,
    onCall: () -> Unit,
    onReport: () -> Unit,
    onSms: (() -> Unit)?,
    onClose: () -> Unit,
) {
  val lenka = contact.ifBlank { "blízké osobě" }
  when (state) {
    is FlowState.Asking ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
          IrisPrimary("Ano, zaplatit", { onAnswer(VoiceIntent.YES) }, Modifier.weight(1f), "Ano, zaplatit. Potom potvrdíte otiskem prstu.")
          IrisSecondary("Ne", { onAnswer(VoiceIntent.NO) }, Modifier.weight(1f), "Ne, nezaplatit")
        }
    is FlowState.Warned, is FlowState.ScamText, is FlowState.ScamCall -> {
      val scamOk = state is FlowState.ScamText && !state.verdict.suspicious
      Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (scamOk) IrisPrimary("Hotovo", onClose)
        else {
          IrisPrimary("Zavolat $lenka", onCall, icon = Icons.Outlined.Call)
          if (state is FlowState.Warned) IrisSecondary("Nahlásit bance", onReport, icon = Icons.Outlined.Warning)
          onSms?.let { IrisSecondary("Poslat SMS $lenka", it, icon = Icons.Outlined.Email) }
          if (state is FlowState.ScamText || state is FlowState.ScamCall) IrisSecondary("Hotovo", onClose)
        }
      }
    }
    is FlowState.Done, is FlowState.Reported, is FlowState.CallingContact -> IrisPrimary("Hotovo", onClose)
    else -> Unit
  }
}

@Composable
fun IrisPrimary(text: String, onClick: () -> Unit, modifier: Modifier = Modifier.fillMaxWidth(), description: String? = null, icon: ImageVector? = null, compact: Boolean = false) {
  Button(
      onClick = onClick,
      modifier = modifier.defaultMinSize(minHeight = 64.dp).semantics { description?.let { contentDescription = it } },
      shape = MaterialTheme.shapes.small,
      colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary),
  ) {
    icon?.let { Icon(it, contentDescription = null, modifier = Modifier.padding(end = 10.dp).size(20.dp)) }
    Text(
        text,
        style = if (compact) MaterialTheme.typography.labelLarge else MaterialTheme.typography.labelLarge.copy(fontSize = MaterialTheme.typography.titleLarge.fontSize),
        maxLines = if (compact) 1 else 2,
        textAlign = TextAlign.Center,
    )
  }
}

@Composable
fun IrisSecondary(text: String, onClick: () -> Unit, modifier: Modifier = Modifier.fillMaxWidth(), description: String? = null, icon: ImageVector? = null, compact: Boolean = false) {
  OutlinedButton(
      onClick = onClick,
      modifier = modifier.defaultMinSize(minHeight = 64.dp).semantics { description?.let { contentDescription = it } },
      shape = MaterialTheme.shapes.small,
      border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
      colors = ButtonDefaults.outlinedButtonColors(containerColor = MaterialTheme.colorScheme.surface, contentColor = MaterialTheme.colorScheme.onSurface),
  ) {
    icon?.let { Icon(it, contentDescription = null, modifier = Modifier.padding(end = 10.dp).size(20.dp)) }
    Text(
        text,
        style = if (compact) MaterialTheme.typography.labelLarge else MaterialTheme.typography.labelLarge.copy(fontSize = MaterialTheme.typography.titleLarge.fontSize),
        maxLines = if (compact) 1 else 2,
        textAlign = TextAlign.Center,
    )
  }
}
