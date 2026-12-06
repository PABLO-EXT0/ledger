package com.daygroups.app

import com.daygroups.app.domain.Preset
import com.daygroups.app.domain.Timer
import com.daygroups.app.domain.Timers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TimersTest {

    @Test fun readsWhatTheOldBuildStored() {
        assertEquals(listOf(Timer(1000000001, 5000)), Timers.parse("1000000001,5000"))
        assertEquals(listOf(Preset(180), Preset(600)), Timers.parsePresets("180,600"))
        assertEquals(emptyList<Timer>(), Timers.parse(""))
        assertEquals(emptyList<Preset>(), Timers.parsePresets(""))
    }

    @Test fun anyNameSurvivesStorage() {
        val name = "a,b;c:d ☕ +%"
        val timers = listOf(Timer(1000000001, 5000, 60000, 0, name), Timer(1000000002, 0, 90000, 4000))
        assertEquals(timers, Timers.parse(Timers.format(timers)))
        val presets = listOf(Preset(180, name), Preset(600))
        assertEquals(presets, Timers.parsePresets(Timers.formatPresets(presets)))
    }

    @Test fun pauseKeepsTheTimeLeftAndResumeCountsFromNow() {
        val paused = Timer(1, end = 61000, total = 60000).pause(1000)
        assertTrue(paused.paused)
        assertEquals(60000, paused.left)
        assertEquals(0, paused.end)
        assertEquals(60000, paused.remaining(500000))
        val resumed = paused.resume(9000)
        assertFalse(resumed.paused)
        assertEquals(69000, resumed.end)
    }

    @Test fun pausingAnEndedTimerChangesNothing() {
        val t = Timer(1, end = 1000)
        assertEquals(t, t.pause(2000))
        assertEquals(t, t.resume(2000))
    }

    @Test fun addingTimeLengthensTheRulerToo() {
        val running = Timer(1, end = 31000, total = 60000).plus(60000)
        assertEquals(90000, running.remaining(1000))
        assertEquals(0.75f, running.fraction(1000), 0.001f)
        val paused = Timer(1, end = 0, total = 60000, left = 30000).plus(60000)
        assertEquals(90000, paused.remaining(1000))
        assertEquals(120000, paused.total)
    }

    @Test fun aTimerWithoutATotalShowsAFullRuler() {
        assertEquals(1f, Timer(1, end = 5000).fraction(1000), 0f)
        assertEquals(1f, Timer(1, end = 5000).plus(60000).fraction(1000), 0f)
    }

    @Test fun digitsFillFromTheRight() {
        assertEquals("", Timers.type("", "00"))
        assertEquals("", Timers.type("", "0"))
        assertEquals("100", Timers.type("1", "00"))
        assertEquals("12345", Timers.type("12345", "00"))
        assertEquals("123456", Timers.type("12345", "6"))
        assertEquals(720, Timers.seconds("1200"))
        assertEquals(90, Timers.seconds("90"))
        assertEquals(359999, Timers.seconds("999999"))
        assertEquals(0, Timers.seconds(""))
        assertEquals("1200", Timers.digits(720))
        assertEquals("", Timers.digits(0))
        assertEquals(359999, Timers.seconds(Timers.digits(359999)))
    }

    @Test fun endedTimersLeaveTheListButKeepTheirNameForTheRing() {
        val now = 10_000_000L
        val justEnded = Timer(1, end = now - 60_000, name = "Tea")
        val longGone = Timer(2, end = now - 3_600_001)
        val running = Timer(3, end = now + 5000)
        val paused = Timer(4, end = 0, left = 1000)
        val all = listOf(justEnded, longGone, running, paused)
        assertEquals(listOf(running, paused), Timers.live(all, now))
        assertEquals(listOf(justEnded, running, paused), Timers.keep(all, now))
    }

    @Test fun soonestRunningComesFirstThenPaused() {
        val later = Timer(1, end = 9000)
        val soon = Timer(2, end = 5000)
        val pausedShort = Timer(3, end = 0, left = 100)
        val pausedLong = Timer(4, end = 0, left = 900)
        assertEquals(listOf(soon, later, pausedShort, pausedLong), Timers.ordered(listOf(pausedLong, later, pausedShort, soon), 1000))
    }

    @Test fun clockRoundsUp() {
        assertEquals("0:00", Timers.clock(0))
        assertEquals("0:01", Timers.clock(1))
        assertEquals("8:42", Timers.clock(521_500))
        assertEquals("1:00:00", Timers.clock(3_600_000))
    }
}
