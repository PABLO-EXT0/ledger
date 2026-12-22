package com.daygroups.app.domain

/** A clock time typed on a number pad: "630" is 6:30 and "1745" is 17:45. */
object TypedTime {
    /**
     * Hour and minute that [digits] mean so far, or null when no time can start like that.
     * While a time is half typed the missing digits count as zero, so "175" already reads 17:05.
     */
    fun read(digits: String): Pair<Int, Int>? {
        fun at(from: Int, to: Int) = digits.substring(from, to).toInt()
        return when (digits.length) {
            1 -> at(0, 1) to 0
            2 -> if (at(0, 2) <= 23) at(0, 2) to 0 else (at(0, 1) to at(1, 2)).takeIf { at(1, 2) <= 5 }
            3 -> when {
                at(1, 3) <= 59 -> at(0, 1) to at(1, 3)
                at(0, 2) <= 23 && at(2, 3) <= 5 -> at(0, 2) to at(2, 3)
                else -> null
            }
            4 -> (at(0, 2) to at(2, 4)).takeIf { at(0, 2) <= 23 && at(2, 4) <= 59 }
            else -> null
        }
    }

    /** [digits] with [key] typed after them; a fifth digit starts over, and one that makes no time is ignored. */
    fun type(digits: String, key: String): String {
        val next = if (digits.length + key.length > 4) key else digits + key
        return if (read(next) == null) digits else next
    }

    /** Minutes after midnight. An hour from 1 to 12 follows [pm]; 0 and 13 to 23 can only be the 24-hour clock. */
    fun minutes(digits: String, pm: Boolean, is24: Boolean): Int? {
        val (h, m) = read(digits) ?: return null
        val hour = if (is24 || h == 0 || h > 12) h else h % 12 + if (pm) 12 else 0
        return hour * 60 + m
    }
}
