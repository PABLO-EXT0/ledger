package com.daygroups.app.util

import com.daygroups.app.data.GroupEntity
import com.daygroups.app.data.VIB_DEFAULT
import com.daygroups.app.data.VIB_OFF
import com.daygroups.app.data.VIB_ON
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.util.Locale

object Fmt {
    val DAY_NAMES = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
    val DAY_FULL = listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday")
    /** Routine slots, indexed by SLOT_*. */
    val SLOT_NAMES = listOf("Morning", "Shower", "Night")
    val DAY_LETTERS = listOf("M", "T", "W", "T", "F", "S", "S")

    /** sortKey (minutes, +1440 after midnight) as a clock time. */
    fun key(k: Int, is24: Boolean): String = time((k % 1440) / 60, k % 60, is24)

    fun time(h: Int, m: Int, is24: Boolean): String =
        if (is24) "%02d:%02d".format(h, m)
        else "%d:%02d %s".format(if (h % 12 == 0) 12 else h % 12, m, if (h < 12) "AM" else "PM")

    fun money(amount: Long): String = "%,d".format(amount)

    /** Accessibility text for a masked amount. */
    const val HIDDEN_DESC = "Amount hidden"

    /** The text, or dots when the amount is hidden. */
    fun masked(text: String, hidden: Boolean): String = if (hidden) "••••" else text

    val CURRENCIES = listOf("EGP", "USD", "EUR", "GBP", "SAR", "AED", "KWD", "QAR", "TRY", "INR", "JPY", "CNY", "CAD", "AUD")

    /** Label only, no conversion. Repo sets it from the saved preference at startup. */
    @Volatile var currency = "EGP"

    fun cur(amount: Int): String = "%,d $currency".format(amount)

    fun cur(amount: Long): String = "%,d $currency".format(amount)

    /** Log day heading: "Today", "Yesterday", then "Mon 7 Dec" (with the year when not this year). */
    fun dayHeader(day: Long, today: LocalDate): String = when (day) {
        today.toEpochDay() -> "Today"
        today.toEpochDay() - 1 -> "Yesterday"
        else -> LocalDate.ofEpochDay(day).let {
            it.format(DateTimeFormatter.ofPattern(if (it.year == today.year) "EEE d MMM" else "EEE d MMM yyyy", Locale.getDefault()))
        }
    }

    fun days(mask: Int): String = when (mask and 127) {
        0 -> "No days"
        127 -> "Every day"
        else -> DAY_NAMES.filterIndexed { i, _ -> (mask and (1 shl i)) != 0 }.joinToString(", ")
    }

    fun date(epochDay: Long?): String =
        if (epochDay == null) "..." else LocalDate.ofEpochDay(epochDay)
            .format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))

    fun window(g: GroupEntity): String =
        if (g.alwaysActive) "Always active" else "${date(g.startEpochDay)} to ${date(g.endEpochDay)}"

    fun vib(v: Int?): String = when (v) {
        null -> "Group default"
        VIB_DEFAULT -> "Default"
        VIB_ON -> "On"
        VIB_OFF -> "Off"
        else -> "Default"
    }

    fun badge(trigger: LocalDateTime, now: LocalDateTime): String {
        if (!trigger.isAfter(now)) return "NOW"
        return when (ChronoUnit.DAYS.between(now.toLocalDate(), trigger.toLocalDate())) {
            0L -> "Today"
            1L -> "Tomorrow"
            else -> trigger.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault())
        }
    }

    fun dateTime(t: LocalDateTime, is24: Boolean): String =
        "${t.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault())} ${time(t.hour, t.minute, is24)}"
}
