package com.daygroups.app.domain

import com.daygroups.app.data.AccountEntity
import com.daygroups.app.data.MoneyReminderEntity
import java.time.LocalDate

/** Pure rules for bringing the reminders of a backup onto this phone. */
object ReminderImport {
    /**
     * [r] as it can live next to this phone's own budget, or null if it cannot. Its account is found by name
     * ([backupName]; a backup without an account list only knows the three built-in ids), and months before today
     * count as answered, because the money of those months is not imported.
     */
    fun beside(r: MoneyReminderEntity, backupName: String?, phone: List<AccountEntity>, today: LocalDate): MoneyReminderEntity? {
        val active = phone.filter { !it.archived }
        val account = if (backupName != null) {
            active.singleOrNull { it.name.equals(backupName, ignoreCase = true) }
        } else {
            active.firstOrNull { it.id == r.account && Budget.DEFAULT_ACCOUNTS.any { d -> d.id == r.account } }
        } ?: return null
        val mapped = r.copy(account = account.id, doneMonth = Due.startDone(r.dayOfMonth.coerceIn(1, 31), today))
        return mapped.takeIf { Due.valid(it, phone) }
    }

    private val KEY = Regex("""r(\d+):(.*)""")

    /**
     * An entry's source key after its reminder got a new id. [ids] maps old to new, null if no reminders were imported.
     * A key of a reminder that did not come in is dropped, so it can never match a later one.
     */
    fun rekey(key: String?, ids: Map<Long, Long>?): String? {
        if (key == null || ids == null) return null
        val m = KEY.matchEntire(key) ?: return key
        val new = m.groupValues[1].toLongOrNull()?.let { ids[it] } ?: return null
        return "r$new:${m.groupValues[2]}"
    }
}
