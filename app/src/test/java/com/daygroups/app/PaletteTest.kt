package com.daygroups.app

import android.app.Application
import android.os.Looper
import androidx.compose.ui.graphics.luminance
import com.daygroups.app.ui.theme.Area
import com.daygroups.app.ui.theme.Look
import com.daygroups.app.ui.theme.contrast
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class PaletteTest {

    @Test fun everyPaletteIsReadable() {
        val weak = mutableListOf<String>()
        for (area in Area.entries) for (on in listOf("ground", "main gummy")) {
            val p = area.colors.let { if (on == "main gummy") it.inverse() else it }
            val inks = listOf("text" to p.text, "secondary" to p.secondary, "muted" to p.muted, "warn" to p.warn, "error" to p.error, "good" to p.good)
            val pairs = inks.map { (n, c) -> "$n on card" to (c to p.card) } +
                (if (on == "ground") inks.flatMap { (n, c) -> listOf("$n on sheet" to (c to p.raised), "$n on soft" to (c to p.soft), "$n on tint" to (c to p.tint)) }
                else listOf("text on soft" to (p.text to p.soft), "text on tint" to (p.text to p.tint))) +
                listOf(
                    "text on accent" to (p.onAccent to p.accent),
                    "accent on card" to (p.accent to p.card),
                    "accent on sheet" to (p.accent to p.raised),
                    "ink on main gummy" to (area.colors.onAccent to p.strong.body)
                )
            for ((role, colors) in pairs) {
                val ratio = contrast(colors.first, colors.second)
                if (ratio < 4.5f) weak += "$area on $on, $role: $ratio"
            }
        }
        assertEquals("", weak.joinToString("\n"))
    }

    /** No look anywhere has a light ground, whatever lies on it apart from a button. */
    @Test fun everyGroundIsDark() {
        for (look in Look.entries) for (area in Area.entries) {
            Look.set(RuntimeEnvironment.getApplication(), look)
            val p = area.colors
            for (ground in listOf(p.card, p.raised, p.soft, p.tint)) assertTrue("$area in $look: $ground", ground.luminance() < 0.12f)
        }
        Look.set(RuntimeEnvironment.getApplication(), Look.JELLY)
        shadowOf(Looper.getMainLooper()).idle()
    }
}
