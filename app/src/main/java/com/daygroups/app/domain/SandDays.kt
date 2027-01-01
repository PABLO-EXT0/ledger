package com.daygroups.app.domain

import com.daygroups.app.data.DayRecordEntity
import com.daygroups.app.data.EntryEntity
import com.daygroups.app.data.TX_PAY

/** What fell into one day's jar. */
data class SandDay(val alarms: Int = 0, val due: Int = 0, val done: Int = 0, val entries: Int = 0, val spent: Long = 0, val timers: Int = 0) {
    val empty get() = alarms == 0 && done == 0 && entries == 0 && timers == 0

    /** Height of each area's layer in the bed, in grid cells, in the order of the areas. */
    fun layers(): IntArray = intArrayOf(minOf(alarms * 5, 22), minOf(done * 3, 30), minOf(entries * 5, 24), minOf(timers * 6, 20))

    companion object {
        /** The days that have anything, from what is stored: nothing is made up for days before alarms and timers were counted. */
        fun of(records: List<DayRecordEntity>, entries: List<EntryEntity>, rang: Map<Long, Pair<Int, Int>>): Map<Long, SandDay> {
            val days = HashMap<Long, SandDay>()
            fun change(day: Long, f: (SandDay) -> SandDay) { days[day] = f(days[day] ?: SandDay()) }
            records.forEach { r -> change(r.day) { it.copy(due = r.due, done = r.done) } }
            entries.filter { it.type == TX_PAY }.forEach { e -> change(e.day) { it.copy(entries = it.entries + 1, spent = it.spent + e.amount) } }
            rang.forEach { (day, n) -> change(day) { it.copy(alarms = n.first, timers = n.second) } }
            return days
        }
    }
}
