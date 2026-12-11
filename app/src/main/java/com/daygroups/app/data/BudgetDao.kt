package com.daygroups.app.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface BudgetDao {
    @Query("SELECT * FROM budget_entries ORDER BY day DESC, id DESC")
    fun observeEntries(): Flow<List<EntryEntity>>

    /** In the order they were added. */
    @Query("SELECT * FROM budget_categories ORDER BY rowid")
    fun observeCategories(): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM budget_entries ORDER BY id")
    suspend fun entries(): List<EntryEntity>

    @Query("SELECT COUNT(*) FROM budget_entries WHERE sourceKey = :key")
    suspend fun countKey(key: String): Int

    @Query("SELECT * FROM budget_entries WHERE id = :id")
    suspend fun entry(id: Long): EntryEntity?

    @Query("SELECT * FROM budget_categories ORDER BY rowid")
    suspend fun categories(): List<CategoryEntity>

    @Insert suspend fun insert(e: EntryEntity): Long
    @Update suspend fun update(e: EntryEntity)

    @Query("DELETE FROM budget_entries WHERE id = :id")
    suspend fun delete(id: Long)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun addCategory(c: CategoryEntity)

    @Query("UPDATE budget_categories SET monthLimit = :limit WHERE name = :name")
    suspend fun setLimit(name: String, limit: Int)

    @Query("DELETE FROM budget_categories WHERE name = :name")
    suspend fun deleteCategory(name: String)

    @Query("DELETE FROM budget_categories")
    suspend fun clearCategories()

    @Query("SELECT * FROM money_reminders ORDER BY dayOfMonth, id")
    fun observeReminders(): Flow<List<MoneyReminderEntity>>

    @Query("SELECT * FROM money_reminders ORDER BY id")
    suspend fun reminders(): List<MoneyReminderEntity>

    @Query("SELECT * FROM money_reminders WHERE id = :id")
    suspend fun reminder(id: Long): MoneyReminderEntity?

    @Insert suspend fun insert(r: MoneyReminderEntity): Long
    @Update suspend fun update(r: MoneyReminderEntity)

    @Query("DELETE FROM money_reminders WHERE id = :id")
    suspend fun deleteReminder(id: Long)

    @Query("SELECT * FROM budget_accounts ORDER BY sortOrder, id")
    fun observeAccounts(): Flow<List<AccountEntity>>

    @Query("SELECT * FROM budget_accounts ORDER BY sortOrder, id")
    suspend fun accounts(): List<AccountEntity>

    @Query("SELECT * FROM budget_accounts WHERE id = :id")
    suspend fun account(id: Int): AccountEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAccount(a: AccountEntity)

    @Update suspend fun updateAccount(a: AccountEntity)

    @Query("DELETE FROM budget_accounts")
    suspend fun clearAccounts()

    @Query("DELETE FROM budget_entries")
    suspend fun clearEntries()
}
