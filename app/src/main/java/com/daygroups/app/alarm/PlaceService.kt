package com.daygroups.app.alarm

import android.Manifest
import android.annotation.SuppressLint
import android.app.ActivityManager
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.text.format.DateFormat
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import com.daygroups.app.R
import com.daygroups.app.Repo
import com.daygroups.app.domain.Armed
import com.daygroups.app.domain.PlaceAlarm
import com.daygroups.app.domain.PlaceAlarms
import com.daygroups.app.ui.MainActivity
import com.daygroups.app.util.Fmt
import java.time.LocalTime
import kotlinx.coroutines.flow.MutableStateFlow

/** What the watching knows now. Distances are only here while the position behind them is fresh. */
data class PlaceStatus(val distances: Map<Long, Double> = emptyMap(), val lost: Boolean = false)

/** Turns the watching on and off, and holds what place alarms need from the system. */
object PlaceWatch {
    const val CHANNEL_ID = "place_watch"
    /** Warnings that an alarm cannot ring: these make a sound. */
    private const val WARN_CHANNEL_ID = "place_warn"
    private const val WARN_ID = 45
    private const val PAUSED_ID = 44

    val status = MutableStateFlow(PlaceStatus())

    private fun granted(ctx: Context, permission: String) =
        ContextCompat.checkSelfPermission(ctx, permission) == PackageManager.PERMISSION_GRANTED

    fun precise(ctx: Context) = granted(ctx, Manifest.permission.ACCESS_FINE_LOCATION)

    /** "Allow all the time": without it the watching cannot come back by itself after a restart or an update. */
    fun always(ctx: Context) = if (Build.VERSION.SDK_INT >= 29) granted(ctx, Manifest.permission.ACCESS_BACKGROUND_LOCATION) else precise(ctx)

    fun locationOn(ctx: Context) = LocationManagerCompat.isLocationEnabled(ctx.getSystemService(LocationManager::class.java))

    private fun inFront(): Boolean = ActivityManager.RunningAppProcessInfo()
        .also { ActivityManager.getMyMemoryState(it) }.importance <= ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND

    fun ensureChannel(ctx: Context) {
        ctx.getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(WARN_CHANNEL_ID, "Place alarm warnings", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "GPS is off or lost, so a place alarm cannot ring"
                enableVibration(true)
            }
        )
        ctx.getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "Place alarms waiting", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Shown while Ledger watches for you to arrive"
                setShowBadge(false)
            }
        )
    }

    /** Starts, refreshes or stops the watching to match the stored alarms. Safe to call any time. */
    fun sync(ctx: Context) {
        if (!ArmedStore.unlocked(ctx)) return
        val app = ctx.applicationContext
        val wanted = PlaceStore.all(app).any { it.active }
        if (!wanted) {
            app.stopService(Intent(app, PlaceService::class.java))
            status.value = PlaceStatus()
            NotificationManagerCompat.from(app).cancel(PAUSED_ID)
            return
        }
        // Android refuses a location service started from the background without "all the time".
        if (!precise(app) || !(inFront() || always(app))) return paused(app)
        try {
            ContextCompat.startForegroundService(app, Intent(app, PlaceService::class.java))
            NotificationManagerCompat.from(app).cancel(PAUSED_ID)
        } catch (e: Exception) {
            Log.e("Ledger", "place watch", e)
            paused(app)
        }
    }

    /** Says that nothing is watching, rather than leaving it to be found out. */
    fun paused(ctx: Context) = alert(ctx, PAUSED_ID, "Place alarm is paused", "It will not ring. Open Ledger to start it again.")

    /** A warning with a sound, as someone may be dozing on the way. */
    fun warn(ctx: Context, text: String) = alert(ctx, WARN_ID, "Place alarm can't ring", text)

    fun clearWarning(ctx: Context) = NotificationManagerCompat.from(ctx).cancel(WARN_ID)

    @SuppressLint("MissingPermission")
    private fun alert(ctx: Context, id: Int, title: String, text: String) {
        val nm = NotificationManagerCompat.from(ctx)
        if (!nm.areNotificationsEnabled()) return
        ensureChannel(ctx)
        nm.notify(
            id,
            notification(ctx, title, text, WARN_CHANNEL_ID).setOngoing(false).setAutoCancel(true)
                .setPriority(NotificationCompat.PRIORITY_HIGH).setCategory(NotificationCompat.CATEGORY_ALARM).build()
        )
    }

    fun notification(ctx: Context, title: String, text: String, channel: String = CHANNEL_ID): NotificationCompat.Builder =
        NotificationCompat.Builder(ctx, channel)
            .setSmallIcon(R.drawable.ic_clock).setColor(ctx.getColor(R.color.alarms))
            .setContentTitle(title).setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setOnlyAlertOnce(true).setOngoing(true)
            .setContentIntent(
                PendingIntent.getActivity(
                    ctx, 7, Intent(ctx, MainActivity::class.java).putExtra(com.daygroups.app.widget.TodayWidget.EXTRA_OPEN_ALARMS, true),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
                )
            )

    /** The place was reached: it is done, and rings the way every alarm does. */
    fun arrived(ctx: Context, p: PlaceAlarm) {
        val now = System.currentTimeMillis()
        PlaceStore.save(ctx, p.copy(active = false, used = now))
        val t = LocalTime.now()
        val time = Fmt.time(t.hour, t.minute, DateFormat.is24HourFormat(ctx))
        AlarmScheduler.scheduleAt(
            ctx, p.id, now + 500,
            details = Armed(Armed.ALARM, p.id, now + 500, p.label.ifBlank { "You've arrived" }, PlaceAlarms.NAME, time, true, 5)
        )
    }
}

/**
 * Looks at the phone's position while a place alarm waits. It uses the phone's own location, GPS included, so it works
 * without internet and without Google's services.
 */
class PlaceService : Service(), LocationListener {
    private val handler = Handler(Looper.getMainLooper())
    private val check = object : Runnable {
        override fun run() {
            show()
            handler.postDelayed(this, CHECK_MS)
        }
    }
    private var every = 0L
    private var last: Location? = null
    private var since = 0L
    private var shown: Pair<String, String>? = null
    /** The warning on show, so that it sounds once and not at every look. */
    private var warned: String? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val first = since == 0L
        if (first) since = SystemClock.elapsedRealtime()
        PlaceWatch.ensureChannel(this)
        shown = null
        try {
            val type = if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION else 0
            ServiceCompat.startForeground(this, NOTIFICATION_ID, build("Place alarm", "Finding your position"), type)
        } catch (e: Exception) {
            Log.e("Ledger", "place service", e)
            PlaceWatch.paused(this)
            stopSelf()
            return START_NOT_STICKY
        }
        if (ArmedStore.unlocked(this)) Repo.init(this)
        if (intent?.action == ACTION_CHECK && !first) {
            show()
            return START_STICKY
        }
        if (first) {
            every = 0
            listen(PlaceAlarms.interval(0.0))
            watchdog()
            handler.postDelayed(check, CHECK_MS)
        }
        // A new or changed alarm is judged at once against the last position.
        last?.takeIf(::fresh)?.let(::onLocationChanged) ?: show()
        return START_STICKY
    }

    @SuppressLint("MissingPermission")
    private fun listen(ms: Long) {
        if (ms == every) return
        every = ms
        val lm = getSystemService(LocationManager::class.java)
        lm.removeUpdates(this)
        val other = if (Build.VERSION.SDK_INT >= 31) LocationManager.FUSED_PROVIDER else LocationManager.NETWORK_PROVIDER
        for (provider in listOf(LocationManager.GPS_PROVIDER, other)) {
            try {
                if (provider in lm.allProviders) lm.requestLocationUpdates(provider, ms, 0f, this, Looper.getMainLooper())
            } catch (e: Exception) {
                Log.e("Ledger", "location $provider", e)
            }
        }
    }

    private fun fresh(l: Location) = (SystemClock.elapsedRealtimeNanos() - l.elapsedRealtimeNanos) / 1_000_000 < staleAfter()

    private fun staleAfter() = maxOf(3 * every, STALE_MS)

    override fun onLocationChanged(location: Location) {
        if (!location.hasAccuracy() || !fresh(location)) return
        // A rough network guess does not replace a fresh, sharper position.
        val old = last
        if (old != null && location.accuracy > maxOf(old.accuracy * 3, 200f) &&
            location.elapsedRealtimeNanos - old.elapsedRealtimeNanos < 60_000_000_000L
        ) return
        last = location
        watchdog()
        var nearest = Double.MAX_VALUE
        var left = 0
        for (p in PlaceStore.all(this)) {
            if (!p.active) continue
            val d = PlaceAlarms.metres(location.latitude, location.longitude, p.lat, p.lon)
            when (PlaceAlarms.step(p, d, location.accuracy)) {
                PlaceAlarms.Step.Arrived -> {
                    PlaceWatch.arrived(this, p)
                    continue
                }
                PlaceAlarms.Step.Left -> PlaceStore.save(this, p.copy(waiting = true))
                PlaceAlarms.Step.Stay -> Unit
            }
            left++
            nearest = minOf(nearest, maxOf(0.0, d - p.radius))
        }
        if (left == 0) return finish()
        listen(PlaceAlarms.interval(nearest))
        show()
    }

    /** The notification and the app say how far it is, or that the position is not known. */
    @SuppressLint("MissingPermission")
    private fun show() {
        val waiting = PlaceStore.all(this).filter { it.active }
        if (waiting.isEmpty()) return finish()
        val here = last?.takeIf(::fresh)
        val lost = !PlaceWatch.locationOn(this) || (here == null && SystemClock.elapsedRealtime() - since > LOST_MS)
        val distances = if (here == null || lost) emptyMap() else waiting.associate {
            it.id to PlaceAlarms.metres(here.latitude, here.longitude, it.lat, it.lon)
        }
        PlaceWatch.status.value = PlaceStatus(distances, lost)
        val near = waiting.minBy { distances[it.id] ?: Double.MAX_VALUE }
        val name = near.label.ifBlank { "Place alarm" } + if (waiting.size > 1) " (+${waiting.size - 1} more)" else ""
        val warning = when {
            !PlaceWatch.locationOn(this) -> "Location is off. Turn it on, or you may pass your stop."
            lost -> "The GPS signal is lost. Stay awake until it is back."
            else -> null
        }
        if (warning != warned) {
            warned = warning
            if (warning == null) PlaceWatch.clearWarning(this) else PlaceWatch.warn(this, warning)
        }
        val text = warning ?: if (here == null) "Finding your position" else "Rings when you arrive"
        val next = name to text
        if (next != shown && NotificationManagerCompat.from(this).areNotificationsEnabled()) {
            shown = next
            NotificationManagerCompat.from(this).notify(NOTIFICATION_ID, build(name, text))
        }
    }

    private fun build(title: String, text: String): Notification = PlaceWatch.notification(this, title, text)
        .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE).build()

    /**
     * If no position comes in time, this looks again: the phone may be asleep by then, when a timer of the app's own
     * would stand still and the warning would never sound.
     */
    private fun watchdog(cancel: Boolean = false) {
        val am = getSystemService(AlarmManager::class.java)
        val pi = PendingIntent.getService(
            this, 8, Intent(this, PlaceService::class.java).setAction(ACTION_CHECK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        if (cancel) return am.cancel(pi)
        val at = SystemClock.elapsedRealtime() + staleAfter() + 1_000
        try {
            am.setExactAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, at, pi)
        } catch (e: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, at, pi)
        }
    }

    private fun finish() {
        watchdog(cancel = true)
        PlaceWatch.clearWarning(this)
        PlaceWatch.status.value = PlaceStatus()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onProviderEnabled(provider: String) = show()
    override fun onProviderDisabled(provider: String) = show()

    @Deprecated("Called by Android 9 and older, which crashes without it")
    override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit

    override fun onDestroy() {
        handler.removeCallbacks(check)
        getSystemService(LocationManager::class.java).removeUpdates(this)
        watchdog(cancel = true)
        PlaceWatch.clearWarning(this)
        PlaceWatch.status.value = PlaceStatus()
        super.onDestroy()
    }

    private companion object {
        const val ACTION_CHECK = "com.daygroups.app.place.CHECK"
        const val NOTIFICATION_ID = 43
        const val CHECK_MS = 30_000L
        const val STALE_MS = 120_000L
        const val LOST_MS = 90_000L
    }
}
