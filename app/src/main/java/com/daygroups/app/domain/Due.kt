package com.daygroups.app.domain

import com.daygroups.app.data.AccountEntity
import com.daygroups.app.data.EntryEntity
import com.daygroups.app.data.MoneyReminderEntity
import com.daygroups.app.data.TX_ADD
import com.daygroups.app.data.TX_PAY
import com.daygroups.app.data.TX_SALARY
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth

/** Pure rules of the salary and bill reminders. A month is numbered year * 12 + month - 1. */
object Due {
    const val HOUR = 10
    /** Older unanswered months than this are dropped, so a wild stored number cannot flood the list. */
    private const val LOOK_BACK = 12

    fun index(m: YearMonth): Int = m.year * 12 + m.monthValue - 1

    fun month(i: Int): YearMonth = YearMonth.of(Math.floorDiv(i, 12), Math.floorMod(i, 12) + 1)

    /** A day the month lacks means its last day. */
    fun date(i: Int, dayOfMonth: Int): LocalDate = month(i).let { it.atDay(minOf(dayOfMonth, it.lengthOfMonth())) }

    /** [MoneyReminderEntity.doneMonth] of a new reminder: it is not due for a day that has already passed. */
    fun startDone(dayOfMonth: Int, today: LocalDate): Int {
        val now = index(YearMonth.from(today))
        return if (today.isAfter(date(now, dayOfMonth))) now else now - 1
    }

    /** Months due by [today] and not yet answered, oldest first. */
    fun pending(r: MoneyReminderEntity, today: LocalDate): List<Int> {
        val now = index(YearMonth.from(today))
        return (maxOf(r.doneMonth, now - LOOK_BACK) + 1..now).filter { !date(it, r.dayOfMonth).isAfter(today) }
    }

    /** The day this month [r] is still going to come due, or null if it has, is answered, or is already waiting. */
    fun laterThisMonth(r: MoneyReminderEntity, today: LocalDate): LocalDate? {
        val now = index(YearMonth.from(today))
        return date(now, r.dayOfMonth).takeIf { r.doneMonth < now && it.isAfter(today) }
    }

    /** What the bills waiting for an answer and those still due this month add up to. */
    fun billsAhead(reminders: List<MoneyReminderEntity>, today: LocalDate): Long = reminders.filter { it.type == TX_PAY }.sumOf { r ->
        (pending(r, today).size + if (laterThisMonth(r, today) != null) 1 else 0) * r.amount.toLong()
    }

    /** The newest month to send a notice for, or null if its 10:00 has not come or it was [told] already. */
    fun toNotify(r: MoneyReminderEntity, now: LocalDateTime, told: Int): Int? =
        pending(r, now.toLocalDate()).lastOrNull { !date(it, r.dayOfMonth).atTime(HOUR, 0).isAfter(now) }?.takeIf { it > told }

    /** Months are answered oldest first, so a second tap on the same one does nothing. */
    fun canAnswer(r: MoneyReminderEntity, month: Int, today: LocalDate): Boolean = pending(r, today).firstOrNull() == month

    /** The one key an occurrence of [reminder] for [month] can ever be posted under. Stable across restarts and restores. */
    fun key(reminder: Long, month: Int): String = "r$reminder:$month"

    /** Months an auto-posting reminder must post now: due, unanswered, and past 10:00 of their day. Oldest first. */
    fun autoDue(r: MoneyReminderEntity, now: LocalDateTime): List<Int> =
        if (!r.autoPost) emptyList()
        else pending(r, now.toLocalDate()).filter { !date(it, r.dayOfMonth).atTime(HOUR, 0).isAfter(now) }

    fun entry(r: MoneyReminderEntity, month: Int, amount: Int, today: LocalDate): EntryEntity = EntryEntity(
        day = (if (month == index(YearMonth.from(today))) today else date(month, r.dayOfMonth)).toEpochDay(),
        account = r.account, type = r.type, amount = amount,
        category = if (r.type == TX_PAY) r.category else if (r.type == TX_ADD) "Other" else "", note = r.name, sourceKey = key(r.id, month)
    )

    fun valid(r: MoneyReminderEntity, accounts: List<AccountEntity> = Budget.DEFAULT_ACCOUNTS): Boolean {
        val acc = accounts.firstOrNull { it.id == r.account } ?: return false
        return r.name.isNotBlank() && r.amount in 1..Budget.MAX_AMOUNT &&
            (r.type == TX_PAY || r.type == TX_SALARY || r.type == TX_ADD) &&
            r.type in Budget.types(acc) && r.dayOfMonth in 1..31
    }
}
