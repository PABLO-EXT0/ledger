package com.daygroups.app.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.text.format.DateFormat
import com.daygroups.app.Repo
import com.daygroups.app.domain.Armed
import com.daygroups.app.domain.DayAlarms
import com.daygroups.app.domain.PlaceAlarms
import com.daygroups.app.domain.Schedule
import com.daygroups.app.ui.MainActivity
import com.daygroups.app.util.Fmt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

object AlarmScheduler {
    const val ACTION_RING = "com.daygroups.app.RING"
    const val EXTRA_ID = "alarm_id"
    const val EXTRA_KIND = "kind"

    /** The three independent slots an id can be armed in. */
    const val REGULAR = "alarm"
    const val SNOOZED = "snooze"
    const val RECOVER = "recover"

    /** Only one reschedule may read and arm at a time, or an older one can undo a newer one. */
    private val mutex = Mutex()

    private fun am(ctx: Context) = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    private fun receiverIntent(ctx: Context, id: Long, slot: String): Intent =
        Intent(ctx, AlarmReceiver::class.java)
            .setAction(ACTION_RING)
            .setData(Uri.parse("daygroups://$slot/$id"))
            .putExtra(EXTRA_ID, id)
            .putExtra(EXTRA_KIND, slot)

    private fun code(id: Long, slot: String): Int = if (slot == SNOOZED) -id.toInt() - 1 else id.toInt()

    fun canExact(ctx: Context): Boolean = Build.VERSION.SDK_INT < 31 || am(ctx).canScheduleExactAlarms()

    /**
     * Hands one trigger to AlarmManager. setAlarmClock() is the most reliable API: it is exempt from Doze
     * restrictions and the system treats it as a user-visible alarm.
     */
    fun arm(ctx: Context, id: Long, triggerAtMillis: Long, slot: String) {
        val manager = am(ctx)
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val op = PendingIntent.getBroadcast(ctx, code(id, slot), receiverIntent(ctx, id, slot), flags)
        val show = PendingIntent.getActivity(ctx, 0, Intent(ctx, MainActivity::class.java), flags)
        try {
            if (canExact(ctx)) {
                manager.setAlarmClock(AlarmManager.AlarmClockInfo(triggerAtMillis, show), op)
            } else {
                manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, op)
            }
        } catch (e: SecurityException) {
            manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, op)
        }
    }

    /** Schedules one alarm and remembers it in device-protected storage. */
    fun scheduleAt(ctx: Context, id: Long, triggerAtMillis: Long, snooze: Boolean = false, details: Armed? = null) {
        val kind = if (snooze) Armed.SNOOZE else Armed.ALARM
        var info = details
        if (info == null && id >= Repo.TIMER_BASE && ArmedStore.unlocked(ctx)) {
            val name = runCatching { Repo.timers().find { it.id == id }?.name }.getOrNull().orEmpty()
            info = Armed(kind, id, triggerAtMillis, name.ifEmpty { "Timer" }, "Time is up", snoozeMinutes = 1)
        }
        // Stored first: a crash in between leaves something to catch up rather than nothing.
        ArmedStore.arm(ctx, kind, id, triggerAtMillis, info)
        arm(ctx, id, triggerAtMillis, if (snooze) SNOOZED else REGULAR)
    }

    private fun disarm(ctx: Context, id: Long, slot: String) {
        PendingIntent.getBroadcast(
            ctx, code(id, slot), receiverIntent(ctx, id, slot),
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )?.let { am(ctx).cancel(it); it.cancel() }
    }

    /** Cancels only the snoozed occurrence of an alarm. */
    fun cancelSnooze(ctx: Context, id: Long) {
        disarm(ctx, id, SNOOZED)
        ArmedStore.remove(ctx, id, Armed.SNOOZE)
    }

    /** Cancels everything of an id. */
    fun cancel(ctx: Context, id: Long) {
        for (slot in listOf(REGULAR, SNOOZED, RECOVER)) disarm(ctx, id, slot)
        ArmedStore.remove(ctx, id, Armed.ALARM, Armed.SNOOZE, Armed.RINGING)
    }

    /** Cancels a pending catch-up ring, once the ring it stood in for has been answered. */
    fun cancelRecover(ctx: Context, id: Long) = disarm(ctx, id, RECOVER)

    private fun cancelRegular(ctx: Context, id: Long) {
        disarm(ctx, id, REGULAR)
        ArmedStore.remove(ctx, id, Armed.ALARM)
    }

    private suspend fun details(ctx: Context, id: Long): Armed? {
        val i = runCatching { Repo.ringInfo(id) }.getOrNull() ?: return null
        return Armed(Armed.ALARM, id, 0, i.label, i.groupName, i.timeText, i.vibrate, i.snoozeMinutes, i.soundUri)
    }

    /** Arms the next occurrence of every enabled alarm; cancels the rest. Safe to call any time. */
    suspend fun rescheduleAll(ctx: Context, booted: Boolean = false) = withContext(Dispatchers.IO) {
        mutex.withLock {
            if (!ArmedStore.unlocked(ctx)) {
                AlarmRecovery.restoreLocked(ctx, booted)
            } else {
                Repo.init(ctx)
                rescheduleUnlocked(ctx, booted)
            }
        }
    }

    private suspend fun rescheduleUnlocked(ctx: Context, booted: Boolean) {
        replayLocked(ctx)
        correctClock(ctx)

        val groupList = Repo.dao.groups()
        val groups = groupList.associateBy { it.id }
        val alarms = Repo.dao.alarms()
        val live = alarms.filter { it.enabled && groups[it.groupId]?.enabled == true }.map { it.id }.toSet()
        val dayRows = Repo.dao.dayAlarms()
        val dayLive = dayRows.filter { !it.done }.map { DayAlarms.pseudoId(it.id) }.toSet()
        val dayAll = dayRows.map { DayAlarms.pseudoId(it.id) }.toSet()

        val places = PlaceStore.all(ctx).map { it.id }.toSet()

        // Nothing the database no longer backs may ever be caught up.
        for (e in ArmedStore.all(ctx)) {
            val valid = when {
                e.id == Repo.TEST_ID || e.id >= Repo.TIMER_BASE -> true
                DayAlarms.isDayAlarm(e.id) -> e.id in dayLive
                PlaceAlarms.isPlace(e.id) -> e.id in places
                else -> e.id in live
            }
            if (!valid) {
                disarm(ctx, e.id, if (e.kind == Armed.SNOOZE) SNOOZED else if (e.kind == Armed.ALARM) REGULAR else RECOVER)
                ArmedStore.remove(ctx, e.id, e.kind)
            }
        }
        val held = AlarmRecovery.catchUp(ctx, booted)

        val exclusive = Repo.exclusiveDays
        val sup = Schedule.suppressedDays(groupList, exclusive)
        val nowInstant = Instant.now()
        val zone = ZoneId.systemDefault()
        val now = LocalDateTime.ofInstant(nowInstant, zone)
        val override = Repo.scheduleOverride(now.toLocalDate())?.takeIf { (_, id) -> groups[id]?.enabled == true }
        for (a in alarms) {
            if (a.id in held) continue
            val g = groups[a.groupId]
            val t = if (g != null && a.id in live) {
                Schedule.nextTrigger(g, a, now, sup[g.id] ?: 0, override, nowInstant, zone)
            } else null
            if (g != null && t != null) {
                val at = t.atZone(zone).toInstant()
                val after = Schedule.nextTrigger(g, a, t, sup[g.id] ?: 0, override, at, zone)
                scheduleAt(
                    ctx, a.id, at.toEpochMilli(),
                    details = details(ctx, a.id)?.copy(
                        timeText = Fmt.time(t.hour, t.minute, DateFormat.is24HourFormat(ctx)),
                        after = after?.atZone(zone)?.toInstant()?.toEpochMilli() ?: 0
                    )
                )
            } else {
                cancelRegular(ctx, a.id)
            }
        }
        DayAlarmRunner.sweep(ctx, booted) // before the snoozes, which it may drop

        // On the main thread, like the notification buttons, so a cancel cannot land between the read and the arm.
        val valid = live + dayAll + places
        val snoozeDetails = Repo.snoozedAlarms().associate { it.first to details(ctx, it.first) }
        withContext(Dispatchers.Main) {
            for ((id, triggerMs) in Repo.snoozedAlarms()) {
                if (id != Repo.TEST_ID && id < Repo.TIMER_BASE && id !in valid) {
                    Repo.removeSnooze(id)
                    cancelSnooze(ctx, id)
                    AlarmService.cancelSnoozeNotification(ctx, id)
                } else {
                    scheduleAt(ctx, id, triggerMs, snooze = true, details = snoozeDetails[id])
                    AlarmService.showSnoozeNotification(ctx, id, triggerMs, snoozeDetails[id]?.label)
                }
            }
        }

        // Re-arm running timers and put their countdowns back (e.g. after reboot). Last, and guarded: a bad
        // timer entry must never stop the alarms above. On the main thread, like every button.
        try {
            withContext(Dispatchers.Main) {
                Repo.timers().forEach { if (!it.paused) scheduleAt(ctx, it.id, it.end) }
                Repo.showTimers()
            }
        } catch (e: Exception) {
            android.util.Log.e("Ledger", "timers", e)
        }
        AlarmNotices.exactHealth(ctx, !canExact(ctx) && ArmedStore.all(ctx).isNotEmpty())
    }

    /** Writes what was answered before the first unlock into the database. */
    private suspend fun replayLocked(ctx: Context) {
        val events = ArmedStore.events(ctx)
        for (e in events) {
            when (e.type) {
                "fired" -> DayAlarmRunner.replayFired(e.id, e.value)
                "snoozed" -> {
                    Repo.addSnooze(e.id, e.value)
                    DayAlarmRunner.snoozed(e.id, e.value)
                }
                "stopped" -> {
                    Repo.removeSnooze(e.id)
                    DayAlarmRunner.stopped(e.id)
                }
                "missed" -> DayAlarmRunner.missed(e.id)
            }
        }
        if (events.isNotEmpty()) ArmedStore.applied(ctx, events.size)
    }

    /** Snoozes and timers count time: if the clock was changed, move their wall time to match. */
    suspend fun correctClock(ctx: Context) {
        for (e in ArmedStore.all(ctx)) {
            val at = ArmedStore.corrected(ctx, e) ?: continue
            if (e.id >= Repo.TIMER_BASE && e.kind == Armed.ALARM) Repo.moveTimer(e.id, at)
            if (e.kind == Armed.SNOOZE) {
                Repo.addSnooze(e.id, at)
                DayAlarmRunner.snoozed(e.id, at)
            }
            scheduleAt(ctx, e.id, at, e.kind == Armed.SNOOZE)
        }
    }
}
