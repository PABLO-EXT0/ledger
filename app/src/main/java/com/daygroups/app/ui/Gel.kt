package com.daygroups.app.ui

import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.Rect
import android.util.LruCache
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.daygroups.app.ui.theme.Gel
import com.daygroups.app.ui.theme.LocalPalette
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** What a piece of gel is for: the next step, anything else that can be pressed, or a hollow in the ground to put things in. */
enum class Gum { STRONG, MILD, HOLLOW }

/** The gel of the web screens for rounded boxes: gel() of jelly-gel.js and FRAG of jelly-sprites.js, worked out once for each size. */
internal object GelLight {
    private const val SUN_X = -0.55f
    private const val SUN_Y = -0.835f

    /** A picture that is stretched along its middle column and row. [pad] is the room round it for its shadow. */
    class Piece(val bitmap: Bitmap, val pad: Int, val scale: Float)

    private data class Key(val h: Int, val corner: Int, val bevel: Int, val gel: Gel, val hollow: Boolean, val scale: Float)

    private val kept = object : LruCache<Key, Piece>(8 * 1024 * 1024) {
        override fun sizeOf(key: Key, value: Piece) = value.bitmap.byteCount
    }

    /** The piece for a box [w] by [h] dp. Only its ends are drawn; [draw] stretches the rest. */
    fun piece(w: Float, h: Float, corner: Float, bevel: Float, gel: Gel, hollow: Boolean, density: Float): Piece {
        val s = min(density, 2f)
        val r = min(corner, min(w, h) / 2)
        val b = min(bevel, r)
        val tall = min(h, 2 * r + 2f)
        val key = Key((tall * s).roundToInt(), (r * s).roundToInt(), (b * s).roundToInt(), gel, hollow, s)
        if (key.h < 2 || key.bevel < 1) return EMPTY
        return kept.get(key) ?: render(key).also { kept.put(key, it) }
    }

    private val EMPTY = Piece(Bitmap.createBitmap(3, 3, Bitmap.Config.ARGB_8888), 0, 1f)

    private val paint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val src = Rect()
    private val dst = Rect()

    /** Lays [p] over the box at [left], [top], [w] by [h] pixels. Main thread only. */
    fun draw(canvas: android.graphics.Canvas, p: Piece, left: Float, top: Float, w: Float, h: Float, density: Float, alpha: Float) {
        val bw = p.bitmap.width
        val bh = p.bitmap.height
        val k = density / p.scale
        val pad = p.pad * k
        val x0 = (left - pad).roundToInt()
        val y0 = (top - pad).roundToInt()
        val x3 = (left + w + pad).roundToInt()
        val y3 = (top + h + pad).roundToInt()
        val cx = min(((bw / 2) * k).roundToInt(), (x3 - x0) / 2)
        val whole = abs((y3 - y0) - bh * k) < 1.5f * k
        val cy = min(((bh / 2) * k).roundToInt(), (y3 - y0) / 2)
        paint.alpha = (alpha * 255).roundToInt().coerceIn(0, 255)
        for (row in 0 until if (whole) 1 else 3) for (col in 0 until 3) {
            if (whole) { src.top = 0; src.bottom = bh; dst.top = y0; dst.bottom = y3 } else {
                src.top = if (row == 0) 0 else if (row == 1) bh / 2 else bh / 2 + 1
                src.bottom = if (row == 0) bh / 2 else if (row == 1) bh / 2 + 1 else bh
                dst.top = if (row == 0) y0 else if (row == 1) y0 + cy else y3 - cy
                dst.bottom = if (row == 0) y0 + cy else if (row == 1) y3 - cy else y3
            }
            src.left = if (col == 0) 0 else if (col == 1) bw / 2 else bw / 2 + 1
            src.right = if (col == 0) bw / 2 else if (col == 1) bw / 2 + 1 else bw
            dst.left = if (col == 0) x0 else if (col == 1) x0 + cx else x3 - cx
            dst.right = if (col == 0) x0 + cx else if (col == 1) x3 - cx else x3
            if (!dst.isEmpty) canvas.drawBitmap(p.bitmap, src, dst, paint)
        }
    }

    private fun step(a: Float, b: Float, x: Float): Float {
        val t = ((x - a) / (b - a)).coerceIn(0f, 1f)
        return t * t * (3 - 2 * t)
    }

    // The colour being worked on. One picture is made at a time.
    private var cr = 0f
    private var cg = 0f
    private var cb = 0f

    private fun mix(c: FloatArray, t: Float) {
        cr += (c[0] - cr) * t
        cg += (c[1] - cg) * t
        cb += (c[2] - cb) * t
    }

    // What lies in the pixel so far, premultiplied.
    private var or = 0f
    private var og = 0f
    private var ob = 0f
    private var oa = 0f

    private fun over(c: FloatArray, al: Float) {
        or = or * (1 - al) + c[0] * al
        og = og * (1 - al) + c[1] * al
        ob = ob * (1 - al) + c[2] * al
        oa = oa * (1 - al) + al
    }

    private fun byte(v: Float) = (v * 255 + 0.5f).toInt().coerceIn(0, 255)

    /** Distance to the outline of a rounded box in the middle, below 0 inside. */
    private fun box(x: Float, y: Float, hw: Float, hh: Float, r: Float): Float {
        val ax = abs(x) - hw + r
        val ay = abs(y) - hh + r
        return if (ax > 0 && ay > 0) sqrt(ax * ax + ay * ay) - r else max(ax, ay) - r
    }

    private fun rgb(c: Color) = floatArrayOf(c.red, c.green, c.blue)

    @Synchronized
    private fun render(k: Key): Piece {
        val g = k.gel
        val deep = rgb(g.deep)
        val body = rgb(g.body)
        val glow = rgb(g.glow)
        val lite = rgb(g.lite)
        val ground = rgb(g.ground)
        val shade = rgb(g.shade)
        val spot = rgb(g.spot)
        val edge = FloatArray(3) { deep[it] * 0.8f }
        val half = FloatArray(3) { body[it] + (glow[it] - body[it]) * 0.45f }
        val white = floatArrayOf(1f, 1f, 1f)
        val bev = k.bevel.toFloat()
        val r = k.corner.toFloat()
        val pad = if (k.hollow) 3 else ceil(bev * if (g.lamp) 1.25f else 0.95f).toInt() + 2
        val hw = r + 0.5f
        val hh = k.h / 2f
        val w = k.corner * 2 + 1 + pad * 2
        val h = k.h + pad * 2
        val out = IntArray(w * h)

        for (py in 0 until h) for (px in 0 until w) {
            val x = px + 0.5f - w / 2f
            val y = py + 0.5f - h / 2f
            val ax = abs(x) - hw + r
            val ay = abs(y) - hh + r
            // How far outside the outline, and which way is out.
            val d: Float
            var gx = 0f
            var gy = 0f
            if (ax > 0 && ay > 0) {
                val l = sqrt(ax * ax + ay * ay)
                d = l - r
                gx = if (x < 0) -ax / l else ax / l
                gy = if (y < 0) -ay / l else ay / l
            } else if (ax > ay) {
                d = ax - r
                gx = if (x < 0) -1f else 1f
            } else {
                d = ay - r
                gy = if (y < 0) -1f else 1f
            }
            val a = (0.5f - d).coerceIn(0f, 1f)
            val t = (1f + d / bev).coerceIn(0f, 1f)
            or = 0f; og = 0f; ob = 0f; oa = 0f
            if (k.hollow) {
                if (a > 0f || d < 2f) {
                    val face = gx * SUN_X + gy * SUN_Y
                    val inShade = step(-bev * 1.15f, bev * 0.55f, box(x + SUN_X * bev, y + SUN_Y * bev, hw, hh, r))
                    val wall = t * t * (3 - 2 * t)
                    over(shade, (0.13f + inShade * 0.34f + wall * step(-0.1f, 0.9f, face) * 0.22f).coerceIn(0f, 1f) * a)
                    over(lite, wall * step(0f, 0.85f, -face) * 0.62f * a)
                    over(lite, (1f - abs(d - 0.9f) / 1.1f).coerceIn(0f, 1f) * step(0.15f, 0.9f, -face) * 0.75f)
                }
            } else {
                if (a < 1f) {
                    if (g.lamp) over(spot, exp(-max(d, 0f) / (bev * 0.55f)) * 0.62f * step(pad.toFloat(), pad * 0.55f, d))
                    else {
                        val ox = -SUN_X * bev * 0.62f
                        val oy = -SUN_Y * bev * 0.62f
                        over(shade, step(bev * 0.62f, -bev * 0.5f, box(x - ox, y - oy, hw, hh, r)) * 0.5f)
                        over(spot, step(bev * 0.34f, -bev * 0.3f, box(x - ox * 0.55f, y - oy * 0.55f, hw, hh, r)) * 0.9f)
                    }
                }
                if (a > 0f) {
                    val ux = x / hw
                    val uy = y / hh
                    light(
                        gx * t + ux * 0.16f, gy * t + uy * 0.16f, sqrt(max(1 - t * t, 0f)) + 0.0001f, x / bev * 0.12f, y / bev * 0.12f,
                        step(-0.2f, 1.5f, ux * 0.35f + uy * 0.95f), if (g.lamp) 1f else 0f, g.wet, deep, body, glow, lite, ground, edge, half, white
                    )
                    or = or * (1 - a) + cr * a
                    og = og * (1 - a) + cg * a
                    ob = ob * (1 - a) + cb * a
                    oa = oa * (1 - a) + a
                }
            }
            if (oa > 0.003f) {
                out[py * w + px] = (byte(oa) shl 24) or (byte(or / oa) shl 16) or (byte(og / oa) shl 8) or byte(ob / oa)
            }
        }
        return Piece(Bitmap.createBitmap(out, w, h, Bitmap.Config.ARGB_8888), pad, k.scale)
    }

    /** The one light of the app, line for line gel() in jelly-gel.js without the liquid level. */
    private fun light(
        nx0: Float, ny0: Float, h: Float, qx: Float, qy: Float, tilt: Float, night: Float, wet: Float,
        deep: FloatArray, body: FloatArray, glow: FloatArray, lite: FloatArray, ground: FloatArray, edge: FloatArray, half: FloatArray, white: FloatArray
    ) {
        val swell = 0.045f * h.coerceIn(0f, 1f)
        val nx = nx0 + swell * sin(qy * 17 + qx * 9)
        val ny = ny0 + swell * sin(qx * 15 - qy * 11 + 2)
        val l = sqrt(nx * nx + ny * ny)
        val t = l / sqrt(l * l + h * h + 1e-6f)
        val e = t * (t + (1 - t) * 0.55f)
        val face = (nx * SUN_X + ny * SUN_Y) / max(l, 0.0001f) * step(0f, 0.34f, l)
        val thick = h.coerceIn(0f, 1.4f)
        cr = body[0]; cg = body[1]; cb = body[2]
        mix(deep, thick * thick * thick * 0.5f)
        mix(half, tilt * 0.5f)
        mix(deep, step(0.1f, 1f, face * t) * 0.55f)
        val side = 1 - step(-0.75f, 0.1f, face)
        val pool = side * step(0f, 0.92f, t)
        mix(body, pool * 0.8f)
        mix(glow, step(0.22f, 0.95f, pool))
        mix(lite, step(0.72f, 1f, pool) * (1 - step(0.9f, 1f, t)) * 0.55f)
        if (night > 0f) {
            val heart = step(0.25f, 1.25f, thick) * (0.8f + 0.35f * tilt) * 0.8f
            val s = step(0f, 0.55f, thick)
            fun lamp(i: Int): Float {
                val inner = deep[i] + (body[i] - deep[i]) * s
                val lit = inner + (glow[i] - inner) * heart
                return lit + (glow[i] - lit) * pool * 0.35f
            }
            cr = lamp(0); cg = lamp(1); cb = lamp(2)
        }
        mix(edge, step(0.8f, 1f, t) * (0.5f - 0.4f * side))
        mix(lite, step(0.08f, 0.3f, face) * step(0.22f, 0.27f, e) * (1 - step(0.86f, 0.93f, e)) * 0.13f)
        val w = 0.015f + 0.135f * step(0.35f, 0.97f, face)
        val hi = (1 - step(0.665f, 0.70f, e)) * step(0.665f - w * 1.5f - 0.05f, 0.665f - w * 1.1f, e) * step(0.24f, 0.5f, face)
        mix(white, hi * wet * (0.55f + 0.45f * step(0.4f, 0.85f, face)))
        mix(white, step(0.03f, 0.07f, face) * (1 - step(0.19f, 0.24f, face)) * step(0.55f, 0.58f, e) * (1 - step(0.66f, 0.69f, e)) * wet * 0.8f)
        mix(lite, step(0.76f, 0.8f, e) * (1 - step(0.86f, 0.9f, e)) * step(0.55f, 0.9f, -face) * 0.6f)
        mix(ground, t.pow(10) * 0.22f)
    }
}

/** Draws a piece of gel in the middle of whatever else is being drawn. */
internal fun DrawScope.gel(gel: Gel, at: Offset, size: Size, corner: Dp, bevel: Dp, hollow: Boolean = false, alpha: Float = 1f) {
    if (size.width < 1f || size.height < 1f) return
    if (gel.flat) return flat(gel.body, at, size, corner, alpha)
    val p = GelLight.piece(size.width / density, size.height / density, corner.value, bevel.value, gel, hollow, density)
    drawIntoCanvas { GelLight.draw(it.nativeCanvas, p, at.x, at.y, size.width, size.height, density, alpha) }
}

/** The corners of the Classic look, which are tighter than those of the gel. */
internal fun flatCorner(corner: Dp): Dp = if (corner >= 28.dp) 18.dp else minOf(corner, 14.dp)

private fun DrawScope.flat(color: Color, at: Offset, size: Size, corner: Dp, alpha: Float) {
    val r = min(flatCorner(corner).toPx(), min(size.width, size.height) / 2)
    drawRoundRect(color, at, size, CornerRadius(r), alpha = alpha)
}

/** Lays a piece of gel under the content. Its shadow falls outside, so nothing above it may clip. */
@Composable
fun Modifier.gel(kind: Gum = Gum.MILD, corner: Dp = 30.dp, bevel: Dp = 21.dp, alpha: Float = 1f): Modifier {
    val p = LocalPalette.current
    val gel = when (kind) { Gum.STRONG -> p.strong; Gum.MILD -> p.mild; Gum.HOLLOW -> p.hollow }
    if (gel.flat) return drawBehind { flat(gel.body, Offset.Zero, size, corner, alpha) }
    return drawWithCache {
        val piece = GelLight.piece(size.width / density, size.height / density, corner.value, bevel.value, gel, kind == Gum.HOLLOW, density)
        onDrawBehind { drawIntoCanvas { GelLight.draw(it.nativeCanvas, piece, 0f, 0f, size.width, size.height, density, alpha) } }
    }
}

/** Gives way under the finger and springs back; shows a ring while a keyboard is on it. */
@Composable
fun Modifier.squish(source: InteractionSource, corner: Dp = 30.dp): Modifier {
    val press = remember(source) { Animatable(0f) }
    LaunchedEffect(source) {
        var down: Job? = null
        source.interactions.collect { i ->
            when (i) {
                is PressInteraction.Press -> { down?.cancel(); down = launch { press.animateTo(1f, tween(70)) } }
                // A quick tap still gets all the way down before it comes back.
                is PressInteraction.Release, is PressInteraction.Cancel -> {
                    val before = down
                    down = launch { before?.join(); press.animateTo(0f, spring(dampingRatio = 0.34f, stiffness = 520f)) }
                }
            }
        }
    }
    val focused by source.collectIsFocusedAsState()
    val palette = LocalPalette.current
    val ring = palette.text
    // The Classic look does not move under a finger: it lightens.
    val flat = palette.classic
    return graphicsLayer {
        if (flat) return@graphicsLayer
        // A long row gives as much under a finger as a small button, not as much more as it is wider.
        val give = min(1f, 150.dp.toPx() / max(size.width, 1f))
        scaleX = 1f + 0.045f * press.value * give
        scaleY = 1f - 0.11f * press.value * min(1f, 90.dp.toPx() / max(size.height, 1f))
        translationY = 1.5.dp.toPx() * press.value
    }.drawWithCache {
        onDrawWithContent {
            drawContent()
            val r = if (flat) flatCorner(corner) else corner
            if (flat && press.value > 0f) drawRoundRect(ring, cornerRadius = CornerRadius(r.toPx()), alpha = 0.12f * press.value.coerceIn(0f, 1f))
            if (focused) {
                val o = 4.dp.toPx()
                drawRoundRect(ring, Offset(-o, -o), Size(size.width + 2 * o, size.height + 2 * o), CornerRadius(r.toPx() + o), Stroke(3.dp.toPx()))
            }
        }
    }
}
