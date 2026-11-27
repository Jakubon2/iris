package cz.druheoci.ui.activity

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import cz.druheoci.ui.theme.LocalSemantic
import kotlin.math.hypot
import kotlin.math.max

/*
 * Stavební prvky Iris pro Aktivitu a Nastavení (mockupy docs/design/iris/05-aktivita.html, 06-nastaveni.html).
 * Jen tokeny z Theme.kt – žádné barvy natvrdo.
 */

/** Ikona: buď Material vektor (core), nebo `res/drawable/ic_act_*`. */
sealed interface Glyph {
  data class Vector(val v: ImageVector) : Glyph
  data class Res(@DrawableRes val id: Int) : Glyph
}

@Composable
internal fun GlyphIcon(g: Glyph, tint: Color, size: Dp = 20.dp) {
  when (g) {
    is Glyph.Vector -> Icon(g.v, contentDescription = null, tint = tint, modifier = Modifier.size(size))
    is Glyph.Res -> Icon(painterResource(g.id), contentDescription = null, tint = tint, modifier = Modifier.size(size))
  }
}

/**
 * Motiv soustředných kruhů (spec §6) z jednoho bodu: záře + kruhy po kroku až k nejvzdálenějšímu rohu.
 * [cx], [cy] jsou zlomky šířky/výšky (může být mimo plochu, např. 1.08 / −0.14).
 */
internal fun Modifier.irisRings(cx: Float, cy: Float, step: Dp, line: Color, glow: Color, glowAlpha: Float = 0.42f): Modifier =
    drawBehind {
      val c = Offset(size.width * cx, size.height * cy)
      val far =
          max(
              max(hypot(c.x, c.y), hypot(size.width - c.x, c.y)),
              max(hypot(c.x, size.height - c.y), hypot(size.width - c.x, size.height - c.y)),
          )
      drawCircle(
          Brush.radialGradient(
              0f to glow.copy(alpha = glowAlpha),
              0.32f to glow.copy(alpha = glowAlpha * 0.29f),
              0.58f to glow.copy(alpha = 0f),
              center = c,
              radius = far,
          ),
          radius = far,
          center = c,
      )
      val stepPx = step.toPx()
      val stroke = Stroke(1.dp.toPx())
      var r = stepPx
      while (r < far) {
        drawCircle(line, radius = r, center = c, style = stroke)
        r += stepPx
      }
    }

/** Nadpis obrazovky (`.h1`). */
@Composable
internal fun ScreenTitle(text: String) {
  Text(
      text,
      style = MaterialTheme.typography.headlineLarge,
      color = MaterialTheme.colorScheme.onBackground,
      modifier = Modifier.padding(top = 22.dp, bottom = 20.dp).semantics { heading() },
  )
}

/** Nadpis skupiny (`.grp`). */
@Composable
internal fun GroupLabel(text: String, modifier: Modifier = Modifier) {
  Text(
      text,
      style = MaterialTheme.typography.labelMedium,
      color = LocalSemantic.current.muted,
      modifier = modifier.padding(top = 24.dp, bottom = 10.dp).semantics { heading() },
  )
}

/** Bílá karta seznamu (`.list`); ve vysokém kontrastu s obrysem 1,5 dp. */
@Composable
internal fun ListCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
  val s = LocalSemantic.current
  val shape = MaterialTheme.shapes.medium
  var m = modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface, shape)
  if (s.highContrast) m = m.border(1.5.dp, s.line, shape)
  Column(m, content = content)
}

/** Oddělovač mezi řádky (`.it + .it`), od okraje 16 dp. */
@Composable
internal fun RowDivider(inset: Dp = 0.dp) {
  HorizontalDivider(Modifier.padding(start = inset), thickness = 1.dp, color = LocalSemantic.current.line)
}

/** Seznam řádků s oddělovači. */
@Composable
internal fun <T> DividedList(items: List<T>, modifier: Modifier = Modifier, row: @Composable (T) -> Unit) {
  ListCard(modifier) {
    items.forEachIndexed { i, it ->
      if (i > 0) RowDivider()
      row(it)
    }
  }
}

/** Čtvercová ikona v řádku (`.ico`, 36 dp, zaoblení 8). */
@Composable
internal fun IconSquare(glyph: Glyph?, letter: String? = null, bg: Color? = null, tint: Color? = null) {
  Box(
      Modifier.size(36.dp).background(bg ?: MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.shapes.small),
      contentAlignment = Alignment.Center,
  ) {
    val t = tint ?: MaterialTheme.colorScheme.onSurface
    when {
      glyph != null -> GlyphIcon(glyph, t, 19.dp)
      letter != null -> Text(letter, style = MaterialTheme.typography.titleMedium, color = t)
    }
  }
}

/** Štítek (`.badge`). */
@Composable
internal fun Badge(text: String, bg: Color, fg: Color, glyph: Glyph? = null) {
  Row(
      Modifier.heightIn(min = 24.dp).background(bg, MaterialTheme.shapes.extraSmall).padding(horizontal = 9.dp, vertical = 3.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(5.dp),
  ) {
    glyph?.let { GlyphIcon(it, fg, 15.dp) }
    Text(text, style = MaterialTheme.typography.bodySmall.copy(fontWeight = MaterialTheme.typography.labelMedium.fontWeight), color = fg)
  }
}

/**
 * Stavový znak s kruhy (`.emb`): kruh 60 dp, kolem dva kroužky v barvě znaku (22 % a 10 %).
 * Jediný zdroj kruhů na obrazovce detailu.
 */
@Composable
internal fun Emblem(glyph: Glyph, bg: Color, fg: Color, size: Dp = 60.dp) {
  val ring1 = size / 5f
  val ring2 = size * 25f / 60f
  Box(
      Modifier.size(size + ring2 * 2).drawBehind {
        val c = center
        val base = size.toPx() / 2
        drawCircle(fg.copy(alpha = 0.22f), radius = base + ring1.toPx(), center = c, style = Stroke(1.dp.toPx()))
        drawCircle(fg.copy(alpha = 0.10f), radius = base + ring2.toPx(), center = c, style = Stroke(1.dp.toPx()))
      },
      contentAlignment = Alignment.Center,
  ) {
    Box(Modifier.size(size).background(bg, CircleShape), contentAlignment = Alignment.Center) {
      GlyphIcon(glyph, fg, size * 28f / 60f)
    }
  }
}

/** Horní lišta podobrazovky (`.topbar`): šipka zpět + název. */
@Composable
internal fun SubTopBar(title: String, onBack: () -> Unit) {
  Row(Modifier.fillMaxWidth().height(56.dp).offset(x = (-12).dp), verticalAlignment = Alignment.CenterVertically) {
    IconButton(onClick = onBack) {
      Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Zpět", tint = MaterialTheme.colorScheme.onBackground)
    }
    Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onBackground, modifier = Modifier.semantics { heading() })
  }
}

/** Přepínač Iris (`.tg`): 42 × 26, zaoblení 8; zapnuto = grafit s limetkovým jezdcem. Jen kresba, bez vlastní obsluhy. */
@Composable
internal fun IrisSwitch(on: Boolean) {
  val s = LocalSemantic.current
  val track = if (on) MaterialTheme.colorScheme.primary else s.line
  val knob = if (on) s.accent else MaterialTheme.colorScheme.surface
  Box(
      Modifier.width(42.dp).height(26.dp).background(track, MaterialTheme.shapes.small).let {
        if (!on && s.highContrast) it.border(1.dp, MaterialTheme.colorScheme.outline, MaterialTheme.shapes.small) else it
      },
      contentAlignment = if (on) Alignment.CenterEnd else Alignment.CenterStart,
  ) {
    Box(Modifier.padding(4.dp).size(18.dp).background(knob, RoundedCornerShape(5.dp)))
  }
}

/**
 * Řádek nastavení (`.set`): ikona, název, věta vysvětlení, vpravo [trailing].
 * S [onClick] je celý řádek klikací (min. 48 dp).
 */
@Composable
internal fun SetRow(
    title: String,
    hint: String? = null,
    glyph: Glyph? = null,
    onClick: (() -> Unit)? = null,
    role: Role? = Role.Button,
    trailing: @Composable RowScope.() -> Unit = {},
) {
  val base = Modifier.fillMaxWidth().defaultMinSize(minHeight = 56.dp)
  Row(
      (if (onClick != null) base.clickable(role = role, onClick = onClick) else base)
          .semantics(mergeDescendants = true) {}
          .padding(horizontal = 16.dp, vertical = 14.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    glyph?.let { GlyphIcon(it, MaterialTheme.colorScheme.onSurface, 21.dp) }
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
      Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
      hint?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = LocalSemantic.current.muted) }
    }
    trailing()
  }
}

/** Řádek s přepínačem; celý řádek je `toggleable` (TalkBack: přepínač, zapnuto/vypnuto). */
@Composable
internal fun SwitchRow(title: String, value: Boolean, hint: String? = null, glyph: Glyph? = null, onChange: (Boolean) -> Unit) {
  Row(
      Modifier.fillMaxWidth()
          .defaultMinSize(minHeight = 56.dp)
          .toggleable(value = value, role = Role.Switch, onValueChange = onChange)
          .padding(horizontal = 16.dp, vertical = 14.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    glyph?.let { GlyphIcon(it, MaterialTheme.colorScheme.onSurface, 21.dp) }
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
      Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
      hint?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = LocalSemantic.current.muted) }
    }
    IrisSwitch(value)
  }
}

/** Řádek s volbou (radio) pro výběry v „Pro vývojáře“. */
@Composable
internal fun RadioRow(title: String, selected: Boolean, onClick: () -> Unit) {
  val s = LocalSemantic.current
  Row(
      Modifier.fillMaxWidth()
          .defaultMinSize(minHeight = 52.dp)
          .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
          .padding(horizontal = 16.dp, vertical = 12.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    val ring = if (selected) MaterialTheme.colorScheme.onSurface else s.muted
    Box(Modifier.size(20.dp).border(1.5.dp, ring, CircleShape), contentAlignment = Alignment.Center) {
      if (selected) Box(Modifier.size(10.dp).background(ring, CircleShape))
    }
    Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
  }
}

/** Segmentový přepínač (`.seg`). */
@Composable
internal fun <T> Segmented(options: List<T>, selected: T?, label: (T) -> String, enabled: Boolean = true, onSelect: (T) -> Unit) {
  val s = LocalSemantic.current
  Row(
      Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.shapes.small).padding(3.dp),
      horizontalArrangement = Arrangement.spacedBy(3.dp),
  ) {
    options.forEach { o ->
      val on = o == selected
      Box(
          Modifier.weight(1f)
              .defaultMinSize(minHeight = 44.dp)
              .let { if (on) it.background(MaterialTheme.colorScheme.surface, RoundedCornerShape(6.dp)) else it }
              .let { if (on && s.highContrast) it.border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(6.dp)) else it }
              .selectable(selected = on, enabled = enabled, role = Role.RadioButton) { onSelect(o) }
              .padding(horizontal = 4.dp, vertical = 6.dp),
          contentAlignment = Alignment.Center,
      ) {
        Text(
            label(o),
            style = MaterialTheme.typography.labelMedium,
            color = if (on) MaterialTheme.colorScheme.onSurface else s.muted,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
      }
    }
  }
}

/** Čip filtru (`.chip`): vybraný grafitový. */
@Composable
internal fun FilterChipIris(text: String, selected: Boolean, onClick: () -> Unit) {
  val s = LocalSemantic.current
  val shape = MaterialTheme.shapes.small
  val bg = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface
  val fg = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
  Box(
      Modifier.defaultMinSize(minHeight = 48.dp).selectable(selected = selected, role = Role.Tab, onClick = onClick),
      contentAlignment = Alignment.Center,
  ) {
    Box(
        Modifier.heightIn(min = 32.dp)
            .background(bg, shape)
            .border(1.dp, if (selected) bg else if (s.highContrast) MaterialTheme.colorScheme.outline else s.line, shape)
            .padding(horizontal = 13.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
      Text(text, style = MaterialTheme.typography.labelMedium, color = fg)
    }
  }
}
