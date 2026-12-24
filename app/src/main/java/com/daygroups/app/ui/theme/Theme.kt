package com.daygroups.app.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import java.time.LocalTime

/** What lies behind everything: the flat ground of the current area. */
val Ink: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.card

/** Sheets, dialogs and menus: the same ground, just far enough from it to stand off. */
val Raised: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.raised

/** The part of the day, which sets how light the grounds are. The hours are those of Ledger.part on the web side. */
enum class Part(val dark: Boolean) {
    MORNING(false), DAY(false), EVENING(true), NIGHT(true);

    companion object {
        fun at(time: LocalTime): Part = when (time.toSecondOfDay() / 3600f) {
            in 5f..<10f -> MORNING
            in 10f..<17f -> DAY
            in 17f..<20.5f -> EVENING
            else -> NIGHT
        }

        /** The part the screens are painted in. [refresh] keeps it up with the clock. */
        var now by mutableStateOf(at(LocalTime.now()))
            private set

        fun refresh(time: LocalTime = LocalTime.now()) { now = at(time) }
    }
}

/** The colours of a piece of gel and of what it does to the ground, as in jelly-skins.js. */
@Immutable
data class Gel(
    val ground: Color, val deep: Color, val body: Color, val glow: Color, val lite: Color, val shade: Color, val spot: Color,
    /** Lit from inside, with a halo in place of a shadow. */
    val lamp: Boolean = false, val wet: Float = 0.95f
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
    val dark: Boolean
) {
    /** On a gummy of the main colour: what a main button or a finished item looks like. */
    fun inverse(): Palette {
        val back = strong.body
        val front = onAccent
        return copy(
            card = back, text = front, tint = lerp(back, front, 0.1f), soft = lerp(back, front, 0.1f), accent = front, onAccent = back,
            warn = front, error = front, good = front, secondary = front, muted = front, raised = back
        )
    }

    /** What a picked choice looks like. */
    fun picked(): Palette = inverse()
}

/** [this], moved toward [ink] until it reads on all of [grounds]. */
private fun Color.readableOn(vararg grounds: Color, ink: Color, least: Float = 4.6f): Color {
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
private fun palette(part: Part, black: Long, vararg row: Long): Palette {
    val (ground, ink, soft, deep, body) = row.map { Color(0xFF000000 or it) }
    val (glow, lite, shade, spot) = row.drop(5).map { Color(0xFF000000 or it) }
    val night = part == Part.NIGHT
    val gel = Gel(ground, deep, body, glow, lite, shade, spot, night)
    val white = Color.White
    val dark = Color(0xFF000000 or black)
    val strong = if (!part.dark) gel.copy(
        deep = mix(deep, ink, 0.34f), body = mix(body, mix(deep, ink, 0.1f), 0.95f), glow = mix(glow, body, 0.12f), spot = mix(spot, ground, 0.2f)
    ) else gel.copy(deep = mix(body, glow, if (night) 0.3f else 0.4f), body = mix(body, glow, if (night) 0.5f else 0.62f), glow = mix(glow, lite, 0.45f))
    val mild = if (!part.dark) gel.copy(
        deep = mix(ground, body, 0.3f), body = mix(ground, body, 0.2f), glow = mix(ground, white, 0.72f), lite = white,
        shade = mix(shade, ground, 0.35f), spot = mix(ground, white, 0.35f)
    ) else gel.copy(
        deep = mix(ground, body, if (night) 0.16f else 0.08f), body = mix(ground, body, if (night) 0.22f else 0.14f), glow = mix(ground, body, 0.72f),
        lite = mix(body, lite, 0.6f), spot = mix(ground, body, 0.35f), wet = 0.5f
    )
    val hollow = gel.copy(
        shade = if (night) Color.Black else mix(shade, dark, if (part.dark) 0.2f else 0.15f),
        lite = if (part.dark) mix(ground, body, if (night) 0.55f else 0.6f) else mix(ground, white, 0.85f), lamp = false
    )
    val raised = if (part.dark) mix(ground, body, if (night) 0.1f else 0.05f) else mix(ground, white, 0.3f)
    // What the floor of a hollow looks like, and lines.
    val tint = if (night) mix(ground, body, 0.16f) else mix(ground, hollow.shade, if (part.dark) 0.24f else 0.13f)
    fun ink(c: Long) = Color(c).readableOn(ground, raised, mild.body, tint, ink = ink)
    return Palette(
        card = ground, text = ink, tint = tint, soft = mild.body,
        accent = (if (part.dark) mix(body, glow, 0.5f) else deep).readableOn(ground, raised, mild.body, tint, ink = ink),
        onAccent = if (part.dark) dark else white,
        warn = if (part.dark) ink(0xFFFFC46B) else ink(0xFF8A4B00), error = if (part.dark) ink(0xFFFF9C8A) else ink(0xFFB00020),
        good = if (part.dark) ink(0xFF7BE3AE) else ink(0xFF00693A),
        secondary = soft.readableOn(ground, raised, mild.body, tint, ink = ink), muted = soft.readableOn(ground, raised, mild.body, tint, ink = ink),
        raised = raised, gel = gel, strong = strong, mild = mild, hollow = hollow, dark = part.dark
    )
}

/** The four parts of the app, each a ground and a gel of its own for every part of the day. */
enum class Area(val title: String, private val looks: Map<Part, Palette>) {
    ALARMS("Alarms", looks(0x330C00,
        longArrayOf(0xFFCDB2, 0x3A0F00, 0x7A3312, 0xD42C00, 0xFF5410, 0xFFB03A, 0xFFF1DA, 0xD2622F, 0xFFA04A),
        longArrayOf(0xFFB184, 0x330C00, 0x6B2807, 0xCC2A00, 0xFF4E0C, 0xFFB83E, 0xFFF3DC, 0xC64E1C, 0xFF9238),
        longArrayOf(0xA82E08, 0xFFF0E2, 0xFFD3B4, 0xD83200, 0xFF7114, 0xFFD056, 0xFFF6DE, 0x5E1300, 0xFF7A26),
        longArrayOf(0x1C0A03, 0xFFE9D6, 0xE0AE8E, 0xB32200, 0xFF5A10, 0xFFB53C, 0xFFF3D6, 0x000000, 0xB23405))),
    ROUTINE("Routine", looks(0x380017,
        longArrayOf(0xFFC4DC, 0x3D0019, 0x85204F, 0xC40052, 0xF5186F, 0xFF8FA8, 0xFFEFF2, 0xD04A86, 0xFF7FA6),
        longArrayOf(0xFFA6CA, 0x380017, 0x741341, 0xB80050, 0xF01069, 0xFF94A4, 0xFFF0F2, 0xC62E72, 0xFF6C9C),
        longArrayOf(0x960A46, 0xFFECF3, 0xFFC2D9, 0xD20A56, 0xFF4288, 0xFFB3A6, 0xFFF2F0, 0x4A0021, 0xFF4585),
        longArrayOf(0x1E040E, 0xFFE3ED, 0xE3A0BB, 0xA00343, 0xFA2074, 0xFF8CA6, 0xFFEDF0, 0x000000, 0xA00A45))),
    MONEY("Money", looks(0x002215,
        longArrayOf(0xC6F0CF, 0x00291A, 0x1D5E3C, 0x007A3E, 0x0FAE5A, 0xB8F05A, 0xF4FFE0, 0x3FA868, 0x86E07A),
        longArrayOf(0x9FE6B2, 0x002215, 0x0F4D2F, 0x006C38, 0x07A052, 0xBFF04E, 0xF6FFE0, 0x239453, 0x6CD869),
        longArrayOf(0x075A36, 0xEAFFEA, 0xB4EDC1, 0x0A9450, 0x26CB70, 0xE2FF6A, 0xFBFFE6, 0x002B14, 0x46D06C),
        longArrayOf(0x031A0F, 0xE2FBE4, 0x96CDA5, 0x00642F, 0x10B45E, 0xBDF556, 0xF6FFE0, 0x000000, 0x08763D))),
    TIMER("Timer", looks(0x03133D,
        longArrayOf(0xBBDDFF, 0x04184A, 0x25508F, 0x0A3FD6, 0x1F6BFF, 0x5AD4FF, 0xEAFBFF, 0x3F7FD6, 0x6DB8FF),
        longArrayOf(0x93C8FF, 0x03133D, 0x163F7C, 0x0836C6, 0x175FFA, 0x5EDCFF, 0xECFCFF, 0x2768C6, 0x4FAAFF),
        longArrayOf(0x133C9C, 0xECF5FF, 0xBCD9FF, 0x1A5CF0, 0x4391FF, 0x8BF0FF, 0xF0FEFF, 0x04164A, 0x4E9CFF),
        longArrayOf(0x050F28, 0xE2F0FF, 0x9CBCEB, 0x0A34B8, 0x2673FF, 0x66DEFF, 0xECFCFF, 0x000000, 0x1649C0)));

    /** Its colours at this time of day. */
    val colors: Palette get() = at(Part.now)
    fun at(part: Part): Palette = looks.getValue(part)
}

private fun looks(black: Long, vararg rows: LongArray): Map<Part, Palette> = Part.entries.associateWith { palette(it, black, *rows[it.ordinal]) }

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

private fun scheme(p: Palette): ColorScheme = (if (p.dark) darkColorScheme() else lightColorScheme()).copy(
    primary = p.accent, onPrimary = p.onAccent, primaryContainer = p.accent, onPrimaryContainer = p.onAccent, inversePrimary = p.accent,
    secondary = p.accent, onSecondary = p.onAccent, secondaryContainer = p.accent, onSecondaryContainer = p.onAccent,
    tertiary = p.accent, onTertiary = p.onAccent, tertiaryContainer = p.accent, onTertiaryContainer = p.onAccent,
    background = p.card, onBackground = p.text, surface = p.card, onSurface = p.text,
    surfaceVariant = p.tint, onSurfaceVariant = p.secondary, surfaceTint = p.card,
    inverseSurface = p.strong.body, inverseOnSurface = p.onAccent,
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

/** Puts [content] on a gummy of the main colour while [on]. */
@Composable
fun Inverted(on: Boolean = true, content: @Composable () -> Unit) {
    val p = LocalPalette.current
    CardTheme(if (on) remember(p) { p.inverse() } else p, content)
}

/** Puts [content] on what is picked while [on]. */
@Composable
fun Picked(on: Boolean, content: @Composable () -> Unit) {
    val p = LocalPalette.current
    CardTheme(if (on) remember(p) { p.picked() } else p, content)
}
