package com.daygroups.app.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import com.daygroups.app.Repo
import com.daygroups.app.domain.DayAlarms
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

/** Fired by AlarmManager; hands off to the foreground service that plays the sound. */
class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getLongExtra(AlarmScheduler.EXTRA_ID, -1L)
        if (id < 0) return
        if (intent.action == AlarmService.ACTION_CANCEL_SNOOZE) {
            Repo.init(context)
            Repo.removeSnooze(id)
            AlarmScheduler.cancelSnooze(context, id)
            AlarmService.cancelSnoozeNotification(context, id)
            // For a one-day alarm, calling off the snooze is stopping it.
            if (DayAlarms.isDayAlarm(id)) {
                val pending = goAsync()
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        DayAlarmRunner.stopped(id)
                        Repo.afterChange()
                    } finally {
                        pending.finish()
                    }
                }
            }
            return
        }
        if (id >= Repo.TIMER_BASE) {
            Repo.init(context)
            if (TimerGuard.early(context, id)) return // the clock jumped forward
            TimerNotifications.cancel(context, id) // the ring takes over
            TimerGuard.markRang(context, id)
        }
        ContextCompat.startForegroundService(
            context,
            Intent(context, AlarmService::class.java)
                .setAction(AlarmService.ACTION_RING)
                .putExtra(AlarmScheduler.EXTRA_ID, id)
        )
    }
}

/** Boot, time change, timezone change, app update, exact-alarm permission change: re-arm everything. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        Repo.init(context)
        val booted = intent.action == Intent.ACTION_BOOT_COMPLETED
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                Repo.afterChange(booted)
            } finally {
                pending.finish()
            }
        }
    }
}
