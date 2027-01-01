package com.daygroups.app.ui.sand

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.unit.dp
import com.daygroups.app.ui.Strip
import com.daygroups.app.ui.theme.LocalPalette
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

/** Specks over a filled shape, so that it reads as sand. */
private val specks: ShaderBrush by lazy {
    val n = 96
    val r = kotlin.random.Random(5)
    val px = IntArray(n * n) {
        val a = r.nextFloat()
        if (a > 0.9f) 0x55FFFFFF else if (a < 0.3f) 0x40000000 else 0
    }
    val image = android.graphics.Bitmap.createBitmap(px, n, n, android.graphics.Bitmap.Config.ARGB_8888)
    ShaderBrush(android.graphics.BitmapShader(image, android.graphics.Shader.TileMode.REPEAT, android.graphics.Shader.TileMode.REPEAT))
}

private fun DrawScope.sandFill(path: Path, color: Color, alpha: Float = 1f) {
    drawPath(path, color, alpha = alpha)
    drawPath(path, specks, alpha = alpha)
}

/** A heap standing on [base], [amount] of the room of [w] by [h], its far side in shadow. */
private fun DrawScope.heap(x: Float, base: Float, w: Float, h: Float, amount: Float, color: Color, alpha: Float = 1f) {
    if (amount < 0.004f) return
    val s = sqrt(amount.coerceAtMost(1f))
    val half = w / 2 * s
    val tall = minOf(h, half * 1.4f)
    val cx = x + w / 2
    val path = Path().apply {
        moveTo(cx - half, base)
        quadraticTo(cx - half * 0.35f, base - tall * 0.35f, cx, base - tall)
        quadraticTo(cx + half * 0.35f, base - tall * 0.35f, cx + half, base)
        close()
    }
    sandFill(path, color, alpha)
    clipPath(path) { drawRect(Color.Black, Offset(cx, base - tall), Size(half, tall), alpha = 0.33f * alpha) }
}

/** A long low drift: how far along something is. */
private fun DrawScope.drift(w: Float, base: Float, high: Float, v: Float, color: Color) {
    val ground = 1.5.dp.toPx()
    drawRect(Color(0x1AFFFFFF), Offset(0f, base - ground), Size(w, ground))
    val long = w * v.coerceIn(0f, 1f)
    if (long < 2f) return
    val path = Path().apply {
        moveTo(0f, base)
        var x = 0f
        while (x <= long) {
            val edge = minOf(1f, (long - x) / (high * 1.9f), x / 7.dp.toPx() + 0.35f)
            lineTo(x, base - high * edge * (0.74f + 0.16f * sin(x * 0.019f) + 0.1f * sin(x * 0.047f)))
            x += 3f
        }
        lineTo(long, base)
        close()
    }
    sandFill(path, color)
}

/** The little picture under a number, in sand. */
@Composable
fun SandStrip(strip: Strip?, modifier: Modifier = Modifier) {
    val p = LocalPalette.current
    Canvas(modifier.fillMaxWidth().height(if (strip is Strip.Days) 30.dp else 18.dp)) {
        val w = size.width
        val h = size.height
        when (strip) {
            is Strip.Day -> {
                drawRect(Color(0x1AFFFFFF), Offset(0f, h - 1.5.dp.toPx()), Size(w, 1.5.dp.toPx()))
                strip.marks.forEachIndexed { i, m ->
                    val each = (if (i == 0) 30.dp else 22.dp).toPx()
                    heap(m * (w - each), h, each, h, 1f, p.accent)
                }
                val x = strip.now.coerceIn(0f, 1f) * (w - 3.dp.toPx())
                drawRoundRect(p.text, Offset(x, 0f), Size(3.dp.toPx(), h), CornerRadius(1.5.dp.toPx()))
            }
            is Strip.Steps -> {
                val n = strip.done.size
                if (n > 0) {
                    val each = (w / n).coerceAtMost(34.dp.toPx())
                    strip.done.forEachIndexed { i, on ->
                        if (on) heap(i * each, h, each, h, 1f, p.accent) else heap(i * each, h, each, h, 0.25f, p.secondary, 0.5f)
                    }
                }
            }
            is Strip.Days -> {
                val n = strip.amounts.size.coerceAtLeast(1)
                val each = w / n
                val most = max(1L, strip.amounts.maxOrNull() ?: 1L)
                strip.amounts.forEachIndexed { i, v ->
                    if (v > 0) heap(i * each - each * 0.15f, h, each * 1.3f, h, (v.toFloat() / most).coerceAtLeast(0.12f), p.accent)
                    else drawRect(Color(0x1AFFFFFF), Offset(i * each + 1f, h - 2.dp.toPx()), Size(each - 2f, 2.dp.toPx()))
                }
            }
            is Strip.Level -> drift(w, h, h * 0.75f, strip.left, if (strip.runs) p.accent else p.secondary)
            null -> {}
        }
    }
}

private fun DrawScope.jarPath(w: Float, h: Float, x: Float, y: Float): Path {
    val neck = w * 0.24f
    val cx = x + w / 2
    val r = minOf(w * 0.2f, 16.dp.toPx())
    val top = y + h * 0.07f
    val shoulder = y + h * 0.24f
    return Path().apply {
        moveTo(cx - neck, top)
        lineTo(cx - neck, y + h * 0.13f)
        cubicTo(cx - neck, y + h * 0.19f, x, y + h * 0.17f, x, shoulder + h * 0.06f)
        lineTo(x, y + h - r)
        quadraticTo(x, y + h, x + r, y + h)
        lineTo(x + w - r, y + h)
        quadraticTo(x + w, y + h, x + w, y + h - r)
        lineTo(x + w, shoulder + h * 0.06f)
        cubicTo(x + w, y + h * 0.17f, cx + neck, y + h * 0.19f, cx + neck, y + h * 0.13f)
        lineTo(cx + neck, top)
        close()
    }
}

/** A glass jar with a day's [layers] (heights in bed cells) in it; [fill] is how far they have poured in. */
fun DrawScope.jar(layers: IntArray, colors: List<Color>, x: Float, y: Float, w: Float, h: Float, fill: Float = 1f, glass: Float = 1f) {
    val path = jarPath(w, h, x, y)
    drawPath(path, Color.White, alpha = 0.05f * glass)
    val total = layers.sum()
    // A full day fills most of the jar, a light one less.
    val unit = h * 0.74f / maxOf(total, 60)
    clipPath(path) {
        var base = y + h - layers.sum() * unit * fill
        for (i in layers.indices.reversed()) {
            val tall = layers[i] * unit * fill
            if (tall <= 0f) continue
            val wave = minOf(h * 0.03f, tall * 0.4f)
            val layer = Path().apply {
                moveTo(x, y + h)
                var u = 0f
                while (u <= 1.001f) {
                    lineTo(x + u * w, base + wave * sin(u * 5 + i * 1.9f) + wave * 0.6f * sin(u * 11 + i))
                    u += 1f / 12
                }
                lineTo(x + w, y + h)
                close()
            }
            // From the top layer down, each reaching the floor and covered there by the ones under it.
            sandFill(layer, colors[i])
            base += tall
        }
        drawRect(Brush.horizontalGradient(0f to Color(0x66000000), 0.32f to Color.Transparent, 0.45f to Color(0x1FFFFFFF), 0.6f to Color.Transparent, 1f to Color(0x80000000), startX = x, endX = x + w), Offset(x, y), Size(w, h))
    }
    drawPath(path, Color(0xFFEEF3FF), alpha = 0.42f * glass, style = Stroke(1.5.dp.toPx()))
    drawRoundRect(Color(0xFFB98A62), Offset(x + w * 0.29f, y), Size(w * 0.42f, h * 0.09f), CornerRadius(2.dp.toPx()), alpha = glass)
}

/** A low ridge of sand on top of the bar at the foot of a page. */
@Composable
fun SandRim() {
    Canvas(Modifier.fillMaxWidth().height(9.dp)) {
        SandColors.forEachIndexed { i, color ->
            val high = size.height * (1f - i * 0.17f)
            val path = Path().apply {
                moveTo(0f, size.height)
                var u = 0f
                while (u <= 1.001f) {
                    lineTo(u * size.width, size.height - high * (0.7f + 0.3f * sin(u * (7 + i) + i * 2f)))
                    u += 1f / 48
                }
                lineTo(size.width, size.height)
                close()
            }
            sandFill(path, color)
        }
    }
}

/** A glass tube holding [part] of its height in sand; the line across, [marker], is where it should be by now. */
fun DrawScope.sandTube(part: Float, color: Color, glass: Color, marker: Float?, line: Color) {
    val round = CornerRadius(size.width / 4)
    val path = Path().apply { addRoundRect(androidx.compose.ui.geometry.RoundRect(0f, 0f, size.width, size.height, round)) }
    drawPath(path, glass, alpha = 0.55f)
    if (part > 0f) clipPath(path) {
        val top = size.height * (1 - part)
        val heap = minOf(size.width * 0.2f, size.height - top)
        sandFill(Path().apply {
            moveTo(0f, size.height)
            lineTo(0f, top + heap)
            quadraticTo(size.width / 2, top - heap, size.width, top + heap)
            lineTo(size.width, size.height)
            close()
        }, color)
    }
    if (marker != null) {
        val y = size.height * (1 - marker.coerceIn(0f, 1f))
        drawRoundRect(line, Offset(-4.dp.toPx(), y - 1.5.dp.toPx()), Size(size.width + 8.dp.toPx(), 3.dp.toPx()), CornerRadius(1.5.dp.toPx()))
    }
}
