package com.daygroups.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.text.format.DateFormat
import android.widget.RemoteViews
import com.daygroups.app.R
import com.daygroups.app.Repo
import com.daygroups.app.RoutineRepo
import com.daygroups.app.alarm.Reminders
import com.daygroups.app.domain.DayAlarms
import java.time.ZoneId
import com.daygroups.app.domain.Routine
import com.daygroups.app.domain.Schedule
import com.daygroups.app.ui.MainActivity
import com.daygroups.app.ui.theme.Look
import com.daygroups.app.util.Fmt
import java.time.LocalDate
import java.time.LocalDateTime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** A widget may be drawn in a process that has not read the look yet. */
private fun classic(ctx: Context): Boolean {
    Look.load(ctx)
    return Look.classic
}

/** Home screen widget: shows the active group(s); tap to switch to the next group. */
class DayGroupsWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try { update(context) } finally { pending.finish() }
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == ACTION_CYCLE) {
            com.daygroups.app.DayGroupsApp.start(context)
            Repo.init(context)
            val pending = goAsync()
            CoroutineScope(Dispatchers.IO).launch {
                try { Repo.cycleActiveGroup() } finally { pending.finish() }
            }
        } else {
            super.onReceive(context, intent)
        }
    }

    companion object {
        const val ACTION_CYCLE = "com.daygroups.app.widget.CYCLE"

        suspend fun update(ctx: Context) {
            val mgr = AppWidgetManager.getInstance(ctx)
            val ids = mgr.getAppWidgetIds(ComponentName(ctx, DayGroupsWidget::class.java))
            if (ids.isEmpty()) return
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            val cycle = PendingIntent.getBroadcast(
                ctx, 0, Intent(ctx, DayGroupsWidget::class.java).setAction(ACTION_CYCLE), flags
            )
            val open = PendingIntent.getActivity(ctx, 1, Intent(ctx, MainActivity::class.java), flags)
            val views = RemoteViews(ctx.packageName, if (classic(ctx)) R.layout.widget_day_groups_classic else R.layout.widget_day_groups)
            views.setTextViewText(R.id.widget_active, Repo.activeNames() ?: "All groups off")
            views.setContentDescription(R.id.widget_root, "Ledger day groups. Active: ${Repo.activeNames() ?: "all groups off"}. Tap to switch to the next group.")
            views.setOnClickPendingIntent(R.id.widget_root, cycle)
            views.setOnClickPendingIntent(R.id.widget_title, open)
            ids.forEach { mgr.updateAppWidget(it, views) }
        }
    }
}

/** Compact home screen widget: shows next alarm, routine progress, and quick expense. */
class TodayWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                Repo.init(context)
                update(context)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val EXTRA_OPEN_ALARMS = "open_alarms"
        private const val ACTION_ADD_EXPENSE = "com.daygroups.app.ADD_EXPENSE"

        private fun activityIntent(ctx: Context): Intent =
            Intent(ctx, MainActivity::class.java).addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            )

        suspend fun update(ctx: Context) {
            val mgr = AppWidgetManager.getInstance(ctx)
            val ids = mgr.getAppWidgetIds(ComponentName(ctx, TodayWidget::class.java))
            if (ids.isEmpty()) return
            Repo.init(ctx)

            val now = LocalDateTime.now()
            val next = DayAlarms.next(
                // No "ringing now" minute: nothing redraws the widget when it ends.
                Schedule.upcoming(
                    Repo.dao.groups(), Repo.dao.alarms(), now, Repo.exclusiveDays, Repo.scheduleOverride(), graceSeconds = 0
                ),
                Repo.dao.dayAlarms(), now, ZoneId.systemDefault()
            )
            val alarmTime: String
            val alarmLabel: String
            if (next == null) {
                alarmTime = "No alarms"
                alarmLabel = ""
            } else {
                alarmTime = Fmt.time(next.trigger.hour, next.trigger.minute, DateFormat.is24HourFormat(ctx))
                val baseLabel = next.alarm.label.ifBlank { "Alarm" }
                alarmLabel = if (next.trigger.toLocalDate() != LocalDate.now()) {
                    "${Fmt.badge(next.trigger, now)} · $baseLabel"
                } else {
                    baseLabel
                }
            }

            val today = RoutineRepo.today()
            val routineDao = Repo.database.routine()
            val (done, due) = Routine.progress(routineDao.products(), routineDao.logsOn(today.toEpochDay()), today)
            val routineText = if (due == 0) "Nothing due" else "$done / $due done"

            val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            val openAlarm = PendingIntent.getActivity(
                ctx, 10,
                activityIntent(ctx).setData(Uri.parse("daygroups://alarms")).putExtra(EXTRA_OPEN_ALARMS, true),
                flags
            )
            val openRoutine = PendingIntent.getActivity(
                ctx,
                11,
                activityIntent(ctx)
                    .setData(Uri.parse("daygroups://routine"))
                    .putExtra(Reminders.EXTRA_OPEN_ROUTINE, true),
                flags
            )
            val addExpense = PendingIntent.getActivity(
                ctx,
                12,
                activityIntent(ctx)
                    .setAction(ACTION_ADD_EXPENSE)
                    .setData(Uri.parse("daygroups://expense")),
                flags
            )

            val views = RemoteViews(ctx.packageName, if (classic(ctx)) R.layout.widget_today_classic else R.layout.widget_today)
            views.setTextViewText(R.id.today_alarm_time, alarmTime)
            views.setTextViewText(R.id.today_alarm_label, alarmLabel)
            views.setTextViewText(R.id.today_routine_progress, routineText)
            views.setContentDescription(R.id.today_alarm_row, "Next alarm: $alarmTime $alarmLabel. Opens alarms.")
            views.setContentDescription(R.id.today_routine_row, "Routine progress: $routineText. Opens routine.")
            views.setOnClickPendingIntent(R.id.today_alarm_row, openAlarm)
            views.setOnClickPendingIntent(R.id.today_routine_row, openRoutine)
            views.setOnClickPendingIntent(R.id.today_add_expense, addExpense)
            ids.forEach { mgr.updateAppWidget(it, views) }
        }
    }
}

/** Quick Settings tile: tap to switch to the next group. */
class DayGroupsTile : TileService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onStartListening() {
        super.onStartListening()
        com.daygroups.app.DayGroupsApp.start(this)
        render()
    }

    override fun onClick() {
        super.onClick()
        com.daygroups.app.DayGroupsApp.start(this)
        scope.launch {
            Repo.cycleActiveGroup()
            renderNow()
        }
    }

    private fun render() { scope.launch { renderNow() } }

    private suspend fun renderNow() {
        val name = Repo.activeNames()
        withContext(Dispatchers.Main) {
            val t = qsTile ?: return@withContext
            t.label = getString(R.string.tile_label)
            if (Build.VERSION.SDK_INT >= 29) t.subtitle = name ?: "All groups off"
            t.state = if (name != null) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
            t.updateTile()
        }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        fun refresh(ctx: Context) {
            try {
                TileService.requestListeningState(ctx, ComponentName(ctx, DayGroupsTile::class.java))
            } catch (_: Exception) { }
        }
    }
}
