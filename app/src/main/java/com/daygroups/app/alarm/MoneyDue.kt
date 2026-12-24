package com.daygroups.app.alarm

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.daygroups.app.BudgetRepo
import com.daygroups.app.R
import com.daygroups.app.Repo
import com.daygroups.app.domain.Budget
import com.daygroups.app.domain.Due
import com.daygroups.app.ui.MainActivity
import com.daygroups.app.util.Fmt
import java.time.LocalDateTime

/** Notices for salaries and bills that came due. Nothing is logged until "Log it" is tapped. */
object MoneyDue {
    const val ACTION_LOG = "com.daygroups.app.MONEY_LOG"
    private const val EXTRA_ID = "id"
    private const val EXTRA_MONTH = "month"
    private const val EXTRA_AMOUNT = "amount"
    private const val CHANNEL = "money"
    private const val TAG = "money-due"
    private const val AUTO_NOTICE_ID = Int.MAX_VALUE
    private const val LOGGED_MS = 10_000L
    private const val FLAGS = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE

    fun ensureChannel(ctx: Context) {
        ctx.getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel(CHANNEL, "Salary and bills", NotificationManager.IMPORTANCE_DEFAULT))
    }

    private fun canPost(ctx: Context): Boolean {
        val nm = NotificationManagerCompat.from(ctx)
        return nm.areNotificationsEnabled() && nm.getNotificationChannel(CHANNEL)?.importance != NotificationManager.IMPORTANCE_NONE
    }

    private fun builder(ctx: Context, title: String, text: String): NotificationCompat.Builder {
        val open = Intent(ctx, MainActivity::class.java)
            .setData(Uri.parse("daygroups://budget"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .putExtra(BudgetAlerts.EXTRA_OPEN_BUDGET, true)
        return NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(R.drawable.ic_budget).setColor(ctx.getColor(R.color.money))
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(PendingIntent.getActivity(ctx, 0, open, FLAGS))
            .setAutoCancel(true)
    }

    private fun amount(value: Int) = Fmt.masked(Fmt.cur(value), Repo.budgetHidden)

    fun cancel(ctx: Context, id: Long) = NotificationManagerCompat.from(ctx).cancel(TAG, id.toInt())

    /** One notice each time a month comes due. Nothing is marked as told while notices cannot be shown. */
    @SuppressLint("MissingPermission")
    suspend fun post(ctx: Context) {
        autoPost(ctx) // before the notices, so a reminder that posted itself is not announced as waiting
        if (!canPost(ctx)) return
        val now = LocalDateTime.now()
        val accounts = Repo.database.budget().accounts()
        for (r in Repo.database.budget().reminders()) {
            val newest = Due.toNotify(r, now, Repo.reminderTold(r.id)) ?: continue
            // Months are answered oldest first, so that is the one the button logs.
            val month = Due.pending(r, now.toLocalDate()).first()
            val log = Intent(ctx, ReminderReceiver::class.java).setAction(ACTION_LOG)
                .setData(Uri.parse("daygroups://money/${r.id}"))
                .putExtra(EXTRA_ID, r.id).putExtra(EXTRA_MONTH, month).putExtra(EXTRA_AMOUNT, r.amount)
            val due = Fmt.date(Due.date(month, r.dayOfMonth).toEpochDay())
            NotificationManagerCompat.from(ctx).notify(
                TAG, r.id.toInt(),
                builder(ctx, r.name, "${amount(r.amount)} · ${Budget.accountName(r.account, accounts)} · due $due")
                    .addAction(0, "Log it", PendingIntent.getBroadcast(ctx, 0, log, FLAGS))
                    .build()
            )
            Repo.setReminderTold(r.id, newest)
        }
    }

    /** Posts the months of auto-post reminders that are due, once each, and says so. */
    @SuppressLint("MissingPermission")
    private suspend fun autoPost(ctx: Context) {
        val posted = BudgetRepo.autoPostDue()
        if (posted.isEmpty() || !canPost(ctx)) return
        val text = posted.joinToString("\n") { "${it.note} · ${amount(it.amount)}" }
        NotificationManagerCompat.from(ctx).notify(
            TAG, AUTO_NOTICE_ID, builder(ctx, "Posted automatically", text).build()
        )
    }

    /** The "Log it" button: logs the month and amount the notice showed. */
    @SuppressLint("MissingPermission")
    suspend fun log(ctx: Context, i: Intent) {
        val id = i.getLongExtra(EXTRA_ID, 0)
        val amount = i.getIntExtra(EXTRA_AMOUNT, 0)
        if (BudgetRepo.answer(id, i.getIntExtra(EXTRA_MONTH, 0), amount) == null || !canPost(ctx)) return
        NotificationManagerCompat.from(ctx).notify(
            TAG, id.toInt(),
            builder(ctx, "Logged", amount(amount)).setOnlyAlertOnce(true).setTimeoutAfter(LOGGED_MS).build()
        )
    }
}
