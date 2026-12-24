package com.daygroups.app

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import androidx.navigation.compose.rememberNavController
import com.daygroups.app.alarm.RingInfo
import com.daygroups.app.data.*
import com.daygroups.app.domain.Due
import com.daygroups.app.ui.*
import com.daygroups.app.ui.theme.Area
import com.daygroups.app.ui.theme.CardTheme
import com.daygroups.app.ui.theme.DgColors
import com.daygroups.app.ui.theme.Look
import com.daygroups.app.ui.theme.Part
import java.io.File
import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowChoreographer

/**
 * Pictures of the native pages, to look at. Only runs when LOOK names a folder for them; LOOK_ONLY picks pages by name, LOOK_PARTS parts of the day, and
 * LOOK_SIZE is a size such as w390dp-h844dp; LOOK_THEME=CLASSIC pictures the Classic look.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LookTest {
    private val today = LocalDate.now()
    private val looper get() = shadowOf(Looper.getMainLooper())

    private fun <T> io(block: suspend () -> T): T {
        val job = CoroutineScope(Dispatchers.IO).async { block() }
        while (!job.isCompleted) { looper.idle(); Thread.sleep(1) }
        return runBlocking { job.await() }
    }

    private fun idle(ms: Long) = repeat((ms / 16).toInt()) { looper.idleFor(16, TimeUnit.MILLISECONDS); if (it % 4 == 0) Thread.sleep(2) }

    private suspend fun fill() {
        Repo.init(RuntimeEnvironment.getApplication())
        BudgetRepo.seedIfNeeded()
        val day = today.toEpochDay()
        val d = Repo.dao
        val now = System.currentTimeMillis()
        val g = d.insertGroup(GroupEntity(name = "Weekday mornings", description = "Up, shower, out of the house", daysMask = 31, activatedAt = 2))
        d.insertAlarm(AlarmEntity(groupId = g, hour = 6, minute = 30, label = "Wake up"))
        d.insertAlarm(AlarmEntity(groupId = g, hour = 7, minute = 20, label = "Leave the house for the early train to work"))
        d.insertAlarm(AlarmEntity(groupId = g, hour = 22, minute = 45, label = "Screens off", enabled = false))
        val w = d.insertGroup(GroupEntity(name = "Weekend", daysMask = 96, enabled = false))
        d.insertAlarm(AlarmEntity(groupId = w, hour = 9, minute = 0, label = "Breakfast"))
        val old = d.insertGroup(GroupEntity(name = "Old night shift", daysMask = 127, deletedAt = now))
        d.insertAlarm(AlarmEntity(groupId = old, hour = 23, minute = 0, label = "Shift", deletedAt = now))
        val b = Repo.database.budget()
        b.categories().take(3).forEachIndexed { i, c -> b.setLimit(c.name, listOf(3000, 800, 1500)[i]) }
        val cats = b.categories().map { it.name }
        listOf(120 to 0, 950 to 1, 640 to 2, 80 to 0, 1450 to 0).forEachIndexed { i, (sum, c) ->
            b.insert(EntryEntity(day = day - i, account = i % 3, type = TX_PAY, amount = sum, category = cats.getOrElse(c) { "" }, note = if (i % 2 == 0) "Groceries" else ""))
        }
        b.insert(EntryEntity(day = day - 6, account = 0, type = TX_SALARY, amount = 14000))
        b.insert(MoneyReminderEntity(0, "Internet", 420, 0, TX_PAY, "", 1, Due.index(YearMonth.from(today)) - 1))
        b.insert(MoneyReminderEntity(0, "Salary", 14000, 0, TX_SALARY, "", 27, Due.index(YearMonth.from(today)), true))
        val r = Repo.database.routine()
        val p = r.insertProduct(ProductEntity(name = "Moisturiser", category = "Face", price = 220, instructions = "Two pumps, on damp skin", morningDays = 127, nightDays = 127, usesPerPack = 60.0, usesLeft = 8.0, settledDay = day))
        r.insertProduct(ProductEntity(name = "Sunscreen", category = "Face", price = 310, morningDays = 127, usesPerPack = 40.0, usesLeft = 30.0, settledDay = day))
        r.insertProduct(ProductEntity(name = "Teeth", morningDays = 127, nightDays = 127, timerSeconds = 120, settledDay = day))
        val v = r.insertProduct(ProductEntity(name = "Vitamin D", category = "Health", morningDays = 127, optional = true, settledDay = day))
        r.putLog(LogEntity(p, day, SLOT_MORNING, LOG_DONE))
        r.putLog(LogEntity(v, day, SLOT_MORNING, LOG_SKIP))
        r.insertPurchase(PurchaseEntity(0, p, "Moisturiser", 1, 220, day - 40))
        r.insertPurchase(PurchaseEntity(0, p, "Moisturiser", 2, 205, day - 90))
        r.putDays((1L..20L).map { DayRecordEntity(day - it, 6, if (it == 9L) 0 else if (it % 6 == 0L) 3 else 6) })
        Repo.startTimer(1500, "Laundry")
        Repo.startTimer(300, "Tea")
    }

    @Test fun pictures() {
        val out = System.getenv("LOOK")
        assumeTrue(out != null)
        // Otherwise a picture that never stops moving never lets go of the main thread.
        ShadowChoreographer.setFrameDelay(Duration.ofMillis(16))
        ShadowChoreographer.setPaused(true)
        val dir = File(out!!).apply { mkdirs() }
        val only = System.getenv("LOOK_ONLY")?.split(',')
        val size = System.getenv("LOOK_SIZE") ?: "w390dp-h1500dp"
        val theme = Look.of(System.getenv("LOOK_THEME"))
        Look.set(RuntimeEnvironment.getApplication(), theme)
        io { fill() }
        val group = io { Repo.dao.groups().first() }
        val alarm = io { Repo.dao.alarms().first { it.groupId == group.id } }
        val entry = io { Repo.database.budget().entries().first() }
        val product = io { Repo.database.routine().products().first() }

        fun shoot(name: String, area: Area, tall: Boolean = true, held: Long = 0, content: @Composable (NavController) -> Unit) {
            if (only != null && only.none { name.startsWith(it) }) return
            RuntimeEnvironment.setQualifiers("+" + (if (tall) size else System.getenv("LOOK_SIZE") ?: "w390dp-h844dp") + "-xhdpi")
            for (part in System.getenv("LOOK_PARTS")?.split(',')?.map { Part.valueOf(it) } ?: listOf(Part.MORNING, Part.NIGHT)) {
                val at = LocalTime.of(when (part) { Part.MORNING -> 8; Part.DAY -> 13; Part.EVENING -> 18; Part.NIGHT -> 23 }, 0)
                Part.refresh(at)
                val c = Robolectric.buildActivity(ComponentActivity::class.java).setup()
                val a = c.get()
                a.setContent {
                    val scope = rememberCoroutineScope()
                    val nav = rememberNavController()
                    CompositionLocalProvider(LocalUndo provides remember { Undo(scope) }) {
                        CardTheme(area.colors) { Box(Modifier.fillMaxSize().background(DgColors.Background)) { content(nav) } }
                    }
                }
                idle(300)
                Part.refresh(at)
                idle(700)
                Part.refresh(at)
                // The dots of the ringing screen take their size from being drawn, which nothing does here by itself.
                a.window.decorView.let { v -> v.draw(Canvas(Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888))) }
                idle(600)
                val root = a.window.decorView
                if (held > 0) {
                    val t = SystemClock.uptimeMillis()
                    root.dispatchTouchEvent(MotionEvent.obtain(t, t, MotionEvent.ACTION_DOWN, root.width / 2f, root.height * (if (Look.classic) 0.94f else 0.3f), 0))
                    idle(held)
                }
                val pic = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(pic)
                windows().forEach { v ->
                    val xy = IntArray(2)
                    v.getLocationOnScreen(xy)
                    if (v !== root) canvas.drawARGB(90, 0, 0, 0)
                    canvas.save()
                    canvas.translate(xy[0].toFloat(), xy[1].toFloat())
                    v.draw(canvas)
                    canvas.restore()
                }
                File(dir, "$name-${part.name.lowercase()}${if (Look.classic) "-classic" else ""}.png").outputStream().use { pic.compress(Bitmap.CompressFormat.PNG, 100, it) }
                c.pause().stop().destroy()
                idle(50)
            }
        }

        shoot("alarms", Area.ALARMS) { AlarmsPage(viewModel(), it) }
        shoot("routine", Area.ROUTINE) { RoutinePage(viewModel(), it) }
        shoot("money", Area.MONEY) { MoneyPage(viewModel(), viewModel(), it) }
        shoot("timer", Area.TIMER) { TimerPage(rememberTimers(), it, false) {} }
        shoot("stack", Area.ALARMS, tall = false) { StackScreen(null, {}, it, viewModel(), viewModel(), viewModel(), false) {} }
        // The four areas as the Classic look shows them: on the wall of dots, with the bar under them.
        for (it in Area.entries) shoot("open-${it.name.lowercase()}", it, tall = false) { nav ->
            StackScreen(it, {}, nav, viewModel(), viewModel(), viewModel(), false) {}
        }
        shoot("settings", Area.ALARMS) { SettingsScreen(viewModel(), viewModel(), it) }
        shoot("help", Area.ALARMS) { HelpScreen(it) }
        shoot("trash", Area.ALARMS) { TrashScreen(viewModel(), it) }
        shoot("entry", Area.MONEY, tall = false) { EntryScreen(viewModel(), it, entry.id) }
        shoot("newentry", Area.MONEY, tall = false) { EntryScreen(viewModel(), it, 0) }
        shoot("income", Area.MONEY, tall = false) { EntryScreen(viewModel(), it, 0, income = true) }
        shoot("accounts", Area.MONEY) { AccountsScreen(viewModel(), it) }
        shoot("categories", Area.MONEY) { CategoriesScreen(viewModel(), it) }
        shoot("reminders", Area.MONEY) { RemindersScreen(viewModel(), it) }
        shoot("product", Area.ROUTINE) { ProductScreen(viewModel(), it, product.id) }
        shoot("shopping", Area.ROUTINE) { ShoppingScreen(viewModel(), it) }
        shoot("history", Area.ROUTINE) { HistoryScreen(viewModel(), it) }
        shoot("prices", Area.ROUTINE) { PricesScreen(viewModel(), it) }
        shoot("group", Area.ALARMS) { GroupDetailScreen(viewModel(), it, group.id) }
        shoot("editgroup", Area.ALARMS) { GroupEditScreen(viewModel(), it, group.id) }
        shoot("editalarm", Area.ALARMS, tall = false) { AlarmEditScreen(viewModel(), it, group.id, alarm.id) }
        shoot("ring", Area.ALARMS, tall = false) { RingScreen(RingInfo(1, "Leave the house", "Weekday mornings", "7:20 AM", null, false, 10)) }
        shoot("held", Area.ALARMS, tall = false, held = 900) { RingScreen(RingInfo(1, "Leave the house", "Weekday mornings", "07:20", null, false, 10)) }
        shoot("bell", Area.TIMER, tall = false) { RingScreen(RingInfo(Repo.TIMER_BASE + 1, "Laundry", "Time is up", "12:48", null, false, 1)) }
        shoot("sheettime", Area.ALARMS, tall = false) { TimeSheet("New alarm", 440, {}) {} }
        shoot("sheetshift", Area.ALARMS, tall = false) { ShiftGroupSheet(group, {}, {}, {}) {} }
        shoot("confirm", Area.MONEY, tall = false) { LedgerConfirm("Delete account?", "Its entries stay in the log and the balance goes with it.", "Delete", destructive = true, onDismiss = {}) {} }
        shoot("date", Area.MONEY, tall = false) { DateDialog(today.toEpochDay(), {}) {} }
    }

    /** The gummies of the widgets, as nine-patches: LOOK_PIECES is the res folder they go to. */
    @Test fun widgetPieces() {
        val res = System.getenv("LOOK_PIECES")
        assumeTrue(res != null)
        for (part in listOf(Part.MORNING, Part.NIGHT)) for (area in listOf(Area.ALARMS, Area.ROUTINE, Area.MONEY)) {
            val p = area.at(part)
            val gel = if (area == Area.ALARMS) p.mild else p.strong
            val piece = GelLight.piece(200f, 48f, 24f, 14f, gel, false, 2f)
            // The outer part of the shadow is given up for room.
            val cut = (piece.pad - 10).coerceAtLeast(0)
            val w = piece.bitmap.width - 2 * cut
            val h = piece.bitmap.height - 2 * cut
            val out = Bitmap.createBitmap(w + 2, h + 2, Bitmap.Config.ARGB_8888)
            for (y in 0 until h) for (x in 0 until w) {
                val c = piece.bitmap.getPixel(x + cut, y + cut)
                val left = (minOf(x, y, w - 1 - x, h - 1 - y) / 9f).coerceAtMost(1f)
                out.setPixel(x + 1, y + 1, (((c ushr 24) * left).toInt() shl 24) or (c and 0xFFFFFF))
            }
            val black = android.graphics.Color.BLACK
            for (i in -1..1) { out.setPixel(w / 2 + 1 + i, 0, black); out.setPixel(0, h / 2 + 1 + i, black) }
            for (x in 20 until w - 20) out.setPixel(x + 1, h + 1, black)
            for (y in 10 until h - 10) out.setPixel(w + 1, y + 1, black)
            val dir = File(res!!, if (part == Part.NIGHT) "drawable-night-xhdpi" else "drawable-xhdpi").apply { mkdirs() }
            File(dir, "widget_card_${area.name.lowercase()}.9.png").outputStream().use { out.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    @Test fun widgets() {
        val dir = System.getenv("LOOK")
        assumeTrue(dir != null)
        for (night in listOf("notnight", "night")) for ((name, layout, tall) in listOf(Triple("today", R.layout.widget_today, 190), Triple("groups", R.layout.widget_day_groups, 160),
            Triple("today-classic", R.layout.widget_today_classic, 190), Triple("groups-classic", R.layout.widget_day_groups_classic, 160)
        )) {
            RuntimeEnvironment.setQualifiers("+w390dp-h844dp-$night-xhdpi")
            val c = android.view.ContextThemeWrapper(RuntimeEnvironment.getApplication(), android.R.style.Theme_DeviceDefault)
            val v = android.view.LayoutInflater.from(c).inflate(layout, null)
            fun set(id: Int, s: String) { v.findViewById<android.widget.TextView>(id)?.text = s }
            set(R.id.today_alarm_time, "7:20 AM"); set(R.id.today_alarm_label, "Leave the house"); set(R.id.today_routine_progress, "2 of 5"); set(R.id.widget_active, "Weekday mornings")
            v.measure(View.MeasureSpec.makeMeasureSpec(600, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(tall * 2, View.MeasureSpec.EXACTLY))
            v.layout(0, 0, 600, tall * 2)
            val pic = Bitmap.createBitmap(600, tall * 2, Bitmap.Config.ARGB_8888)
            v.draw(Canvas(pic))
            File(dir!!, "widget-$name-$night.png").outputStream().use { pic.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    @Suppress("UNCHECKED_CAST")
    private fun windows(): List<View> {
        val c = Class.forName("android.view.WindowManagerGlobal")
        val g = c.getMethod("getInstance").invoke(null)
        val names = c.getMethod("getViewRootNames").invoke(g) as Array<String>
        return names.map { c.getMethod("getRootView", String::class.java).invoke(g, it) as View }.filter { it.isShown }
    }
}
