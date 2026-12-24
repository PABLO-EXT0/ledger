package com.daygroups.app.ui.jelly

import android.content.Context
import android.text.format.DateFormat
import android.util.Log
import androidx.room.InvalidationTracker
import com.daygroups.app.Repo
import com.daygroups.app.RoutineRepo
import com.daygroups.app.util.Fmt
import com.daygroups.app.util.Perms
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/**
 * What the web screens talk to: snapshots, actions and the way back from them. It keeps the rows it read last, so an
 * answer needs only what an action changed. One thing happens at a time; nothing here may be waited for on the main thread.
 */
object JellyCore {
    private const val UNDOS = 30
    private const val FAILED = "That did not work. Try again."
    private val TABLES = mapOf(
        "alarm_groups" to Section.ALARMS, "alarms" to Section.ALARMS, "day_alarms" to Section.ALARMS,
        "products" to Section.ROUTINE, "routine_logs" to Section.ROUTINE, "routine_days" to Section.ROUTINE,
        "budget_entries" to Section.MONEY, "budget_categories" to Section.MONEY, "money_reminders" to Section.MONEY,
        "budget_accounts" to Section.MONEY
    )
    private val EVERYTHING = Section.entries.toSet()

    private class Undoable(val label: String, val parts: Set<Section>, val undo: suspend () -> Unit)

    private val lock = Mutex()
    private val undos = ArrayDeque<Undoable>()
    private val actions = JellyActions { DateFormat.is24HourFormat(Repo.context) }
    private val pokes = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    private var alarms: AlarmPart? = null
    private var routine: RoutinePart? = null
    private var money: MoneyPart? = null
    /** The routine day whose past has been settled. */
    private var settled: LocalDate? = null
    /** The last snapshot the page has, without its time. */
    private var sent = ""
    private var moneyKey: Any? = null
    private var moneyJson: JSONObject? = null

    /** Where the bars, the cutout and the keyboard are. */
    @Volatile var insets = Insets()
        set(v) { if (field != v) { field = v; pokes.tryEmit(Unit) } }

    @Volatile private var problems: List<Problem> = emptyList()

    /** Asks the system what is allowed; that can only change while another app is in front. */
    fun checkPermissions(ctx: Context) {
        problems = buildList {
            if (!Perms.notifications(ctx)) add(Problem("notifications", "Allow notifications so alarms can ring", "permission/notifications"))
            if (!Perms.exact(ctx)) add(Problem("exact", "Allow exact alarms so they ring on time", "permission/exact"))
            if (!Perms.fullScreen(ctx)) add(Problem("fullscreen", "Let alarms show over the lock screen", "permission/fullscreen"))
            if (!Perms.battery(ctx)) add(Problem("battery", "Let Ledger run in the background so alarms are not cut off", "permission/battery"))
        }
        pokes.tryEmit(Unit)
    }

    // ---- reading ------------------------------------------------------------------------------

    private suspend fun load(parts: Set<Section>) {
        val today = RoutineRepo.today()
        if (settled != today) {
            RoutineRepo.settle()
            settled = today
            routine = null
        }
        if (alarms == null || Section.ALARMS in parts) alarms = Repo.dao.let { AlarmPart(it.groups(), it.alarms(), it.dayAlarms()) }
        if (routine == null || Section.ROUTINE in parts) routine = Repo.database.routine().let {
            RoutinePart(it.products(), it.logsOn(today.toEpochDay()), it.days())
        }
        if (money == null || Section.MONEY in parts) money = Repo.database.budget().let {
            MoneyPart(it.entries(), it.categories(), it.reminders(), it.accounts())
        }
    }

    private fun data(): JellyData {
        val now = System.currentTimeMillis()
        return JellyData(
            at = now, alarms = alarms!!, routine = routine!!, money = money!!, is24 = DateFormat.is24HourFormat(Repo.context),
            currency = Fmt.currency, hidden = Repo.budgetHidden, canUndo = undos.lastOrNull()?.label.orEmpty(), insets = insets,
            fontScale = Repo.context.resources.configuration.fontScale, exclusiveDays = Repo.exclusiveDays,
            override = Repo.scheduleOverride(), snoozes = Repo.snoozedAlarms(), slotTimes = (0..2).map(Repo::reminderTime),
            timers = Repo.timers(), presets = Repo.timerPresets, problems = problems
        )
    }

    private fun body(d: JellyData): String {
        // Money goes through the whole log, and most of what happens leaves it as it was.
        val key = listOf(System.identityHashCode(d.money), System.identityHashCode(d.routine), d.today, d.routineDay, d.hidden)
        val money = moneyJson?.takeIf { key == moneyKey } ?: JellySnapshot.money(d).also { moneyJson = it; moneyKey = key }
        return JellySnapshot.build(d, money).toString()
    }

    /** [body] as the page gets it; remembered, so that it is not told the same again. */
    private fun deliver(d: JellyData): String {
        sent = body(d)
        return "{\"at\":${d.at},${sent.substring(1)}"
    }

    suspend fun state(): String = lock.withLock {
        load(emptySet())
        deliver(data())
    }

    /** Reads [parts] again. True if the page shows something else than what is there now. */
    private suspend fun refresh(parts: Set<Section>): Boolean = lock.withLock {
        load(parts)
        body(data()) != sent
    }

    /** Reads everything ahead of the page asking for it. */
    suspend fun warm() { refresh(emptySet()) }

    // ---- acting -------------------------------------------------------------------------------

    /** Does [name] with [args], a JSON array, and answers with what came of it and the snapshot after it. */
    suspend fun act(name: String, args: String): String = withContext(Repo.AnswerFirst) {
        lock.withLock {
            val (answer, d) = try {
                load(emptySet())
                val list = try { JSONArray(args.ifBlank { "[]" }) } catch (e: JSONException) { throw Refused(FAILED) }
                val o = if (name == "undo") takeBack() else actions.run(name, list)
                if (o.undo != null) {
                    undos.addLast(Undoable(o.label, o.parts, o.undo))
                    if (undos.size > UNDOS) undos.removeFirst()
                }
                load(o.parts)
                val d = data()
                JSONObject().put("ok", true).put("label", o.label).put("data", o.data(d)) to d
            } catch (e: Refused) {
                load(EVERYTHING) // the page may have asked because it shows something old
                JSONObject().put("ok", false).put("error", e.message).apply { if (e.open != null) put("open", e.open) } to data()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("Ledger", "action $name", e)
                load(EVERYTHING)
                JSONObject().put("ok", false).put("error", FAILED) to data()
            }
            "${answer.toString().dropLast(1)},\"state\":${deliver(d)}}"
        }
    }

    private suspend fun takeBack(): Outcome {
        val last = undos.removeLastOrNull() ?: throw Refused("Nothing to undo.")
        last.undo()
        return Outcome(last.label, last.parts, null) { JSONObject().put("label", last.label) }
    }

    // ---- telling the page ---------------------------------------------------------------------

    private val tables: Flow<Set<Section>> = callbackFlow {
        val tracker = Repo.database.invalidationTracker
        val observer = object : InvalidationTracker.Observer(TABLES.keys.toTypedArray()) {
            override fun onInvalidated(tables: Set<String>) { trySend(tables.mapNotNull { TABLES[it] }.toSet()) }
        }
        tracker.addObserver(observer)
        awaitClose { tracker.removeObserver(observer) }
    }.flowOn(Dispatchers.IO)

    /** Looks every second, because a long wait stands still while the phone sleeps and misses a changed clock. */
    private val minutes: Flow<Any> = flow {
        while (true) {
            val now = LocalDateTime.now()
            emit(Triple(now.truncatedTo(ChronoUnit.MINUTES), ZoneId.systemDefault(), DateFormat.is24HourFormat(Repo.context)))
            delay(1000L - now.nano / 1_000_000L)
        }
    }.distinctUntilChanged().drop(1)

    /** Emits whenever the page should ask for the state again, for whatever reason except its own actions. */
    val news: Flow<Unit> = channelFlow {
        val unread = MutableStateFlow(EVERYTHING)
        val bell = Channel<Unit>(Channel.CONFLATED)
        bell.send(Unit)
        launch {
            merge(tables, Repo.settingChanges.map { emptySet() }, minutes.map { emptySet() }, pokes.map { emptySet() }).collect { parts ->
                unread.update { it + parts }
                bell.send(Unit)
            }
        }
        for (ring in bell) {
            delay(30) // one change often touches several tables
            if (refresh(unread.getAndUpdate { emptySet() })) send(Unit)
        }
    }.flowOn(Dispatchers.Default)

    /** Forgets what it read, for tests that start over. */
    internal suspend fun reset() = lock.withLock {
        alarms = null; routine = null; money = null; settled = null; sent = ""; undos.clear(); insets = Insets(); problems = emptyList()
    }
}
