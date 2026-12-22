package com.daygroups.app

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.daygroups.app.ui.theme.Area
import org.junit.Assert.assertEquals
import org.junit.Test

class PaletteTest {

    private fun contrast(a: Color, b: Color): Float {
        val x = a.luminance()
        val y = b.luminance()
        return (maxOf(x, y) + 0.05f) / (minOf(x, y) + 0.05f)
    }

    @Test fun everyPaletteIsReadable() {
        val weak = mutableListOf<String>()
        for (area in Area.values()) for (on in listOf("wall", "accent", "white")) {
            val p = area.colors.let { if (on == "accent") it.inverse() else if (on == "white") it.picked() else it }
            val pairs = listOf(
                "text on card" to (p.text to p.card),
                "secondary on card" to (p.secondary to p.card),
                "muted on card" to (p.muted to p.card),
                "warn on card" to (p.warn to p.card),
                "error on card" to (p.error to p.card),
                "good on card" to (p.good to p.card),
                "text on tint" to (p.text to p.tint),
                "text on accent" to (p.onAccent to p.accent),
                "accent on card" to (p.accent to p.card),
                "text on soft" to (p.text to p.soft)
            )
            for ((role, colors) in pairs) {
                val ratio = contrast(colors.first, colors.second)
                if (ratio < 4.5f) weak += "$area on $on, $role: $ratio"
            }
        }
        assertEquals("", weak.joinToString("\n"))
    }
}
