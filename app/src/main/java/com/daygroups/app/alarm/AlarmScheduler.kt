package com.daygroups.app.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import com.daygroups.app.Repo
import com.daygroups.app.domain.Schedule
import com.daygroups.app.ui.MainActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDateTime
import java.time.ZoneId

object AlarmScheduler {
    const val ACTION_RING = "com.daygroups.app.RING"
    const val EXTRA_ID = "alarm_id"

    private fun am(ctx: Context) = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    private fun receiverIntent(ctx: Context, id: Long, snooze: Boolean): Intent =
        Intent(ctx, AlarmReceiver::class.java)
            .setAction(ACTION_RING)
            .setData(Uri.parse("daygroups://${if (snooze) "snooze" else "alarm"}/$id"))
            .putExtra(EXTRA_ID, id)

    private fun code(id: Long, snooze: Boolean): Int = if (snooze) -id.toInt() - 1 else id.toInt()

    fun canExact(ctx: Context): Boolean = Build.VERSION.SDK_INT < 31 || am(ctx).canScheduleExactAlarms()

    /**
     * Schedules one alarm. setAlarmClock() is the most reliable API: it is exempt from Doze
     * restrictions and the system treats it as a user-visible alarm.
     */
    fun scheduleAt(ctx: Context, id: Long, triggerAtMillis: Long, snooze: Boolean = false) {
        val manager = am(ctx)
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val op = PendingIntent.getBroadcast(ctx, code(id, snooze), receiverIntent(ctx, id, snooze), flags)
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

    /** Cancels only the snoozed occurrence of an alarm. */
    fun cancelSnooze(ctx: Context, id: Long) {
        val manager = am(ctx)
        PendingIntent.getBroadcast(
            ctx, code(id, true), receiverIntent(ctx, id, true),
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )?.let { manager.cancel(it); it.cancel() }
    }

    /** Cancels both the regular and the snoozed occurrence of an alarm. */
    fun cancel(ctx: Context, id: Long) {
        val manager = am(ctx)
        for (snooze in listOf(false, true)) {
            PendingIntent.getBroadcast(
                ctx, code(id, snooze), receiverIntent(ctx, id, snooze),
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
            )?.let { manager.cancel(it); it.cancel() }
        }
    }

    /** Arms the next occurrence of every enabled alarm; cancels the rest. Safe to call any time. */
    suspend fun rescheduleAll(ctx: Context, booted: Boolean = false) = withContext(Dispatchers.IO) {
        if (booted) TimerGuard.reportMissed(ctx) // before anything below drops a lapsed snooze
        // Re-arm running timers and put their countdowns back (e.g. after reboot).
        // On the main thread, like every button, so a pause cannot land between the read and the arm.
        withContext(Dispatchers.Main) {
            Repo.timers().forEach { if (!it.paused) scheduleAt(ctx, it.id, it.end) }
            Repo.showTimers()
        }
        val groupList = Repo.dao.groups()
        val groups = groupList.associateBy { it.id }
        val sup = Schedule.suppressedDays(groupList, Repo.exclusiveDays)
        val now = LocalDateTime.now()
        val override = Repo.todayOverride(now.toLocalDate())?.takeIf { (_, id) -> groups[id]?.enabled == true }
        val zone = ZoneId.systemDefault()
        for (a in Repo.dao.alarms()) {
            val g = groups[a.groupId]
            val t = if (g != null && g.enabled && a.enabled) Schedule.nextTrigger(g, a, now, sup[g.id] ?: 0, override) else null
            if (t != null) {
                scheduleAt(ctx, a.id, t.atZone(zone).toInstant().toEpochMilli())
            } else {
                cancel(ctx, a.id)
            }
        }
        DayAlarmRunner.sweep(ctx, booted) // before the snoozes, which it may drop
        for ((id, triggerMs) in Repo.snoozedAlarms()) {
            scheduleAt(ctx, id, triggerMs, snooze = true)
            AlarmService.showSnoozeNotification(ctx, id, triggerMs)
        }
    }
}
