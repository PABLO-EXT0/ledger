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
import com.daygroups.app.R
import com.daygroups.app.Repo
import com.daygroups.app.domain.Budget
import com.daygroups.app.ui.MainActivity
import com.daygroups.app.util.Fmt
import java.time.YearMonth

/** Notices for monthly spending limits: one per step (80%, 100%) per limit per month. */
object BudgetAlerts {
    const val EXTRA_OPEN_BUDGET = "open_budget"
    private const val CHANNEL = "budget"
    private const val TAG = "budget-limit"

    fun ensureChannel(ctx: Context) {
        ctx.getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel(CHANNEL, "Budget limits", NotificationManager.IMPORTANCE_DEFAULT))
    }

    /** For a deleted limit: its notice goes, and a new one with this name starts over. */
    fun clear(ctx: Context, name: String) {
        NotificationManagerCompat.from(ctx).cancel(TAG, name.hashCode())
        Repo.setLimitAlerted("${YearMonth.now()}/$name", 0)
    }

    /** Nothing is marked as told while notices cannot be shown. */
    @SuppressLint("MissingPermission")
    suspend fun post(ctx: Context) {
        val nm = NotificationManagerCompat.from(ctx)
        val dao = Repo.database.budget()
        val month = YearMonth.now()
        val categories = dao.categories()
        val entries = dao.entries()
        // A raised limit or a deleted entry: forget the higher step and take its notice down.
        for ((name, level) in Budget.lowered(categories, entries, month) { Repo.limitAlerted("$month/$it") }) {
            nm.cancel(TAG, name.hashCode())
            Repo.setLimitAlerted("$month/$name", level)
        }
        if (!nm.areNotificationsEnabled() || nm.getNotificationChannel(CHANNEL)?.importance == NotificationManager.IMPORTANCE_NONE) return
        val due = Budget.alerts(categories, entries, month) { Repo.limitAlerted("$month/$it") }
        if (due.isEmpty()) return
        val open = Intent(ctx, MainActivity::class.java)
            .setData(Uri.parse("daygroups://budget"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .putExtra(EXTRA_OPEN_BUDGET, true)
        val tap = PendingIntent.getActivity(ctx, 0, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        for (a in due) {
            val name = a.name.ifEmpty { "Total spending" }
            nm.notify(
                TAG, a.name.hashCode(),
                NotificationCompat.Builder(ctx, CHANNEL)
                    .setSmallIcon(R.drawable.ic_budget).setColor(ctx.getColor(R.color.money))
                    .setContentTitle(if (a.level >= 2) "$name: limit reached" else "$name: 80% of limit used")
                    .setContentText(
                        "${Fmt.masked(Fmt.money(a.spent), Repo.budgetHidden)} of ${Fmt.masked(Fmt.cur(a.limit), Repo.budgetHidden)} this month"
                    )
                    .setContentIntent(tap)
                    .setAutoCancel(true)
                    .build()
            )
            Repo.setLimitAlerted("$month/${a.name}", a.level)
        }
    }
}
