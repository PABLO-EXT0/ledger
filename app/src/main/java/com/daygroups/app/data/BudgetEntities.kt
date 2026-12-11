package com.daygroups.app.data

import androidx.room.Entity
import androidx.room.PrimaryKey

const val ACC_HALAN = 0
const val ACC_BANK = 1
const val ACC_CASH = 2

const val TX_PAY = 0
const val TX_INVEST = 1
const val TX_SALARY = 2
const val TX_TRANSFER = 3
const val TX_CORRECT = 4
const val TX_WITHDRAW = 5
const val TX_ADD = 6

@Entity(tableName = "budget_accounts")
data class AccountEntity(
    @PrimaryKey val id: Int,
    val name: String,
    val tracksInvest: Boolean = false,
    val sortOrder: Int = 0,
    val archived: Boolean = false
)

/** One line of the budget log. Balances are never stored; they are the sum of these. */
@Entity(tableName = "budget_entries")
data class EntryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val day: Long,
    val account: Int,
    val type: Int,
    /** Whole EGP; positive, except for TX_CORRECT where it is the signed difference. */
    val amount: Int,
    /** Receiving account of a transfer, else -1. */
    val toAccount: Int = -1,
    /** Pay only. Kept even if the category is later deleted. */
    val category: String = "",
    val note: String = "",
    /**
     * Set only on entries posted from a recurring reminder: "r<reminderId>:<month>" (see Due.key).
     * At most one entry may carry a given key, which is what makes posting idempotent. Null otherwise.
     */
    val sourceKey: String? = null
)

/** A spending category and its monthly limit (0 = none). The blank name holds the limit for total spending. */
@Entity(tableName = "budget_categories")
data class CategoryEntity(
    @PrimaryKey val name: String,
    val monthLimit: Int = 0
)

/** A salary or bill that comes round monthly. It only asks; money is logged when the user says so. */
@Entity(tableName = "money_reminders")
data class MoneyReminderEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val amount: Int,
    val account: Int,
    /** TX_SALARY or TX_PAY. */
    val type: Int,
    val category: String = "",
    /** 1 to 31. */
    val dayOfMonth: Int,
    /** Last month answered (logged or skipped), as year * 12 + month - 1. */
    val doneMonth: Int = 0,
    /** True: each due month is posted as an entry by itself at 10:00, instead of waiting for "Log it". */
    val autoPost: Boolean = false
)
