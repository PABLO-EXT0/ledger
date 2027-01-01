package com.daygroups.app.ui.sand

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Shader
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.layer.CompositingStrategy
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.platform.LocalContext
import com.daygroups.app.ui.theme.LocalPalette
import kotlin.math.sin
import kotlin.random.Random

/** Fine grain, the same everywhere: light and dark specks, faint enough to leave text as it was. */
private val speckle: Bitmap by lazy {
    val n = 256
    val r = Random(3)
    val px = IntArray(n * n) {
        val a = r.nextFloat()
        when {
            a > 0.992f -> 0x30FFE3BC
            a > 0.80f -> 0x11FFE3BC
            a < 0.17f -> 0x45000000
            else -> 0
        }
    }
    Bitmap.createBitmap(px, n, n, Bitmap.Config.ARGB_8888)
}

/**
 * The ground of the Sand look: dark, with grain and low dunes. The dunes drift for a moment when a page comes up and
 * then rest. In other looks it is the flat ground.
 */
fun Modifier.sandGround(): Modifier = composed {
    val p = LocalPalette.current
    if (!p.sand) return@composed Modifier.drawBehind { drawRect(p.card) }
    val ctx = LocalContext.current.applicationContext
    val drift = remember { Animatable(if (sandStill(ctx)) 1f else 0f) }
    LaunchedEffect(p.accent) { drift.animateTo(1f, tween(2600, easing = FastOutSlowInEasing)) }
    drawWithCache {
        val grain = ShaderBrush(BitmapShader(speckle, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT))
        val wash = Brush.verticalGradient(0f to p.accent.copy(alpha = 0.13f), 0.65f to Color.Transparent)
        val dunes = List(3) { i ->
            val base = size.height * (0.42f + i * 0.2f)
            val high = size.height * 0.035f
            Path().apply {
                moveTo(-size.width * 0.2f, size.height)
                var x = -size.width * 0.2f
                while (size.width > 0f && x <= size.width * 1.2f) {
                    val u = x / size.width
                    lineTo(x, base + high * sin(u * (3.6f + i) + i * 2.1f) + high * 0.4f * sin(u * 9f + i))
                    x += size.width / 40f
                }
                lineTo(size.width * 1.2f, size.height)
                close()
            }
        }
        // The ground is painted into a picture and that is shown, so the big shapes are not worked out on every frame.
        val layer = obtainGraphicsLayer()
        layer.compositingStrategy = CompositingStrategy.Offscreen
        var painted = Float.NaN
        fun DrawScope.paintGround() {
            drawRect(p.card)
            drawRect(wash)
            dunes.forEachIndexed { i, path ->
                translate(left = (1f - painted) * size.width * 0.12f * if (i % 2 == 0) 1 else -1) {
                    drawPath(path, Brush.verticalGradient(0f to Color(0x12E8B87A), 0.18f to Color(0x04E8B87A), startY = size.height * (0.38f + i * 0.2f), endY = size.height))
                }
            }
            drawRect(grain)
        }
        onDrawBehind {
            val now = drift.value
            if (now != painted) {
                painted = now
                layer.record { paintGround() }
            }
            drawLayer(layer)
        }
    }
}
