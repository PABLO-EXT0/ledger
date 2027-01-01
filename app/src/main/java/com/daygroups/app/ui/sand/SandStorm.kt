package com.daygroups.app.ui.sand

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.daygroups.app.ui.theme.Area
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random
import kotlinx.coroutines.delay

private const val GRAINS = 3600

private class Storm {
    private val r = Random(9)
    private val far = FloatArray(GRAINS) { 0.72f + Math.pow(r.nextDouble(), 0.8).toFloat() * 0.85f }
    private val angle = FloatArray(GRAINS) { (it % 3) * 2.094f - far[it] * 3.1f + (r.nextFloat() - 0.5f) * 1.24f * r.nextFloat() }
    private val speed = FloatArray(GRAINS) { 0.9f + r.nextFloat() * 0.2f }
    private val tone = IntArray(GRAINS) { 4 + r.nextInt(8) }
    private val lot = FloatArray(GRAINS) { r.nextFloat() }
    val batch = ToneBatch(1024)
    var time = 0f

    /** Three arms turning around ([cx], [cy]); [held] lets them fall into a heap at the foot of the screen. */
    fun aim(w: Float, h: Float, cx: Float, cy: Float, held: Float, dt: Float) {
        time += dt
        batch.clear()
        for (i in 0 until GRAINS) {
            angle[i] += dt / far[i] * (1 - held) * speed[i]
            val wave = sin(time * 11.6f - far[i] * 5.5f)
            val out = far[i] * w * 0.5f * (1 + wave * 0.045f * (1 - held))
            var x = cx + cos(angle[i]) * out
            var y = cy + sin(angle[i]) * out
            val fall = (held * 1.8f - lot[i] * 0.8f).coerceIn(0f, 1f)
            if (fall > 0f) {
                val across = (i * 0.618034f) % 1f - 0.5f
                val ground = h - lot[i] * h * 0.08f * (1 - kotlin.math.abs(across) * 2) * (held * 1.4f).coerceAtMost(1f)
                y += (ground - y) * fall * fall
                x += (cx + across * w * 0.95f - x) * fall * 0.9f
            }
            batch.add((tone[i] + if (wave > 0.55f) 3 else 0).coerceIn(0, 15), x, y)
        }
    }
}

/** The sandstorm while something rings, around the time; [centre] is where that is, as a share of the height. */
@Composable
fun SandStorm(area: Area, centre: Float, held: () -> Float, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current.applicationContext
    val still = remember { sandStill(ctx) }
    val storm = remember { Storm() }
    val ramp = remember(area) { sandRamp(area.sandColor.toArgb()) }
    val grain = with(LocalDensity.current) { 2.2.dp.toPx() }
    val paint = remember(grain) { grainPaint(grain) }
    var frame by remember { mutableLongStateOf(0L) }
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(owner) {
        owner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            var last = 0L
            while (true) {
                withFrameNanos { t ->
                    frame = t
                    last = t
                }
                // Thirty frames a second are enough for a storm, and easier on the battery.
                delay(if (still) 150 else 22)
            }
        }
    }
    val before = remember { longArrayOf(0L) }
    Canvas(modifier.graphicsLayer()) {
        val t = frame
        val dt = if (before[0] == 0L || still) 0f else ((t - before[0]) / 1e9f).coerceIn(0f, 0.1f)
        before[0] = t
        val hold = held().coerceIn(0f, 1f)
        storm.aim(size.width, size.height, size.width / 2, size.height * centre, hold, dt)
        drawIntoCanvas { storm.batch.draw(it.nativeCanvas, ramp, paint) }
    }
}
