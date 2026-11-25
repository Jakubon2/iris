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
import androidx.compose.ui.unit.sp
import cz.druheoci.R

/**
 * Design systém „Druhé oči“ – vlastní značka (ne vizuální identita banky).
 * Klidná petrolejová, teplé neutrální pozadí, sémantické barvy s kontrastem ≥ 4.5:1 (WCAG AA),
 * písmo Atkinson Hyperlegible (Braille Institute, OFL) navržené pro slabozraké.
 */
val Atkinson =
    FontFamily(
        Font(R.font.atkinson_regular, FontWeight.Normal),
        Font(R.font.atkinson_bold, FontWeight.Bold),
        Font(R.font.atkinson_bold, FontWeight.SemiBold),
        Font(R.font.atkinson_bold, FontWeight.ExtraBold),
    )

/** Sémantické barvy mimo Material schéma (Strážce: v pořádku / pozor / nebezpečí). */
@Immutable
data class Semantic(
    val ok: Color,
    val okContainer: Color,
    val warn: Color,
    val warnContainer: Color,
    val danger: Color,
    val dangerContainer: Color,
    val muted: Color,
)

private val LightSemantic =
    Semantic(
        ok = Color(0xFF146B35),
        okContainer = Color(0xFFDDF2E3),
        warn = Color(0xFF7A4300),
        warnContainer = Color(0xFFFCEBD2),
        danger = Color(0xFFA8231A),
        dangerContainer = Color(0xFFFBE1DD),
        muted = Color(0xFF4B5653),
    )

private val DarkSemantic =
    Semantic(
        ok = Color(0xFF8FDDA8),
        okContainer = Color(0xFF173A24),
        warn = Color(0xFFF7C27A),
        warnContainer = Color(0xFF3F2C0F),
        danger = Color(0xFFFFAB9F),
        dangerContainer = Color(0xFF4A1A16),
        muted = Color(0xFFB6C2BE),
    )

private val HighContrastSemantic =
    Semantic(
        ok = Color(0xFF004D1F),
        okContainer = Color.White,
        warn = Color(0xFF4D2A00),
        warnContainer = Color.White,
        danger = Color(0xFF7A0B05),
        dangerContainer = Color.White,
        muted = Color.Black,
    )

private val Light =
    lightColorScheme(
        primary = Color(0xFF0B4F4A),
        onPrimary = Color.White,
        primaryContainer = Color(0xFFCDE8E3),
        onPrimaryContainer = Color(0xFF00201D),
        secondary = Color(0xFF4A635F),
        onSecondary = Color.White,
        secondaryContainer = Color(0xFFDDE8E5),
        onSecondaryContainer = Color(0xFF0C1F1C),
        background = Color(0xFFF8F5F0),
        onBackground = Color(0xFF181C1B),
        surface = Color(0xFFFFFCF8),
        onSurface = Color(0xFF181C1B),
        surfaceVariant = Color(0xFFEDE8E1),
        onSurfaceVariant = Color(0xFF45504D),
        surfaceContainer = Color(0xFFF2EEE8),
        surfaceContainerHigh = Color(0xFFECE7E0),
        outline = Color(0xFF6F7976),
        outlineVariant = Color(0xFFCFC9C1),
        error = Color(0xFFA8231A),
    )

private val Dark =
    darkColorScheme(
        primary = Color(0xFF85D3C9),
        onPrimary = Color(0xFF003733),
        primaryContainer = Color(0xFF0F504A),
        onPrimaryContainer = Color(0xFFCDE8E3),
        secondary = Color(0xFFB1CCC7),
        onSecondary = Color(0xFF1C3531),
        secondaryContainer = Color(0xFF334B47),
        onSecondaryContainer = Color(0xFFCDE8E3),
        background = Color(0xFF111413),
        onBackground = Color(0xFFE2E3E0),
        surface = Color(0xFF161A19),
        onSurface = Color(0xFFE2E3E0),
        surfaceVariant = Color(0xFF2A302E),
        onSurfaceVariant = Color(0xFFC0C8C5),
        surfaceContainer = Color(0xFF1C211F),
        surfaceContainerHigh = Color(0xFF242A28),
        outline = Color(0xFF8A9390),
        outlineVariant = Color(0xFF3F4846),
        error = Color(0xFFFFAB9F),
    )

private val HighContrast =
    lightColorScheme(
        primary = Color(0xFF00302C),
        onPrimary = Color.White,
        primaryContainer = Color(0xFF00302C),
        onPrimaryContainer = Color.White,
        secondary = Color.Black,
        onSecondary = Color.White,
        secondaryContainer = Color(0xFFE0E0E0),
        onSecondaryContainer = Color.Black,
        background = Color.White,
        onBackground = Color.Black,
        surface = Color.White,
        onSurface = Color.Black,
        surfaceVariant = Color(0xFFF0F0F0),
        onSurfaceVariant = Color.Black,
        surfaceContainer = Color(0xFFF5F5F5),
        surfaceContainerHigh = Color(0xFFEBEBEB),
        outline = Color.Black,
        outlineVariant = Color(0xFF555555),
        error = Color(0xFF7A0B05),
    )

val LocalSemantic = staticCompositionLocalOf { LightSemantic }

private fun style(size: TextUnit, weight: FontWeight, line: Float = 1.3f, scale: Float) =
    TextStyle(fontFamily = Atkinson, fontWeight = weight, fontSize = size * scale, lineHeight = size * scale * line)

private fun typography(scale: Float) =
    Typography(
        displayLarge = style(44.sp, FontWeight.Bold, 1.1f, scale),
        displayMedium = style(36.sp, FontWeight.Bold, 1.15f, scale),
        displaySmall = style(30.sp, FontWeight.Bold, 1.2f, scale),
        headlineLarge = style(28.sp, FontWeight.Bold, 1.2f, scale),
        headlineMedium = style(24.sp, FontWeight.Bold, 1.25f, scale),
        headlineSmall = style(21.sp, FontWeight.Bold, 1.25f, scale),
        titleLarge = style(20.sp, FontWeight.Bold, 1.3f, scale),
        titleMedium = style(18.sp, FontWeight.Bold, 1.3f, scale),
        titleSmall = style(16.sp, FontWeight.Bold, 1.3f, scale),
        bodyLarge = style(18.sp, FontWeight.Normal, 1.4f, scale),
        bodyMedium = style(16.sp, FontWeight.Normal, 1.4f, scale),
        bodySmall = style(14.sp, FontWeight.Normal, 1.4f, scale),
        labelLarge = style(17.sp, FontWeight.Bold, 1.2f, scale),
        labelMedium = style(15.sp, FontWeight.Bold, 1.2f, scale),
        labelSmall = style(13.sp, FontWeight.Bold, 1.2f, scale),
    )

private val AppShapes =
    Shapes(
        extraSmall = RoundedCornerShape(8.dp),
        small = RoundedCornerShape(12.dp),
        medium = RoundedCornerShape(18.dp),
        large = RoundedCornerShape(24.dp),
        extraLarge = RoundedCornerShape(32.dp),
    )

@Composable
fun DruheOciTheme(
    largeText: Boolean = false,
    highContrast: Boolean = false,
    dark: Boolean = isSystemInDarkTheme(),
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
  CompositionLocalProvider(LocalSemantic provides semantic) {
    MaterialTheme(
        colorScheme = scheme,
        typography = typography(if (largeText) 1.25f else 1f),
        shapes = AppShapes,
        content = content,
    )
  }
}

/** Projektor (demo režim): vždy tmavé, velké a kontrastní. */
val DemoBackground = Color(0xFF0C1110)
val DemoAccent = Color(0xFF85D3C9)
