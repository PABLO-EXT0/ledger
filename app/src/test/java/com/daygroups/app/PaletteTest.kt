package com.daygroups.app

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.daygroups.app.ui.theme.Area
import com.daygroups.app.ui.theme.isNight
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalTime

class PaletteTest {

    private fun contrast(a: Color, b: Color): Float {
        val x = a.luminance()
        val y = b.luminance()
        return (maxOf(x, y) + 0.05f) / (minOf(x, y) + 0.05f)
    }

    @Test fun darkFromNineUntilHalfPastFive() {
        assertTrue(isNight(LocalTime.of(0, 0)))
        assertTrue(isNight(LocalTime.of(5, 29)))
        assertFalse(isNight(LocalTime.of(5, 30)))
        assertFalse(isNight(LocalTime.of(20, 59)))
        assertTrue(isNight(LocalTime.of(21, 0)))
    }

    @Test fun everyPaletteIsReadable() {
        val weak = mutableListOf<String>()
        for (area in Area.values()) for (night in listOf(false, true)) for (inverted in listOf(false, true)) {
            val p = area.colors(night).let { if (inverted) it.inverse() else it }
            val pairs = listOf(
                "text on card" to (p.text to p.card),
                "secondary on card" to (p.secondary to p.card),
                "muted on card" to (p.muted to p.card),
                "warn on card" to (p.warn to p.card),
                "error on card" to (p.error to p.card),
                "good on card" to (p.good to p.card),
                "text on tint" to (p.text to p.tint),
                "text on soft" to (p.text to p.soft)
            )
            for ((role, colors) in pairs) {
                val ratio = contrast(colors.first, colors.second)
                if (ratio < 4.5f) weak += "$area night=$night inverted=$inverted $role: $ratio"
            }
        }
        assertEquals("", weak.joinToString("\n"))
    }
}
