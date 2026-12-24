package com.daygroups.app.ui.jelly

import com.daygroups.app.BudgetRepo
import com.daygroups.app.Repo
import com.daygroups.app.RoutineRepo
import com.daygroups.app.alarm.DayAlarmRunner
import com.daygroups.app.data.AlarmEntity
import com.daygroups.app.data.EntryEntity
import com.daygroups.app.data.LOG_DONE
import com.daygroups.app.data.LOG_SKIP
import com.daygroups.app.data.REC_ONCE
import com.daygroups.app.data.TX_ADD
import com.daygroups.app.data.TX_CORRECT
import com.daygroups.app.data.TX_PAY
import com.daygroups.app.data.TX_SALARY
import com.daygroups.app.data.TX_TRANSFER
import com.daygroups.app.domain.Budget
import com.daygroups.app.domain.Csv
import com.daygroups.app.domain.DayAlarms
import com.daygroups.app.domain.Due
import com.daygroups.app.domain.Preset
import com.daygroups.app.domain.Routine
import com.daygroups.app.domain.Schedule
import com.daygroups.app.domain.Timer
import com.daygroups.app.domain.Timers
import com.daygroups.app.util.Fmt
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId
import java.util.Locale
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/** The user is told [message]; nothing was changed. [open] is a page of the app that can do it. */
class Refused(message: String, val open: String? = null) : Exception(message)

enum class Section { ALARMS, ROUTINE, MONEY }

/**
 * What an action did. [parts] are read again before [data] is worked out from how things stand afterwards; [undo] takes
 * back only what this action changed, whatever else has happened since. Null: there is nothing to take back.
 */
class Outcome(
    val label: String,
    val parts: Set<Section>,
    val undo: (suspend () -> Unit)?,
    val data: (JellyData) -> JSONObject
)

/** Everything the web screens can do. What comes from the page is checked here; the rules stay in the repositories. */
class JellyActions(private val is24: () -> Boolean) {
    private companion object {
        const val DAY = 24 * 60
        const val TITLE_CHARS = 200
        const val TIMER_CHARS = 40
        const val MAX_SECONDS = 99 * 3600 + 59 * 60 + 59
        const val GONE = "That is not there any more."
        const val LATE = "Too late to undo."
        val KEY = Regex("([zd]?)(\\d{1,18}):(\\d{1,18})")
        val STEP = Regex("(\\d{1,18}):([msn])")
        val ALARMS = setOf(Section.ALARMS)
        val ROUTINE = setOf(Section.ROUTINE)
        val MONEY = setOf(Section.MONEY)
    }

    private val dao get() = Repo.dao
    private val budget get() = Repo.database.budget()
    private val routine get() = Repo.database.routine()

    suspend fun run(name: String, args: JSONArray): Outcome = when (name) {
        "skip" -> skip(args.text(0))
        "unskip" -> unskip(args.text(0))
        "toggleGroup" -> toggleGroup(args.whole(0))
        "toggleAlarm" -> toggleAlarm(args.whole(0))
        "onlyToday" -> onlyToday(if (args.isNull(0) || args.opt(0) == false) 0 else args.whole(0))
        "shiftGroup" -> shiftGroup(args.whole(0), args.whole(1))
        "addAlarm" -> addAlarm(args.fields(0))
        "moveAlarm" -> moveAlarm(args.whole(0), args.whole(1))
        "deleteAlarm" -> deleteAlarm(args.whole(0))
        "tick" -> tick(args.text(0))
        "skipStep" -> skipStep(args.text(0))
        "slotDone" -> slotDone(args.text(0))
        "buy" -> buy(args.whole(0))
        "spend" -> spend(args.fields(0))
        "addMoney" -> addMoney(args.fields(0))
        "move" -> move(args.fields(0))
        "deleteEntry" -> deleteEntry(args.whole(0))
        "logDue" -> answerDue(args.whole(0), true)
        "skipDue" -> answerDue(args.whole(0), false)
        "toggleHidden" -> toggleHidden()
        "startTimer" -> startTimer(args.whole(0), clean(args.opt(1), TIMER_CHARS))
        "toggleTimer" -> toggleTimer(args.whole(0))
        "addMinute" -> addMinute(args.whole(0), if (args.isNull(1)) 1 else args.whole(1))
        "restartTimer" -> restartTimer(args.whole(0))
        "cancelTimer" -> cancelTimer(args.whole(0))
        "saveTimer" -> saveTimer(args.whole(0), clean(args.opt(1), TIMER_CHARS))
        else -> throw Refused("This version of the app cannot do that.")
    }

    // ---- what the page sends ------------------------------------------------------------------

    private fun number(v: Any?): Long {
        val d = (v as? Number)?.toDouble() ?: (v as? String)?.toDoubleOrNull()
        if (d == null || d.isNaN() || abs(d) > 1e15) throw Refused("That is not a number.")
        return Math.round(d)
    }

    private fun JSONArray.whole(i: Int): Long = number(opt(i))
    private fun JSONArray.text(i: Int): String = opt(i) as? String ?: throw Refused(GONE)
    private fun JSONArray.fields(i: Int): JSONObject = optJSONObject(i) ?: throw Refused("Something is missing.")

    /** One line of text without control characters. */
    private fun clean(v: Any?, max: Int): String =
        (v as? String).orEmpty().map { if (it.isISOControl() || it == '\u2028' || it == '\u2029') ' ' else it }.joinToString("").trim().take(max).trim()

    private fun money(n: Long) = "%,d".format(Locale.ROOT, n)
    private fun masked(n: Long) = Fmt.masked(money(n), Repo.budgetHidden)
    private suspend fun <T> main(block: suspend () -> T): T = withContext(Dispatchers.Main) { block() }

    // ---- alarms -------------------------------------------------------------------------------

    private fun labelOf(a: AlarmEntity) = a.label.ifBlank { "Alarm" }

    private suspend fun skip(key: String): Outcome {
        val (kind, idText, msText) = KEY.matchEntire(key)?.destructured ?: throw Refused(GONE)
        val id = idText.toLong()
        val ms = msText.toLong()
        if (ms <= System.currentTimeMillis()) throw Refused("That alarm is ringing or has already rung.")
        val done = { d: JellyData -> JSONObject().put("key", key).put("next", JellySnapshot.next(d) ?: JSONObject.NULL) }
        if (kind == "z") return skipSnoozed(id, ms, done)
        if (kind == "d") {
            // It rings only once, so not ringing means it is no longer needed.
            val row = DayAlarms.rowId(id)
            if (dao.dayAlarm(row)?.takeIf { it.deletedAt == null } == null) throw Refused(GONE)
            Repo.deleteDayAlarm(row)
            return Outcome("One-day alarm deleted", ALARMS, { Repo.restoreDayAlarm(row) }, done)
        }
        val a = dao.alarm(id)?.takeIf { it.enabled } ?: throw Refused(GONE)
        val g = dao.group(a.groupId)?.takeIf { it.enabled } ?: throw Refused(GONE)
        val groups = dao.groups()
        val sup = Schedule.suppressedDays(groups, Repo.exclusiveDays)[g.id] ?: 0
        val override = Repo.scheduleOverride()?.takeIf { (_, only) -> groups.any { it.id == only && it.enabled } }
        val now = LocalDateTime.now()
        if (Schedule.pendingSkip(g, a, now, sup, override) != null) {
            throw Refused("One ring of ${labelOf(a)} is skipped already. Bring that one back first.")
        }
        val next = Schedule.nextOccurrence(g, a, now, sup, override)
        if (next == null || Schedule.epochSecond(next) != ms / 1000) throw Refused("That alarm has changed. Look again.")
        Repo.setSkipNext(a, true)
        return Outcome("Alarm skipped", ALARMS, { Repo.restoreSkips(mapOf(id to a.skipTrigger)) }, done)
    }

    private suspend fun skipSnoozed(id: Long, ms: Long, done: (JellyData) -> JSONObject): Outcome {
        val day = if (DayAlarms.isDayAlarm(id)) dao.dayAlarm(DayAlarms.rowId(id))?.takeIf { it.deletedAt == null } else null
        if (day == null && (DayAlarms.isDayAlarm(id) || Repo.snoozedAlarms().none { it.first == id })) throw Refused(GONE)
        main { Repo.callOffSnooze(id) }
        if (day != null) DayAlarmRunner.stopped(id)
        Repo.afterChange()
        return Outcome("Snooze called off", ALARMS, {
            if (ms <= System.currentTimeMillis()) throw Refused(LATE)
            if (day != null) Repo.putBackDayAlarm(day)
            main { Repo.addSnooze(id, ms) }
            Repo.afterChange()
        }, done)
    }

    private suspend fun unskip(key: String): Outcome {
        val id = KEY.matchEntire(key)?.groupValues?.get(2)?.toLong() ?: throw Refused(GONE)
        val a = dao.alarm(id) ?: throw Refused(GONE)
        if (a.skipTrigger == null) throw Refused("That alarm is not skipped.")
        Repo.setSkipNext(a, false)
        return Outcome("Alarm is back", ALARMS, { Repo.restoreSkips(mapOf(id to a.skipTrigger)) }) { JSONObject().put("key", key) }
    }

    private suspend fun toggleGroup(id: Long): Outcome {
        val g = dao.group(id)?.takeIf { it.deletedAt == null } ?: throw Refused(GONE)
        Repo.setGroupEnabled(id, !g.enabled)
        return Outcome("${g.name} ${if (g.enabled) "off" else "on"}", ALARMS, { Repo.restoreSwitch(g) }) {
            JSONObject().put("id", id).put("on", !g.enabled).put("name", g.name)
        }
    }

    private suspend fun alarm(id: Long): AlarmEntity = dao.alarm(id)?.takeIf { it.deletedAt == null } ?: throw Refused(GONE)

    private suspend fun toggleAlarm(id: Long): Outcome {
        val a = alarm(id)
        Repo.setAlarmEnabled(id, !a.enabled)
        return Outcome("${labelOf(a)} ${if (a.enabled) "off" else "on"}", ALARMS, { Repo.setAlarmEnabled(id, a.enabled) }) {
            JSONObject().put("id", id).put("on", !a.enabled)
        }
    }

    private suspend fun onlyToday(id: Long): Outcome {
        val previous = Repo.scheduleOverride()
        val g = if (id == 0L) null else dao.group(id)?.takeIf { it.deletedAt == null } ?: throw Refused(GONE)
        Repo.setTodayOverride(g?.id)
        return Outcome(if (g == null) "All groups today" else "Only ${g.name} today", ALARMS, { Repo.restoreOverride(previous, g) }) {
            JSONObject().put("id", g?.id ?: JSONObject.NULL)
        }
    }

    private suspend fun shiftGroup(id: Long, minutes: Long): Outcome {
        val g = dao.group(id)?.takeIf { it.deletedAt == null } ?: throw Refused(GONE)
        val before = if (g.shiftEpochDay == LocalDate.now().toEpochDay()) g.shiftMinutes else 0
        if (abs(before + minutes) >= DAY) throw Refused("That is more than a day.")
        if (!Repo.tryShiftToday(id, minutes.toInt())) throw Refused("Not moved: an alarm would land in the past and not ring.")
        return Outcome("Today moved", ALARMS, { Repo.restoreShift(g) }) {
            JSONObject().put("id", id).put("shift", if (minutes == 0L) 0 else before + minutes)
        }
    }

    private fun minuteOf(v: Any?): Int = Math.floorMod(number(v), DAY.toLong()).toInt()

    private suspend fun addAlarm(o: JSONObject): Outcome {
        val min = minuteOf(o.opt("min"))
        val title = clean(o.opt("title"), TITLE_CHARS)
        val gid = if (o.isNull("g")) 0L else number(o.opt("g"))
        val time = JellySnapshot.timeText(min, is24())
        if (gid == 0L) {
            val a = Repo.saveDayAlarm(0, min / 60, min % 60, title)
            val day = JellySnapshot.dayName(LocalDate.ofEpochDay(a.day), LocalDate.now()).replaceFirstChar(Char::lowercase)
            return Outcome("Alarm set for $time $day", ALARMS, { Repo.deleteDayAlarm(a.id) }) {
                JSONObject().put("id", DayAlarms.pseudoId(a.id)).put("min", min).put("title", title)
            }
        }
        val g = dao.group(gid)?.takeIf { it.deletedAt == null } ?: throw Refused("That group is not there any more.")
        val snooze = if (o.isNull("snooze")) 10 else number(o.opt("snooze")).coerceIn(1, 60).toInt()
        val id = Repo.saveAlarm(AlarmEntity(groupId = gid, hour = min / 60, minute = min % 60, label = title, snoozeMinutes = snooze))
        val label = if (g.enabled) "Alarm set for $time" else "Saved, but ${g.name} is off, so it will not ring"
        return Outcome(label, ALARMS, { dao.alarm(id)?.let { Repo.deleteAlarm(it) } }) {
            JSONObject().put("id", id).put("min", min).put("title", title)
        }
    }

    private suspend fun moveAlarm(id: Long, to: Long): Outcome {
        val min = minuteOf(to)
        val label = "Moved to ${JellySnapshot.timeText(min, is24())}"
        val data = { _: JellyData -> JSONObject().put("id", id).put("min", min) }
        if (DayAlarms.isDayAlarm(id)) {
            val old = dao.dayAlarm(DayAlarms.rowId(id))?.takeIf { it.deletedAt == null } ?: throw Refused(GONE)
            Repo.saveDayAlarm(old.id, min / 60, min % 60, old.label)
            return Outcome(label, ALARMS, { Repo.putBackDayAlarm(old) }, data)
        }
        val a = alarm(id)
        val moved = Schedule.retime(a, min / 60, min % 60)
        val day = a.oneTimeEpochDay
        if (a.recurrence == REC_ONCE && day != null &&
            Schedule.onceIsPast(day, moved.hour, moved.minute, moved.nextDay, Instant.now(), ZoneId.systemDefault())
        ) throw Refused("That time has already passed, so it would never ring.")
        Repo.saveAlarm(moved)
        return Outcome(label, ALARMS, { dao.alarm(id)?.let { Repo.saveAlarm(it.copy(hour = a.hour, minute = a.minute, nextDay = a.nextDay)) } }, data)
    }

    private suspend fun deleteAlarm(id: Long): Outcome {
        val data = { _: JellyData -> JSONObject().put("id", id) }
        if (DayAlarms.isDayAlarm(id)) {
            val row = DayAlarms.rowId(id)
            if (dao.dayAlarm(row)?.takeIf { it.deletedAt == null } == null) throw Refused(GONE)
            Repo.deleteDayAlarm(row)
            return Outcome("Alarm deleted", ALARMS, { Repo.restoreDayAlarm(row) }, data)
        }
        Repo.deleteAlarm(alarm(id))
        return Outcome("Alarm deleted", ALARMS, { Repo.restoreAlarm(id) }, data)
    }

    // ---- routine ------------------------------------------------------------------------------

    private class Step(val id: Long, val slot: Int, val name: String, val day: Long, val before: Int?)

    private suspend fun step(key: String): Step {
        val (id, slot) = STEP.matchEntire(key)?.destructured ?: throw Refused(GONE)
        val p = routine.product(id.toLong()) ?: throw Refused(GONE)
        val s = JellySnapshot.SLOTS.indexOf(slot)
        val today = RoutineRepo.today()
        if (!Routine.isDue(p, s, today)) throw Refused("${p.name} is not due today.")
        val day = today.toEpochDay()
        return Step(p.id, s, p.name, day, routine.logsOn(day).find { it.productId == p.id && it.slot == s }?.state)
    }

    private fun progress(r: JSONObject) = JSONObject().put("done", r.getInt("done")).put("due", r.getInt("due"))

    private fun JSONArray.objects() = (0 until length()).map { getJSONObject(it) }

    private suspend fun tick(key: String): Outcome {
        val s = step(key)
        val on = s.before == null || s.before == LOG_SKIP
        RoutineRepo.setLog(s.id, s.slot, if (on) LOG_DONE else null)
        return Outcome(if (on) "${s.name} done" else "${s.name} open again", ROUTINE, { RoutineRepo.restoreLog(s.day, s.id, s.slot, s.before) }) { d ->
            val r = JellySnapshot.routine(d)
            val slot = r.getJSONArray("slots").objects().find { it.getString("id") == JellySnapshot.SLOTS[s.slot] }
            fun full(o: JSONObject?) = on && o != null && o.getInt("due") > 0 && o.getInt("done") == o.getInt("due")
            JSONObject().put("key", key).put("step", r.getJSONArray("steps").objects().find { it.getString("key") == key } ?: JSONObject.NULL)
                .put("done", on).put("progress", progress(r)).put("slotDone", full(slot)).put("allDone", full(r))
        }
    }

    private suspend fun skipStep(key: String): Outcome {
        val s = step(key)
        val skip = s.before != LOG_SKIP
        RoutineRepo.setLog(s.id, s.slot, if (skip) LOG_SKIP else null)
        return Outcome(if (skip) "${s.name} skipped" else "${s.name} open again", ROUTINE, { RoutineRepo.restoreLog(s.day, s.id, s.slot, s.before) }) {
            JSONObject().put("key", key).put("skipped", skip)
        }
    }

    private suspend fun slotDone(name: String): Outcome {
        val slot = JellySnapshot.SLOTS.indexOf(name)
        if (slot < 0) throw Refused(GONE)
        val day = RoutineRepo.today().toEpochDay()
        val ids = RoutineRepo.allDone(slot, day)
        if (ids.isEmpty()) throw Refused("Nothing is left to tick there.")
        return Outcome("${Fmt.SLOT_NAMES[slot]} done", ROUTINE, { RoutineRepo.undoAllDone(slot, day, ids) }) { d ->
            val r = JellySnapshot.routine(d)
            JSONObject().put("slot", name).put("keys", JSONArray().also { a -> ids.forEach { a.put("$it:$name") } })
                .put("allDone", r.getInt("due") > 0 && r.getInt("done") == r.getInt("due")).put("progress", progress(r))
        }
    }

    /** One pack at its last price. As in the purchase sheet, it is paid from the account used there last, if any. */
    private suspend fun buy(id: Long): Outcome {
        val p = routine.product(id) ?: throw Refused(GONE)
        val account = budget.accounts().firstOrNull { it.id == Repo.boughtAccount && !it.archived }
        val names = budget.categories().map { it.name }.filter { it != Budget.TOTAL }
        val category = if (Budget.HEALTH in names) Budget.HEALTH else names.firstOrNull() ?: Budget.HEALTH
        val b = RoutineRepo.bought(id, 1, p.price, account?.id, category) ?: throw Refused(GONE)
        val paid = if (b.entry != 0L) ", ${masked(p.price.toLong())} from ${account?.name}" else ""
        return Outcome("${p.name} bought$paid", setOf(Section.ROUTINE, Section.MONEY), { RoutineRepo.unbuy(b) }) { d ->
            val left = JellySnapshot.routine(d).getJSONArray("stock").objects().find { it.getLong("id") == id }?.opt("left")
            JSONObject().put("id", id).put("name", p.name).put("left", left ?: JSONObject.NULL).put("paid", if (b.entry != 0L) p.price else 0)
        }
    }

    // ---- money --------------------------------------------------------------------------------

    private fun amount(v: Any?): Int {
        val n = number(v)
        if (n < 1) throw Refused("Type an amount first.")
        if (n > Budget.MAX_AMOUNT) throw Refused("That amount is too large.")
        return n.toInt()
    }

    private suspend fun account(v: Any?): Int {
        val accounts = budget.accounts()
        if (v == null || v == JSONObject.NULL) return Budget.defaultAccount(budget.entries(), accounts)
        val id = number(v)
        return accounts.firstOrNull { it.id.toLong() == id && !it.archived }?.id ?: throw Refused("That account is not in use any more.")
    }

    private suspend fun moneyPart() = MoneyPart(budget.entries(), budget.categories(), budget.reminders(), budget.accounts())

    private fun today() = LocalDate.now().toEpochDay()

    /** Stores a new entry of today and tells how the limits stand with it. */
    private suspend fun log(label: String, e: EntryEntity): Outcome {
        val spending = e.type == TX_PAY
        val before = moneyPart()
        val month = YearMonth.now()
        val id = try { BudgetRepo.save(e) } catch (x: IllegalArgumentException) { throw Refused("Not saved. ${x.message}.") }
        val was = JellySnapshot.limit(if (spending) e.category else Budget.TOTAL, before, month).getBoolean("over")
        return Outcome(label, MONEY, { BudgetRepo.delete(id) }) { d ->
            val m = d.money
            // Without a category there is no limit of its own to speak of.
            val limit = JellySnapshot.limit(if (spending) e.category else Budget.TOTAL, m, month)
            JSONObject().put("id", id).put("amount", e.amount).put("category", e.category)
                .put("entry", JellySnapshot.entry(e.copy(id = id), m.accounts, d.hidden)).put("limit", limit)
                .put("crossed", spending && !was && limit.getBoolean("over")).put("all", JellySnapshot.limit(Budget.TOTAL, m, month))
                .put("total", JellySnapshot.total(m))
        }
    }

    private suspend fun spend(o: JSONObject): Outcome {
        val n = amount(o.opt("amount"))
        val category = (o.opt("category") as? String).orEmpty()
        // A frequent expense may still name a category that was deleted since.
        if (category.isNotEmpty() && budget.categories().none { it.name == category } && budget.entries().none { it.category == category }) {
            throw Refused("That category is not there any more.")
        }
        val e = EntryEntity(
            day = today(), account = account(o.opt("account")), type = TX_PAY, amount = n, category = category,
            note = clean(o.opt("note"), Csv.NOTE_CHARS)
        )
        return log("${masked(n.toLong())} on ${category.ifEmpty { "something" }}", e)
    }

    private suspend fun addMoney(o: JSONObject): Outcome {
        val n = amount(o.opt("amount"))
        val tag = (o.opt("tag") as? String)?.takeIf { it in Budget.INCOME_TAGS } ?: "Other"
        val salary = tag == "Salary"
        val e = EntryEntity(
            day = today(), account = account(o.opt("account")), type = if (salary) TX_SALARY else TX_ADD, amount = n,
            category = if (salary) "" else tag, note = clean(o.opt("note"), Csv.NOTE_CHARS)
        )
        return log("${masked(n.toLong())} added", e)
    }

    private suspend fun move(o: JSONObject): Outcome {
        val n = amount(o.opt("amount"))
        if (o.isNull("from") || o.isNull("to")) throw Refused("Pick both accounts.")
        val from = account(o.opt("from"))
        val to = account(o.opt("to"))
        if (from == to) throw Refused("Pick two different accounts.")
        val name = Budget.accountName(to, budget.accounts())
        return log(
            "${masked(n.toLong())} to $name",
            EntryEntity(day = today(), account = from, type = TX_TRANSFER, amount = n, toAccount = to, note = clean(o.opt("note"), Csv.NOTE_CHARS))
        )
    }

    private suspend fun deleteEntry(id: Long): Outcome {
        val e = budget.entry(id) ?: throw Refused(GONE)
        if (e.type != TX_CORRECT && Budget.keepCounted(budget.entries(), listOf(e), emptyList()).isNotEmpty()) {
            // Whether the counted balance stays or moves is the user's to say, and the entry's own page asks.
            throw Refused("A balance was corrected after this. Delete it from its own page.", "entry/$id")
        }
        val gone = BudgetRepo.delete(id) ?: throw Refused(GONE)
        return Outcome("Entry deleted", MONEY, { BudgetRepo.restore(gone) }) { d ->
            JSONObject().put("id", id).put("entry", JellySnapshot.entry(gone, d.money.accounts, d.hidden))
        }
    }

    private suspend fun answerDue(id: Long, pay: Boolean): Outcome {
        val r = budget.reminder(id) ?: throw Refused(GONE)
        val month = Due.pending(r, LocalDate.now()).firstOrNull() ?: throw Refused("${r.name} is not due any more.")
        val a = try { BudgetRepo.answer(id, month, if (pay) r.amount else null) } catch (x: IllegalArgumentException) {
            throw Refused("Not logged. ${x.message}.")
        } ?: throw Refused("${r.name} is not due any more.")
        return Outcome(if (pay) "${r.name} logged" else "${r.name} skipped", MONEY, { BudgetRepo.unanswer(a) }) { d ->
            JSONObject().put("id", id).put("name", r.name).put("amount", r.amount).put("type", JellySnapshot.typeName(r.type))
                .put("limit", JellySnapshot.limit(if (r.type == TX_PAY) r.category else Budget.TOTAL, d.money, YearMonth.now()))
        }
    }

    private fun toggleHidden(): Outcome {
        val hidden = !Repo.budgetHidden
        Repo.budgetHidden = hidden
        return Outcome(if (hidden) "Amounts hidden" else "Amounts shown", emptySet(), null) { JSONObject().put("hidden", hidden) }
    }

    // ---- timers -------------------------------------------------------------------------------

    // On the main thread like every other button: the stored list is read, changed and written back without a lock.

    private fun seconds(n: Long): Int =
        if (n < 1) throw Refused("Set a time first.") else if (n > MAX_SECONDS) throw Refused("That is too long for a timer.") else n.toInt()

    private fun timer(id: Long): Timer = Repo.timers().find { it.id == id } ?: throw Refused("That timer is over.")

    private fun name(name: String, seconds: Int) = name.ifEmpty { JellySnapshot.length(seconds) }

    private suspend fun startTimer(sec: Long, name: String): Outcome {
        val s = seconds(sec)
        val id = main { Repo.startTimer(s, name) }
        return Outcome("${name(name, s)} started", emptySet(), { main { Repo.cancelTimer(id) } }) {
            JSONObject().put("id", id).put("sec", s).put("name", name)
        }
    }

    private suspend fun toggleTimer(id: Long): Outcome {
        val paused = main { timer(id).also { if (it.paused) Repo.resumeTimer(id) else Repo.pauseTimer(id) }.paused }
        val back: suspend () -> Unit = { main { timer(id); if (paused) Repo.pauseTimer(id) else Repo.resumeTimer(id) } }
        return Outcome(if (paused) "Timer running" else "Timer paused", emptySet(), back) { JSONObject().put("id", id).put("paused", !paused) }
    }

    private suspend fun addMinute(id: Long, minutes: Long): Outcome {
        if (minutes !in 1..600) throw Refused("That is not a number of minutes.")
        val n = minutes.toInt()
        main {
            if (timer(id).remaining(System.currentTimeMillis()) + n * 60_000L > MAX_SECONDS * 1000L) throw Refused("That is too long for a timer.")
            Repo.addMinute(id, n)
        }
        return Outcome("$n min added", emptySet(), {
            main {
                if (timer(id).remaining(System.currentTimeMillis()) <= n * 60_000L) throw Refused(LATE)
                Repo.addMinute(id, -n)
            }
        }) { JSONObject().put("id", id).put("n", n) }
    }

    private suspend fun restartTimer(id: Long): Outcome {
        val (t, left) = main {
            val t = timer(id)
            if (t.total <= 0) throw Refused("The length of that timer is not known.")
            (t to t.remaining(System.currentTimeMillis())).also { Repo.restartTimer(id) }
        }
        return Outcome("Timer restarted", emptySet(), { main { Repo.restoreTimer(t, left) } }) { JSONObject().put("id", id) }
    }

    private suspend fun cancelTimer(id: Long): Outcome {
        val (t, left) = main { timer(id).let { it to it.remaining(System.currentTimeMillis()) }.also { Repo.cancelTimer(id) } }
        return Outcome("Timer cancelled", emptySet(), { main { Repo.restoreTimer(t, left) } }) { JSONObject().put("id", id) }
    }

    private suspend fun saveTimer(sec: Long, name: String): Outcome {
        val p = Preset(seconds(sec), name)
        main {
            if (p in Repo.timerPresets) throw Refused("That timer is saved already.")
            Repo.timerPresets = Timers.addPreset(Repo.timerPresets, p)
        }
        return Outcome("Timer saved", emptySet(), { main { Repo.timerPresets = Repo.timerPresets - p } }) {
            JSONObject().put("sec", p.seconds).put("name", name)
        }
    }
}
