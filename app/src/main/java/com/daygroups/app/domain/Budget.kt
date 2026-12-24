package com.daygroups.app.domain

import com.daygroups.app.data.*
import java.time.LocalDate
import java.time.YearMonth

data class Money(val balance: Long, val invested: Long)

/** [spent] in a month, what the month before had by the same day, and that month's total. */
data class Comparison(val spent: Long, val sameDays: Long, val lastTotal: Long)

data class Alert(val name: String, val level: Int, val spent: Long, val limit: Int)

/** A correction [old] and what it must become so the balance stays as counted. */
data class Recount(val old: EntryEntity, val new: EntryEntity)

data class QuickExpense(val amount: Int, val category: String, val note: String, val account: Int)

/** Pure money rules of the Budget tab. */
object Budget {
    val ACCOUNTS = listOf("Main", "Bank", "Cash")
    val DEFAULT_ACCOUNTS = listOf(
        AccountEntity(ACC_HALAN, "Main", tracksInvest = true, sortOrder = 0),
        AccountEntity(ACC_BANK, "Bank", tracksInvest = true, sortOrder = 1),
        AccountEntity(ACC_CASH, "Cash", tracksInvest = false, sortOrder = 2)
    )
    val TYPE_NAMES = listOf("Pay", "Invest", "Salary", "Transfer", "Correct balance", "Withdraw", "Add")
    val INCOME_TAGS = listOf("Salary", "Freelance", "Gift", "Refund", "Other")
    const val HEALTH = "Health"
    val DEFAULT_CATEGORIES = listOf("Food", "Transport", "Bills", HEALTH, "Shopping", "Other")
    /** Name of the category row that holds the limit on total spending. */
    const val TOTAL = ""
    const val MAX_AMOUNT = 999_999_999

    fun accountName(id: Int, accounts: List<AccountEntity>): String =
        accounts.firstOrNull { it.id == id }?.name ?: ACCOUNTS.getOrNull(id) ?: "Account #$id"

    fun types(account: AccountEntity): List<Int> = buildList {
        add(TX_PAY)
        add(TX_ADD)
        add(TX_SALARY)
        add(TX_TRANSFER)
        add(TX_CORRECT)
        if (account.tracksInvest) {
            add(TX_INVEST)
            add(TX_WITHDRAW)
        }
    }

    fun types(account: Int): List<Int> =
        DEFAULT_ACCOUNTS.firstOrNull { it.id == account }?.let { types(it) } ?: emptyList()

    fun valid(e: EntryEntity, accountList: List<AccountEntity> = DEFAULT_ACCOUNTS): Boolean {
        val acc = accountList.firstOrNull { it.id == e.account } ?: return false
        return e.type in types(acc) &&
            (if (e.type == TX_CORRECT) e.amount in -MAX_AMOUNT..MAX_AMOUNT else e.amount in 1..MAX_AMOUNT) &&
            (if (e.type == TX_TRANSFER) e.toAccount != e.account && accountList.any { it.id == e.toAccount } else e.toAccount == -1)
    }

    /** Every account's money, applying the log in date order so a withdrawal only lowers what was invested by then. */
    fun accountMap(entries: List<EntryEntity>, accountList: List<AccountEntity>): Map<Int, Money> {
        val balance = mutableMapOf<Int, Long>()
        val invested = mutableMapOf<Int, Long>()
        for (acc in accountList) {
            balance[acc.id] = 0L
            invested[acc.id] = 0L
        }
        for (e in entries.sortedWith(compareBy({ it.day }, { it.id }))) {
            val a = e.account
            val n = e.amount.toLong()
            when (e.type) {
                TX_PAY -> balance[a] = (balance[a] ?: 0L) - n
                TX_INVEST -> {
                    balance[a] = (balance[a] ?: 0L) - n
                    invested[a] = (invested[a] ?: 0L) + n
                }
                TX_ADD, TX_SALARY, TX_CORRECT -> balance[a] = (balance[a] ?: 0L) + n
                TX_TRANSFER -> {
                    balance[a] = (balance[a] ?: 0L) - n
                    balance[e.toAccount] = (balance[e.toAccount] ?: 0L) + n
                }
                TX_WITHDRAW -> {
                    balance[a] = (balance[a] ?: 0L) + n
                    invested[a] = maxOf((invested[a] ?: 0L) - n, 0L)
                }
            }
        }
        return accountList.associate { it.id to Money(balance[it.id] ?: 0L, invested[it.id] ?: 0L) }
    }

    /** Legacy fixed-index view for the three default accounts. */
    fun accounts(entries: List<EntryEntity>): List<Money> {
        val map = accountMap(entries, DEFAULT_ACCOUNTS)
        return (ACC_HALAN..ACC_CASH).map { map[it] ?: Money(0L, 0L) }
    }

    /** The difference to record so [account] shows [target]; [excluding] is the entry being edited (0 for a new one). */
    fun correction(
        entries: List<EntryEntity>,
        account: Int,
        target: Long,
        excluding: Long,
        accountList: List<AccountEntity> = DEFAULT_ACCOUNTS
    ): Int {
        val now = accountMap(entries.filter { excluding == 0L || it.id != excluding }, accountList)[account]?.balance ?: 0L
        return (target - now).coerceIn(-MAX_AMOUNT.toLong(), MAX_AMOUNT.toLong()).toInt()
    }

    /** What [e] does to each account's balance. */
    private fun effects(e: EntryEntity): List<Pair<Int, Long>> {
        val n = e.amount.toLong()
        return when (e.type) {
            TX_PAY, TX_INVEST -> listOf(e.account to -n)
            TX_TRANSFER -> listOf(e.account to -n, e.toAccount to n)
            else -> listOf(e.account to n)
        }
    }

    /**
     * The corrections to adjust so that taking [removed] out of [entries] and putting [added] in leaves every counted
     * balance as it was. A change only reaches the first correction after it. An entry not stored yet (id 0) counts as
     * before a correction only when it is dated earlier.
     */
    fun keepCounted(entries: List<EntryEntity>, removed: List<EntryEntity>, added: List<EntryEntity>): List<Recount> {
        val gone = removed.map { it.id }.toSet()
        val corrections = entries.filter { it.type == TX_CORRECT && it.id !in gone }.sortedWith(compareBy({ it.day }, { it.id }))
        val shift = mutableMapOf<EntryEntity, Long>()
        fun apply(e: EntryEntity, sign: Int) {
            for ((account, delta) in effects(e)) {
                val c = corrections.firstOrNull {
                    it.account == account && (it.day > e.day || (it.day == e.day && e.id != 0L && it.id > e.id))
                } ?: continue
                shift[c] = (shift[c] ?: 0L) + sign * delta
            }
        }
        removed.forEach { apply(it, 1) }
        added.forEach { apply(it, -1) }
        return shift.filterValues { it != 0L }.map { (c, d) ->
            Recount(c, c.copy(amount = (c.amount + d).coerceIn(-MAX_AMOUNT.toLong(), MAX_AMOUNT.toLong()).toInt()))
        }
    }

    /** True if another account already goes by [name]; CSV import could not tell them apart. */
    fun nameTaken(name: String, accounts: List<AccountEntity>, except: Int? = null): Boolean =
        accounts.any { it.id != except && it.name.trim().equals(name.trim(), ignoreCase = true) }

    /** Evaluates an integer addition expression like "145+60"; returns null if blank, malformed, or > [MAX_AMOUNT]. */
    fun evalExpression(expr: String): Long? {
        if (expr.isBlank()) return null
        var sum = 0L
        for (part in expr.split('+')) {
            if (part.isEmpty() || !part.all { it in '0'..'9' }) return null
            val v = part.toLongOrNull() ?: return null
            if (v > MAX_AMOUNT || sum + v > MAX_AMOUNT) return null
            sum += v
        }
        return sum
    }

    /** Sums any valid non-empty '+' segments for live preview (so "145+" previews 145). */
    fun previewExpression(expr: String): Long {
        var sum = 0L
        for (part in expr.split('+')) {
            if (part.isNotEmpty() && part.all { it in '0'..'9' }) {
                val v = part.toLongOrNull() ?: continue
                sum = (sum + v).coerceAtMost(MAX_AMOUNT.toLong() * 10)
            }
        }
        return sum
    }

    fun frequentExpenses(entries: List<EntryEntity>, limit: Int = 3): List<QuickExpense> =
        entries.filter { it.type == TX_PAY && it.amount > 0 }
            .groupBy { Triple(it.amount, it.category, it.note.trim()) }
            .values
            .sortedWith(compareBy({ -it.size }, { -it.maxOf { e -> e.id } }))
            .take(limit)
            .map { group ->
                val latest = group.maxBy { it.id }
                QuickExpense(latest.amount, latest.category, latest.note.trim(), latest.account)
            }

    fun dailyBudgetLeft(spent: Long, limit: Int, today: LocalDate): Long? {
        if (limit <= 0) return null
        val daysLeft = (today.lengthOfMonth() - today.dayOfMonth + 1).coerceAtLeast(1)
        return (limit - spent).coerceAtLeast(0L) / daysLeft
    }

    private fun of(entries: List<EntryEntity>, type: Int, month: YearMonth) =
        entries.filter { it.type == type && YearMonth.from(LocalDate.ofEpochDay(it.day)) == month }

    fun spentOn(entries: List<EntryEntity>, day: LocalDate): Long =
        entries.filter { it.type == TX_PAY && it.day == day.toEpochDay() }.sumOf { it.amount.toLong() }

    /** Entries grouped by day, newest day first, with that day's spent total. */
    fun byDay(entries: List<EntryEntity>): List<Triple<Long, Long, List<EntryEntity>>> =
        entries.groupBy { it.day }.toSortedMap(reverseOrder()).map { (day, list) ->
            Triple(day, list.filter { it.type == TX_PAY }.sumOf { it.amount.toLong() }, list)
        }

    fun spent(entries: List<EntryEntity>, month: YearMonth): Long = of(entries, TX_PAY, month).sumOf { it.amount.toLong() }

    fun salary(entries: List<EntryEntity>, month: YearMonth): Long = of(entries, TX_SALARY, month).sumOf { it.amount.toLong() }

    fun byCategory(entries: List<EntryEntity>, month: YearMonth): Map<String, Long> =
        of(entries, TX_PAY, month).groupBy { it.category }.mapValues { (_, list) -> list.sumOf { it.amount.toLong() } }

    /** 0 fine, 1 from 80% of the limit, 2 from 100%. */
    fun level(spent: Long, limit: Int): Int = when {
        limit <= 0 -> 0
        spent >= limit -> 2
        spent * 100 >= limit * 80L -> 1
        else -> 0
    }

    /** Limits now below the step already [notified], with the step they are at, so it can be announced again. */
    fun lowered(categories: List<CategoryEntity>, entries: List<EntryEntity>, month: YearMonth, notified: (String) -> Int): List<Pair<String, Int>> {
        val by = byCategory(entries, month)
        val total = spent(entries, month)
        return categories.mapNotNull { c ->
            val level = level(if (c.name == TOTAL) total else by[c.name] ?: 0L, c.monthLimit)
            if (level < notified(c.name)) c.name to level else null
        }
    }

    /** The running month is compared up to [today]'s day of month; a finished one as a whole. */
    fun compare(entries: List<EntryEntity>, month: YearMonth, today: LocalDate): Comparison {
        val before = month.minusMonths(1)
        val last = of(entries, TX_PAY, before)
        val through = if (month == YearMonth.from(today)) today.dayOfMonth else before.lengthOfMonth()
        return Comparison(
            spent(entries, month),
            last.filter { LocalDate.ofEpochDay(it.day).dayOfMonth <= through }.sumOf { it.amount.toLong() },
            last.sumOf { it.amount.toLong() }
        )
    }

    /** The expense entered most recently, whatever date it carries. */
    fun lastExpense(entries: List<EntryEntity>): EntryEntity? = entries.filter { it.type == TX_PAY }.maxByOrNull { it.id }

    /** Where a new entry starts: the account last paid from, else the cash, else the first one in use. */
    fun defaultAccount(entries: List<EntryEntity>, accounts: List<AccountEntity>): Int {
        val active = accounts.filter { !it.archived }
        val last = lastExpense(entries)?.account
        return (active.firstOrNull { it.id == last } ?: active.firstOrNull { it.id == ACC_CASH } ?: active.firstOrNull())?.id ?: ACC_CASH
    }

    /** The accounts worth listing: an archived one only while there is money on it. */
    fun shown(accounts: List<AccountEntity>, money: Map<Int, Money>): List<AccountEntity> = accounts.filter { a ->
        !a.archived || money[a.id].let { it != null && (it.balance != 0L || it.invested != 0L) }
    }

    /** [names] with the most recently used first; unused ones keep their order. */
    fun categoryOrder(names: List<String>, entries: List<EntryEntity>): List<String> {
        val lastUse = entries.filter { it.type == TX_PAY }.groupBy { it.category }.mapValues { (_, l) -> l.maxOf { it.id } }
        return names.sortedByDescending { lastUse[it] ?: 0L }
    }

    /** Limits that reached a higher step this month than the one [notified] for them. */
    fun alerts(categories: List<CategoryEntity>, entries: List<EntryEntity>, month: YearMonth, notified: (String) -> Int): List<Alert> {
        val by = byCategory(entries, month)
        val total = spent(entries, month)
        return categories.mapNotNull { c ->
            val s = if (c.name == TOTAL) total else by[c.name] ?: 0L
            val level = level(s, c.monthLimit)
            if (level > notified(c.name)) Alert(c.name, level, s, c.monthLimit) else null
        }
    }
}
