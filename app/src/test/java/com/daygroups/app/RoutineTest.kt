package com.daygroups.app

import com.daygroups.app.data.DayRecordEntity
import com.daygroups.app.data.LOG_COUNTED
import com.daygroups.app.data.LOG_DONE
import com.daygroups.app.data.LOG_SKIP
import com.daygroups.app.data.LogEntity
import com.daygroups.app.data.ProductEntity
import com.daygroups.app.data.PurchaseEntity
import com.daygroups.app.data.SLOT_MORNING
import com.daygroups.app.data.SLOT_NIGHT
import com.daygroups.app.data.SLOT_SHOWER
import com.daygroups.app.data.ST_PAUSED
import com.daygroups.app.domain.DayMark
import com.daygroups.app.domain.Routine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth

class RoutineTest {

    private val today = LocalDate.of(2026, 12, 5) // Saturday
    private val t = today.toEpochDay()

    private fun daily(
        id: Long = 1, usesLeft: Double? = 10.0, spares: Int = 0, upp: Double = 30.0, settled: Long = t
    ) = ProductEntity(id = id, name = "p$id", morningDays = 127, usesPerPack = upp, usesLeft = usesLeft, spares = spares, settledDay = settled)

    private fun log(day: Long, state: Int = LOG_DONE, id: Long = 1) = LogEntity(id, day, SLOT_MORNING, state)

    @Test fun routineDayRollsOverAtFour() {
        assertEquals(today, Routine.routineDay(LocalDateTime.of(2026, 12, 6, 0, 30)))
        assertEquals(today.plusDays(1), Routine.routineDay(LocalDateTime.of(2026, 12, 6, 4, 0)))
    }

    @Test fun durationFollowsFrequency() {
        val upp = Routine.usesPerPack(60, 3)
        assertEquals(25.714285, upp, 1e-5)
        val three = daily(upp = upp).copy(morningDays = 0, showerDays = 82)
        assertEquals(3, Routine.perWeek(three))
        assertEquals(60, Routine.packDays(three))
        assertEquals(26, Routine.packDays(daily(upp = upp)))
        assertEquals(60.0, Routine.usesPerPack(60, 0), 1e-9)
    }

    @Test fun dueOnlyWhenActiveAndScheduled() {
        val p = daily().copy(morningDays = 1 shl 5) // Saturday
        assertTrue(Routine.isDue(p, SLOT_MORNING, today))
        assertFalse(Routine.isDue(p, SLOT_MORNING, today.plusDays(1)))
        assertFalse(Routine.isDue(p.copy(status = ST_PAUSED), SLOT_MORNING, today))
    }

    @Test fun settleConsumesUntickedScheduledUsesOnce() {
        val first = Routine.settle(listOf(daily(settled = t - 4)), emptyList(), today)
        assertEquals(6.0, first.products[0].usesLeft!!, 1e-9)
        assertEquals(t, first.products[0].settledDay)
        assertEquals(listOf(t - 4, t - 3, t - 2, t - 1), first.days.map { it.day })
        val again = Routine.settle(first.products, emptyList(), today)
        assertEquals(first.products, again.products)
        assertTrue(again.days.isEmpty())
        // Clock moved back: nothing changes.
        assertEquals(first.products, Routine.settle(first.products, emptyList(), today.minusDays(3)).products)
    }

    @Test fun skippedPausedAndOptionalUseNothing() {
        val ps = listOf(
            daily(id = 1, settled = t - 1),
            daily(id = 2, settled = t - 1).copy(status = ST_PAUSED),
            daily(id = 3, settled = t - 1).copy(optional = true)
        )
        val s = Routine.settle(ps, listOf(log(t - 1, LOG_SKIP)), today)
        assertEquals(listOf(10.0, 10.0, 10.0), s.products.map { it.usesLeft })
        assertEquals(DayRecordEntity(t - 1, 0, 0), s.days.single())
    }

    @Test fun tickCountsEvenWhenPaused() {
        val p = daily(settled = t - 1).copy(status = ST_PAUSED)
        assertEquals(9.0, Routine.settle(listOf(p), listOf(log(t - 1)), today).products[0].usesLeft!!, 1e-9)
    }

    @Test fun notOpenedOnlyOpensOnTick() {
        val p = daily(usesLeft = null, spares = 1, settled = t - 3)
        assertNull(Routine.settle(listOf(p), emptyList(), today).products[0].usesLeft)
        val r = Routine.settle(listOf(p), listOf(log(t - 1)), today).products[0]
        assertEquals(0, r.spares)
        assertEquals(29.0, r.usesLeft!!, 1e-9)
    }

    @Test fun emptyPackOpensSpare() {
        val r = Routine.consume(daily(usesLeft = 1.0, spares = 1), 3)
        assertEquals(0, r.spares)
        assertEquals(28.0, r.usesLeft!!, 1e-9)
        assertEquals(2.0, r.used, 1e-9)
        val none = Routine.consume(daily(usesLeft = 1.0), 3)
        assertEquals(0.0, none.usesLeft!!, 1e-9)
        assertEquals(3.0, none.used, 1e-9)
        assertNull(Routine.consume(daily(usesLeft = null, upp = 0.0), 1).usesLeft)
    }

    @Test fun sparesDelayWarning() {
        assertTrue(Routine.isLow(daily(usesLeft = 5.0)))
        val spare = daily(usesLeft = 5.0, spares = 1)
        assertEquals(35, Routine.daysLeft(spare))
        assertFalse(Routine.isLow(spare))
        assertFalse(Routine.isLow(daily(usesLeft = 5.0).copy(restock = false)))
        assertNull(Routine.daysLeft(daily().copy(morningDays = 0)))
        assertNull(Routine.daysLeft(daily(upp = 0.0)))
        assertNull(Routine.daysLeft(daily(usesLeft = null)))
    }

    @Test fun ranOutAveragesEstimate() {
        assertEquals(25.0, Routine.ranOut(daily().copy(used = 20.0)).usesPerPack, 1e-9)
        val unused = Routine.ranOut(daily())
        assertEquals(30.0, unused.usesPerPack, 1e-9)
        assertEquals(0.0, unused.usesLeft!!, 1e-9)
        val opened = Routine.ranOut(daily(spares = 1).copy(used = 20.0))
        assertEquals(0, opened.spares)
        assertEquals(25.0, opened.usesLeft!!, 1e-9)
        assertNull(Routine.ranOut(daily(usesLeft = null)).usesLeft)
    }

    @Test fun stillHaveSetsTheOpenPack() {
        val three = daily().copy(morningDays = 0, showerDays = 82, used = 4.0)
        val r = Routine.stillHave(three, 14)
        assertEquals(6.0, r.usesLeft!!, 1e-9)
        assertEquals(4.0, r.used, 1e-9)
        assertEquals(14, Routine.daysLeft(r))
        assertEquals(14.0, Routine.stillHave(daily().copy(morningDays = 0), 14).usesLeft!!, 1e-9)
    }

    @Test fun countedTicksAreNotConsumedTwice() {
        val logs = listOf(log(t, LOG_COUNTED))
        assertEquals(10.0, Routine.effective(daily(), logs).usesLeft!!, 1e-9)
        assertEquals(9.0, Routine.effective(daily(), listOf(log(t), log(t, id = 2))).usesLeft!!, 1e-9)
        val s = Routine.settle(listOf(daily()), logs, today.plusDays(1))
        assertEquals(10.0, s.products[0].usesLeft!!, 1e-9)
        assertEquals(DayRecordEntity(t, 1, 1), s.days.single())
    }

    @Test fun recordsAndStreak() {
        // t-4 complete, t-3 missed, t-2 complete, t-1 skipped only
        val s = Routine.settle(listOf(daily(settled = t - 4)), listOf(log(t - 4), log(t - 2), log(t - 1, LOG_SKIP)), today)
        assertEquals(
            listOf(DayRecordEntity(t - 4, 1, 1), DayRecordEntity(t - 3, 1, 0), DayRecordEntity(t - 2, 1, 1), DayRecordEntity(t - 1, 0, 0)),
            s.days
        )
        assertEquals(1, Routine.streak(s.days.shuffled(), today, 1, 0)) // today unfinished does not break
        assertEquals(2, Routine.streak(s.days, today, 1, 1))
        assertEquals(1, Routine.streak(s.days, today, 0, 0))
    }

    @Test fun moneySums() {
        val p = daily(upp = 60.0).copy(price = 150, health = true)
        assertEquals(75, Routine.monthlyAverage(listOf(p, p.copy(restock = false), p.copy(status = ST_PAUSED), p.copy(usesPerPack = 0.0), p.copy(health = false))))
        val buys = listOf(
            PurchaseEntity(productId = 1, name = "a", qty = 2, unitPrice = 150, day = t),
            PurchaseEntity(productId = 1, name = "a", qty = 1, unitPrice = 99, day = LocalDate.of(2026, 11, 30).toEpochDay())
        )
        val prods = listOf(p.copy(id = 1))
        assertEquals(300L, Routine.spentIn(buys, prods, YearMonth.of(2026, 12)))
        assertEquals(0L, Routine.spentIn(buys, listOf(p.copy(id = 1, health = false)), YearMonth.of(2026, 12)))
        assertEquals(0L, Routine.spentIn(buys, listOf(p.copy(id = 2)), YearMonth.of(2026, 12)))
    }

    @Test fun needToBuyIsSoonestFirstWithinThirtyDays() {
        val ps = listOf(daily(1, 25.0), daily(2, 40.0), daily(3, 3.0), daily(4, 1.0).copy(restock = false))
        assertEquals(listOf(3L, 1L), Routine.needToBuy(ps).map { it.id })
    }

    @Test fun reminderFiresAtTheNextOccurrence() {
        val at = LocalDateTime.of(2026, 12, 5, 9, 30)
        assertEquals(at, Routine.nextAt(570, at.minusSeconds(1)))
        assertEquals(at.plusDays(1), Routine.nextAt(570, at))
    }

    @Test fun pendingAndProgressIgnoreOptionalAndSkipped() {
        val list = listOf(daily(1), daily(2), daily(3).copy(optional = true), daily(4), daily(5).copy(status = ST_PAUSED))
        val logs = listOf(log(t, id = 1), log(t, LOG_SKIP, id = 2), log(t, id = 3))
        assertEquals(listOf(4L), Routine.pending(list, logs, SLOT_MORNING, today).map { it.id })
        assertEquals(1 to 2, Routine.progress(list, logs, today))
        assertEquals(1 to 2, Routine.progress(list, logs + log(t - 1, id = 4), today))
    }

    @Test fun progressCanCountOneSlot() {
        val list = listOf(daily(1), daily(2).copy(nightDays = 127))
        val logs = listOf(log(t, id = 2))
        assertEquals(1 to 2, Routine.progress(list, logs, today, SLOT_MORNING))
        assertEquals(0 to 1, Routine.progress(list, logs, today, SLOT_NIGHT))
        assertEquals(1 to 3, Routine.progress(list, logs, today))
    }

    @Test fun calendarMarksNeverCallAnUnfinishedDayMissed() {
        assertEquals(DayMark.COMPLETE, Routine.dayMark(2, 2, over = true))
        assertEquals(DayMark.PARTIAL, Routine.dayMark(2, 1, over = true))
        assertEquals(DayMark.MISSED, Routine.dayMark(2, 0, over = true))
        assertEquals(DayMark.NONE, Routine.dayMark(2, 0, over = false))
        assertEquals(DayMark.NONE, Routine.dayMark(0, 0, over = true))
    }

    @Test fun aRecentUndeliveredReminderIsNotPushedToTomorrow() {
        val now = 100_000_000L
        val next = now + 80_000_000L
        assertEquals(now - 60_000, Routine.armAt(next, now - 60_000, now))
        assertEquals(next, Routine.armAt(next, 0, now))
        assertEquals(next, Routine.armAt(next, now - 3 * 3_600_000, now))
        assertEquals(next, Routine.armAt(next, now + 60_000, now))
    }

    @Test fun pausingALowProductDoesNotWarnAgain() {
        val low = daily(usesLeft = 5.0)
        assertTrue(Routine.staysWarned(low, wasWarned = false))
        val paused = low.copy(status = ST_PAUSED)
        assertFalse(Routine.staysWarned(paused, wasWarned = false))
        assertTrue(Routine.staysWarned(paused, wasWarned = true))
        assertFalse(Routine.staysWarned(low.copy(spares = 1), wasWarned = true))
    }

    @Test fun onlyAnUnusedProductIsUntouched() {
        val fresh = daily(usesLeft = null)
        assertTrue(Routine.isUntouched(fresh, hasLogs = false, hasPurchases = false))
        assertFalse(Routine.isUntouched(daily(), hasLogs = false, hasPurchases = false))
        assertFalse(Routine.isUntouched(fresh.copy(spares = 1), hasLogs = false, hasPurchases = false))
        assertFalse(Routine.isUntouched(fresh, hasLogs = true, hasPurchases = false))
        assertFalse(Routine.isUntouched(fresh, hasLogs = false, hasPurchases = true))
    }

    private fun next(products: List<ProductEntity>, logs: List<LogEntity>, hour: Int, minute: Int = 0, day: LocalDate = today) =
        Routine.nextUp(products, logs, day.atTime(hour, minute))?.let { it.first.id to it.second }

    private val oneOfEach = listOf(
        daily(1).copy(morningDays = 0, nightDays = 127),
        daily(2).copy(morningDays = 0, showerDays = 127),
        daily(3)
    )

    @Test fun nextUpFollowsTheDayAndPutsTheNightFirstInTheEvening() {
        assertEquals(3L to SLOT_MORNING, next(oneOfEach, emptyList(), 4))
        assertEquals(3L to SLOT_MORNING, next(oneOfEach, emptyList(), 17, 59))
        assertEquals(2L to SLOT_SHOWER, next(oneOfEach, listOf(log(t, id = 3)), 12))
        assertEquals(1L to SLOT_NIGHT, next(oneOfEach, emptyList(), 18))
        assertEquals(1L to SLOT_NIGHT, next(oneOfEach, emptyList(), 3, 59, today.plusDays(1)))
        // Night done: the evening goes back through the shower, then the morning.
        assertEquals(2L to SLOT_SHOWER, next(oneOfEach, listOf(LogEntity(1, t, SLOT_NIGHT, LOG_DONE)), 20))
    }

    @Test fun nextUpUsesTheRoutineDayAfterMidnight() {
        val saturday = listOf(daily().copy(morningDays = 0, nightDays = 1 shl 5))
        assertEquals(1L to SLOT_NIGHT, next(saturday, emptyList(), 0, 30, today.plusDays(1)))
        assertNull(next(saturday, listOf(LogEntity(1, t, SLOT_NIGHT, LOG_DONE)), 0, 30, today.plusDays(1)))
        assertNull(next(saturday, emptyList(), 4, 0, today.plusDays(1)))
    }

    @Test fun nextUpPassesOverTickedSkippedAndOptional() {
        val ps = listOf(daily(1), daily(2), daily(3).copy(optional = true), daily(4))
        val logs = listOf(log(t), log(t, LOG_SKIP, id = 2))
        assertEquals(4L to SLOT_MORNING, next(ps, logs, 9))
        assertNull(next(ps, logs + log(t, id = 4), 9))
        assertNull(next(emptyList(), emptyList(), 9))
    }
}
