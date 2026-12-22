package com.daygroups.app.alarm

import android.content.Context
import android.os.SystemClock
import android.provider.Settings
import com.daygroups.app.domain.Timers

/**
 * Moves the saved timers with the wall clock as soon as they are read. [AlarmScheduler.correctClock] moves them one at
 * a time, and saving after the first could drop another that only looks ended.
 */
object TimerGuard {
    private fun prefs(ctx: Context) = ctx.getSharedPreferences("timer_guard", Context.MODE_PRIVATE)

    /**
     * How far the wall clock jumped since the last call within this boot, 0 if it did not.
     * Each jump is returned once, so the caller must apply it to the stored timers.
     */
    @Synchronized
    fun clockShift(ctx: Context): Long {
        val p = prefs(ctx)
        val offset = System.currentTimeMillis() - SystemClock.elapsedRealtime()
        val boot = Settings.Global.getInt(ctx.contentResolver, Settings.Global.BOOT_COUNT, 0)
        val known = p.contains("offset") && p.getInt("boot", -1) == boot
        val shift = Timers.clockShift(if (known) p.getLong("offset", offset) else null, offset)
        if (!known || shift != 0L) p.edit().putLong("offset", offset).putInt("boot", boot).apply()
        return shift
    }
}
