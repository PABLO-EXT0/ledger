package com.daygroups.app

import android.app.AlarmManager
import android.app.Application
import android.content.Context
import android.os.Looper
import com.daygroups.app.data.AlarmEntity
import com.daygroups.app.data.GroupEntity
import com.daygroups.app.domain.Schedule
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

class SkipScheduleTest {
    private val group = GroupEntity(id = 1, name = "Work", daysMask = Schedule.ALL_DAYS)
    private val early = AlarmEntity(id = 1, groupId = 1, hour = 4, minute = 50)
    private fun at(day: Int, h: Int, m: Int, s: Int = 0) = LocalDateTime.of(2026, 12, day, h, m, s)
    private fun skippedAt(t: LocalDateTime) = early.copy(skipTrigger = Schedule.epochSecond(t))

    private fun next(a: AlarmEntity, now: LocalDateTime, grace: Long = 60) =
        Schedule.upcoming(listOf(group), listOf(a), now, graceSeconds = grace)?.trigger

    @Test fun aSkippedRingIsListedUntilItsTimeAndNotShownAsNext() {
        val a = skippedAt(at(23, 4, 50))
        assertEquals(at(23, 4, 50), Schedule.skipped(listOf(group), listOf(a), at(23, 4, 0)).single().trigger)
        assertEquals(at(24, 4, 50), next(a, at(23, 4, 0)))
        assertEquals(at(24, 4, 50), next(a, at(23, 4, 50, 30))) // not "ringing now"
        assertEquals(emptyList<Any>(), Schedule.skipped(listOf(group), listOf(a), at(23, 4, 50)))
    }

    @Test fun nothingIsListedForAnAlarmThatWouldNotRingAnyway() {
        val a = skippedAt(at(23, 4, 50))
        val now = at(23, 4, 0)
        assertEquals(emptyList<Any>(), Schedule.skipped(listOf(group.copy(enabled = false)), listOf(a), now))
        assertEquals(emptyList<Any>(), Schedule.skipped(listOf(group), listOf(a.copy(enabled = false)), now))
        // The group was shifted after the skip, so the mark fits no ring any more.
        val shifted = group.copy(shiftMinutes = 15, shiftEpochDay = at(23, 0, 0).toLocalDate().toEpochDay())
        assertEquals(emptyList<Any>(), Schedule.skipped(listOf(shifted), listOf(a), now))
    }

    @Test fun aSurfaceWithoutGraceDropsTheAlarmAsSoonAsItRings() {
        assertEquals(at(23, 4, 50), next(early, at(23, 4, 50, 5)))
        assertEquals(at(24, 4, 50), next(early, at(23, 4, 50, 5), grace = 0))
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class SkipRepoTest {
    private val app = RuntimeEnvironment.getApplication()

    // Repo is a singleton, so after other tests it still holds the application it was first given.
    private fun armed() = shadowOf(Repo.context.getSystemService(Context.ALARM_SERVICE) as AlarmManager)
        .scheduledAlarms.map { it.triggerAtMs }

    private fun millis(t: LocalDateTime) = Schedule.epochSecond(t) * 1000

    /** Off the main thread with the looper kept running: rescheduling hands work to the main thread. */
    private fun run(block: suspend () -> Unit) {
        val job = CoroutineScope(Dispatchers.IO).async { block() }
        while (!job.isCompleted) { shadowOf(Looper.getMainLooper()).idle(); Thread.sleep(10) }
        runBlocking { job.await() }
    }

    @Test fun aSecondSkipKeepsTheFirstAndBringingBackRearms() = run {
        Repo.init(app)
        val due = LocalDateTime.now().plusHours(2).truncatedTo(ChronoUnit.MINUTES)
        val gid = Repo.dao.insertGroup(GroupEntity(name = "Work", daysMask = Schedule.ALL_DAYS))
        val id = Repo.dao.insertAlarm(AlarmEntity(groupId = gid, hour = due.hour, minute = due.minute))
        suspend fun alarm() = Repo.dao.alarm(id)!!

        Repo.setSkipNext(alarm(), true)
        assertEquals(Schedule.epochSecond(due), alarm().skipTrigger)
        assertEquals(true, millis(due.plusDays(1)) in armed())
        assertEquals(false, millis(due) in armed())

        // The screen now shows tomorrow's ring. Skipping that must not quietly bring today's back, or claim to work.
        Repo.setSkipNext(alarm(), true)
        assertEquals(Schedule.epochSecond(due), alarm().skipTrigger)

        Repo.setSkipNext(alarm(), false)
        assertNull(alarm().skipTrigger)
        assertEquals(true, millis(due) in armed())
    }
}
