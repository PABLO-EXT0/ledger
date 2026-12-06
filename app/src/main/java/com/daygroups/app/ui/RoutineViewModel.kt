package com.daygroups.app.ui

import android.app.Application
import android.net.Uri
import androidx.compose.runtime.Immutable
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.daygroups.app.Repo
import com.daygroups.app.RoutineRepo
import com.daygroups.app.alarm.Reminders
import com.daygroups.app.data.DayRecordEntity
import com.daygroups.app.data.LogEntity
import com.daygroups.app.data.ProductEntity
import com.daygroups.app.data.PurchaseEntity
import com.daygroups.app.domain.Budget
import com.daygroups.app.domain.Routine
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate

@Immutable
data class RoutineData(
    /** As stored; today's ticks are not applied yet. */
    val products: List<ProductEntity>,
    /** Recent days only. */
    val logs: List<LogEntity>,
    val purchases: List<PurchaseEntity>
) {
    fun logsOn(day: LocalDate) = logs.filter { it.day == day.toEpochDay() }

    /** Products with the ticks of [day] applied: what stock, warnings and forecasts show. */
    fun effective(day: LocalDate): List<ProductEntity> = logsOn(day).let { l -> products.map { Routine.effective(it, l) } }
}

class RoutineViewModel(app: Application) : AndroidViewModel(app) {
    private val dao = Repo.database.routine()

    /** null until the first database emission. */
    val data: StateFlow<RoutineData?> = combine(
        dao.observeProducts(),
        // A week of slack, so a clock moved back still finds its logs.
        dao.observeLogs(RoutineRepo.today().toEpochDay() - 7),
        dao.observePurchases(),
        ::RoutineData
    ).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Finished days, oldest first; null until loaded. */
    val days: StateFlow<List<DayRecordEntity>?> =
        dao.observeDays().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private fun run(block: suspend () -> Unit) { viewModelScope.launch { block() } }

    fun settle() = run { RoutineRepo.settle() }
    fun setLog(productId: Long, slot: Int, state: Int?) = run { RoutineRepo.setLog(productId, slot, state) }
    fun save(p: ProductEntity, durationDays: Int?) = run { RoutineRepo.save(p, durationDays) }
    fun delete(p: ProductEntity, deleted: (RoutineRepo.Deleted) -> Unit) = run { RoutineRepo.delete(p)?.let(deleted) }
    fun restore(d: RoutineRepo.Deleted) = run { RoutineRepo.restore(d) }
    fun dropPicture(d: RoutineRepo.Deleted) = run { RoutineRepo.dropPicture(d) }
    fun restoreLog(day: Long, productId: Long, slot: Int, state: Int?) = run { RoutineRepo.restoreLog(day, productId, slot, state) }
    fun allDone(slot: Int, day: Long, done: (LongArray) -> Unit) = run { RoutineRepo.allDone(slot, day).takeIf { it.isNotEmpty() }?.let(done) }
    fun undoAllDone(slot: Int, day: Long, ids: LongArray) = run { RoutineRepo.undoAllDone(slot, day, ids) }
    fun openPack(id: Long) = run { RoutineRepo.openPack(id) }
    fun ranOut(id: Long) = run { RoutineRepo.ranOut(id) }
    fun stillHave(id: Long, days: Int) = run { RoutineRepo.stillHave(id, days) }
    fun bought(id: Long, qty: Int, unitPrice: Int, account: Int?, category: String = Budget.HEALTH) = run {
        Repo.boughtAccount = account ?: -1
        RoutineRepo.bought(id, qty, unitPrice, account, category)
    }

    suspend fun savePicture(uri: Uri): String = RoutineRepo.savePicture(uri)

    fun setReminder(slot: Int, on: Boolean, minutes: Int) = Repo.setReminder(slot, on, minutes)
    fun testNotification(): Boolean = Reminders.test(getApplication())
}
