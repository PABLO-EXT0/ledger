package com.daygroups.app.alarm

import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.daygroups.app.R
import com.daygroups.app.Repo
import com.daygroups.app.RoutineRepo
import com.daygroups.app.domain.Backups
import com.daygroups.app.domain.Due
import com.daygroups.app.domain.Routine
import com.daygroups.app.domain.Schedule
import com.daygroups.app.ui.MainActivity
import com.daygroups.app.util.Fmt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.LocalDateTime

/** Routine slot reminders and their notifications; also arms the other daily checks. */
object Reminders {
    const val EXTRA_OPEN_ROUTINE = "open_routine"
    const val ACTION_SLOT = "com.daygroups.app.ROUTINE_SLOT"
    const val ACTION_STOCK = "com.daygroups.app.ROUTINE_STOCK"
    const val ACTION_MONEY = "com.daygroups.app.MONEY_CHECK"
    const val ACTION_BACKUP = "com.daygroups.app.AUTO_BACKUP"
    const val ACTION_DAY = "com.daygroups.app.DAY_ROLLOVER"
    const val ACTION_ALL_DONE = "com.daygroups.app.ROUTINE_ALL_DONE"
    const val ACTION_UNDO_DONE = "com.daygroups.app.ROUTINE_UNDO_DONE"
    const val EXTRA_IDS = "ids"
    private const val UNDO_MS = 10_000L
    const val EXTRA_SLOT = "slot"
    const val EXTRA_DAY = "day"

    private const val CHANNEL = "routine"
    private const val TAG_SLOT = "routine-slot"
    private const val TAG_LOW = "routine-low"
    private const val TAG_TEST = "routine-test"
    private const val STOCK_CHECK = 12 * 60
    private const val FLAGS = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE

    fun ensureChannel(ctx: Context) {
        ctx.getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel(CHANNEL, "Routine", NotificationManager.IMPORTANCE_DEFAULT))
    }

    /** The data Uri keeps these PendingIntents apart from each other and from the alarm ones. */
    private fun intent(ctx: Context, action: String, path: String) =
        Intent(ctx, ReminderReceiver::class.java).setAction(action).setData(Uri.parse("daygroups://routine/$path"))

    /** Arms the next reminder of each enabled slot and the daily checks. Safe to call any time. */
    fun rescheduleAll(ctx: Context) {
        for (slot in 0..2) {
            val i = intent(ctx, ACTION_SLOT, "slot/$slot").putExtra(EXTRA_SLOT, slot)
            val minutes = if (Repo.reminderOn(slot)) Repo.reminderTime(slot) else null
            Repo.setReminderArmed(slot, arm(ctx, i, minutes, Repo.reminderArmed(slot)))
        }
        arm(ctx, intent(ctx, ACTION_STOCK, "stock"), STOCK_CHECK)
        arm(ctx, intent(ctx, ACTION_MONEY, "money"), Due.HOUR * 60)
        arm(ctx, intent(ctx, ACTION_BACKUP, "backup"), if (Repo.backupFolder != null) Backups.TIME else null)
        // The widget's "tomorrow" and counts change at midnight and when the routine day turns.
        armRefresh(ctx, 0)
        armRefresh(ctx, Routine.DAY_START_HOUR)
    }

    /** Does not wake the phone: it runs when the phone is next awake, which is when the widget can be seen. */
    private fun armRefresh(ctx: Context, hour: Int) {
        val op = PendingIntent.getBroadcast(ctx, 0, intent(ctx, ACTION_DAY, "day/$hour"), FLAGS)
        val next = Schedule.epochSecond(Routine.nextAt(hour * 60, LocalDateTime.now())) * 1000
        ctx.getSystemService(AlarmManager::class.java).set(AlarmManager.RTC, next, op)
    }

    /** Returns the epoch ms armed, 0 if [minutes] is null and the reminder was cancelled. */
    private fun arm(ctx: Context, i: Intent, minutes: Int?, armed: Long = 0): Long {
        val am = ctx.getSystemService(AlarmManager::class.java)
        val op = PendingIntent.getBroadcast(ctx, 0, i, FLAGS)
        if (minutes == null) {
            am.cancel(op)
            return 0
        }
        val next = Schedule.epochSecond(Routine.nextAt(minutes, LocalDateTime.now())) * 1000
        val at = Routine.armAt(next, armed, System.currentTimeMillis())
        try {
            if (AlarmScheduler.canExact(ctx)) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, op)
            else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, op)
        } catch (e: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, op)
        }
        return at
    }

    private fun canPost(ctx: Context): Boolean {
        val nm = NotificationManagerCompat.from(ctx)
        return nm.areNotificationsEnabled() &&
            nm.getNotificationChannel(CHANNEL)?.importance != NotificationManager.IMPORTANCE_NONE
    }

    private fun builder(ctx: Context, title: String, text: String): NotificationCompat.Builder {
        val open = Intent(ctx, MainActivity::class.java)
            .setData(Uri.parse("daygroups://routine"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .putExtra(EXTRA_OPEN_ROUTINE, true)
        return NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(R.drawable.ic_clock).setColor(ctx.getColor(R.color.routine))
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(PendingIntent.getActivity(ctx, 0, open, FLAGS))
            .setAutoCancel(true)
    }

    @SuppressLint("MissingPermission") // every caller checks canPost()
    private fun post(ctx: Context, tag: String, id: Int, n: NotificationCompat.Builder) =
        NotificationManagerCompat.from(ctx).notify(tag, id, n.build())

    fun cancelSlot(ctx: Context, slot: Int) = NotificationManagerCompat.from(ctx).cancel(TAG_SLOT, slot)

    /** Brings shown notices up to date after ticks, stock or products changed. Never alerts again. */
    suspend fun refresh(ctx: Context) {
        val shown = ctx.getSystemService(NotificationManager::class.java).activeNotifications
            .filter { it.tag == TAG_SLOT || it.tag == TAG_LOW }
        if (shown.isEmpty()) return
        val day = RoutineRepo.today()
        val dao = Repo.database.routine()
        val products = dao.products()
        val logs = dao.logsOn(day.toEpochDay())
        val nm = NotificationManagerCompat.from(ctx)
        for (n in shown) {
            if (n.tag == TAG_LOW) {
                val p = products.find { it.id.toInt() == n.id }
                if (p == null || !Routine.isLow(Routine.effective(p, logs))) nm.cancel(TAG_LOW, n.id)
            } else {
                val due = Routine.pending(products, logs, n.id, day)
                val text = n.notification.extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()
                if (due.isEmpty()) cancelSlot(ctx, n.id)
                else if (text != due.joinToString(", ") { it.name }) showSlot(ctx, n.id, alert = false)
            }
        }
    }

    /** Shows what [slot] still asks for today; removes the notification when that is nothing. */
    suspend fun showSlot(ctx: Context, slot: Int, alert: Boolean = true) {
        RoutineRepo.settle()
        val day = RoutineRepo.today()
        val dao = Repo.database.routine()
        val due = Routine.pending(dao.products(), dao.logsOn(day.toEpochDay()), slot, day)
        if (due.isEmpty() || !canPost(ctx)) {
            cancelSlot(ctx, slot)
            return
        }
        val done = intent(ctx, ACTION_ALL_DONE, "done/$slot").putExtra(EXTRA_SLOT, slot).putExtra(EXTRA_DAY, day.toEpochDay())
        post(
            ctx, TAG_SLOT, slot,
            builder(ctx, "${Fmt.SLOT_NAMES[slot]} routine", due.joinToString(", ") { it.name })
                .setOnlyAlertOnce(!alert)
                .addAction(0, "All done", PendingIntent.getBroadcast(ctx, 0, done, FLAGS))
        )
    }

    /** Replaces [slot]'s notification with "marked done" and a short chance to take that back. */
    fun showDone(ctx: Context, slot: Int, day: Long, ids: LongArray) {
        if (ids.isEmpty() || !canPost(ctx)) {
            cancelSlot(ctx, slot)
            return
        }
        val undo = intent(ctx, ACTION_UNDO_DONE, "undo/$slot")
            .putExtra(EXTRA_SLOT, slot).putExtra(EXTRA_DAY, day).putExtra(EXTRA_IDS, ids)
        post(
            ctx, TAG_SLOT, slot,
            builder(ctx, "${Fmt.SLOT_NAMES[slot]} routine", "Marked done")
                .setOnlyAlertOnce(true)
                .setTimeoutAfter(UNDO_MS)
                .addAction(0, "Undo", PendingIntent.getBroadcast(ctx, 0, undo, FLAGS))
        )
    }

    /** One notice per product that just became low. Nothing is marked as warned while notices cannot be shown. */
    suspend fun postLowStock(ctx: Context) {
        if (!canPost(ctx)) return
        for (p in RoutineRepo.newlyLow()) {
            val days = Routine.daysLeft(p) ?: continue
            post(ctx, TAG_LOW, p.id.toInt(), builder(ctx, "Running low", "${p.name}: about $days day${if (days == 1) "" else "s"} left"))
        }
    }

    /** False if notifications are blocked. */
    fun test(ctx: Context): Boolean {
        if (!canPost(ctx)) return false
        post(ctx, TAG_TEST, 0, builder(ctx, "Routine test", "Reminders and stock warnings will look like this."))
        return true
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        Repo.init(context)
        val slot = intent.getIntExtra(Reminders.EXTRA_SLOT, -1)
        // Delivered: cleared here, before anything can re-arm.
        if (intent.action == Reminders.ACTION_SLOT && slot in 0..2) Repo.setReminderArmed(slot, 0)
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                when (intent.action) {
                    Reminders.ACTION_SLOT -> if (slot in 0..2) {
                        Reminders.showSlot(context, slot)
                        Repo.afterChange() // arms tomorrow's
                    }
                    Reminders.ACTION_STOCK, Reminders.ACTION_MONEY, Reminders.ACTION_BACKUP, Reminders.ACTION_DAY,
                    DayAlarmRunner.ACTION_SWEEP -> Repo.afterChange()
                    MoneyDue.ACTION_LOG -> MoneyDue.log(context, intent)
                    Reminders.ACTION_ALL_DONE -> if (slot in 0..2) {
                        val day = intent.getLongExtra(Reminders.EXTRA_DAY, -1L)
                        Reminders.showDone(context, slot, day, RoutineRepo.allDone(slot, day))
                    }
                    Reminders.ACTION_UNDO_DONE -> if (slot in 0..2) {
                        RoutineRepo.undoAllDone(slot, intent.getLongExtra(Reminders.EXTRA_DAY, -1L),
                            intent.getLongArrayExtra(Reminders.EXTRA_IDS) ?: LongArray(0))
                        Reminders.showSlot(context, slot)
                    }
                }
            } finally {
                pending.finish()
            }
        }
    }
}
