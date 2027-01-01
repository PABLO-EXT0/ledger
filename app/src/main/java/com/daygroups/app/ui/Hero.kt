package com.daygroups.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.daygroups.app.ui.sand.SandNumber
import com.daygroups.app.ui.sand.SandStrip
import com.daygroups.app.ui.theme.Area
import com.daygroups.app.ui.theme.DgColors
import com.daygroups.app.ui.theme.LocalPalette
import kotlin.math.max

/** The little picture under a number. */
sealed interface Strip {
    /** Midnight to midnight: a drop where each alarm rings, the next one larger. [marks] and [now] are parts of the day. */
    data class Day(val marks: List<Float>, val now: Float) : Strip
    /** One piece for each step, there once it is done. */
    data class Steps(val done: List<Boolean>) : Strip
    /** One column for each day, the last one today. */
    data class Days(val amounts: List<Long>) : Strip
    /** What is left of something. */
    data class Level(val left: Float, val runs: Boolean) : Strip
}

/** The number at the top of a page, in gel, with its picture under it. */
@Composable
fun Hero(area: Area, text: String, strip: Strip?, description: String, modifier: Modifier = Modifier) {
    if (LocalPalette.current.sand) {
        val tall = if (LocalConfiguration.current.screenHeightDp < 520) 70.dp else 112.dp
        Column(
            modifier.fillMaxWidth().padding(top = 6.dp).clearAndSetSemantics { contentDescription = description },
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            SandNumber(text, Modifier.fillMaxWidth().height(tall))
            SandStrip(strip)
        }
        return
    }
    if (LocalPalette.current.classic) {
        // On the wall of dots where the page lies over one; on its own dots where it does not.
        if (LocalWall.current != null) DotHero(area, text, strip, description, modifier)
        else DotText(text, 132.dp, modifier.fillMaxWidth())
        return
    }
    val tall = if (LocalConfiguration.current.screenHeightDp < 520) 76.dp else 132.dp
    Column(
        modifier.fillMaxWidth().padding(top = 6.dp).clearAndSetSemantics { contentDescription = description },
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        HeroFigure(area, text, tall)
        StripPicture(strip)
    }
}

/** [text] in gel, or in large letters where it is a word. */
@Composable
internal fun HeroFigure(area: Area, text: String, height: Dp, modifier: Modifier = Modifier) {
    if (GelDigits.can(area, text)) GelFigure(text, area, height, modifier.fillMaxWidth())
    else Box(modifier.fillMaxWidth().height(height), contentAlignment = Alignment.CenterStart) {
        // In dp, so that a large system font does not push it out of its room.
        val size = with(LocalDensity.current) { (height * 0.78f).toSp() }
        Text(text, color = DgColors.Accent, style = MaterialTheme.typography.displayLarge.copy(fontSize = size, lineHeight = size), maxLines = 1, softWrap = false)
    }
}

@Composable
internal fun StripPicture(strip: Strip?, modifier: Modifier = Modifier) {
    val p = LocalPalette.current
    val still = p.gel.copy(lamp = false)
    Canvas(modifier.fillMaxWidth().height(if (strip is Strip.Days) 30.dp else 22.dp)) {
        val w = size.width
        val h = size.height
        fun tube(tall: Float) = gel(p.hollow, Offset(0f, (h - tall) / 2), Size(w, tall), 11.dp, 5.dp, hollow = true)
        when (strip) {
            is Strip.Day -> {
                tube(10.dp.toPx())
                strip.marks.forEachIndexed { i, m ->
                    val d = (if (i == 0) 22.dp else 16.dp).toPx()
                    gel(still, Offset(m * (w - d), (h - d) / 2), Size(d, d), 11.dp, 11.dp)
                }
                val x = strip.now.coerceIn(0f, 1f) * (w - 4.dp.toPx())
                drawRoundRect(p.text, Offset(x, 0f), Size(4.dp.toPx(), h), CornerRadius(2.dp.toPx()))
            }
            is Strip.Steps -> {
                val n = strip.done.size
                if (n > 0) {
                    val gap = (if (n > 16) 2.dp else 5.dp).toPx()
                    val each = ((w - gap * (n - 1)) / n).coerceIn(3.dp.toPx(), 34.dp.toPx())
                    val tall = 18.dp.toPx()
                    strip.done.forEachIndexed { i, on ->
                        val at = Offset(i * (each + gap), (h - tall) / 2)
                        if (at.x < w) gel(if (on) still else p.hollow, at, Size(each, tall), 9.dp, if (on) 8.dp else 5.dp, hollow = !on)
                    }
                }
            }
            is Strip.Days -> {
                val n = strip.amounts.size.coerceAtLeast(1)
                val gap = 4.dp.toPx()
                val each = (w - gap * (n - 1)) / n
                val most = max(1L, strip.amounts.maxOrNull() ?: 1L)
                strip.amounts.forEachIndexed { i, v ->
                    val x = i * (each + gap)
                    if (v > 0) {
                        val tall = max(each.coerceAtMost(12.dp.toPx()), h * v / most)
                        gel(still, Offset(x, h - tall), Size(each, tall), 8.dp, 7.dp)
                    } else drawRoundRect(p.tint, Offset(x, h - 4.dp.toPx()), Size(each, 4.dp.toPx()), CornerRadius(2.dp.toPx()))
                }
            }
            is Strip.Level -> {
                val tall = 18.dp.toPx()
                val edge = 2.dp.toPx()
                tube(tall)
                val full = w - 2 * edge
                val d = tall - 2 * edge
                if (strip.left > 0f) gel(if (strip.runs) still else p.mild, Offset(edge, (h - d) / 2), Size(max(d, full * strip.left.coerceIn(0f, 1f)), d), 9.dp, 7.dp)
            }
            null -> {}
        }
    }
}
