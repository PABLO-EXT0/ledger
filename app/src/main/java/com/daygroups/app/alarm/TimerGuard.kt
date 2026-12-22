package com.daygroups.app.alarm

import android.annotation.SuppressLint
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.provider.Settings
import android.text.format.DateFormat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.daygroups.app.R
import com.daygroups.app.Repo
import com.daygroups.app.domain.DayAlarms
import com.daygroups.app.domain.Timers
import com.daygroups.app.ui.MainActivity
import com.daygroups.app.util.Fmt
import java.time.Instant
import java.time.ZoneId

/** Keeps timers honest across clock changes, and reports what should have rung while the phone was off. */
object TimerGuard {
    private const val TAG = "timer-missed"
    private const val RANG_KEEP = 50

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("timer_guard", Context.MODE_PRIVATE)

    /**
     * How far the wall clock jumped since the last call within this boot, 0 if it did not.
     * Each jump is returned once, so the caller must apply it to the stored timers.
     */
    @Synchronized
    fun clockShift(ctx: Context): Long {
        val p = prefs(ctx)
        val offset = System.currentTimeMillis() - SystemClock.elapsedRealtime()
        val boot = Settings.Global.getInt(ctx.contentResolver, Settings.Global.BOOT_COUNT, 0)
        val known = p.contains("offset") && p.getInt("boot", -1) == boot
        val shift = Timers.clockShift(if (known) p.getLong("offset", offset) else null, offset)
        if (!known || shift != 0L) p.edit().putLong("offset", offset).putInt("boot", boot).apply()
        return shift
    }

    private fun rang(ctx: Context): List<Long> =
        prefs(ctx).getString("rang", "").orEmpty().split(',').mapNotNull { it.toLongOrNull() }

    /** A timer or its snooze reached the ringer (or was reported), so it is not missed. */
    @Synchronized
    fun markRang(ctx: Context, id: Long) {
        val list = (rang(ctx) - id + id).takeLast(RANG_KEEP)
        prefs(ctx).edit().putString("rang", list.joinToString(",")).apply()
    }

    /** True for an alarm of a timer that still has time left (the clock jumped forward): it is armed again. */
    fun early(ctx: Context, id: Long): Boolean {
        val t = Repo.timers().find { it.id == id } ?: return false
        if (t.paused || t.end <= System.currentTimeMillis() + Timers.CLOCK_SLACK) return false
        AlarmScheduler.scheduleAt(ctx, id, t.end)
        return true
    }

    /** After a reboot: one notice for each timer or snooze that ran out while the phone was off. */
    @SuppressLint("MissingPermission")
    suspend fun reportMissed(ctx: Context) {
        val now = System.currentTimeMillis()
        val timers = Timers.missed(Repo.allTimers(), now, rang(ctx).toSet()).map { Triple(it.id, it.end, it.name.ifEmpty { "Timer" }) }
        // One-day alarms report themselves in their own sweep.
        val snoozes = Repo.lapsedSnoozes().filter { (id, at) -> !DayAlarms.isDayAlarm(id) && now - at < Timers.MISSED_WITHIN }
            .mapNotNull { (id, at) -> Repo.ringInfo(id)?.let { Triple(id, at, "Snoozed: ${it.label}") } }
        val missed = (timers + snoozes).distinctBy { it.first }
        if (missed.isEmpty()) return
        val nm = NotificationManagerCompat.from(ctx)
        DayAlarmRunner.ensureChannel(ctx)
        if (!nm.areNotificationsEnabled() ||
            nm.getNotificationChannel(DayAlarmRunner.CHANNEL)?.importance == NotificationManager.IMPORTANCE_NONE
        ) return
        val open = PendingIntent.getActivity(
            ctx, 0,
            Intent(ctx, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        for ((id, at, name) in missed) {
            val t = Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()).toLocalTime()
            nm.notify(
                TAG, id.toInt(),
                NotificationCompat.Builder(ctx, DayAlarmRunner.CHANNEL)
                    .setSmallIcon(R.drawable.ic_clock)
                    .setContentTitle("Missed: $name")
                    .setContentText("Ended at ${Fmt.time(t.hour, t.minute, DateFormat.is24HourFormat(ctx))} while the phone was off")
                    .setContentIntent(open)
                    .setAutoCancel(true)
                    .build()
            )
            markRang(ctx, id)
        }
    }
}
