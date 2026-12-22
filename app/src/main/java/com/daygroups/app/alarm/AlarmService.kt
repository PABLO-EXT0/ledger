package com.daygroups.app.alarm

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.text.format.DateFormat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import com.daygroups.app.R
import com.daygroups.app.Repo
import com.daygroups.app.domain.DayAlarms
import com.daygroups.app.ui.MainActivity
import com.daygroups.app.util.Fmt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import java.time.Instant
import java.time.ZoneId

/**
 * Foreground service: plays the alarm sound + vibration and posts a full-screen-intent notification
 * (so the ring screen appears over the lock screen) with Snooze and Dismiss actions.
 */
class AlarmService : Service() {

    companion object {
        const val ACTION_RING = "com.daygroups.app.service.RING"
        const val ACTION_DISMISS = "com.daygroups.app.service.DISMISS"
        const val ACTION_SNOOZE = "com.daygroups.app.service.SNOOZE"
        /** The ringing notification was swiped away: put it back, because the sound goes on. */
        const val ACTION_SHOW_AGAIN = "com.daygroups.app.service.SHOW_AGAIN"
        const val ACTION_CANCEL_SNOOZE = "com.daygroups.app.service.CANCEL_SNOOZE"
        private const val CHANNEL_ID = "alarm_ring"
        private const val SNOOZE_CHANNEL_ID = "alarm_snooze"
        private const val SNOOZE_TAG = "alarm_snooze"
        private const val NOTIF_ID = 42
        private const val MAX_RING_MS = 10 * 60 * 1000L

        fun ensureChannel(ctx: Context) {
            val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                val ch = NotificationChannel(CHANNEL_ID, "Alarms", NotificationManager.IMPORTANCE_HIGH).apply {
                    description = "Ringing alarms"
                    setSound(null, null) // the service plays the sound itself
                    enableVibration(false)
                    lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                }
                nm.createNotificationChannel(ch)
            }
            if (nm.getNotificationChannel(SNOOZE_CHANNEL_ID) == null) {
                val sch = NotificationChannel(SNOOZE_CHANNEL_ID, "Snoozed alarms", NotificationManager.IMPORTANCE_LOW).apply {
                    description = "Countdown notifications for snoozed alarms"
                    setSound(null, null)
                    enableVibration(false)
                }
                nm.createNotificationChannel(sch)
            }
        }

        private fun snoozeNotifId(alarmId: Long): Int = alarmId.hashCode()

        @SuppressLint("MissingPermission")
        fun showSnoozeNotification(ctx: Context, alarmId: Long, triggerMs: Long, label: String? = null) {
            val nm = NotificationManagerCompat.from(ctx)
            if (!nm.areNotificationsEnabled()) return
            ensureChannel(ctx)
            val resolvedLabel = label ?: runBlocking(Dispatchers.IO) { Repo.ringInfo(alarmId)?.label } ?: "Alarm"
            val t = Instant.ofEpochMilli(triggerMs).atZone(ZoneId.systemDefault()).toLocalTime()
            val timeText = Fmt.time(t.hour, t.minute, DateFormat.is24HourFormat(ctx))
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            val cancelIntent = Intent(ctx, AlarmReceiver::class.java)
                .setAction(ACTION_CANCEL_SNOOZE)
                .setData(Uri.parse("daygroups://cancel_snooze/$alarmId"))
                .putExtra(AlarmScheduler.EXTRA_ID, alarmId)
            val cancelPending = PendingIntent.getBroadcast(ctx, snoozeNotifId(alarmId), cancelIntent, flags)
            val openPending = PendingIntent.getActivity(ctx, 0, Intent(ctx, MainActivity::class.java), flags)
            val notif = NotificationCompat.Builder(ctx, SNOOZE_CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_clock)
                .setContentTitle("Snoozed until $timeText")
                .setContentText(resolvedLabel)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setContentIntent(openPending)
                .addAction(0, "Cancel snooze", cancelPending)
                .build()
            nm.notify(SNOOZE_TAG, snoozeNotifId(alarmId), notif)
        }

        fun cancelSnoozeNotification(ctx: Context, alarmId: Long) {
            NotificationManagerCompat.from(ctx).cancel(SNOOZE_TAG, snoozeNotifId(alarmId))
        }
    }

    private var player: MediaPlayer? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private val handler = Handler(Looper.getMainLooper())
    private val timeout = Runnable {
        RingState.current.value?.let { stopped(it.alarmId) }
        finishRinging()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_RING -> {
                val id = intent.getLongExtra(AlarmScheduler.EXTRA_ID, -1L)
                if (id >= 0) {
                    Repo.removeSnooze(id)
                    cancelSnoozeNotification(this, id)
                }
                ring(id)
            }
            ACTION_SNOOZE -> {
                RingState.current.value?.let {
                    val triggerMs = System.currentTimeMillis() + it.snoozeMinutes * 60_000L
                    Repo.addSnooze(it.alarmId, triggerMs)
                    AlarmScheduler.scheduleAt(this, it.alarmId, triggerMs, snooze = true)
                    showSnoozeNotification(this, it.alarmId, triggerMs, it.label)
                    runBlocking(Dispatchers.IO) { DayAlarmRunner.snoozed(it.alarmId, triggerMs) }
                }
                finishRinging()
            }
            ACTION_DISMISS -> {
                RingState.current.value?.let {
                    Repo.removeSnooze(it.alarmId)
                    cancelSnoozeNotification(this, it.alarmId)
                    stopped(it.alarmId)
                }
                finishRinging()
            }
            ACTION_SHOW_AGAIN -> {
                val info = RingState.current.value
                if (info == null) stopSelf() else startForegroundCompat(buildNotification(info, again = true))
            }
            else -> stopSelf()
        }
        return START_NOT_STICKY
    }

    private fun ring(id: Long) {
        ensureChannel(this)
        // A tiny query; blocking here keeps the startForeground() deadline simple.
        val info = runBlocking(Dispatchers.IO) { Repo.ringInfo(id) }
        if (info == null) {
            startForegroundCompat(
                NotificationCompat.Builder(this, CHANNEL_ID)
                    .setSmallIcon(R.drawable.ic_clock).setContentTitle("Alarm").build()
            )
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return
        }
        stopSound()
        // Before anything can sweep, so this one is known to be ringing.
        runBlocking(Dispatchers.IO) { DayAlarmRunner.fired(id) }
        RingState.current.value = info
        startForegroundCompat(buildNotification(info))

        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "daygroups:ring").apply { acquire(MAX_RING_MS) }

        startSound(info)
        handler.removeCallbacks(timeout)
        handler.postDelayed(timeout, MAX_RING_MS)

        // Arm this alarm's next occurrence (and keep everything else armed).
        CoroutineScope(Dispatchers.IO).launch {
            AlarmScheduler.rescheduleAll(applicationContext)
            com.daygroups.app.widget.TodayWidget.update(applicationContext) // it still shows the alarm now ringing
        }
    }

    /** The user (or the ten minute limit) ended this ring; a one-day alarm is now done. */
    private fun stopped(id: Long) {
        if (!DayAlarms.isDayAlarm(id)) return
        runBlocking(Dispatchers.IO) { DayAlarmRunner.stopped(id) }
        CoroutineScope(Dispatchers.IO).launch { Repo.afterChange() }
    }

    private fun startForegroundCompat(n: Notification) {
        val type = if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK else 0
        ServiceCompat.startForeground(this, NOTIF_ID, n, type)
    }

    /** [again] is a repeat of one that was swiped away: it stays in the shade instead of popping up once more. */
    private fun buildNotification(info: RingInfo, again: Boolean = false): Notification {
        val immutable = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        val full = PendingIntent.getActivity(
            this, 1,
            Intent(this, RingActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            immutable
        )
        val dismiss = PendingIntent.getService(
            this, 2, Intent(this, AlarmService::class.java).setAction(ACTION_DISMISS), immutable
        )
        val snooze = PendingIntent.getService(
            this, 3, Intent(this, AlarmService::class.java).setAction(ACTION_SNOOZE), immutable
        )
        // Android 14 lets people swipe away even ongoing notifications.
        val swiped = PendingIntent.getService(
            this, 4, Intent(this, AlarmService::class.java).setAction(ACTION_SHOW_AGAIN), immutable
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_clock)
            .setContentTitle(info.label)
            .setContentText("${info.timeText} - ${info.groupName}")
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setAutoCancel(false)
            .setContentIntent(full)
            .setDeleteIntent(swiped)
            .addAction(0, "Snooze ${info.snoozeMinutes} min", snooze)
            .addAction(0, "Dismiss", dismiss)
            .apply { if (again) setSilent(true) else setFullScreenIntent(full, true) }
            .build()
    }

    private fun startSound(info: RingInfo) {
        fun play(uri: Uri): Boolean = try {
            val p = MediaPlayer()
            player = p
            p.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            p.setDataSource(this, uri)
            p.isLooping = true
            p.prepare()
            p.start()
            true
        } catch (e: Exception) {
            player?.release()
            player = null
            false
        }

        val chosen = info.soundUri?.let { Uri.parse(it) } ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
        if (!play(chosen)) {
            if (!play(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM))) {
                play(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION))
            }
        }

        if (info.vibrate) {
            @Suppress("DEPRECATION")
            val v = getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            v?.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 700, 500), 0))
        }
    }

    private fun stopSound() {
        try { player?.stop() } catch (_: Exception) { }
        player?.release()
        player = null
        @Suppress("DEPRECATION")
        val vib = getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        vib?.cancel()
        wakeLock?.let { if (it.isHeld) it.release() }
        wakeLock = null
    }

    private fun finishRinging() {
        handler.removeCallbacks(timeout)
        stopSound()
        RingState.current.value = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        DayAlarmRunner.ringingId = 0
        handler.removeCallbacks(timeout)
        stopSound()
        RingState.current.value = null
        super.onDestroy()
    }
}
