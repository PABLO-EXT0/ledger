package com.daygroups.app.alarm

import android.content.Context
import android.util.Log
import com.daygroups.app.domain.Routine
import java.time.LocalDateTime
import org.json.JSONObject

/**
 * How many alarms rang and timers ran out on each day, for the jars of the Sand look. It is kept beside the data, not in
 * it, so that the database stays as it is; device-protected, as an alarm can ring before the first unlock.
 */
object RangLog {
    private const val KEEP_DAYS = 800

    private fun prefs(ctx: Context) =
        ctx.applicationContext.createDeviceProtectedStorageContext().getSharedPreferences("rang", Context.MODE_PRIVATE)

    /** Never throws: nothing here may get in the way of an alarm. */
    fun add(ctx: Context, timer: Boolean, now: LocalDateTime = LocalDateTime.now()) {
        try {
            val p = prefs(ctx)
            val day = Routine.routineDay(now).toEpochDay()
            val key = (if (timer) "t" else "a") + day
            val edit = p.edit().putInt(key, p.getInt(key, 0) + 1)
            p.all.keys.filter { (it.drop(1).toLongOrNull() ?: day) < day - KEEP_DAYS }.forEach { edit.remove(it) }
            edit.apply()
        } catch (e: Exception) {
            Log.e("Ledger", "rang log", e)
        }
    }

    /** Day to (alarms, timers). */
    fun all(ctx: Context): Map<Long, Pair<Int, Int>> {
        val out = HashMap<Long, Pair<Int, Int>>()
        prefs(ctx).all.forEach { (key, v) ->
            val day = key.drop(1).toLongOrNull() ?: return@forEach
            val n = v as? Int ?: return@forEach
            val old = out[day] ?: (0 to 0)
            out[day] = if (key.startsWith("t")) old.first to n else n to old.second
        }
        return out
    }

    fun export(ctx: Context): JSONObject = JSONObject().also { o -> prefs(ctx).all.forEach { (k, v) -> o.put(k, v) } }

    /** Adds what a backup knows; where both know a day, the larger count stays. */
    fun import(ctx: Context, o: JSONObject?) {
        if (o == null) return
        val p = prefs(ctx)
        val edit = p.edit()
        o.keys().forEach { k -> if (k.length > 1 && (k[0] == 'a' || k[0] == 't')) edit.putInt(k, maxOf(p.getInt(k, 0), o.optInt(k))) }
        edit.apply()
    }
}
