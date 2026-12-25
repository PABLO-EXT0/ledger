package com.daygroups.app

import com.daygroups.app.data.AlarmEntity
import com.daygroups.app.data.GroupEntity
import com.daygroups.app.domain.Schedule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek.MONDAY
import java.time.DayOfWeek.THURSDAY
import java.time.DayOfWeek.WEDNESDAY
import java.time.LocalDate
import java.time.LocalDateTime

/**
 * Calendar reference (2026): Thu Nov 19, Fri 20, Sat 21, Sun 22, Mon 23, Tue 24, Wed 25, Thu 26.
 * Mon Dec 7.
 */
class ScheduleTest {

    private val monWed = Schedule.bit(MONDAY) or Schedule.bit(WEDNESDAY)
    private val thu = Schedule.bit(THURSDAY)

    private fun group(
        mask: Int,
        id: Long = 1,
        enabled: Boolean = true,
        start: LocalDate? = null,
        end: LocalDate? = null,
        windowed: Boolean = start != null || end != null
    ) = GroupEntity(
        id = id, name = "g$id", enabled = enabled, alwaysActive = !windowed,
        startEpochDay = start?.toEpochDay(), endEpochDay = end?.toEpochDay(), daysMask = mask
    )

    private fun alarm(
        h: Int, m: Int, id: Long = 1, groupId: Long = 1, nextDay: Boolean = false, enabled: Boolean = true
    ) = AlarmEntity(id = id, groupId = groupId, hour = h, minute = m, nextDay = nextDay, enabled = enabled)

    private fun at(d: Int, h: Int, m: Int, s: Int = 0, month: Int = 11) = LocalDateTime.of(2026, month, d, h, m, s)

    // ---- day / date-window logic --------------------------------------------------------------

    @Test fun activeOnlyOnSelectedWeekdays() {
        val g = group(monWed)
        assertTrue(Schedule.isGroupActiveOn(g, LocalDate.of(2026, 11, 23))) // Mon
        assertFalse(Schedule.isGroupActiveOn(g, LocalDate.of(2026, 11, 24))) // Tue
        assertTrue(Schedule.isGroupActiveOn(g, LocalDate.of(2026, 11, 25))) // Wed
        assertFalse(Schedule.isGroupActiveOn(g, LocalDate.of(2026, 11, 22))) // Sun
    }

    @Test fun dateWindowIsInclusiveOnBothEnds() {
        val g = group(Schedule.ALL_DAYS, start = LocalDate.of(2026, 11, 23), end = LocalDate.of(2026, 11, 25))
        assertFalse(Schedule.isGroupActiveOn(g, LocalDate.of(2026, 11, 22)))
        assertTrue(Schedule.isGroupActiveOn(g, LocalDate.of(2026, 11, 23)))
        assertTrue(Schedule.isGroupActiveOn(g, LocalDate.of(2026, 11, 25)))
        assertFalse(Schedule.isGroupActiveOn(g, LocalDate.of(2026, 11, 26)))
    }

    @Test fun weekdayAndWindowMustBothMatch() {
        val g = group(thu, start = LocalDate.of(2026, 11, 20), end = LocalDate.of(2026, 12, 31))
        assertFalse(Schedule.isGroupActiveOn(g, LocalDate.of(2026, 11, 19))) // Thu but before window
        assertTrue(Schedule.isGroupActiveOn(g, LocalDate.of(2026, 11, 26))) // Thu inside window
        assertFalse(Schedule.isGroupActiveOn(g, LocalDate.of(2026, 11, 27))) // inside window, wrong weekday
    }

    @Test fun alwaysActiveIgnoresStoredDates() {
        val g = group(thu).copy(alwaysActive = true, startEpochDay = 0, endEpochDay = 1)
        assertTrue(Schedule.isGroupActiveOn(g, LocalDate.of(2026, 11, 19)))
    }

    // ---- next trigger -------------------------------------------------------------------------

    @Test fun laterTodayWhenGroupRunsToday() {
        val t = Schedule.nextTrigger(group(thu), alarm(15, 10), at(19, 10, 0))
        assertEquals(at(19, 15, 10), t)
    }

    @Test fun nextWeekWhenTodaysTimeHasPassed() {
        val t = Schedule.nextTrigger(group(thu), alarm(5, 0), at(19, 10, 0))
        assertEquals(at(26, 5, 0), t)
    }

    @Test fun triggerExactlyNowIsNotNext() {
        val t = Schedule.nextTrigger(group(thu), alarm(10, 0), at(19, 10, 0))
        assertEquals(at(26, 10, 0), t)
    }

    @Test fun picksNearestSelectedDay() {
        // From Thursday evening, Mon/Wed group: next is Monday.
        val t = Schedule.nextTrigger(group(monWed), alarm(5, 0), at(19, 20, 0))
        assertEquals(at(23, 5, 0), t)
    }

    @Test fun afterMidnightAlarmRingsOnFollowingCalendarDay() {
        val g = group(monWed)
        val a = alarm(0, 15, nextDay = true)
        assertEquals(at(24, 0, 15), Schedule.nextTrigger(g, a, at(23, 22, 0))) // Mon group -> Tue 00:15
        // Tue 00:20: that one has passed, the Wed group's alarm rings Thu 00:15
        assertEquals(at(26, 0, 15), Schedule.nextTrigger(g, a, at(24, 0, 20)))
    }

    @Test fun afterMidnightAlarmOfYesterdaysGroupDayIsFoundEarlyMorning() {
        // Tue 00:10, Monday's 00:15 (next-day) alarm is still ahead.
        val t = Schedule.nextTrigger(group(monWed), alarm(0, 15, nextDay = true), at(24, 0, 10))
        assertEquals(at(24, 0, 15), t)
    }

    @Test fun windowStartingInTheFutureSkipsAhead() {
        val g = group(Schedule.bit(MONDAY), start = LocalDate.of(2026, 12, 7), end = LocalDate.of(2026, 12, 31))
        assertEquals(LocalDateTime.of(2026, 12, 7, 5, 0), Schedule.nextTrigger(g, alarm(5, 0), at(19, 12, 0)))
    }

    @Test fun windowThatHasEndedNeverRings() {
        val g = group(thu, start = LocalDate.of(2026, 11, 1), end = LocalDate.of(2026, 11, 19))
        assertNull(Schedule.nextTrigger(g, alarm(5, 0), at(19, 20, 0)))
    }

    @Test fun noDaysNeverRings() {
        assertNull(Schedule.nextTrigger(group(0), alarm(5, 0), at(19, 10, 0)))
    }

    // ---- upcoming across groups ---------------------------------------------------------------

    @Test fun upcomingPicksEarliestAndIgnoresDisabled() {
        val g1 = group(thu, id = 1)
        val g2 = group(thu, id = 2)
        val g3 = group(thu, id = 3, enabled = false)
        val alarms = listOf(
            alarm(15, 10, id = 10, groupId = 1),
            alarm(12, 45, id = 11, groupId = 2),
            alarm(11, 0, id = 12, groupId = 3), // earlier, but its group is off
            alarm(11, 30, id = 13, groupId = 2, enabled = false) // earlier, but alarm is off
        )
        val u = Schedule.upcoming(listOf(g1, g2, g3), alarms, at(19, 10, 0))
        assertNotNull(u)
        assertEquals(11L, u!!.alarm.id)
        assertEquals(at(19, 12, 45), u.trigger)
    }

    @Test fun upcomingReportsAlarmDueWithinTheLastMinuteAsNow() {
        val u = Schedule.upcoming(listOf(group(thu)), listOf(alarm(10, 0)), at(19, 10, 0, 30))
        assertNotNull(u)
        assertFalse(u!!.trigger.isAfter(at(19, 10, 0, 30))) // due now
    }

    @Test fun upcomingIsNullWhenEverythingIsOff() {
        val u = Schedule.upcoming(listOf(group(thu, enabled = false)), listOf(alarm(15, 0)), at(19, 10, 0))
        assertNull(u)
    }

    @Test fun remainingTodayKeepsOnlyLaterAlarmsOfTodayInOrder() {
        val alarms = listOf(alarm(18, 0, id = 1), alarm(9, 0, id = 2), alarm(12, 0, id = 3), alarm(1, 0, id = 4, nextDay = true))
        val list = Schedule.remainingToday(listOf(group(thu)), alarms, at(19, 10, 0))
        assertEquals(listOf(3L, 1L), list.map { it.alarm.id }) // 09:00 passed; the +1 day alarm rings tomorrow
    }

    @Test fun customDaysAndOneTimeOverrideTheGroupDays() {
        val g = group(thu)
        // Thu Nov 19 2026, 10:00. Custom Mon only -> Mon Nov 23.
        val custom = alarm(8, 0).copy(recurrence = com.daygroups.app.data.REC_CUSTOM, customDaysMask = Schedule.bit(MONDAY))
        assertEquals(at(23, 8, 0), Schedule.nextTrigger(g, custom, at(19, 10, 0)))
        // One-time on Sat Nov 21 rings once, then never.
        val once = alarm(8, 0).copy(recurrence = com.daygroups.app.data.REC_ONCE, oneTimeEpochDay = LocalDate.of(2026, 11, 21).toEpochDay())
        assertEquals(at(21, 8, 0), Schedule.nextTrigger(g, once, at(19, 10, 0)))
        assertNull(Schedule.nextTrigger(g, once, at(21, 9, 0)))
    }

    // ---- per-day exclusive mode ----------------------------------------------------------------

    private val mon = Schedule.bit(MONDAY)
    private val monFri = 31

    @Test fun exclusiveDaySilencesOlderGroupOnThatDayOnly() {
        val a = group(monFri, id = 1).copy(activatedAt = 1)
        val b = group(mon, id = 2).copy(activatedAt = 2) // switched on later, so it wins Monday
        assertEquals(mapOf(1L to mon), Schedule.suppressedDays(listOf(a, b), mon))
        val from = at(20, 10, 0) // Fri
        assertEquals(at(24, 8, 0), Schedule.nextTrigger(a, alarm(8, 0), from, mon)) // A skips Mon, rings Tue
        assertEquals(at(23, 8, 0), Schedule.nextTrigger(b, alarm(8, 0, groupId = 2), from, 0))
        assertEquals(at(21 + 2, 8, 0), Schedule.upcoming(listOf(a, b), listOf(alarm(8, 0, id = 1), alarm(8, 0, id = 2, groupId = 2)), from, mon)!!.trigger)
    }

    @Test fun switchingTheOlderGroupBackOnSilencesTheOther() {
        val a = group(monFri, id = 1).copy(activatedAt = 3) // re-activated after B
        val b = group(mon, id = 2).copy(activatedAt = 2)
        assertEquals(mapOf(2L to mon), Schedule.suppressedDays(listOf(a, b), mon))
        assertNull(Schedule.nextTrigger(b, alarm(8, 0, groupId = 2), at(20, 10, 0), mon)) // B only runs Monday
        assertEquals(at(23, 8, 0), Schedule.nextTrigger(a, alarm(8, 0), at(20, 10, 0), 0)) // A won, nothing suppressed
    }

    @Test fun nonExclusiveOrUnsharedDaysAreUntouched() {
        val a = group(monFri, id = 1).copy(activatedAt = 1)
        val b = group(mon, id = 2).copy(activatedAt = 2)
        assertTrue(Schedule.suppressedDays(listOf(a, b), 0).isEmpty())
        assertTrue(Schedule.suppressedDays(listOf(a, b), Schedule.bit(java.time.DayOfWeek.TUESDAY)).isEmpty())
        assertTrue(Schedule.suppressedDays(listOf(a, b.copy(enabled = false)), mon).isEmpty())
    }

    @Test fun skippingNextRingOnlyAffectsThatOccurrence() {
        val g = group(thu)
        val a = alarm(8, 0)
        val skipped = a.copy(skipTrigger = Schedule.epochSecond(at(19, 8, 0)))
        assertEquals(at(26, 8, 0), Schedule.nextTrigger(g, skipped, at(19, 7, 0))) // next Thursday
        assertEquals(at(26, 8, 0), Schedule.nextTrigger(g, a, at(19, 9, 0))) // skip mark is stale after it passes
        assertEquals(at(19, 8, 0), Schedule.nextOccurrence(g, skipped, at(19, 7, 0)))
    }

    private fun later(alarms: List<AlarmEntity>, now: LocalDateTime): List<Long> {
        val groups = listOf(group(Schedule.ALL_DAYS))
        return Schedule.laterToday(
            Schedule.remainingToday(groups, alarms, now), Schedule.upcoming(groups, alarms, now)
        ).map { it.alarm.id }
    }

    @Test fun laterTodayLeavesOutTheNextAlarmAndStopsAtThree() {
        val alarms = (1..6).map { alarm(8 + it, 0, id = it.toLong()) }
        assertEquals(listOf(2L, 3L, 4L), later(alarms, at(19, 7, 0)))
    }

    @Test fun laterTodayLeavesOutTomorrow() {
        val alarms = listOf(alarm(22, 0, id = 1), alarm(23, 0, id = 2), alarm(6, 0, id = 3))
        assertEquals(listOf(2L), later(alarms, at(19, 21, 0)))
    }

    @Test fun laterTodayIsEmptyWhenNothingFollows() {
        assertTrue(later(listOf(alarm(22, 0)), at(19, 21, 0)).isEmpty())
        assertTrue(later(listOf(alarm(6, 0)), at(19, 21, 0)).isEmpty()) // next one is tomorrow
        assertTrue(later(emptyList(), at(19, 21, 0)).isEmpty())
    }

    @Test fun laterTodayKeepsAnAlarmFollowingOneThatIsRingingNow() {
        val alarms = listOf(alarm(8, 0, id = 1), alarm(9, 0, id = 2))
        assertEquals(listOf(2L), later(alarms, at(19, 8, 0, 30)))
    }

    // ---- today-only shift, permanent shift, today-only override --------------------------------

    @Test fun todayOnlyShiftAffectsOnlyShiftEpochDayAndRevertsNextWeek() {
        val thuNov19 = LocalDate.of(2026, 11, 19)
        val g = group(thu).copy(shiftMinutes = 30, shiftEpochDay = thuNov19.toEpochDay())
        val a = alarm(8, 0)
        // On Thu Nov 19 at 07:00, shifted +30m -> 08:30.
        assertEquals(at(19, 8, 30), Schedule.nextTrigger(g, a, at(19, 7, 0)))
        // After 08:30 on Thu Nov 19, next Thu (Nov 26) reverts to 08:00.
        assertEquals(at(26, 8, 0), Schedule.nextTrigger(g, a, at(19, 8, 35)))

        // Shifted across midnight forward: 23:45 + 30m on Thu Nov 19 -> Fri Nov 20 00:15 (found even at Fri 00:05).
        val late = alarm(23, 45)
        assertEquals(at(20, 0, 15), Schedule.nextTrigger(g, late, at(20, 0, 5)))

        // One-time alarm on shiftEpochDay is also shifted.
        val once = alarm(9, 0).copy(recurrence = com.daygroups.app.data.REC_ONCE, oneTimeEpochDay = thuNov19.toEpochDay())
        assertEquals(at(19, 9, 30), Schedule.nextTrigger(g, once, at(19, 8, 0)))
    }

    @Test fun shiftAlarmPermanentWrapsAcrossMidnightAndClearsSkip() {
        val a = alarm(23, 45).copy(skipTrigger = 12345L)
        val forward = Schedule.shiftAlarmPermanent(a, 30)
        assertEquals(0, forward.hour)
        assertEquals(15, forward.minute)
        assertTrue(forward.nextDay)
        assertNull(forward.skipTrigger)

        val backward = Schedule.shiftAlarmPermanent(forward, -30)
        assertEquals(23, backward.hour)
        assertEquals(45, backward.minute)
        assertFalse(backward.nextDay)
        assertNull(backward.skipTrigger)

        val wrapFromMidnight = Schedule.shiftAlarmPermanent(alarm(0, 10, nextDay = false), -20)
        assertEquals(23, wrapFromMidnight.hour)
        assertEquals(50, wrapFromMidnight.minute)
        assertFalse(wrapFromMidnight.nextDay)
    }

    @Test fun todayOverrideSuppressesOtherGroupsOnlyOnThatDate() {
        val thuNov19 = LocalDate.of(2026, 11, 19)
        val g1 = group(thu, id = 1).copy(activatedAt = 2)
        val g2 = group(thu, id = 2).copy(activatedAt = 1)
        val alarms = listOf(alarm(8, 0, id = 1, groupId = 1), alarm(9, 0, id = 2, groupId = 2))

        // Without override (with Thu exclusive), g1 wins -> 08:00.
        assertEquals(at(19, 8, 0), Schedule.upcoming(listOf(g1, g2), alarms, at(19, 7, 0), thu)!!.trigger)

        // With todayOverride for g2 on Thu Nov 19, g1 is suppressed on Nov 19 and g2 rings at 09:00.
        val ov = thuNov19 to 2L
        val u = Schedule.upcoming(listOf(g1, g2), alarms, at(19, 7, 0), thu, ov)
        assertNotNull(u)
        assertEquals(2L, u!!.alarm.id)
        assertEquals(at(19, 9, 0), u.trigger)

        // remainingToday only includes g2 on Nov 19.
        val todayList = Schedule.remainingToday(listOf(g1, g2), alarms, at(19, 7, 0), thu, ov)
        assertEquals(listOf(2L), todayList.map { it.alarm.id })

        // Auto-reverts the next week (Thu Nov 26): g1 wins again at 08:00.
        assertEquals(at(26, 8, 0), Schedule.upcoming(listOf(g1, g2), alarms, at(19, 10, 0), thu, ov)!!.trigger)

        // Stale past-date override is ignored on Nov 19.
        val stale = LocalDate.of(2026, 11, 18) to 2L
        assertEquals(at(19, 8, 0), Schedule.upcoming(listOf(g1, g2), alarms, at(19, 7, 0), thu, stale)!!.trigger)
    }

    @Test fun retimingKeepsAfterMidnightOnlyWhileItStaysPastMidnight() {
        val bed = alarm(0, 30, nextDay = true)
        fun flag(a: AlarmEntity, h: Int, m: Int) = Schedule.retime(a, h, m).nextDay
        assertTrue(flag(bed, 0, 30))
        assertTrue(flag(bed, 1, 15))
        assertTrue(flag(bed, 0, 0))
        assertFalse(flag(bed, 23, 30))
        assertFalse(flag(bed, 18, 0))
        assertTrue(flag(alarm(23, 30, nextDay = true), 0, 30))
        assertFalse(flag(alarm(23, 30), 0, 30))
        assertFalse(flag(alarm(20, 0), 7, 0))
    }

    @Test fun groupsAreCountedFromTodayRoundTheWeek() {
        val friday = java.time.LocalDate.of(2026, 12, 25)
        fun group(vararg days: java.time.DayOfWeek) =
            com.daygroups.app.data.GroupEntity(id = 1, name = "g", daysMask = days.fold(0) { m, d -> m or Schedule.bit(d) })
        assertEquals(0, Schedule.daysAway(group(java.time.DayOfWeek.FRIDAY), friday))
        assertEquals(1, Schedule.daysAway(group(java.time.DayOfWeek.SATURDAY), friday))
        assertEquals(3, Schedule.daysAway(group(java.time.DayOfWeek.MONDAY), friday))
        assertEquals(6, Schedule.daysAway(group(java.time.DayOfWeek.THURSDAY), friday))
        assertEquals(0, Schedule.daysAway(group(java.time.DayOfWeek.MONDAY, java.time.DayOfWeek.FRIDAY), friday))
        assertEquals(Schedule.NO_DAY, Schedule.daysAway(group(), friday))
        assertEquals("Friday, today", Schedule.dayHeading(0, friday))
        assertEquals("Monday", Schedule.dayHeading(3, friday))
        assertEquals("No days", Schedule.dayHeading(Schedule.NO_DAY, friday))
    }
}
