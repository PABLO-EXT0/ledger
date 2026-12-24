package com.daygroups.app.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface RoutineDao {
    @Query("SELECT * FROM products ORDER BY id")
    fun observeProducts(): Flow<List<ProductEntity>>

    @Query("SELECT * FROM routine_logs WHERE day >= :sinceDay")
    fun observeLogs(sinceDay: Long): Flow<List<LogEntity>>

    @Query("SELECT * FROM purchases ORDER BY day DESC, id DESC")
    fun observePurchases(): Flow<List<PurchaseEntity>>

    @Query("SELECT * FROM routine_days ORDER BY day")
    fun observeDays(): Flow<List<DayRecordEntity>>

    @Query("SELECT * FROM products ORDER BY id")
    suspend fun products(): List<ProductEntity>

    @Query("SELECT * FROM products WHERE id = :id")
    suspend fun product(id: Long): ProductEntity?

    @Query("SELECT * FROM routine_logs")
    suspend fun logs(): List<LogEntity>

    @Query("SELECT * FROM routine_logs WHERE day = :day")
    suspend fun logsOn(day: Long): List<LogEntity>

    @Query("SELECT * FROM purchases ORDER BY day DESC, id DESC")
    suspend fun purchases(): List<PurchaseEntity>

    @Query("SELECT * FROM routine_days ORDER BY day")
    suspend fun days(): List<DayRecordEntity>

    // Never REPLACE a product: that deletes the row and cascades its logs away.
    @Insert suspend fun insertProduct(p: ProductEntity): Long
    @Update suspend fun updateProduct(p: ProductEntity)
    @Delete suspend fun deleteProduct(p: ProductEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putLog(log: LogEntity)

    @Query("DELETE FROM routine_logs WHERE productId = :productId AND day = :day AND slot = :slot")
    suspend fun deleteLog(productId: Long, day: Long, slot: Int)

    @Insert suspend fun insertPurchase(p: PurchaseEntity): Long

    @Query("DELETE FROM purchases WHERE id = :id")
    suspend fun deletePurchase(id: Long)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun putDays(days: List<DayRecordEntity>)
}
