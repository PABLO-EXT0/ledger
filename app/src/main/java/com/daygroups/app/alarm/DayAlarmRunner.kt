package com.daygroups.app.alarm

import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.text.format.DateFormat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.daygroups.app.R
import com.daygroups.app.Repo
import com.daygroups.app.data.DayAlarmEntity
import com.daygroups.app.domain.DayAlarms
import com.daygroups.app.domain.DayAlarms.Step
import com.daygroups.app.ui.MainActivity
import com.daygroups.app.util.Fmt
import java.time.ZoneId
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Arms, reports and deletes one-day alarms, following [DayAlarms.step]. Works without the app being opened. */
object DayAlarmRunner {
    const val ACTION_SWEEP = "com.daygroups.app.DAY_SWEEP"
    private const val CHANNEL = "missed_alarms"
    private const val TAG = "day-missed"
    private const val FLAGS = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE

    /** Held by everything that changes a one-day alarm, so a sweep never works from a half-made change. */
    val lock = Mutex()

    /** Pseudo id of the one-day alarm ringing in this process, 0 if none. */
    @Volatile var ringingId = 0L

    fun ensureChannel(ctx: Context) {
        ctx.getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel(CHANNEL, "Missed alarms", NotificationManager.IMPORTANCE_HIGH))
    }

    private suspend fun change(id: Long, edit: (DayAlarmEntity) -> DayAlarmEntity) {
        if (!DayAlarms.isDayAlarm(id)) return
        val dao = Repo.dao
        dao.dayAlarm(DayAlarms.rowId(id))?.let { dao.updateDayAlarm(edit(it)) }
    }

    /** Also called for every other ring, which takes over from a one-day alarm that was still ringing. */
    suspend fun fired(id: Long) = lock.withLock {
        ringingId = if (DayAlarms.isDayAlarm(id)) id else 0
        change(id) { DayAlarms.fired(it, System.currentTimeMillis(), ZoneId.systemDefault()) }
    }

    suspend fun snoozed(id: Long, until: Long) = lock.withLock {
        change(id) { DayAlarms.snoozed(it, until) }
        if (ringingId == id) ringingId = 0
    }

    suspend fun stopped(id: Long) = lock.withLock {
        change(id) { DayAlarms.stopped(it) }
        if (ringingId == id) ringingId = 0
    }

    suspend fun sweep(ctx: Context, booted: Boolean = false) = lock.withLock {
        val now = System.currentTimeMillis()
        val zone = ZoneId.systemDefault()
        val late = if (booted) DayAlarms.BOOT_LATE_MS else DayAlarms.LATE_MS
        val checks = mutableListOf<Long>()
        for (a in Repo.dao.dayAlarms()) {
            val id = DayAlarms.pseudoId(a.id)
            var step = DayAlarms.step(a, now, zone, ringingId == id, late)
            if (step == Step.Miss) {
                AlarmScheduler.cancel(ctx, id)
                Repo.removeSnooze(id)
                AlarmService.cancelSnoozeNotification(ctx, id)
                // Until the notice can be shown it stays listed as missed and is not deleted.
                val told = notifyMissed(ctx, a)
                val missed = (if (told) DayAlarms.stopped(a) else a).copy(missed = true)
                if (missed != a) Repo.dao.updateDayAlarm(missed)
                step = if (told) DayAlarms.step(missed, now, zone, false) else Step.Keep
            }
            when (step) {
                is Step.Arm -> {
                    AlarmScheduler.scheduleAt(ctx, id, step.at, step.snooze)
                    checks += step.at + DayAlarms.LATE_MS
                }
                is Step.Wait -> checks += step.until
                Step.Delete -> {
                    AlarmScheduler.cancel(ctx, id)
                    Repo.removeSnooze(id)
                    AlarmService.cancelSnoozeNotification(ctx, id)
                    Repo.dao.hardDeleteDayAlarm(a.id)
                }
                // A done one must have nothing left armed, whatever was set a moment ago.
                Step.Keep -> if (a.done) AlarmScheduler.cancel(ctx, id)
                Step.Miss -> Unit
            }
        }
        armSweep(ctx, if (Repo.dao.dayAlarms().isEmpty()) null else (checks + DayAlarms.nextMidnight(now, zone)).min())
    }

    /** The next time to look again even if nothing else wakes the app. */
    private fun armSweep(ctx: Context, at: Long?) {
        val am = ctx.getSystemService(AlarmManager::class.java)
        val intent = Intent(ctx, ReminderReceiver::class.java).setAction(ACTION_SWEEP).setData(Uri.parse("daygroups://day/sweep"))
        val op = PendingIntent.getBroadcast(ctx, 0, intent, FLAGS)
        if (at == null) {
            am.cancel(op)
            return
        }
        try {
            if (AlarmScheduler.canExact(ctx)) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, op)
            else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, op)
        } catch (e: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, op)
        }
    }

    /** False if the notice cannot be shown. */
    @SuppressLint("MissingPermission")
    private fun notifyMissed(ctx: Context, a: DayAlarmEntity): Boolean {
        val nm = NotificationManagerCompat.from(ctx)
        ensureChannel(ctx)
        if (!nm.areNotificationsEnabled() || nm.getNotificationChannel(CHANNEL)?.importance == NotificationManager.IMPORTANCE_NONE) return false
        val open = Intent(ctx, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val text = "${Fmt.time(a.hour, a.minute, DateFormat.is24HourFormat(ctx))} on ${Fmt.date(a.day)}" +
            if (a.label.isBlank()) "" else ": ${a.label}"
        nm.notify(
            TAG, a.id.toInt(),
            NotificationCompat.Builder(ctx, CHANNEL)
                .setSmallIcon(R.drawable.ic_clock)
                .setContentTitle("Missed alarm")
                .setContentText(text)
                .setStyle(NotificationCompat.BigTextStyle().bigText(text))
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
                .setContentIntent(PendingIntent.getActivity(ctx, 0, open, FLAGS))
                .setAutoCancel(true)
                .build()
        )
        return true
    }
}
