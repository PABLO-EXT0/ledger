package com.daygroups.app.domain

/** Pure helpers for putting things back exactly as they were after an Undo. */
object Restore {
    /** [list] with [item] put back at [index] (clamped), keeping the order of everything else. */
    fun <T> insertAt(list: List<T>, item: T, index: Int): List<T> =
        list.toMutableList().also { it.add(index.coerceIn(0, it.size), item) }

    /** The entries of [before] whose value differs in [after]; putting these back undoes the change. */
    fun <K, V> changed(before: Map<K, V>, after: Map<K, V>): Map<K, V> =
        before.filter { (k, v) -> after[k] != v }
}
