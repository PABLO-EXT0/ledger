package com.daygroups.app.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.daygroups.app.R

/** The wall behind everything. */
val Ink = Color.Black

/** Sheets, dialogs and menus: just light enough to stand off the wall. */
val Raised = Color(0xFF101013)

/** The colours of one part of the app: [text] on [card], and [accent] for what can be done next. */
@Immutable
data class Palette(
    val card: Color, val text: Color,
    /** Lines, fields and keys. */
    val tint: Color,
    /** Fill of the secondary buttons. */
    val soft: Color,
    val accent: Color, val onAccent: Color,
    val warn: Color, val error: Color, val good: Color,
    val secondary: Color = lerp(text, card, 0.14f),
    val muted: Color = lerp(text, card, 0.22f)
) {
    /** On the accent colour: what a main button or a finished item looks like. */
    fun inverse(): Palette = on(accent, onAccent)

    /** On white: what a picked choice looks like. */
    fun picked(): Palette = on(text, card)

    private fun on(back: Color, front: Color) = Palette(
        back, front, lerp(back, front, 0.16f), lerp(back, front, 0.16f), front, back,
        Color(0xFF5A2300), Color(0xFF6E0500), Color(0xFF063A14)
    )
}

private fun palette(accent: Long, onAccent: Long) = Palette(
    card = Ink, text = Color.White, tint = Color(0xFF2A2A32), soft = Color(0xFF1B1B20),
    accent = Color(accent), onAccent = Color(onAccent),
    warn = Color(0xFFFFC46B), error = Color(0xFFFF9C8A), good = Color(0xFF7BE3AE),
    secondary = Color(0xFFA8A8B4), muted = Color(0xFFA8A8B4)
)

/** The four parts of the app: the colour of the buttons, and the purer [light] of the dots. */
enum class Area(val title: String, val colors: Palette, val light: Color) {
    ALARMS("Alarms", palette(0xFFFF7A3D, 0xFF2E0F00), Color(0xFFFF7A3D)),
    ROUTINE("Routine", palette(0xFFFF6EA9, 0xFF3D0420), Color(0xFFFF5C9E)),
    MONEY("Money", palette(0xFF46E296, 0xFF00301A), Color(0xFF46E296)),
    TIMER("Timer", palette(0xFF6FB4FF, 0xFF001C42), Color(0xFF56A8FF))
}

val LocalPalette = staticCompositionLocalOf { Area.ALARMS.colors }

/** The current area's colours by role. Screens use these or MaterialTheme.colorScheme, never literals. */
object DgColors {
    val Background: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.card
    val Text: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.text
    val Secondary: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.secondary
    val Muted: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.muted
    val Tint: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.tint
    val Soft: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.soft
    val Accent: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.accent
    val OnAccent: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.onAccent
    val Warn: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.warn
    val Error: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.error
    val Good: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.good
}

private fun scheme(p: Palette): ColorScheme = darkColorScheme(
    primary = p.accent, onPrimary = p.onAccent, primaryContainer = p.accent, onPrimaryContainer = p.onAccent, inversePrimary = p.accent,
    secondary = p.accent, onSecondary = p.onAccent, secondaryContainer = p.accent, onSecondaryContainer = p.onAccent,
    tertiary = p.accent, onTertiary = p.onAccent, tertiaryContainer = p.accent, onTertiaryContainer = p.onAccent,
    background = p.card, onBackground = p.text, surface = p.card, onSurface = p.text,
    surfaceVariant = p.tint, onSurfaceVariant = p.secondary, surfaceTint = p.card,
    inverseSurface = Color.White, inverseOnSurface = Ink,
    surfaceContainerLowest = Raised, surfaceContainerLow = Raised, surfaceContainer = Raised,
    surfaceContainerHigh = Raised, surfaceContainerHighest = p.tint,
    outline = p.muted, outlineVariant = p.tint,
    error = p.error, onError = p.card, errorContainer = p.tint, onErrorContainer = p.error,
    scrim = Color.Black
)

private val DgShapes = Shapes(
    extraSmall = RoundedCornerShape(14.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(26.dp)
)

/** Sofia Sans: everything that is read. */
val Body = FontFamily(
    Font(R.font.sofia_sans_medium, FontWeight.Medium),
    Font(R.font.sofia_sans_semibold, FontWeight.SemiBold),
    Font(R.font.sofia_sans_bold, FontWeight.Bold)
)

/** Its narrower cut: times, sums and counts. The dots are drawn from this one too. */
val Numerals = FontFamily(Font(R.font.sofia_sans_semi_condensed_bold, FontWeight.Bold))

private fun numerals(size: Int) = TextStyle(
    fontFamily = Numerals, fontWeight = FontWeight.Bold, fontSize = size.sp, lineHeight = (size * 1.08f).sp, fontFeatureSettings = "tnum"
)

private fun body(size: Int, weight: FontWeight) = TextStyle(
    fontFamily = Body, fontWeight = weight, fontSize = size.sp, lineHeight = (size * 1.28f).sp, fontFeatureSettings = "tnum"
)

private val DgType = Typography(
    displayLarge = numerals(120),
    displayMedium = numerals(72),
    displaySmall = numerals(40),
    headlineLarge = numerals(36),
    headlineMedium = numerals(32),
    headlineSmall = body(22, FontWeight.Bold),
    titleLarge = body(21, FontWeight.Bold),
    titleMedium = body(18, FontWeight.Bold),
    titleSmall = body(17, FontWeight.Bold),
    bodyLarge = body(17, FontWeight.Medium),
    bodyMedium = body(16, FontWeight.Medium),
    bodySmall = body(15, FontWeight.Medium),
    labelLarge = body(16, FontWeight.Bold),
    labelMedium = body(15, FontWeight.Bold),
    labelSmall = body(14, FontWeight.Bold)
)

/** Paints [content] in [palette]. */
@Composable
fun CardTheme(palette: Palette, content: @Composable () -> Unit) {
    val colors = remember(palette) { scheme(palette) }
    CompositionLocalProvider(LocalPalette provides palette) {
        MaterialTheme(colorScheme = colors, shapes = DgShapes, typography = DgType) {
            CompositionLocalProvider(
                LocalContentColor provides palette.text,
                LocalTextStyle provides DgType.bodyLarge,
                content = content
            )
        }
    }
}

/** Puts [content] on the accent colour while [on]. */
@Composable
fun Inverted(on: Boolean = true, content: @Composable () -> Unit) {
    val p = LocalPalette.current
    CardTheme(if (on) remember(p) { p.inverse() } else p, content)
}

/** Puts [content] on white while [on]. */
@Composable
fun Picked(on: Boolean, content: @Composable () -> Unit) {
    val p = LocalPalette.current
    CardTheme(if (on) remember(p) { p.picked() } else p, content)
}
