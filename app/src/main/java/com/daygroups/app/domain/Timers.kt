package com.daygroups.app.domain

import java.net.URLDecoder
import java.net.URLEncoder

/** One countdown, in milliseconds. [left] is set only while paused. [total] is 0 when unknown (started by an older build). */
data class Timer(val id: Long, val end: Long, val total: Long = 0, val left: Long = 0, val name: String = "") {
    val paused get() = left > 0

    fun remaining(now: Long) = if (paused) left else (end - now).coerceAtLeast(0)

    /** Share of the time still to go. */
    fun fraction(now: Long): Float = if (total <= 0) 1f else (remaining(now).toFloat() / total).coerceIn(0f, 1f)

    fun pause(now: Long) = if (paused || end <= now) this else copy(end = 0, left = end - now)

    fun resume(now: Long) = if (!paused) this else copy(end = now + left, left = 0)

    fun plus(ms: Long) = copy(
        end = if (paused) end else end + ms,
        left = if (paused) left + ms else 0,
        total = if (total > 0) total + ms else 0
    )
}

data class Preset(val seconds: Int, val name: String = "")

/** Storage format and keypad rules. Names are URL-encoded so they cannot collide with the separators. */
object Timers {
    private const val MAX_SECONDS = 99 * 3600 + 59 * 60 + 59
    private const val RING_GRACE = 3_600_000L
    /** Smaller differences between the wall clock and the time since boot are noise. */
    const val CLOCK_SLACK = 2_000L
    const val MISSED_WITHIN = 24 * 3_600_000L

    /** How far the wall clock jumped, from the old and new "wall minus time since boot"; null old = unknown. */
    fun clockShift(old: Long?, new: Long): Long =
        if (old == null || (new - old) in -(CLOCK_SLACK - 1)..(CLOCK_SLACK - 1)) 0 else new - old

    /** Running timers keep the time they had left after the clock moved by [ms]. */
    fun shift(timers: List<Timer>, ms: Long) = timers.map { if (it.paused) it else it.copy(end = it.end + ms) }

    /** Ran out in the last day without reaching the ringer. */
    fun missed(timers: List<Timer>, now: Long, rang: Set<Long>) =
        timers.filter { !it.paused && it.end <= now && now - it.end < MISSED_WITHIN && it.id !in rang }

    /** The saved timers with [p] back among them. */
    fun addPreset(presets: List<Preset>, p: Preset) = (presets + p).distinct().sortedBy { it.seconds }

    private fun encode(s: String) = URLEncoder.encode(s, "UTF-8")
    private fun decode(s: String) = URLDecoder.decode(s, "UTF-8")

    /** "id,end[,total,left,name];..." — two fields is what older builds wrote. */
    fun parse(s: String): List<Timer> = s.split(';').filter { it.isNotEmpty() }.map {
        val f = it.split(',')
        Timer(
            f[0].toLong(), f[1].toLong(), f.getOrNull(2)?.toLong() ?: 0, f.getOrNull(3)?.toLong() ?: 0,
            decode(f.getOrElse(4) { "" })
        )
    }

    fun format(timers: List<Timer>) = timers.joinToString(";") { "${it.id},${it.end},${it.total},${it.left},${encode(it.name)}" }

    fun parsePresets(s: String): List<Preset> = s.split(',').filter { it.isNotEmpty() }.map {
        Preset(it.substringBefore(':').toInt(), decode(it.substringAfter(':', "")))
    }

    fun formatPresets(presets: List<Preset>) =
        presets.joinToString(",") { if (it.name.isEmpty()) "${it.seconds}" else "${it.seconds}:${encode(it.name)}" }

    fun live(timers: List<Timer>, now: Long) = timers.filter { it.paused || it.end > now }

    /** What stays stored: a timer that just ended is kept so its ring (and snooze) still knows its name. */
    fun keep(timers: List<Timer>, now: Long) = timers.filter { it.paused || it.end > now - RING_GRACE }

    /** Time left, rounded up so it reads 0:00 only when it is over. */
    fun clock(ms: Long): String {
        val s = (ms + 999) / 1000
        return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60) else "%d:%02d".format(s / 60, s % 60)
    }

    /** Running by soonest end, then paused by least left. */
    fun ordered(timers: List<Timer>, now: Long) = timers.sortedWith(compareBy({ it.paused }, { it.remaining(now) }))

    /** [key] appended to the typed digits, which read as hhmmss from the right. */
    fun type(digits: String, key: String): String {
        val next = (digits + key).trimStart('0')
        return if (next.length > 6) digits else next
    }

    fun seconds(digits: String): Int {
        val n = digits.toIntOrNull() ?: 0
        return (n / 10_000 * 3600 + n / 100 % 100 * 60 + n % 100).coerceAtMost(MAX_SECONDS)
    }

    fun digits(seconds: Int): String {
        val n = seconds / 3600 * 10_000 + seconds / 60 % 60 * 100 + seconds % 60
        return if (n == 0) "" else n.toString()
    }
}
