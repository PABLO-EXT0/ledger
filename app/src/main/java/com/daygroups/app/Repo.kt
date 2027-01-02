package com.daygroups.app

import android.content.Context
import android.content.SharedPreferences
import android.text.format.DateFormat
import android.util.Log
import androidx.room.Room
import com.daygroups.app.alarm.AlarmScheduler
import com.daygroups.app.alarm.AlarmService
import com.daygroups.app.alarm.AutoBackup
import com.daygroups.app.alarm.BudgetAlerts
import com.daygroups.app.alarm.MoneyDue
import com.daygroups.app.alarm.PlaceStore
import com.daygroups.app.alarm.PlaceWatch
import com.daygroups.app.domain.PlaceAlarm
import com.daygroups.app.domain.PlaceAlarms
import com.daygroups.app.alarm.Reminders
import com.daygroups.app.alarm.RingInfo
import com.daygroups.app.alarm.TimerGuard
import com.daygroups.app.alarm.TimerNotifications
import com.daygroups.app.data.AlarmEntity
import com.daygroups.app.data.AppDatabase
import com.daygroups.app.data.DayDao
import com.daygroups.app.data.GroupEntity
import com.daygroups.app.data.MIGRATION_1_2
import com.daygroups.app.data.MIGRATION_2_3
import com.daygroups.app.data.MIGRATION_3_4
import com.daygroups.app.data.MIGRATION_4_5
import com.daygroups.app.data.MIGRATION_5_6
import com.daygroups.app.data.MIGRATION_6_7
import com.daygroups.app.data.MIGRATION_7_8
import com.daygroups.app.data.MIGRATION_8_9
import com.daygroups.app.data.MIGRATION_10_11
import com.daygroups.app.data.MIGRATION_11_12
import com.daygroups.app.data.DayAlarmEntity
import com.daygroups.app.alarm.DayAlarmRunner
import com.daygroups.app.domain.DayAlarms
import java.time.ZoneId
import com.daygroups.app.data.MIGRATION_9_10
import androidx.room.withTransaction
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import com.daygroups.app.data.VIB_OFF
import com.daygroups.app.domain.Budget
import com.daygroups.app.domain.Preset
import com.daygroups.app.domain.Restore
import com.daygroups.app.domain.Schedule
import com.daygroups.app.domain.Timer
import com.daygroups.app.domain.Timers
import com.daygroups.app.util.Fmt
import com.daygroups.app.widget.DayGroupsTile
import com.daygroups.app.widget.DayGroupsWidget
import com.daygroups.app.widget.TodayWidget
import java.time.DayOfWeek
import java.time.DayOfWeek.FRIDAY
import java.time.DayOfWeek.MONDAY
import java.time.DayOfWeek.SATURDAY
import java.time.DayOfWeek.SUNDAY
import java.time.DayOfWeek.THURSDAY
import java.time.DayOfWeek.TUESDAY
import java.time.DayOfWeek.WEDNESDAY
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.cancellation.CancellationException
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex

/** Single entry point for data + side effects (scheduling, widget, tile). */
object Repo {
    /** Pseudo alarm id used by the "test alarm" button. Real ids start at 1. */
    const val TEST_ID = 0L
    /** Timers are pseudo alarm ids >= this (never collide with real ids). */
    const val TIMER_BASE = 1_000_000_000L
    const val TRASH_DAYS = 30L
    /** Format of the backup file. A file with a higher number holds things this build would drop, so it is refused. */
    const val BACKUP_VERSION = 6

    private lateinit var app: Context
    private lateinit var db: AppDatabase
    private lateinit var prefs: SharedPreferences

    val dao: DayDao get() = db.dao()
    internal val database: AppDatabase get() = db
    internal val context: Context get() = app

    var routineSeeded: Boolean
        get() = prefs.getBoolean("seeded_routine", false)
        set(v) { prefs.edit().putBoolean("seeded_routine", v).apply() }

    var budgetSeeded: Boolean
        get() = prefs.getBoolean("seeded_budget", false)
        set(v) { prefs.edit().putBoolean("seeded_budget", v).apply() }

    /** Budget amounts are shown as dots while true. */
    var budgetHidden: Boolean
        get() = prefs.getBoolean("budget_hidden", false)
        set(v) { prefs.edit().putBoolean("budget_hidden", v).apply() }

    /** Account the last medicine purchase was paid from, -1 = not logged in the budget. */
    var boughtAccount: Int
        get() = prefs.getInt("bought_account", -1)
        set(v) { prefs.edit().putInt("bought_account", v).apply() }

    /** Sort and filters of the product list, by enum name; a null category shows all. */
    var productSort: String
        get() = prefs.getString("product_sort", "").orEmpty()
        set(v) { prefs.edit().putString("product_sort", v).apply() }

    var productStatus: String
        get() = prefs.getString("product_status", "").orEmpty()
        set(v) { prefs.edit().putString("product_status", v).apply() }

    var productCategory: String?
        get() = prefs.getString("product_category", null)
        set(v) { prefs.edit().putString("product_category", v).apply() }

    /** Highest limit step already notified; the key names the month and the limit. */
    fun limitAlerted(key: String): Int = prefs.getInt("limit_alert_$key", 0)

    fun setLimitAlerted(key: String, level: Int) = prefs.edit().putInt("limit_alert_$key", level).apply()

    /** Newest month a salary or bill notice was sent for, 0 if none. */
    fun reminderTold(id: Long): Int = prefs.getInt("money_told_$id", 0)

    fun setReminderTold(id: Long, month: Int) = prefs.edit().putInt("money_told_$id", month).apply()

    /** Tree Uri of the automatic backup folder, null while it is off. */
    var backupFolder: String?
        get() = prefs.getString("backup_folder", null)
        set(v) { prefs.edit().putString("backup_folder", v).apply() }

    /** Names of the files in that folder written by this install; null if written before they were tracked. */
    var backupFiles: Set<String>?
        get() = prefs.getStringSet("backup_files", null)?.toSet()
        set(v) { prefs.edit().putStringSet("backup_files", v).apply() }

    /** Forgets which money and limit notices were sent, so restored reminders and limits announce again. */
    private fun forgetNotices() {
        val e = prefs.edit()
        prefs.all.keys.filter { it.startsWith("money_told_") || it.startsWith("limit_alert_") }.forEach { e.remove(it) }
        e.apply()
    }

    /** Epoch ms of the last automatic backup, 0 if none. */
    var backupSuccess: Long
        get() = prefs.getLong("backup_success", 0)
        set(v) { prefs.edit().putLong("backup_success", v).apply() }

    /** Epoch day the automatic backup started failing, 0 while it works. */
    var backupFailingSince: Long
        get() = prefs.getLong("backup_failing_since", 0)
        set(v) { prefs.edit().putLong("backup_failing_since", v).apply() }

    var backupError: String
        get() = prefs.getString("backup_error", "").orEmpty()
        set(v) { prefs.edit().putString("backup_error", v).apply() }

    /** The notice for the current failing spell has been sent. */
    var backupWarned: Boolean
        get() = prefs.getBoolean("backup_warned", false)
        set(v) { prefs.edit().putBoolean("backup_warned", v).apply() }

    fun init(ctx: Context) {
        if (::db.isInitialized) return
        app = ctx.applicationContext
        db = Room.databaseBuilder(app, AppDatabase::class.java, "daygroups.db").addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9, MIGRATION_9_10, MIGRATION_10_11, MIGRATION_11_12).build()
        prefs = app.getSharedPreferences("daygroups", Context.MODE_PRIVATE)
        com.daygroups.app.util.Fmt.currency = prefs.getString("currency", "EGP") ?: "EGP"
    }

    fun setCurrency(code: String) {
        prefs.edit().putString("currency", code).apply()
        com.daygroups.app.util.Fmt.currency = code
    }

    /** Routine reminder of a slot, in minutes after midnight. */
    fun reminderTime(slot: Int): Int = prefs.getInt("reminder_time_$slot", intArrayOf(570, 930, 1380)[slot])

    fun reminderOn(slot: Int): Boolean = prefs.getBoolean("reminder_on_$slot", true)

    /** Epoch ms of the slot reminder waiting to be delivered, 0 if none. */
    fun reminderArmed(slot: Int): Long = prefs.getLong("reminder_armed_$slot", 0)

    fun setReminderArmed(slot: Int, at: Long) = prefs.edit().putLong("reminder_armed_$slot", at).apply()

    fun setReminder(slot: Int, on: Boolean, minutes: Int) {
        prefs.edit().putBoolean("reminder_on_$slot", on).putInt("reminder_time_$slot", minutes).apply()
        setReminderArmed(slot, 0) // the old time must not fire late
        Reminders.rescheduleAll(app)
    }

    /** Days (bit0 = Mon) on which only one group may ring at a time; see [Schedule.suppressedDays]. */
    val exclusiveDays: Int
        // Falls back to the old all-or-nothing flag so existing installs keep their setting.
        get() = prefs.getInt("exclusive_days", if (prefs.getBoolean("exclusive", false)) Schedule.ALL_DAYS else 0)

    /** Home list layout: false = one flat list, true = grouped under Mon..Sun headers. */
    var groupByDay: Boolean
        get() = prefs.getBoolean("group_by_day", false)
        set(v) { prefs.edit().putBoolean("group_by_day", v).apply() }

    private fun storedTimers(): List<Timer> {
        val list = Timers.parse(prefs.getString("timers", "").orEmpty())
        val shift = TimerGuard.clockShift(app)
        if (shift == 0L) return list
        return Timers.shift(list, shift).also { prefs.edit().putString("timers", Timers.format(it)).apply() }
    }

    private fun saveTimers(list: List<Timer>) =
        prefs.edit().putString("timers", Timers.format(Timers.keep(list, System.currentTimeMillis()))).apply()

    /** Running and paused timers. */
    fun timers(): List<Timer> = Timers.live(storedTimers(), System.currentTimeMillis())

    fun showTimers() = timers().forEach { TimerNotifications.show(app, it) }

    fun startTimer(seconds: Int, name: String = ""): Long {
        val id = TIMER_BASE + prefs.getLong("timer_seq", 0L) + 1
        val ms = seconds * 1000L
        val t = Timer(id, System.currentTimeMillis() + ms, total = ms, name = name)
        prefs.edit().putLong("timer_seq", id - TIMER_BASE).apply()
        saveTimers(storedTimers() + t)
        AlarmScheduler.scheduleAt(app, id, t.end)
        TimerNotifications.show(app, t)
        return id
    }

    /** Does nothing once the timer has ended: a late tap must not bring it back. */
    private fun changeTimer(id: Long, change: (Timer, Long) -> Timer) {
        val now = System.currentTimeMillis()
        val new = change(timers().find { it.id == id } ?: return, now)
        saveTimers(storedTimers().map { if (it.id == id) new else it })
        if (new.paused) AlarmScheduler.cancel(app, id) else AlarmScheduler.scheduleAt(app, id, new.end)
        TimerNotifications.show(app, new)
    }

    fun pauseTimer(id: Long) = changeTimer(id) { t, now -> t.pause(now) }

    fun resumeTimer(id: Long) = changeTimer(id) { t, now -> t.resume(now) }

    fun addMinute(id: Long, minutes: Int = 1) = changeTimer(id) { t, _ -> t.plus(minutes * 60_000L) }

    fun restartTimer(id: Long) = changeTimer(id) { t, now ->
        if (t.total <= 0) t
        else if (t.paused) t.copy(left = t.total, end = 0)
        else t.copy(end = now + t.total, left = 0)
    }

    fun restoreTimer(t: Timer, remainingMs: Long? = null) {
        val now = System.currentTimeMillis()
        val restored = if (t.paused) {
            t
        } else {
            val rem = remainingMs ?: t.remaining(now)
            if (rem <= 0L) return
            t.copy(end = now + rem, left = 0)
        }
        saveTimers(storedTimers().filter { it.id != restored.id } + restored)
        if (restored.paused) AlarmScheduler.cancel(app, restored.id) else AlarmScheduler.scheduleAt(app, restored.id, restored.end)
        TimerNotifications.show(app, restored)
    }

    fun cancelTimer(id: Long) {
        TimerNotifications.cancel(app, id)
        if (timers().none { it.id == id }) return
        saveTimers(storedTimers().filter { it.id != id })
        AlarmScheduler.cancel(app, id)
    }

    /** User-saved timers. */
    var timerPresets: List<Preset>
        get() = Timers.parsePresets(prefs.getString("timer_presets", "").orEmpty())
        set(v) { prefs.edit().putString("timer_presets", Timers.formatPresets(v)).apply() }

    // ---- snooze persistence -------------------------------------------------------------------

    private fun saveSnoozedAlarms(list: List<Pair<Long, Long>>) {
        prefs.edit().putString("snoozed_alarms", list.joinToString(";") { "${it.first},${it.second}" }).apply()
    }

    fun snoozedAlarms(): List<Pair<Long, Long>> {
        val now = System.currentTimeMillis()
        return prefs.getString("snoozed_alarms", "").orEmpty()
            .split(';')
            .mapNotNull { entry ->
                val parts = entry.split(',')
                if (parts.size != 2) return@mapNotNull null
                val id = parts[0].toLongOrNull() ?: return@mapNotNull null
                val triggerMs = parts[1].toLongOrNull() ?: return@mapNotNull null
                if (triggerMs > now) id to triggerMs else null
            }
    }

    fun addSnooze(id: Long, triggerMs: Long) {
        saveSnoozedAlarms(snoozedAlarms().filter { it.first != id } + (id to triggerMs))
    }

    fun removeSnooze(id: Long) {
        val raw = prefs.getString("snoozed_alarms", "").orEmpty()
        if (raw.isEmpty()) return
        saveSnoozedAlarms(snoozedAlarms().filter { it.first != id })
    }

    // ---- today-only preset override -----------------------------------------------------------

    fun todayOverride(today: LocalDate = LocalDate.now()): Pair<LocalDate, Long>? {
        val day = prefs.getLong("today_override_day", Long.MIN_VALUE)
        val id = prefs.getLong("today_override_id", 0L)
        return if (day == today.toEpochDay() && id > 0L) today to id else null
    }

    /** The override scheduling needs: today's, or yesterday's, whose after-midnight alarms are still to ring. */
    fun scheduleOverride(today: LocalDate = LocalDate.now()): Pair<LocalDate, Long>? =
        todayOverride(today) ?: todayOverride(today.minusDays(1))

    /** Puts a running timer's end at [end], after the clock was changed. */
    fun moveTimer(id: Long, end: Long) =
        saveTimers(storedTimers().map { if (it.id == id && !it.paused) it.copy(end = end) else it })

    suspend fun setTodayOverride(groupId: Long?, today: LocalDate = LocalDate.now()) {
        if (groupId != null) {
            dao.setGroupEnabled(groupId, true)
            prefs.edit()
                .putLong("today_override_day", today.toEpochDay())
                .putLong("today_override_id", groupId)
                .apply()
        } else {
            prefs.edit()
                .remove("today_override_day")
                .remove("today_override_id")
                .apply()
        }
        afterChange()
    }

    /** Puts back which group was the only one to ring, and [group] switched as it was before it was picked. */
    suspend fun restoreOverride(previous: Pair<LocalDate, Long>?, group: GroupEntity?) {
        prefs.edit().apply {
            if (previous == null) remove("today_override_day").remove("today_override_id")
            else putLong("today_override_day", previous.first.toEpochDay()).putLong("today_override_id", previous.second)
        }.apply()
        if (group != null) dao.setGroupEnabled(group.id, group.enabled)
        afterChange()
    }

    suspend fun setExclusiveDays(mask: Int) {
        prefs.edit().putInt("exclusive_days", mask and Schedule.ALL_DAYS).apply()
        afterChange()
    }

    /**
     * In the context of a change that somebody is waiting for: what only follows from the change (widgets, notices)
     * then runs right after it in [followScope] instead of holding the answer back. Alarms are armed before it.
     */
    internal object AnswerFirst : CoroutineContext.Element, CoroutineContext.Key<AnswerFirst> {
        override val key: CoroutineContext.Key<*> get() = this
    }

    private val followScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val followTurn = Mutex()
    private val owed: MutableSet<String> = ConcurrentHashMap.newKeySet()
    /** How long the next one waits for one that does not come to an end; that one is left running. */
    internal var followPatience = 15_000L

    /** Runs [block] now, or soon under [AnswerFirst]. One that has not begun yet stands for all of its [name]. */
    internal suspend fun followUp(name: String, block: suspend () -> Unit) {
        if (coroutineContext[AnswerFirst] == null) return block()
        if (owed.add(name)) followScope.launch {
            followTurn.withLock {
                owed.remove(name) // first, so that a change made from here on gets a run of its own
                val job = followScope.launch { block() }
                withTimeoutOrNull(followPatience) { job.join() } // a stuck widget must not keep later alarms from being armed
            }
        }
    }

    /** Waits until nothing is owed any more. */
    internal suspend fun followedUp() {
        while (owed.isNotEmpty()) delay(5)
        followTurn.withLock { }
    }

    /** The name of every setting that changes, whoever changed it. */
    internal val settingChanges: Flow<String?> = callbackFlow {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key -> trySend(key) }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        awaitClose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }

    /** Reschedule every alarm, refresh widget and Quick Settings tile. Call after any change. */
    suspend fun afterChange(booted: Boolean = false, backup: Boolean = true) {
        // Not left to followUp when somebody is waiting: the process may die once it has the answer, and a saved alarm must be armed.
        val armed = coroutineContext[AnswerFirst] != null && try {
            AlarmScheduler.rescheduleAll(app, booted)
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("Ledger", "arming", e) // the change is saved, so it is not refused; the follow-up tries again
            false
        }
        followUp("change $booted $backup $armed") { catchUp(booted, backup, arm = !armed) }
    }

    private suspend fun catchUp(booted: Boolean, backup: Boolean, arm: Boolean) {
        if (arm) AlarmScheduler.rescheduleAll(app, booted)
        PlaceWatch.sync(app)
        DayGroupsWidget.update(app)
        TodayWidget.update(app)
        DayGroupsTile.refresh(app)
        RoutineRepo.settle()
        Reminders.postLowStock(app)
        MoneyDue.post(app) // before re-arming, so a late 10:00 alarm cannot be pushed past
        Reminders.rescheduleAll(app)
        BudgetAlerts.post(app)
        if (backup) AutoBackup.run(app) // does nothing unless today's is still owed
    }

    suspend fun activeNames(): String? =
        dao.groups().filter { it.enabled }.joinToString(" + ") { it.name }.ifEmpty { null }

    // ---- groups -------------------------------------------------------------------------------

    suspend fun setGroupEnabled(id: Long, on: Boolean) {
        if (on) dao.activateGroup(id, System.currentTimeMillis()) else dao.setGroupEnabled(id, false)
        afterChange()
    }

    /** Puts a group's switch back as in [before]; when it was switched on decides who wins an exclusive day. */
    suspend fun restoreSwitch(before: GroupEntity) {
        dao.group(before.id)?.let { dao.updateGroup(it.copy(enabled = before.enabled, activatedAt = before.activatedAt)) }
        afterChange()
    }

    /** Widget / tile action: make the next group (in list order) the only active one. */
    suspend fun cycleActiveGroup(): String? {
        val gs = dao.groups()
        if (gs.isEmpty()) return null
        val cur = gs.indexOfFirst { it.enabled }
        val next = gs[(cur + 1) % gs.size]
        dao.activateGroup(next.id, System.currentTimeMillis())
        dao.disableOthers(next.id)
        afterChange()
        return next.name
    }

    private suspend fun nextOrder() = (dao.groups().maxOfOrNull { it.sortOrder } ?: -1) + 1

    suspend fun saveGroup(g: GroupEntity): Long {
        val id = if (g.id == 0L) {
            dao.insertGroup(g.copy(sortOrder = nextOrder(), activatedAt = System.currentTimeMillis()))
        } else {
            dao.updateGroup(g)
            g.id
        }
        afterChange()
        return id
    }

    /** Moves the group and its alarms to the trash (restorable for [TRASH_DAYS] days). */
    suspend fun deleteGroup(g: GroupEntity) {
        dao.alarmsOf(g.id).forEach {
            AlarmScheduler.cancel(app, it.id)
            removeSnooze(it.id)
            AlarmService.cancelSnoozeNotification(app, it.id)
        }
        val t = System.currentTimeMillis()
        db.withTransaction {
            dao.trashAlarmsOf(g.id, t)
            dao.trashGroup(g.id, t)
        }
        afterChange()
    }

    /**
     * Brings a trashed group back, switched off so it cannot clash with the active preset. An Undo passes the group as
     * it was [before] the delete, and gets it back switched as it was.
     */
    suspend fun restoreGroup(id: Long, before: GroupEntity? = null) {
        db.withTransaction {
            val t = dao.group(id)?.deletedAt ?: return@withTransaction
            dao.untrashAlarmsOf(id, t)
            dao.untrashGroup(id)
            if (before != null) dao.group(id)?.let { dao.updateGroup(it.copy(enabled = before.enabled, activatedAt = before.activatedAt)) }
        }
        afterChange()
    }

    suspend fun duplicateGroup(id: Long) {
        db.withTransaction {
            val g = dao.group(id) ?: return@withTransaction
            val newId = dao.insertGroup(g.copy(id = 0, name = g.name + " (copy)", enabled = false, sortOrder = nextOrder(), activatedAt = 0))
            dao.insertAlarms(dao.alarmsOf(id).map { it.copy(id = 0, groupId = newId) })
        }
        afterChange()
    }

    suspend fun reorderGroup(id: Long, up: Boolean) {
        db.withTransaction {
            val list = dao.groups().toMutableList()
            val idx = list.indexOfFirst { it.id == id }
            if (idx < 0) return@withTransaction
            val target = if (up) idx - 1 else idx + 1
            if (target !in list.indices) return@withTransaction
            val moved = list[idx]
            list[idx] = list[target]
            list[target] = moved
            list.forEachIndexed { index, g ->
                if (g.sortOrder != index) dao.updateGroup(g.copy(sortOrder = index))
            }
        }
        afterChange()
    }

    suspend fun shiftGroupToday(groupId: Long, deltaMinutes: Int) {
        if (!tryShiftToday(groupId, deltaMinutes)) toast("Not shifted: an alarm would move to a time already past and not ring.")
    }

    /** False, and nothing changed, if an alarm would move into the past and not ring. */
    suspend fun tryShiftToday(groupId: Long, deltaMinutes: Int): Boolean {
        val g = dao.group(groupId) ?: return true
        val today = LocalDate.now().toEpochDay()
        val current = if (g.shiftEpochDay == today) g.shiftMinutes else 0
        val next = if (deltaMinutes == 0) 0 else current + deltaMinutes
        val sup = Schedule.suppressedDays(dao.groups(), exclusiveDays)[g.id] ?: 0
        if (Schedule.shiftLosesRing(g, dao.alarmsOf(groupId), next - current, LocalDateTime.now(), sup, scheduleOverride())) return false
        dao.updateGroup(
            g.copy(
                shiftMinutes = next,
                shiftEpochDay = if (next == 0) null else today
            )
        )
        afterChange()
        return true
    }

    /** Puts back how far a group was shifted today. */
    suspend fun restoreShift(before: GroupEntity) {
        dao.group(before.id)?.let { dao.updateGroup(it.copy(shiftMinutes = before.shiftMinutes, shiftEpochDay = before.shiftEpochDay)) }
        afterChange()
    }

    private fun toast(text: String) = android.widget.Toast.makeText(app, text, android.widget.Toast.LENGTH_LONG).show()

    suspend fun shiftGroupPermanent(groupId: Long, deltaMinutes: Int) {
        if (dao.alarmsOf(groupId).any { !Schedule.canShiftPermanent(it, deltaMinutes) }) {
            toast("Not shifted: an alarm would cross into another day. Change that one by hand.")
            return
        }
        db.withTransaction {
            val g = dao.group(groupId) ?: return@withTransaction
            for (a in dao.alarmsOf(groupId)) {
                dao.updateAlarm(Schedule.shiftAlarmPermanent(a, deltaMinutes))
            }
            if (g.shiftMinutes != 0 || g.shiftEpochDay != null) {
                dao.updateGroup(g.copy(shiftMinutes = 0, shiftEpochDay = null))
            }
        }
        afterChange()
    }

    // ---- alarms -------------------------------------------------------------------------------

    /** Returns its id. */
    suspend fun saveAlarm(a: AlarmEntity): Long {
        val id = if (a.id == 0L) dao.insertAlarm(a) else a.id.also { dao.updateAlarm(a) }
        afterChange()
        return id
    }

    /**
     * Skips only the next ring of an alarm; false clears a pending skip. There is room for one skip per alarm, so while
     * one is pending another changes nothing: it must not bring back the first.
     */
    suspend fun setSkipNext(a: AlarmEntity, skip: Boolean) {
        val g = dao.group(a.groupId) ?: return
        val groups = dao.groups()
        val sup = Schedule.suppressedDays(groups, exclusiveDays)[g.id] ?: 0
        val override = scheduleOverride()?.takeIf { (_, id) -> groups.any { it.id == id && it.enabled } }
        val t = if (skip) {
            val stored = dao.alarm(a.id) ?: return
            val now = LocalDateTime.now()
            if (Schedule.pendingSkip(g, stored, now, sup, override) != null) return
            Schedule.nextOccurrence(g, stored, now, sup, override)
        } else null
        dao.setSkip(a.id, t?.let { Schedule.epochSecond(it) })
        afterChange()
    }

    /** Skips every alarm of the group that would still ring today. */
    suspend fun skipGroupToday(groupId: Long): Map<Long, Long?> {
        val g = dao.group(groupId) ?: return emptyMap()
        val before = dao.alarmsOf(groupId).associate { it.id to it.skipTrigger }
        val now = LocalDateTime.now()
        val groups = dao.groups()
        val sup = Schedule.suppressedDays(groups, exclusiveDays)[g.id] ?: 0
        val override = scheduleOverride(now.toLocalDate())?.takeIf { (_, id) -> groups.any { it.id == id && it.enabled } }
        for (a in dao.alarmsOf(groupId)) {
            val t = Schedule.nextTrigger(g, a, now, sup, override) ?: continue
            if (a.enabled && t.toLocalDate() == now.toLocalDate()) dao.setSkip(a.id, Schedule.epochSecond(t))
        }
        val after = dao.alarmsOf(groupId).associate { it.id to it.skipTrigger }
        afterChange()
        return Restore.changed(before, after)
    }

    /** Puts back the skip marks that [skipGroupToday] returned. */
    suspend fun restoreSkips(previous: Map<Long, Long?>) {
        previous.forEach { (id, t) -> dao.setSkip(id, t) }
        afterChange()
    }

    /** Makes [groupId] the one that rings today, turning today's weekday exclusive if it was not. */
    suspend fun swapToday(groupId: Long, todayBit: Int) {
        if ((exclusiveDays and todayBit) == 0) prefs.edit().putInt("exclusive_days", exclusiveDays or todayBit).apply()
        dao.activateGroup(groupId, System.currentTimeMillis())
        afterChange()
    }

    suspend fun setAlarmEnabled(id: Long, on: Boolean) {
        dao.setAlarmEnabled(id, on)
        afterChange()
    }

    suspend fun deleteAlarm(a: AlarmEntity) {
        AlarmScheduler.cancel(app, a.id)
        removeSnooze(a.id)
        AlarmService.cancelSnoozeNotification(app, a.id)
        dao.trashAlarm(a.id, System.currentTimeMillis())
        afterChange()
    }

    suspend fun restoreAlarm(id: Long) {
        dao.untrashAlarm(id)
        afterChange()
    }

    // ---- place alarms -------------------------------------------------------------------------

    suspend fun savePlace(p: PlaceAlarm): PlaceAlarm {
        if (p.id != 0L) dropPlaceRing(p.id) // an old ring or snooze must not follow the new place
        val saved = PlaceStore.save(app, p)
        PlaceWatch.sync(app)
        afterChange()
        return saved
    }

    suspend fun deletePlace(id: Long) {
        dropPlaceRing(id)
        PlaceStore.remove(app, id)
        PlaceWatch.sync(app)
        afterChange()
    }

    private fun dropPlaceRing(id: Long) {
        AlarmScheduler.cancel(app, id)
        removeSnooze(id)
        AlarmService.cancelSnoozeNotification(app, id)
    }

    // ---- one-day alarms -----------------------------------------------------------------------

    /**
     * Adds (id 0) or changes a one-day alarm and returns it. It is set for the next time [hour]:[minute] comes round,
     * except that changing only the label of one still waiting to ring leaves its timing alone.
     */
    suspend fun saveDayAlarm(id: Long, hour: Int, minute: Int, label: String): DayAlarmEntity {
        val saved = DayAlarmRunner.locked {
            val old = if (id == 0L) null else dao.dayAlarm(id)
            val now = System.currentTimeMillis()
            val zone = ZoneId.systemDefault()
            if (old != null && old.hour == hour && old.minute == minute && (DayAlarms.due(old, zone) ?: 0) > now) {
                old.copy(label = label).also { dao.updateDayAlarm(it) }
            } else {
                val new = DayAlarms.scheduled(
                    DayAlarmEntity(id = old?.id ?: 0, hour = hour, minute = minute, label = label, day = 0, setAt = now), now, zone
                )
                if (old == null) new.copy(id = dao.insertDayAlarm(new)) else new.also { dao.updateDayAlarm(it); dropSnooze(it.id) }
            }
        }
        afterChange()
        return saved
    }

    /** Undoes an edit: the alarm exactly as it was, unless it has been deleted for good since. */
    suspend fun putBackDayAlarm(a: DayAlarmEntity) {
        DayAlarmRunner.locked {
            dropSnooze(a.id)
            dao.updateDayAlarm(a)
        }
        afterChange()
    }

    fun dropSnooze(rowId: Long) = callOffSnooze(DayAlarms.pseudoId(rowId))

    /** The snoozed ring of [id] will not come; its regular ones still do. */
    fun callOffSnooze(id: Long) {
        removeSnooze(id)
        AlarmScheduler.cancelSnooze(app, id)
        AlarmService.cancelSnoozeNotification(app, id)
    }

    suspend fun deleteDayAlarm(id: Long) {
        DayAlarmRunner.locked {
            val a = dao.dayAlarm(id) ?: return@locked
            AlarmScheduler.cancel(app, DayAlarms.pseudoId(id))
            dropSnooze(id)
            dao.updateDayAlarm(a.copy(deletedAt = System.currentTimeMillis()))
        }
        afterChange()
    }

    suspend fun restoreDayAlarm(id: Long) {
        DayAlarmRunner.locked {
            val a = dao.dayAlarm(id) ?: return@locked
            dao.updateDayAlarm(DayAlarms.restored(a, System.currentTimeMillis(), ZoneId.systemDefault()))
        }
        afterChange()
    }

    suspend fun deleteDayAlarmForever(id: Long) = dao.hardDeleteDayAlarm(id)

    // ---- trash --------------------------------------------------------------------------------

    suspend fun deleteForever(group: GroupEntity?, alarm: AlarmEntity?) = db.withTransaction {
        group?.let { dao.hardDeleteGroup(it.id) }
        alarm?.let { dao.hardDeleteAlarm(it.id) }
        Unit
    }

    suspend fun emptyTrash() = db.withTransaction {
        dao.emptyTrashAlarms()
        dao.emptyTrashGroups()
        dao.emptyTrashDayAlarms()
    }

    suspend fun purgeTrash() = db.withTransaction {
        val cutoff = System.currentTimeMillis() - TRASH_DAYS * 86_400_000L
        dao.purgeAlarms(cutoff)
        dao.purgeGroups(cutoff)
        dao.purgeDayAlarms(cutoff)
    }

    // ---- export / import ----------------------------------------------------------------------

    private fun alarmJson(a: AlarmEntity) =
        JSONObject().put("hour", a.hour).put("minute", a.minute).put("nextDay", a.nextDay)
            .put("label", a.label).put("enabled", a.enabled).put("soundUri", a.soundUri ?: JSONObject.NULL)
            .put("vibration", a.vibration ?: JSONObject.NULL).put("snoozeMinutes", a.snoozeMinutes).put("recurrence", a.recurrence)
            .put("customDaysMask", a.customDaysMask).put("oneTimeEpochDay", a.oneTimeEpochDay ?: JSONObject.NULL)
            .put("skipTrigger", a.skipTrigger ?: JSONObject.NULL).put("deletedAt", a.deletedAt ?: JSONObject.NULL)

    /** [trashed] alarms go in a list of their own, which older builds ignore instead of bringing them back to life. */
    private fun groupJson(g: GroupEntity, live: List<AlarmEntity>, trashed: List<AlarmEntity>) =
        JSONObject().put("name", g.name).put("description", g.description).put("enabled", g.enabled)
            .put("activatedAt", g.activatedAt).put("alwaysActive", g.alwaysActive).put("startEpochDay", g.startEpochDay ?: JSONObject.NULL)
            .put("endEpochDay", g.endEpochDay ?: JSONObject.NULL).put("daysMask", g.daysMask)
            .put("soundUri", g.soundUri ?: JSONObject.NULL).put("vibration", g.vibration)
            .put("shiftMinutes", g.shiftMinutes).put("shiftEpochDay", g.shiftEpochDay ?: JSONObject.NULL)
            .put("deletedAt", g.deletedAt ?: JSONObject.NULL)
            .put("alarms", JSONArray().also { a -> live.forEach { a.put(alarmJson(it)) } })
            .put("trashedAlarms", JSONArray().also { a -> trashed.forEach { a.put(alarmJson(it)) } })

    private fun settingsJson() = JSONObject()
        .put("currency", Fmt.currency).put("groupByDay", groupByDay).put("budgetHidden", budgetHidden)
        .put("productSort", productSort).put("productStatus", productStatus).put("productCategory", productCategory ?: JSONObject.NULL)
        .put("timerPresets", Timers.formatPresets(timerPresets))
        .put("reminders", JSONArray().also { a -> (0..2).forEach { a.put(JSONObject().put("on", reminderOn(it)).put("minutes", reminderTime(it))) } })

    private fun applySettings(s: JSONObject) {
        val currency = s.optString("currency")
        if (currency in Fmt.CURRENCIES) setCurrency(currency)
        groupByDay = s.optBoolean("groupByDay", groupByDay)
        budgetHidden = s.optBoolean("budgetHidden", budgetHidden)
        productSort = s.optString("productSort", productSort)
        productStatus = s.optString("productStatus", productStatus)
        productCategory = if (s.isNull("productCategory")) null else s.optString("productCategory")
        if (s.has("timerPresets")) timerPresets = Timers.parsePresets(s.optString("timerPresets"))
        val slots = s.optJSONArray("reminders") ?: return
        for (i in 0 until minOf(slots.length(), 3)) {
            val o = slots.optJSONObject(i) ?: continue
            setReminder(i, o.optBoolean("on", reminderOn(i)), o.optInt("minutes", reminderTime(i)).coerceIn(0, 24 * 60 - 1))
        }
    }

    /** One snapshot: everything is read inside one transaction. */
    suspend fun exportJson(): String = db.withTransaction {
        val byGroup = dao.alarms().groupBy { it.groupId }
        val trashed = dao.trashedAlarms().groupBy { it.groupId }
        fun json(g: GroupEntity) = groupJson(g, byGroup[g.id].orEmpty(), trashed[g.id].orEmpty())
        val root = JSONObject().put("app", "daygroups").put("version", BACKUP_VERSION).put("exclusiveDays", exclusiveDays)
            .put("groups", JSONArray().also { a -> dao.groups().forEach { a.put(json(it)) } })
            .put("trashedGroups", JSONArray().also { a -> dao.trashedGroups().forEach { a.put(json(it)) } })
            .put("dayAlarms", DayAlarms.toJson(dao.dayAlarms()))
            .put("settings", settingsJson())
        RoutineRepo.exportInto(root)
        BudgetRepo.exportInto(root)
        root.put("rang", com.daygroups.app.alarm.RangLog.export(context))
        root.put("places", PlaceAlarms.toJson(PlaceStore.all(context)))
        root.toString(2)
    }

    /** Nothing of the user's is here yet, as on a fresh install. */
    suspend fun isEmpty(): Boolean = db.withTransaction {
        dao.groupCount() == 0 && dao.dayAlarms().isEmpty() && db.budget().entries().isEmpty() && db.budget().reminders().isEmpty() &&
            db.routine().products().isEmpty() && db.routine().purchases().isEmpty() &&
            db.budget().accounts().let { it.isEmpty() || it.toSet() == Budget.DEFAULT_ACCOUNTS.toSet() } &&
            db.budget().categories().all { it.monthLimit == 0 && it.name in Budget.DEFAULT_CATEGORIES }
    }

    suspend fun hasBudgetEntries(): Boolean = database.budget().entries().isNotEmpty()

    private fun JSONObject.longOrNull(key: String): Long? = if (isNull(key)) null else getLong(key)

    private fun JSONObject.dayOrNull(key: String): Long? = longOrNull(key)?.takeIf { it in 0..Restore.MAX_DAY }

    private fun JSONObject.objects(key: String): List<JSONObject> =
        optJSONArray(key)?.let { a -> (0 until a.length()).map { a.getJSONObject(it) } }.orEmpty()

    private fun readGroup(o: JSONObject) = GroupEntity(
        name = o.getString("name"), description = o.optString("description"),
        enabled = o.optBoolean("enabled", false), alwaysActive = o.optBoolean("alwaysActive", true),
        startEpochDay = o.dayOrNull("startEpochDay"), endEpochDay = o.dayOrNull("endEpochDay"),
        daysMask = o.optInt("daysMask") and Schedule.ALL_DAYS,
        soundUri = if (o.isNull("soundUri")) null else o.getString("soundUri"),
        vibration = o.optInt("vibration").coerceIn(0, 2),
        shiftMinutes = o.optInt("shiftMinutes").coerceIn(-24 * 60, 24 * 60), shiftEpochDay = o.dayOrNull("shiftEpochDay"),
        // Old (v1) backups have no stamp: treat an enabled group as just switched on.
        activatedAt = o.optLong("activatedAt", if (o.optBoolean("enabled", false)) System.currentTimeMillis() else 0),
        deletedAt = o.longOrNull("deletedAt")
    )

    private fun readAlarm(a: JSONObject) = AlarmEntity(
        groupId = 0, hour = a.getInt("hour").coerceIn(0, 23), minute = a.getInt("minute").coerceIn(0, 59),
        nextDay = a.optBoolean("nextDay"), label = a.optString("label"), enabled = a.optBoolean("enabled", true),
        soundUri = if (a.isNull("soundUri")) null else a.getString("soundUri"),
        vibration = if (a.isNull("vibration")) null else a.getInt("vibration"),
        snoozeMinutes = a.optInt("snoozeMinutes", 10).coerceAtLeast(1),
        recurrence = a.optInt("recurrence").coerceIn(0, 2),
        customDaysMask = a.optInt("customDaysMask") and Schedule.ALL_DAYS,
        oneTimeEpochDay = a.dayOrNull("oneTimeEpochDay"),
        skipTrigger = a.longOrNull("skipTrigger"), deletedAt = a.longOrNull("deletedAt")
    )

    /** Adds the groups of a backup that are not here already; returns how many live ones. Run inside a transaction. */
    private suspend fun importGroups(root: JSONObject): Int {
        val here = dao.groups()
        val present = here.map { Restore.groupKey(it, dao.alarmsOf(it.id)) }.toMutableList()
        val trashedHere = dao.trashedGroups().map { it.name to it.deletedAt }.toSet()
        var added = 0
        for (o in root.objects("groups") + root.objects("trashedGroups")) {
            val g = readGroup(o)
            val alarms = (o.objects("alarms") + o.objects("trashedAlarms")).map(::readAlarm)
            if (g.deletedAt == null) {
                // Matched one to one, so namesakes inside the backup are all kept.
                if (present.remove(Restore.groupKey(g, alarms.filter { it.deletedAt == null }))) continue
                added++
            } else if ((g.name to g.deletedAt) in trashedHere) continue
            // Next to groups already here, imported ones arrive switched off, so none can take over from them.
            val off = here.isNotEmpty() || g.deletedAt != null
            val gid = dao.insertGroup(
                g.copy(sortOrder = nextOrder(), enabled = g.enabled && !off, activatedAt = if (off) 0 else g.activatedAt)
            )
            dao.insertAlarms(alarms.map { it.copy(groupId = gid) })
        }
        return added
    }

    /**
     * Merges a backup into the current data (nothing is overwritten unless [replaceBudget] is true). Returns how many
     * groups, products and budget entries were added; -1 entries means the budget was left out because this phone already has one.
     */
    suspend fun importJson(text: String, replaceBudget: Boolean = false): Triple<Int, Int, Int> {
        val root = JSONObject(text)
        require(root.optString("app") == "daygroups") { "Not a Ledger backup" }
        require(root.optInt("version", 1) <= BACKUP_VERSION) { "This backup was made by a newer version of Ledger. Update the app first" }
        root.getJSONArray("groups")
        val wasEmpty = isEmpty()
        val oldReminders = db.budget().reminders().map { it.id }
        val pictures = mutableListOf<java.io.File>()
        val obsolete = mutableListOf<java.io.File>()
        var groups = 0
        var entries = 0
        val products = try {
            db.withTransaction {
                groups = importGroups(root)
                DayAlarms.fromJson(root.optJSONArray("dayAlarms"), System.currentTimeMillis(), ZoneId.systemDefault()).let { incoming ->
                    val here = dao.dayAlarms().map { listOf(it.hour, it.minute, it.day, it.label) }.toMutableList()
                    incoming.filterNot { here.remove(listOf(it.hour, it.minute, it.day, it.label)) }.forEach { dao.insertDayAlarm(it) }
                }
                entries = BudgetRepo.importFrom(root, replaceBudget)
                RoutineRepo.importFrom(root, pictures, obsolete)
            }
        } catch (e: Throwable) {
            pictures.forEach { it.delete() }
            throw e
        }
        obsolete.forEach { it.delete() }
        // A fresh install gets the backup's exclusive days; an existing setting is never overwritten.
        if (exclusiveDays == 0 && root.has("exclusiveDays")) {
            prefs.edit().putInt("exclusive_days", root.getInt("exclusiveDays") and Schedule.ALL_DAYS).apply()
        }
        com.daygroups.app.alarm.RangLog.import(context, root.optJSONObject("rang"))
        val here = PlaceStore.all(context).map { Triple(it.label, it.lat, it.lon) }.toSet()
        PlaceAlarms.fromJson(root.optJSONArray("places"))
            .filter { Triple(it.label, it.lat, it.lon) !in here }
            .forEach { PlaceStore.save(context, it.copy(id = 0, waiting = true)) }
        val settings = root.optJSONObject("settings")
        // The other settings too; on a phone in use only the currency follows a replaced budget.
        if (settings != null && wasEmpty) applySettings(settings)
        else if (settings != null && replaceBudget) settings.optString("currency").let { if (it in Fmt.CURRENCIES) setCurrency(it) }
        val reminders = db.budget().reminders().map { it.id }
        if (replaceBudget) {
            forgetNotices()
            oldReminders.forEach { MoneyDue.cancel(app, it) } // an old notice must not log under a new reminder
        }
        reminders.filter { it !in oldReminders }.forEach { setReminderTold(it, 0) }
        afterChange()
        return Triple(groups, products, entries)
    }

    // ---- ringing ------------------------------------------------------------------------------

    suspend fun ringInfo(id: Long): RingInfo? {
        val is24 = DateFormat.is24HourFormat(app)
        if (id == TEST_ID) {
            val n = java.time.LocalTime.now()
            return RingInfo(TEST_ID, "Test alarm", "Ledger", Fmt.time(n.hour, n.minute, is24), null, true, 5)
        }
        if (id >= TIMER_BASE) {
            val n = java.time.LocalTime.now()
            val name = storedTimers().find { it.id == id }?.name.orEmpty()
            return RingInfo(id, name.ifEmpty { "Timer" }, "Time is up", Fmt.time(n.hour, n.minute, is24), null, true, 1)
        }
        if (PlaceAlarms.isPlace(id)) {
            val p = PlaceStore.get(app, id) ?: return null
            val n = java.time.LocalTime.now()
            return RingInfo(id, p.label.ifBlank { "You've arrived" }, PlaceAlarms.NAME, Fmt.time(n.hour, n.minute, is24), null, true, 5)
        }
        if (DayAlarms.isDayAlarm(id)) {
            val d = dao.dayAlarm(DayAlarms.rowId(id))?.takeIf { it.deletedAt == null } ?: return null
            return RingInfo(id, d.label.ifBlank { "Alarm" }, DayAlarms.NAME, Fmt.time(d.hour, d.minute, is24), null, true, 10)
        }
        val a = dao.alarm(id)?.takeIf { it.deletedAt == null } ?: return null
        val g = dao.group(a.groupId) ?: return null
        return RingInfo(
            alarmId = id,
            label = a.label.ifBlank { "Alarm" },
            groupName = g.name,
            timeText = Fmt.time(a.hour, a.minute, is24),
            soundUri = a.soundUri ?: g.soundUri,
            vibrate = (a.vibration ?: g.vibration) != VIB_OFF,
            snoozeMinutes = a.snoozeMinutes
        )
    }
}
