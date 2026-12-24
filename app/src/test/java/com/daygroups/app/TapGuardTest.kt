package com.daygroups.app

import com.daygroups.app.ui.TapGuard
import org.junit.Assert.assertEquals
import org.junit.Test

class TapGuardTest {
    private var now = 0L
    private var runs = 0
    private val guard = TapGuard { now }

    private fun tapAt(t: Long) {
        now = t
        guard.run { runs++ }
    }

    @Test
    fun `the second tap of a double tap does nothing`() {
        tapAt(100)
        tapAt(250)
        tapAt(699)
        assertEquals(1, runs)
    }

    @Test
    fun `a later tap acts again, counted from the tap that acted`() {
        tapAt(100)
        tapAt(500)
        tapAt(700)
        assertEquals(2, runs)
    }

    @Test
    fun `a clock that started over does not block`() {
        tapAt(5_000)
        tapAt(10)
        assertEquals(2, runs)
    }
}
