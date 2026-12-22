package com.daygroups.app

import com.daygroups.app.data.*
import com.daygroups.app.domain.Backups
import com.daygroups.app.domain.Due
import com.daygroups.app.domain.Schedule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth

class Stage3Test {
    private fun d(s: String) = LocalDate.parse(s)
    private fun t(s: String) = LocalDateTime.parse(s)
    private fun m(s: String) = Due.index(YearMonth.parse(s))
    private fun reminder(day: Int, done: Int) =
        MoneyReminderEntity(1, "Rent", 500, ACC_HALAN, TX_PAY, "Bills", day, done)

    @Test
    fun dueDateClampsToMonthEnd() {
        assertEquals(d("2027-02-28"), Due.date(m("2027-02"), 31))
        assertEquals(d("2028-02-29"), Due.date(m("2028-02"), 30))
        assertEquals(d("2027-04-30"), Due.date(m("2027-04"), 31))
        assertEquals(YearMonth.parse("2027-01"), Due.month(m("2027-01")))
        assertEquals(listOf(m("2027-02")), Due.pending(reminder(31, m("2027-01")), d("2027-02-28")))
    }

    @Test
    fun newReminderStartsAtItsNextDay() {
        val late = reminder(5, Due.startDone(5, d("2026-12-06")))
        assertEquals(emptyList<Int>(), Due.pending(late, d("2027-01-04")))
        assertEquals(listOf(m("2027-01")), Due.pending(late, d("2027-01-05")))
        val onTheDay = reminder(6, Due.startDone(6, d("2026-12-06")))
        assertEquals(listOf(m("2026-12")), Due.pending(onTheDay, d("2026-12-06")))
        val ahead = reminder(20, Due.startDone(20, d("2026-12-06")))
        assertEquals(emptyList<Int>(), Due.pending(ahead, d("2026-12-19")))
    }

    @Test
    fun onlyTheOldestDueMonthCanBeAnswered() {
        val r = reminder(1, m("2026-10"))
        val today = d("2026-12-05")
        assertEquals(listOf(m("2026-11"), m("2026-12")), Due.pending(r, today))
        assertFalse(Due.canAnswer(r, m("2026-12"), today))
        assertTrue(Due.canAnswer(r, m("2026-11"), today))
        assertFalse(Due.canAnswer(r.copy(doneMonth = m("2026-11")), m("2026-11"), today))
        val past = Due.entry(r, m("2026-11"), 450, today)
        assertEquals(d("2026-11-01").toEpochDay(), past.day)
        assertEquals(450, past.amount)
        assertEquals("Rent", past.note)
        assertEquals("Bills", past.category)
        assertEquals(today.toEpochDay(), Due.entry(r, m("2026-12"), 500, today).day)
    }

    @Test
    fun salaryAndAddSupportedAcrossAccounts() {
        assertTrue(Due.valid(reminder(1, 0).copy(type = TX_SALARY, account = ACC_BANK)))
        assertTrue(Due.valid(reminder(1, 0).copy(type = TX_SALARY, account = ACC_CASH)))
        assertTrue(Due.valid(reminder(1, 0).copy(type = TX_ADD, account = ACC_CASH)))
        assertFalse(Due.valid(reminder(1, 0).copy(type = TX_INVEST)))
        assertFalse(Due.valid(reminder(32, 0)))
        assertFalse(Due.valid(reminder(1, 0).copy(amount = 0)))
        assertEquals("", Due.entry(reminder(1, 0).copy(type = TX_SALARY, account = ACC_BANK), m("2026-12"), 9, d("2026-12-05")).category)
        assertEquals("Other", Due.entry(reminder(1, 0).copy(type = TX_ADD, account = ACC_CASH), m("2026-12"), 9, d("2026-12-05")).category)
    }

    @Test
    fun notifiesOnceAtTen() {
        val r = reminder(5, m("2026-11"))
        assertNull(Due.toNotify(r, t("2026-12-05T09:59"), 0))
        assertEquals(m("2026-12"), Due.toNotify(r, t("2026-12-05T10:00"), 0))
        assertNull(Due.toNotify(r, t("2026-12-07T10:00"), m("2026-12")))
    }

    /** The newest file is the one just written, all sizes equal, all written by this install. */
    private fun rotate(names: List<String>): List<String> {
        val current = names.filter(Backups::isOurs).maxByOrNull { it.substringAfter("-auto-") } ?: ""
        return Backups.toDelete(names.map { it to 100L }, current, d("2026-12-31"), names.toSet()).sortedBy { it.substringAfter("-auto-") }
    }

    @Test
    fun rotationKeepsSevenAndIgnoresOtherFiles() {
        val auto = (1..9).map { Backups.name(d("2026-12-0$it")) }
        val others = listOf("notes.json", "habit-tracker-auto-2026-12-01 (1).json", "habit-tracker-2026-11-01.json")
        assertEquals(auto.take(2), rotate((auto + others).shuffled()))
        assertEquals(emptyList<String>(), rotate(auto.take(7) + others))
    }

    @Test
    fun newBackupsUseLedgerPrefix() {
        assertEquals("ledger-auto-2026-12-05.json", Backups.name(d("2026-12-05")))
        assertTrue(Backups.isOurs(Backups.name(d("2026-12-05"))))
    }

    @Test
    fun oldHabitTrackerBackupsStillRecognized() {
        assertTrue(Backups.isOurs("habit-tracker-auto-2026-11-30.json"))
        assertTrue(Backups.isOurs("ledger-auto-2026-11-30.json"))
        assertFalse(Backups.isOurs("habit-tracker-2026-11-30.json"))
    }

    @Test
    fun unrelatedFilesAreIgnored() {
        val others = listOf("notes.json", "habit-tracker-auto-2026-12-01 (1).json", "habit-tracker-2026-11-01.json",
            "ledger-auto-2026-12-01.json.bak", "my-ledger-auto-2026-12-01.json", "ledger-auto-latest.json")
        others.forEach { assertFalse(it, Backups.isOurs(it)) }
        assertEquals(emptyList<String>(), rotate(others))
    }

    @Test
    fun rotationCountsOldAndNewNamesTogetherByDate() {
        val old = (21..24).map { "habit-tracker-auto-2026-11-$it.json" }
        val new = (1..5).map { Backups.name(d("2026-12-0$it")) }
        assertEquals(old.take(2), rotate((new + old).shuffled()))
        assertEquals(emptyList<String>(), rotate(old.take(2) + new))
        // An old-prefix file dated after the new ones must still be ordered by date, not by prefix.
        val newer = listOf("habit-tracker-auto-2026-12-09.json") + (1..8).map { Backups.name(d("2026-12-0$it")) }
        assertEquals(listOf(Backups.name(d("2026-12-01")), Backups.name(d("2026-12-02"))), rotate(newer.shuffled()))
    }

    @Test
    fun backupDueAfterTheDailyTime() {
        assertTrue(Backups.due(null, t("2026-12-05T08:00")))
        assertFalse(Backups.due(t("2026-12-04T21:00"), t("2026-12-05T20:59")))
        assertTrue(Backups.due(t("2026-12-04T21:00"), t("2026-12-05T21:00")))
        assertTrue(Backups.due(t("2026-12-04T10:00"), t("2026-12-05T08:00")))
    }

    @Test
    fun warnsOnTheThirdDay() {
        assertFalse(Backups.warn(null, d("2026-12-09")))
        assertFalse(Backups.warn(d("2026-12-01"), d("2026-12-03")))
        assertTrue(Backups.warn(d("2026-12-01"), d("2026-12-04")))
    }

    @Test
    fun duplicatesMatchTimeAndName() {
        val a = AlarmEntity(id = 1, groupId = 1, hour = 7, minute = 30, label = " Lunch")
        val twin = a.copy(id = 2, label = "lunch ")
        assertTrue(Schedule.sameAlarm(a, twin))
        assertFalse(Schedule.sameAlarm(a, a))
        assertFalse(Schedule.sameAlarm(a, twin.copy(groupId = 2)))
        assertFalse(Schedule.sameAlarm(a, twin.copy(nextDay = true)))
        assertFalse(Schedule.sameAlarm(a, twin.copy(minute = 31)))
        assertFalse(Schedule.sameAlarm(a, twin.copy(label = "")))
        assertEquals(setOf(1L, 2L, 4L, 5L), Schedule.duplicateIds(listOf(a, twin, a.copy(id = 3, hour = 8),
            a.copy(id = 4, label = ""), a.copy(id = 5, label = "  "))))
    }
}
