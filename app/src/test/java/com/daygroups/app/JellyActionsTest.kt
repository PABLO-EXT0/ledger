package com.daygroups.app

import android.app.Application
import android.content.SharedPreferences
import android.os.Looper
import com.daygroups.app.data.*
import com.daygroups.app.domain.Budget
import com.daygroups.app.domain.DayAlarms
import com.daygroups.app.domain.Due
import com.daygroups.app.domain.Preset
import com.daygroups.app.domain.Schedule
import com.daygroups.app.ui.jelly.JellyCore
import com.daygroups.app.util.Fmt
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Every action of the web screens and its way back, against a real database and through the same door as the page. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class JellyActionsTest {
    private val budget get() = Repo.database.budget()
    private val routine get() = Repo.database.routine()
    private val today = LocalDate.now().toEpochDay()

    /** Off the main thread as in the app, with the main looper kept going for what switches to it. */
    private fun io(block: suspend () -> Unit) {
        val job = CoroutineScope(Dispatchers.IO).async { block() }
        val end = System.currentTimeMillis() + 60_000
        while (!job.isCompleted) {
            check(System.currentTimeMillis() < end) { "Timed out" }
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(1)
        }
        runBlocking { job.await() }
    }

    @Before fun wipe() = io {
        Repo.init(RuntimeEnvironment.getApplication())
        Repo.followedUp()
        Repo.database.clearAllTables()
        val prefs = Repo::class.java.getDeclaredField("prefs").apply { isAccessible = true }.get(Repo) as SharedPreferences
        prefs.edit().clear().commit()
        Fmt.currency = "EGP"
        BudgetRepo.seedIfNeeded()
        JellyCore.reset()
    }

    /** What is still owed waits for the main looper, which does not outlive the test. The next class gets a clean phone. */
    @After fun settle() = io {
        Repo.followedUp()
        Repo.database.clearAllTables()
        shadowOf(alarmManager).scheduledAlarms.toList().forEach { a -> a.operation?.let(alarmManager::cancel) }
    }

    private val alarmManager get() = Repo.context.getSystemService(android.content.Context.ALARM_SERVICE) as android.app.AlarmManager

    private suspend fun raw(name: String, vararg args: Any?): JSONObject {
        val r = JSONObject(JellyCore.act(name, JSONArray().also { a -> args.forEach { a.put(it ?: JSONObject.NULL) } }.toString()))
        // What the page is told is what there is.
        assertEquals(name, body(JSONObject(JellyCore.state())), body(r.getJSONObject("state")))
        return r
    }

    private fun body(s: JSONObject): String {
        s.remove("at")
        return s.toString()
    }

    private suspend fun act(name: String, vararg args: Any?): JSONObject = raw(name, *args).also { assertTrue("$name: ${it.opt("error")}", it.getBoolean("ok")) }
    private suspend fun refused(name: String, vararg args: Any?): String = raw(name, *args).also { assertFalse(name, it.getBoolean("ok")) }.getString("error")
    private fun JSONObject.data() = getJSONObject("data")
    private fun JSONObject.part(name: String) = getJSONObject("state").getJSONObject(name)
    private fun JSONObject.list(key: String) = getJSONArray(key).let { a -> (0 until a.length()).map { a.getJSONObject(it) } }

    /** Everything an action could touch, apart from marks nobody sees. */
    private suspend fun everything(): String = listOf(
        Repo.dao.groups(), Repo.dao.alarms(), Repo.dao.dayAlarms(), routine.products().map { it.copy(warned = false) }, routine.logs().sortedBy { it.toString() }, routine.purchases(), budget.entries(),
        budget.reminders(), budget.categories(), budget.accounts(), Repo.timerPresets, Repo.todayOverride(), Repo.snoozedAlarms(), Repo.exclusiveDays
    ).joinToString("\n")

    /** Runs [name], checks that it changed something, takes it back and checks that everything is as before. */
    private suspend fun thereAndBack(name: String, vararg args: Any?): JSONObject {
        val before = everything()
        val r = act(name, *args)
        assertNotEquals(name, before, everything())
        assertEquals(r.getString("label"), r.getJSONObject("state").getString("canUndo"))
        val u = act("undo")
        assertEquals(r.getString("label"), u.getString("label"))
        assertEquals(name, before, everything())
        return r
    }

    private suspend fun group(name: String = "Work", days: Int = Schedule.ALL_DAYS, on: Boolean = true) =
        Repo.dao.insertGroup(GroupEntity(name = name, daysMask = days, enabled = on, activatedAt = 77))

    private val soon get() = LocalDateTime.now().plusHours(2).truncatedTo(ChronoUnit.MINUTES)
    private suspend fun alarm(gid: Long, t: LocalDateTime = soon, label: String = "Wake") =
        Repo.dao.insertAlarm(AlarmEntity(groupId = gid, hour = t.hour, minute = t.minute, label = label))

    private suspend fun next() = JSONObject(JellyCore.state()).getJSONObject("alarms").getJSONObject("next")

    @Test fun skippingAndBringingBack() = io {
        val id = alarm(group())
        val key = next().getString("key")
        val r = thereAndBack("skip", key)
        assertEquals(key, r.data().getString("key"))
        assertNotEquals(key, r.data().getJSONObject("next").getString("key"))
        act("skip", key)
        assertTrue("already" in refused("skip", key))
        // There is room for one skip only.
        assertTrue("Bring that one back" in refused("skip", next().getString("key")))
        thereAndBack("unskip", key)
        act("unskip", key)
        assertNull(Repo.dao.alarm(id)!!.skipTrigger)
        refused("skip", "$id:${System.currentTimeMillis() - 1000}")
        refused("skip", "$id:${System.currentTimeMillis() + 5_000_000}")
        refused("skip", "999:${System.currentTimeMillis() + 5_000_000}")
        refused("skip", "nonsense")
        refused("skip")
    }

    @Test fun callingOffASnooze() = io {
        val id = alarm(group())
        val at = System.currentTimeMillis() + 300_000
        Repo.addSnooze(id, at)
        assertEquals("z$id:$at", next().getString("key"))
        val r = thereAndBack("skip", "z$id:$at")
        assertEquals("Snooze called off", r.getString("label"))

        val a = Repo.saveDayAlarm(0, soon.hour, soon.minute, "Once")
        val snoozed = a.copy(firedDay = today, snoozeAt = at)
        Repo.dao.updateDayAlarm(snoozed)
        Repo.addSnooze(DayAlarms.pseudoId(a.id), at)
        thereAndBack("skip", "z${DayAlarms.pseudoId(a.id)}:$at")
        act("skip", "z${DayAlarms.pseudoId(a.id)}:$at")
        assertTrue(Repo.dao.dayAlarm(a.id)!!.done)
    }

    @Test fun groupsAndTheirAlarmsSwitch() = io {
        val off = group("Off", on = false)
        val on = group("On")
        val id = alarm(on)
        assertEquals(true, thereAndBack("toggleGroup", off).data().get("on"))
        // Turned off and back on by undo, it still wins or loses exclusive days as before.
        assertEquals("On off", thereAndBack("toggleGroup", on).getString("label"))
        assertEquals(false, thereAndBack("toggleAlarm", id).data().get("on"))
        thereAndBack("shiftGroup", on, 15)
        act("shiftGroup", on, 15)
        assertEquals(30, act("shiftGroup", on, 15).data().getInt("shift"))
        assertEquals(30, Repo.dao.group(on)!!.shiftMinutes)
        assertTrue("past" in refused("shiftGroup", on, -600))
        refused("shiftGroup", on, 100_000)
        refused("toggleGroup", 4711)
        refused("toggleAlarm", "x")
    }

    @Test fun onlyOneGroupToday() = io {
        val a = group("A")
        val b = group("B", on = false)
        val r = thereAndBack("onlyToday", b)
        assertEquals(b, r.part("alarms").getLong("only"))
        act("onlyToday", a)
        thereAndBack("onlyToday", b)
        thereAndBack("onlyToday", null)
        assertEquals(a, Repo.todayOverride()!!.second)
    }

    @Test fun addingMovingAndDeletingAlarms() = io {
        val g = group()
        val r = act("addAlarm", JSONObject().put("min", 1500).put("title", "  Late\nnight ").put("g", g))
        val id = r.data().getLong("id")
        Repo.dao.alarm(id)!!.let { assertEquals(listOf(1, 0, "Late night", 10), listOf(it.hour, it.minute, it.label, it.snoozeMinutes)) }
        thereAndBack("moveAlarm", id, -30)
        act("moveAlarm", id, -30)
        assertEquals(23, Repo.dao.alarm(id)!!.hour)
        thereAndBack("deleteAlarm", id)
        // Another change in between survives the way back.
        act("moveAlarm", id, 600)
        Repo.dao.updateAlarm(Repo.dao.alarm(id)!!.copy(label = "Renamed"))
        act("undo")
        Repo.dao.alarm(id)!!.let { assertEquals(23 to "Renamed", it.hour to it.label) }

        val off = group("Holiday", on = false)
        assertTrue("will not ring" in act("addAlarm", JSONObject().put("min", 420).put("g", off)).getString("label"))
        act("undo")
        assertEquals(0, Repo.dao.alarmsOf(off).size)
        refused("addAlarm", JSONObject().put("min", 420).put("g", 999))
        refused("addAlarm", JSONObject().put("title", "x"))
    }

    @Test fun oneDayAlarms() = io {
        val min = soon.hour * 60 + soon.minute
        val r = act("addAlarm", JSONObject().put("min", min).put("title", "x".repeat(900)))
        val id = r.data().getLong("id")
        assertTrue(DayAlarms.isDayAlarm(id))
        assertEquals(id, next().getLong("id"))
        assertEquals("d$id", next().getString("key").substringBefore(':'))
        assertEquals(200, next().getString("title").length)
        thereAndBack("moveAlarm", id, (min + 5) % 1440)
        thereAndBack("deleteAlarm", id)
        thereAndBack("skip", next().getString("key"))
        act("deleteAlarm", id)
        refused("deleteAlarm", id)
        refused("moveAlarm", id, 5)
        act("undo")
        act("undo")
        assertEquals(0, Repo.dao.dayAlarms().size)
    }

    private suspend fun product(name: String, slots: Int = 1, optional: Boolean = false, price: Int = 100) = routine.insertProduct(
        ProductEntity(
            name = name, morningDays = if (slots and 1 != 0) 127 else 0, nightDays = if (slots and 4 != 0) 127 else 0, price = price,
            usesPerPack = 10.0, usesLeft = 5.0, optional = optional, settledDay = RoutineRepo.today().toEpochDay()
        )
    )

    @Test fun tickingSkippingAndFinishingASlot() = io {
        val a = product("Wash", 5)
        val b = product("Balm", optional = true)
        val c = product("Cream")
        val r = thereAndBack("tick", "$a:m")
        assertTrue(r.data().getBoolean("done"))
        assertFalse(r.data().getBoolean("slotDone"))
        assertEquals("done", r.data().getJSONObject("step").getString("state"))
        act("tick", "$a:m")
        val last = act("tick", "$c:m")
        assertTrue(last.data().getBoolean("slotDone"))
        assertFalse(last.data().getBoolean("allDone"))
        assertFalse(thereAndBack("tick", "$c:m").data().getBoolean("done"))
        thereAndBack("skipStep", "$a:m") // from done to skipped and back to done
        thereAndBack("skipStep", "$b:m")
        assertTrue(act("tick", "$a:n").data().getBoolean("allDone"))
        act("undo")
        val all = thereAndBack("slotDone", "n")
        assertEquals("[\"$a:n\"]", all.data().getJSONArray("keys").toString())
        assertTrue(all.data().getBoolean("allDone"))
        assertTrue("Nothing is left" in refused("slotDone", "m"))
        refused("slotDone", "x")
        refused("tick", "$c:n")
        refused("tick", "999:m")
        refused("tick", "m")
    }

    @Test fun buyingAPack() = io {
        val id = product("Serum")
        val r = thereAndBack("buy", id)
        assertEquals("Serum bought", r.getString("label"))
        assertEquals(15, r.data().getInt("left"))
        assertEquals(0, budget.entries().size)
        // Paid from the account used last, as the purchase sheet would suggest.
        Repo.boughtAccount = 2
        assertEquals("Serum bought, 100 from Cash", thereAndBack("buy", id).getString("label"))
        act("buy", id)
        assertEquals(listOf(100 to "Health"), budget.entries().map { it.amount to it.category })
        // The new pack was opened before the purchase is taken back.
        RoutineRepo.openPack(id)
        act("undo")
        assertEquals(0 to 0.0, routine.product(id)!!.let { it.spares to it.usesLeft })
        assertEquals(0, budget.entries().size)
        refused("buy", 999)
    }

    @Test fun spendingTellsWhenALimitIsCrossed() = io {
        BudgetRepo.setLimit("Food", 300)
        BudgetRepo.setLimit("", 1000)
        fun food(n: Any) = JSONObject().put("amount", n).put("category", "Food").put("note", " Dinner ").put("account", 1)
        val r = thereAndBack("spend", food(200))
        assertEquals("200 on Food", r.getString("label"))
        assertFalse(r.data().getBoolean("crossed"))
        assertEquals("Dinner", r.data().getJSONObject("entry").getString("title"))
        assertEquals("Bank", r.data().getJSONObject("entry").getString("account"))
        assertEquals(-200, r.data().getInt("total"))
        act("spend", food("200"))
        val over = act("spend", food(200.4))
        assertTrue(over.data().getBoolean("crossed"))
        assertEquals(400, over.data().getJSONObject("limit").getInt("spent"))
        assertEquals(400, over.data().getJSONObject("all").getInt("spent"))
        assertFalse(act("spend", food(1)).data().getBoolean("crossed"))
        // Nothing said about the account: the last one again.
        act("spend", JSONObject().put("amount", 5))
        assertEquals(1 to "", budget.entries().last().let { it.account to it.category })
        for (bad in listOf<Any>(0, -5, 0.2, 1_000_000_000, 1e300, "abc", JSONObject.NULL)) refused("spend", food(bad))
        refused("spend", JSONObject().put("amount", 5).put("category", "Nope"))
        refused("spend", JSONObject().put("amount", 5).put("account", 9))
        BudgetRepo.setAccountArchived(1, true)
        refused("spend", food(5))
        act("toggleHidden")
        assertEquals("•••• on Food", act("spend", JSONObject().put("amount", 5).put("category", "Food")).getString("label"))
    }

    @Test fun moneyInAndMoneyMoved() = io {
        assertEquals("add", thereAndBack("addMoney", JSONObject().put("amount", 900).put("tag", "Gift")).data().getJSONObject("entry").getString("type"))
        act("addMoney", JSONObject().put("amount", 9500).put("tag", "Salary").put("account", 0))
        assertEquals(TX_SALARY to "", budget.entries().single().let { it.type to it.category })
        val r = thereAndBack("move", JSONObject().put("amount", 800).put("from", 0).put("to", 2))
        assertEquals("800 to Cash", r.getString("label"))
        assertEquals(9500, r.data().getInt("total"))
        assertEquals(listOf(8700, 0, 800), r.part("money").list("accounts").map { it.getInt("balance") })
        refused("move", JSONObject().put("amount", 800).put("from", 0).put("to", 0))
        refused("move", JSONObject().put("amount", 800).put("from", 0))
        val id = budget.entries().single().id
        thereAndBack("deleteEntry", id)
        refused("deleteEntry", 999)
        // A later count of the balance needs an answer that only the entry's own page asks for.
        BudgetRepo.save(EntryEntity(day = today, account = 0, type = TX_CORRECT, amount = 5))
        val asked = raw("deleteEntry", id)
        assertFalse(asked.getBoolean("ok"))
        assertEquals("entry/$id", asked.getString("open"))
        assertEquals(2, budget.entries().size)
    }

    @Test fun answeringWhatIsDue() = io {
        val now = Due.index(YearMonth.now())
        val id = budget.insert(MoneyReminderEntity(name = "Internet", amount = 420, account = 0, type = TX_PAY, category = "Bills", dayOfMonth = 1, doneMonth = now - 2))
        val r = thereAndBack("logDue", id)
        assertEquals(420, r.data().getInt("amount"))
        thereAndBack("skipDue", id)
        act("skipDue", id) // last month's
        act("logDue", id)
        assertEquals(listOf("r$id:$now"), budget.entries().map { it.sourceKey })
        assertTrue("not due" in refused("logDue", id))
        refused("skipDue", 999)
        // What is gone since is not brought back twice.
        act("undo")
        act("undo")
        assertEquals(now - 2, budget.reminder(id)!!.doneMonth)
    }

    @Test fun hidingAmountsIsNotSomethingToUndo() = io {
        val r = act("toggleHidden")
        assertTrue(r.data().getBoolean("hidden"))
        assertTrue(r.part("money").getBoolean("hidden"))
        assertEquals("", r.getJSONObject("state").getString("canUndo"))
        assertEquals("Nothing to undo.", refused("undo"))
        assertFalse(act("toggleHidden").data().getBoolean("hidden"))
    }

    @Test fun timers() = io {
        fun JSONObject.timer() = part("timers").list("list").single()
        val id = act("startTimer", 240, "Tea").data().getLong("id")
        assertEquals("Tea", Repo.timers().single().name)
        assertEquals("Timer paused", act("toggleTimer", id).getString("label"))
        // Nothing on the page offers to undo a pause, so none is kept.
        assertEquals("Tea started", JSONObject(JellyCore.state()).getString("canUndo"))
        assertFalse(act("toggleTimer", id).timer().getBoolean("paused"))
        assertTrue(act("toggleTimer", id).timer().getBoolean("paused"))
        assertEquals("Timer running", act("toggleTimer", id).getString("label"))
        val end = Repo.timers().single().end
        assertEquals(end + 180_000, act("addMinute", id, 3).timer().getLong("end"))
        assertEquals(end, act("undo").timer().getLong("end"))
        assertEquals(240_000, act("addMinute", id, null).let { act("undo") }.timer().getInt("total"))
        act("toggleTimer", id)
        act("addMinute", id)
        act("restartTimer", id)
        assertEquals(300_000, Repo.timers().single().left)
        val left = act("undo").timer().getLong("left")
        assertTrue(left in 299_000L..<300_000L)
        act("cancelTimer", id)
        assertEquals(0, Repo.timers().size)
        assertEquals(left, act("undo").timer().getLong("left"))
        act("cancelTimer", id)
        for (n in listOf("toggleTimer", "addMinute", "restartTimer", "cancelTimer")) assertEquals("That timer is over.", refused(n, id))
        refused("startTimer", 0)
        refused("startTimer", 400_000)
        refused("startTimer", "x")
        thereAndBack("saveTimer", 90, "a,b:c;")
        act("saveTimer", 90, "a,b:c;")
        assertEquals(listOf(Preset(90, "a,b:c;")), Repo.timerPresets)
        refused("saveTimer", 90, "a,b:c;")
        act("startTimer", 60, null)
        act("undo")
        assertEquals(0, Repo.timers().size)
    }

    @Test fun nonsenseFromThePageDoesNoHarm() = io {
        refused("dropTables")
        assertFalse(JSONObject(JellyCore.act("spend", "{not json")).getBoolean("ok"))
        assertFalse(JSONObject(JellyCore.act("skip", "")).getBoolean("ok"))
        assertFalse(JSONObject(JellyCore.act("tick", "[{\"a\":1}]")).getBoolean("ok"))
        assertEquals(0, budget.entries().size)
    }

    @Test fun onlyTheLastThirtyCanBeUndone() = io {
        repeat(33) { act("spend", JSONObject().put("amount", it + 1)) }
        repeat(30) { act("undo") }
        refused("undo")
        assertEquals(listOf(1, 2, 3), budget.entries().map { it.amount })
    }

    private fun armed() = shadowOf(alarmManager).scheduledAlarms.map { it.triggerAtMs }

    @Test fun alarmsAreArmedBeforeTheAnswer() = io {
        val g = group()
        Repo.followedUp()
        val gate = CompletableDeferred<Unit>()
        // Holds back everything deferred, as if the process ended right after the answer.
        withContext(Repo.AnswerFirst) { Repo.followUp("gate") { gate.await() } }
        try {
            act("addAlarm", JSONObject().put("min", soon.hour * 60 + soon.minute).put("g", g))
            assertTrue(Schedule.epochSecond(soon) * 1000 in armed())
        } finally {
            gate.complete(Unit)
        }
    }

    @Test fun movingAnAfterMidnightAlarm() = io {
        val g = group()
        val id = Repo.dao.insertAlarm(AlarmEntity(groupId = g, hour = 0, minute = 30, label = "Bed", nextDay = true))
        thereAndBack("moveAlarm", id, 23 * 60 + 30)
        act("moveAlarm", id, 23 * 60 + 30)
        assertFalse(Repo.dao.alarm(id)!!.nextDay)
        // Back over midnight the other way it stays off: only the native editor turns it on.
        act("moveAlarm", id, 30)
        assertFalse(Repo.dao.alarm(id)!!.nextDay)
    }

    @Test fun anUndoInSightStillTakesBackWhatItNames() = io {
        val id = act("startTimer", 240, "Tea").data().getLong("id")
        act("spend", JSONObject().put("amount", 5))
        val entry = budget.entries().single().id
        act("deleteEntry", entry)
        act("toggleTimer", id)
        assertEquals("Entry deleted", act("undo").getString("label"))
        assertEquals(1, budget.entries().size)
        assertTrue(Repo.timers().single().paused)
    }

    @Test fun somethingStuckDoesNotKeepAlarmsFromBeingArmed() = io {
        val usual = Repo.followPatience
        Repo.followPatience = 200
        try {
            withContext(Repo.AnswerFirst) { Repo.followUp("stuck") { awaitCancellation() } }
            act("addAlarm", JSONObject().put("min", soon.hour * 60 + soon.minute).put("g", group()))
            Repo.followedUp()
            assertTrue(Schedule.epochSecond(soon) * 1000 in armed())
        } finally {
            Repo.followPatience = usual
        }
    }

    @Test fun thePageHearsOfOtherChangesButNotOfItsOwn() = io {
        var news = 0
        val job = CoroutineScope(Dispatchers.Default).launch { JellyCore.news.collect { news++; JellyCore.state() } }
        delay(400)
        news = 0
        act("spend", JSONObject().put("amount", 5))
        Repo.followedUp()
        delay(400)
        assertEquals(0, news)
        BudgetRepo.save(EntryEntity(day = today, account = 0, type = TX_PAY, amount = 7))
        delay(400)
        assertEquals(1, news)
        Repo.budgetHidden = true
        delay(400)
        assertEquals(2, news)
        job.cancel()
    }
}
