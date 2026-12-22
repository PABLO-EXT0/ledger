package com.daygroups.app

import androidx.room.withTransaction
import com.daygroups.app.alarm.BudgetAlerts
import com.daygroups.app.alarm.MoneyDue
import com.daygroups.app.data.AccountEntity
import com.daygroups.app.data.CategoryEntity
import com.daygroups.app.data.EntryEntity
import com.daygroups.app.data.MoneyReminderEntity
import com.daygroups.app.data.TX_ADD
import com.daygroups.app.data.TX_CORRECT
import com.daygroups.app.data.TX_PAY
import com.daygroups.app.domain.Budget
import com.daygroups.app.domain.Due
import com.daygroups.app.domain.ReminderImport
import com.daygroups.app.domain.Restore
import com.daygroups.app.widget.TodayWidget
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.YearMonth

/** Data and side effects of the Budget tab. */
object BudgetRepo {
    private const val NAME_CHARS = 30

    private val db get() = Repo.database
    private val dao get() = db.budget()

    private suspend fun changed() {
        BudgetAlerts.post(Repo.context)
        TodayWidget.update(Repo.context)
    }

    suspend fun save(e: EntryEntity) {
        require(Budget.valid(e, dao.accounts())) { "That entry is not possible" }
        if (e.id == 0L) dao.insert(e) else if (dao.entry(e.id) != null) dao.update(e)
        changed()
    }

    /** Returns what was removed, so it can be put back. */
    suspend fun delete(id: Long): EntryEntity? = db.withTransaction {
        dao.entry(id)?.also { dao.delete(id) }
    }.also { changed() }

    suspend fun restore(e: EntryEntity) {
        db.withTransaction { if (dao.entry(e.id) == null) dao.insert(e) }
        changed()
    }

    /** Bulk delete in one transaction; returns what was removed so one Undo can put it all back. */
    suspend fun deleteMany(ids: Collection<Long>): List<EntryEntity> {
        val removed = db.withTransaction {
            ids.mapNotNull { id -> dao.entry(id)?.also { dao.delete(id) } }
        }
        changed()
        return removed
    }

    /** Puts back everything [deleteMany] returned, in one transaction. */
    suspend fun restoreMany(list: List<EntryEntity>) {
        db.withTransaction { list.forEach { e -> if (dao.entry(e.id) == null) dao.insert(e) } }
        changed()
    }

    /** Sets the category of Pay and Add entries among [ids]; returns their old categories (id to category) for Undo. */
    suspend fun setCategoryMany(ids: Collection<Long>, category: String): Map<Long, String> {
        val before = db.withTransaction {
            ids.mapNotNull { id ->
                val e = dao.entry(id)
                if (e != null && (e.type == TX_PAY || e.type == TX_ADD) && e.category != category) {
                    dao.update(e.copy(category = category))
                    id to e.category
                } else null
            }.toMap()
        }
        changed()
        return before
    }

    /** Puts back categories returned by [setCategoryMany]. */
    suspend fun restoreCategories(previous: Map<Long, String>) {
        db.withTransaction {
            previous.forEach { (id, c) -> dao.entry(id)?.let { dao.update(it.copy(category = c)) } }
        }
        changed()
    }

    suspend fun addCategory(name: String) {
        val n = name.trim().take(NAME_CHARS)
        if (n.isNotEmpty() && dao.categories().none { it.name.equals(n, ignoreCase = true) }) dao.addCategory(CategoryEntity(n))
    }

    /** Past entries keep the name. */
    suspend fun deleteCategory(name: String): Pair<CategoryEntity, Int>? = db.withTransaction {
        if (name == Budget.TOTAL) return@withTransaction null
        val all = dao.categories()
        val i = all.indexOfFirst { it.name == name }
        if (i < 0) null else (all[i] to i).also { dao.deleteCategory(name) }
    }

    /** Puts a deleted category back with its limit and its old place in the list. */
    suspend fun restoreCategory(c: CategoryEntity, index: Int) {
        db.withTransaction {
            val all = dao.categories()
            if (all.any { it.name == c.name }) return@withTransaction
            // The list is ordered by rowid, so everything that followed it is re-added after it.
            val tail = all.drop(index.coerceIn(0, all.size))
            tail.forEach { dao.deleteCategory(it.name) }
            Restore.insertAt(tail, c, 0).forEach { dao.addCategory(it) }
        }
        changed()
    }

    /** 0 removes the limit; [Budget.TOTAL] is the limit on all spending. */
    suspend fun setLimit(name: String, amount: Int) {
        db.withTransaction {
            if (name == Budget.TOTAL) dao.addCategory(CategoryEntity(name))
            dao.setLimit(name, amount.coerceIn(0, Budget.MAX_AMOUNT))
        }
        changed()
    }

    suspend fun seedIfNeeded() {
        db.withTransaction {
            if (dao.accounts().isEmpty()) {
                Budget.DEFAULT_ACCOUNTS.forEach { dao.insertAccount(it) }
            }
            if (!Repo.budgetSeeded) {
                Budget.DEFAULT_CATEGORIES.forEach { dao.addCategory(CategoryEntity(it)) }
                Repo.budgetSeeded = true
            }
        }
    }

    // ---- accounts -----------------------------------------------------------------------------

    suspend fun addAccount(name: String, tracksInvest: Boolean, startingBalance: Int) {
        val trimmed = name.trim().take(NAME_CHARS)
        if (trimmed.isEmpty()) return
        db.withTransaction {
            val all = dao.accounts()
            if (Budget.nameTaken(trimmed, all)) return@withTransaction
            val id = (all.maxOfOrNull { it.id } ?: -1) + 1
            val sortOrder = (all.maxOfOrNull { it.sortOrder } ?: -1) + 1
            dao.insertAccount(AccountEntity(id, trimmed, tracksInvest, sortOrder, false))
            if (startingBalance != 0) {
                dao.insert(
                    EntryEntity(
                        day = LocalDate.now().toEpochDay(),
                        account = id,
                        type = TX_CORRECT,
                        amount = startingBalance.coerceIn(-Budget.MAX_AMOUNT, Budget.MAX_AMOUNT),
                        note = "Starting balance"
                    )
                )
            }
        }
        changed()
    }

    suspend fun updateAccount(id: Int, name: String, tracksInvest: Boolean) {
        val trimmed = name.trim().take(NAME_CHARS)
        if (trimmed.isEmpty()) return
        db.withTransaction {
            dao.account(id)?.let {
                // An old pair of equal names can still be saved; only taking another account's name is refused.
                val name = if (it.name != trimmed && Budget.nameTaken(trimmed, dao.accounts(), id)) it.name else trimmed
                dao.updateAccount(it.copy(name = name, tracksInvest = tracksInvest))
            }
        }
        changed()
    }

    suspend fun setAccountArchived(id: Int, archived: Boolean) {
        db.withTransaction {
            val all = dao.accounts()
            val target = all.firstOrNull { it.id == id } ?: return@withTransaction
            if (archived && all.count { !it.archived && it.id != id } < 1) return@withTransaction
            if (archived && dao.reminders().any { it.account == id }) return@withTransaction
            dao.updateAccount(target.copy(archived = archived))
        }
    }

    suspend fun moveAccount(id: Int, up: Boolean) {
        db.withTransaction {
            val active = dao.accounts().filter { !it.archived }.sortedWith(compareBy({ it.sortOrder }, { it.id }))
            val idx = active.indexOfFirst { it.id == id }
            if (idx < 0) return@withTransaction
            val neighbor = if (up) idx - 1 else idx + 1
            if (neighbor !in active.indices) return@withTransaction
            val normalized = active.mapIndexed { i, acc -> acc.copy(sortOrder = i) }
            val a = normalized[idx].copy(sortOrder = neighbor)
            val b = normalized[neighbor].copy(sortOrder = idx)
            normalized.forEachIndexed { i, acc ->
                when (i) {
                    idx -> dao.updateAccount(a)
                    neighbor -> dao.updateAccount(b)
                    else -> if (acc.sortOrder != active[i].sortOrder) dao.updateAccount(acc)
                }
            }
        }
    }

    // ---- salary and bill reminders ------------------------------------------------------------

    /** What one tap on a due month did, so it can be taken back. [entry] is 0 when the month was skipped. */
    data class Answer(val reminder: Long, val month: Int, val previous: Int, val entry: Long)

    suspend fun saveReminder(r: MoneyReminderEntity) {
        require(Due.valid(r, dao.accounts())) { "That reminder is not possible" }
        val today = LocalDate.now()
        db.withTransaction {
            if (r.id == 0L) dao.insert(r.copy(doneMonth = Due.startDone(r.dayOfMonth, today)))
            else dao.reminder(r.id)?.let { old ->
                // Moving the day must not make an already passed day due; months already due stay.
                val done = if (r.dayOfMonth != old.dayOfMonth && Due.pending(old, today).isEmpty()) {
                    maxOf(old.doneMonth, Due.startDone(r.dayOfMonth, today))
                } else old.doneMonth
                // Turning auto-post on must not post a backlog of old months at once: only the newest due one is left.
                val pend = Due.pending(old.copy(doneMonth = done), today)
                val capped = if (r.autoPost && !old.autoPost && pend.size > 1) pend.last() - 1 else done
                dao.update(r.copy(doneMonth = capped))
            }
        }
        if (r.id != 0L) forgetNotice(r.id) // it would still offer the old amount
        MoneyDue.post(Repo.context)
    }

    /** Takes a reminder's notice down; if it is still due, the next post shows it again. */
    private fun forgetNotice(id: Long) {
        MoneyDue.cancel(Repo.context, id)
        Repo.setReminderTold(id, 0)
    }

    suspend fun deleteReminder(id: Long): MoneyReminderEntity? {
        val old = dao.reminder(id)
        dao.deleteReminder(id)
        MoneyDue.cancel(Repo.context, id)
        return old
    }

    /** Puts a deleted reminder back exactly as it was, including which months were answered. */
    suspend fun restoreReminder(r: MoneyReminderEntity) {
        db.withTransaction { if (dao.reminder(r.id) == null) dao.insert(r) }
        Repo.setReminderTold(r.id, 0)
        MoneyDue.post(Repo.context)
    }

    /** Logs [amount] for a due month, or skips it when null. Null if that month is no longer the one to answer. */
    suspend fun answer(id: Long, month: Int, amount: Int?): Answer? {
        val done = db.withTransaction {
            val r = dao.reminder(id) ?: return@withTransaction null
            val today = LocalDate.now()
            if (!Due.canAnswer(r, month, today)) return@withTransaction null
            val accounts = dao.accounts()
            val entry = if (amount == null) 0L else {
                val e = Due.entry(r, month, amount, today)
                require(Budget.valid(e, accounts)) { "That amount is not possible" }
                // Already posted under this key (e.g. by auto-post): only advance the month, never add a second entry.
                if (e.sourceKey != null && dao.countKey(e.sourceKey) > 0) 0L else dao.insert(e)
            }
            dao.update(r.copy(doneMonth = month))
            Answer(id, month, r.doneMonth, entry)
        }
        MoneyDue.cancel(Repo.context, id)
        if (done != null) changed()
        return done
    }

    /**
     * Posts every due, unanswered month of the reminders set to auto-post, once each. Runs inside one transaction and
     * checks the [Due.key] first, so a restart, a second call or a restored backup can never add a month twice.
     * Returns what was posted, for a notice.
     */
    suspend fun autoPostDue(now: java.time.LocalDateTime = java.time.LocalDateTime.now()): List<EntryEntity> {
        val posted = db.withTransaction {
            val out = ArrayList<EntryEntity>()
            val accounts = dao.accounts()
            for (r in dao.reminders()) {
                if (accounts.any { it.id == r.account && it.archived }) continue // never into a hidden account
                var done = r.doneMonth
                for (month in Due.autoDue(r, now)) {
                    val e = Due.entry(r, month, r.amount, now.toLocalDate())
                    if (e.sourceKey != null && dao.countKey(e.sourceKey) > 0) { done = month; continue }
                    if (!Budget.valid(e, accounts)) break // leave it for the user to answer by hand
                    dao.insert(e)
                    out += e
                    done = month
                }
                if (done != r.doneMonth) dao.update(r.copy(doneMonth = done))
            }
            out
        }
        if (posted.isNotEmpty()) changed()
        return posted
    }

    suspend fun unanswer(a: Answer) {
        db.withTransaction {
            val r = dao.reminder(a.reminder)
            if (r != null && r.doneMonth == a.month) dao.update(r.copy(doneMonth = a.previous))
            if (a.entry != 0L) dao.delete(a.entry)
        }
        changed()
        forgetNotice(a.reminder)
        MoneyDue.post(Repo.context)
    }

    // ---- export / import ----------------------------------------------------------------------

    suspend fun exportInto(root: JSONObject) = db.withTransaction {
        val accounts = JSONArray()
        for (a in dao.accounts()) accounts.put(
            JSONObject().put("id", a.id).put("name", a.name).put("tracksInvest", a.tracksInvest)
                .put("sortOrder", a.sortOrder).put("archived", a.archived)
        )
        val entries = JSONArray()
        for (e in dao.entries()) entries.put(
            JSONObject().put("day", e.day).put("account", e.account).put("type", e.type).put("amount", e.amount)
                .put("toAccount", e.toAccount).put("category", e.category).put("note", e.note)
                .put("sourceKey", e.sourceKey ?: JSONObject.NULL)
        )
        val categories = JSONArray()
        dao.categories().forEach { categories.put(JSONObject().put("name", it.name).put("monthLimit", it.monthLimit)) }
        val reminders = JSONArray()
        for (r in dao.reminders()) reminders.put(
            JSONObject().put("id", r.id).put("autoPost", r.autoPost).put("name", r.name).put("amount", r.amount).put("account", r.account).put("type", r.type)
                .put("category", r.category).put("dayOfMonth", r.dayOfMonth).put("doneMonth", r.doneMonth)
        )
        root.put(
            "budget",
            JSONObject().put("accounts", accounts).put("entries", entries).put("categories", categories).put("reminders", reminders)
        )
    }

    /**
     * Restores the budget of a backup, only while this phone has no entries of its own (unless [replaceBudget] is true),
     * so money is never counted twice. Returns the entries added, or -1 if the backup's budget was left out.
     * Must run inside a transaction so that a bad row rolls the whole import back.
     */
    suspend fun importFrom(root: JSONObject, replaceBudget: Boolean = false): Int {
        val budget = root.optJSONObject("budget") ?: return 0
        val entries = budget.getJSONArray("entries")
        if (!replaceBudget && dao.entries().isNotEmpty()) {
            val names = budget.optJSONArray("accounts")?.let { a ->
                (0 until a.length()).associate { a.getJSONObject(it).let { o -> o.getInt("id") to o.optString("name").trim() } }
            }.orEmpty()
            importReminders(budget.optJSONArray("reminders"), dao.accounts(), names)
            return if (entries.length() > 0) -1 else 0
        }
        if (replaceBudget) {
            val month = YearMonth.now()
            dao.categories().forEach { Repo.setLimitAlerted("$month/${it.name}", 0) }
            dao.reminders().forEach { forgetNotice(it.id) }
            dao.clearEntries()
            dao.clearCategories()
            dao.clearAccounts()
            dao.reminders().forEach { dao.deleteReminder(it.id) }
        }
        val accountsArr = budget.optJSONArray("accounts")
        if (accountsArr != null && accountsArr.length() > 0) {
            for (i in 0 until accountsArr.length()) {
                val o = accountsArr.getJSONObject(i)
                val id = o.getInt("id")
                val name = o.getString("name").trim().take(NAME_CHARS).ifEmpty { "Account #$id" }
                dao.insertAccount(
                    AccountEntity(
                        id = id,
                        name = name,
                        tracksInvest = o.optBoolean("tracksInvest", false),
                        sortOrder = o.optInt("sortOrder", i),
                        archived = o.optBoolean("archived", false)
                    )
                )
            }
        } else if (dao.accounts().isEmpty()) {
            Budget.DEFAULT_ACCOUNTS.forEach { dao.insertAccount(it) }
        }
        val accounts = dao.accounts()
        val reminderIds = importReminders(budget.optJSONArray("reminders"), accounts)
        val categories = budget.getJSONArray("categories")
        if (categories.length() > 0) dao.clearCategories()
        for (i in 0 until categories.length()) {
            val o = categories.getJSONObject(i)
            dao.addCategory(
                CategoryEntity(o.getString("name").trim().take(NAME_CHARS), o.optInt("monthLimit").coerceIn(0, Budget.MAX_AMOUNT))
            )
        }
        if (replaceBudget && dao.categories().isEmpty()) {
            Budget.DEFAULT_CATEGORIES.forEach { dao.addCategory(CategoryEntity(it)) }
        }
        val today = LocalDate.now().toEpochDay()
        val seenKeys = HashSet<String>()
        for (i in 0 until entries.length()) {
            val o = entries.getJSONObject(i)
            val amount = o.getLong("amount")
            require(amount in -Budget.MAX_AMOUNT..Budget.MAX_AMOUNT) { "The backup has a bad budget entry" }
            val key = if (o.isNull("sourceKey")) null else o.optString("sourceKey").ifEmpty { null }
            val e = EntryEntity(
                // A wild date would crash every screen that formats it.
                day = o.getLong("day").coerceIn(0, today), account = o.getInt("account"), type = o.getInt("type"),
                amount = amount.toInt(), toAccount = o.optInt("toAccount", -1),
                category = o.optString("category"), note = o.optString("note"),
                // Old backups have no key. It follows its reminder to the new id.
                sourceKey = ReminderImport.rekey(key, reminderIds)
            )
            require(Budget.valid(e, accounts)) { "The backup has a bad budget entry" }
            // A repeated key inside one backup is the same occurrence, so it is kept once.
            if (reminderIds != null && key != null && !seenKeys.add(key)) continue
            if (e.sourceKey != null && dao.countKey(e.sourceKey) > 0) continue
            dao.insert(e)
        }
        return entries.length()
    }

    /**
     * Only while this phone has none, whatever it has in the log: a reminder alone never counts money.
     * Every reminder gets a fresh id, so it can never pick up the entries or notices of an older one.
     * Returns old id to new id, or null if none were imported. [besideOwnBudget] holds the backup's account names when
     * the backup's budget is left out: reminders that do not fit this phone's accounts are then skipped.
     */
    private suspend fun importReminders(
        list: JSONArray?, accounts: List<AccountEntity>, besideOwnBudget: Map<Int, String>? = null
    ): Map<Long, Long>? {
        if (list == null || dao.reminders().isNotEmpty()) return null
        val now = Due.index(YearMonth.now())
        val ids = mutableMapOf<Long, Long>()
        for (i in 0 until list.length()) {
            val o = list.getJSONObject(i)
            val read = MoneyReminderEntity(
                autoPost = o.optBoolean("autoPost", false),
                name = o.getString("name").trim().take(NAME_CHARS), amount = o.getInt("amount"), account = o.getInt("account"),
                type = o.getInt("type"), category = o.optString("category"), dayOfMonth = o.getInt("dayOfMonth"),
                doneMonth = o.optInt("doneMonth").coerceIn(now - 12, now)
            )
            val r = if (besideOwnBudget == null) {
                require(Due.valid(read, accounts)) { "The backup has a bad reminder" }
                read
            } else {
                ReminderImport.beside(read, besideOwnBudget[read.account], accounts, LocalDate.now()) ?: continue
            }
            val id = dao.insert(r)
            val old = o.optLong("id", 0)
            if (old > 0) ids[old] = id
        }
        return ids
    }
}
