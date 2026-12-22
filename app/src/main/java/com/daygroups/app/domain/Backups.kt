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
    private val NAME = Regex("""(ledger|habit-tracker)-auto-\d{4}-\d{2}-\d{2}\.json""")

    fun name(day: LocalDate): String = "ledger-auto-$day.json"

    fun isOurs(name: String): Boolean = NAME.matches(name)

    /** The automatic backups beyond the newest [KEEP]. Any other file in the folder is left alone. */
    fun toDelete(names: List<String>): List<String> = names.filter(::isOurs).distinct()
        .sortedWith(compareBy<String>({ it.substringAfter("-auto-") }, { it })).dropLast(KEEP)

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
