package com.daygroups.app.ui.jelly

import com.daygroups.app.data.AccountEntity
import com.daygroups.app.data.AlarmEntity
import com.daygroups.app.data.CategoryEntity
import com.daygroups.app.data.DayAlarmEntity
import com.daygroups.app.data.DayRecordEntity
import com.daygroups.app.data.EntryEntity
import com.daygroups.app.data.GroupEntity
import com.daygroups.app.data.LOG_SKIP
import com.daygroups.app.data.LogEntity
import com.daygroups.app.data.MoneyReminderEntity
import com.daygroups.app.data.ProductEntity
import com.daygroups.app.data.REC_CUSTOM
import com.daygroups.app.data.REC_GROUP
import com.daygroups.app.data.ST_RETIRED
import com.daygroups.app.data.TX_ADD
import com.daygroups.app.data.TX_CORRECT
import com.daygroups.app.data.TX_INVEST
import com.daygroups.app.data.TX_PAY
import com.daygroups.app.data.TX_SALARY
import com.daygroups.app.data.TX_TRANSFER
import com.daygroups.app.data.TX_WITHDRAW
import com.daygroups.app.domain.Budget
import com.daygroups.app.domain.DayAlarms
import com.daygroups.app.domain.DayMark
import com.daygroups.app.domain.Due
import com.daygroups.app.domain.Money
import com.daygroups.app.domain.Preset
import com.daygroups.app.domain.Routine
import com.daygroups.app.domain.Schedule
import com.daygroups.app.domain.Timer
import com.daygroups.app.domain.Timers
import com.daygroups.app.domain.Upcoming
import com.daygroups.app.util.Fmt
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import org.json.JSONArray
import org.json.JSONObject

/** Space the system bars, the cutout and the keyboard take, in CSS pixels. */
data class Insets(val top: Float = 0f, val right: Float = 0f, val bottom: Float = 0f, val left: Float = 0f)

/** Something that keeps alarms from ringing, and the route that puts it right. */
data class Problem(val id: String, val text: String, val action: String)

data class AlarmPart(val groups: List<GroupEntity>, val alarms: List<AlarmEntity>, val dayAlarms: List<DayAlarmEntity>)

/** [days] and [logs] as the routine screen reads them: stored, with today's ticks not applied to the stock yet. */
data class RoutinePart(val products: List<ProductEntity>, val logs: List<LogEntity>, val days: List<DayRecordEntity>)

data class MoneyPart(
    val entries: List<EntryEntity>, val categories: List<CategoryEntity>, val reminders: List<MoneyReminderEntity>, val accounts: List<AccountEntity>
)

/** Everything a snapshot is made from. */
class JellyData(
    val at: Long,
    val alarms: AlarmPart,
    val routine: RoutinePart,
    val money: MoneyPart,
    val is24: Boolean = false,
    val currency: String = "EGP",
    val hidden: Boolean = false,
    val canUndo: String = "",
    val insets: Insets = Insets(),
    val fontScale: Float = 1f,
    val exclusiveDays: Int = 0,
    /** The group that rings alone, and on which day: today, or yesterday for its rings after midnight. */
    val override: Pair<LocalDate, Long>? = null,
    val snoozes: List<Pair<Long, Long>> = emptyList(),
    /** Minutes after midnight of each slot's reminder. */
    val slotTimes: List<Int> = listOf(570, 930, 1380),
    val timers: List<Timer> = emptyList(),
    val presets: List<Preset> = emptyList(),
    val problems: List<Problem> = emptyList()
) {
    val zone: ZoneId = ZoneId.systemDefault()
    val now: LocalDateTime = LocalDateTime.ofInstant(Instant.ofEpochMilli(at), zone)
    val today: LocalDate = now.toLocalDate()
    val routineDay: LocalDate = Routine.routineDay(now)
}

private fun obj(vararg pairs: Pair<String, Any?>) = JSONObject().also { o -> pairs.forEach { (k, v) -> o.put(k, v ?: JSONObject.NULL) } }

private fun <T> array(list: Iterable<T>, item: (T) -> Any?) = JSONArray().also { a -> list.forEach { a.put(item(it) ?: JSONObject.NULL) } }

/**
 * What the web screens draw, with the names and meanings of the selectors in design/alive/core.js. Nothing in it changes
 * just because time passes within a minute, so two snapshots that differ mean that something happened.
 */
object JellySnapshot {
    val SLOTS = listOf("m", "s", "n")
    private const val MINUS = "\u2212"
    /** Rings of snoozed and of one-day alarms are told apart by the first letter of their key. */
    const val SNOOZED = 'z'
    const val ONE_DAY = 'd'
    private const val LOG_DAYS = 31L

    private fun format(pattern: String, day: LocalDate) = day.format(DateTimeFormatter.ofPattern(pattern, Locale.ENGLISH))

    /** A time of day. Always with the digits 0 to 9: they are drawn, not written. */
    fun time(minute: Int, is24: Boolean): JSONObject {
        val h = minute / 60
        val m = "%02d".format(Locale.ROOT, minute % 60)
        val figure = if (is24) "%02d".format(Locale.ROOT, h) + ":$m" else "${if (h % 12 == 0) 12 else h % 12}:$m"
        val half = if (is24) "" else if (h < 12) "AM" else "PM"
        return obj("h" to figure, "ap" to half, "text" to "$figure $half".trim())
    }

    fun timeText(minute: Int, is24: Boolean): String = time(minute, is24).getString("text")

    fun dayName(day: LocalDate, today: LocalDate): String = when (day.toEpochDay() - today.toEpochDay()) {
        0L -> "Today"
        1L -> "Tomorrow"
        -1L -> "Yesterday"
        in 2L..6L -> Fmt.DAY_FULL[day.dayOfWeek.value - 1]
        else -> format(if (day.year == today.year) "EEE d MMM" else "EEE d MMM yyyy", day)
    }

    private fun inDays(day: LocalDate, today: LocalDate): String = when (val n = day.toEpochDay() - today.toEpochDay()) {
        0L -> "due today"
        1L -> "tomorrow"
        in 2L..Long.MAX_VALUE -> "in $n days"
        -1L -> "due yesterday"
        else -> "due ${format("d MMM", day)}"
    }

    fun millis(t: LocalDateTime, zone: ZoneId): Long = t.atZone(zone).toInstant().toEpochMilli()

    /** The snapshot without the moment it was taken, so that two can be compared. */
    fun build(d: JellyData, money: JSONObject = money(d)): JSONObject = obj(
        "is24" to d.is24, "currency" to d.currency, "hidden" to d.hidden, "canUndo" to d.canUndo,
        "insets" to obj("t" to px(d.insets.top), "r" to px(d.insets.right), "b" to px(d.insets.bottom), "l" to px(d.insets.left)),
        "fontScale" to px(d.fontScale),
        "alarms" to alarms(d), "routine" to routine(d), "money" to money, "timers" to timers(d),
        "problems" to array(d.problems) { obj("id" to it.id, "text" to it.text, "action" to it.action) }
    )

    private fun px(v: Float) = Math.round(v * 100) / 100.0

    // ---- alarms -------------------------------------------------------------------------------

    private fun ring(
        d: JellyData, prefix: String, id: Long, ms: Long, title: String, group: GroupEntity?, snooze: Int, skipped: Boolean, missed: Boolean = false
    ): JSONObject {
        val t = LocalDateTime.ofInstant(Instant.ofEpochMilli(ms), d.zone)
        val minute = t.hour * 60 + t.minute
        return obj(
            "key" to "$prefix$id:$ms", "id" to id, "gid" to (group?.id ?: 0L), "title" to title, "group" to (group?.name ?: DayAlarms.NAME),
            "oneDay" to (group == null), "snooze" to snooze, "d" to t.toLocalDate().toEpochDay(), "min" to minute, "ms" to ms,
            "time" to time(minute, d.is24), "day" to dayName(t.toLocalDate(), d.today),
            "skipped" to skipped, "snoozed" to (prefix == "$SNOOZED"), "missed" to missed
        )
    }

    private fun ring(d: JellyData, u: Upcoming): JSONObject {
        val ms = millis(u.trigger, d.zone)
        return ring(d, "", u.alarm.id, ms, u.alarm.label, u.group, u.alarm.snoozeMinutes, u.alarm.skipTrigger == ms / 1000)
    }

    /** A one-day alarm at the moment it rings (again), or rang. */
    private fun ring(d: JellyData, a: DayAlarmEntity): JSONObject {
        val due = DayAlarms.due(a, d.zone)
        val prefix = if (due != null && a.snoozeAt != null) SNOOZED else ONE_DAY
        return ring(d, "$prefix", DayAlarms.pseudoId(a.id), due ?: DayAlarms.trigger(a, d.zone), a.label, null, 10, false, a.missed)
    }

    private fun snoozed(d: JellyData): List<JSONObject> = d.snoozes.mapNotNull { (id, ms) ->
        val a = d.alarms.alarms.firstOrNull { it.id == id && it.enabled } ?: return@mapNotNull null
        val g = d.alarms.groups.firstOrNull { it.id == a.groupId && it.enabled } ?: return@mapNotNull null
        ring(d, "$SNOOZED", id, ms, a.label, g, a.snoozeMinutes, false)
    }

    private val JSONObject.ms get() = getLong("ms")

    /** The next ring of all, whatever kind it is. */
    fun next(d: JellyData): JSONObject? {
        val (groups, alarms, days) = d.alarms
        // Without the minute of grace of other screens: what rings now is on the ringing screen, not here.
        val regular = Schedule.upcoming(groups, alarms, d.now, d.exclusiveDays, d.override, graceSeconds = 0)?.let { ring(d, it) }
        val oneDay = days.filter { DayAlarms.due(it, d.zone) != null }.map { ring(d, it) }
        return (listOfNotNull(regular) + snoozed(d) + oneDay).filter { it.ms > d.at }.minByOrNull { it.ms }
    }

    fun alarms(d: JellyData): JSONObject {
        val (groups, alarms, days) = d.alarms
        val next = next(d)
        val today = (
            Schedule.ringsOn(groups, alarms, d.today, d.exclusiveDays, d.override).map { ring(d, it) } +
                snoozed(d) + days.map { ring(d, it) }
            ).filter { it.getLong("d") == d.today.toEpochDay() }.sortedBy { it.ms }
        val only = d.override?.takeIf { (day, id) -> day == d.today && groups.any { it.id == id && it.enabled } }
        val sup = Schedule.suppressedDays(groups, d.exclusiveDays)
        return obj(
            "next" to next,
            "today" to array(today) { it },
            "later" to array(today.filter { it.ms > d.at && !it.getBoolean("skipped") && it.getString("key") != next?.getString("key") }) { it },
            "skipped" to array(Schedule.skipped(groups, alarms, d.now, d.exclusiveDays, d.override)) { ring(d, it) },
            "oneDay" to array(days.map { ring(d, it) }.filter { it.ms > d.at }.sortedBy { it.ms }) { it },
            "only" to only?.second,
            "groups" to array(groups) { g ->
                val list = alarms.filter { it.groupId == g.id }.sortedWith(compareBy({ it.sortKey }, { it.id })).map { alarm(d, it) }
                val runs = Schedule.isGroupActiveOn(g, d.today)
                val away = Schedule.daysAway(g, d.today)
                obj(
                    "wait" to away, "head" to Schedule.dayHeading(away, d.today),
                    "id" to g.id, "name" to g.name, "on" to g.enabled, "days" to array((0..6).filter { g.daysMask and (1 shl it) != 0 }) { it },
                    "daysText" to Fmt.days(g.daysMask), "runsToday" to runs, "only" to (only?.second == g.id),
                    "quiet" to (g.enabled && runs && Schedule.isSuppressedOnDate(g, d.today, sup[g.id] ?: 0, only)),
                    "shift" to if (g.shiftEpochDay == d.today.toEpochDay()) g.shiftMinutes else 0,
                    "count" to list.size, "first" to list.firstOrNull(), "last" to list.lastOrNull(), "alarms" to array(list) { it }
                )
            }
        )
    }

    private fun alarm(d: JellyData, a: AlarmEntity) = obj(
        "id" to a.id, "title" to a.label, "on" to a.enabled, "min" to a.sortKey, "time" to time(a.hour * 60 + a.minute, d.is24),
        "nextDay" to a.nextDay, "snooze" to a.snoozeMinutes,
        // Set only when it does not simply follow its group.
        "repeats" to when (a.recurrence) {
            REC_GROUP -> ""
            REC_CUSTOM -> Fmt.days(a.customDaysMask)
            else -> a.oneTimeEpochDay?.let { "Once, ${dayName(LocalDate.ofEpochDay(it), d.today).replaceFirstChar(Char::lowercase)}" } ?: "Once"
        }
    )

    // ---- routine ------------------------------------------------------------------------------

    private fun stateOf(log: Int?) = if (log == null) "todo" else if (log == LOG_SKIP) "skip" else "done"

    private fun effective(d: JellyData): List<ProductEntity> {
        val logs = d.routine.logs.filter { it.day == d.routineDay.toEpochDay() }
        return d.routine.products.map { Routine.effective(it, logs) }
    }

    fun routine(d: JellyData): JSONObject {
        val (products, logs, days) = d.routine
        val day = d.routineDay
        val states = logs.filter { it.day == day.toEpochDay() }.associate { (it.productId to it.slot) to it.state }
        val effective = effective(d)
        val steps = SLOTS.indices.flatMap { slot ->
            effective.filter { Routine.isDue(it, slot, day) }.map { p ->
                obj(
                    "key" to "${p.id}:${SLOTS[slot]}", "pid" to p.id, "slot" to SLOTS[slot], "slotName" to Fmt.SLOT_NAMES[slot],
                    "name" to p.name, "note" to p.instructions, "timer" to p.timerSeconds, "optional" to p.optional,
                    "state" to stateOf(states[p.id to slot]), "left" to Routine.daysLeft(p), "low" to Routine.isLow(p)
                )
            }
        }
        val (done, due) = Routine.progress(products, logs, day)
        val next = Routine.nextUp(products, logs, d.now)?.let { (p, slot) -> "${p.id}:${SLOTS[slot]}" }
        val stock = effective.filter { it.status != ST_RETIRED }.sortedBy { Routine.daysLeft(it) ?: Int.MAX_VALUE }
        val buy = Routine.needToBuy(effective)
        val records = days.associateBy { it.day }
        return obj(
            "done" to done, "due" to due, "left" to due - done, "next" to steps.firstOrNull { it.getString("key") == next },
            "steps" to array(steps) { it },
            "slots" to array(SLOTS.indices.filter { i -> steps.any { it.getString("slot") == SLOTS[i] } }) { i ->
                val (slotDone, slotDue) = Routine.progress(products, logs, day, i)
                obj(
                    "id" to SLOTS[i], "name" to Fmt.SLOT_NAMES[i], "at" to timeText(d.slotTimes[i], d.is24),
                    "steps" to array(steps.filter { it.getString("slot") == SLOTS[i] }) { it }, "done" to slotDone, "due" to slotDue
                )
            },
            "streak" to Routine.streak(days, day, due, done),
            "stock" to array(stock, ::stock), "low" to array(stock.filter(Routine::isLow), ::stock), "buy" to array(buy, ::stock),
            "buyCost" to buy.sumOf { it.price.toLong() },
            "history" to array((27L downTo 0L).toList()) { ago ->
                val date = day.minusDays(ago)
                val r = records[date.toEpochDay()]
                val (dueThen, doneThen) = if (ago == 0L) due to done else (r?.due ?: 0) to (r?.done ?: 0)
                obj(
                    "d" to date.toEpochDay(), "day" to Fmt.DAY_NAMES[date.dayOfWeek.value - 1], "date" to date.dayOfMonth,
                    "due" to dueThen, "done" to doneThen,
                    "mark" to when (Routine.dayMark(dueThen, doneThen, ago > 0)) {
                        DayMark.COMPLETE -> "full"
                        DayMark.PARTIAL -> if (ago == 0L) "today" else "part"
                        DayMark.MISSED -> "missed"
                        DayMark.NONE -> if (ago == 0L && due > 0) "today" else "none"
                    }
                )
            }
        )
    }

    private fun stock(p: ProductEntity): JSONObject {
        val left = Routine.daysLeft(p)
        return obj(
            "id" to p.id, "name" to p.name, "cat" to p.category, "price" to p.price, "note" to p.instructions, "left" to left,
            "part" to if (left == null || Routine.packDays(p) <= 0) null else (left.toDouble() / Routine.packDays(p)).coerceIn(0.0, 1.0),
            "low" to Routine.isLow(p), "opened" to (p.usesLeft != null), "spares" to p.spares
        )
    }

    // ---- money --------------------------------------------------------------------------------

    private val TYPES = mapOf(
        TX_PAY to "pay", TX_INVEST to "invest", TX_SALARY to "salary", TX_TRANSFER to "move", TX_CORRECT to "correct",
        TX_WITHDRAW to "withdraw", TX_ADD to "add"
    )
    private val TITLES = mapOf(
        TX_PAY to "Expense", TX_INVEST to "Invested", TX_SALARY to "Salary", TX_TRANSFER to "Transfer", TX_CORRECT to "Balance corrected",
        TX_WITHDRAW to "Withdrawn", TX_ADD to "Added"
    )

    fun typeName(type: Int) = TYPES[type] ?: "pay"

    fun entry(e: EntryEntity, accounts: List<AccountEntity>, hidden: Boolean): JSONObject {
        val sign = when (e.type) {
            TX_PAY, TX_INVEST, TX_TRANSFER -> -1
            TX_CORRECT -> if (e.amount < 0) -1 else 1
            else -> 1
        }
        val mark = if (sign > 0) "+" else if (e.type == TX_PAY) "" else MINUS
        val amount = abs(e.amount.toLong())
        return obj(
            "id" to e.id, "d" to e.day, "type" to typeName(e.type), "amount" to amount, "sign" to sign,
            "text" to mark + Fmt.masked("%,d".format(Locale.ROOT, amount), hidden), "category" to e.category, "note" to e.note,
            "title" to e.note.ifBlank { e.category }.ifBlank { TITLES[e.type] ?: "Expense" }, "account" to Budget.accountName(e.account, accounts),
            "to" to if (e.type == TX_TRANSFER) Budget.accountName(e.toAccount, accounts) else "", "time" to ""
        )
    }

    /** How a limit stands this month; the empty [name] is all spending. */
    fun limit(name: String, m: MoneyPart, month: YearMonth): JSONObject {
        val spent = if (name == Budget.TOTAL) Budget.spent(m.entries, month) else Budget.byCategory(m.entries, month)[name] ?: 0L
        return limit(name, spent, m.categories.firstOrNull { it.name == name }?.monthLimit ?: 0)
    }

    private fun limit(name: String, spent: Long, limit: Int) = obj(
        "name" to name.ifEmpty { "All" }, "key" to name, "spent" to spent, "limit" to limit,
        "part" to if (limit > 0) spent.toDouble() / limit else 0.0, "left" to limit - spent,
        "over" to (limit > 0 && spent > limit), "near" to (limit > 0 && spent <= limit && Budget.level(spent, limit) > 0)
    )

    fun total(m: MoneyPart): Long = Budget.accountMap(m.entries, m.accounts).values.sumOf { it.balance }

    fun money(d: JellyData): JSONObject {
        val m = d.money
        val today = d.today
        val month = YearMonth.from(today)
        val money = Budget.accountMap(m.entries, m.accounts)
        val total = money.values.sumOf { it.balance }
        val coming = Due.billsAhead(m.reminders, today) + Routine.needToBuy(effective(d)).sumOf { it.price.toLong() }
        val by = Budget.byCategory(m.entries, month)
        val spent = by.values.sum()
        val limit = m.categories.firstOrNull { it.name == Budget.TOTAL }?.monthLimit ?: 0
        val own = m.categories.filter { it.name != Budget.TOTAL }
        val names = own.map { it.name }.toSet()
        val categories = own.map { limit(it.name, by[it.name] ?: 0L, it.monthLimit) }
        val all = limit(Budget.TOTAL, spent, limit)
        val since = minOf(month.atDay(1), today.minusDays(LOG_DAYS)).toEpochDay()
        val paid = m.entries.filter { it.type == TX_PAY && it.day > today.toEpochDay() - 21 }.groupBy { it.day }
            .mapValues { (_, l) -> l.sumOf { it.amount.toLong() } }
        return obj(
            "total" to total, "coming" to coming, "free" to total - coming, "spent" to spent, "limit" to limit,
            "part" to all.getDouble("part"), "perDay" to (Budget.dailyBudgetLeft(spent, limit, today) ?: 0L),
            "daysLeft" to today.lengthOfMonth() - today.dayOfMonth + 1, "monthPart" to today.dayOfMonth.toDouble() / today.lengthOfMonth(),
            "month" to format("MMMM", today), "hidden" to d.hidden, "today" to Budget.spentOn(m.entries, today),
            "accounts" to array(Budget.shown(m.accounts, money)) {
                val a = money[it.id] ?: Money(0, 0)
                obj("id" to it.id, "name" to it.name, "balance" to a.balance, "invested" to a.invested, "archived" to it.archived)
            },
            "account" to Budget.defaultAccount(m.entries, m.accounts),
            "limits" to array(categories.filter { it.getInt("limit") > 0 }) { it }, "all" to all, "categories" to array(categories) { it },
            "other" to array(by.entries.filter { it.key !in names && it.value > 0 }.sortedByDescending { it.value }) {
                obj("name" to it.key.ifEmpty { "Uncategorized" }, "spent" to it.value)
            },
            "due" to array(m.reminders.mapNotNull { r -> Due.pending(r, today).takeIf { it.isNotEmpty() }?.let { r to it } }) { (r, months) ->
                val more = if (months.size > 1) ", ${months.size - 1} more after this" else ""
                obj(
                    "id" to r.id, "name" to r.name, "amount" to r.amount, "account" to Budget.accountName(r.account, m.accounts),
                    "type" to typeName(r.type), "text" to inDays(Due.date(months.first(), r.dayOfMonth), today) + more
                )
            },
            "bills" to array(
                m.reminders.filter { it.type == TX_PAY }.mapNotNull { r -> Due.laterThisMonth(r, today)?.let { r to it } }.sortedBy { it.second }
            ) { (r, day) -> obj("id" to r.id, "name" to r.name, "amount" to r.amount, "text" to inDays(day, today)) },
            "log" to array(Budget.byDay(m.entries.filter { it.day >= since }.sortedWith(compareBy({ -it.day }, { -it.id })))) { (day, sum, list) ->
                obj(
                    "d" to day, "day" to dayName(LocalDate.ofEpochDay(day), today), "spent" to sum,
                    "items" to array(list) { entry(it, m.accounts, d.hidden) }
                )
            },
            "quick" to array(Budget.frequentExpenses(m.entries, 4)) {
                obj("amount" to it.amount, "category" to it.category, "note" to it.note, "account" to it.account)
            },
            "days" to array((20L downTo 0L).toList()) { ago ->
                val date = today.minusDays(ago)
                obj("d" to date.toEpochDay(), "day" to Fmt.DAY_NAMES[date.dayOfWeek.value - 1], "spent" to (paid[date.toEpochDay()] ?: 0L))
            }
        )
    }

    // ---- timers -------------------------------------------------------------------------------

    /** 240 is "4 min", 90 is "1:30". */
    fun length(seconds: Int): String = if (seconds % 60 == 0 && seconds < 3600) "${seconds / 60} min" else Timers.clock(seconds * 1000L)

    fun timers(d: JellyData): JSONObject {
        val list = Timers.ordered(Timers.live(d.timers, d.at), d.at).map {
            obj("id" to it.id, "name" to it.name, "total" to it.total, "paused" to it.paused, "end" to if (it.paused) 0L else it.end, "left" to it.left)
        }
        return obj(
            "list" to array(list) { it }, "main" to list.firstOrNull(),
            "saved" to array(d.presets) { obj("name" to it.name, "sec" to it.seconds, "text" to length(it.seconds)) }
        )
    }
}
