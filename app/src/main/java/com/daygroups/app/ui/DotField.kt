package com.daygroups.app.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.Typeface
import androidx.core.content.res.ResourcesCompat
import com.daygroups.app.R
import com.daygroups.app.ui.theme.Area
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/** Colours of a dot, after the four areas in their order. */
const val HUE_OFF = 4
const val HUE_WHITE = 5
private const val HUES = 6

private const val ALPHAS = 6
private const val RADII = 20
/** The largest radius a dot can have, in pitches. */
private const val MAX_RADIUS = 0.7f
/** The least height, in dots, at which a digit still reads. */
private const val SMALLEST = 5
private const val WAVE_LIFE = 1.5f
/** How far around a finger, in dots squared, the wall gives way. */
private const val REACH = 110f

/** A word as a grid of brightness, one cell to a dot. */
class Word(val width: Int, val height: Int, val cells: FloatArray)

/** Draws words so small that each pixel becomes one dot. */
class DotFont(private val typeface: Typeface) {
    private val words = HashMap<String, Word>()

    /** [text] with digits [height] dots tall. */
    fun word(text: String, height: Int): Word = words.getOrPut("$height $text") {
        if (words.size > 300) words.clear()
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = this@DotFont.typeface
            textSize = height * 1.38f
            fontFeatureSettings = "tnum"
            color = -1
        }
        val w = ceil(paint.measureText(text)).toInt() + 2
        val h = height + 2
        val image = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        Canvas(image).drawText(text, 1f, height.toFloat(), paint)
        val pixels = IntArray(w * h)
        image.getPixels(pixels, 0, w, 0, 0, w, h)
        image.recycle()
        Word(w, h, FloatArray(w * h) { (pixels[it] ushr 24) / 255f })
    }

    companion object {
        @Volatile private var shared: DotFont? = null
        fun of(ctx: Context): DotFont = shared ?: DotFont(
            runCatching { ResourcesCompat.getFont(ctx, R.font.sofia_sans_semi_condensed_bold) }.getOrNull() ?: Typeface.DEFAULT_BOLD
        ).also { shared = it }
    }
}

/**
 * A grid of small lights. Each frame says how bright every dot should be ([put], [write]); [step] moves the dots there,
 * and [draw] paints them. Dots near a finger swell and step aside, and [wave] sends a ring of light outwards.
 */
class DotField(private val font: DotFont) {
    /** Distance between two dots, in whole pixels so that the resting ones stay crisp. */
    var pitch = 1
        private set
    var cols = 0
        private set
    var rows = 0
        private set
    /** Where the first column starts: what is left over is shared between both sides. */
    var left = 0f
        private set
    private var width = 0
    private var height = 0

    private var value = FloatArray(0)
    private var target = FloatArray(0)
    private var hue = ByteArray(0)
    private var nextHue = ByteArray(0)

    private class Wave(val x: Float, val y: Float, val hue: Int, var age: Float = 0f)
    private val waves = ArrayList<Wave>()

    private var time = 0f
    private var fingerX = 0f
    private var fingerY = 0f
    private var fingerDown = false
    private var press = 0f
    /** Colour the resting dots take under the finger. */
    var fingerHue = HUE_OFF
    /** No shimmer, waves or give: for people who turned animations off. */
    var still = false

    /** Whether something is on its way that needs every frame. */
    var busy = false
        private set

    fun resize(w: Int, h: Int, pitch: Int) {
        if (w == width && h == height && pitch == this.pitch || w <= 0 || h <= 0) return
        width = w
        height = h
        this.pitch = max(pitch, 4)
        cols = w / this.pitch
        rows = ceil(h / this.pitch.toFloat()).toInt()
        left = (w - cols * this.pitch) / 2f
        val n = cols * rows
        value = FloatArray(n)
        target = FloatArray(n)
        hue = ByteArray(n) { HUE_OFF.toByte() }
        nextHue = ByteArray(n)
        rest = null
    }

    fun col(x: Float) = ((x - left) / pitch).roundToInt()
    fun row(y: Float) = (y / pitch).roundToInt()

    fun clear() {
        target.fill(0f)
        nextHue.fill(-1)
    }

    fun put(c: Int, r: Int, v: Float, h: Int) {
        if (c < 0 || r < 0 || c >= cols || r >= rows) return
        val i = r * cols + c
        if (v > target[i]) {
            target[i] = v
            nextHue[i] = h.toByte()
        }
    }

    /** The tallest size, up to [height], at which [text] fits in [width] dots; never less than [SMALLEST]. */
    fun fit(text: String, width: Int, height: Int): Word {
        var word = font.word(text, height)
        var h = height
        // Widths are rounded for each size, so the first guess can be a dot too wide.
        while (word.width > width && h > SMALLEST) {
            h = max(SMALLEST, min(h - 1, height * width / font.word(text, height).width))
            word = font.word(text, h)
        }
        return word
    }

    fun write(word: Word, c: Int, r: Int, h: Int) {
        for (y in 0 until word.height) for (x in 0 until word.width) {
            val v = word.cells[y * word.width + x]
            if (v > 0.12f) put(c + x, r + y, min(1f, v * 1.15f), h)
        }
    }

    fun finger(x: Float, y: Float, down: Boolean) {
        if (down) {
            fingerX = x
            fingerY = y
        }
        fingerDown = down
    }

    /** A ring of light from a point in pixels. */
    fun wave(x: Float, y: Float, hue: Int) {
        if (still || pitch <= 1) return
        waves += Wave((x - left) / pitch, y / pitch, hue)
        if (waves.size > 5) waves.removeAt(0)
    }

    fun step(dt: Float) {
        time += dt
        val ease = if (still) 1f else 1f - exp(-dt * 13f)
        var far = 0f
        for (i in value.indices) {
            val gap = target[i] - value[i]
            if (abs(gap) > far) far = abs(gap)
            value[i] += gap * ease
            if (nextHue[i] >= 0) hue[i] = nextHue[i]
        }
        val p = waves.iterator()
        while (p.hasNext()) {
            val w = p.next()
            w.age += dt
            if (w.age >= WAVE_LIFE) p.remove()
        }
        press += ((if (fingerDown && !still) 1f else 0f) - press) * (1f - exp(-dt * if (fingerDown) 14f else 5f))
        if (!fingerDown && press < 0.01f) press = 0f
        busy = far > 0.25f || waves.isNotEmpty() || press > 0f || fingerDown
    }

    // Dots that look the same are painted in one go; these hold their positions between frames.
    private val batch = arrayOfNulls<FloatArray>(HUES * ALPHAS * RADII)
    private val filled = IntArray(HUES * ALPHAS * RADII)
    private val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    private val hole = Paint().apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.SQUARE; color = 0xFF000000.toInt() }
    private var holes = FloatArray(0)
    private var rest: Paint? = null

    private fun restPaint(): Paint = rest ?: Paint().also { paint ->
        val tile = Bitmap.createBitmap(pitch, pitch, Bitmap.Config.ARGB_8888)
        Canvas(tile).drawCircle(
            pitch / 2f, pitch / 2f, max(0.6f, pitch * 0.085f),
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLORS[HUE_OFF]; alpha = 87 }
        )
        paint.shader = BitmapShader(tile, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
            .apply { setLocalMatrix(Matrix().apply { setTranslate(left, 0f) }) }
        rest = paint
    }

    /** Paints the dots above [limit] pixels. */
    fun draw(canvas: Canvas, limit: Float = Float.MAX_VALUE) {
        if (cols == 0 || limit <= 0f) return
        val shown = min(rows, ceil(min(limit, height.toFloat()) / pitch).toInt())
        canvas.drawRect(left, 0f, left + cols * pitch, min(height, shown * pitch).toFloat(), restPaint())
        filled.fill(0)
        if (press > 0f && holes.size < 2 * 500) holes = FloatArray(2 * 500)
        var gone = 0
        val fx = (fingerX - left) / pitch - 0.5f
        val fy = fingerY / pitch - 0.5f
        for (r in 0 until shown) for (c in 0 until cols) {
            val i = r * cols + c
            val v = value[i]
            var x = left + (c + 0.5f) * pitch
            var y = (r + 0.5f) * pitch
            var heat = 0f
            var waveHue = -1
            var moved = false
            if (press > 0f) {
                val dx = c - fx
                val dy = r - fy
                val d2 = dx * dx + dy * dy
                if (d2 < REACH) {
                    heat = exp(-d2 / 26f) * press
                    val push = heat * pitch * 0.9f / (sqrt(d2) + 0.01f)
                    if (gone + 2 <= holes.size) {
                        holes[gone++] = x
                        holes[gone++] = y
                    }
                    x += dx * push
                    y += dy * push
                    moved = true
                }
            }
            for (w in waves) {
                val d = (hypot(c - w.x, r - w.y) - w.age * 46f) / 3.2f
                if (abs(d) > 2.2f) continue
                val f = exp(-d * d) * (1f - w.age / WAVE_LIFE)
                if (f > heat) {
                    heat = f
                    waveHue = w.hue
                }
            }
            val lit = v > 0.09f
            var glow = 0.17f
            if (!lit && heat < 0.03f && !moved) {
                if (still) continue
                glow += 0.09f * sin(c * 0.21f + r * 0.13f + time * 0.8f) * sin(r * 0.17f - time * 0.5f)
                if (glow < 0.21f) continue // the resting dot is already there
            }
            val radius = 0.5f * max(glow, v * 0.92f) + 0.2f * heat
            val h = when {
                lit && (waveHue < 0 || v >= 0.5f) -> hue[i].toInt()
                waveHue >= 0 -> waveHue
                heat > 0.03f -> fingerHue
                else -> HUE_OFF
            }
            val alpha = if (lit) 0.35f + v * 0.75f + heat * 0.4f else 0.34f + heat * 0.8f
            val key = (h * ALPHAS + ((alpha * ALPHAS).roundToInt() - 1).coerceIn(0, ALPHAS - 1)) * RADII +
                (radius / MAX_RADIUS * RADII).roundToInt().coerceIn(1, RADII) - 1
            var list = batch[key]
            val at = filled[key]
            if (list == null || at + 2 > list.size) {
                list = list?.copyOf(list.size * 2) ?: FloatArray(64)
                batch[key] = list
            }
            list[at] = x
            list[at + 1] = y
            filled[key] = at + 2
        }
        if (gone > 0) {
            hole.strokeWidth = pitch.toFloat()
            canvas.drawPoints(holes, 0, gone, hole)
        }
        for (key in batch.indices) {
            val n = filled[key]
            if (n == 0) continue
            dot.color = COLORS[key / (ALPHAS * RADII)]
            dot.alpha = (key / RADII % ALPHAS + 1) * 255 / ALPHAS
            dot.strokeWidth = (key % RADII + 1) * 2f * MAX_RADIUS / RADII * pitch
            canvas.drawPoints(batch[key]!!, 0, n, dot)
        }
    }

    private companion object {
        /** The purer light of the dots of each area, in the order of [Area]. */
        val LIGHT = intArrayOf(0xFFFF7A3D.toInt(), 0xFFFF5C9E.toInt(), 0xFF46E296.toInt(), 0xFF56A8FF.toInt())

        val COLORS = IntArray(HUES) {
            when (it) {
                HUE_OFF -> 0xFF9696A5.toInt()
                HUE_WHITE -> -1
                else -> LIGHT[it]
            }
        }
    }
}
