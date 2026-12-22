package com.daygroups.app.domain

import com.daygroups.app.data.AccountEntity
import com.daygroups.app.data.AlarmEntity
import com.daygroups.app.data.GroupEntity

/** Pure helpers for Undo and for restoring backups without losing or doubling anything. */
object Restore {
    /** The newest day a restored date may have (year 2199): later ones are damaged, and would crash date formatting. */
    const val MAX_DAY = 84_000L

    /** The reminder id a key "r<id>:<month>" names, or null. Absurd ids from a damaged file are ignored. */
    fun reminderOf(key: String?): Long? =
        key?.takeIf { it.startsWith("r") }?.substring(1)?.substringBefore(':')?.toLongOrNull()?.takeIf { it in 1..1_000_000_000L }

    /** [list] with [item] put back at [index] (clamped), keeping the order of everything else. */
    fun <T> insertAt(list: List<T>, item: T, index: Int): List<T> =
        list.toMutableList().also { it.add(index.coerceIn(0, it.size), item) }

    /** The entries of [before] whose value differs in [after]; putting these back undoes the change. */
    fun <K, V> changed(before: Map<K, V>, after: Map<K, V>): Map<K, V> =
        before.filter { (k, v) -> after[k] != v }

    /**
     * Which of this phone's accounts each backup account is, by name (the same id wins when several share it).
     * Each phone account is used once; backup accounts without a match are not in the result.
     */
    fun matchAccounts(backup: List<AccountEntity>, local: List<AccountEntity>): Map<Int, Int> {
        val free = local.toMutableList()
        val out = HashMap<Int, Int>()
        fun key(a: AccountEntity) = a.name.trim().lowercase()
        // Exact matches first, so a namesake cannot take another account's place.
        for (b in backup) free.firstOrNull { it.id == b.id && key(it) == key(b) }?.let { out[b.id] = it.id; free.remove(it) }
        for (b in backup) if (b.id !in out) free.firstOrNull { key(it) == key(b) }?.let { out[b.id] = it.id; free.remove(it) }
        return out
    }

    /** What to do with one product of a backup. */
    sealed interface Match {
        data object Add : Match
        data object Skip : Match
        /** Overwrite the untouched product at [index] of the phone's list. */
        data class Replace(val index: Int) : Match
    }

    /**
     * Matches backup products to the phone's by name, one to one: rows of the backup are never deduplicated against
     * each other, so two products that share a name both come back. [present] is name to "untouched".
     */
    fun matchProducts(present: List<Pair<String, Boolean>>, incoming: List<String>): List<Match> {
        val free = present.indices.groupBy { present[it].first.trim().lowercase() }
            .mapValues { (_, l) -> l.sortedBy { !present[it].second }.toMutableList() }
        return incoming.map { name ->
            val i = free[name.trim().lowercase()]?.removeFirstOrNull()
            when {
                i == null -> Match.Add
                present[i].second -> Match.Replace(i)
                else -> Match.Skip
            }
        }
    }

    /** Everything that makes two groups the same preset; on/off state, order and today's changes do not count. */
    fun groupKey(g: GroupEntity, alarms: List<AlarmEntity>): Any =
        g.copy(id = 0, enabled = false, activatedAt = 0, sortOrder = 0, shiftMinutes = 0, shiftEpochDay = null, deletedAt = null) to
            alarms.map { it.copy(id = 0, groupId = 0, skipTrigger = null, deletedAt = null) }.sortedBy { it.toString() }
}
