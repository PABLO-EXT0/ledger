package com.daygroups.app.domain

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit

/** Pure rules of the automatic backup. */
object Backups {
    const val KEEP = 7
    /** Minutes after midnight of the daily backup. */
    const val TIME = 21 * 60
    private const val WARN_DAYS = 3L
    /** Both prefixes: old `habit-tracker-auto-*` files must keep rotating after the rename. */
    private val NAME = Regex("""(ledger|habit-tracker)-auto-(\d{4}-\d{2}-\d{2})(-\d+)?\.json""")

    fun name(day: LocalDate): String = "ledger-auto-$day.json"

    fun isOurs(name: String): Boolean = NAME.matches(name)

    /** A name for [day] that no file in the folder has, so that nothing is ever written over. */
    fun freeName(day: LocalDate, taken: Collection<String>): String =
        sequenceOf(name(day)).plus(generateSequence(2) { it + 1 }.map { "ledger-auto-$day-$it.json" }).first { it !in taken }

    /**
     * What to delete after [current] was written. Only files this install wrote ([own]) are ever touched: the newest
     * [KEEP] days stay, one per day. Files dated after [today] are left alone, and so is the largest of the
     * candidates while it is more than twice the new one, as data may have been lost since it was made.
     */
    fun toDelete(files: List<Pair<String, Long>>, current: String, today: LocalDate, own: Set<String>): List<String> {
        fun date(name: String) = NAME.matchEntire(name)!!.groupValues[2]
        val mine = files.distinctBy { it.first }
            .filter { it.first != current && it.first in own && isOurs(it.first) && date(it.first) <= today.toString() }
        val (sameDay, older) = mine.partition { date(it.first) == today.toString() }
        val days = older.map { date(it.first) }.distinct().sortedDescending().take(KEEP - 1).toSet()
        val spare = older.filter { date(it.first) in days }.groupBy { date(it.first) }.values.map { l -> l.maxBy { it.second } }
        var out = sameDay + (older - spare.toSet())
        val size = files.firstOrNull { it.first == current }?.second ?: 0L
        out.maxByOrNull { it.second }?.let { big -> if (big.second > size * 2) out = out - big }
        return out.map { it.first }
    }

    /** True if the latest daily time has no successful backup after it. */
    fun due(lastSuccess: LocalDateTime?, now: LocalDateTime): Boolean {
        val today = now.toLocalDate().atTime(TIME / 60, TIME % 60)
        val latest = if (now.isBefore(today)) today.minusDays(1) else today
        // A success "in the future" means the clock was ahead then; it says nothing about today.
        return lastSuccess == null || lastSuccess.isBefore(latest) || lastSuccess.isAfter(now)
    }

    fun warn(failingSince: LocalDate?, today: LocalDate): Boolean =
        failingSince != null && ChronoUnit.DAYS.between(failingSince, today) >= WARN_DAYS
}
