package com.daygroups.app

import com.daygroups.app.domain.TypedTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TypedTimeTest {

    private fun type(vararg keys: String) = keys.fold("", TypedTime::type)

    /** What the pad reads after each key. */
    private fun steps(vararg keys: String) = keys.indices.map { TypedTime.read(type(*keys.copyOfRange(0, it + 1))) }

    private fun digits(s: String) = s.map { it.toString() }.toTypedArray()

    @Test fun readsEveryStep() {
        assertEquals(listOf(6 to 0, 6 to 3, 6 to 30), steps("6", "3", "0"))
        assertEquals(listOf(7 to 0, 7 to 5, 7 to 55), steps("7", "5", "5"))
        assertEquals(listOf(1 to 0, 17 to 0, 17 to 4, 17 to 45), steps("1", "7", "4", "5"))
        assertEquals(listOf(1 to 0, 12 to 0, 1 to 23, 12 to 30), steps("1", "2", "3", "0"))
        assertNull(TypedTime.read(""))
    }

    @Test fun doubleZeroKey() {
        assertEquals("600", type("6", "00"))
        assertEquals("1700", type("1", "7", "00"))
        assertEquals("00", type("00"))
        assertEquals("00", type("1", "2", "3", "00")) // no room for both, so it starts over
    }

    @Test fun fifthDigitStartsOver() {
        assertEquals("6", type("1", "7", "4", "5", "6"))
    }

    @Test fun impossibleDigitsAreIgnored() {
        assertEquals("6", type("6", "6"))
        assertEquals("17", type("1", "7", "6"))
        assertEquals("235", type("2", "3", "5"))
    }

    @Test fun everyTimeCanBeTypedOnTheTwentyFourHourClock() {
        for (total in 0 until 24 * 60) {
            val text = "%02d%02d".format(total / 60, total % 60)
            assertEquals(text, total, TypedTime.minutes(type(*digits(text)), pm = false, is24 = true))
        }
    }

    @Test fun everyTimeCanBeTypedOnTheTwelveHourClock() {
        for (total in 0 until 24 * 60) {
            val hour = (total / 60 + 11) % 12 + 1
            val pm = total >= 12 * 60
            for (text in listOf("%d%02d".format(hour, total % 60), "%02d%02d".format(hour, total % 60))) {
                assertEquals("$text pm=$pm", total, TypedTime.minutes(type(*digits(text)), pm, is24 = false))
            }
        }
    }

    @Test fun twelveOClock() {
        assertEquals(0, TypedTime.minutes("1200", pm = false, is24 = false))
        assertEquals(720, TypedTime.minutes("1200", pm = true, is24 = false))
        assertEquals(720, TypedTime.minutes("1200", pm = false, is24 = true))
    }

    @Test fun twentyFourHourInputIgnoresAmPm() {
        assertEquals(30, TypedTime.minutes("0030", pm = true, is24 = false))
        assertEquals(17 * 60 + 45, TypedTime.minutes("1745", pm = false, is24 = false))
        assertNull(TypedTime.minutes("", pm = false, is24 = false))
    }
}
