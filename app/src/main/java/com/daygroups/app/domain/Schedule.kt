package com.daygroups.app.domain

import com.daygroups.app.data.AlarmEntity
import com.daygroups.app.data.GroupEntity
import com.daygroups.app.data.REC_CUSTOM
import com.daygroups.app.data.REC_ONCE
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale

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
     * How many days from [today] (0 to 6) until the day [g] next runs, for listing groups today first. A group whose
     * dates keep it from running this week goes by its weekdays. [NO_DAY] for a group with no weekday.
     */
    fun daysAway(g: GroupEntity, today: LocalDate): Int =
        (0..6).firstOrNull { isGroupActiveOn(g, today.plusDays(it.toLong())) }
            ?: (0..6).firstOrNull { (g.daysMask and bit(today.plusDays(it.toLong()).dayOfWeek)) != 0 }
            ?: NO_DAY

    const val NO_DAY = 7

    /** The headline over the groups that are [daysAway] days from [today]. */
    fun dayHeading(daysAway: Int, today: LocalDate): String = if (daysAway == NO_DAY) "No days" else
        today.plusDays(daysAway.toLong()).dayOfWeek.getDisplayName(TextStyle.FULL, Locale.UK) + if (daysAway == 0) ", today" else ""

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

    /** False if the shift would take the alarm off its day, which a clock time and "after midnight" cannot express. */
    fun canShiftPermanent(a: AlarmEntity, deltaMinutes: Int): Boolean =
        (if (a.nextDay) 1440 else 0) + a.hour * 60 + a.minute + deltaMinutes in 0 until 2880

    /** True if moving today's times of [g] by [change] minutes puts a ring still to come into the past. */
    fun shiftLosesRing(
        g: GroupEntity,
        alarms: List<AlarmEntity>,
        change: Int,
        now: LocalDateTime,
        suppressed: Int = 0,
        todayOverride: Pair<LocalDate, Long>? = null
    ): Boolean {
        if (change >= 0 || !g.enabled) return false
        val today = now.toLocalDate()
        val extra = if (g.shiftEpochDay == today.toEpochDay()) g.shiftMinutes.toLong() else 0L
        return alarms.any { a ->
            if (!a.enabled) return@any false
            val t = nextTrigger(g, a, now, suppressed, todayOverride) ?: return@any false
            // Only the occurrence belonging to today's group day is moved.
            t.minusMinutes(extra).minusDays(if (a.nextDay) 1 else 0).toLocalDate() == today &&
                !t.plusMinutes(change.toLong()).isAfter(now)
        }
    }

    /** True if a "once" alarm on [day] would already be over at [now], so it could never ring. */
    fun onceIsPast(day: Long, hour: Int, minute: Int, nextDay: Boolean, now: Instant, zone: ZoneId): Boolean =
        !LocalDateTime.of(LocalDate.ofEpochDay(day), LocalTime.of(hour, minute))
            .plusDays(if (nextDay) 1 else 0).atZone(zone).toInstant().isAfter(now)

    /** Shifts an alarm's clock time permanently, wrapping across midnight and updating [AlarmEntity.nextDay]. */
    fun shiftAlarmPermanent(a: AlarmEntity, deltaMinutes: Int): AlarmEntity {
        val total = (if (a.nextDay) 1440 else 0) + a.hour * 60 + a.minute + deltaMinutes
        val wrapped = Math.floorMod(total, 1440)
        val newNextDay = total >= 1440
        return a.copy(hour = wrapped / 60, minute = wrapped % 60, nextDay = newNextDay, skipTrigger = null)
    }

    /**
     * [a] set to another clock time where "after midnight" has no switch of its own. As in [shiftAlarmPermanent], going
     * back across midnight ends it; the way there is the short way round the clock. It is never turned on.
     */
    fun retime(a: AlarmEntity, hour: Int, minute: Int): AlarmEntity {
        val old = a.hour * 60 + a.minute
        val delta = Math.floorMod(hour * 60 + minute - old + 720, 1440) - 720
        return a.copy(hour = hour, minute = minute, nextDay = a.nextDay && old + delta >= 0)
    }

    /** Next moment strictly after [from] when [a] rings for group [g], or null if never. */
    fun nextTrigger(
        g: GroupEntity,
        a: AlarmEntity,
        from: LocalDateTime,
        suppressed: Int = 0,
        todayOverride: Pair<LocalDate, Long>? = null,
        fromInstant: Instant? = null,
        zone: ZoneId = ZoneId.systemDefault()
    ): LocalDateTime? {
        val t = nextOccurrence(g, a, from, suppressed, todayOverride, fromInstant, zone) ?: return null
        return if (a.skipTrigger != null && t.atZone(zone).toEpochSecond() == a.skipTrigger) {
            nextOccurrence(g, a, t, suppressed, todayOverride, null, zone)
        } else t
    }

    fun epochSecond(t: LocalDateTime): Long = t.atZone(ZoneId.systemDefault()).toEpochSecond()

    /** Next occurrence ignoring any "skip next" mark. */
    fun nextOccurrence(
        g: GroupEntity,
        a: AlarmEntity,
        from: LocalDateTime,
        suppressed: Int = 0,
        todayOverride: Pair<LocalDate, Long>? = null,
        fromInstant: Instant? = null,
        zone: ZoneId = ZoneId.systemDefault()
    ): LocalDateTime? {
        // Real instants, not clock readings, or a repeated or skipped hour rings twice or not at all.
        val after = fromInstant ?: from.atZone(zone).toInstant()
        fun ahead(t: LocalDateTime) = t.atZone(zone).toInstant().isAfter(after)
        val time = LocalTime.of(a.hour, a.minute)
        val shift = if (a.nextDay) 1L else 0L
        if (a.recurrence == REC_ONCE) {
            val d = a.oneTimeEpochDay ?: return null
            val date = LocalDate.ofEpochDay(d)
            if (isSuppressedOnDate(g, date, suppressed, todayOverride)) return null
            val extra = if (g.shiftEpochDay == date.toEpochDay()) g.shiftMinutes.toLong() else 0L
            return LocalDateTime.of(date, time).plusDays(shift).plusMinutes(extra).takeIf(::ahead)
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
                if (ahead(t)) return t
            }
            day = day.plusDays(1)
        }
        return null
    }

    /**
     * Earliest alarm across enabled groups/alarms. An alarm due within the last 60 seconds is still
     * reported (its trigger is <= now), which the UI shows as "now". A surface that is not redrawn when that minute
     * ends passes [graceSeconds] 0, or it would keep showing an alarm that is over.
     */
    fun upcoming(
        groups: List<GroupEntity>,
        alarms: List<AlarmEntity>,
        now: LocalDateTime,
        exclusiveDays: Int = 0,
        todayOverride: Pair<LocalDate, Long>? = null,
        graceSeconds: Long = 60
    ): Upcoming? {
        val sup = suppressedDays(groups, exclusiveDays)
        val byId = groups.associateBy { it.id }
        val activeOverride = todayOverride?.takeIf { byId[it.second]?.enabled == true }
        val from = now.minusSeconds(graceSeconds)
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

    /** The ring of [a] that is being skipped and is still ahead, or null. A mark that no longer fits any ring is ignored. */
    fun pendingSkip(
        g: GroupEntity,
        a: AlarmEntity,
        now: LocalDateTime,
        suppressed: Int = 0,
        todayOverride: Pair<LocalDate, Long>? = null,
        zone: ZoneId = ZoneId.systemDefault()
    ): LocalDateTime? {
        val mark = a.skipTrigger ?: return null
        if (mark <= now.atZone(zone).toEpochSecond()) return null
        val before = Instant.ofEpochSecond(mark - 1)
        val from = LocalDateTime.ofInstant(before, zone)
        return nextOccurrence(g, a, from, suppressed, todayOverride, before, zone)
            ?.takeIf { it.atZone(zone).toEpochSecond() == mark }
    }

    /** Every skipped ring still to come of the alarms that are on, soonest first; [Upcoming.trigger] is the skipped time. */
    fun skipped(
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
            pendingSkip(g, a, now, sup[g.id] ?: 0, activeOverride)?.let { Upcoming(a, g, it) }
        }.sortedBy { it.trigger }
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

    /** Every ring of the alarms that are on during the calendar day [date], over or not, skipped or not, soonest first. */
    fun ringsOn(
        groups: List<GroupEntity>,
        alarms: List<AlarmEntity>,
        date: LocalDate,
        exclusiveDays: Int = 0,
        todayOverride: Pair<LocalDate, Long>? = null
    ): List<Upcoming> {
        val sup = suppressedDays(groups, exclusiveDays)
        val byId = groups.associateBy { it.id }
        val activeOverride = todayOverride?.takeIf { byId[it.second]?.enabled == true }
        val before = date.atStartOfDay().minusNanos(1)
        return alarms.flatMap { a ->
            val g = byId[a.groupId]?.takeIf { it.enabled && a.enabled } ?: return@flatMap emptyList()
            // At most two: one of the day before that rings after midnight or was shifted, and the day's own.
            generateSequence(nextOccurrence(g, a, before, sup[g.id] ?: 0, activeOverride)) {
                nextOccurrence(g, a, it, sup[g.id] ?: 0, activeOverride)
            }.takeWhile { it.toLocalDate() == date }.take(3).map { Upcoming(a, g, it) }.toList()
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
