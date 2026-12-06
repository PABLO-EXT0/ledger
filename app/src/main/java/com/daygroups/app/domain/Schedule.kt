package com.daygroups.app.domain

import com.daygroups.app.data.AlarmEntity
import com.daygroups.app.data.GroupEntity
import com.daygroups.app.data.REC_CUSTOM
import com.daygroups.app.data.REC_ONCE
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

data class Upcoming(val alarm: AlarmEntity, val group: GroupEntity, val trigger: LocalDateTime)

/** Pure scheduling logic (no Android dependencies) so it can be unit tested. */
object Schedule {
    const val ALL_DAYS = 127

    fun bit(d: DayOfWeek): Int = 1 shl (d.value - 1)

    /** True if the group runs on [date]: weekday selected and (always active or inside the date window). */
    fun isGroupActiveOn(g: GroupEntity, date: LocalDate, mask: Int = g.daysMask): Boolean {
        if ((mask and bit(date.dayOfWeek)) == 0) return false
        if (g.alwaysActive) return true
        val day = date.toEpochDay()
        val s = g.startEpochDay
        val e = g.endEpochDay
        if (s != null && day < s) return false
        if (e != null && day > e) return false
        return true
    }

    /**
     * THE exclusive-day rule, used by scheduling, "Next up" and "Today". On every day set in [exclusiveDays]
     * only the enabled group that was switched on most recently (ties: highest id) may ring; every other
     * enabled group that runs that day is silenced for that day only. Returns group id -> silenced days.
     * Nothing is stored: editing days or switching groups simply changes the result.
     */
    fun suppressedDays(groups: List<GroupEntity>, exclusiveDays: Int): Map<Long, Int> {
        if ((exclusiveDays and ALL_DAYS) == 0) return emptyMap()
        val out = HashMap<Long, Int>()
        for (i in 0..6) {
            val b = 1 shl i
            if ((exclusiveDays and b) == 0) continue
            val runners = groups.filter { it.enabled && (it.daysMask and b) != 0 }
            val winner = runners.maxWithOrNull(compareBy({ it.activatedAt }, { it.id })) ?: continue
            for (g in runners) if (g.id != winner.id) out[g.id] = (out[g.id] ?: 0) or b
        }
        return out
    }

    /** Who took each silenced day: group id -> (day bit -> winning group). */
    fun winnersOf(groups: List<GroupEntity>, exclusiveDays: Int): Map<Long, Map<Int, GroupEntity>> {
        val out = HashMap<Long, MutableMap<Int, GroupEntity>>()
        for (i in 0..6) {
            val b = 1 shl i
            if ((exclusiveDays and b) == 0) continue
            val runners = groups.filter { it.enabled && (it.daysMask and b) != 0 }
            val winner = runners.maxWithOrNull(compareBy({ it.activatedAt }, { it.id })) ?: continue
            for (g in runners) if (g.id != winner.id) out.getOrPut(g.id) { HashMap() }[b] = winner
        }
        return out
    }

    /** True if [g] is suppressed on [date] by a today-only override or an exclusive weekday rule. */
    fun isSuppressedOnDate(
        g: GroupEntity,
        date: LocalDate,
        suppressedMask: Int,
        todayOverride: Pair<LocalDate, Long>? = null
    ): Boolean {
        if (todayOverride != null && todayOverride.first == date) return g.id != todayOverride.second
        return (suppressedMask and bit(date.dayOfWeek)) != 0
    }

    /** Shifts an alarm's clock time permanently, wrapping across midnight and updating [AlarmEntity.nextDay]. */
    fun shiftAlarmPermanent(a: AlarmEntity, deltaMinutes: Int): AlarmEntity {
        val total = (if (a.nextDay) 1440 else 0) + a.hour * 60 + a.minute + deltaMinutes
        val wrapped = Math.floorMod(total, 1440)
        val newNextDay = total >= 1440
        return a.copy(hour = wrapped / 60, minute = wrapped % 60, nextDay = newNextDay, skipTrigger = null)
    }

    /** Next moment strictly after [from] when [a] rings for group [g], or null if never. */
    fun nextTrigger(
        g: GroupEntity,
        a: AlarmEntity,
        from: LocalDateTime,
        suppressed: Int = 0,
        todayOverride: Pair<LocalDate, Long>? = null
    ): LocalDateTime? {
        val t = nextOccurrence(g, a, from, suppressed, todayOverride) ?: return null
        return if (a.skipTrigger != null && epochSecond(t) == a.skipTrigger) nextOccurrence(g, a, t, suppressed, todayOverride) else t
    }

    fun epochSecond(t: LocalDateTime): Long = t.atZone(java.time.ZoneId.systemDefault()).toEpochSecond()

    /** Next occurrence ignoring any "skip next" mark. */
    fun nextOccurrence(
        g: GroupEntity,
        a: AlarmEntity,
        from: LocalDateTime,
        suppressed: Int = 0,
        todayOverride: Pair<LocalDate, Long>? = null
    ): LocalDateTime? {
        val time = LocalTime.of(a.hour, a.minute)
        val shift = if (a.nextDay) 1L else 0L
        if (a.recurrence == REC_ONCE) {
            val d = a.oneTimeEpochDay ?: return null
            val date = LocalDate.ofEpochDay(d)
            if (isSuppressedOnDate(g, date, suppressed, todayOverride)) return null
            val extra = if (g.shiftEpochDay == date.toEpochDay()) g.shiftMinutes.toLong() else 0L
            return LocalDateTime.of(date, time).plusDays(shift).plusMinutes(extra).takeIf { it.isAfter(from) }
        }
        val mask = if (a.recurrence == REC_CUSTOM) a.customDaysMask else g.daysMask
        var day = from.toLocalDate().minusDays(1) // yesterday covers "after midnight" alarms
        if (!g.alwaysActive) {
            val s = g.startEpochDay
            if (s != null && day.toEpochDay() < s) day = LocalDate.ofEpochDay(s)
        }
        repeat(400) {
            if (!g.alwaysActive) {
                val e = g.endEpochDay
                if (e != null && day.toEpochDay() > e) return null
            }
            if (!isSuppressedOnDate(g, day, suppressed, todayOverride) && isGroupActiveOn(g, day, mask)) {
                val extra = if (g.shiftEpochDay == day.toEpochDay()) g.shiftMinutes.toLong() else 0L
                val t = LocalDateTime.of(day, time).plusDays(shift).plusMinutes(extra)
                if (t.isAfter(from)) return t
            }
            day = day.plusDays(1)
        }
        return null
    }

    /**
     * Earliest alarm across enabled groups/alarms. An alarm due within the last 60 seconds is still
     * reported (its trigger is <= now), which the UI shows as "now".
     */
    fun upcoming(
        groups: List<GroupEntity>,
        alarms: List<AlarmEntity>,
        now: LocalDateTime,
        exclusiveDays: Int = 0,
        todayOverride: Pair<LocalDate, Long>? = null
    ): Upcoming? {
        val sup = suppressedDays(groups, exclusiveDays)
        val byId = groups.associateBy { it.id }
        val activeOverride = todayOverride?.takeIf { byId[it.second]?.enabled == true }
        val from = now.minusSeconds(60)
        var best: Upcoming? = null
        for (a in alarms) {
            if (!a.enabled) continue
            val g = byId[a.groupId] ?: continue
            if (!g.enabled) continue
            val t = nextTrigger(g, a, from, sup[g.id] ?: 0, activeOverride) ?: continue
            val b = best
            if (b == null || t.isBefore(b.trigger)) best = Upcoming(a, g, t)
        }
        return best
    }

    /** Alarms still to ring later on [now]'s calendar day, soonest first. */
    fun remainingToday(
        groups: List<GroupEntity>,
        alarms: List<AlarmEntity>,
        now: LocalDateTime,
        exclusiveDays: Int = 0,
        todayOverride: Pair<LocalDate, Long>? = null
    ): List<Upcoming> {
        val sup = suppressedDays(groups, exclusiveDays)
        val byId = groups.associateBy { it.id }
        val activeOverride = todayOverride?.takeIf { byId[it.second]?.enabled == true }
        return alarms.mapNotNull { a ->
            val g = byId[a.groupId]?.takeIf { it.enabled && a.enabled } ?: return@mapNotNull null
            nextTrigger(g, a, now, sup[g.id] ?: 0, activeOverride)
                ?.takeIf { it.toLocalDate() == now.toLocalDate() }
                ?.let { Upcoming(a, g, it) }
        }.sortedBy { it.trigger }
    }

    /** Up to three of [today]'s remaining alarms that follow [next], which the home screen shows on its own. */
    fun laterToday(today: List<Upcoming>, next: Upcoming?): List<Upcoming> =
        today.filter { it.alarm.id != next?.alarm?.id }.take(3)

    /** Same group, time (including +1 day) and name, ignoring case and outer spaces. */
    fun sameAlarm(a: AlarmEntity, b: AlarmEntity): Boolean = a.id != b.id && a.groupId == b.groupId &&
        a.hour == b.hour && a.minute == b.minute && a.nextDay == b.nextDay && a.label.trim().equals(b.label.trim(), ignoreCase = true)

    /** Ids of the alarms that have at least one such twin. */
    fun duplicateIds(alarms: List<AlarmEntity>): Set<Long> =
        alarms.filter { a -> alarms.any { sameAlarm(a, it) } }.map { it.id }.toSet()
}
