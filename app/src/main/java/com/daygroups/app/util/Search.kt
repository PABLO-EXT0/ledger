package com.daygroups.app.util

import com.daygroups.app.data.AccountEntity
import com.daygroups.app.data.EntryEntity
import com.daygroups.app.data.ProductEntity
import com.daygroups.app.domain.Budget
import com.daygroups.app.ui.GroupUi

/** Pure, case-insensitive matching for the live search fields. A blank query matches everything. */
object Search {
    /** True when [query] (trimmed) is blank or contained in any of [fields], ignoring case. */
    fun matches(query: String, vararg fields: String?): Boolean = matchesAny(query, fields.asList())

    fun matchesAny(query: String, fields: Iterable<String?>): Boolean {
        val q = query.trim()
        if (q.isEmpty()) return true
        return fields.any { it != null && it.contains(q, ignoreCase = true) }
    }

    fun entry(e: EntryEntity, accounts: List<AccountEntity>, query: String): Boolean =
        matches(
            query, e.note, e.category,
            Budget.accountName(e.account, accounts),
            if (e.toAccount >= 0) Budget.accountName(e.toAccount, accounts) else null
        )

    fun product(p: ProductEntity, query: String): Boolean = matches(query, p.name, p.category)

    /** Matches the group's name or any of its alarm labels. */
    fun group(g: GroupUi, query: String): Boolean = matchesAny(query, listOf(g.group.name) + g.labels)
}
