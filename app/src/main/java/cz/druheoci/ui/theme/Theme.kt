package cz.druheoci.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import cz.druheoci.R
import cz.druheoci.ui.LocalReduceMotion
import cz.druheoci.ui.systemReduceMotion

/**
 * Design systém Iris (spec `docs/superpowers/specs/2026-11-27-iris-visual-design.md`, mockupy
 * `docs/design/iris/`). Světlý grafit + limetkový akcent (jen výplň nebo na tmavé, nikdy text na světlé),
 * písmo Geist (OFL), nadpisy 500. Kontrasty textu ≥ 4,5:1.
 */
val Geist =
    FontFamily(
        Font(R.font.geist_regular, FontWeight.Normal),
        Font(R.font.geist_medium, FontWeight.Medium),
        Font(R.font.geist_medium, FontWeight.SemiBold),
        Font(R.font.geist_medium, FontWeight.Bold),
        Font(R.font.geist_medium, FontWeight.ExtraBold),
    )

/** Iris tokeny (iris.css). */
object Iris {
  val Ink = Color(0xFF0F1113)
  val Lime = Color(0xFFC6FF1A)
  val LimeText = Color(0xFF4D7A00)
  val Red = Color(0xFFC8241A)
  val Amber = Color(0xFFB54708)
  val Mut = Color(0xFF5C6370)
  val MutOnInverse = Color(0xFFA9AFB8)
  val Fill = Color(0xFFF1F2F4)
  val Bg = Color(0xFFF5F6F8)
  val DarkBg = Color(0xFF0B0C0E)
  val DarkSurface = Color(0xFF17191C)
  val DarkFill = Color(0xFF22252A)
  /** Barvy stavů na tmavé ploše (hero, projektor). */
  val RedOnDark = Color(0xFFFF6B5E)
  val AmberOnDark = Color(0xFFFFB067)
}

/** Sémantické barvy mimo Material schéma. */
@Immutable
data class Semantic(
    val ok: Color,
    val okContainer: Color,
    val warn: Color,
    val warnContainer: Color,
    val danger: Color,
    val dangerContainer: Color,
    val muted: Color,
    /** Limetka – jen výplň nebo na tmavé. */
    val accent: Color = Iris.Lime,
    val onAccent: Color = Iris.Ink,
    /** Tmavé plochy: karta Iris, hero, shrnutí. */
    val inverse: Color = Iris.Ink,
    val onInverse: Color = Color.White,
    val mutedOnInverse: Color = Iris.MutOnInverse,
    val line: Color = Color(0xFFE6E8EB),
    val highContrast: Boolean = false,
)

private val LightSemantic =
    Semantic(
        ok = Iris.LimeText,
        okContainer = Iris.Ink,
        warn = Iris.Amber,
        warnContainer = Color(0xFFFEF0E1),
        danger = Iris.Red,
        dangerContainer = Color(0xFFFBE9E7),
        muted = Iris.Mut,
    )

private val DarkSemantic =
    Semantic(
        ok = Iris.Lime,
        okContainer = Iris.DarkFill,
        warn = Iris.AmberOnDark,
        warnContainer = Color(0xFF3A2510),
        danger = Iris.RedOnDark,
        dangerContainer = Color(0xFF3A1714),
        muted = Color(0xFFA3A9B2),
        inverse = Iris.DarkSurface,
        line = Color(0xFF26292E),
    )

private val HighContrastSemantic =
    Semantic(
        ok = Color(0xFF355500),
        okContainer = Iris.Ink,
        warn = Color(0xFF8A3405),
        warnContainer = Color(0xFFFEF0E1),
        danger = Color(0xFFA3160D),
        dangerContainer = Color(0xFFFBE9E7),
        muted = Color(0xFF2E333A),
        mutedOnInverse = Color(0xFFE1E4E8),
        line = Color(0xFF8C939C),
        highContrast = true,
    )

private val Light =
    lightColorScheme(
        primary = Iris.Ink,
        onPrimary = Color.White,
        primaryContainer = Iris.Lime,
        onPrimaryContainer = Iris.Ink,
        secondary = Iris.Mut,
        onSecondary = Color.White,
        secondaryContainer = Iris.Fill,
        onSecondaryContainer = Iris.Ink,
        tertiary = Iris.LimeText,
        background = Iris.Bg,
        onBackground = Iris.Ink,
        surface = Color.White,
        onSurface = Iris.Ink,
        surfaceVariant = Iris.Fill,
        onSurfaceVariant = Iris.Mut,
        surfaceContainerLowest = Color.White,
        surfaceContainerLow = Color.White,
        surfaceContainer = Color.White,
        surfaceContainerHigh = Iris.Fill,
        surfaceContainerHighest = Iris.Fill,
        outline = Color(0xFFD5D9DE),
        outlineVariant = Color(0xFFE6E8EB),
        error = Iris.Red,
        errorContainer = Color(0xFFFBE9E7),
        inverseSurface = Iris.Ink,
        inverseOnSurface = Color.White,
    )

private val Dark =
    darkColorScheme(
        primary = Color(0xFFF2F3F5),
        onPrimary = Iris.DarkBg,
        primaryContainer = Iris.Lime,
        onPrimaryContainer = Iris.Ink,
        secondary = Color(0xFFA3A9B2),
        onSecondary = Iris.DarkBg,
        secondaryContainer = Iris.DarkFill,
        onSecondaryContainer = Color(0xFFF2F3F5),
        tertiary = Iris.Lime,
        background = Iris.DarkBg,
        onBackground = Color(0xFFF2F3F5),
        surface = Iris.DarkSurface,
        onSurface = Color(0xFFF2F3F5),
        surfaceVariant = Iris.DarkFill,
        onSurfaceVariant = Color(0xFFA3A9B2),
        surfaceContainerLowest = Iris.DarkBg,
        surfaceContainerLow = Iris.DarkSurface,
        surfaceContainer = Iris.DarkSurface,
        surfaceContainerHigh = Iris.DarkFill,
        surfaceContainerHighest = Iris.DarkFill,
        outline = Color(0xFF3A3E44),
        outlineVariant = Color(0xFF26292E),
        error = Iris.RedOnDark,
        errorContainer = Color(0xFF3A1714),
        inverseSurface = Iris.DarkSurface,
        inverseOnSurface = Color.White,
    )

private val HighContrast =
    lightColorScheme(
        primary = Iris.Ink,
        onPrimary = Color.White,
        primaryContainer = Iris.Lime,
        onPrimaryContainer = Iris.Ink,
        secondary = Color(0xFF2E333A),
        onSecondary = Color.White,
        secondaryContainer = Iris.Fill,
        onSecondaryContainer = Iris.Ink,
        tertiary = Color(0xFF355500),
        background = Iris.Bg,
        onBackground = Iris.Ink,
        surface = Color.White,
        onSurface = Iris.Ink,
        surfaceVariant = Iris.Fill,
        onSurfaceVariant = Color(0xFF2E333A),
        surfaceContainerLowest = Color.White,
        surfaceContainerLow = Color.White,
        surfaceContainer = Color.White,
        surfaceContainerHigh = Iris.Fill,
        surfaceContainerHighest = Iris.Fill,
        outline = Iris.Ink,
        outlineVariant = Color(0xFF8C939C),
        error = Color(0xFFA3160D),
        errorContainer = Color(0xFFFBE9E7),
        inverseSurface = Iris.Ink,
        inverseOnSurface = Color.White,
    )

val LocalSemantic = staticCompositionLocalOf { LightSemantic }

private fun style(size: TextUnit, weight: FontWeight, line: Float, tracking: Float, scale: Float) =
    TextStyle(
        fontFamily = Geist,
        fontWeight = weight,
        fontSize = size * scale,
        lineHeight = size * scale * line,
        letterSpacing = tracking.em,
        fontFeatureSettings = "tnum",
    )

private fun typography(scale: Float) =
    Typography(
        displayLarge = style(40.sp, FontWeight.Medium, 1.05f, -0.035f, scale),
        displayMedium = style(34.sp, FontWeight.Medium, 1.05f, -0.035f, scale),
        displaySmall = style(30.sp, FontWeight.Medium, 1.05f, -0.03f, scale),
        headlineLarge = style(28.sp, FontWeight.Medium, 1.15f, -0.03f, scale),
        headlineMedium = style(22.sp, FontWeight.Medium, 1.2f, -0.02f, scale),
        headlineSmall = style(20.sp, FontWeight.Medium, 1.25f, -0.02f, scale),
        titleLarge = style(18.sp, FontWeight.Medium, 1.3f, -0.015f, scale),
        titleMedium = style(15.sp, FontWeight.Medium, 1.3f, 0f, scale),
        titleSmall = style(14.sp, FontWeight.Medium, 1.3f, 0f, scale),
        bodyLarge = style(15.sp, FontWeight.Normal, 1.45f, 0f, scale),
        bodyMedium = style(14.sp, FontWeight.Normal, 1.45f, 0f, scale),
        bodySmall = style(12.sp, FontWeight.Normal, 1.4f, 0f, scale),
        labelLarge = style(15.sp, FontWeight.Medium, 1.2f, 0f, scale),
        labelMedium = style(13.sp, FontWeight.Medium, 1.2f, 0f, scale),
        labelSmall = style(11.sp, FontWeight.Medium, 1.2f, 0f, scale),
    )

val AppShapes =
    Shapes(
        extraSmall = RoundedCornerShape(6.dp),
        small = RoundedCornerShape(8.dp),
        medium = RoundedCornerShape(12.dp),
        large = RoundedCornerShape(12.dp),
        extraLarge = RoundedCornerShape(12.dp),
    )

@Composable
fun IrisTheme(
    largeText: Boolean = false,
    highContrast: Boolean = false,
    // Iris je světlá aplikace (design spec) – systémový tmavý režim se nepřebírá. Tmavý je jen projektor (DemoScreen).
    dark: Boolean = false,
    content: @Composable () -> Unit,
) {
  val scheme: ColorScheme =
      when {
        highContrast -> HighContrast
        dark -> Dark
        else -> Light
      }
  val semantic =
      when {
        highContrast -> HighContrastSemantic
        dark -> DarkSemantic
        else -> LightSemantic
      }
  // Omezený pohyb (spec §6, §9): systémové „Odstranit animace“, nebo true shora (snímky).
  val systemReduce = systemReduceMotion()
  CompositionLocalProvider(
      LocalSemantic provides semantic,
      LocalReduceMotion provides (LocalReduceMotion.current || systemReduce),
  ) {
    MaterialTheme(
        colorScheme = scheme,
        typography = typography(if (largeText) 1.25f else 1f),
        shapes = AppShapes,
        content = content,
    )
  }
}

/** Projektor (demo režim): tmavé plátno, limetkový akcent. */
val DemoBackground = Iris.Ink
val DemoAccent = Iris.Lime
