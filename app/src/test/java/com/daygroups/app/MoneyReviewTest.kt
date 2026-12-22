package com.daygroups.app

import com.daygroups.app.data.*
import com.daygroups.app.domain.*
import com.daygroups.app.util.Search
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** One test per review finding that has pure logic behind it. */
class MoneyReviewTest {
    private val today = LocalDate.of(2026, 12, 22)
    private val t = today.toEpochDay()
    private val phone = listOf(
        AccountEntity(0, "Main", true, 0), AccountEntity(3, "Savings", false, 1), AccountEntity(4, "Old", false, 2, true)
    )
    private fun reminder(account: Int) =
        MoneyReminderEntity(name = "Rent", amount = 100, account = account, type = TX_PAY, dayOfMonth = 1, doneMonth = 0)

    @Test fun reminderBesideOwnBudgetMapsByNameOrIsSkipped() { // M2
        assertEquals(3, ReminderImport.beside(reminder(7), "savings", phone, today)!!.account)
        assertNull(ReminderImport.beside(reminder(3), "Wallet", phone, today)) // same id, other account
        assertNull(ReminderImport.beside(reminder(3), "Old", phone, today))
        assertEquals(0, ReminderImport.beside(reminder(0), null, phone, today)!!.account)
        assertNull(ReminderImport.beside(reminder(3), null, phone, today))
    }

    @Test fun reminderBesideOwnBudgetPostsNoBacklog() { // M3
        val r = ReminderImport.beside(reminder(0).copy(autoPost = true), "Main", phone, today)!!
        assertEquals(emptyList<Int>(), Due.autoDue(r, today.atTime(12, 0)))
    }

    @Test fun keysFollowTheNewReminderId() { // M7
        val ids = mapOf(1L to 9L)
        assertEquals("r9:24311", ReminderImport.rekey("r1:24311", ids))
        assertNull(ReminderImport.rekey("r2:24311", ids))
        assertNull(ReminderImport.rekey("r1:24311", null))
        assertEquals("other", ReminderImport.rekey("other", ids))
    }

    private fun e(id: Long, day: Long, type: Int, amount: Int, account: Int = 0, to: Int = -1) =
        EntryEntity(id = id, day = day, account = account, type = type, amount = amount, toAccount = to)

    @Test fun countedBalanceSurvivesEarlierChanges() { // L4
        val all = listOf(e(1, t - 10, TX_ADD, 500), e(2, t - 5, TX_CORRECT, -100), e(3, t - 1, TX_PAY, 20))
        val forgotten = e(0, t - 7, TX_PAY, 50)
        assertEquals(-50, Budget.keepCounted(all, emptyList(), listOf(forgotten)).single().new.amount)
        assertEquals(400, Budget.keepCounted(all, listOf(all[0]), emptyList()).single().new.amount)
        // Same day or later than the count: the balance is meant to move.
        assertTrue(Budget.keepCounted(all, emptyList(), listOf(forgotten.copy(day = t - 5))).isEmpty())
        assertTrue(Budget.keepCounted(all, listOf(all[2]), emptyList()).isEmpty())
        assertTrue(Budget.keepCounted(all, listOf(all[0]), listOf(all[0].copy(note = "x"))).isEmpty())
        // A transfer only disturbs the account that was counted.
        val move = e(0, t - 7, TX_TRANSFER, 30, account = 1, to = 0)
        assertEquals(-130, Budget.keepCounted(all, emptyList(), listOf(move)).single().new.amount)
    }

    private val daily = ProductEntity(id = 1, name = "p", morningDays = Schedule.ALL_DAYS, usesPerPack = 2.0, usesLeft = 2.0)

    @Test fun emptyPackStopsCountingUses() { // L5
        val s = Routine.settle(listOf(daily.copy(settledDay = t - 10)), emptyList(), today)
        assertEquals(2.0, s.products[0].used, 1e-9)
    }

    @Test fun takenBackButCountedTickIsNotConsumedAtSettle() { // L7
        val p = daily.copy(settledDay = t - 1)
        val s = Routine.settle(listOf(p), emptyList(), today, setOf(Routine.Tick(1, t - 1, 0)))
        assertEquals(2.0, s.products[0].usesLeft!!, 1e-9)
    }

    @Test fun categoryFilterIsSpendingOnly() { // L11
        assertTrue(Search.spendingIn(e(1, t, TX_PAY, 1).copy(category = "Other"), "Other"))
        assertTrue(!Search.spendingIn(e(2, t, TX_ADD, 1).copy(category = "Other"), "Other"))
        assertTrue(Search.spendingIn(e(2, t, TX_ADD, 1), null))
    }

    @Test fun limitStepIsLoweredWhenNoLongerReached() { // L13
        val cats = listOf(CategoryEntity("Food", 1000))
        val entries = listOf(e(1, t, TX_PAY, 100).copy(category = "Food"))
        assertEquals(listOf("Food" to 0), Budget.lowered(cats, entries, YearMonth.from(today)) { 2 })
        assertTrue(Budget.lowered(cats, entries, YearMonth.from(today)) { 0 }.isEmpty())
    }

    @Test fun accountNamesAreUnique() { // L14
        assertTrue(Budget.nameTaken(" main ", phone))
        assertTrue(!Budget.nameTaken("Main", phone, except = 0))
    }

    @Test fun presetUndoKeepsNewerOnes() { // L15
        assertEquals(
            listOf(Preset(60), Preset(90), Preset(120)),
            Timers.addPreset(listOf(Preset(60), Preset(120)), Preset(90))
        )
    }

    @Test fun backupFromTheFutureDoesNotStopBackups() { // L16
        val now = LocalDateTime.of(2026, 12, 22, 12, 0)
        assertTrue(Backups.due(now.plusDays(30), now))
    }

    @Test fun purchaseSumsDoNotOverflow() { // L17
        val buys = List(3) { PurchaseEntity(productId = 1, name = "a", qty = 999, unitPrice = 1_000_000, day = t) }
        assertEquals(2_997_000_000L, Routine.spentIn(buys, listOf(daily.copy(health = true)), YearMonth.from(today)))
    }

    @Test fun clockJumpKeepsTimeLeftAndMissedTimersAreFound() { // M5
        assertEquals(0L, Timers.clockShift(null, 5_000_000))
        assertEquals(0L, Timers.clockShift(1000, 2000))
        assertEquals(3_600_000L, Timers.clockShift(1000, 3_601_000))
        assertEquals(-3_600_000L, Timers.clockShift(3_601_000, 1000))
        val list = listOf(Timer(1, end = 1000), Timer(2, end = 0, left = 5))
        assertEquals(listOf(Timer(1, end = 1500), list[1]), Timers.shift(list, 500))
        assertEquals(listOf(list[0]), Timers.missed(list, 2000, emptySet()))
        assertTrue(Timers.missed(list, 2000, setOf(1L)).isEmpty())
        assertTrue(Timers.missed(list, 1000 + Timers.MISSED_WITHIN, emptySet()).isEmpty())
    }
}
