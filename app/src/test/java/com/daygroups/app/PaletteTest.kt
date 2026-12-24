package com.daygroups.app

import com.daygroups.app.ui.theme.Area
import com.daygroups.app.ui.theme.Part
import com.daygroups.app.ui.theme.contrast
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Test

class PaletteTest {

    @Test fun everyPaletteIsReadable() {
        val weak = mutableListOf<String>()
        for (area in Area.entries) for (part in Part.entries) for (on in listOf("ground", "main gummy", "picked")) {
            val p = area.at(part).let { if (on == "main gummy") it.inverse() else if (on == "picked") it.picked() else it }
            val inks = listOf("text" to p.text, "secondary" to p.secondary, "muted" to p.muted, "warn" to p.warn, "error" to p.error, "good" to p.good)
            val pairs = inks.map { (n, c) -> "$n on card" to (c to p.card) } +
                (if (on == "ground") inks.flatMap { (n, c) -> listOf("$n on sheet" to (c to p.raised), "$n on soft" to (c to p.soft), "$n on tint" to (c to p.tint)) }
                else listOf("text on soft" to (p.text to p.soft), "text on tint" to (p.text to p.tint))) +
                listOf(
                    "text on accent" to (p.onAccent to p.accent),
                    "accent on card" to (p.accent to p.card),
                    "accent on sheet" to (p.accent to p.raised),
                    "ink on main gummy" to (area.at(part).onAccent to p.strong.body)
                )
            for ((role, colors) in pairs) {
                val ratio = contrast(colors.first, colors.second)
                if (ratio < 4.5f) weak += "$area $part on $on, $role: $ratio"
            }
        }
        assertEquals("", weak.joinToString("\n"))
    }

    /** The same hours as Ledger.part in core.js. */
    @Test fun partsOfTheDay() {
        fun at(h: Int, m: Int = 0) = Part.at(LocalTime.of(h, m))
        assertEquals(
            listOf(Part.NIGHT, Part.NIGHT, Part.MORNING, Part.MORNING, Part.DAY, Part.DAY, Part.EVENING, Part.EVENING, Part.NIGHT, Part.NIGHT),
            listOf(at(0), at(4, 59), at(5), at(9, 59), at(10), at(16, 59), at(17), at(20, 29), at(20, 30), at(23, 59))
        )
    }
}
