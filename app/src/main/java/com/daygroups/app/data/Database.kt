package com.daygroups.app.data

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Update
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Dao
interface DayDao {
    @Query("SELECT * FROM alarm_groups WHERE deletedAt IS NULL ORDER BY sortOrder, id")
    fun observeGroups(): Flow<List<GroupEntity>>

    @Query("SELECT * FROM alarms WHERE deletedAt IS NULL")
    fun observeAlarms(): Flow<List<AlarmEntity>>

    @Query("SELECT * FROM alarm_groups WHERE deletedAt IS NULL ORDER BY sortOrder, id")
    suspend fun groups(): List<GroupEntity>

    @Query("SELECT * FROM alarms WHERE deletedAt IS NULL")
    suspend fun alarms(): List<AlarmEntity>

    @Query("SELECT * FROM alarm_groups WHERE id = :id")
    suspend fun group(id: Long): GroupEntity?

    @Query("SELECT * FROM alarms WHERE id = :id")
    suspend fun alarm(id: Long): AlarmEntity?

    @Query("SELECT * FROM alarms WHERE groupId = :groupId AND deletedAt IS NULL")
    suspend fun alarmsOf(groupId: Long): List<AlarmEntity>

    @Query("SELECT COUNT(*) FROM alarm_groups")
    suspend fun groupCount(): Int

    // ---- trash (soft delete) ------------------------------------------------------------------
    @Query("SELECT * FROM alarm_groups WHERE deletedAt IS NOT NULL")
    suspend fun trashedGroups(): List<GroupEntity>

    @Query("SELECT * FROM alarms WHERE deletedAt IS NOT NULL")
    suspend fun trashedAlarms(): List<AlarmEntity>

    @Query("SELECT * FROM alarm_groups WHERE deletedAt IS NOT NULL ORDER BY deletedAt DESC")
    fun observeTrashedGroups(): Flow<List<GroupEntity>>

    @Query("SELECT * FROM alarms WHERE deletedAt IS NOT NULL ORDER BY deletedAt DESC")
    fun observeTrashedAlarms(): Flow<List<AlarmEntity>>

    @Query("UPDATE alarm_groups SET deletedAt = :t, enabled = 0 WHERE id = :id")
    suspend fun trashGroup(id: Long, t: Long)

    @Query("UPDATE alarms SET deletedAt = :t WHERE groupId = :gid AND deletedAt IS NULL")
    suspend fun trashAlarmsOf(gid: Long, t: Long)

    @Query("UPDATE alarms SET deletedAt = :t WHERE id = :id")
    suspend fun trashAlarm(id: Long, t: Long)

    @Query("UPDATE alarm_groups SET deletedAt = NULL WHERE id = :id")
    suspend fun untrashGroup(id: Long)

    @Query("UPDATE alarms SET deletedAt = NULL WHERE groupId = :gid AND deletedAt = :t")
    suspend fun untrashAlarmsOf(gid: Long, t: Long)

    @Query("UPDATE alarms SET deletedAt = NULL WHERE id = :id")
    suspend fun untrashAlarm(id: Long)

    @Query("DELETE FROM alarm_groups WHERE id = :id")
    suspend fun hardDeleteGroup(id: Long) // alarms cascade

    @Query("DELETE FROM alarms WHERE id = :id")
    suspend fun hardDeleteAlarm(id: Long)

    @Query("DELETE FROM alarms WHERE deletedAt IS NOT NULL AND deletedAt < :before")
    suspend fun purgeAlarms(before: Long)

    @Query("DELETE FROM alarm_groups WHERE deletedAt IS NOT NULL AND deletedAt < :before")
    suspend fun purgeGroups(before: Long)

    @Query("DELETE FROM alarms WHERE deletedAt IS NOT NULL")
    suspend fun emptyTrashAlarms()

    @Query("DELETE FROM alarm_groups WHERE deletedAt IS NOT NULL")
    suspend fun emptyTrashGroups()

    @Insert suspend fun insertGroup(g: GroupEntity): Long
    @Update suspend fun updateGroup(g: GroupEntity)

    @Insert suspend fun insertAlarm(a: AlarmEntity): Long
    @Insert suspend fun insertAlarms(list: List<AlarmEntity>)
    @Update suspend fun updateAlarm(a: AlarmEntity)

    @Query("UPDATE alarm_groups SET enabled = :on WHERE id = :id")
    suspend fun setGroupEnabled(id: Long, on: Boolean)

    @Query("UPDATE alarm_groups SET enabled = 1, activatedAt = :t WHERE id = :id")
    suspend fun activateGroup(id: Long, t: Long)

    @Query("UPDATE alarm_groups SET enabled = 0 WHERE id != :id")
    suspend fun disableOthers(id: Long)

    @Query("UPDATE alarms SET skipTrigger = :t WHERE id = :id")
    suspend fun setSkip(id: Long, t: Long?)

    @Query("UPDATE alarms SET enabled = :on WHERE id = :id")
    suspend fun setAlarmEnabled(id: Long, on: Boolean)

    // ---- one-day alarms -----------------------------------------------------------------------
    @Query("SELECT * FROM day_alarms WHERE deletedAt IS NULL ORDER BY day, hour, minute, id")
    fun observeDayAlarms(): Flow<List<DayAlarmEntity>>

    @Query("SELECT * FROM day_alarms WHERE deletedAt IS NOT NULL ORDER BY deletedAt DESC")
    fun observeTrashedDayAlarms(): Flow<List<DayAlarmEntity>>

    @Query("SELECT * FROM day_alarms WHERE deletedAt IS NULL ORDER BY day, hour, minute, id")
    suspend fun dayAlarms(): List<DayAlarmEntity>

    @Query("SELECT * FROM day_alarms WHERE id = :id")
    suspend fun dayAlarm(id: Long): DayAlarmEntity?

    @Insert suspend fun insertDayAlarm(a: DayAlarmEntity): Long
    @Update suspend fun updateDayAlarm(a: DayAlarmEntity)

    @Query("DELETE FROM day_alarms WHERE id = :id")
    suspend fun hardDeleteDayAlarm(id: Long)

    @Query("DELETE FROM day_alarms WHERE deletedAt IS NOT NULL AND deletedAt < :before")
    suspend fun purgeDayAlarms(before: Long)

    @Query("DELETE FROM day_alarms WHERE deletedAt IS NOT NULL")
    suspend fun emptyTrashDayAlarms()
}

@Database(
    entities = [GroupEntity::class, AlarmEntity::class, ProductEntity::class, LogEntity::class, PurchaseEntity::class, DayRecordEntity::class,
        EntryEntity::class, CategoryEntity::class, MoneyReminderEntity::class, AccountEntity::class, DayAlarmEntity::class],
    version = 12, exportSchema = true
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun dao(): DayDao
    abstract fun routine(): RoutineDao
    abstract fun budget(): BudgetDao
}

/** v1 -> v2: soft delete (trash). */
val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE alarm_groups ADD COLUMN deletedAt INTEGER")
        db.execSQL("ALTER TABLE alarms ADD COLUMN deletedAt INTEGER")
    }
}

/** v2 -> v3: per-alarm recurrence. */
val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE alarms ADD COLUMN recurrence INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE alarms ADD COLUMN customDaysMask INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE alarms ADD COLUMN oneTimeEpochDay INTEGER")
    }
}

/** v3 -> v4: remember when a group was last switched on (exclusive-day tie-break). */
val MIGRATION_3_4 = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE alarm_groups ADD COLUMN activatedAt INTEGER NOT NULL DEFAULT 0")
    }
}

/** v4 -> v5: skip the next occurrence of an alarm. */
val MIGRATION_4_5 = object : Migration(4, 5) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE alarms ADD COLUMN skipTrigger INTEGER")
    }
}

/** v5 -> v6: Routine tab tables. Only adds; the SQL must match what Room generates. */
val MIGRATION_5_6 = object : Migration(5, 6) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `products` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, " +
                "`category` TEXT NOT NULL, `price` INTEGER NOT NULL, `picture` TEXT, `instructions` TEXT NOT NULL, " +
                "`morningDays` INTEGER NOT NULL, `showerDays` INTEGER NOT NULL, `nightDays` INTEGER NOT NULL, " +
                "`usesPerPack` REAL NOT NULL, `optional` INTEGER NOT NULL, `restock` INTEGER NOT NULL, `status` INTEGER NOT NULL, " +
                "`usesLeft` REAL, `used` REAL NOT NULL, `spares` INTEGER NOT NULL, `settledDay` INTEGER NOT NULL, " +
                "`warned` INTEGER NOT NULL)"
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `routine_logs` (`productId` INTEGER NOT NULL, `day` INTEGER NOT NULL, " +
                "`slot` INTEGER NOT NULL, `state` INTEGER NOT NULL, PRIMARY KEY(`productId`, `day`, `slot`), " +
                "FOREIGN KEY(`productId`) REFERENCES `products`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )"
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `purchases` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `productId` INTEGER NOT NULL, " +
                "`name` TEXT NOT NULL, `qty` INTEGER NOT NULL, `unitPrice` INTEGER NOT NULL, `day` INTEGER NOT NULL)"
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `routine_days` (`day` INTEGER NOT NULL, `due` INTEGER NOT NULL, " +
                "`done` INTEGER NOT NULL, PRIMARY KEY(`day`))"
        )
    }
}

/** v6 -> v7: Budget tab tables. Only adds; the SQL must match what Room generates. */
val MIGRATION_6_7 = object : Migration(6, 7) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `budget_entries` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `day` INTEGER NOT NULL, " +
                "`account` INTEGER NOT NULL, `type` INTEGER NOT NULL, `amount` INTEGER NOT NULL, `toAccount` INTEGER NOT NULL, " +
                "`category` TEXT NOT NULL, `note` TEXT NOT NULL)"
        )
        db.execSQL("CREATE TABLE IF NOT EXISTS `budget_categories` (`name` TEXT NOT NULL, `monthLimit` INTEGER NOT NULL, PRIMARY KEY(`name`))")
    }
}

/** v7 -> v8: salary and bill reminders. Only adds; the SQL must match what Room generates. */
val MIGRATION_7_8 = object : Migration(7, 8) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `money_reminders` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, " +
                "`amount` INTEGER NOT NULL, `account` INTEGER NOT NULL, `type` INTEGER NOT NULL, `category` TEXT NOT NULL, " +
                "`dayOfMonth` INTEGER NOT NULL, `doneMonth` INTEGER NOT NULL)"
        )
    }
}

/** v8 -> v9: budget accounts, product timer seconds, and group one-day shift. */
val MIGRATION_8_9 = object : Migration(8, 9) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `budget_accounts` (`id` INTEGER NOT NULL, `name` TEXT NOT NULL, " +
                "`tracksInvest` INTEGER NOT NULL, `sortOrder` INTEGER NOT NULL, `archived` INTEGER NOT NULL, PRIMARY KEY(`id`))"
        )
        db.execSQL("INSERT OR IGNORE INTO `budget_accounts` VALUES (0, 'Main', 1, 0, 0), (1, 'Bank', 1, 1, 0), (2, 'Cash', 0, 2, 0)")
        db.execSQL("ALTER TABLE products ADD COLUMN timerSeconds INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE alarm_groups ADD COLUMN shiftMinutes INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE alarm_groups ADD COLUMN shiftEpochDay INTEGER")
    }
}

/** v9 -> v10: products can be flagged as Health. */
val MIGRATION_9_10 = object : Migration(9, 10) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE products ADD COLUMN health INTEGER NOT NULL DEFAULT 0")
    }
}

/**
 * v10 -> v11: recurring reminders. [MoneyReminderEntity.autoPost] defaults to off and [EntryEntity.sourceKey] to null,
 * so every existing row keeps its meaning. No data is touched; the SQL must match what Room generates.
 */
val MIGRATION_10_11 = object : Migration(10, 11) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE money_reminders ADD COLUMN autoPost INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE budget_entries ADD COLUMN sourceKey TEXT")
    }
}

/** v11 -> v12: one-day alarms, in a table of their own. Only adds; the SQL must match what Room generates. */
val MIGRATION_11_12 = object : Migration(11, 12) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `day_alarms` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `hour` INTEGER NOT NULL, " +
                "`minute` INTEGER NOT NULL, `label` TEXT NOT NULL, `day` INTEGER NOT NULL, `setAt` INTEGER NOT NULL, " +
                "`firedDay` INTEGER, `snoozeAt` INTEGER, `done` INTEGER NOT NULL, `missed` INTEGER NOT NULL, `deletedAt` INTEGER)"
        )
    }
}
