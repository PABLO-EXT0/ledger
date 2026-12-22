package com.daygroups.app.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.content.ContextCompat
import com.daygroups.app.DayGroupsApp
import com.daygroups.app.Repo
import com.daygroups.app.domain.Armed
import com.daygroups.app.domain.DayAlarms
import com.daygroups.app.domain.Event
import com.daygroups.app.domain.Timers
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

data class RingInfo(
    val alarmId: Long,
    val label: String,
    val groupName: String,
    val timeText: String,
    val soundUri: String?,
    val vibrate: Boolean,
    val snoozeMinutes: Int
)

/** What is ringing right now (null when silent). Shared between the service and the ring screen. */
object RingState {
    val current = MutableStateFlow<RingInfo?>(null)
}

private fun BroadcastReceiver.inBackground(block: suspend () -> Unit) {
    val pending = goAsync()
    CoroutineScope(Dispatchers.IO).launch {
        try {
            block()
        } catch (e: Exception) {
            Log.e("Ledger", "receiver", e)
        } finally {
            pending.finish()
        }
    }
}

/** Fired by AlarmManager; hands off to the foreground service that plays the sound. Runs before unlock too. */
class AlarmReceiver : BroadcastReceiver() {
    companion object {
        const val ACTION_FALLBACK_STOP = "com.daygroups.app.FALLBACK_STOP"
        const val ACTION_FALLBACK_SNOOZE = "com.daygroups.app.FALLBACK_SNOOZE"
    }

    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getLongExtra(AlarmScheduler.EXTRA_ID, -1L)
        if (id < 0) return
        DayGroupsApp.start(context)
        when (intent.action) {
            AlarmService.ACTION_CANCEL_SNOOZE -> stop(context, id, Armed.SNOOZE)
            ACTION_FALLBACK_STOP -> stop(context, id, Armed.RINGING)
            ACTION_FALLBACK_SNOOZE -> snooze(context, id)
            else -> deliver(context, id, intent.getStringExtra(AlarmScheduler.EXTRA_KIND) ?: AlarmScheduler.REGULAR)
        }
    }

    /** For a one-day alarm, calling off the snooze is stopping it. */
    private fun stop(context: Context, id: Long, kind: Char) {
        AlarmScheduler.cancelSnooze(context, id)
        ArmedStore.remove(context, id, kind)
        AlarmService.cancelSnoozeNotification(context, id)
        AlarmNotices.cancelFallback(context, id)
        if (!ArmedStore.unlocked(context)) {
            ArmedStore.log(context, Event("stopped", id))
            return
        }
        Repo.removeSnooze(id)
        if (DayAlarms.isDayAlarm(id)) inBackground {
            DayAlarmRunner.stopped(id)
            Repo.afterChange()
        }
    }

    private fun snooze(context: Context, id: Long) {
        val e = ArmedStore.get(context, Armed.RINGING, id) ?: return
        val at = System.currentTimeMillis() + e.snoozeMinutes * 60_000L
        ArmedStore.remove(context, id, Armed.RINGING)
        AlarmNotices.cancelFallback(context, id)
        AlarmScheduler.scheduleAt(context, id, at, snooze = true, details = e.copy(kind = Armed.SNOOZE, since = 0, after = 0))
        AlarmService.showSnoozeNotification(context, id, at, e.label)
        if (!ArmedStore.unlocked(context)) {
            ArmedStore.log(context, Event("snoozed", id, at))
            return
        }
        Repo.addSnooze(id, at)
        // Edited while ringing: no snooze, so the new time has to be armed now.
        inBackground { if (!DayAlarmRunner.snoozed(id, at)) Repo.afterChange() }
    }

    private fun deliver(context: Context, id: Long, slot: String) {
        val kind = when (slot) {
            AlarmScheduler.SNOOZED -> Armed.SNOOZE
            AlarmScheduler.RECOVER -> Armed.RINGING
            else -> Armed.ALARM
        }
        val entry = ArmedStore.get(context, kind, id)
        // Answered in the meantime.
        if (kind == Armed.RINGING && entry == null) return
        // The clock was put forward under a countdown: it is not time yet.
        val corrected = entry?.let { ArmedStore.corrected(context, it) }
        if (entry != null && corrected != null && corrected - System.currentTimeMillis() > Timers.CLOCK_SLACK) {
            if (ArmedStore.unlocked(context)) inBackground { AlarmScheduler.correctClock(context.applicationContext) }
            else AlarmScheduler.scheduleAt(context, id, corrected, kind == Armed.SNOOZE)
            return
        }

        val now = System.currentTimeMillis()
        val ringing = (entry ?: Armed(Armed.RINGING, id, now)).copy(
            kind = Armed.RINGING, at = if (kind == Armed.RINGING) entry!!.at else now, since = now, elapsed = 0
        )
        // Recorded before the service starts, so a ring cut short from here on is caught up.
        ArmedStore.put(context, ringing)
        if (kind != Armed.RINGING) ArmedStore.remove(context, id, kind)
        if (kind == Armed.ALARM) {
            ArmedStore.setAutoCount(context, id, 0)
            // Before unlock nothing else can arm the one after this.
            if (!ArmedStore.unlocked(context) && ringing.after > now) {
                AlarmScheduler.scheduleAt(context, id, ringing.after, details = ringing.copy(after = 0))
            }
        }
        if (kind == Armed.SNOOZE) {
            if (ArmedStore.unlocked(context)) Repo.removeSnooze(id)
            AlarmService.cancelSnoozeNotification(context, id)
        }
        if (id >= Repo.TIMER_BASE) TimerNotifications.cancel(context, id) // the ring takes over

        try {
            ContextCompat.startForegroundService(
                context,
                Intent(context, AlarmService::class.java)
                    .setAction(AlarmService.ACTION_RING)
                    .putExtra(AlarmScheduler.EXTRA_ID, id)
            )
        } catch (e: Exception) {
            // Without exact alarms the system may refuse a start from the background.
            Log.e("Ledger", "ring service", e)
            AlarmNotices.fallback(context, ringing)
            if (ArmedStore.unlocked(context)) inBackground {
                DayAlarmRunner.fired(id)
                AlarmScheduler.rescheduleAll(context.applicationContext)
            }
            else ArmedStore.log(context, Event("fired", id, now))
        }
    }
}

/** Boot (locked or not), time change, timezone change, app update, exact-alarm permission change: re-arm everything. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        DayGroupsApp.start(context)
        val booted = intent.action == Intent.ACTION_BOOT_COMPLETED || intent.action == Intent.ACTION_LOCKED_BOOT_COMPLETED
        val ctx = context.applicationContext
        inBackground {
            if (!ArmedStore.unlocked(ctx)) AlarmScheduler.rescheduleAll(ctx, booted)
            // The backup can be slow and the app's own start already runs it.
            else Repo.afterChange(booted, backup = !booted)
        }
    }
}
