package com.daygroups.app.domain

/**
 * Multi-select state for the list screens. Immutable; every change returns a new value.
 * Selection mode is on exactly while something is selected.
 */
data class Selection(val ids: Set<Long> = emptySet()) {
    val active: Boolean get() = ids.isNotEmpty()
    val count: Int get() = ids.size

    operator fun contains(id: Long) = id in ids

    fun toggle(id: Long) = Selection(if (id in ids) ids - id else ids + id)

    /** Long-press: starts a selection with [id], or adds it when already selecting. */
    fun add(id: Long) = Selection(ids + id)

    /** Selects everything in [visible] (selection never reaches past what the list shows). */
    fun selectAll(visible: Collection<Long>) = Selection(visible.toSet())

    /** Drops ids that are no longer visible (filtered out, deleted, month changed). */
    fun within(visible: Collection<Long>): Selection {
        val keep = ids.intersect(visible.toSet())
        return if (keep.size == ids.size) this else Selection(keep)
    }

    fun allSelected(visible: Collection<Long>) = visible.isNotEmpty() && ids.containsAll(visible)

    fun clear() = Selection()
}
