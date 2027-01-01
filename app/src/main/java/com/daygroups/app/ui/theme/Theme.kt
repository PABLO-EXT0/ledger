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
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.daygroups.app.R

/** What lies behind everything: the flat ground of the current area. */
val Ink: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.card

/** Sheets, dialogs and menus: the same ground, just far enough from it to stand off. */
val Raised: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.raised

/** The colours of a piece of gel and of what it does to the ground, as in jelly-skins.js. */
@Immutable
data class Gel(
    val ground: Color, val deep: Color, val body: Color, val glow: Color, val lite: Color, val shade: Color, val spot: Color,
    /** Lit from inside, with a halo in place of a shadow. */
    val lamp: Boolean = false, val wet: Float = 0.95f,
    /** The Classic look: no gel, one plain fill of [body]. */
    val flat: Boolean = false
)

/** The colours of one part of the app: [text] on [card], and [accent] for what can be done next. */
@Immutable
data class Palette(
    val card: Color, val text: Color,
    /** Lines, fields and keys. */
    val tint: Color,
    /** Body of the secondary buttons. */
    val soft: Color,
    val accent: Color, val onAccent: Color,
    val warn: Color, val error: Color, val good: Color,
    val secondary: Color, val muted: Color,
    val raised: Color,
    /** The numbers, the main buttons, the other buttons, and hollows pressed into the ground. */
    val gel: Gel, val strong: Gel, val mild: Gel, val hollow: Gel,
    /** Flat controls: the Classic look, and Sand which is built on it. */
    val classic: Boolean = false,
    /** Belongs to the Sand look. */
    val sand: Boolean = false
) {
    /** On a gummy of the main colour: what a main button, a picked choice or a finished item looks like. */
    fun inverse(): Palette {
        if (classic) return classicOn(accent, onAccent).copy(sand = sand)
        val back = strong.body
        val front = onAccent
        return copy(
            card = back, text = front, tint = lerp(back, front, 0.08f), soft = lerp(back, front, 0.08f), accent = front, onAccent = back,
            warn = front, error = front, good = front, secondary = front, muted = front, raised = back
        )
    }
}

private fun plain(c: Color) = Gel(c, c, c, c, c, c, c, flat = true)

/** A palette of the Classic look: [soft] fills the secondary buttons, [accent] what can be done next. */
private fun classic(
    card: Color, text: Color, tint: Color, soft: Color, accent: Color, onAccent: Color,
    warn: Color, error: Color, good: Color, secondary: Color, muted: Color, raised: Color
) = Palette(
    card, text, tint, soft, accent, onAccent, warn, error, good, secondary, muted, raised,
    gel = plain(accent), strong = plain(accent), mild = plain(soft), hollow = plain(tint), classic = true
)

/** What stands on a [back] of the accent colour. */
private fun classicOn(back: Color, front: Color): Palette {
    val tint = lerp(back, front, 0.16f)
    return classic(
        back, front, tint, tint, front, back, Color(0xFF5A2300), Color(0xFF6E0500), Color(0xFF063A14),
        lerp(front, back, 0.14f), lerp(front, back, 0.22f), back
    // What is picked or done lays its own strong piece inside these colours: that has to stay the ground itself.
    ).copy(gel = plain(back), strong = plain(back))
}

private fun classicArea(accent: Long, onAccent: Long) = classic(
    card = Color.Black, text = Color.White, tint = Color(0xFF2A2A32), soft = Color(0xFF1B1B20),
    accent = Color(accent), onAccent = Color(onAccent),
    warn = Color(0xFFFFC46B), error = Color(0xFFFF9C8A), good = Color(0xFF7BE3AE),
    secondary = Color(0xFFA8A8B4), muted = Color(0xFFA8A8B4), raised = Color(0xFF101013)
)

private fun sandArea(accent: Long, onAccent: Long) = classic(
    card = Color(0xFF14100D), text = Color(0xFFF8F1E6), tint = Color(0xFF342C25), soft = Color(0xFF282119),
    accent = Color(accent), onAccent = Color(onAccent),
    warn = Color(0xFFFFC46B), error = Color(0xFFFF9C8A), good = Color(0xFF86DC8B),
    secondary = Color(0xFFBDB2A2), muted = Color(0xFFBDB2A2), raised = Color(0xFF1D1813)
).copy(sand = true)

/** [this], moved toward [ink] until it reads on all of [grounds]. */
private fun Color.readableOn(grounds: List<Color>, ink: Color, least: Float = 4.6f): Color {
    var t = 0f
    while (t < 1f && grounds.any { contrast(lerp(this, ink, t), it) < least }) t += 0.04f
    return lerp(this, ink, t.coerceAtMost(1f))
}

fun contrast(a: Color, b: Color): Float {
    val x = a.luminance()
    val y = b.luminance()
    return (maxOf(x, y) + 0.05f) / (minOf(x, y) + 0.05f)
}

/** Mixes the way the web side does, plainly in sRGB. */
private fun mix(a: Color, b: Color, t: Float) = Color(a.red + (b.red - a.red) * t, a.green + (b.green - a.green) * t, a.blue + (b.blue - a.blue) * t)

/** One row of the table in jelly-skins.js: ground, ink, softer ink, gel (deep, body, glow, lite), shadow, light on the floor. */
private fun palette(black: Long, row: LongArray): Palette {
    val (ground, ink, soft, deep, body) = row.map { Color(0xFF000000 or it) }
    val (glow, lite, shade, spot) = row.drop(5).map { Color(0xFF000000 or it) }
    val gel = Gel(ground, deep, body, glow, lite, shade, spot, lamp = true)
    val strong = gel.copy(deep = mix(body, glow, 0.3f), body = mix(body, glow, 0.5f), glow = mix(glow, lite, 0.45f))
    val mild = gel.copy(
        deep = mix(ground, body, 0.16f), body = mix(ground, body, 0.22f), glow = mix(ground, body, 0.72f),
        lite = mix(body, lite, 0.6f), spot = mix(ground, body, 0.35f), wet = 0.5f
    )
    val hollow = gel.copy(shade = Color.Black, lite = mix(ground, body, 0.55f), lamp = false)
    val raised = mix(ground, body, 0.1f)
    // What the floor of a hollow looks like, and lines.
    val tint = mix(ground, body, 0.16f)
    val grounds = listOf(ground, raised, mild.body, tint)
    fun ink(c: Long) = Color(c).readableOn(grounds, ink)
    return Palette(
        card = ground, text = ink, tint = tint, soft = mild.body,
        accent = mix(body, glow, 0.5f).readableOn(grounds, ink),
        onAccent = Color(0xFF000000 or black),
        warn = ink(0xFFFFC46B), error = ink(0xFFFF9C8A), good = ink(0xFF7BE3AE),
        secondary = soft.readableOn(grounds, ink), muted = soft.readableOn(grounds, ink),
        raised = raised, gel = gel, strong = strong, mild = mild, hollow = hollow
    )
}

/** The four parts of the app, each a dark ground and a gel of its own. */
enum class Area(val title: String, private val jelly: Palette, private val dots: Palette, private val grains: Palette, val sandColor: Color) {
    ALARMS("Alarms", palette(0x330C00,
        longArrayOf(0x1C0A03, 0xFFE9D6, 0xE0AE8E, 0xB32200, 0xFF5A10, 0xFFB53C, 0xFFF3D6, 0x000000, 0xB23405)), classicArea(0xFFFF7A3D, 0xFF2E0F00), sandArea(0xFFFF9A52, 0xFF2E1200), Color(0xFFFF9A52)),
    ROUTINE("Routine", palette(0x380017,
        longArrayOf(0x1E040E, 0xFFE3ED, 0xE3A0BB, 0xA00343, 0xFA2074, 0xFF8CA6, 0xFFEDF0, 0x000000, 0xA00A45)), classicArea(0xFFFF6EA9, 0xFF3D0420), sandArea(0xFFB78DFB, 0xFF1E0A40), Color(0xFFB78DFB)),
    MONEY("Money", palette(0x002215,
        longArrayOf(0x031A0F, 0xE2FBE4, 0x96CDA5, 0x00642F, 0x10B45E, 0xBDF556, 0xF6FFE0, 0x000000, 0x08763D)), classicArea(0xFF46E296, 0xFF00301A), sandArea(0xFF86DC8B, 0xFF04270C), Color(0xFF86DC8B)),
    TIMER("Timer", palette(0x03133D,
        longArrayOf(0x050F28, 0xE2F0FF, 0x9CBCEB, 0x0A34B8, 0x2673FF, 0x66DEFF, 0xECFCFF, 0x000000, 0x1649C0)), classicArea(0xFF6FB4FF, 0xFF001C42), sandArea(0xFF62C9EE, 0xFF002331), Color(0xFF62C9EE));

    /** Its colours in the look in use. */
    val colors: Palette get() = when (Look.now) { Look.SAND -> grains; Look.CLASSIC -> dots; Look.JELLY -> jelly }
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

private fun scheme(p: Palette): ColorScheme = darkColorScheme().copy(
    primary = p.accent, onPrimary = p.onAccent, primaryContainer = p.accent, onPrimaryContainer = p.onAccent, inversePrimary = p.accent,
    secondary = p.accent, onSecondary = p.onAccent, secondaryContainer = p.accent, onSecondaryContainer = p.onAccent,
    tertiary = p.accent, onTertiary = p.onAccent, tertiaryContainer = p.accent, onTertiaryContainer = p.onAccent,
    background = p.card, onBackground = p.text, surface = p.card, onSurface = p.text,
    surfaceVariant = p.tint, onSurfaceVariant = p.secondary, surfaceTint = p.card,
    inverseSurface = if (p.classic) p.tint else p.strong.body, inverseOnSurface = if (p.classic) p.text else p.onAccent,
    surfaceContainerLowest = p.raised, surfaceContainerLow = p.raised, surfaceContainer = p.raised,
    surfaceContainerHigh = p.raised, surfaceContainerHighest = p.tint,
    outline = p.muted, outlineVariant = p.tint,
    error = p.error, onError = p.card, errorContainer = p.tint, onErrorContainer = p.error,
    scrim = Color.Black
)

private val DgShapes = Shapes(
    extraSmall = RoundedCornerShape(20.dp),
    small = RoundedCornerShape(18.dp),
    medium = RoundedCornerShape(28.dp),
    large = RoundedCornerShape(30.dp),
    extraLarge = RoundedCornerShape(36.dp)
)

/** Google Sans Flex with fully rounded ends: everything that is read. */
val Body = FontFamily(
    Font(R.font.google_sans_flex_medium, FontWeight.Medium),
    Font(R.font.google_sans_flex_semibold, FontWeight.SemiBold),
    Font(R.font.google_sans_flex_bold, FontWeight.Bold)
)

/** Times, sums and counts that are not large enough to be gel. */
val Numerals = Body

/** Sofia Sans, the face of the Classic look, and its narrower cut for figures. The dots are drawn from the narrow one too. */
private val ClassicBody = FontFamily(
    Font(R.font.sofia_sans_medium, FontWeight.Medium),
    Font(R.font.sofia_sans_semibold, FontWeight.SemiBold),
    Font(R.font.sofia_sans_bold, FontWeight.Bold)
)
private val ClassicNumerals = FontFamily(Font(R.font.sofia_sans_semi_condensed_bold, FontWeight.Bold))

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
    headlineSmall = body(23, FontWeight.Bold),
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

private val ClassicShapes = Shapes(
    extraSmall = RoundedCornerShape(14.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(26.dp)
)

private fun TextStyle.classicText() = copy(fontFamily = ClassicBody)
private fun TextStyle.classicFigure() = copy(fontFamily = ClassicNumerals)

private val ClassicType = DgType.run {
    copy(
        displayLarge = displayLarge.classicFigure(), displayMedium = displayMedium.classicFigure(), displaySmall = displaySmall.classicFigure(),
        headlineLarge = headlineLarge.classicFigure(), headlineMedium = headlineMedium.classicFigure(),
        headlineSmall = headlineSmall.classicText().copy(fontSize = 22.sp, lineHeight = (22 * 1.28f).sp),
        titleLarge = titleLarge.classicText(), titleMedium = titleMedium.classicText(), titleSmall = titleSmall.classicText(),
        bodyLarge = bodyLarge.classicText(), bodyMedium = bodyMedium.classicText(), bodySmall = bodySmall.classicText(),
        labelLarge = labelLarge.classicText(), labelMedium = labelMedium.classicText(), labelSmall = labelSmall.classicText()
    )
}

/** Paints [content] in [palette]. */
@Composable
fun CardTheme(palette: Palette, content: @Composable () -> Unit) {
    val colors = remember(palette) { scheme(palette) }
    CompositionLocalProvider(LocalPalette provides palette) {
        val type = if (palette.classic) ClassicType else DgType
        MaterialTheme(colorScheme = colors, shapes = if (palette.classic) ClassicShapes else DgShapes, typography = type) {
            CompositionLocalProvider(
                LocalContentColor provides palette.text,
                LocalTextStyle provides type.bodyLarge,
                content = content
            )
        }
    }
}

/** Puts [content] on a gummy of the main colour while [on]. */
@Composable
fun Inverted(on: Boolean = true, content: @Composable () -> Unit) {
    val p = LocalPalette.current
    CardTheme(if (on) remember(p) { p.inverse() } else p, content)
}
