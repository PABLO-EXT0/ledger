package com.daygroups.app.ui.sand

import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.Rect
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.daygroups.app.ui.theme.Area
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

private const val FLYING = 2600

/**
 * The bed of sand at the foot of the start screen: a small grid, one pixel to a cell, that only runs while something
 * falls or slides. [layers] are the day's sand by area, in cells of height, from the bottom.
 */
class Bed {
    private var w = 0
    private var h = 0
    private var grid = ByteArray(0)
    private var pixels = IntArray(0)
    private var image: Bitmap? = null
    private var shown = IntArray(0)
    private var live = 0
    private var dirty = true

    private val fx = FloatArray(FLYING)
    private val fy = FloatArray(FLYING)
    private val fu = FloatArray(FLYING)
    private val fv = FloatArray(FLYING)
    private val fa = ByteArray(FLYING)
    private var flying = 0
    private val spray = Array(SandColors.size) { ToneBatch(64) }
    // How much the day is shrunk so that all of it fits in the bed.
    private var fit = 1f

    // Deeper sand is darker.
    private val ramps = floatArrayOf(1.12f, 0.96f, 0.86f, 0.78f, 0.7f, 0.62f).map { k ->
        SandColors.map { sandRamp(it.toArgb(), k) }
    }

    /** Whether anything is still falling or sliding. */
    val active get() = live > 0 || flying > 0

    /** How much sand there is, in the bed and in the air. */
    val grains get() = grid.count { it.toInt() != 0 } + flying

    fun size(cols: Int, rows: Int) {
        if (cols == w && rows == h || cols <= 0 || rows <= 0) return
        w = cols
        h = rows
        grid = ByteArray(w * h)
        pixels = IntArray(w * h)
        image = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        shown = IntArray(0)
        flying = 0
    }

    private fun top(x: Int): Int {
        var y = 0
        while (y < h && grid[y * w + x].toInt() == 0) y++
        return y
    }

    /** Lays a grain on column [x], or on the nearest one with room. No other grain is ever moved or lost for it. */
    private fun lay(x: Int, area: Int, r: Random) {
        for (d in 0 until w) {
            for (side in 0..1) {
                val nx = if (side == 0) x - d else x + d
                if (nx < 0 || nx >= w || grid[2 * w + nx].toInt() != 0) continue
                val t = top(nx)
                grid[(t - 1) * w + nx] = (1 + area * 16 + 4 + r.nextInt(8)).toByte()
                return
            }
        }
    }

    /** At most 1, so that the day fills the bed without running out over its top. */
    private fun fitFor(layers: IntArray): Float {
        val tall = layers.sumOf { if (it > 0) it * 1.2 + 1 else 0.0 }.toFloat()
        return if (tall <= 0f) 1f else min(1f, h * 0.9f / tall)
    }

    private fun build(layers: IntArray) {
        grid.fill(0)
        val r = Random(11)
        fit = fitFor(layers)
        var z = 2f
        layers.forEachIndexed { area, tall ->
            if (tall <= 0) return@forEachIndexed
            z += 1.7f
            for (x in 0 until w) {
                val u = x / w.toFloat()
                val n = tall * fit * (1f + 0.22f * sin(u * 5 + z * 2.1f) + 0.1f * sin(u * 13 + z)) + r.nextFloat()
                repeat(n.roundToInt().coerceAtLeast(0)) { lay(x, area, r) }
            }
        }
        live = 40
        dirty = true
    }

    /** Takes the day's sand: what is new falls in from above, what was taken back is lifted out. */
    fun pour(layers: IntArray, still: Boolean) {
        if (w == 0 || layers.contentEquals(shown)) return
        val old = shown
        shown = layers.copyOf()
        // Built anew too when the day has outgrown the bed and has to be drawn smaller.
        if (still || old.size != layers.size || layers.indices.any { layers[it] < old[it] } || fitFor(layers) < fit * 0.9f) {
            build(layers)
            flying = 0
            return
        }
        for (area in layers.indices) {
            var n = ((layers[area] - old[area]) * w * fit).roundToInt()
            while (n-- > 0) {
                if (flying == FLYING) {
                    build(layers)
                    flying = 0
                    return
                }
                // Across the whole bed, so that the layers stay layers.
                fx[flying] = Random.nextFloat() * (w - 1)
                fy[flying] = -Random.nextFloat() * h * 1.6f
                fu[flying] = (Random.nextFloat() - 0.5f) * 1.4f
                fv[flying] = Random.nextFloat()
                fa[flying] = area.toByte()
                flying++
            }
        }
    }

    /** A fountain out of the bed, as when everything is done. */
    fun burst(area: Int) {
        for (i in 0 until 700) {
            if (flying == FLYING || w == 0) return
            val x = w / 2 + Random.nextInt(-10, 11)
            fx[flying] = x.toFloat()
            fy[flying] = (top(x.coerceIn(0, w - 1)) - 1).toFloat()
            fu[flying] = (Random.nextFloat() - 0.5f) * 3.4f
            fv[flying] = -(1.5f + Random.nextFloat() * 3f)
            fa[flying] = area.toByte()
            flying++
        }
    }

    /** A finger through the sand at a cell, moving by [du], [dv]. */
    fun dig(cx: Int, cy: Int, du: Float, dv: Float) {
        val r = 11
        for (y in max(0, cy - r) until min(h, cy + r)) for (x in max(0, cx - r) until min(w, cx + r)) {
            val i = y * w + x
            val g = grid[i].toInt()
            if (g == 0 || (x - cx) * (x - cx) + (y - cy) * (y - cy) > r * r || Random.nextFloat() < 0.5f || flying == FLYING) continue
            grid[i] = 0
            fx[flying] = x.toFloat()
            fy[flying] = y.toFloat()
            fu[flying] = du.coerceIn(-8f, 8f) * 0.4f + (Random.nextFloat() - 0.5f)
            fv[flying] = -0.8f - Random.nextFloat() * 2f + dv.coerceIn(-8f, 2f) * 0.3f
            fa[flying] = ((g - 1) / 16).toByte()
            flying++
        }
        live = 60
        dirty = true
    }

    private fun settle(): Boolean {
        var moved = false
        for (y in h - 2 downTo 0) {
            val flip = Random.nextBoolean()
            for (i in 0 until w) {
                val x = if (flip) i else w - 1 - i
                val o = y * w + x
                val v = grid[o]
                if (v.toInt() == 0) continue
                var to = o + w
                if (grid[to].toInt() != 0) {
                    val s = if (Random.nextBoolean()) 1 else -1
                    to = -1
                    for (d in intArrayOf(s, -s)) {
                        val nx = x + d
                        if (nx < 0 || nx >= w || grid[o + d].toInt() != 0) continue
                        if (grid[o + w + d].toInt() == 0) {
                            to = o + w + d
                            break
                        }
                    }
                }
                if (to >= 0) {
                    grid[to] = v
                    grid[o] = 0
                    moved = true
                }
            }
        }
        return moved
    }

    fun step() {
        var i = 0
        var kept = 0
        while (i < flying) {
            fv[i] += 0.22f
            val x = fx[i] + fu[i]
            val y = fy[i] + fv[i]
            val col = x.toInt().coerceIn(0, w - 1)
            if (fv[i] > 0 && y >= top(col) - 1) {
                lay(col, fa[i].toInt(), Random)
                live = 30
            } else {
                // Off a wall of the bed a grain bounces back, or swiped sand would all stack up at the edges.
                val wall = x < 0f || x > w - 1
                fx[kept] = x.coerceIn(0f, (w - 1).toFloat())
                fy[kept] = y
                fu[kept] = if (wall) -fu[i] * 0.5f else fu[i]
                fv[kept] = fv[i]
                fa[kept] = fa[i]
                kept++
            }
            i++
        }
        flying = kept
        if (live > 0) live = if (settle()) live - 1 else 0
        dirty = true
    }

    fun draw(canvas: android.graphics.Canvas, cell: Float, height: Float, paint: Paint, grain: Paint) {
        val bitmap = image ?: return
        if (dirty) {
            pixels.fill(0)
            for (x in 0 until w) {
                var depth = 0
                for (y in top(x) until h) {
                    val g = grid[y * w + x].toInt() and 0xFF
                    if (g != 0) {
                        val d = depth
                        val l = if (d < 2) 0 else if (d < 9) 1 else if (d < 19) 2 else if (d < 31) 3 else if (d < 45) 4 else 5
                        pixels[y * w + x] = ramps[l][(g - 1) / 16][(g - 1) % 16]
                    }
                    depth++
                }
            }
            bitmap.setPixels(pixels, 0, w, 0, 0, w, h)
            dirty = false
        }
        val top = height - h * cell
        canvas.drawBitmap(bitmap, Rect(0, 0, w, h), android.graphics.RectF(0f, top, w * cell, height), paint)
        // Gathered by color: thousands of grains one at a time are too slow.
        spray.forEach { it.clear() }
        for (i in 0 until flying) spray[fa[i].toInt()].add(4 + i % 9, fx[i] * cell, top + fy[i] * cell)
        spray.forEachIndexed { area, batch -> batch.draw(canvas, ramps[0][area], grain) }
    }
}

/** The bed outlives the start screen, so that what was done in an area is seen falling in on the way back. */
object DayBed {
    val bed = Bed()
}

/** Shows [bed] with [layers] in it; a finger can dig in it, and a tap calls [onTap]. */
@Composable
fun SandBed(bed: Bed, layers: IntArray?, celebrate: Int, description: String, modifier: Modifier = Modifier, onTap: () -> Unit) {
    val ctx = LocalContext.current.applicationContext
    val still = remember { sandStill(ctx) }
    val cell = with(LocalDensity.current) { max(2f, 1.5.dp.toPx().roundToInt().toFloat()) }
    val paint = remember { Paint().apply { isFilterBitmap = false } }
    val grain = remember(cell) { grainPaint(cell * 1.3f) }
    var wake by remember { mutableIntStateOf(0) }
    var frame by remember { mutableIntStateOf(0) }
    // Whether frames are already being asked for, so that a moving finger does not start them over each time.
    val running = remember { booleanArrayOf(false) }
    val owner = LocalLifecycleOwner.current
    val tap by rememberUpdatedState(onTap)
    LaunchedEffect(celebrate) {
        if (celebrate > 0 && !still) {
            bed.burst(Area.ROUTINE.ordinal + 1)
            wake++
        }
    }
    // The grid has its size from the layout, so that sand can be poured before anything was drawn.
    var room by remember { mutableStateOf(IntSize.Zero) }
    LaunchedEffect(wake, layers?.contentHashCode(), owner, room) {
        // Nothing is poured until the day is read, or it would all fall in again on every start.
        if (room == IntSize.Zero || layers == null) return@LaunchedEffect
        owner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            bed.pour(layers, still)
            frame++
            var left = 600
            running[0] = true
            try {
                while (bed.active && left-- > 0) withFrameNanos {
                    bed.step()
                    frame++
                }
            } finally {
                running[0] = false
            }
        }
    }
    Canvas(
        modifier
            .onSizeChanged {
                bed.size((it.width / cell).toInt() + 1, (it.height / cell).toInt())
                room = it
            }
            .semantics {
                contentDescription = description
                onClick("Open the jars") { tap(); true }
            }
            .pointerInput(bed) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    var last: Offset = down.position
                    var moved = false
                    while (true) {
                        val p = awaitPointerEvent().changes.first()
                        if (!p.pressed) {
                            if (!moved) tap()
                            break
                        }
                        if ((p.position - down.position).getDistance() > viewConfiguration.touchSlop) moved = true
                        if (moved && !still) {
                            val top = size.height - (size.height / cell).toInt() * cell
                            bed.dig((p.position.x / cell).toInt(), ((p.position.y - top) / cell).toInt(), (p.position.x - last.x) / cell, (p.position.y - last.y) / cell)
                            if (!running[0]) wake++
                        }
                        last = p.position
                        p.consume()
                    }
                }
            }
            // A layer of its own: falling sand must not make the rest of the screen draw again.
            .graphicsLayer()
    ) {
        frame
        drawIntoCanvas { bed.draw(it.nativeCanvas, cell, size.height, paint, grain) }
    }
}
