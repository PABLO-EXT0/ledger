package com.daygroups.app.ui

import android.app.Application
import androidx.compose.runtime.Immutable
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.daygroups.app.BudgetRepo
import com.daygroups.app.Repo
import com.daygroups.app.alarm.BudgetAlerts
import com.daygroups.app.data.AccountEntity
import com.daygroups.app.data.CategoryEntity
import com.daygroups.app.data.EntryEntity
import com.daygroups.app.data.MoneyReminderEntity
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@Immutable
data class BudgetData(
    /** Newest first. */
    val entries: List<EntryEntity>,
    /** In the order added; the row with an empty name is the limit on all spending. */
    val categories: List<CategoryEntity>,
    /** Salary and bill reminders, by day of month. */
    val reminders: List<MoneyReminderEntity>,
    /** Ordered by sortOrder, id. */
    val accounts: List<AccountEntity>
)

class BudgetViewModel(app: Application) : AndroidViewModel(app) {
    private val dao = Repo.database.budget()

    /** null until the first database emission. */
    val data: StateFlow<BudgetData?> =
        combine(dao.observeEntries(), dao.observeCategories(), dao.observeReminders(), dao.observeAccounts(), ::BudgetData)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private fun run(block: suspend () -> Unit) { viewModelScope.launch { block() } }

    /** [fixes] are the corrections that go with [e]; they are only saved if it was. */
    fun save(e: EntryEntity, fixes: List<EntryEntity> = emptyList()) = run {
        // The screen has already closed, so a refused entry is reported here instead of crashing the app.
        try {
            BudgetRepo.save(e)
            fixes.forEach { BudgetRepo.save(it) }
        } catch (x: IllegalArgumentException) {
            android.widget.Toast.makeText(getApplication(), "Not saved. ${x.message}", android.widget.Toast.LENGTH_LONG).show()
        }
    }
    fun delete(id: Long, deleted: (EntryEntity) -> Unit) = run { BudgetRepo.delete(id)?.let(deleted) }
    fun restore(e: EntryEntity) = run { BudgetRepo.restore(e) }
    fun deleteMany(ids: Collection<Long>, deleted: (List<EntryEntity>) -> Unit) = run { deleted(BudgetRepo.deleteMany(ids)) }
    fun restoreMany(list: List<EntryEntity>) = run { BudgetRepo.restoreMany(list) }
    fun setCategoryMany(ids: Collection<Long>, category: String, changed: (Map<Long, String>) -> Unit) =
        run { changed(BudgetRepo.setCategoryMany(ids, category)) }
    fun restoreCategories(previous: Map<Long, String>) = run { BudgetRepo.restoreCategories(previous) }
    fun addCategory(name: String) = run { BudgetRepo.addCategory(name) }
    fun deleteCategory(name: String, deleted: (CategoryEntity, Int) -> Unit) = run {
        BudgetRepo.deleteCategory(name)?.let { (c, i) ->
            BudgetAlerts.clear(getApplication(), name)
            deleted(c, i)
        }
    }
    fun restoreCategory(c: CategoryEntity, index: Int) = run { BudgetRepo.restoreCategory(c, index) }
    fun setLimit(name: String, amount: Int) = run { BudgetRepo.setLimit(name, amount) }
    fun addAccount(name: String, tracksInvest: Boolean, startingBalance: Int) = run { BudgetRepo.addAccount(name, tracksInvest, startingBalance) }
    fun updateAccount(id: Int, name: String, tracksInvest: Boolean) = run { BudgetRepo.updateAccount(id, name, tracksInvest) }
    fun setAccountArchived(id: Int, archived: Boolean) = run { BudgetRepo.setAccountArchived(id, archived) }
    fun moveAccount(id: Int, up: Boolean) = run { BudgetRepo.moveAccount(id, up) }
    fun saveReminder(r: MoneyReminderEntity) = run { BudgetRepo.saveReminder(r) }
    fun deleteReminder(id: Long, deleted: (MoneyReminderEntity) -> Unit) = run { BudgetRepo.deleteReminder(id)?.let(deleted) }
    fun restoreReminder(r: MoneyReminderEntity) = run { BudgetRepo.restoreReminder(r) }
    fun logDue(id: Long, month: Int, amount: Int) = run { BudgetRepo.answer(id, month, amount) }
    fun skipDue(id: Long, month: Int, done: (BudgetRepo.Answer) -> Unit) = run { BudgetRepo.answer(id, month, null)?.let(done) }
    fun unanswer(a: BudgetRepo.Answer) = run { BudgetRepo.unanswer(a) }
}
