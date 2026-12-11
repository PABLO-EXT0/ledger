package com.daygroups.app

import com.daygroups.app.data.*
import com.daygroups.app.domain.Due
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth

class RecurringTest {
    private fun t(s: String) = LocalDateTime.parse(s)
    private fun m(s: String) = Due.index(YearMonth.parse(s))
    private fun r(auto: Boolean, done: Int, day: Int = 5, id: Long = 7) =
        MoneyReminderEntity(id, "Rent", 500, ACC_HALAN, TX_PAY, "Bills", day, done, auto)

    @Test
    fun keyIsDeterministicPerReminderAndMonth() {
        assertEquals(Due.key(7, m("2026-12")), Due.key(7, m("2026-12")))
        assertNotEquals(Due.key(7, m("2026-12")), Due.key(7, m("2027-01")))
        assertNotEquals(Due.key(7, m("2026-12")), Due.key(8, m("2026-12")))
    }

    @Test
    fun entryCarriesTheKeyOfItsMonth() {
        val e = Due.entry(r(true, 0), m("2026-11"), 450, LocalDate.parse("2026-12-06"))
        assertEquals(Due.key(7, m("2026-11")), e.sourceKey)
    }

    @Test
    fun autoDueWaitsForTenOclockAndForTheSwitch() {
        val rem = r(true, m("2026-11"))
        assertEquals(emptyList<Int>(), Due.autoDue(rem, t("2026-12-05T09:59")))
        assertEquals(listOf(m("2026-12")), Due.autoDue(rem, t("2026-12-05T10:00")))
        assertEquals(emptyList<Int>(), Due.autoDue(rem.copy(autoPost = false), t("2026-12-05T12:00")))
    }

    @Test
    fun autoDueIsEmptyOnceTheMonthIsAnswered() {
        // After posting, doneMonth moves on, so a restart (second run) has nothing left to post.
        val posted = r(true, m("2026-11"))
        val first = Due.autoDue(posted, t("2026-12-05T10:00"))
        assertEquals(1, first.size)
        val after = posted.copy(doneMonth = first.last())
        assertEquals(emptyList<Int>(), Due.autoDue(after, t("2026-12-05T10:05")))
        assertEquals(emptyList<Int>(), Due.autoDue(after, t("2026-12-20T10:00")))
    }

    @Test
    fun missedMonthsArePostedOldestFirstAfterADeadPhone() {
        val rem = r(true, m("2026-09"))
        assertEquals(listOf(m("2026-10"), m("2026-11"), m("2026-12")), Due.autoDue(rem, t("2026-12-05T10:00")))
    }

    @Test
    fun dayAfterMonthEndPostsOnLastDay() {
        val rem = r(true, m("2027-01"), day = 31)
        assertEquals(emptyList<Int>(), Due.autoDue(rem, t("2027-02-27T23:00")))
        assertEquals(listOf(m("2027-02")), Due.autoDue(rem, t("2027-02-28T10:00")))
    }

    @Test
    fun oldDefaultsMeanNoAutoPostAndNoKey() {
        // What a row migrated from v10 looks like: new columns take their defaults.
        val old = MoneyReminderEntity(1, "Rent", 500, ACC_HALAN, TX_PAY, "Bills", 5, 0)
        assertEquals(false, old.autoPost)
        assertNull(EntryEntity(day = 1, account = 0, type = TX_PAY, amount = 1).sourceKey)
        assertTrue(Due.autoDue(old, t("2026-12-05T10:00")).isEmpty())
    }
}
