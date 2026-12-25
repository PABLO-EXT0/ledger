package com.daygroups.app.alarm

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.daygroups.app.DayGroupsApp
import com.daygroups.app.R
import com.daygroups.app.Repo
import com.daygroups.app.domain.Timer
import com.daygroups.app.domain.Timers
import com.daygroups.app.ui.MainActivity

private const val FLAGS = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
private const val ADD = "com.daygroups.app.timer.ADD"
private const val PAUSE = "com.daygroups.app.timer.PAUSE"
private const val RESUME = "com.daygroups.app.timer.RESUME"
private const val CANCEL = "com.daygroups.app.timer.CANCEL"

/** One silent ongoing notification per timer. Android draws the countdown, so nothing has to tick. */
object TimerNotifications {
    const val EXTRA_OPEN_TIMER = "open_timer"
    private const val CHANNEL = "timer_running"
    private const val TAG = "timer"

    private fun key(id: Long) = (id - Repo.TIMER_BASE).toInt()

    @SuppressLint("MissingPermission") // checked with areNotificationsEnabled()
    fun show(ctx: Context, t: Timer) {
        val nm = NotificationManagerCompat.from(ctx)
        if (!nm.areNotificationsEnabled()) return
        ctx.getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel(CHANNEL, "Running timers", NotificationManager.IMPORTANCE_LOW))
        val open = Intent(ctx, MainActivity::class.java)
            .setData(Uri.parse("daygroups://timer"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .putExtra(EXTRA_OPEN_TIMER, true)
        val b = NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(R.drawable.ic_clock).setColor(ctx.getColor(R.color.timer))
            .setContentTitle(t.name.ifEmpty { "Timer" })
            .setContentIntent(PendingIntent.getActivity(ctx, 0, open, FLAGS))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
        fun action(label: String, action: String) {
            val i = Intent(ctx, TimerActionReceiver::class.java).setAction(action)
                .setData(Uri.parse("daygroups://timer/${t.id}")).putExtra(AlarmScheduler.EXTRA_ID, t.id)
            b.addAction(0, label, PendingIntent.getBroadcast(ctx, 0, i, FLAGS))
        }
        if (t.paused) {
            b.setContentText("Paused · ${Timers.clock(t.left)} left").setShowWhen(false)
            action("Resume", RESUME)
        } else {
            // No setTimeoutAfter: before Android 15 an old timeout can outlive a pause and remove the paused notice.
            // AlarmReceiver removes the countdown when the timer rings.
            b.setUsesChronometer(true).setChronometerCountDown(true).setWhen(t.end).setShowWhen(true)
            action("+1 min", ADD)
            action("Pause", PAUSE)
        }
        action("Cancel", CANCEL)
        nm.notify(TAG, key(t.id), b.build())
    }

    fun cancel(ctx: Context, id: Long) = NotificationManagerCompat.from(ctx).cancel(TAG, key(id))
}

/** The buttons on a countdown notification. */
class TimerActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getLongExtra(AlarmScheduler.EXTRA_ID, -1L)
        if (id < Repo.TIMER_BASE) return
        DayGroupsApp.start(context)
        when (intent.action) {
            ADD -> Repo.addMinute(id)
            PAUSE -> Repo.pauseTimer(id)
            RESUME -> Repo.resumeTimer(id)
            CANCEL -> Repo.cancelTimer(id)
        }
    }
}
