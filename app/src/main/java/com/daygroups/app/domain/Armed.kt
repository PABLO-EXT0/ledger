package com.daygroups.app.domain

import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.abs

/**
 * One thing the phone owes the user a sound for. Kept in device-protected storage, so it can be armed again
 * before the first unlock after a restart, and so one that was never delivered or answered is noticed.
 */
data class Armed(
    val kind: Char,
    val id: Long,
    /** Wall clock millis it is due (for [RINGING]: when it came due). */
    val at: Long,
    val label: String = "Alarm",
    val group: String = "",
    val timeText: String = "",
    val vibrate: Boolean = true,
    val snoozeMinutes: Int = 10,
    /** Custom sound; not usable before the first unlock. */
    val sound: String? = null,
    /** Elapsed-realtime target of a countdown (snooze or timer) in boot number [boot], 0 if none. */
    val elapsed: Long = 0,
    val boot: Int = 0,
    /** Wall clock millis it was last handed to AlarmManager or the service as [RINGING]. */
    val since: Long = 0,
    /** The occurrence after this one, armed if this one rings before the first unlock. 0 if none. */
    val after: Long = 0
) {
    val key get() = "$kind$id"

    fun toJson(): String = JSONObject()
        .put("k", kind.toString()).put("id", id).put("at", at).put("label", label).put("group", group)
        .put("time", timeText).put("vib", vibrate).put("snz", snoozeMinutes).put("sound", sound ?: "")
        .put("el", elapsed).put("boot", boot).put("since", since).put("after", after)
        .toString()

    companion object {
        /** A regular trigger. */
        const val ALARM = 'a'
        /** A snoozed one. */
        const val SNOOZE = 's'
        /** Came due and not yet stopped, snoozed or reported as missed. */
        const val RINGING = 'r'

        fun parse(s: String): Armed? = try {
            val o = JSONObject(s)
            Armed(
                o.getString("k")[0], o.getLong("id"), o.getLong("at"), o.optString("label"), o.optString("group"),
                o.optString("time"), o.optBoolean("vib", true), o.optInt("snz", 10),
                o.optString("sound").ifEmpty { null }, o.optLong("el"), o.optInt("boot"), o.optLong("since"), o.optLong("after")
            )
        } catch (e: Exception) {
            null
        }
    }
}

/** What to do about a stored entry. */
enum class Recovery { NOTHING, HOLD, RING, MISSED }

/** Something answered before the first unlock, to be written to the database afterwards. */
data class Event(val type: String, val id: Long, val value: Long = 0)

object Recoveries {
    /** A trigger this fresh may still be on its way from the system. */
    const val IN_FLIGHT_MS = 90_000L
    /** How long a just-handed-over ring has to reach the service. */
    const val HANDOVER_MS = 30_000L
    /** Up to this late it still rings; later it is only reported. */
    const val RECENT_MS = 15 * 60_000L
    /** Times an unanswered ring comes back by itself before it is reported as missed. */
    const val MAX_AUTO_SNOOZES = 2

    fun decide(e: Armed, now: Long, booted: Boolean, ringingNow: Boolean): Recovery {
        if (ringingNow) return Recovery.NOTHING
        if (e.kind == Armed.RINGING) {
            if (!booted && now - e.since < HANDOVER_MS) return Recovery.NOTHING
        } else {
            if (e.at > now) return Recovery.NOTHING
            if (!booted && now - e.at < IN_FLIGHT_MS) return Recovery.HOLD
        }
        return if (now - e.at <= RECENT_MS) Recovery.RING else Recovery.MISSED
    }

    /**
     * The wall time a countdown should now have, if the clock was changed since it was armed; null if it is fine
     * or cannot be told (another boot).
     */
    fun corrected(e: Armed, wallNow: Long, elapsedNow: Long, boot: Int): Long? {
        if (e.kind == Armed.RINGING || e.elapsed == 0L || e.boot != boot) return null
        val at = wallNow + (e.elapsed - elapsedNow)
        return if (abs(at - e.at) > 5_000) at else null
    }

    fun formatEvents(events: List<Event>): String = JSONArray().also { a ->
        events.forEach { a.put(JSONObject().put("t", it.type).put("id", it.id).put("v", it.value)) }
    }.toString()

    fun parseEvents(s: String): List<Event> = try {
        val a = JSONArray(s)
        (0 until a.length()).map { a.getJSONObject(it).let { o -> Event(o.getString("t"), o.getLong("id"), o.optLong("v")) } }
    } catch (e: Exception) {
        emptyList()
    }
}

/**
 * Everything that is ringing: [current] is the one shown, the rest wait their turn. An alarm goes before a timer,
 * and nothing that rings is ever replaced or forgotten.
 */
class RingQueue<T>(private val idOf: (T) -> Long, private val isTimer: (T) -> Boolean) {
    var current: T? = null
        private set
    private val waiting = ArrayList<T>()

    val size get() = waiting.size + if (current == null) 0 else 1
    val ids: List<Long> get() = (listOfNotNull(current) + waiting).map(idOf)

    /** True if [item] is now the one to show and sound. A second ring of the same id is ignored. */
    fun add(item: T): Boolean {
        if (idOf(item) in ids) return false
        val cur = current
        if (cur == null) {
            current = item
            return true
        }
        if (isTimer(cur) && !isTimer(item)) {
            waiting.add(0, cur)
            current = item
            return true
        }
        val at = if (isTimer(item)) -1 else waiting.indexOfFirst(isTimer)
        if (at < 0) waiting.add(item) else waiting.add(at, item)
        return false
    }

    /** Drops the current one and returns the next, if any. */
    fun next(): T? {
        current = if (waiting.isEmpty()) null else waiting.removeAt(0)
        return current
    }

    fun clear() {
        current = null
        waiting.clear()
    }
}
