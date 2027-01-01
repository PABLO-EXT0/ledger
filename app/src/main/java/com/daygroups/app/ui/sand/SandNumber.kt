package com.daygroups.app.ui.sand

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.daygroups.app.ui.theme.LocalPalette
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt
import kotlin.random.Random

/** Where the grains of one character lie, from its left edge and the baseline, and how much light each gets. */
private class Glyph(val dx: FloatArray, val dy: FloatArray, val tone: ByteArray, val advance: Float)

private val glyphs = object : LinkedHashMap<String, Glyph>(64, 0.75f, true) {
    override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Glyph>?) = size > 120
}

private fun textPaint(face: Typeface, size: Float) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    typeface = face
    textSize = size
    fontFeatureSettings = "tnum"
    color = -1
    // A heavier figure holds more sand than the bold does on its own.
    style = Paint.Style.FILL_AND_STROKE
    strokeWidth = size * 0.025f
}

/** Lit from the top left, so that a number looks heaped up and not flat. */
private fun glyph(ch: Char, size: Float, step: Float, face: Typeface): Glyph = synchronized(glyphs) {
    glyphs.getOrPut("$ch ${size.roundToInt()} ${(step * 10).roundToInt()}") {
        val paint = textPaint(face, size)
        val advance = paint.measureText(ch.toString())
        val w = (advance + size * 0.1f).toInt() + 2
        val h = (size * 1.25f).toInt() + 2
        val base = size * 0.95f
        val image = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        Canvas(image).drawText(ch.toString(), size * 0.05f, base, paint)
        val px = IntArray(w * h)
        image.getPixels(px, 0, w, 0, 0, w, h)
        image.recycle()
        fun a(x: Float, y: Float): Float = if (x < 0 || y < 0 || x >= w || y >= h) 0f else (px[y.toInt() * w + x.toInt()] ushr 24) / 255f
        val r = Random(ch.code * 31 + 7)
        fun jitter(k: Float) = (r.nextFloat() - 0.5f) * 2 * k
        val xs = ArrayList<Float>()
        val ys = ArrayList<Float>()
        val tones = ArrayList<Byte>()
        val u = size / 90f
        var y = 0f
        while (y < h) {
            var x = 0f
            while (x < w) {
                val gx = x + jitter(step * 0.34f)
                val gy = y + jitter(step * 0.34f)
                if (a(gx, gy) >= 0.5f) {
                    var e = 0f
                    for (o in floatArrayOf(2f, 4f, 6.5f)) {
                        val q = o * u
                        e += a(gx + q * 0.7f, gy + q) - a(gx - q * 0.7f, gy - q)
                    }
                    xs.add(gx - size * 0.05f)
                    ys.add(gy - base)
                    tones.add((8.2f + e * 1.9f + jitter(2.1f) + if (r.nextFloat() > 0.985f) 4 else 0).roundToInt().coerceIn(0, 15).toByte())
                }
                x += step
            }
            y += step
        }
        Glyph(xs.toFloatArray(), ys.toFloatArray(), tones.toByteArray(), advance)
    }
}

/** The grains of one place in the number. */
private class Cell {
    var ch = ' '
    var n = 0
    var x = FloatArray(0)
    var y = FloatArray(0)
    var u = FloatArray(0)
    var v = FloatArray(0)
    var tx = FloatArray(0)
    var ty = FloatArray(0)
    var wait = FloatArray(0)
    var tone = ByteArray(0)
}

private class Grains(private val still: Boolean, private val face: Typeface) {
    private val cells = ArrayList<Cell>()
    private val batch = ToneBatch()
    var grain = 3f
        private set
    var moving by mutableStateOf(false)
        private set
    private var fingerX = 0f
    private var fingerY = 0f
    private var finger = false
    private var glint = -1f
    private var left = 0f
    private var width = 0f
    private var size = 0f
    private var key = ""

    /** Sets the number out in a box; only what changed is set in motion. */
    fun aim(text: String, boxW: Float, boxH: Float, density: Float, centred: Boolean) {
        val k = "$text $boxW $boxH"
        if (k == key || boxW <= 0 || boxH <= 0 || text.isEmpty()) return
        key = k
        val probe = textPaint(face, 100f)
        // Digits of the same width, so a running clock does not breathe.
        val shape = text.map { if (it.isDigit()) '0' else it }.joinToString("")
        val wide = probe.measureText(shape) / 100f
        val tail = if (',' in text) 0.9f else 0.76f
        size = min(boxH / tail, boxW / wide).coerceAtLeast(8f)
        // Coarser grains for very large figures, to stay quick.
        val area = size * size * wide * 0.33f
        val step = max(1.25f * density, sqrt(area / 8500f))
        grain = step * 1.18f
        width = wide * size
        left = if (centred) (boxW - width) / 2 else 0f
        val base = (boxH + size * 0.72f) / 2 - if (',' in text) size * 0.05f else 0f
        var at = left
        // Places are counted from the right, so that 9 to 10 keeps the grains of the last digits.
        val old = cells.toList().asReversed()
        val made = ArrayList<Cell>()
        text.forEachIndexed { i, ch ->
            val g = glyph(ch, size, step, face)
            val was = old.getOrNull(text.length - 1 - i)
            made += place(was, ch, g, at, base, i, boxH)
            at += g.advance
        }
        // The sweep of light only greets a number; a running clock would never rest otherwise.
        glint = if (still || cells.isNotEmpty()) -1f else -0.6f
        cells.clear()
        cells.addAll(made)
        moving = !still
    }

    private fun place(was: Cell?, ch: Char, g: Glyph, at: Float, base: Float, order: Int, boxH: Float): Cell {
        val n = g.dx.size
        val c = Cell()
        c.ch = ch
        c.n = n
        c.tone = g.tone
        c.tx = FloatArray(n) { at + g.dx[it] }
        c.ty = FloatArray(n) { base + g.dy[it] }
        c.x = FloatArray(n)
        c.y = FloatArray(n)
        c.u = FloatArray(n)
        c.v = FloatArray(n)
        c.wait = FloatArray(n)
        val changed = was == null || was.ch != ch
        for (i in 0 until n) {
            if (still) {
                c.x[i] = c.tx[i]
                c.y[i] = c.ty[i]
            } else if (was != null && was.n > 0) {
                val j = if (was.n >= n) (i.toLong() * was.n / n).toInt() else i % was.n
                c.x[i] = was.x[j]
                c.y[i] = was.y[j]
                if (changed) {
                    c.u[i] = (Random.nextFloat() - 0.5f) * 3f
                    c.v[i] = Random.nextFloat() * 2f
                    c.wait[i] = Random.nextFloat() * 6f
                }
            } else {
                c.x[i] = c.tx[i] + (Random.nextFloat() - 0.5f) * 20f
                c.y[i] = c.ty[i] - boxH * (0.4f + Random.nextFloat())
                c.wait[i] = order * 2.5f + (base - c.ty[i]) / size * 14f + Random.nextFloat() * 7f
            }
        }
        return c
    }

    fun touch(x: Float, y: Float, down: Boolean) {
        finger = down && !still
        fingerX = x
        fingerY = y
        if (finger) moving = true
    }

    /** One frame; [k] is how many sixtieths of a second went by. */
    fun step(k: Float) {
        var busy = finger
        val reach = max(30f, size * 0.22f)
        for (c in cells) for (i in 0 until c.n) {
            if (c.wait[i] > 0f) {
                c.wait[i] -= k
                busy = true
                continue
            }
            var au = (c.tx[i] - c.x[i]) * 0.085f
            var av = (c.ty[i] - c.y[i]) * 0.085f
            if (finger) {
                val dx = c.x[i] - fingerX
                val dy = c.y[i] - fingerY
                val d2 = dx * dx + dy * dy
                if (d2 < reach * reach) {
                    val z = (1 - d2 / (reach * reach)) * 7f / sqrt(d2 + 4f)
                    au += dx * z
                    av += dy * z
                }
            }
            c.u[i] = (c.u[i] + au) * 0.74f
            c.v[i] = (c.v[i] + av) * 0.74f
            c.x[i] += c.u[i]
            c.y[i] += c.v[i]
            if (abs(c.u[i]) + abs(c.v[i]) > 0.12f || abs(c.tx[i] - c.x[i]) + abs(c.ty[i] - c.y[i]) > 0.6f) busy = true
        }
        // One sweep of light after the grains have landed, then rest.
        if (!busy && glint >= -0.6f) {
            glint += 0.025f * k
            if (glint > 1.4f) glint = -1f else busy = true
        }
        moving = busy
    }

    fun draw(canvas: android.graphics.Canvas, ramp: IntArray, paint: Paint) {
        batch.clear()
        val sweep = left + width * glint
        for (c in cells) for (i in 0 until c.n) {
            var t = c.tone[i].toInt()
            if (glint >= -0.6f) {
                val d = abs(c.x[i] + c.y[i] * 0.35f - sweep)
                if (d < size * 0.16f) t = min(15, t + if (d < size * 0.07f) 5 else 3)
            }
            batch.add(t, c.x[i], c.y[i])
        }
        batch.draw(canvas, ramp, paint)
    }
}

/** [text] poured in sand of the area's color, as large as the box allows and at most [tall]. */
@Composable
fun SandNumber(text: String, modifier: Modifier = Modifier, centred: Boolean = false, tall: Dp = Dp.Unspecified) {
    val ctx = LocalContext.current.applicationContext
    val density = LocalDensity.current
    val color = LocalPalette.current.accent.toArgb()
    val ramp = remember(color) { sandRamp(color) }
    val grains = remember { Grains(sandStill(ctx), SandFont.of(ctx)) }
    var wake by remember { mutableIntStateOf(0) }
    var frame by remember { mutableIntStateOf(0) }
    val owner = LocalLifecycleOwner.current
    BoxWithConstraints(modifier) {
        val w = if (constraints.hasBoundedWidth) constraints.maxWidth.toFloat() else with(density) { 320.dp.toPx() }
        var h = if (constraints.hasBoundedHeight) constraints.maxHeight.toFloat() else with(density) { 120.dp.toPx() }
        if (tall != Dp.Unspecified) h = min(h, with(density) { tall.toPx() })
        val paint = remember { grainPaint(3f) }
        LaunchedEffect(text, w, h, wake, owner) {
            // Does nothing when only a finger woke it.
            grains.aim(text, w, h, density.density, centred)
            frame++
            owner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                var last = 0L
                // Nothing at rest asks for a frame.
                while (grains.moving) withFrameNanos { t ->
                    grains.step(if (last == 0L) 1f else ((t - last) / 16_666_667f).coerceIn(0.5f, 3f))
                    last = t
                    frame++
                }
            }
        }
        // Room around the box, so that the layer the resting grains are kept in does not cut any off.
        val bleed = with(density) { 8.dp.roundToPx() }
        androidx.compose.foundation.Canvas(
            Modifier.fillMaxSize().layout { measurable, c ->
                val p = measurable.measure(Constraints.fixed(c.maxWidth + bleed * 2, c.maxHeight + bleed * 2))
                layout(c.maxWidth, c.maxHeight) { p.place(-bleed, -bleed) }
            }
            // Resting grains are drawn once and kept as a picture; tens of thousands of them are too many to draw
            // again every time something else on the screen moves. Moving ones are drawn straight, as they leave the box.
            .graphicsLayer { compositingStrategy = if (grains.moving) CompositingStrategy.Auto else CompositingStrategy.Offscreen }
            .pointerInput(grains) {
                // Only watches: the tap still goes to whatever the number is part of.
                awaitPointerEventScope {
                    while (true) {
                        val p = awaitPointerEvent(PointerEventPass.Initial).changes.first()
                        val was = grains.moving
                        grains.touch(p.position.x - bleed, p.position.y - bleed, p.pressed)
                        if (!was && grains.moving) wake++
                    }
                }
            }
        ) {
            frame
            paint.strokeWidth = grains.grain
            translate(bleed.toFloat(), bleed.toFloat()) {
                drawIntoCanvas { grains.draw(it.nativeCanvas, ramp, paint) }
            }
        }
    }
}
