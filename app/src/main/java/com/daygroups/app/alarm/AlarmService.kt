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
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.text.format.DateFormat
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import com.daygroups.app.R
import com.daygroups.app.Repo
import com.daygroups.app.domain.Armed
import com.daygroups.app.domain.DayAlarms
import com.daygroups.app.domain.Event
import com.daygroups.app.domain.Recoveries
import com.daygroups.app.domain.RingQueue
import com.daygroups.app.ui.MainActivity
import com.daygroups.app.util.Fmt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId

/**
 * Foreground service: plays the alarm sound + vibration and posts a full-screen-intent notification
 * (so the ring screen appears over the lock screen) with Snooze and Dismiss actions. Also runs before the
 * first unlock, when it may only use [ArmedStore].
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

        private val queue = RingQueue<RingInfo>({ it.alarmId }, { it.alarmId >= Repo.TIMER_BASE })
        @Volatile private var ringing: Set<Long> = emptySet()

        /** Ids ringing or waiting their turn in this process. */
        fun ringingIds(): Set<Long> = ringing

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

        fun channelUsable(ctx: Context): Boolean {
            ensureChannel(ctx)
            val nm = ctx.getSystemService(NotificationManager::class.java)
            val c = nm.getNotificationChannel(CHANNEL_ID) ?: return true
            return c.importance >= NotificationManager.IMPORTANCE_HIGH
        }

        private fun snoozeNotifId(alarmId: Long): Int = alarmId.hashCode()

        @SuppressLint("MissingPermission")
        fun showSnoozeNotification(ctx: Context, alarmId: Long, triggerMs: Long, label: String? = null) {
            val nm = NotificationManagerCompat.from(ctx)
            if (!nm.areNotificationsEnabled()) return
            ensureChannel(ctx)
            val resolvedLabel = label
                ?: (if (ArmedStore.unlocked(ctx)) runBlocking(Dispatchers.IO) { Repo.ringInfo(alarmId)?.label } else null)
                ?: "Alarm"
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
                .setSmallIcon(R.drawable.ic_clock).setColor(ctx.getColor(R.color.alarms))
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
    private var focus: AudioFocusRequest? = null
    private val handler = Handler(Looper.getMainLooper())
    private val timeout = Runnable { unanswered() }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (ArmedStore.unlocked(this)) Repo.init(this)
        when (intent?.action) {
            // Restarted by the system after the process was killed mid-ring.
            null -> restore()
            ACTION_RING -> ring(intent.getLongExtra(AlarmScheduler.EXTRA_ID, -1L))
            ACTION_SNOOZE -> answer(intent) { snooze(it) }
            ACTION_DISMISS -> answer(intent) { stop(it.alarmId) }
            ACTION_SHOW_AGAIN -> queue.current?.let { show(it, again = true) } ?: stopSelf()
            else -> if (queue.current == null) stopSelf()
        }
        return if (queue.current != null) START_STICKY else START_NOT_STICKY
    }

    private fun restore() {
        val now = System.currentTimeMillis()
        ArmedStore.all(this)
            .filter { it.kind == Armed.RINGING && now - it.at <= Recoveries.RECENT_MS }
            .sortedBy { it.at }
            .forEach { ring(it.id) }
        if (queue.current == null) stopSelf()
    }

    /** A button for the current ring. One from a stale notification (another id) is ignored. */
    private fun answer(intent: Intent, act: (RingInfo) -> Unit) {
        val current = queue.current
        if (current == null) {
            finishRinging()
            return
        }
        val id = intent.getLongExtra(AlarmScheduler.EXTRA_ID, current.alarmId)
        if (id != current.alarmId) return
        ArmedStore.setAutoCount(this, id, 0)
        act(current)
        advance()
    }

    private fun snooze(info: RingInfo) {
        val id = info.alarmId
        val triggerMs = System.currentTimeMillis() + info.snoozeMinutes * 60_000L
        ArmedStore.remove(this, id, Armed.RINGING)
        AlarmScheduler.cancelRecover(this, id)
        AlarmScheduler.scheduleAt(
            this, id, triggerMs, snooze = true,
            details = Armed(
                Armed.SNOOZE, id, triggerMs, info.label, info.groupName, info.timeText,
                info.vibrate, info.snoozeMinutes, info.soundUri
            )
        )
        showSnoozeNotification(this, id, triggerMs, info.label)
        if (!ArmedStore.unlocked(this)) {
            ArmedStore.log(this, Event("snoozed", id, triggerMs))
            return
        }
        Repo.addSnooze(id, triggerMs)
        dayAlarm { DayAlarmRunner.snoozed(id, triggerMs) }
        // Drops the snooze again if the alarm was switched off or deleted while it was ringing.
        val ctx = applicationContext
        CoroutineScope(Dispatchers.IO).launch { AlarmScheduler.rescheduleAll(ctx) }
    }

    /** The user (or the unanswered limit) ended this ring; a one-day alarm is now done. */
    private fun stop(id: Long, missed: Boolean = false) {
        ArmedStore.remove(this, id, Armed.RINGING, Armed.SNOOZE)
        AlarmScheduler.cancelRecover(this, id)
        AlarmScheduler.cancelSnooze(this, id)
        cancelSnoozeNotification(this, id)
        if (!ArmedStore.unlocked(this)) {
            ArmedStore.log(this, Event(if (missed) "missed" else "stopped", id))
            return
        }
        Repo.removeSnooze(id)
        if (!DayAlarms.isDayAlarm(id)) return
        dayAlarm { if (missed) DayAlarmRunner.missed(id) else DayAlarmRunner.stopped(id) }
        CoroutineScope(Dispatchers.IO).launch { Repo.afterChange() }
    }

    /** Ten minutes with no answer: come back a few times, then say it was missed. */
    private fun unanswered() {
        val info = queue.current ?: return finishRinging()
        val id = info.alarmId
        val tries = ArmedStore.autoCount(this, id)
        if (id != Repo.TEST_ID && tries < Recoveries.MAX_AUTO_SNOOZES) {
            ArmedStore.setAutoCount(this, id, tries + 1)
            snooze(info)
        } else {
            ArmedStore.setAutoCount(this, id, 0)
            val at = ArmedStore.get(this, Armed.RINGING, id)?.at ?: System.currentTimeMillis()
            if (id != Repo.TEST_ID) AlarmNotices.missed(this, Armed(Armed.RINGING, id, at, info.label))
            stop(id, missed = true)
        }
        advance()
    }

    /** Shows and sounds the next waiting ring, or goes quiet. */
    private fun advance() {
        val next = queue.next()
        ringing = queue.ids.toSet()
        if (next == null) finishRinging() else sound(next)
    }

    /** Never throws and never returns silently for a real alarm: with no data it rings as a plain "Alarm". */
    private fun info(id: Long): RingInfo? {
        val saved = ArmedStore.get(this, Armed.RINGING, id)
        val now = LocalTime.now()
        val time = Fmt.time(now.hour, now.minute, DateFormat.is24HourFormat(this))
        fun fromStore(sound: String?) = RingInfo(
            id, saved?.label ?: "Alarm", saved?.group.orEmpty(), time, sound,
            saved?.vibrate ?: true, saved?.snoozeMinutes ?: 10
        )
        // Custom sounds live behind the lock, so the default one plays until then.
        if (!ArmedStore.unlocked(this)) return fromStore(null)
        return try {
            runBlocking(Dispatchers.IO) { Repo.ringInfo(id) }?.copy(timeText = time)
        } catch (e: Exception) {
            Log.e("Ledger", "ring info", e)
            fromStore(saved?.sound)
        }
    }

    private fun ring(id: Long) {
        ensureChannel(this)
        val info = if (id < 0 || id in ringing) null else info(id)
        if (info == null) {
            // Gone, or already ringing. The foreground contract still has to be met.
            val current = queue.current
            if (current != null) {
                show(current, again = true)
                return
            }
            startForegroundCompat(
                NotificationCompat.Builder(this, CHANNEL_ID)
                    .setSmallIcon(R.drawable.ic_clock).setColor(this.getColor(R.color.alarms)).setContentTitle("Alarm").build()
            )
            ArmedStore.remove(this, id, Armed.RINGING)
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return
        }
        // Before anything can sweep, so this one is known to be ringing.
        if (ArmedStore.unlocked(this)) dayAlarm { DayAlarmRunner.fired(id) }
        else ArmedStore.log(this, Event("fired", id, System.currentTimeMillis()))
        AlarmNotices.cancelFallback(this, id)
        val first = queue.add(info)
        ringing = queue.ids.toSet()
        if (first) sound(info) else queue.current?.let { show(it, again = true) }
        // For the jars; after the sound, and it never throws.
        if (id > 0) RangLog.add(this, timer = id >= Repo.TIMER_BASE) // 0 is the test alarm

        // Arm this alarm's next occurrence (and keep everything else armed).
        val ctx = applicationContext
        if (ArmedStore.unlocked(this)) CoroutineScope(Dispatchers.IO).launch {
            AlarmScheduler.rescheduleAll(ctx)
            com.daygroups.app.widget.TodayWidget.update(ctx) // move it on from the alarm now ringing
        }
    }

    private fun dayAlarm(block: suspend () -> Unit) {
        try {
            runBlocking(Dispatchers.IO) { block() }
        } catch (e: Exception) {
            Log.e("Ledger", "one-day alarm", e)
        }
    }

    private fun sound(info: RingInfo) {
        stopSound()
        RingState.current.value = info
        if (!show(info)) return
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "daygroups:ring").apply { acquire(MAX_RING_MS) }
        startSound(info)
        handler.removeCallbacks(timeout)
        handler.postDelayed(timeout, MAX_RING_MS)
    }

    private fun show(info: RingInfo, again: Boolean = false): Boolean =
        startForegroundCompat(buildNotification(info, again))

    /** False if the system refused; the ring then goes out as a plain notification. */
    private fun startForegroundCompat(n: Notification): Boolean = try {
        val type = if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK else 0
        ServiceCompat.startForeground(this, NOTIF_ID, n, type)
        true
    } catch (e: Exception) {
        Log.e("Ledger", "foreground", e)
        queue.current?.let {
            AlarmNotices.fallback(this, Armed(Armed.RINGING, it.alarmId, System.currentTimeMillis(), it.label, it.groupName))
        }
        finishRinging()
        false
    }

    /** [again] is a repeat of one that was swiped away: it stays in the shade instead of popping up once more. */
    private fun buildNotification(info: RingInfo, again: Boolean): Notification {
        val immutable = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        val full = PendingIntent.getActivity(
            this, 1,
            Intent(this, RingActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            immutable
        )
        fun service(code: Int, action: String) = PendingIntent.getService(
            this, code,
            Intent(this, AlarmService::class.java).setAction(action).putExtra(AlarmScheduler.EXTRA_ID, info.alarmId),
            immutable
        )
        val waiting = queue.size - 1
        val text = "${info.timeText} - ${info.groupName}" + if (waiting > 0) " (+$waiting more)" else ""
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_clock).setColor(this.getColor(R.color.alarms))
            .setContentTitle(info.label)
            .setContentText(text)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setAutoCancel(false)
            .setContentIntent(full)
            // Android 14 lets people swipe away even ongoing notifications.
            .setDeleteIntent(service(4, ACTION_SHOW_AGAIN))
            .addAction(0, "Snooze ${info.snoozeMinutes} min", service(3, ACTION_SNOOZE))
            .addAction(0, "Dismiss", service(2, ACTION_DISMISS))
            .apply { if (again) setSilent(true) else setFullScreenIntent(full, true) }
            .build()
    }

    private val alarmAttributes: AudioAttributes
        get() = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

    /** Quieter only during a phone call, so the alarm does not blast into the ear. */
    private fun volume(): Float {
        val mode = getSystemService(AudioManager::class.java).mode
        return if (mode == AudioManager.MODE_IN_CALL || mode == AudioManager.MODE_IN_COMMUNICATION) 0.2f else 1f
    }

    private fun requestFocus() {
        val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
            .setAudioAttributes(alarmAttributes)
            .setOnAudioFocusChangeListener { volume().let { v -> player?.setVolume(v, v) } }
            .build()
        focus = request
        getSystemService(AudioManager::class.java).requestAudioFocus(request)
    }

    /** Tries the chosen sound, then the system ones, then the tone built into the app. */
    private fun play(sources: List<Uri>) {
        val uri = sources.firstOrNull() ?: return
        val rest = sources.drop(1)
        var p: MediaPlayer? = null
        try {
            p = MediaPlayer()
            p.setAudioAttributes(alarmAttributes)
            p.setDataSource(this, uri)
            p.isLooping = true
            p.setOnErrorListener { failed, _, _ ->
                if (player === failed) {
                    player = null
                    failed.release()
                    play(rest)
                }
                true
            }
            p.prepare()
            val v = volume()
            p.setVolume(v, v)
            p.start()
            player = p
        } catch (e: Exception) {
            p?.release()
            play(rest)
        }
    }

    private fun startSound(info: RingInfo) {
        requestFocus()
        play(
            listOfNotNull(
                info.soundUri?.let { Uri.parse(it) },
                RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM),
                RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION),
                Uri.parse("android.resource://$packageName/${R.raw.alarm_fallback}")
            )
        )
        if (info.vibrate) vibrate()
    }

    private fun vibrate() {
        @Suppress("DEPRECATION")
        val v = getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator ?: return
        val effect = VibrationEffect.createWaveform(longArrayOf(0, 700, 500), 0)
        // Marked as alarm vibration, or "vibration off" style settings mute it.
        if (Build.VERSION.SDK_INT >= 33) {
            v.vibrate(effect, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_ALARM))
        } else {
            @Suppress("DEPRECATION")
            v.vibrate(effect, alarmAttributes)
        }
    }

    private fun stopSound() {
        try { player?.stop() } catch (_: Exception) { }
        player?.release()
        player = null
        focus?.let { getSystemService(AudioManager::class.java).abandonAudioFocusRequest(it) }
        focus = null
        @Suppress("DEPRECATION")
        val vib = getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        vib?.cancel()
        wakeLock?.let { if (it.isHeld) it.release() }
        wakeLock = null
    }

    private fun silence() {
        handler.removeCallbacks(timeout)
        stopSound()
        queue.clear()
        ringing = emptySet()
        RingState.current.value = null
    }

    private fun finishRinging() {
        silence()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        // The stored entries stay: anything unanswered is caught up later.
        DayAlarmRunner.ringing.clear()
        silence()
        super.onDestroy()
    }
}
