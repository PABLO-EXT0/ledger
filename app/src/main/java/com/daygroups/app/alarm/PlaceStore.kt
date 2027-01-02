package com.daygroups.app.alarm

import android.content.Context
import com.daygroups.app.domain.PlaceAlarm
import com.daygroups.app.domain.PlaceAlarms
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray

/** The place alarms and their history, kept beside the database. Only read after the first unlock. */
object PlaceStore {
    private val state = MutableStateFlow<List<PlaceAlarm>>(emptyList())
    val flow = state.asStateFlow()

    private fun prefs(ctx: Context) = ctx.applicationContext.getSharedPreferences("places", Context.MODE_PRIVATE)

    @Synchronized
    fun all(ctx: Context): List<PlaceAlarm> {
        val stored = PlaceAlarms.fromJson(runCatching { JSONArray(prefs(ctx).getString("list", "[]")) }.getOrNull())
        state.value = stored
        return stored
    }

    private fun write(ctx: Context, list: List<PlaceAlarm>) {
        prefs(ctx).edit().putString("list", PlaceAlarms.toJson(list).toString()).commit()
        state.value = list
    }

    fun get(ctx: Context, id: Long) = all(ctx).find { it.id == id }

    /** Adds one with id 0 under a new id, or replaces the one with its id. */
    @Synchronized
    fun save(ctx: Context, p: PlaceAlarm): PlaceAlarm {
        val list = all(ctx)
        val new = if (p.id != 0L) p else {
            val n = prefs(ctx).getLong("seq", 0) + 1
            prefs(ctx).edit().putLong("seq", n).apply()
            p.copy(id = PlaceAlarms.ID_BASE + n)
        }
        write(ctx, PlaceAlarms.trimmed(if (list.any { it.id == new.id }) list.map { if (it.id == new.id) new else it } else list + new))
        return new
    }

    @Synchronized
    fun remove(ctx: Context, id: Long) = write(ctx, all(ctx).filter { it.id != id })
}
