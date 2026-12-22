package com.daygroups.app

import com.daygroups.app.data.AlarmEntity
import com.daygroups.app.data.GroupEntity
import com.daygroups.app.data.REC_ONCE
import com.daygroups.app.domain.Armed
import com.daygroups.app.domain.Event
import com.daygroups.app.domain.Recoveries
import com.daygroups.app.domain.Recovery
import com.daygroups.app.domain.RingQueue
import com.daygroups.app.domain.Schedule
import com.daygroups.app.domain.Timers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset

class AlarmReliabilityTest {
    private val min = 60_000L
    private val now = 1_800_000_000_000L
    private fun entry(at: Long, kind: Char = Armed.ALARM, since: Long = 0) = Armed(kind, 7, at, since = since)

    @Test fun overdueEntriesRingWhenRecentAndAreReportedWhenOld() {
        assertEquals(Recovery.NOTHING, Recoveries.decide(entry(now + min), now, false, false))
        assertEquals(Recovery.HOLD, Recoveries.decide(entry(now - 10_000), now, false, false))
        assertEquals(Recovery.RING, Recoveries.decide(entry(now - 10_000), now, true, false))
        assertEquals(Recovery.RING, Recoveries.decide(entry(now - 5 * min, Armed.SNOOZE), now, false, false))
        assertEquals(Recovery.MISSED, Recoveries.decide(entry(now - 16 * min), now, true, false))
        assertEquals(Recovery.NOTHING, Recoveries.decide(entry(now - 5 * min), now, false, true))
    }

    @Test fun aRingCutOffIsBroughtBackButNotWhileItIsStillBeingHandedOver() {
        fun ringing(since: Long, at: Long = now - 2 * min) = entry(at, Armed.RINGING, since)
        assertEquals(Recovery.NOTHING, Recoveries.decide(ringing(now - 1_000), now, false, false))
        assertEquals(Recovery.RING, Recoveries.decide(ringing(now - min), now, false, false))
        assertEquals(Recovery.RING, Recoveries.decide(ringing(now - 1_000), now, true, false))
        assertEquals(Recovery.NOTHING, Recoveries.decide(ringing(now - min), now, false, true))
        assertEquals(Recovery.MISSED, Recoveries.decide(ringing(0, now - 60 * min), now, false, false))
    }

    @Test fun countdownsFollowElapsedTimeWhenTheClockIsChanged() {
        val e = Armed(Armed.SNOOZE, 7, now + 10 * min, elapsed = 50 * min, boot = 3)
        assertNull(Recoveries.corrected(e, now, 40 * min, 3))
        // Clock put back an hour: ten minutes of counting are still left.
        assertEquals(now - 60 * min + 10 * min, Recoveries.corrected(e, now - 60 * min, 40 * min, 3))
        assertNull(Recoveries.corrected(e, now - 60 * min, 40 * min, 4))
        assertNull(Recoveries.corrected(e.copy(elapsed = 0), now - 60 * min, 40 * min, 3))
    }

    @Test fun storedEntriesAndEventsSurviveARoundTrip() {
        val e = Armed(Armed.RINGING, 500_000_001, now, "Pills \"am\"", "g", "07:00", false, 5, "content://x", 3, 2, 4, 5)
        assertEquals(e, Armed.parse(e.toJson()))
        assertNull(Armed.parse("junk"))
        val events = listOf(Event("snoozed", 1, now), Event("stopped", 2))
        assertEquals(events, Recoveries.parseEvents(Recoveries.formatEvents(events)))
        assertEquals(emptyList<Event>(), Recoveries.parseEvents(""))
    }

    @Test fun aSecondRingWaitsInsteadOfReplacing() {
        val q = RingQueue<Long>({ it }, { it >= 1000 })
        assertTrue(q.add(1))
        assertFalse(q.add(1001)) // a timer does not take over an alarm
        assertFalse(q.add(2))
        assertFalse(q.add(1))
        assertEquals(listOf(1L, 2L, 1001L), q.ids)
        assertEquals(2L, q.next())
        assertEquals(1001L, q.next())
        assertNull(q.next())
        assertTrue(q.add(1001))
        assertTrue(q.add(3)) // but an alarm takes over a timer, which waits
        assertEquals(listOf(3L, 1001L), q.ids)
    }

    private val daily = GroupEntity(id = 1, name = "g", daysMask = Schedule.ALL_DAYS)
    private fun alarm(h: Int, m: Int, nextDay: Boolean = false) =
        AlarmEntity(id = 1, groupId = 1, hour = h, minute = m, nextDay = nextDay)

    private val berlin = ZoneId.of("Europe/Berlin")

    @Test fun anAlarmInTheRepeatedHourDoesNotRingTheFirstOneAgain() {
        // 2026-10-25: 03:00 goes back to 02:00. It is 02:10 for the second time.
        val from = LocalDateTime.of(2026, 10, 25, 2, 10)
        val second = from.toInstant(ZoneOffset.ofHours(1))
        val t = Schedule.nextTrigger(daily, alarm(2, 30), from, fromInstant = second, zone = berlin)
        assertEquals(LocalDateTime.of(2026, 10, 26, 2, 30), t)
    }

    @Test fun anAlarmInTheSkippedHourStillRingsAnHourLater() {
        // 2026-03-29: 02:00 jumps to 03:00, so 02:30 rings at 03:30.
        val from = LocalDateTime.of(2026, 3, 29, 3, 10)
        val t = Schedule.nextTrigger(daily, alarm(2, 30), from, zone = berlin)
        assertEquals(LocalDateTime.of(2026, 3, 29, 2, 30), t)
    }

    @Test fun yesterdaysOverrideStillGovernsItsAfterMidnightAlarm() {
        val monday = LocalDate.of(2026, 11, 23)
        val t = Schedule.nextTrigger(
            daily, alarm(0, 30, nextDay = true), monday.plusDays(1).atTime(0, 5),
            suppressed = Schedule.bit(monday.dayOfWeek), todayOverride = monday to 1L
        )
        assertEquals(monday.plusDays(1).atTime(LocalTime.of(0, 30)), t)
    }

    @Test fun shiftsThatWouldLeaveTheDayOrSkipARingAreRefused() {
        assertFalse(Schedule.canShiftPermanent(alarm(0, 10), -30))
        assertTrue(Schedule.canShiftPermanent(alarm(0, 10, nextDay = true), -30))
        assertFalse(Schedule.canShiftPermanent(alarm(23, 50, nextDay = true), 30))
        val now = LocalDateTime.of(2026, 11, 23, 6, 50)
        assertTrue(Schedule.shiftLosesRing(daily, listOf(alarm(7, 0)), -30, now))
        assertFalse(Schedule.shiftLosesRing(daily, listOf(alarm(7, 0)), -5, now))
        assertFalse(Schedule.shiftLosesRing(daily, listOf(alarm(6, 0)), -30, now)) // already rang today
    }

    @Test fun aOnceAlarmInThePastIsNoticed() {
        val day = LocalDate.of(2026, 11, 23).toEpochDay()
        val now = LocalDateTime.of(2026, 11, 23, 22, 0).atZone(berlin).toInstant()
        assertTrue(Schedule.onceIsPast(day, 6, 0, false, now, berlin))
        assertFalse(Schedule.onceIsPast(day, 6, 0, true, now, berlin))
        assertFalse(Schedule.onceIsPast(day, 23, 0, false, now, berlin))
        val once = alarm(6, 0).copy(recurrence = REC_ONCE, oneTimeEpochDay = day)
        assertNull(Schedule.nextTrigger(daily, once, LocalDateTime.of(2026, 11, 23, 22, 0)))
    }

    @Test fun aDamagedTimerDoesNotTakeTheOthersWithIt() {
        assertEquals(listOf(1000000002L), Timers.parse("oops;1000000002,5000").map { it.id })
    }
}
