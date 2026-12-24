package com.daygroups.app.ui

import android.content.Context
import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.provider.Settings
import android.util.LruCache
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.daygroups.app.R
import com.daygroups.app.ui.theme.Area
import com.daygroups.app.ui.theme.Gel
import com.daygroups.app.ui.theme.LocalPalette
import com.daygroups.app.ui.theme.Palette
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlinx.coroutines.launch

/** Animations are turned off for the whole phone. */
internal fun motionOff(ctx: Context) = Settings.Global.getFloat(ctx.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f

/**
 * The digits of gel, as pictures drawn once by the web side's own painter (design/app/figures.js). All measures are parts
 * of the size of the type, which is 1 / [TALL] of the height of a digit.
 */
internal object GelDigits {
    const val TALL = 1.224f
    private const val PAD = 0.03f

    class Digit(val picture: Bitmap, val shadow: Bitmap, val shadowAt: FloatArray, val wide: Float, val high: Float, val step: Float)

    private val STEP = mapOf('1' to 0.3855f, '4' to 0.6191f, ':' to 0.2592f, '/' to 0.403f, ',' to 0.2172f, '.' to 0.2408f, '-' to 0.4264f)

    private fun chars(text: String) = text.map { if (it == '−') '-' else if (it == '•') 'o' else it }

    private fun id(area: Area, dark: Boolean, c: Char): Int? = when (area) {
        Area.ALARMS -> if (dark) when (c) {
            '0' -> R.drawable.ring_alarms_night_0; '1' -> R.drawable.ring_alarms_night_1; '2' -> R.drawable.ring_alarms_night_2
            '3' -> R.drawable.ring_alarms_night_3; '4' -> R.drawable.ring_alarms_night_4; '5' -> R.drawable.ring_alarms_night_5
            '6' -> R.drawable.ring_alarms_night_6; '7' -> R.drawable.ring_alarms_night_7; '8' -> R.drawable.ring_alarms_night_8
            '9' -> R.drawable.ring_alarms_night_9; ':' -> R.drawable.ring_alarms_night_colon; else -> null
        } else when (c) {
            '0' -> R.drawable.ring_alarms_day_0; '1' -> R.drawable.ring_alarms_day_1; '2' -> R.drawable.ring_alarms_day_2
            '3' -> R.drawable.ring_alarms_day_3; '4' -> R.drawable.ring_alarms_day_4; '5' -> R.drawable.ring_alarms_day_5
            '6' -> R.drawable.ring_alarms_day_6; '7' -> R.drawable.ring_alarms_day_7; '8' -> R.drawable.ring_alarms_day_8
            '9' -> R.drawable.ring_alarms_day_9; ':' -> R.drawable.ring_alarms_day_colon; else -> null
        }
        Area.TIMER -> if (dark) when (c) {
            '0' -> R.drawable.ring_timer_night_0; '1' -> R.drawable.ring_timer_night_1; '2' -> R.drawable.ring_timer_night_2
            '3' -> R.drawable.ring_timer_night_3; '4' -> R.drawable.ring_timer_night_4; '5' -> R.drawable.ring_timer_night_5
            '6' -> R.drawable.ring_timer_night_6; '7' -> R.drawable.ring_timer_night_7; '8' -> R.drawable.ring_timer_night_8
            '9' -> R.drawable.ring_timer_night_9; ':' -> R.drawable.ring_timer_night_colon; else -> null
        } else when (c) {
            '0' -> R.drawable.ring_timer_day_0; '1' -> R.drawable.ring_timer_day_1; '2' -> R.drawable.ring_timer_day_2
            '3' -> R.drawable.ring_timer_day_3; '4' -> R.drawable.ring_timer_day_4; '5' -> R.drawable.ring_timer_day_5
            '6' -> R.drawable.ring_timer_day_6; '7' -> R.drawable.ring_timer_day_7; '8' -> R.drawable.ring_timer_day_8
            '9' -> R.drawable.ring_timer_day_9; ':' -> R.drawable.ring_timer_day_colon; else -> null
        }
        Area.ROUTINE -> if (dark) when (c) {
            '0' -> R.drawable.ring_routine_night_0; '1' -> R.drawable.ring_routine_night_1; '2' -> R.drawable.ring_routine_night_2
            '3' -> R.drawable.ring_routine_night_3; '4' -> R.drawable.ring_routine_night_4; '5' -> R.drawable.ring_routine_night_5
            '6' -> R.drawable.ring_routine_night_6; '7' -> R.drawable.ring_routine_night_7; '8' -> R.drawable.ring_routine_night_8
            '9' -> R.drawable.ring_routine_night_9; '/' -> R.drawable.ring_routine_night_slash; else -> null
        } else when (c) {
            '0' -> R.drawable.ring_routine_day_0; '1' -> R.drawable.ring_routine_day_1; '2' -> R.drawable.ring_routine_day_2
            '3' -> R.drawable.ring_routine_day_3; '4' -> R.drawable.ring_routine_day_4; '5' -> R.drawable.ring_routine_day_5
            '6' -> R.drawable.ring_routine_day_6; '7' -> R.drawable.ring_routine_day_7; '8' -> R.drawable.ring_routine_day_8
            '9' -> R.drawable.ring_routine_day_9; '/' -> R.drawable.ring_routine_day_slash; else -> null
        }
        Area.MONEY -> if (dark) when (c) {
            '0' -> R.drawable.ring_money_night_0; '1' -> R.drawable.ring_money_night_1; '2' -> R.drawable.ring_money_night_2
            '3' -> R.drawable.ring_money_night_3; '4' -> R.drawable.ring_money_night_4; '5' -> R.drawable.ring_money_night_5
            '6' -> R.drawable.ring_money_night_6; '7' -> R.drawable.ring_money_night_7; '8' -> R.drawable.ring_money_night_8
            '9' -> R.drawable.ring_money_night_9; ',' -> R.drawable.ring_money_night_comma; '.' -> R.drawable.ring_money_night_dot
            '-' -> R.drawable.ring_money_night_minus; 'o' -> R.drawable.ring_money_night_hidden; else -> null
        } else when (c) {
            '0' -> R.drawable.ring_money_day_0; '1' -> R.drawable.ring_money_day_1; '2' -> R.drawable.ring_money_day_2
            '3' -> R.drawable.ring_money_day_3; '4' -> R.drawable.ring_money_day_4; '5' -> R.drawable.ring_money_day_5
            '6' -> R.drawable.ring_money_day_6; '7' -> R.drawable.ring_money_day_7; '8' -> R.drawable.ring_money_day_8
            '9' -> R.drawable.ring_money_day_9; ',' -> R.drawable.ring_money_day_comma; '.' -> R.drawable.ring_money_day_dot
            '-' -> R.drawable.ring_money_day_minus; 'o' -> R.drawable.ring_money_day_hidden; else -> null
        }
    }

    private val kept = object : LruCache<Int, Digit>(12 * 1024 * 1024) {
        override fun sizeOf(key: Int, value: Digit) = value.picture.byteCount + value.shadow.byteCount
    }

    fun can(area: Area, text: String) = text.isNotEmpty() && chars(text).all { id(area, false, it) != null }

    /** Null when there is a character that has no picture, or a picture cannot be read. */
    fun of(res: Resources, area: Area, dark: Boolean, text: String): List<Digit>? = chars(text).map { c ->
        val id = id(area, dark, c) ?: return null
        kept.get(id) ?: load(res, id, area, c)?.also { kept.put(id, it) } ?: return null
    }.ifEmpty { null }

    private fun load(res: Resources, id: Int, area: Area, c: Char): Digit? {
        val picture = BitmapFactory.decodeResource(res, id, BitmapFactory.Options().apply { inScaled = false }) ?: return null
        picture.setHasMipMap(true)
        val em = if (area == Area.ALARMS || area == Area.TIMER) 400f else 260f
        // A blur this wide needs few pixels.
        val small = 40f / em
        val tiny = Bitmap.createScaledBitmap(picture, max(1, (picture.width * small).toInt()), max(1, (picture.height * small).toInt()), true)
        val at = IntArray(2)
        val shadow = tiny.extractAlpha(Paint().apply { maskFilter = BlurMaskFilter(3f, BlurMaskFilter.Blur.NORMAL) }, at)
        return Digit(picture, shadow, floatArrayOf(at[0] / 40f, at[1] / 40f), picture.width / em, picture.height / em, STEP[c] ?: 0.514f)
    }

    fun width(text: List<Digit>) = text.sumOf { it.step.toDouble() }.toFloat()

    fun width(text: String) = chars(text).sumOf { (STEP[it] ?: 0.514f).toDouble() }.toFloat()

    private val body = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    private val under = Paint(Paint.FILTER_BITMAP_FLAG)
    private val box = RectF()
    private const val ACROSS = 4
    private const val DOWN = 8
    private val mesh = FloatArray((ACROSS + 1) * (DOWN + 1) * 2)

    private fun shadows(canvas: Canvas, text: List<Digit>, x: Float, y: Float, em: Float, color: Int, alpha: Float, dx: Float, dy: Float, give: (Int) -> Float) {
        under.colorFilter = null
        under.color = color
        under.alpha = (alpha * 255).toInt()
        var left = x
        text.forEachIndexed { i, d ->
            // Squeezed along with its digit.
            val g = give(i)
            val mid = left + (d.wide / 2 - PAD + dx) * em
            val foot = y + (TALL + dy) * em
            val wide = d.shadow.width / 40f * em * (1f - 0.5f * g)
            val t = foot + (d.shadowAt[1] - PAD - TALL) * em * (1f + g)
            box.set(mid - wide / 2, t, mid + wide / 2, t + d.shadow.height / 40f * em * (1f + g))
            canvas.drawBitmap(d.shadow, null, box, under)
            left += d.step * em
        }
    }

    /**
     * Writes [text] with its top left at [x], [y]. [boil] makes the digits bulge as [time] goes on, and [give] says how
     * far each one is out of shape: above 0 taller and thinner, below 0 flatter. Main thread only.
     */
    fun draw(canvas: Canvas, text: List<Digit>, gel: Gel, x: Float, y: Float, em: Float, time: Float = 0f, boil: Float = 0f, give: (Int) -> Float = { 0f }) {
        if (gel.lamp) shadows(canvas, text, x, y, em, gel.spot.toArgb(), 0.95f, 0f, 0f, give)
        else {
            shadows(canvas, text, x, y, em, gel.shade.toArgb(), 0.5f, 0.045f, 0.075f, give)
            shadows(canvas, text, x, y, em, gel.spot.toArgb(), 0.6f, 0.02f, 0.035f, give)
        }
        var left = x
        text.forEachIndexed { i, d ->
            val g = give(i)
            val w = d.wide * em
            val h = d.high * em
            val sx = 1f - 0.5f * g
            val sy = 1f + g
            val foot = TALL * em
            var n = 0
            for (r in 0..DOWN) for (c in 0..ACROSS) {
                val u = c / ACROSS.toFloat()
                val v = r / DOWN.toFloat()
                // Swellings that climb through the digit, each digit in its own time.
                val out = if (boil == 0f) 0f else boil * em * (0.022f * sin(v * 7.5f - time * 9f + i * 1.9f) + 0.012f * sin(v * 13f + time * 13.7f + i))
                val sway = if (boil == 0f) 0f else boil * em * 0.014f * sin(v * 4f + time * 17f + i * 2.4f)
                val lift = if (boil == 0f) 0f else boil * em * 0.014f * sin(u * 5f + time * 11f + i * 1.3f)
                mesh[n++] = left - PAD * em + w / 2 + (u - 0.5f) * (w * sx + 2 * out) + sway
                mesh[n++] = y - PAD * em + foot + (v * h - foot) * sy + lift
            }
            canvas.drawBitmapMesh(d.picture, ACROSS, DOWN, mesh, 0, null, 0, body)
            left += d.step * em
        }
    }
}

/** The area whose colours these are, however they are turned. */
internal fun Palette.area(): Area? = Area.entries.firstOrNull { a -> a.colors.gel == gel } ?: Area.entries.firstOrNull { a ->
    com.daygroups.app.ui.theme.Part.entries.any { a.at(it).gel == gel }
}

/**
 * A number in gel, at most [height] tall and as wide as there is room for. A digit that changes gives and springs back.
 * Null where the area has no pictures for it is dealt with by [Fig].
 */
@Composable
internal fun GelFigure(text: String, area: Area, height: Dp, modifier: Modifier = Modifier, center: Boolean = false, description: String = text) {
    val res = LocalContext.current.applicationContext.resources
    val p = LocalPalette.current
    val digits = remember(text, area, p.dark) { GelDigits.of(res, area, p.dark, text) }
    // Any digits do for the size: a running clock must not make the number jump.
    val shape = text.map { if (it.isDigit()) '0' else it }.joinToString("")
    val kicks = remember { List(16) { Animatable(0f) } }
    var before by remember { mutableStateOf(text) }
    LaunchedEffect(text) {
        val old = before.padStart(16)
        val new = text.padStart(16)
        before = text
        for (i in 0 until 16) if (old[i] != new[i] && i >= 16 - text.length) launch {
            kicks[i].snapTo(-0.16f)
            kicks[i].animateTo(0f, spring(dampingRatio = 0.28f, stiffness = 420f))
        }
    }
    BoxWithConstraints(modifier.semantics { contentDescription = description }) {
        val density = LocalDensity.current
        with(density) {
            val wide = GelDigits.width(shape)
            var em = height.toPx() / GelDigits.TALL
            if (constraints.hasBoundedWidth) em = min(em, constraints.maxWidth / wide)
            if (constraints.hasBoundedHeight) em = min(em, constraints.maxHeight / GelDigits.TALL)
            val own = GelDigits.width(text) * em
            val room = if (center && constraints.hasBoundedWidth) constraints.maxWidth.toFloat() else min(wide * em, if (constraints.hasBoundedWidth) constraints.maxWidth.toFloat() else wide * em)
            val tail = if (',' in text) 0.18f else 0f
            Box(Modifier.size(room.toDp(), ((GelDigits.TALL + tail) * em).toDp()).drawBehind {
                if (digits != null) drawIntoCanvas {
                    val x = if (center) (size.width - own) / 2 else 0f
                    GelDigits.draw(it.nativeCanvas, digits, p.gel, x, 0f, em) { i -> kicks.getOrNull(16 - text.length + i)?.value ?: 0f }
                }
            })
        }
    }
}
