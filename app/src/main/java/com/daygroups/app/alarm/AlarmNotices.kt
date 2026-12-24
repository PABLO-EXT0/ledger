package com.daygroups.app.alarm

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.text.format.DateFormat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.daygroups.app.R
import com.daygroups.app.domain.Armed
import com.daygroups.app.ui.MainActivity
import com.daygroups.app.util.Fmt
import java.time.Instant
import java.time.ZoneId

/** Notices for when something is wrong: a missed alarm, a ring the service could not start, no exact alarms. */
object AlarmNotices {
    private const val MISSED_CHANNEL = "missed_alarms"
    private const val FALLBACK_CHANNEL = "alarm_fallback"
    private const val HEALTH_CHANNEL = "alarm_health"
    private const val MISSED_TAG = "missed"
    private const val FALLBACK_TAG = "fallback"
    private const val HEALTH_TAG = "health"
    private const val FLAGS = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE

    private fun open(ctx: Context) = PendingIntent.getActivity(
        ctx, 0,
        Intent(ctx, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
        FLAGS
    )

    private fun channel(ctx: Context, id: String, name: String, setup: NotificationChannel.() -> Unit = {}) {
        ctx.getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel(id, name, NotificationManager.IMPORTANCE_HIGH).apply(setup))
    }

    @SuppressLint("MissingPermission")
    private fun post(ctx: Context, tag: String, id: Int, n: Notification) {
        val nm = NotificationManagerCompat.from(ctx)
        if (nm.areNotificationsEnabled()) nm.notify(tag, id, n)
    }

    fun missed(ctx: Context, e: Armed) {
        channel(ctx, MISSED_CHANNEL, "Missed alarms")
        val t = Instant.ofEpochMilli(e.at).atZone(ZoneId.systemDefault())
        val text = "${Fmt.time(t.hour, t.minute, DateFormat.is24HourFormat(ctx))} on ${Fmt.date(t.toLocalDate().toEpochDay())}: ${e.label}"
        post(
            ctx, MISSED_TAG, e.id.toInt(),
            NotificationCompat.Builder(ctx, MISSED_CHANNEL)
                .setSmallIcon(R.drawable.ic_clock).setColor(ctx.getColor(R.color.alarms))
                .setContentTitle("Missed alarm")
                .setContentText(text)
                .setStyle(NotificationCompat.BigTextStyle().bigText(text))
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
                .setContentIntent(open(ctx))
                .build()
        )
    }

    /** Rings by notification alone, for when the sounding service is not allowed to start. */
    fun fallback(ctx: Context, e: Armed) {
        val sound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
        channel(ctx, FALLBACK_CHANNEL, "Alarms (backup sound)") {
            setSound(
                sound, AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
            )
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 700, 500, 700)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }
        fun action(name: String) = PendingIntent.getBroadcast(
            ctx, 0,
            Intent(ctx, AlarmReceiver::class.java).setAction(name)
                .setData(Uri.parse("daygroups://fallback/${e.id}"))
                .putExtra(AlarmScheduler.EXTRA_ID, e.id),
            FLAGS
        )
        val n = NotificationCompat.Builder(ctx, FALLBACK_CHANNEL)
            .setSmallIcon(R.drawable.ic_clock).setColor(ctx.getColor(R.color.alarms))
            .setContentTitle(e.label)
            .setContentText(e.group)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setFullScreenIntent(open(ctx), true)
            .setContentIntent(open(ctx))
            .setDeleteIntent(action(AlarmReceiver.ACTION_FALLBACK_STOP))
            .addAction(0, "Snooze ${e.snoozeMinutes} min", action(AlarmReceiver.ACTION_FALLBACK_SNOOZE))
            .addAction(0, "Dismiss", action(AlarmReceiver.ACTION_FALLBACK_STOP))
            .build()
        n.flags = n.flags or Notification.FLAG_INSISTENT // repeats the sound until answered
        post(ctx, FALLBACK_TAG, e.id.toInt(), n)
    }

    fun cancelFallback(ctx: Context, id: Long) = NotificationManagerCompat.from(ctx).cancel(FALLBACK_TAG, id.toInt())

    /** Stays up while exact alarms are off (Android 12) and something is waiting to ring. */
    fun exactHealth(ctx: Context, needed: Boolean) {
        if (!needed || Build.VERSION.SDK_INT < 31) {
            NotificationManagerCompat.from(ctx).cancel(HEALTH_TAG, 0)
            return
        }
        channel(ctx, HEALTH_CHANNEL, "Alarm problems")
        val fix = PendingIntent.getActivity(
            ctx, 1,
            Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${ctx.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            FLAGS
        )
        val text = "Alarms may be late or silent. Tap and allow Alarms & reminders."
        post(
            ctx, HEALTH_TAG, 0,
            NotificationCompat.Builder(ctx, HEALTH_CHANNEL)
                .setSmallIcon(R.drawable.ic_clock).setColor(ctx.getColor(R.color.alarms))
                .setContentTitle("Exact alarms are off")
                .setContentText(text)
                .setStyle(NotificationCompat.BigTextStyle().bigText(text))
                .setContentIntent(fix)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .build()
        )
    }
}
