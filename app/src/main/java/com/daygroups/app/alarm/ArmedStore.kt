package com.daygroups.app.alarm

import android.content.Context
import android.content.SharedPreferences
import android.os.SystemClock
import android.os.UserManager
import android.provider.Settings
import com.daygroups.app.Repo
import com.daygroups.app.domain.Armed
import com.daygroups.app.domain.Event
import com.daygroups.app.domain.Recoveries

/**
 * The [Armed] entries, in device-protected storage (readable before the first unlock). It only ever mirrors what
 * was armed: cancelling removes, and every reschedule drops entries the database no longer backs.
 */
object ArmedStore {
    private const val EVENTS = "events"

    private fun prefs(ctx: Context): SharedPreferences = ctx.applicationContext.createDeviceProtectedStorageContext()
        .getSharedPreferences("armed", Context.MODE_PRIVATE)

    fun unlocked(ctx: Context): Boolean = ctx.getSystemService(UserManager::class.java).isUserUnlocked

    fun bootCount(ctx: Context): Int = Settings.Global.getInt(ctx.contentResolver, Settings.Global.BOOT_COUNT, 0)

    @Synchronized
    fun all(ctx: Context): List<Armed> = prefs(ctx).all.entries
        .filter { it.key[0] in "asr" }
        .mapNotNull { (it.value as? String)?.let(Armed::parse) }

    @Synchronized
    fun get(ctx: Context, kind: Char, id: Long): Armed? = prefs(ctx).getString("$kind$id", null)?.let(Armed::parse)

    @Synchronized
    fun put(ctx: Context, e: Armed) {
        prefs(ctx).edit().putString(e.key, e.toJson()).commit()
    }

    @Synchronized
    fun remove(ctx: Context, id: Long, vararg kinds: Char) {
        val edit = prefs(ctx).edit()
        kinds.forEach { edit.remove("$it$id") }
        edit.commit()
    }

    /** A snooze or a timer counts time, so it must survive the clock being changed. */
    fun relative(kind: Char, id: Long) = kind == Armed.SNOOZE || (kind == Armed.ALARM && id >= Repo.TIMER_BASE)

    /** Records that [id] is armed for [at]. Details not given are kept from the earlier entry. */
    @Synchronized
    fun arm(ctx: Context, kind: Char, id: Long, at: Long, details: Armed? = null) {
        val old = get(ctx, kind, id)
        val base = details ?: old ?: Armed(kind, id, at)
        val boot = bootCount(ctx)
        // The anchor is only taken when the time is first set; re-arming it must not follow a changed clock.
        val elapsed = when {
            !relative(kind, id) -> 0L
            old != null && old.at == at && old.boot == boot && old.elapsed != 0L -> old.elapsed
            else -> SystemClock.elapsedRealtime() + (at - System.currentTimeMillis())
        }
        put(ctx, base.copy(kind = kind, id = id, at = at, elapsed = elapsed, boot = boot))
    }

    /** The new wall time of countdown [e] if the clock moved under it, else null. */
    fun corrected(ctx: Context, e: Armed): Long? = if (!relative(e.kind, e.id)) null else
        Recoveries.corrected(e, System.currentTimeMillis(), SystemClock.elapsedRealtime(), bootCount(ctx))

    // ---- auto-snooze count --------------------------------------------------------------------

    @Synchronized
    fun autoCount(ctx: Context, id: Long): Int = prefs(ctx).getInt("count$id", 0)

    @Synchronized
    fun setAutoCount(ctx: Context, id: Long, n: Int) {
        val edit = prefs(ctx).edit()
        if (n == 0) edit.remove("count$id") else edit.putInt("count$id", n)
        edit.commit()
    }

    // ---- answered while locked ----------------------------------------------------------------

    @Synchronized
    fun events(ctx: Context): List<Event> = Recoveries.parseEvents(prefs(ctx).getString(EVENTS, "").orEmpty())

    @Synchronized
    fun log(ctx: Context, e: Event) {
        prefs(ctx).edit().putString(EVENTS, Recoveries.formatEvents(events(ctx) + e)).commit()
    }

    /** Drops the first [n] events, which have been applied. */
    @Synchronized
    fun applied(ctx: Context, n: Int) {
        prefs(ctx).edit().putString(EVENTS, Recoveries.formatEvents(events(ctx).drop(n))).commit()
    }
}
