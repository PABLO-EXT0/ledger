package com.daygroups.app.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.PrimaryKey

const val SLOT_MORNING = 0
const val SLOT_SHOWER = 1
const val SLOT_NIGHT = 2

const val ST_ACTIVE = 0
const val ST_PAUSED = 1
const val ST_RETIRED = 2

const val LOG_DONE = 1
const val LOG_SKIP = 2
/** Ticked, and its use is already in the stored stock (set by a manual stock correction). */
const val LOG_COUNTED = 3

@Entity(tableName = "products")
data class ProductEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val category: String = "",
    /** Whole EGP. */
    val price: Int = 0,
    /** File name in filesDir/products. */
    val picture: String? = null,
    val instructions: String = "",
    /** bit0 = Monday ... bit6 = Sunday, one mask per slot. */
    val morningDays: Int = 0,
    val showerDays: Int = 0,
    val nightDays: Int = 0,
    val usesPerPack: Double = 0.0,
    val optional: Boolean = false,
    val restock: Boolean = true,
    val status: Int = ST_ACTIVE,
    /** Uses left in the open pack; null = not opened. */
    val usesLeft: Double? = null,
    /** Uses counted from the open pack. */
    val used: Double = 0.0,
    val spares: Int = 0,
    /** Every day before this epoch day is accounted for. */
    val settledDay: Long = 0,
    val warned: Boolean = false,
    val timerSeconds: Int = 0,
    /** Counts toward the Routine money totals. */
    val health: Boolean = false
) {
    fun daysFor(slot: Int): Int = when (slot) {
        SLOT_MORNING -> morningDays
        SLOT_SHOWER -> showerDays
        else -> nightDays
    }
}

@Entity(
    tableName = "routine_logs",
    primaryKeys = ["productId", "day", "slot"],
    foreignKeys = [ForeignKey(
        entity = ProductEntity::class,
        parentColumns = ["id"],
        childColumns = ["productId"],
        onDelete = ForeignKey.CASCADE
    )]
)
data class LogEntity(val productId: Long, val day: Long, val slot: Int, val state: Int)

/** No foreign key: spending survives product deletion. */
@Entity(tableName = "purchases")
data class PurchaseEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val productId: Long,
    val name: String,
    val qty: Int,
    val unitPrice: Int,
    val day: Long
)

@Entity(tableName = "routine_days")
data class DayRecordEntity(@PrimaryKey val day: Long, val due: Int, val done: Int)
