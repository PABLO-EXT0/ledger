@file:OptIn(ExperimentalTextApi::class)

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
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.daygroups.app.R
import java.time.LocalTime

/** What is behind the cards. */
val Ink = Color(0xFF17120B)
private val Cream = Color(0xFFFFF6E3)

/** The colours of one card: [card] behind, [text] on it, [tint] for controls and lines. */
@Immutable
data class Palette(
    val card: Color, val text: Color, val tint: Color,
    /** Fill of the secondary buttons; the tint, except where the tint is also the card's fill level. */
    val soft: Color,
    val warn: Color, val error: Color, val good: Color
) {
    val secondary = lerp(text, card, 0.14f)
    val muted = lerp(text, card, 0.22f)

    /** Card and text swapped: what a picked or finished item looks like. */
    fun inverse(): Palette {
        val status = if (card.isLight) OnDark else OnLight
        return Palette(text, card, lerp(text, card, 0.2f), lerp(text, card, 0.2f), status.first, status.second, status.third)
    }
}

private val Color.isLight get() = red * 0.299f + green * 0.587f + blue * 0.114f > 0.5f

/** Warning, error and good news, readable on every light card and on every dark one. */
private val OnLight = Triple(Color(0xFF5A2300), Color(0xFF6E0500), Color(0xFF063A14))
private val OnDark = Triple(Color(0xFFFFC46B), Color(0xFFFFA796), Color(0xFFA5E0A0))

private fun palette(card: Long, text: Long, tint: Long, soft: Long = tint): Palette {
    val c = Color(card)
    val status = if (c.isLight) OnLight else OnDark
    return Palette(c, Color(text), Color(tint), Color(soft), status.first, status.second, status.third)
}

/** The four parts of the app, each a card of its own colour. */
enum class Area(val title: String, private val day: Palette, private val night: Palette) {
    ALARMS("Alarms", palette(0xFFFFC52E, 0xFF17120B, 0xFFFFDC7D), palette(0xFF2B2004, 0xFFFFC52E, 0xFF463506)),
    ROUTINE("Routine", palette(0xFF9FD4F2, 0xFF0C1C2A, 0xFFC8E7F8), palette(0xFF0D2230, 0xFF9FD4F2, 0xFF17374B)),
    MONEY("Money", palette(0xFFFF7F5C, 0xFF22090A, 0xFFFFAB92), palette(0xFF33120A, 0xFFFF9476, 0xFF511F13)),
    TIMER("Timer", palette(0xFFF4ECDB, 0xFF17120B, 0xFFDDD0B5, 0xFFCDBD9B), palette(0xFF25211A, 0xFFE6DCC6, 0xFF3B352A, 0xFF4E4637));

    fun colors(atNight: Boolean) = if (atNight) night else day
}

/** The cards go dark from 9 PM until 5:30 AM. */
fun isNight(t: LocalTime): Boolean = t < LocalTime.of(5, 30) || t >= LocalTime.of(21, 0)

val LocalPalette = staticCompositionLocalOf { Area.ALARMS.colors(false) }

/** The current card's colours by role. Screens use these or MaterialTheme.colorScheme, never literals. */
object DgColors {
    val Background: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.card
    val Text: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.text
    val Secondary: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.secondary
    val Muted: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.muted
    val Tint: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.tint
    val Soft: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.soft
    val Warn: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.warn
    val Error: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.error
    val Good: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.good
}

private fun scheme(p: Palette): ColorScheme = darkColorScheme(
    primary = p.text, onPrimary = p.card, primaryContainer = p.text, onPrimaryContainer = p.card, inversePrimary = p.tint,
    secondary = p.text, onSecondary = p.card, secondaryContainer = p.text, onSecondaryContainer = p.card,
    tertiary = p.text, onTertiary = p.card, tertiaryContainer = p.text, onTertiaryContainer = p.card,
    background = p.card, onBackground = p.text, surface = p.card, onSurface = p.text,
    surfaceVariant = p.tint, onSurfaceVariant = p.secondary, surfaceTint = p.card,
    inverseSurface = Ink, inverseOnSurface = Cream,
    surfaceContainerLowest = p.card, surfaceContainerLow = p.card, surfaceContainer = p.card,
    surfaceContainerHigh = p.card, surfaceContainerHighest = p.tint,
    outline = p.muted, outlineVariant = p.tint,
    error = p.error, onError = p.card, errorContainer = p.tint, onErrorContainer = p.error,
    scrim = Color.Black
)

private val DgShapes = Shapes(
    extraSmall = RoundedCornerShape(14.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(26.dp)
)

private fun archivo(weight: Int, width: Float, asWeight: FontWeight = FontWeight(weight)) = Font(
    R.font.archivo, asWeight,
    variationSettings = FontVariation.Settings(FontVariation.weight(weight), FontVariation.width(width))
)

/** Archivo at its normal width: everything that is read. */
val Body = FontFamily(archivo(500, 100f), archivo(600, 100f), archivo(700, 100f), archivo(800, 100f))

/** Archivo at its narrowest and heaviest: times, sums and counts. */
val Poster = FontFamily(archivo(900, 62f))

/** Section headings, between the two. */
private val Heading = FontFamily(archivo(800, 88f))

private fun poster(size: Int) = TextStyle(
    fontFamily = Poster, fontWeight = FontWeight.Black, fontSize = size.sp, lineHeight = (size * 1.08f).sp,
    letterSpacing = (-0.02).em, fontFeatureSettings = "tnum"
)

private fun heading(size: Int) = TextStyle(
    fontFamily = Heading, fontWeight = FontWeight.ExtraBold, fontSize = size.sp, lineHeight = (size * 1.15f).sp,
    letterSpacing = (-0.015).em
)

private fun body(size: Int, weight: FontWeight) = TextStyle(
    fontFamily = Body, fontWeight = weight, fontSize = size.sp, lineHeight = (size * 1.3f).sp, fontFeatureSettings = "tnum"
)

private val DgType = Typography(
    displayLarge = poster(120),
    displayMedium = poster(72),
    displaySmall = poster(40),
    headlineLarge = poster(36),
    headlineMedium = poster(32),
    headlineSmall = heading(23),
    titleLarge = heading(25),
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

/** Swaps card and text colour for [content] while [on]. */
@Composable
fun Inverted(on: Boolean = true, content: @Composable () -> Unit) {
    val p = LocalPalette.current
    CardTheme(if (on) remember(p) { p.inverse() } else p, content)
}
