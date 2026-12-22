package com.daygroups.app.util

import android.app.AlarmManager
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import com.daygroups.app.alarm.AlarmService

object Perms {
    /** Also false if the Alarms category was turned down, which leaves no heads-up or full-screen stop screen. */
    fun notifications(ctx: Context) =
        NotificationManagerCompat.from(ctx).areNotificationsEnabled() && AlarmService.channelUsable(ctx)

    fun exact(ctx: Context): Boolean = Build.VERSION.SDK_INT < 31 ||
        (ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager).canScheduleExactAlarms()

    fun fullScreen(ctx: Context): Boolean = Build.VERSION.SDK_INT < 34 ||
        (ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).canUseFullScreenIntent()

    fun battery(ctx: Context): Boolean =
        (ctx.getSystemService(Context.POWER_SERVICE) as PowerManager).isIgnoringBatteryOptimizations(ctx.packageName)

    fun missing(ctx: Context): List<String> = buildList {
        if (!notifications(ctx)) add("Notifications")
        if (!exact(ctx)) add("Exact alarms")
        if (!fullScreen(ctx)) add("Full-screen alarm")
        if (!battery(ctx)) add("Battery optimization")
    }

    private fun pkg(ctx: Context) = Uri.parse("package:${ctx.packageName}")

    private fun open(ctx: Context, intent: Intent) {
        try { ctx.startActivity(intent) } catch (e: Exception) { appDetails(ctx) }
    }

    fun appDetails(ctx: Context) {
        try { ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkg(ctx))) } catch (_: Exception) {}
    }

    fun notificationSettings(ctx: Context) = open(
        ctx, Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName)
    )

    fun exactSettings(ctx: Context) {
        if (Build.VERSION.SDK_INT >= 31) open(ctx, Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, pkg(ctx)))
    }

    fun fullScreenSettings(ctx: Context) {
        if (Build.VERSION.SDK_INT >= 34) open(ctx, Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, pkg(ctx)))
    }

    fun batterySettings(ctx: Context) =
        open(ctx, Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, pkg(ctx)))

    private val OEM_AUTOSTART = listOf(
        "com.miui.securitycenter" to "com.miui.permcenter.autostart.AutoStartManagementActivity",
        "com.coloros.safecenter" to "com.coloros.safecenter.permission.startup.StartupAppListActivity",
        "com.coloros.safecenter" to "com.coloros.safecenter.startupapp.StartupAppListActivity",
        "com.oplus.safecenter" to "com.oplus.safecenter.permission.startup.StartupAppListActivity",
        "com.oppo.safe" to "com.oppo.safe.permission.startup.StartupAppListActivity",
        "com.vivo.permissionmanager" to "com.vivo.permissionmanager.activity.BgStartUpManagerActivity",
        "com.huawei.systemmanager" to "com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity"
    )

    /** Best effort: tries known OEM auto-start screens, falls back to the system settings page for this app. */
    fun autostart(ctx: Context) {
        for ((p, c) in OEM_AUTOSTART) {
            try {
                ctx.startActivity(Intent().setComponent(ComponentName(p, c)))
                return
            } catch (_: Exception) { }
        }
        appDetails(ctx)
    }
}

