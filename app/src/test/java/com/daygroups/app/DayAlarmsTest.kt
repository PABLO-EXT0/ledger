package com.daygroups.app

import com.daygroups.app.data.DayAlarmEntity
import com.daygroups.app.domain.DayAlarms
import com.daygroups.app.domain.DayAlarms.Step
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DayAlarmsTest {
    private val cairo = ZoneId.of("Africa/Cairo")
    private val berlin = ZoneId.of("Europe/Berlin")
    private val today = LocalDate.of(2026, 12, 22)

    private fun at(text: String, zone: ZoneId = cairo) = LocalDateTime.parse(text).atZone(zone).toInstant().toEpochMilli()

    private fun alarm(hour: Int, minute: Int, now: String, zone: ZoneId = cairo) = DayAlarms.scheduled(
        DayAlarmEntity(id = 1, hour = hour, minute = minute, day = 0, setAt = 0), at(now, zone), zone
    )

    private fun step(a: DayAlarmEntity, now: String, zone: ZoneId = cairo, ringing: Boolean = false, late: Long = DayAlarms.LATE_MS) =
        DayAlarms.step(a, at(now, zone), zone, ringing, late)

    @Test fun ringsTodayWhileAheadOtherwiseTomorrow() {
        val day = today.toEpochDay()
        assertEquals(day, alarm(18, 0, "2026-12-22T17:59").day)
        assertEquals(day + 1, alarm(18, 0, "2026-12-22T18:00").day) // this very minute has passed
        assertEquals(day + 1, alarm(6, 30, "2026-12-22T17:00").day)
        assertEquals(day + 1, alarm(0, 0, "2026-12-22T23:59").day)
        assertEquals(day, alarm(23, 59, "2026-12-22T00:00").day)
    }

    @Test fun dismissingARingEditedMeanwhileLeavesTheNewTime() {
        val rung = DayAlarms.fired(alarm(18, 0, "2026-12-22T09:00"), at("2026-12-22T18:00"), cairo)
        assertTrue(DayAlarms.answered(rung) { DayAlarms.stopped(it) }.done)
        val edited = DayAlarms.scheduled(rung.copy(minute = 30), at("2026-12-22T18:01"), cairo)
        assertEquals(edited, DayAlarms.answered(edited) { DayAlarms.stopped(it) })
        assertEquals(edited, DayAlarms.answered(edited) { DayAlarms.snoozed(it, at("2026-12-22T18:11")) })
        assertEquals(Step.Arm(at("2026-12-22T18:30"), false), step(edited, "2026-12-22T18:02"))
    }

    @Test fun aDoneAlarmStaysUntilItsDayEnds() {
        val done = DayAlarms.stopped(DayAlarms.fired(alarm(18, 0, "2026-12-22T09:00"), at("2026-12-22T18:00"), cairo))
        assertEquals(Step.Keep, step(done, "2026-12-22T18:01"))
        assertEquals(Step.Keep, step(done, "2026-12-22T23:59"))
        assertEquals(Step.Delete, step(done, "2026-12-23T00:00"))
    }

    @Test fun ringingAcrossMidnightIsKeptThenDeletedOnceStopped() {
        val ringing = DayAlarms.fired(alarm(23, 59, "2026-12-22T09:00"), at("2026-12-22T23:59"), cairo)
        assertEquals(Step.Keep, step(ringing, "2026-12-23T00:05", ringing = true))
        assertEquals(Step.Delete, step(DayAlarms.stopped(ringing), "2026-12-23T00:05"))
    }

    @Test fun aSnoozeOverMidnightIsNotDeleted() {
        val rang = DayAlarms.fired(alarm(23, 55, "2026-12-22T09:00"), at("2026-12-22T23:55"), cairo)
        val snoozed = DayAlarms.snoozed(rang, at("2026-12-23T00:05"))
        assertEquals(Step.Arm(at("2026-12-23T00:05"), true), step(snoozed, "2026-12-23T00:00"))
        // Due this second: the ring may still be on its way.
        assertTrue(step(snoozed, "2026-12-23T00:05") is Step.Wait)
        val again = DayAlarms.fired(snoozed, at("2026-12-23T00:05"), cairo)
        assertEquals(today.toEpochDay(), again.firedDay) // the day it first rang
        assertEquals(Step.Delete, step(DayAlarms.stopped(again), "2026-12-23T00:06"))
    }

    @Test fun anAlreadyPassedTimeThatNeverRangIsMissedNotDeleted() {
        val a = alarm(18, 0, "2026-12-22T09:00")
        assertEquals(Step.Arm(at("2026-12-22T18:00"), false), step(a, "2026-12-22T17:00"))
        assertTrue(step(a, "2026-12-22T18:05") is Step.Wait) // delivery may be late
        assertEquals(Step.Miss, step(a, "2026-12-22T18:05", late = DayAlarms.BOOT_LATE_MS))
        assertEquals(Step.Miss, step(a, "2026-12-25T08:00")) // phone off for days
        // Reported: it goes when its day is over.
        val told = DayAlarms.stopped(a).copy(missed = true)
        assertEquals(Step.Keep, step(told, "2026-12-22T23:00"))
        assertEquals(Step.Delete, step(told, "2026-12-25T08:00"))
    }

    @Test fun ringingCutOffIsReported() {
        val rang = DayAlarms.fired(alarm(18, 0, "2026-12-22T09:00"), at("2026-12-22T18:00"), cairo)
        assertEquals(Step.Miss, step(rang, "2026-12-22T18:02"))
    }

    @Test fun springForwardRingsTheSkippedTimeLaterAndOnce() {
        // Berlin puts 02:00 forward to 03:00 on 29 March 2026.
        val a = alarm(2, 30, "2026-03-28T23:00", berlin)
        assertEquals(LocalDate.of(2026, 3, 29).toEpochDay(), a.day)
        assertEquals(at("2026-03-29T03:30", berlin), DayAlarms.trigger(a, berlin))
        // Already past 03:00 that day: 02:30 is over, so tomorrow.
        assertEquals(LocalDate.of(2026, 3, 30).toEpochDay(), alarm(2, 30, "2026-03-29T03:10", berlin).day)
    }

    @Test fun fallBackUsesTheSecondTimeRoundOnlyAfterTheFirst() {
        // Berlin puts 03:00 back to 02:00 on 25 October 2026.
        val before = alarm(2, 30, "2026-10-25T01:00", berlin)
        val first = LocalDateTime.parse("2026-10-25T02:30").toInstant(ZoneOffset.ofHours(2)).toEpochMilli()
        assertEquals(first, DayAlarms.trigger(before, berlin))

        val inSecondHour = LocalDateTime.parse("2026-10-25T02:10").toInstant(ZoneOffset.ofHours(1)).toEpochMilli()
        val a = DayAlarms.scheduled(before, inSecondHour, berlin)
        assertEquals(before.day, a.day)
        assertEquals(inSecondHour + 20 * 60_000, DayAlarms.trigger(a, berlin))
    }

    @Test fun timeZoneChangesFollowTheWallClock() {
        val tokyo = ZoneId.of("Asia/Tokyo")
        val a = alarm(18, 0, "2026-12-22T09:00")
        assertEquals(at("2026-12-22T18:00", tokyo), DayAlarms.trigger(a, tokyo))
        // Travelling east past the time: reported, not silently dropped.
        assertEquals(Step.Miss, DayAlarms.step(a, at("2026-12-22T17:00"), tokyo, false))
        // Done, then the local date goes back: still listed, never deleted early.
        val done = DayAlarms.stopped(a)
        assertEquals(Step.Keep, DayAlarms.step(done, at("2026-12-22T01:00"), ZoneId.of("America/New_York"), false))
    }

    @Test fun aClockPutBackRearmsAWaitingAlarm() {
        val a = alarm(18, 0, "2026-12-22T09:00")
        assertEquals(Step.Arm(at("2026-12-22T18:00"), false), step(a, "2026-12-20T12:00"))
    }

    @Test fun restoringFromTrashNeverLeavesOneWithNothingToDo() {
        val trashed = alarm(18, 0, "2026-12-22T09:00").copy(deletedAt = 1)
        val soon = DayAlarms.restored(trashed, at("2026-12-22T10:00"), cairo)
        assertEquals(trashed.copy(deletedAt = null), soon)
        val late = DayAlarms.restored(trashed, at("2026-12-24T19:00"), cairo)
        assertEquals(today.plusDays(3).toEpochDay(), late.day)
    }

    @Test fun upcomingLeavesOutDoneAndPastOnes() {
        val a = alarm(18, 0, "2026-12-22T09:00")
        val now = LocalDateTime.parse("2026-12-22T10:00")
        assertEquals(DayAlarms.pseudoId(1), DayAlarms.next(null, listOf(a), now, cairo)!!.alarm.id)
        assertNull(DayAlarms.next(null, listOf(DayAlarms.stopped(a)), now, cairo))
        assertNull(DayAlarms.next(null, listOf(a), now.plusDays(1), cairo))
        assertEquals(1, DayAlarms.today(emptyList(), listOf(a), now, cairo).size)
    }

    @Test fun backupKeepsOnlyAlarmsStillToRing() {
        val a = alarm(18, 0, "2026-12-22T09:00").copy(label = "Call")
        val json = DayAlarms.toJson(listOf(a, DayAlarms.stopped(a), a.copy(deletedAt = 5)))
        assertEquals(1, json.length())
        val back = DayAlarms.fromJson(json, at("2026-12-22T12:00"), cairo).single()
        assertEquals("Call", back.label)
        assertEquals(a.day, back.day)
        assertTrue(DayAlarms.fromJson(json, at("2026-12-23T12:00"), cairo).isEmpty())
        assertTrue(DayAlarms.fromJson(null, 0, cairo).isEmpty()) // an old backup
        assertTrue(DayAlarms.fromJson(JSONArray(), 0, cairo).isEmpty())
    }

    @Test fun pseudoIdsStayClearOfAlarmsAndTimers() {
        assertTrue(DayAlarms.isDayAlarm(DayAlarms.pseudoId(1)))
        assertTrue(!DayAlarms.isDayAlarm(12) && !DayAlarms.isDayAlarm(Repo.TIMER_BASE + 1) && !DayAlarms.isDayAlarm(Repo.TEST_ID))
    }
}
