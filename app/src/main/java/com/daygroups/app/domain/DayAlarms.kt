package com.daygroups.app.domain

import com.daygroups.app.data.AlarmEntity
import com.daygroups.app.data.DayAlarmEntity
import com.daygroups.app.data.GroupEntity
import com.daygroups.app.data.REC_ONCE
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import org.json.JSONArray
import org.json.JSONObject

/** Date and expiry rules of one-day alarms (no Android dependencies). Times are epoch milliseconds. */
object DayAlarms {
    /** One-day alarms ring under pseudo ids from here up to the timers', so they never meet a normal alarm's id. */
    const val ID_BASE = 500_000_000L
    private const val ID_END = 1_000_000_000L
    const val NAME = "One-day alarm"

    /** How long after its time an alarm may still be on its way before it counts as missed. */
    const val LATE_MS = 15 * 60_000L

    /** After a restart nothing is armed any more, so there is little to wait for. */
    const val BOOT_LATE_MS = 60_000L

    fun pseudoId(rowId: Long) = ID_BASE + rowId
    fun rowId(pseudoId: Long) = pseudoId - ID_BASE
    fun isDayAlarm(id: Long) = id > ID_BASE && id < ID_END

    private fun date(ms: Long, zone: ZoneId): Long = Instant.ofEpochMilli(ms).atZone(zone).toLocalDate().toEpochDay()

    /**
     * The moment [hour]:[minute] happens on [day]. A time that happens twice (clocks put back) means the first one
     * unless that was already over at [setAt]; a time that is skipped (clocks put forward) rings that much later.
     */
    fun instant(day: Long, hour: Int, minute: Int, setAt: Long, zone: ZoneId): Long {
        val t = LocalDateTime.of(LocalDate.ofEpochDay(day), LocalTime.of(hour, minute)).atZone(zone)
        val first = t.toInstant().toEpochMilli()
        return if (first > setAt) first else t.withLaterOffsetAtOverlap().toInstant().toEpochMilli()
    }

    fun trigger(a: DayAlarmEntity, zone: ZoneId): Long = instant(a.day, a.hour, a.minute, a.setAt, zone)

    /** The day [hour]:[minute] next comes round: today while it is still ahead, otherwise tomorrow. */
    fun nextDay(hour: Int, minute: Int, now: Long, zone: ZoneId): Long {
        val here = Instant.ofEpochMilli(now).atZone(zone).toLocalDateTime()
        val t = LocalDateTime.of(here.toLocalDate(), LocalTime.of(hour, minute))
        val skippedAndPast = zone.rules.getValidOffsets(t).isEmpty() && !here.isBefore(t)
        val today = here.toLocalDate().toEpochDay()
        return if (!skippedAndPast && instant(today, hour, minute, now, zone) > now) today else today + 1
    }

    /** [a] set (again) for the next time its hour and minute come round. */
    fun scheduled(a: DayAlarmEntity, now: Long, zone: ZoneId) = a.copy(
        day = nextDay(a.hour, a.minute, now, zone), setAt = now,
        firedDay = null, snoozeAt = null, done = false, missed = false
    )

    fun fired(a: DayAlarmEntity, now: Long, zone: ZoneId) =
        a.copy(firedDay = a.firedDay ?: date(now, zone), snoozeAt = null, done = false, missed = false)

    fun snoozed(a: DayAlarmEntity, until: Long) = a.copy(snoozeAt = until)

    fun stopped(a: DayAlarmEntity) = a.copy(done = true, snoozeAt = null, firedDay = a.firedDay ?: a.day)

    /**
     * Applies what the user did to a ring. One that has not rung since it was last set was edited while ringing:
     * the answer belongs to the old time and leaves the new one alone.
     */
    fun answered(a: DayAlarmEntity, edit: (DayAlarmEntity) -> DayAlarmEntity) = if (a.firedDay == null) a else edit(a)

    /** When [a] is still going to make a sound, or null if it is not going to. */
    fun due(a: DayAlarmEntity, zone: ZoneId): Long? =
        if (a.done) null else a.snoozeAt ?: if (a.firedDay == null) trigger(a, zone) else null

    /** Comes back from the trash: one that has nothing left to do is set for its next time. */
    fun restored(a: DayAlarmEntity, now: Long, zone: ZoneId): DayAlarmEntity {
        val live = a.copy(deletedAt = null)
        val keep = if (a.done) date(now, zone) <= (a.firedDay ?: a.day) else (due(a, zone) ?: 0) > now
        return if (keep) live else scheduled(live, now, zone)
    }

    sealed interface Step {
        /** Ringing, or done and still to be listed. */
        data object Keep : Step
        data class Arm(val at: Long, val snooze: Boolean) : Step
        /** Its time has just passed and the ring may still arrive: look again at [until]. */
        data class Wait(val until: Long) : Step
        /** It never rang, or its ringing was cut off: the user has to be told. */
        data object Miss : Step
        data object Delete : Step
    }

    /** What to do with a live (not trashed) alarm now. Only a done one is ever deleted. */
    fun step(a: DayAlarmEntity, now: Long, zone: ZoneId, ringing: Boolean, late: Long = LATE_MS): Step {
        if (ringing) return Step.Keep
        if (a.done) return if (date(now, zone) > (a.firedDay ?: a.day)) Step.Delete else Step.Keep
        val due = due(a, zone) ?: return Step.Miss
        return when {
            due > now -> Step.Arm(due, a.snoozeAt != null)
            now < due + late -> Step.Wait(due + late)
            else -> Step.Miss
        }
    }

    /** The first moment of the next local day. */
    fun nextMidnight(now: Long, zone: ZoneId): Long =
        LocalDate.ofEpochDay(date(now, zone) + 1).atStartOfDay(zone).toInstant().toEpochMilli()

    /** Live alarms still to ring, in the shape the "next alarm" lists use; group id 0 marks them. */
    fun upcoming(list: List<DayAlarmEntity>, from: LocalDateTime, zone: ZoneId): List<Upcoming> {
        val fromMs = from.atZone(zone).toInstant().toEpochMilli()
        return list.mapNotNull { a ->
            val due = due(a, zone)?.takeIf { a.deletedAt == null && it > fromMs } ?: return@mapNotNull null
            Upcoming(
                AlarmEntity(
                    id = pseudoId(a.id), groupId = 0, hour = a.hour, minute = a.minute, label = a.label,
                    recurrence = REC_ONCE, oneTimeEpochDay = a.day
                ),
                GroupEntity(id = 0, name = NAME),
                Instant.ofEpochMilli(due).atZone(zone).toLocalDateTime()
            )
        }.sortedBy { it.trigger }
    }

    /** [other] with the one-day alarm that comes first, if that is sooner. */
    fun next(other: Upcoming?, list: List<DayAlarmEntity>, now: LocalDateTime, zone: ZoneId): Upcoming? =
        (listOfNotNull(other) + upcoming(list, now.minusSeconds(60), zone)).minByOrNull { it.trigger }

    /** [other] with the one-day alarms still to ring later on [now]'s date. */
    fun today(other: List<Upcoming>, list: List<DayAlarmEntity>, now: LocalDateTime, zone: ZoneId): List<Upcoming> =
        (other + upcoming(list, now, zone).filter { it.trigger.toLocalDate() == now.toLocalDate() }).sortedBy { it.trigger }

    // ---- backup -------------------------------------------------------------------------------

    /** The alarms worth keeping in a backup: the ones that have not rung yet. */
    fun toJson(list: List<DayAlarmEntity>): JSONArray = JSONArray().also { out ->
        list.filter { !it.done && it.deletedAt == null && it.firedDay == null }.forEach {
            out.put(JSONObject().put("hour", it.hour).put("minute", it.minute).put("label", it.label).put("day", it.day))
        }
    }

    /** Only alarms whose moment is still ahead come back; a backup without any (or an old one) gives none. */
    fun fromJson(array: JSONArray?, now: Long, zone: ZoneId): List<DayAlarmEntity> =
        (0 until (array?.length() ?: 0)).mapNotNull { i ->
            val o = array!!.getJSONObject(i)
            val a = DayAlarmEntity(
                hour = o.getInt("hour").coerceIn(0, 23), minute = o.getInt("minute").coerceIn(0, 59),
                label = o.optString("label"), day = o.getLong("day"), setAt = now
            )
            a.takeIf { trigger(it, zone) > now }
        }
}
