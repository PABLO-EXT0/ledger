package com.daygroups.app

import android.app.Application
import com.daygroups.app.alarm.AlarmService
import com.daygroups.app.alarm.AutoBackup
import com.daygroups.app.alarm.BudgetAlerts
import com.daygroups.app.alarm.MoneyDue
import com.daygroups.app.alarm.Reminders
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class DayGroupsApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Repo.init(this)
        AlarmService.ensureChannel(this)
        Reminders.ensureChannel(this)
        BudgetAlerts.ensureChannel(this)
        MoneyDue.ensureChannel(this)
        AutoBackup.ensureChannel(this)
        // Seed on first run, and re-arm every alarm whenever the process starts.
        CoroutineScope(Dispatchers.IO).launch {
            Repo.seedIfNeeded()
            Repo.purgeTrash()
            Repo.afterChange()
            RoutineRepo.seedIfNeeded() // after the alarms are armed, so it can never hold them up
            BudgetRepo.seedIfNeeded()
        }
    }
}
