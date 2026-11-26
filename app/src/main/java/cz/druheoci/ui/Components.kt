package cz.druheoci.ui

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import cz.druheoci.core.CaptionLine
import cz.druheoci.core.Czech
import cz.druheoci.core.FlowState
import cz.druheoci.core.Iban
import cz.druheoci.core.PastPayment
import cz.druheoci.core.PaymentRequest
import cz.druheoci.core.PaymentSource
import cz.druheoci.core.RiskAssessment
import cz.druheoci.core.RiskLevel
import cz.druheoci.core.Speaker
import cz.druheoci.core.VoiceIntent
import cz.druheoci.ui.theme.LocalSemantic
import java.time.LocalDate

// ---------- základní stavební prvky ----------

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
  Text(
      text,
      style = MaterialTheme.typography.titleLarge,
      color = MaterialTheme.colorScheme.onBackground,
      modifier = modifier.semantics { heading() },
  )
}

@Composable
fun Toggle(label: String, value: Boolean, hint: String? = null, onChange: (Boolean) -> Unit) {
  Row(
      Modifier.fillMaxWidth()
          .defaultMinSize(minHeight = 56.dp)
          .clickable(role = Role.Switch) { onChange(!value) }
          .semantics(mergeDescendants = true) {},
      verticalAlignment = Alignment.CenterVertically,
  ) {
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
      Text(label, style = MaterialTheme.typography.bodyLarge)
      hint?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = LocalSemantic.current.muted) }
    }
    Switch(checked = value, onCheckedChange = onChange)
  }
}

enum class Tone { NEUTRAL, OK, WARN, DANGER }

@Composable
fun toneColors(tone: Tone): Pair<Color, Color> {
  val s = LocalSemantic.current
  return when (tone) {
    Tone.OK -> s.okContainer to s.ok
    Tone.WARN -> s.warnContainer to s.warn
    Tone.DANGER -> s.dangerContainer to s.danger
    Tone.NEUTRAL -> MaterialTheme.colorScheme.surfaceContainerHigh to MaterialTheme.colorScheme.onSurface
  }
}

@Composable
fun Pill(label: String, tone: Tone, big: Boolean = false, icon: ImageVector? = null) {
  val (bg, fg) = toneColors(tone)
  Row(
      Modifier.background(bg, RoundedCornerShape(50)).border(1.dp, fg.copy(alpha = 0.35f), RoundedCornerShape(50))
          .padding(horizontal = 14.dp, vertical = 7.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    icon?.let { Icon(it, contentDescription = null, tint = fg, modifier = Modifier.size(if (big) 26.dp else 18.dp)) }
    Text(label, color = fg, style = if (big) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.labelLarge)
  }
}

/** Velké primární tlačítko (min. 64 dp). */
@Composable
fun BigButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary,
    minHeight: Dp = 64.dp,
    description: String? = null,
) {
  Button(
      onClick = onClick,
      modifier =
          modifier.fillMaxWidth().defaultMinSize(minHeight = minHeight).semantics {
            description?.let { contentDescription = it }
          },
      shape = MaterialTheme.shapes.large,
      colors = ButtonDefaults.buttonColors(containerColor = color),
  ) {
    Text(text, style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(vertical = 6.dp))
  }
}

@Composable
fun SecondaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, color: Color? = null) {
  OutlinedButton(
      onClick = onClick,
      modifier = modifier.fillMaxWidth().defaultMinSize(minHeight = 56.dp),
      shape = MaterialTheme.shapes.large,
  ) {
    Text(
        text,
        style = MaterialTheme.typography.titleMedium,
        color = color ?: MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(vertical = 4.dp),
    )
  }
}

// ---------- indikátor poslechu ----------

/** Mikrofon kreslený na canvasu (ikonová sada core ho nemá). */
@Composable
fun MicGlyph(color: Color, modifier: Modifier = Modifier.size(28.dp)) {
  Canvas(modifier) {
    val w = size.width
    val h = size.height
    val bodyW = w * 0.36f
    val bodyH = h * 0.5f
    drawRoundRect(
        color,
        topLeft = Offset((w - bodyW) / 2, h * 0.06f),
        size = Size(bodyW, bodyH),
        cornerRadius = CornerRadius(bodyW / 2, bodyW / 2),
    )
    val stroke = Stroke(width = w * 0.08f)
    drawArc(
        color,
        startAngle = 0f,
        sweepAngle = 180f,
        useCenter = false,
        topLeft = Offset(w * 0.2f, h * 0.22f),
        size = Size(w * 0.6f, h * 0.5f),
        style = stroke,
    )
    drawLine(color, Offset(w / 2, h * 0.72f), Offset(w / 2, h * 0.9f), strokeWidth = w * 0.08f)
    drawLine(color, Offset(w * 0.34f, h * 0.92f), Offset(w * 0.66f, h * 0.92f), strokeWidth = w * 0.08f)
  }
}

/**
 * „Mluvte teď“: pulzující mikrofon, dokud rozpoznávač poslouchá. PREPARING = ještě nemluvit.
 */
@Composable
fun ListenIndicator(listening: Boolean, preparing: Boolean, partial: String?, error: String?) {
  if (!listening && !preparing && error == null) return
  val primary = MaterialTheme.colorScheme.primary
  val pulse = rememberInfiniteTransition(label = "pulse")
  val scale by
      pulse.animateFloat(1f, 1.18f, infiniteRepeatable(tween(650), RepeatMode.Reverse), label = "scale")
  Card(
      Modifier.fillMaxWidth().semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
      colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
  ) {
    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
      Box(
          Modifier.size(64.dp).scale(if (listening) scale else 1f).background(
              if (listening) primary else primary.copy(alpha = 0.35f), CircleShape),
          contentAlignment = Alignment.Center,
      ) {
        MicGlyph(MaterialTheme.colorScheme.onPrimary, Modifier.size(32.dp))
      }
      Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            when {
              listening -> "Mluvte teď"
              preparing -> "Chvilku, zapínám mikrofon…"
              else -> "Neslyšela jsem"
            },
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
        )
        val sub =
            when {
              listening && !partial.isNullOrBlank() -> "„$partial“"
              listening -> "Řekněte ano, nebo ne."
              preparing -> "Počkejte na tón."
              else -> error
            }
        sub?.let { Text(it, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onPrimaryContainer) }
      }
    }
  }
}

// ---------- karta průběhu a výsledku ----------

data class CardModel(
    val title: String,
    val request: PaymentRequest? = null,
    val risk: RiskAssessment? = null,
    val tone: Tone = Tone.NEUTRAL,
    val body: String? = null,
)

fun cardModel(state: FlowState, contactDative: String, feminine: Boolean): CardModel {
  val platila = if (feminine) "platila" else "platil"
  return when (state) {
    FlowState.Idle -> CardModel("Připraveno", body = "Ťukněte na brýle nebo stiskněte Zkontrolovat platbu a podívejte se na QR kód či fakturu.")
    FlowState.Listening -> CardModel("Poslouchám…")
    FlowState.Capturing -> CardModel("Dívám se…", body = "Držte papír v klidu, asi na délku dlaně.")
    is FlowState.Assessed -> CardModel("Kontroluji příjemce…", state.request, state.risk, toneOf(state.risk))
    is FlowState.Asking ->
        CardModel(
            if (state.buttonsOnly) "Odpovězte tlačítkem" else "Zaplatit?",
            state.request,
            state.risk,
            toneOf(state.risk),
        )
    is FlowState.AwaitingBiometric -> CardModel("Přiložte prst k senzoru", state.request)
    is FlowState.Paying -> CardModel("Platím…", state.request)
    is FlowState.AwaitingBankSignature -> CardModel("Potvrďte platbu v Georgi", state.request)
    is FlowState.Done -> CardModel("Zaplaceno", state.request, tone = Tone.OK, body = "Doklad ${state.transactionId}")
    is FlowState.Warned ->
        CardModel(
            "Platba zastavena",
            state.request,
            tone = Tone.DANGER,
            body = "Tomuto účtu jste nikdy ne$platila a jiní klienti ho nahlásili jako podvodný. Nic se nezaplatilo.",
        )
    is FlowState.Reported ->
        CardModel("Podvod nahlášen", state.request, tone = Tone.OK, body = "Děkujeme. Tento účet Strážce příště zastaví hned.")
    is FlowState.CallingContact -> CardModel("Volám ${state.name.ifBlank { contactDative }}…", tone = Tone.OK)
    is FlowState.BankAnswer -> CardModel(state.text, body = "Zdroj: ${state.sourceLabel}")
    FlowState.Cancelled -> CardModel("Zrušeno", body = "Nic se nezaplatilo.")
    is FlowState.Failed -> CardModel(state.message, tone = Tone.WARN)
    else -> CardModel("…")
  }
}

private fun toneOf(risk: RiskAssessment): Tone =
    when (risk.level) {
      RiskLevel.KNOWN -> Tone.OK
      RiskLevel.NEW_RECIPIENT -> if (risk.verified != null) Tone.OK else Tone.WARN
      RiskLevel.UNUSUAL_AMOUNT, RiskLevel.DUPLICATE -> Tone.WARN
      RiskLevel.REPORTED, RiskLevel.NAME_MISMATCH -> Tone.DANGER // kontrakt v2, vzhled dodá design
    }

@Composable
fun StateCard(m: CardModel, big: Boolean = false, showTitle: Boolean = true) {
  val (container, accent) = toneColors(m.tone)
  val live = if (m.tone == Tone.DANGER) LiveRegionMode.Assertive else LiveRegionMode.Polite
  val icon =
      when (m.tone) {
        Tone.OK -> Icons.Filled.CheckCircle
        Tone.WARN -> Icons.Filled.Warning
        Tone.DANGER -> Icons.Filled.Warning
        Tone.NEUTRAL -> Icons.Filled.Info
      }
  Card(
      Modifier.fillMaxWidth().semantics(mergeDescendants = true) { liveRegion = live },
      colors = CardDefaults.cardColors(containerColor = container),
      shape = MaterialTheme.shapes.large,
  ) {
    Row(Modifier.fillMaxWidth()) {
      Box(Modifier.width(8.dp).defaultMinSize(minHeight = 96.dp).background(if (m.tone == Tone.NEUTRAL) Color.Transparent else accent))
      Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (showTitle) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
          Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(if (big) 44.dp else 28.dp))
          Text(
              m.title,
              style = if (big) MaterialTheme.typography.displayMedium else MaterialTheme.typography.headlineMedium,
              color = if (m.tone == Tone.NEUTRAL) MaterialTheme.colorScheme.onSurface else accent,
          )
        }
        m.request?.let { PaymentInfo(it, big) }
        m.risk?.let { RiskPill(it, big) }
        m.risk?.verified?.let { Pill("Ověřený transparentní účet: ${it.name}", Tone.OK, big, Icons.Filled.CheckCircle) }
        m.request?.takeIf { it.source == PaymentSource.INVOICE_TEXT }?.let {
          Pill("Přečteno z textu faktury – zkontrolujte", Tone.WARN, big)
        }
        m.body?.let {
          Text(it, style = if (big) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
        }
      }
    }
  }
}

@Composable
fun PaymentInfo(req: PaymentRequest, big: Boolean = false) {
  Text(
      Czech.amountForDisplay(req.amountMinor ?: 0, req.currency),
      style = if (big) MaterialTheme.typography.displayLarge else MaterialTheme.typography.displaySmall,
      color = MaterialTheme.colorScheme.onSurface,
      modifier = Modifier.semantics { contentDescription = Czech.amount(req.amountMinor ?: 0, req.currency) },
  )
  Text(
      req.recipientName?.let { "$it" } ?: "Příjemce neuveden",
      style = if (big) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.titleLarge,
      color = MaterialTheme.colorScheme.onSurface,
  )
  if (req.recipientName != null) {
    Text("Jméno pochází z dokladu, banka ho neověřuje.", style = MaterialTheme.typography.labelSmall, color = LocalSemantic.current.muted, maxLines = 2)
  }
  val last4 = Iban.last4(req.iban)
  Text(
      "Účet končící $last4" + (req.variableSymbol?.let { " · VS $it" } ?: ""),
      style = if (big) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.bodyLarge,
      color = MaterialTheme.colorScheme.onSurface,
      modifier =
          Modifier.semantics {
            contentDescription =
                "Účet končící ${Czech.digits(last4)}" + (req.variableSymbol?.let { ", variabilní symbol ${Czech.digits(it)}" } ?: "")
          },
  )
}

@Composable
fun RiskPill(risk: RiskAssessment, big: Boolean = false) {
  val (label, tone) =
      when (risk.level) {
        RiskLevel.KNOWN -> (if (risk.paidMonthly) "Známý příjemce · platíte měsíčně" else "Známý příjemce") to Tone.OK
        RiskLevel.NEW_RECIPIENT -> "Nový příjemce" to (if (risk.verified != null) Tone.OK else Tone.WARN)
        RiskLevel.UNUSUAL_AMOUNT ->
            "Neobvyklá částka" + (risk.typicalAmountMinor?.let { " · obvykle ${Czech.amountForDisplay(it)}" } ?: "") to Tone.WARN
        RiskLevel.DUPLICATE -> "Už zaplaceno ${whenPaid(risk.duplicateOf)}" to Tone.WARN
        RiskLevel.REPORTED -> "Nahlášený účet · neplatit" to Tone.DANGER
        RiskLevel.NAME_MISMATCH -> "Jméno nesedí s účtem · neplatit" to Tone.DANGER // kontrakt v2
      }
  Pill("Strážce: $label", tone, big, if (tone == Tone.OK) Icons.Filled.CheckCircle else Icons.Filled.Warning)
}

private fun whenPaid(p: PastPayment?): String {
  p ?: return ""
  val today = LocalDate.now()
  val day =
      when (p.date) {
        today -> "dnes"
        today.minusDays(1) -> "včera"
        else -> "${p.date.dayOfMonth}. ${p.date.monthValue}."
      }
  val time = p.time?.let { " v %d:%02d".format(it.hour, it.minute) } ?: ""
  return day + time
}

// ---------- akce ----------

@Composable
fun AnswerButtons(onAnswer: (VoiceIntent) -> Unit, big: Boolean = true) {
  val s = LocalSemantic.current
  Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
    BigButton(
        "Ano",
        { onAnswer(VoiceIntent.YES) },
        Modifier.weight(1f),
        color = s.ok,
        minHeight = if (big) 88.dp else 64.dp,
        description = "Ano, zaplatit. Potom potvrdíte otiskem prstu.",
    )
    BigButton(
        "Ne",
        { onAnswer(VoiceIntent.NO) },
        Modifier.weight(1f),
        color = s.danger,
        minHeight = if (big) 88.dp else 64.dp,
        description = "Ne, nezaplatit",
    )
  }
}

@Composable
fun WarnedButtons(contactDative: String, onCall: () -> Unit, onReport: () -> Unit, onSms: (() -> Unit)?) {
  Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    BigButton("Zavolat ${contactDative.ifBlank { "blízké osobě" }}", onCall, minHeight = 76.dp)
    SecondaryButton("Nahlásit podvod bance", onReport, color = LocalSemantic.current.danger)
    onSms?.let { SecondaryButton("Poslat SMS ${contactDative.ifBlank { "blízké osobě" }}", it) }
  }
}

// ---------- titulky ----------

@Composable
fun Captions(lines: List<CaptionLine>, userName: String, dark: Boolean = false, big: Boolean = false, last: Int = Int.MAX_VALUE) {
  if (lines.isEmpty()) return
  val base = if (dark) Color.White else MaterialTheme.colorScheme.onSurface
  val muted = if (dark) Color(0xFFCFD8DC) else LocalSemantic.current.muted
  val danger = if (dark) Color(0xFFFF9E91) else LocalSemantic.current.danger
  Column(verticalArrangement = Arrangement.spacedBy(if (big) 14.dp else 8.dp)) {
    if (!dark) SectionTitle("Co zaznělo")
    // Na projektoru jen posledních pár vět – nejnovější musí být vždy vidět.
    for (line in lines.takeLast(last)) {
      val who = if (line.speaker == Speaker.APP) "Druhé oči" else userName.ifBlank { "Vy" }
      val color =
          when {
            line.warning -> danger
            line.speaker == Speaker.USER -> muted
            else -> base
          }
      Text(
          "$who: ${line.text}",
          color = color,
          style = if (big) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.bodyLarge,
      )
    }
  }
}
