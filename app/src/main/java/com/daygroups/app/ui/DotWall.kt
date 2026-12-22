package com.daygroups.app.ui

import android.content.Context
import android.provider.Settings
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.daygroups.app.ui.theme.Area
import com.daygroups.app.ui.theme.LocalPalette
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.withTimeoutOrNull

/** The little picture under a number. */
sealed interface Strip {
    /** Midnight to midnight: a mark where each alarm rings, the next one wider. [marks] and [now] are parts of the day. */
    data class Day(val marks: List<Float>, val now: Float) : Strip
    /** One block for each step, lit once it is done. */
    data class Steps(val done: List<Boolean>) : Strip
    /** One column for each day, the last one today. */
    data class Days(val amounts: List<Long>) : Strip
    /** What is left of something, moving while it [runs]. */
    data class Level(val left: Float, val runs: Boolean) : Strip
}

/** How many dots go across a phone. */
private const val ACROSS = 56
private const val STRIP_DOTS = 4

/** The distance between dots, in pixels: the same on every screen of the app. */
private fun pitchOf(widthDp: Int, heightDp: Int, density: Density): Int = with(density) {
    val dp = if (widthDp < 480) widthDp / ACROSS.toFloat() else max(7f, sqrt(widthDp * heightDp / 7000f))
    max(4, floor(dp.dp.toPx()).toInt())
}

@Composable
private fun rememberPitch(): Int {
    val config = LocalConfiguration.current
    val density = LocalDensity.current
    return remember(config, density) { pitchOf(config.screenWidthDp, config.screenHeightDp, density) }
}

/** Animations are turned off for the whole phone. */
private fun motionOff(ctx: Context) = Settings.Global.getFloat(ctx.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f

/** Calls [frame] with the seconds since the last one, as often as [pause] (in ms, 0 for every frame) asks, while on screen. */
@Composable
private fun Frames(wake: Channel<Unit>?, pause: () -> Long, frame: (Float) -> Unit) {
    val owner = LocalLifecycleOwner.current
    val onFrame by rememberUpdatedState(frame)
    LaunchedEffect(owner) {
        owner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            var last = 0L
            while (true) {
                withFrameNanos { t ->
                    onFrame(if (last == 0L) 0.016f else ((t - last) / 1e9f).coerceIn(0.001f, 0.2f))
                    last = t
                }
                val ms = pause()
                if (ms > 0) withTimeoutOrNull(ms) { wake?.receive() ?: awaitCancellation() }
            }
        }
    }
}

/** The wall of dots behind the start of the app. What stands on it is told by [DotNumber] and [DotStrip]. */
@Stable
class DotWall(font: DotFont, val still: Boolean) {
    internal val field = DotField(font).also { it.still = still }
    internal var frame by mutableLongStateOf(0L)
    internal val wake = Channel<Unit>(Channel.CONFLATED)
    private var origin = Offset.Zero

    internal class Slot {
        var owner: Any? = null
        var rect: Rect? = null
        var text = ""
        var strip: Strip? = null
        var tall = 0
        /** The number just changed for the better or worse: a ring of light goes out from it as soon as it is on screen. */
        var changed = false
    }

    internal val numbers = Array(Area.entries.size) { Slot() }
    internal val strips = Array(Area.entries.size) { Slot() }
    private var time = 0f
    private var touched = 0f
    internal var open: Area? = null

    internal fun placed(c: LayoutCoordinates, pitch: Int) {
        origin = c.positionInRoot()
        field.resize(c.size.width, c.size.height, pitch)
    }

    internal fun place(slot: Slot, c: LayoutCoordinates) {
        slot.rect = if (c.isAttached) Rect(c.positionInRoot() - origin, c.size.toSize()) else null
    }

    internal fun poke() {
        touched = time
        wake.trySend(Unit)
    }

    private fun hueAt(y: Float): Int = open?.ordinal
        ?: Area.entries.indices.minByOrNull { i -> numbers[i].rect?.let { abs(it.center.y - y) } ?: Float.MAX_VALUE } ?: HUE_OFF

    internal fun press(at: Offset) {
        field.fingerHue = hueAt(at.y)
        field.finger(at.x, at.y, true)
        field.wave(at.x, at.y, field.fingerHue)
        poke()
    }

    internal fun drag(at: Offset) = field.finger(at.x, at.y, true)
    internal fun lift() = field.finger(0f, 0f, false)

    /** Milliseconds until the next frame is worth drawing; resting for a while slows the wall down to spare the battery. */
    internal fun pause(): Long = when {
        still -> if (field.busy) 0 else 200
        field.busy || time - touched < 1f -> 0
        time - touched < 20f -> 30
        else -> 110
    }

    internal fun step(dt: Float) {
        time += dt
        field.clear()
        for (i in numbers.indices) {
            numbers[i].let { s ->
                s.rect?.let {
                    number(s, it, i)
                    if (s.changed) {
                        s.changed = false
                        touched = time
                        field.wave(it.left + it.width / 3, it.center.y, i)
                    }
                }
            }
            strips[i].let { s -> s.rect?.let { strip(s.strip, it, i) } }
        }
        field.step(dt)
        frame++
    }

    /** How far down the dots go: all the way at the start, only to the end of the number on an open page. */
    internal fun limit(): Float {
        val area = open ?: return Float.MAX_VALUE
        return (strips[area.ordinal].rect ?: return 0f).bottom + field.pitch
    }

    private fun number(s: Slot, r: Rect, hue: Int) {
        val c = field.col(r.left)
        val rows = (r.height / field.pitch).toInt()
        val tail = if (',' in s.text) 2 else 0
        val word = field.fit(s.text, (r.width / field.pitch).toInt(), (rows - 1 - tail).coerceIn(6, max(6, s.tall)))
        // Stands on its strip.
        field.write(word, c, field.row(r.top) + max(0, rows - word.height + 1 - tail), hue)
    }

    private fun strip(strip: Strip?, r: Rect, hue: Int) {
        val f = field
        val c0 = f.col(r.left)
        val y = f.row(r.top)
        val w = (r.width / f.pitch).toInt()
        if (w < 8) return
        when (strip) {
            is Strip.Day -> {
                val now = (strip.now * (w - 1)).roundToInt()
                for (c in 0 until w) f.put(c0 + c, y + 1, if (c < now) 0.36f else 0.6f, HUE_OFF)
                strip.marks.forEachIndexed { i, m ->
                    val c = (m * (w - 1)).roundToInt()
                    for (d in 0 until 3) {
                        f.put(c0 + c, y + d, 1f, hue)
                        if (i == 0) f.put(c0 + min(c + 1, w - 1), y + d, 1f, hue)
                    }
                }
                if (still || sin(time * 4f) > -0.3f) for (d in 0 until 3) f.put(c0 + now, y + d, 1.01f, HUE_WHITE)
            }
            is Strip.Steps -> {
                val each = min(6, w / max(1, strip.done.size)).coerceAtLeast(2)
                val wide = if (each > 3) each - 2 else each - 1
                strip.done.take(w / each).forEachIndexed { i, on ->
                    for (a in 0 until wide) for (d in 0 until 3) f.put(c0 + i * each + a, y + d, if (on) 1f else 0.42f, if (on) hue else HUE_OFF)
                }
            }
            is Strip.Days -> {
                val most = max(1L, strip.amounts.maxOrNull() ?: 1L)
                val each = w / strip.amounts.size.coerceAtLeast(1).toFloat()
                strip.amounts.forEachIndexed { i, v ->
                    val tall = if (v <= 0) 0 else max(1, (v.toFloat() / most * STRIP_DOTS).roundToInt())
                    val c = c0 + (i * each).roundToInt()
                    for (d in 0 until max(1, tall)) for (e in 0 until 2)
                        f.put(c + e, y + STRIP_DOTS - 1 - d, if (d < tall) 1f else 0.42f, if (d < tall) hue else HUE_OFF)
                }
            }
            is Strip.Level -> for (c in 0 until w) for (d in 0 until 3) {
                if (c < strip.left * w) {
                    val move = if (strip.runs && !still) 0.2f * sin(c * 0.5f - time * 4f) else 0f
                    f.put(c0 + c, y + d, 0.95f - 0.35f * abs(d - 1) + move, hue)
                } else f.put(c0 + c, y + d, 0.36f, HUE_OFF)
            }
            null -> {}
        }
    }
}

val LocalWall = staticCompositionLocalOf<DotWall> { error("No wall") }

@Composable
fun rememberDotWall(): DotWall {
    val ctx = LocalContext.current.applicationContext
    return remember { DotWall(DotFont.of(ctx), motionOff(ctx)) }
}

/**
 * Shows [wall] behind [content] and lets it feel the finger. With nothing [open], a finger that moves plays with the
 * dots instead of pressing what is under it.
 */
@Composable
fun DotWallBox(wall: DotWall, open: Area?, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val pitch = rememberPitch()
    val haptic = LocalHapticFeedback.current
    SideEffect { wall.open = open }
    LaunchedEffect(open) { wall.poke() }
    Frames(wall.wake, wall::pause, wall::step)
    Box(
        modifier.fillMaxSize().onGloballyPositioned { wall.placed(it, pitch) }.pointerInput(wall, open == null) {
            val play = open == null
            awaitPointerEventScope {
                var from = Offset.Zero
                var moved = false
                while (true) {
                    val e = awaitPointerEvent(PointerEventPass.Initial)
                    val p = e.changes.first()
                    if (p.pressed && !p.previousPressed) {
                        from = p.position
                        moved = false
                        wall.press(p.position)
                        if (play) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    } else if (p.pressed) {
                        wall.drag(p.position)
                        if (play && (p.position - from).getDistance() > viewConfiguration.touchSlop * 1.5f) moved = true
                    } else wall.lift()
                    if (moved) e.changes.forEach { it.consume() }
                }
            }
        }
    ) {
        Canvas(Modifier.fillMaxSize()) {
            wall.frame
            drawIntoCanvas { wall.field.draw(it.nativeCanvas, wall.limit()) }
        }
        content()
    }
    DisposableEffect(wall) { onDispose { wall.lift() } }
}

@Composable
private fun DotSlot(slot: DotWall.Slot, modifier: Modifier) {
    val wall = LocalWall.current
    val me = remember { Any() }
    SideEffect { slot.owner = me }
    DisposableEffect(slot) { onDispose { if (slot.owner === me) slot.rect = null } }
    Box(modifier.onGloballyPositioned { if (slot.owner === me || slot.owner == null) wall.place(slot, it) })
}

/** Room on the wall for the number of [area], at most [tall] dots high. */
@Composable
fun DotNumber(area: Area, text: String, tall: Int, modifier: Modifier = Modifier) {
    val slot = LocalWall.current.numbers[area.ordinal]
    DotSlot(slot, modifier)
    SideEffect {
        // Something was ticked or money moved. Amounts being hidden or shown is not that.
        if ((area == Area.ROUTINE || area == Area.MONEY) && slot.text != text && slot.text.isNotEmpty() && '•' !in slot.text + text) slot.changed = true
        slot.text = text
        slot.tall = tall
    }
}

/** Room on the wall for the picture that goes with the number. */
@Composable
fun DotStrip(area: Area, strip: Strip?, modifier: Modifier = Modifier) {
    val slot = LocalWall.current.strips[area.ordinal]
    DotSlot(slot, modifier.fillMaxWidth().height(with(LocalDensity.current) { (rememberPitch() * STRIP_DOTS).toDp() }))
    SideEffect { slot.strip = strip }
}

/** The number at the top of an open page, on the wall. */
@Composable
fun DotHero(area: Area, text: String, strip: Strip?, description: String, modifier: Modifier = Modifier) {
    val dots = rememberPitch()
    val pitch = with(LocalDensity.current) { dots.toDp() }
    val tall = if (LocalConfiguration.current.screenHeightDp < 520) 12 else 20
    val field = LocalWall.current.field
    // Any digits do: they are all as wide, and a running clock must not make the page jump.
    val shape = text.map { if (it.isDigit()) '0' else it }.joinToString("")
    BoxWithConstraints(modifier.fillMaxWidth().semantics(mergeDescendants = true) { contentDescription = description }) {
        val rows = remember(shape, dots, constraints.maxWidth, tall) {
            field.fit(shape, constraints.maxWidth / dots, tall).height + if (',' in shape) 3 else 1
        }
        Column {
            DotNumber(area, text, tall, Modifier.fillMaxWidth().height(pitch * rows))
            Box(Modifier.height(pitch * 2))
            DotStrip(area, strip)
            Box(Modifier.height(pitch))
        }
    }
}

/** A number in dots away from the wall, [size] tall, in the accent colour. It only moves while the number changes. */
@Composable
fun DotText(text: String, size: Dp, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current.applicationContext
    val pitch = rememberPitch()
    val density = LocalDensity.current
    val accent = LocalPalette.current.accent
    val hue = Area.entries.firstOrNull { it.colors.accent == accent }?.ordinal ?: HUE_WHITE
    val field = remember { DotField(DotFont.of(ctx)).also { it.still = motionOff(ctx) } }
    val frame = remember { mutableLongStateOf(0L) }
    val rows = with(density) { (size.toPx() / pitch).roundToInt() }.coerceAtLeast(8)
    val tail = if (',' in text) 2 else 0

    BoxWithConstraints(modifier.semantics { contentDescription = text }) {
        val word = remember(text, rows, pitch, constraints.maxWidth) {
            val fits = if (constraints.hasBoundedWidth) constraints.maxWidth / pitch else 200
            field.fit(text, fits, (rows * 0.8f).roundToInt())
        }
        val width = with(density) { if (constraints.hasFixedWidth) constraints.maxWidth.toDp() else (word.width * pitch).toDp() }
        val box = Size(with(density) { width.toPx() }, (rows * pitch).toFloat())
        LaunchedEffect(word, box, hue) {
            field.resize(box.width.toInt(), box.height.toInt(), pitch)
            field.clear()
            field.write(word, 0, max(0, (rows - word.height - tail) / 2 + 1), hue)
            // Long enough for every dot to arrive.
            var left = 0.6f
            var last = 0L
            while (left > 0f) withFrameNanos { t ->
                val dt = if (last == 0L) 0.016f else ((t - last) / 1e9f).coerceIn(0.001f, 0.1f)
                last = t
                left -= dt
                field.step(dt)
                frame.longValue++
            }
        }
        Canvas(Modifier.width(width).height(with(density) { box.height.toDp() })) {
            frame.longValue
            drawIntoCanvas { field.draw(it.nativeCanvas) }
        }
    }
}

/** The whole screen while something rings: rings of light around the time, going dark from the top as [held] grows. */
@Composable
fun DotRinging(text: String, area: Area, centre: Float, held: () -> Float, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current.applicationContext
    val pitch = rememberPitch()
    val field = remember { DotField(DotFont.of(ctx)).also { it.still = motionOff(ctx) } }
    val frame = remember { mutableLongStateOf(0L) }
    val time = remember { floatArrayOf(0f) }
    Frames(null, { if (field.still) 200 else 22 }) { dt ->
        time[0] += dt
        if (field.cols > 0) {
            field.clear()
            val word = field.fit(text, field.cols - 4, min(20, field.rows / 4))
            val top = (field.rows * centre - word.height / 2f).roundToInt()
            val cx = field.cols / 2f
            val cy = top + word.height / 2f
            val dark = held() * 1.05f * field.rows
            for (r in 0 until field.rows) {
                if (r < dark) continue
                for (c in 0 until field.cols) {
                    val dx = c - cx
                    val dy = r - cy
                    // Nothing glows right behind the time.
                    val room = ((max(abs(dx) - word.width / 2f, abs(dy) - word.height / 2f) - 1f) / 4f).coerceIn(0f, 1f)
                    if (room == 0f) continue
                    val w = sin(sqrt(dx * dx + dy * dy) * 0.42f - if (field.still) 0f else time[0] * 8f) * 0.5f + 0.5f
                    field.put(c, r, w * w * 0.85f * room, area.ordinal)
                }
            }
            field.write(word, ((field.cols - word.width) / 2f).roundToInt(), top, HUE_WHITE)
            field.step(dt)
        }
        frame.longValue++
    }
    Canvas(modifier) {
        field.resize(size.width.toInt(), size.height.toInt(), pitch)
        frame.longValue
        drawIntoCanvas { field.draw(it.nativeCanvas) }
    }
}
