package com.daygroups.app

import android.app.Application
import android.content.SharedPreferences
import android.os.Looper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import org.robolectric.Shadows.shadowOf
import org.robolectric.RuntimeEnvironment
import com.daygroups.app.data.*
import com.daygroups.app.domain.Budget
import com.daygroups.app.domain.Due
import com.daygroups.app.util.Fmt
import java.time.LocalDate
import java.time.YearMonth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Export and import against a real database. One database lives for the whole class, so each test starts by wiping it. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class BackupImportTest {
    private val today = LocalDate.now()
    private val budget get() = Repo.database.budget()
    private val day get() = Repo.dao

    @Before fun wipe() = io { reset() }

    /** Runs off the main thread, as in the app, and keeps the main looper going for the calls that switch to it. */
    private fun <T> offMain(block: suspend () -> T): T {
        val job = CoroutineScope(Dispatchers.IO).async { block() }
        val end = System.currentTimeMillis() + 60_000
        while (!job.isCompleted) {
            check(System.currentTimeMillis() < end) { "Timed out" }
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(1)
        }
        return runBlocking { job.await() }
    }

    private fun io(block: suspend () -> Unit): Unit = offMain(block)

    private suspend fun reset() {
        val app = RuntimeEnvironment.getApplication()
        Repo.init(app)
        Repo.database.clearAllTables()
        // Repo lives across tests and holds the first test's preferences object, so that one is cleared.
        val prefs = Repo::class.java.getDeclaredField("prefs").apply { isAccessible = true }.get(Repo) as SharedPreferences
        prefs.edit().clear().commit()
        Fmt.currency = "EGP"
        BudgetRepo.seedIfNeeded()
    }

    private suspend fun fresh() = reset()

    private fun entry(account: Int = 0, type: Int = TX_PAY, amount: Int = 10, key: String? = null, note: String = "") =
        EntryEntity(day = today.toEpochDay(), account = account, type = type, amount = amount, note = note, sourceKey = key)

    private fun reminder(account: Int = 0, done: Int = Due.index(YearMonth.from(today)) - 6, id: Long = 0, auto: Boolean = true) =
        MoneyReminderEntity(id, "Salary", 1000, account, TX_SALARY, "", 1, done, auto)

    @Test fun backupMadeWithTrackingSwitchedOffStillRestores() = io {
        budget.insert(entry(account = 0, type = TX_INVEST))
        budget.updateAccount(budget.account(0)!!.copy(tracksInvest = false)) // what 1.3 allowed
        val file = Repo.exportJson()
        fresh()
        Repo.importJson(file)
        assertEquals(TX_INVEST, budget.entries().single().type)
        assertTrue(budget.account(0)!!.tracksInvest)
    }

    @Test fun trackingCannotBeSwitchedOffUnderInvestEntriesAndOldOnesStaySaveable() = io {
        val id = budget.insert(entry(type = TX_INVEST))
        BudgetRepo.updateAccount(0, "Main", false)
        assertTrue(budget.account(0)!!.tracksInvest)
        budget.updateAccount(budget.account(0)!!.copy(tracksInvest = false))
        BudgetRepo.save(budget.entry(id)!!.copy(amount = 25))
        assertEquals(25, budget.entry(id)!!.amount)
        BudgetRepo.seedIfNeeded()
        assertTrue(budget.account(0)!!.tracksInvest)
    }

    @Test fun keepCurrentNeverPostsOldMonthsAndMapsAccountsByName() = io {
        budget.insertAccount(AccountEntity(3, "Wallet", sortOrder = 3))
        budget.insert(reminder(account = 3))
        budget.insert(reminder(account = 1).copy(name = "Rent", type = TX_PAY))
        budget.insert(entry())
        val file = Repo.exportJson()
        fresh()
        budget.insertAccount(AccountEntity(3, "Other thing", sortOrder = 3))
        budget.insertAccount(AccountEntity(4, "wallet", sortOrder = 4))
        budget.insert(entry(amount = 1000, note = "logged by hand"))
        Repo.importJson(file)
        val rs = budget.reminders()
        assertEquals(setOf(4, 1), rs.map { it.account }.toSet())
        assertTrue(rs.all { it.doneMonth >= Due.startDone(1, today) })
        assertEquals(1, budget.entries().count { it.sourceKey == null })
        assertTrue(budget.entries().size <= 1 + 2) // at most this month's two, never the six past ones
    }

    @Test fun keepCurrentSkipsAReminderThatDoesNotFitInsteadOfFailing() = io {
        budget.insertAccount(AccountEntity(3, "Wallet", sortOrder = 3))
        budget.insert(reminder(account = 3, auto = false))
        budget.insert(entry())
        day.insertGroup(GroupEntity(name = "Work"))
        val file = Repo.exportJson()
        fresh()
        budget.insert(entry())
        assertEquals(1, Repo.importJson(file).first)
        assertTrue(budget.reminders().isEmpty())
    }

    @Test fun productsSharingANameAllComeBack() = io {
        val p = ProductEntity(
            name = "Shampoo", category = "", price = 1, picture = null, instructions = "", morningDays = 0, showerDays = 0,
            nightDays = 0, usesPerPack = 10.0, optional = false, restock = true, status = ST_ACTIVE, usesLeft = 5.0, used = 0.0,
            spares = 1, settledDay = today.toEpochDay(), warned = false
        )
        Repo.database.routine().insertProduct(p)
        Repo.database.routine().insertProduct(p.copy(spares = 2))
        val file = Repo.exportJson()
        fresh()
        assertEquals(2, Repo.importJson(file).second)
        assertEquals(listOf(1, 2), Repo.database.routine().products().map { it.spares }.sorted())
        assertEquals(0, Repo.importJson(file).second) // a second time adds nothing
        assertEquals(2, Repo.database.routine().products().size)
    }

    @Test fun replacingWithAnOlderBackupKeepsWhatItNeverHad() = io {
        budget.insertAccount(AccountEntity(3, "Wallet", sortOrder = 3))
        budget.insert(reminder(account = 3, auto = false))
        budget.insert(entry())
        val old = JSONObject(Repo.exportJson())
        old.getJSONObject("budget").apply { remove("reminders"); remove("accounts") }
        Repo.importJson(old.toString(), replaceBudget = true)
        assertEquals(1, budget.reminders().size)
        assertEquals("Wallet", budget.account(3)!!.name)
        assertEquals(1, budget.entries().size)
    }

    @Test fun setupWithoutEntriesIsMergedNotOverwritten() = io {
        budget.insertAccount(AccountEntity(3, "Savings", sortOrder = 3))
        budget.insert(entry(account = 3, amount = 77))
        val file = Repo.exportJson()
        fresh()
        budget.insertAccount(AccountEntity(3, "Wallet", sortOrder = 3))
        budget.setLimit("Food", 500)
        budget.insert(reminder(account = 3, auto = false))
        Repo.importJson(file)
        assertEquals("Wallet", budget.account(3)!!.name)
        val savings = budget.accounts().single { it.name == "Savings" }
        assertEquals(savings.id, budget.entries().single().account)
        assertEquals(500, budget.categories().single { it.name == "Food" }.monthLimit)
        assertEquals(3, budget.reminders().single().account)
    }

    @Test fun aNewReminderNeverReusesAnIdThatEntriesName() = io {
        budget.insert(entry(key = Due.key(5, 100)))
        BudgetRepo.saveReminder(reminder(auto = false))
        assertTrue(budget.reminders().single().id > 5)
    }

    @Test fun importedRemindersGetFreshIdsAndKeysFollow() = io {
        budget.insert(reminder(id = 900_000, auto = false))
        budget.insert(entry(key = Due.key(900_000, 100)))
        budget.insert(entry(key = Due.key(900_009, 100))) // its reminder was deleted
        val file = Repo.exportJson()
        fresh()
        Repo.importJson(file)
        val id = budget.reminders().single().id
        assertEquals(listOf(Due.key(id, 100), null), budget.entries().sortedBy { it.id }.map { it.sourceKey })
        BudgetRepo.saveReminder(reminder(auto = false))
        assertEquals(0, budget.countKey(Due.key(budget.reminders().maxOf { it.id }, 100)))
    }

    @Test fun setupAloneCountsAsDataWorthBackingUp() = io {
        assertTrue(Repo.isEmpty())
        budget.setLimit("Food", 500)
        assertFalse(Repo.isEmpty())
    }

    @Test fun editingAPostedEntryKeepsItsKey() = io {
        val id = budget.insert(entry(key = "r1:2"))
        BudgetRepo.save(entry(amount = 99).copy(id = id))
        assertEquals("r1:2", budget.entry(id)!!.sourceKey)
    }

    @Test fun settingsTrashShiftsAndSkipsSurviveANewPhone() = io {
        Repo.setCurrency("USD")
        Repo.budgetHidden = true
        Repo.groupByDay = true
        val g = day.insertGroup(GroupEntity(name = "Work", shiftMinutes = 30, shiftEpochDay = today.toEpochDay()))
        day.insertAlarm(AlarmEntity(groupId = g, hour = 6, minute = 0, skipTrigger = 123))
        val gone = day.insertAlarm(AlarmEntity(groupId = g, hour = 7, minute = 0))
        day.trashAlarm(gone, 5000)
        val old = day.insertGroup(GroupEntity(name = "Old"))
        day.insertAlarm(AlarmEntity(groupId = old, hour = 8, minute = 0))
        day.trashAlarmsOf(old, 6000); day.trashGroup(old, 6000)
        val file = Repo.exportJson()
        fresh()
        assertEquals(1, Repo.importJson(file).first)
        assertEquals("USD", Fmt.currency)
        assertTrue(Repo.budgetHidden && Repo.groupByDay)
        assertEquals(30, day.groups().single().shiftMinutes)
        assertEquals(123L, day.alarms().single().skipTrigger)
        assertEquals(listOf("Old"), day.trashedGroups().map { it.name })
        assertEquals(2, day.trashedAlarms().size)
        assertEquals(0, Repo.importJson(file).first) // importing again duplicates nothing
        assertEquals(1, day.groups().size)
        assertEquals(1, day.trashedGroups().size)
    }

    @Test fun groupsArriveSwitchedOffNextToExistingOnesAndSettingsStay() = io {
        Repo.setCurrency("USD")
        day.insertGroup(GroupEntity(name = "Backup", enabled = true, activatedAt = 9))
        val file = Repo.exportJson()
        fresh()
        day.insertGroup(GroupEntity(name = "Mine", enabled = true, activatedAt = 1))
        Repo.importJson(file)
        assertFalse(day.groups().single { it.name == "Backup" }.enabled)
        assertEquals("EGP", Fmt.currency)
    }

    @Test fun undoOfADeletedGroupLeavesItOn() = io {
        val id = day.insertGroup(GroupEntity(name = "Work", enabled = true, activatedAt = 42))
        val before = day.group(id)!!
        Repo.deleteGroup(before)
        Repo.restoreGroup(id, before)
        assertTrue(day.group(id)!!.enabled)
        assertEquals(42, day.group(id)!!.activatedAt)
    }

    @Test fun aNewerFormatIsRefusedAndFutureDatesAreKept() = io {
        budget.insert(entry().copy(day = today.toEpochDay() + 400))
        val file = Repo.exportJson()
        val newer = JSONObject(file).put("version", Repo.BACKUP_VERSION + 1).toString()
        fresh()
        assertTrue(runCatching { Repo.importJson(newer) }.exceptionOrNull() is IllegalArgumentException)
        Repo.importJson(file)
        assertEquals(today.toEpochDay() + 400, budget.entries().single().day)
    }

    /** The shape 1.3 wrote: version 5 without any of the new keys. */
    @Test fun aBackupFrom13Restores() = io {
        val accounts = JSONArray()
        Budget.DEFAULT_ACCOUNTS.forEach {
            accounts.put(JSONObject().put("id", it.id).put("name", it.name).put("tracksInvest", it.tracksInvest))
        }
        val file = """{"app":"daygroups","version":5,"exclusiveDays":3,"groups":[{"name":"W","enabled":true,"activatedAt":7,
            "daysMask":31,"alarms":[{"hour":6,"minute":30,"soundUri":null,"vibration":null,"oneTimeEpochDay":null}],
            "startEpochDay":null,"endEpochDay":null,"soundUri":null}],
            "budget":{"accounts":$accounts,"categories":[{"name":"Food","monthLimit":9}],"reminders":[],
            "entries":[{"day":20000,"account":0,"type":0,"amount":5,"toAccount":-1,"category":"Food","note":"x","sourceKey":null}]}}"""
        assertEquals(Triple(1, 0, 1), Repo.importJson(file))
        assertTrue(day.groups().single().enabled)
        assertEquals(3, Repo.exclusiveDays)
        assertEquals(9, budget.categories().single().monthLimit)
    }
}
