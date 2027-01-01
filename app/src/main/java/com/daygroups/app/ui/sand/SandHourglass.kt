package com.daygroups.app.ui.sand

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.daygroups.app.ui.theme.Area
import kotlinx.coroutines.delay

/** An hourglass with what is [left] of the timer still up; grains trickle while it [runs]. */
@Composable
fun SandHourglass(left: Float, runs: Boolean, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current.applicationContext
    var tick by remember { mutableIntStateOf(0) }
    val owner = LocalLifecycleOwner.current
    val still = remember { sandStill(ctx) }
    LaunchedEffect(owner, runs) {
        if (runs && !still) owner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                delay(90)
                tick++
            }
        }
    }
    Canvas(modifier.graphicsLayer()) {
        val w = minOf(size.width, size.height * 0.68f)
        val x = (size.width - w) / 2
        val h = size.height
        val cap = 7.dp.toPx()
        val neck = 5.dp.toPx()
        val mid = h / 2
        val cx = size.width / 2
        fun bulb(top: Boolean) = Path().apply {
            val edge = if (top) cap else h - cap
            val dir = if (top) 1f else -1f
            moveTo(x + 6.dp.toPx(), edge)
            cubicTo(x + 2.dp.toPx(), edge + dir * mid * 0.55f, cx - neck, mid - dir * mid * 0.22f, cx - neck / 2, mid)
            lineTo(cx + neck / 2, mid)
            cubicTo(cx + neck, mid - dir * mid * 0.22f, x + w - 2.dp.toPx(), edge + dir * mid * 0.55f, x + w - 6.dp.toPx(), edge)
            close()
        }
        val color = Area.TIMER.sandColor
        val up = bulb(true)
        val down = bulb(false)
        val room = mid - cap
        val v = left.coerceIn(0f, 1f)
        clipPath(up) {
            val level = mid - room * v * 0.86f
            drawPath(Path().apply {
                moveTo(x, level)
                quadraticTo(cx, level + room * 0.14f * v, x + w, level)
                lineTo(x + w, mid)
                lineTo(x, mid)
                close()
            }, color)
        }
        clipPath(down) {
            val tall = room * (1 - v) * 0.8f
            if (tall > 1f) drawPath(Path().apply {
                moveTo(x, h - cap)
                lineTo(x, h - cap - tall * 0.55f)
                quadraticTo(cx, h - cap - tall * 1.5f, x + w, h - cap - tall * 0.55f)
                lineTo(x + w, h - cap)
                close()
            }, color)
        }
        if (runs && v > 0f) for (i in 0 until 14) {
            val at = ((i * 0.0714f + (if (still) 0f else tick * 0.045f)) % 1f)
            drawRect(color, Offset(cx - 1.5.dp.toPx() + (i % 3) * 1.dp.toPx(), mid + at * at * (room - 4.dp.toPx())), Size(2.dp.toPx(), 2.dp.toPx()))
        }
        val glass = Color(0x99EEF3FF)
        drawPath(up, glass, style = Stroke(1.5.dp.toPx()))
        drawPath(down, glass, style = Stroke(1.5.dp.toPx()))
        val wood = Color(0xFFB98A62)
        drawRoundRect(wood, Offset(x, 0f), Size(w, cap), CornerRadius(cap / 2))
        drawRoundRect(wood, Offset(x, h - cap), Size(w, cap), CornerRadius(cap / 2))
    }
}
