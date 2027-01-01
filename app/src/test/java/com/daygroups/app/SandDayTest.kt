package com.daygroups.app

import android.app.Application
import com.daygroups.app.alarm.RangLog
import com.daygroups.app.data.DayRecordEntity
import com.daygroups.app.data.EntryEntity
import com.daygroups.app.data.TX_PAY
import com.daygroups.app.data.TX_SALARY
import com.daygroups.app.domain.SandDay
import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** What goes into the jars. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class SandDayTest {
    private val app get() = RuntimeEnvironment.getApplication()

    @Test fun `a day is made of the routine, what was spent and what rang`() {
        val days = SandDay.of(
            listOf(DayRecordEntity(10, 4, 3)),
            listOf(EntryEntity(day = 10, account = 0, type = TX_PAY, amount = 50), EntryEntity(day = 10, account = 0, type = TX_SALARY, amount = 900)),
            mapOf(10L to (2 to 1), 9L to (1 to 0))
        )
        assertEquals(SandDay(alarms = 2, due = 4, done = 3, entries = 1, spent = 50, timers = 1), days[10])
        assertEquals(SandDay(alarms = 1), days[9])
        assertTrue(SandDay().empty)
    }

    @Test fun `rings are counted by routine day, backed up and merged`() {
        RangLog.add(app, timer = false, now = LocalDateTime.of(2027, 1, 2, 8, 0))
        // Before 4 in the morning it is still the day before.
        RangLog.add(app, timer = false, now = LocalDateTime.of(2027, 1, 3, 2, 0))
        RangLog.add(app, timer = true, now = LocalDateTime.of(2027, 1, 2, 9, 0))
        val day = LocalDateTime.of(2027, 1, 2, 8, 0).toLocalDate().toEpochDay()
        assertEquals(2 to 1, RangLog.all(app)[day])
        val backup = RangLog.export(app)
        RangLog.import(app, backup)
        assertEquals("the same backup twice adds nothing", 2 to 1, RangLog.all(app)[day])
    }
}
