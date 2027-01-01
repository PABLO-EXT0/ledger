package com.daygroups.app.ui.sand

import android.content.Context
import android.graphics.Paint
import android.graphics.Typeface
import android.os.PowerManager
import androidx.core.content.res.ResourcesCompat
import com.daygroups.app.R
import com.daygroups.app.ui.motionOff

/** Animations off in the system, or the phone saving its battery: everything appears in place and nothing runs. */
fun sandStill(ctx: Context): Boolean = motionOff(ctx) || ctx.getSystemService(PowerManager::class.java)?.isPowerSaveMode == true

/** Sixteen steps from shade to light for one color; the last ones are glints. */
fun sandRamp(color: Int, k: Float = 1f): IntArray = IntArray(16) { i ->
    val f = (0.6f + i * 0.046f) * k
    val w = maxOf(0, i - 11) * 16 * k
    fun c(shift: Int) = (((color shr shift) and 0xFF) * f + w).toInt().coerceIn(0, 255)
    (0xFF shl 24) or (c(16) shl 16) or (c(8) shl 8) or c(0)
}

/** The paint of the grains: square points of [size] pixels. */
fun grainPaint(size: Float) = Paint().apply {
    strokeWidth = size
    strokeCap = Paint.Cap.SQUARE
    style = Paint.Style.STROKE
}

/** Points collected by tone, painted in sixteen strokes however many grains there are. */
class ToneBatch(private var room: Int = 256) {
    private val at = Array(16) { FloatArray(room) }
    private val n = IntArray(16)

    fun clear() = n.fill(0)

    fun add(tone: Int, x: Float, y: Float) {
        var a = at[tone]
        if (n[tone] + 2 > a.size) {
            a = a.copyOf(a.size * 2)
            at[tone] = a
        }
        a[n[tone]++] = x
        a[n[tone]++] = y
    }

    fun draw(canvas: android.graphics.Canvas, ramp: IntArray, paint: Paint) {
        for (t in 0 until 16) if (n[t] > 0) {
            paint.color = ramp[t]
            canvas.drawPoints(at[t], 0, n[t], paint)
        }
    }
}

object SandFont {
    @Volatile private var face: Typeface? = null
    fun of(ctx: Context): Typeface = face ?: (runCatching { ResourcesCompat.getFont(ctx, R.font.google_sans_flex_bold) }.getOrNull() ?: Typeface.DEFAULT_BOLD).also { face = it }
}
