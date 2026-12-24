package com.daygroups.app

import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.room.withTransaction
import com.daygroups.app.alarm.BudgetAlerts
import com.daygroups.app.alarm.MoneyDue
import com.daygroups.app.data.AccountEntity
import com.daygroups.app.data.CategoryEntity
import com.daygroups.app.data.EntryEntity
import com.daygroups.app.data.MoneyReminderEntity
import com.daygroups.app.data.TX_ADD
import com.daygroups.app.data.TX_CORRECT
import com.daygroups.app.data.TX_INVEST
import com.daygroups.app.data.TX_PAY
import com.daygroups.app.data.TX_TRANSFER
import com.daygroups.app.data.TX_WITHDRAW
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

    private suspend fun changed() = Repo.followUp("budget") {
        BudgetAlerts.post(Repo.context)
        TodayWidget.update(Repo.context)
    }

    /** Returns its id. */
    suspend fun save(e: EntryEntity): Long {
        val id = db.withTransaction {
            val old = if (e.id == 0L) null else dao.entry(e.id)
            // The editor knows nothing of the key; losing it would let the month be posted again.
            val entry = if (old != null && e.sourceKey == null) e.copy(sourceKey = old.sourceKey) else e
            var accounts = dao.accounts()
            // An entry that already is an Invest or Withdraw stays saveable whatever the account's switch says now.
            if (old != null && old.type == e.type && old.account == e.account) {
                accounts = accounts.map { if (it.id == e.account) it.copy(tracksInvest = true) else it }
            }
            require(Budget.valid(entry, accounts)) { "That entry is not possible" }
            if (e.id == 0L) dao.insert(entry) else e.id.also { if (old != null) dao.update(entry) }
        }
        changed()
        return id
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
    suspend fun deleteCategory(name: String): Pair<CategoryEntity, Int>? {
        val removed = db.withTransaction {
            if (name == Budget.TOTAL) return@withTransaction null
            val all = dao.categories()
            val i = all.indexOfFirst { it.name == name }
            if (i < 0) null else (all[i] to i).also { dao.deleteCategory(name) }
        }
        changed()
        return removed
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
            // Older versions let the switch go off while such entries existed, which broke backups.
            trackWhereUsed()
        }
    }

    // ---- accounts -----------------------------------------------------------------------------

    private suspend fun investAccounts(): Set<Int> =
        dao.entries().filter { it.type == TX_INVEST || it.type == TX_WITHDRAW }.mapTo(HashSet()) { it.account }

    private suspend fun trackWhereUsed() {
        val used = investAccounts()
        dao.accounts().filter { it.id in used && !it.tracksInvest }.forEach { dao.updateAccount(it.copy(tracksInvest = true)) }
    }

    private fun tell(message: String) {
        Handler(Looper.getMainLooper()).post { Toast.makeText(Repo.context, message, Toast.LENGTH_LONG).show() }
    }

    suspend fun addAccount(name: String, tracksInvest: Boolean, startingBalance: Int) {
        val trimmed = name.trim().take(NAME_CHARS)
        if (trimmed.isEmpty()) return
        val added = db.withTransaction {
            val all = dao.accounts()
            if (Budget.nameTaken(trimmed, all)) return@withTransaction false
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
            true
        }
        if (added) changed() else tell("There is already an account called $trimmed")
    }

    suspend fun updateAccount(id: Int, name: String, tracksInvest: Boolean) {
        val trimmed = name.trim().take(NAME_CHARS)
        if (trimmed.isEmpty()) return
        val refused = db.withTransaction {
            val old = dao.account(id) ?: return@withTransaction null
            val why = ArrayList<String>()
            val renamed = !old.name.trim().equals(trimmed, ignoreCase = true)
            val name = if (renamed && Budget.nameTaken(trimmed, dao.accounts(), id)) {
                why += "There is already an account called $trimmed."
                old.name
            } else trimmed
            val tracks = tracksInvest || (old.tracksInvest && id in investAccounts()).also {
                if (it) why += "Investment tracking stays on: this account has Invest or Withdraw entries."
            }
            dao.updateAccount(old.copy(name = name, tracksInvest = tracks))
            why.joinToString(" ")
        }
        changed()
        if (!refused.isNullOrEmpty()) tell(refused)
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
            if (r.id == 0L) reserveReminderIds()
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
        Repo.followUp("due") { MoneyDue.post(Repo.context) }
    }

    /**
     * Moves the id counter past every reminder that entries still name, so a new reminder can never inherit the
     * "already posted" months of a deleted one. Call inside a transaction.
     */
    private suspend fun reserveReminderIds() {
        val top = dao.entries().mapNotNull { Restore.reminderOf(it.sourceKey) }.maxOrNull() ?: return
        if (dao.reminder(top) != null) return
        dao.insert(MoneyReminderEntity(id = top, name = "-", amount = 1, account = 0, type = TX_PAY, dayOfMonth = 1))
        dao.deleteReminder(top)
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
     * Restores the budget of a backup. Entries come in only while this phone has none of its own (unless
     * [replaceBudget] is true), so money is never counted twice. Accounts, limits and reminders the user already set up
     * are kept and added to. Returns the entries in the backup, or -1 if they were left out.
     * Must run inside a transaction so that a bad row rolls the whole import back.
     */
    suspend fun importFrom(root: JSONObject, replaceBudget: Boolean = false): Int {
        val budget = root.optJSONObject("budget") ?: return 0
        val entries = budget.getJSONArray("entries")
        val accountsIn = readAccounts(budget.optJSONArray("accounts"))
        val remindersIn = budget.optJSONArray("reminders")
        if (!replaceBudget && dao.entries().isNotEmpty()) {
            importReminderList(remindersIn, accountsIn)
            return if (entries.length() > 0) -1 else 0
        }
        val categoriesIn = budget.optJSONArray("categories") ?: JSONArray()
        val oldAccounts = dao.accounts()
        val oldCategories = dao.categories()
        val merge = !replaceBudget && !(
            (oldAccounts.isEmpty() || oldAccounts.toSet() == Budget.DEFAULT_ACCOUNTS.toSet()) &&
                oldCategories.all { it.monthLimit == 0 && it.name in Budget.DEFAULT_CATEGORIES } &&
                dao.reminders().isEmpty()
            )
        if (replaceBudget) {
            // Only what the backup carries is replaced: an older file must not wipe what it never knew about.
            dao.clearEntries()
            if (categoriesIn.length() > 0) dao.clearCategories()
            if (remindersIn != null) dao.reminders().forEach { dao.deleteReminder(it.id) }
            if (accountsIn.isNotEmpty()) dao.clearAccounts()
        }

        // ids maps the backup's account numbers to this phone's.
        val ids = HashMap<Int, Int>()
        if (merge) {
            ids.putAll(Restore.matchAccounts(accountsIn, oldAccounts))
            for (a in accountsIn) {
                val matched = ids[a.id]
                if (matched != null) {
                    if (a.tracksInvest) dao.account(matched)?.let { dao.updateAccount(it.copy(tracksInvest = true)) }
                } else {
                    val all = dao.accounts()
                    val free = if (all.none { it.id == a.id }) a.id else all.maxOf { it.id } + 1
                    // A number the backup itself uses for another account must not be taken.
                    val id = if (free != a.id && accountsIn.any { it.id == free }) maxOf(free, accountsIn.maxOf { it.id } + 1) else free
                    dao.insertAccount(a.copy(id = id, sortOrder = (all.maxOfOrNull { it.sortOrder } ?: -1) + 1))
                    ids[a.id] = id
                }
            }
        } else {
            accountsIn.forEach { dao.insertAccount(it) }
        }
        if (dao.accounts().isEmpty()) Budget.DEFAULT_ACCOUNTS.forEach { dao.insertAccount(it) }
        // A kept reminder still needs its account.
        for (r in dao.reminders()) if (dao.account(r.account) == null) {
            oldAccounts.firstOrNull { it.id == r.account }?.let { dao.insertAccount(it) }
        }

        val rows = (0 until entries.length()).map { entries.getJSONObject(it) }
        // Money on an account the file does not describe is still money: give it a place instead of failing.
        for (o in rows) {
            val used = listOf(o.getInt("account")) + if (o.getInt("type") == TX_TRANSFER) listOf(o.optInt("toAccount", -1)) else emptyList()
            for (id in used) if (id >= 0 && (ids[id] ?: id).let { dao.account(it) == null }) {
                dao.insertAccount(AccountEntity(id, "Account #$id", false, dao.accounts().maxOf { it.sortOrder } + 1, true))
            }
        }

        if (categoriesIn.length() > 0 && !merge) dao.clearCategories()
        for (i in 0 until categoriesIn.length()) {
            val o = categoriesIn.getJSONObject(i)
            val name = o.getString("name").trim().take(NAME_CHARS)
            val limit = o.optInt("monthLimit").coerceIn(0, Budget.MAX_AMOUNT)
            val mine = if (merge) dao.categories().firstOrNull { it.name.equals(name, ignoreCase = true) } else null
            if (mine == null) dao.addCategory(CategoryEntity(name, limit))
            else if (mine.monthLimit == 0) dao.setLimit(mine.name, limit)
        }
        if (replaceBudget && dao.categories().isEmpty()) {
            Budget.DEFAULT_CATEGORIES.forEach { dao.addCategory(CategoryEntity(it)) }
        }

        // Files written by 1.3 can hold Invest entries on an account whose switch was turned off afterwards.
        for (o in rows) if (o.getInt("type") == TX_INVEST || o.getInt("type") == TX_WITHDRAW) {
            val id = o.getInt("account")
            dao.account(ids[id] ?: id)?.let { if (!it.tracksInvest) dao.updateAccount(it.copy(tracksInvest = true)) }
        }
        val accounts = dao.accounts()

        // Imported reminders get fresh ids and their entries' keys follow (old id to new, null if none came in).
        val reminderIds: Map<Long, Long>? = if (remindersIn == null || dao.reminders().isNotEmpty()) null else {
            reserveReminderIds()
            readReminders(remindersIn).mapNotNull { (old, r) ->
                val mapped = r.copy(account = ids[r.account] ?: r.account)
                // One that does not fit is left out; the rest of the backup still comes in.
                if (!Due.valid(mapped, accounts)) null else old to dao.insert(mapped)
            }.toMap()
        }

        val seenKeys = HashSet<String>()
        for (o in rows) {
            val amount = o.getLong("amount")
            require(amount in -Budget.MAX_AMOUNT..Budget.MAX_AMOUNT) { "The backup has a bad budget entry" }
            val account = o.getInt("account")
            val to = o.optInt("toAccount", -1)
            val key = if (o.isNull("sourceKey")) null else o.optString("sourceKey").ifEmpty { null }
            val e = EntryEntity(
                // Dates are kept as written; only ones that would crash the screens are pulled in.
                day = o.getLong("day").coerceIn(0, Restore.MAX_DAY), account = ids[account] ?: account, type = o.getInt("type"),
                amount = amount.toInt(), toAccount = if (to < 0) -1 else ids[to] ?: to,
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

    private fun readAccounts(list: JSONArray?): List<AccountEntity> = (0 until (list?.length() ?: 0)).map { i ->
        val o = list!!.getJSONObject(i)
        val id = o.getInt("id")
        AccountEntity(
            id = id,
            name = o.getString("name").trim().take(NAME_CHARS).ifEmpty { "Account #$id" },
            tracksInvest = o.optBoolean("tracksInvest", false),
            sortOrder = o.optInt("sortOrder", i),
            archived = o.optBoolean("archived", false)
        )
    }

    /** Each readable reminder of a backup with the id it had there; a damaged one is left out. */
    private fun readReminders(list: JSONArray): List<Pair<Long, MoneyReminderEntity>> {
        val now = Due.index(YearMonth.now())
        return (0 until list.length()).mapNotNull { i ->
            runCatching {
                val o = list.getJSONObject(i)
                o.optLong("id", 0) to MoneyReminderEntity(
                    autoPost = o.optBoolean("autoPost", false),
                    name = o.getString("name").trim().take(NAME_CHARS), amount = o.getInt("amount"), account = o.getInt("account"),
                    type = o.getInt("type"), category = o.optString("category"), dayOfMonth = o.getInt("dayOfMonth"),
                    doneMonth = o.optInt("doneMonth").coerceIn(now - 12, now)
                )
            }.getOrNull()
        }
    }

    /**
     * Reminders for a phone that keeps its own log: only while it has none. Those that do not fit its accounts are
     * skipped, and nothing already past is due (its money is in this log, or never will be).
     */
    private suspend fun importReminderList(list: JSONArray?, accountsIn: List<AccountEntity>) {
        if (list == null || dao.reminders().isNotEmpty()) return
        val accounts = dao.accounts()
        val names = accountsIn.associate { it.id to it.name }
        val today = LocalDate.now()
        reserveReminderIds()
        for ((_, r) in readReminders(list)) {
            ReminderImport.beside(r, names[r.account], accounts, today)?.let { dao.insert(it) }
        }
    }
}
