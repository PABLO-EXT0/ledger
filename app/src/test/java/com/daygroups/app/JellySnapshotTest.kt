package com.daygroups.app

import com.daygroups.app.data.AccountEntity
import com.daygroups.app.data.AlarmEntity
import com.daygroups.app.data.CategoryEntity
import com.daygroups.app.data.DayAlarmEntity
import com.daygroups.app.data.DayRecordEntity
import com.daygroups.app.data.EntryEntity
import com.daygroups.app.data.GroupEntity
import com.daygroups.app.data.LOG_DONE
import com.daygroups.app.data.LOG_SKIP
import com.daygroups.app.data.LogEntity
import com.daygroups.app.data.MoneyReminderEntity
import com.daygroups.app.data.ProductEntity
import com.daygroups.app.data.TX_CORRECT
import com.daygroups.app.data.TX_PAY
import com.daygroups.app.data.TX_SALARY
import com.daygroups.app.domain.Budget
import com.daygroups.app.domain.DayAlarms
import com.daygroups.app.domain.Due
import com.daygroups.app.domain.Preset
import com.daygroups.app.domain.Schedule
import com.daygroups.app.domain.Timer
import com.daygroups.app.ui.jelly.AlarmPart
import com.daygroups.app.ui.jelly.JellyData
import com.daygroups.app.ui.jelly.JellyHost
import com.daygroups.app.ui.jelly.JellySnapshot
import com.daygroups.app.ui.jelly.MoneyPart
import com.daygroups.app.ui.jelly.RoutinePart
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The snapshot for the web screens, from made-up rows at made-up moments. 2026-12-23 is a Wednesday. */
class JellySnapshotTest {
    private val day = LocalDate.of(2026, 12, 23)
    private fun ms(t: LocalDateTime) = JellySnapshot.millis(t, ZoneId.systemDefault())
    private fun at(h: Int, m: Int = 0, d: LocalDate = day) = d.atTime(h, m)
    private fun JSONArray.all() = (0 until length()).map { getJSONObject(it) }
    private fun JSONObject.list(key: String) = getJSONArray(key).all()
    private fun JSONObject.keys2(key: String) = list(key).map { it.getString("key") }

    private val accounts = listOf(AccountEntity(0, "Main"), AccountEntity(1, "Bank", sortOrder = 1), AccountEntity(2, "Old", sortOrder = 2, archived = true))
    private val work = GroupEntity(id = 1, name = "Work", daysMask = Schedule.ALL_DAYS)
    private val wake = AlarmEntity(id = 1, groupId = 1, hour = 7, minute = 20, label = "Wake up", snoozeMinutes = 5)
    private val lights = AlarmEntity(id = 2, groupId = 1, hour = 0, minute = 30, nextDay = true)

    private fun data(
        now: LocalDateTime, alarms: AlarmPart = AlarmPart(emptyList(), emptyList(), emptyList()),
        routine: RoutinePart = RoutinePart(emptyList(), emptyList(), emptyList()),
        money: MoneyPart = MoneyPart(emptyList(), emptyList(), emptyList(), accounts), is24: Boolean = false, hidden: Boolean = false,
        exclusive: Int = 0, override: Pair<LocalDate, Long>? = null, snoozes: List<Pair<Long, Long>> = emptyList(),
        timers: List<Timer> = emptyList(), presets: List<Preset> = emptyList()
    ) = JellyData(
        ms(now), alarms, routine, money, is24 = is24, hidden = hidden, exclusiveDays = exclusive, override = override, snoozes = snoozes,
        timers = timers, presets = presets
    )

    @Test fun nothingAtAllIsStillAWholeSnapshot() {
        val s = JellySnapshot.build(data(at(12), money = MoneyPart(emptyList(), emptyList(), emptyList(), emptyList())))
        assertTrue(s.getJSONObject("alarms").isNull("next"))
        assertEquals(0, s.getJSONObject("alarms").getJSONArray("groups").length())
        assertEquals(28, s.getJSONObject("routine").getJSONArray("history").length())
        assertTrue(s.getJSONObject("routine").isNull("next"))
        assertEquals(0, s.getJSONObject("money").getLong("total"))
        assertEquals(21, s.getJSONObject("money").getJSONArray("days").length())
        assertTrue(s.getJSONObject("timers").isNull("main"))
    }

    @Test fun ringsCarryTheirMomentAndPastOnesStayListed() {
        val a = JellySnapshot.alarms(data(at(8), AlarmPart(listOf(work), listOf(wake, lights), emptyList())))
        // 0:30 of the night before, and 7:20, both over.
        assertEquals(listOf("2:${ms(at(0, 30))}", "1:${ms(at(7, 20))}"), a.keys2("today"))
        assertEquals("2:${ms(at(0, 30, day.plusDays(1)))}", a.getJSONObject("next").getString("key"))
        assertEquals("Tomorrow", a.getJSONObject("next").getString("day"))
        val ring = a.list("today")[1]
        assertEquals("7:20", ring.getJSONObject("time").getString("h"))
        assertEquals("AM", ring.getJSONObject("time").getString("ap"))
        assertEquals(5, ring.getInt("snooze"))
        assertFalse(ring.has("until"))
        val g = a.list("groups").single()
        assertEquals("Every day", g.getString("daysText"))
        assertEquals("Wake up", g.getJSONObject("first").getString("title"))
        assertEquals(1470, g.getJSONObject("last").getInt("min"))
    }

    @Test fun aSkippedRingIsMarkedAndTheNextOneIsTheOneAfter() {
        val skipped = wake.copy(skipTrigger = Schedule.epochSecond(at(7, 20)))
        val a = JellySnapshot.alarms(data(at(7), AlarmPart(listOf(work), listOf(skipped), emptyList())))
        assertTrue(a.list("today").single().getBoolean("skipped"))
        assertEquals(listOf("1:${ms(at(7, 20))}"), a.keys2("skipped"))
        assertEquals(0, a.getJSONArray("later").length())
        assertEquals(ms(at(7, 20, day.plusDays(1))), a.getJSONObject("next").getLong("ms"))
    }

    @Test fun anAlarmThatRingsRightNowIsNotTheNextOne() {
        val a = JellySnapshot.alarms(data(at(7, 20), AlarmPart(listOf(work), listOf(wake), emptyList())))
        assertEquals(ms(at(7, 20, day.plusDays(1))), a.getJSONObject("next").getLong("ms"))
    }

    @Test fun oneDayAndSnoozedRingsHaveTheirOwnKeys() {
        val set = ms(at(6))
        val once = DayAlarmEntity(id = 3, hour = 16, minute = 15, label = "Dentist", day = day.toEpochDay(), setAt = set)
        val snoozed = DayAlarmEntity(id = 4, hour = 7, minute = 0, day = day.toEpochDay(), setAt = set, firedDay = day.toEpochDay(), snoozeAt = ms(at(8, 10)))
        val done = DayAlarmEntity(id = 5, hour = 7, minute = 30, day = day.toEpochDay(), setAt = set, firedDay = day.toEpochDay(), done = true, missed = true)
        val d = data(at(8), AlarmPart(listOf(work), listOf(wake), listOf(once, snoozed, done)), snoozes = listOf(1L to ms(at(8, 5)), DayAlarms.pseudoId(4) to ms(at(8, 10))))
        val a = JellySnapshot.alarms(d)
        assertEquals("z1:${ms(at(8, 5))}", a.getJSONObject("next").getString("key"))
        assertTrue(a.getJSONObject("next").getBoolean("snoozed"))
        assertEquals(listOf("z${DayAlarms.pseudoId(4)}:${ms(at(8, 10))}", "d${DayAlarms.pseudoId(3)}:${ms(at(16, 15))}"), a.keys2("oneDay"))
        assertTrue(a.list("today").single { it.getLong("id") == DayAlarms.pseudoId(5) }.getBoolean("missed"))
        assertEquals(5, a.getJSONArray("today").length())
    }

    @Test fun theOnlyGroupTodaySilencesTheOthersAndAShiftShows() {
        val gym = GroupEntity(id = 2, name = "Gym", daysMask = Schedule.ALL_DAYS, shiftMinutes = 15, shiftEpochDay = day.toEpochDay())
        val pack = AlarmEntity(id = 9, groupId = 2, hour = 17, minute = 30)
        val part = AlarmPart(listOf(work, gym), listOf(wake, pack), emptyList())
        val a = JellySnapshot.alarms(data(at(6), part, override = day to 2L))
        assertEquals(2, a.getInt("only"))
        assertEquals(listOf("9:${ms(at(17, 45))}"), a.keys2("today"))
        assertTrue(a.list("groups")[0].getBoolean("quiet"))
        assertTrue(a.list("groups")[1].getBoolean("only"))
        assertEquals(15, a.list("groups")[1].getInt("shift"))
        // Yesterday's choice governs only what is left of yesterday.
        assertTrue(JellySnapshot.alarms(data(at(6), part, override = day.minusDays(1) to 2L)).isNull("only"))
        // An exclusive day silences too: the group switched on last wins.
        val ex = JellySnapshot.alarms(data(at(6), AlarmPart(listOf(work.copy(activatedAt = 5), gym), listOf(wake, pack), emptyList()), exclusive = 127))
        assertEquals(listOf("1:${ms(at(7, 20))}"), ex.keys2("today"))
        assertTrue(ex.list("groups")[1].getBoolean("quiet"))
    }

    @Test fun twentyFourHoursAndMidnight() {
        assertEquals("00:05", JellySnapshot.time(5, true).getString("h"))
        assertEquals("", JellySnapshot.time(5, true).getString("ap"))
        assertEquals("12:05 AM", JellySnapshot.timeText(5, false))
        assertEquals("12:00 PM", JellySnapshot.timeText(720, false))
        assertEquals("23:59", JellySnapshot.timeText(1439, true))
    }

    @Test fun theRoutineDayEndsAtFour() {
        val wash = ProductEntity(id = 1, name = "Face wash", nightDays = Schedule.ALL_DAYS, usesPerPack = 10.0, usesLeft = 5.0, price = 100, settledDay = day.toEpochDay())
        val balm = ProductEntity(id = 2, name = "", nightDays = Schedule.ALL_DAYS, optional = true, settledDay = day.toEpochDay())
        val part = RoutinePart(listOf(wash, balm), listOf(LogEntity(1, day.toEpochDay(), 2, LOG_DONE)), listOf(DayRecordEntity(day.toEpochDay() - 1, 1, 1), DayRecordEntity(day.toEpochDay() - 2, 1, 0)))
        val late = JellySnapshot.routine(data(at(3, 59, day.plusDays(1)), routine = part))
        assertEquals(1, late.getInt("done"))
        assertEquals(2, late.getInt("streak"))
        assertEquals(listOf("done", "todo"), late.list("steps").map { it.getString("state") })
        assertEquals(4, late.list("steps")[0].getInt("left")) // today's use is off already
        assertTrue(late.list("steps")[1].isNull("left"))
        assertEquals("full", late.list("history").last().getString("mark"))
        assertEquals("missed", late.list("history")[25].getString("mark"))
        assertEquals("none", late.list("history")[0].getString("mark"))
        assertEquals(100, late.getInt("buyCost"))
        val morning = JellySnapshot.routine(data(at(4, 0, day.plusDays(1)), routine = part))
        assertEquals(0, morning.getInt("done"))
        assertEquals("1:n", morning.getJSONObject("next").getString("key"))
        val skipped = JellySnapshot.routine(data(at(22), routine = part.copy(logs = listOf(LogEntity(1, day.toEpochDay(), 2, LOG_SKIP)))))
        assertEquals("skip", skipped.list("steps")[0].getString("state"))
        assertEquals(0, skipped.getInt("due"))
    }

    @Test fun moneyAddsUpAsOnTheMoneyPage() {
        fun e(id: Long, ago: Long, amount: Int, category: String = "Food", type: Int = TX_PAY, account: Int = 0) =
            EntryEntity(id, day.toEpochDay() - ago, account, type, amount, category = category)
        val now = Due.index(YearMonth.from(day))
        val m = MoneyPart(
            listOf(e(1, 40, 9000, "", TX_SALARY), e(2, 25, 500), e(3, 1, 900), e(4, 0, 50), e(5, 0, 60, "Gone"), e(6, 0, -10, "", TX_CORRECT, 1), e(7, 35, 70)),
            listOf(CategoryEntity("", 2000), CategoryEntity("Food", 900), CategoryEntity("Rent")),
            listOf(
                MoneyReminderEntity(1, "Internet", 420, 0, TX_PAY, "Rent", 23, now - 1), MoneyReminderEntity(2, "Rent", 1450, 0, TX_PAY, "Rent", 29, now - 1),
                MoneyReminderEntity(3, "Phone", 100, 0, TX_PAY, "Rent", 10, now - 2), MoneyReminderEntity(4, "Paid", 100, 0, TX_PAY, "Rent", 5, now)
            ), accounts
        )
        val s = JellySnapshot.money(data(at(12), money = m))
        assertEquals(9000 - 500 - 900 - 50 - 60 - 10 - 70, s.getInt("total"))
        assertEquals(1010, s.getInt("spent")) // 25 days ago was last month
        assertEquals(110, s.getInt("today"))
        assertEquals(420 + 1450 + 200, s.getInt("coming"))
        assertEquals((2000 - 1010) / 9, s.getInt("perDay"))
        assertEquals(listOf("Main", "Bank"), s.list("accounts").map { it.getString("name") }) // the archived one is empty
        val food = s.list("categories")[0]
        assertEquals(950, food.getInt("spent"))
        assertTrue(food.getBoolean("over"))
        assertEquals(listOf("Gone"), s.list("other").map { it.getString("name") })
        assertEquals(listOf("due today", "due 10 Nov, 1 more after this"), s.list("due").map { it.getString("text") })
        assertEquals("in 6 days", s.list("bills").single().getString("text"))
        assertEquals(listOf("Today", "Yesterday"), s.list("log").take(2).map { it.getString("day") })
        assertEquals(3, s.getJSONArray("log").length()) // 35 days ago is left out
        val fixed = s.list("log")[0].list("items").first()
        assertEquals("\u221210", fixed.getString("text"))
        assertEquals(10, fixed.getInt("amount"))
        val hidden = JellySnapshot.money(data(at(12), money = m, hidden = true))
        assertTrue(hidden.list("log").flatMap { it.list("items") }.all { "••••" in it.getString("text") })
    }

    @Test fun oddNamesComeThroughAsTheyAre() {
        val name = "<img src=x onerror=alert(1)> \"قهوة\" \\ " + "x".repeat(500)
        val g = work.copy(name = name)
        val d = data(at(6), AlarmPart(listOf(g), listOf(wake.copy(label = "")), emptyList()), timers = listOf(Timer(1_000_000_001, ms(at(7)), 3_600_000, name = name)))
        val back = JSONObject(JellySnapshot.build(d).toString())
        assertEquals(name, back.getJSONObject("alarms").list("groups")[0].getString("name"))
        assertEquals("", back.getJSONObject("alarms").getJSONObject("next").getString("title"))
        assertEquals(name, back.getJSONObject("timers").getJSONObject("main").getString("name"))
    }

    @Test fun timersCarryTheirEndOrWhatIsLeft() {
        val run = Timer(1, ms(at(12, 5)), 600_000)
        val paused = Timer(2, 0, 1_500_000, 90_000, "Focus")
        val t = JellySnapshot.timers(data(at(12), timers = listOf(paused, run, Timer(3, ms(at(11)))), presets = listOf(Preset(90), Preset(5400, "Bread"))))
        assertEquals(listOf(1L, 2L), t.list("list").map { it.getLong("id") })
        assertEquals(ms(at(12, 5)), t.getJSONObject("main").getLong("end"))
        assertEquals(0, t.list("list")[1].getLong("end"))
        assertEquals(90_000, t.list("list")[1].getLong("left"))
        assertEquals(listOf("1:30", "1:30:00"), t.list("saved").map { it.getString("text") })
    }

    @Test fun nothingChangesJustBecauseTimePasses() {
        val part = AlarmPart(listOf(work), listOf(wake, lights), emptyList())
        val timers = listOf(Timer(1, ms(at(12)), 600_000))
        assertEquals(
            JellySnapshot.build(data(at(8, 1), part, timers = timers)).toString(),
            JellySnapshot.build(data(at(8, 2), part, timers = timers)).toString()
        )
    }

    @Test fun pagesCanOnlyOpenWhatThereIs() {
        assertEquals("entry/12", JellyHost.route("entry/12"))
        assertEquals("full/money", JellyHost.route("full/money"))
        assertEquals("full/alarms", JellyHost.route("alarmEdit/0/500000001"))
        for (bad in listOf("", "home", "entry/x", "entry/1/2", "https://example.com", "full/all", "entry/99999999999999999999")) assertNull(JellyHost.route(bad))
    }

    @Test fun aNewEntryStartsAtTheAccountLastPaidFrom() {
        assertEquals(1, Budget.defaultAccount(listOf(EntryEntity(1, 1, 1, TX_PAY, 5)), accounts))
        assertEquals(0, Budget.defaultAccount(listOf(EntryEntity(1, 1, 2, TX_PAY, 5)), accounts)) // archived since
    }
}
