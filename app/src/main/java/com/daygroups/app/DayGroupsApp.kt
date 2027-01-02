package com.daygroups.app

import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.UserManager
import androidx.core.content.ContextCompat
import com.daygroups.app.alarm.AlarmService
import com.daygroups.app.alarm.AutoBackup
import com.daygroups.app.alarm.BudgetAlerts
import com.daygroups.app.alarm.DayAlarmRunner
import com.daygroups.app.alarm.MoneyDue
import com.daygroups.app.alarm.Reminders
import com.daygroups.app.ui.theme.Look
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class DayGroupsApp : Application() {
    private var started = false

    override fun onCreate() {
        super.onCreate()
        // Readable before the first unlock, so the ringing screen knows its look then too.
        Look.load(this)
        AlarmService.ensureChannel(this)
        Reminders.ensureChannel(this)
        BudgetAlerts.ensureChannel(this)
        MoneyDue.ensureChannel(this)
        AutoBackup.ensureChannel(this)
        DayAlarmRunner.ensureChannel(this)
        com.daygroups.app.alarm.PlaceWatch.ensureChannel(this)
        if (getSystemService(UserManager::class.java).isUserUnlocked) {
            start()
        } else {
            // Started before the first unlock to ring: the database waits until then.
            ContextCompat.registerReceiver(
                this,
                object : BroadcastReceiver() {
                    override fun onReceive(context: Context, intent: Intent) = start()
                },
                IntentFilter(Intent.ACTION_USER_UNLOCKED), ContextCompat.RECEIVER_NOT_EXPORTED
            )
        }
    }

    @Synchronized
    fun start() {
        if (started) return
        started = true
        Repo.init(this)
        // Seed on first run, and re-arm every alarm whenever the process starts.
        CoroutineScope(Dispatchers.IO).launch {
            Repo.purgeTrash()
            Repo.afterChange()
            BudgetRepo.seedIfNeeded()
        }
    }

    companion object {
        /** For entry points that may run in a process that was started while the phone was locked. */
        fun start(context: Context) {
            val app = context.applicationContext as DayGroupsApp
            if (app.getSystemService(UserManager::class.java).isUserUnlocked) app.start()
        }
    }
}
