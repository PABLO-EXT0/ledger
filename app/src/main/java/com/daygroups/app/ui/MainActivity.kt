package com.daygroups.app.ui

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarData
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import androidx.room.Update
import androidx.room.withTransaction
import com.daygroups.app.DayGroupsApp
import com.daygroups.app.Repo
import com.daygroups.app.alarm.AutoBackup
import com.daygroups.app.alarm.BudgetAlerts
import com.daygroups.app.alarm.Reminders
import com.daygroups.app.alarm.RingActivity
import com.daygroups.app.alarm.RingState
import com.daygroups.app.alarm.TimerNotifications
import com.daygroups.app.data.AlarmEntity
import com.daygroups.app.data.DayAlarmEntity
import com.daygroups.app.domain.DayAlarms
import java.time.ZoneId
import com.daygroups.app.data.GroupEntity
import com.daygroups.app.domain.Budget
import com.daygroups.app.domain.Schedule
import com.daygroups.app.domain.Upcoming
import com.daygroups.app.ui.theme.Area
import com.daygroups.app.ui.theme.CardTheme
import com.daygroups.app.ui.theme.DgColors
import com.daygroups.app.ui.theme.Ink
import com.daygroups.app.util.Fmt
import com.daygroups.app.util.Updater
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** One home-screen row: precomputed so cards never query or filter during composition. */
@Immutable
data class GroupUi(
    val group: GroupEntity,
    val count: Int,
    /** sortKey (minutes, +1440 after midnight) of the earliest / latest alarm, or -1 when empty. */
    val firstKey: Int,
    val lastKey: Int,
    /** Days this group is silenced on by an exclusive day, and a readable reason ("Mon silenced by B"). */
    val silencedMask: Int,
    val silencedBy: String?,
    val isTodayOverride: Boolean = false,
    val overriddenTodayBy: String? = null,
    /** Non-blank alarm labels, used by Home search. */
    val labels: List<String> = emptyList()
) {
    val fullySilenced get() = group.daysMask != 0 && (silencedMask and group.daysMask) == group.daysMask
}

@Immutable
data class HomeUi(val groups: List<GroupUi>, val activeCount: Int)

private fun buildHome(
    groups: List<GroupEntity>,
    alarms: List<AlarmEntity>,
    exclusiveDays: Int,
    todayOverride: Pair<LocalDate, Long>?,
    today: LocalDate
): HomeUi {
    val byGroup = alarms.groupBy { it.groupId }
    val sup = Schedule.suppressedDays(groups, exclusiveDays)
    val winners = Schedule.winnersOf(groups, exclusiveDays)
    val activeOverride = todayOverride?.takeIf { (d, id) -> d == today && groups.any { it.id == id && it.enabled } }
    val overrideGroup = activeOverride?.let { (_, id) -> groups.find { it.id == id } }
    val todayBit = Schedule.bit(today.dayOfWeek)
    val ui = groups.map { g ->
        val list = byGroup[g.id].orEmpty()
        var mask = sup[g.id] ?: 0
        val isOv = overrideGroup?.id == g.id
        val ovBy = if (overrideGroup != null && !isOv && g.enabled && (g.daysMask and todayBit) != 0) {
            overrideGroup.name
        } else null
        if (overrideGroup != null) {
            mask = if (isOv) mask and todayBit.inv()
            else if (g.enabled && (g.daysMask and todayBit) != 0) mask or todayBit
            else mask
        }
        val why = winners[g.id]?.entries
            ?.filter { (bit, _) -> overrideGroup == null || bit != todayBit }
            ?.groupBy({ it.value.name }, { it.key })?.entries?.joinToString("; ") { (by, bits) ->
                Fmt.DAY_NAMES.filterIndexed { i, _ -> (bits.fold(0) { x, y -> x or y } and (1 shl i)) != 0 }
                    .joinToString(", ") + " silenced by " + by
            }?.ifEmpty { null }
        GroupUi(
            group = g,
            count = list.size,
            firstKey = list.minOfOrNull { it.sortKey } ?: -1,
            lastKey = list.maxOfOrNull { it.sortKey } ?: -1,
            silencedMask = mask,
            silencedBy = why,
            isTodayOverride = isOv,
            overriddenTodayBy = ovBy,
            labels = list.map { it.label }.filter { it.isNotBlank() }
        )
    }
    return HomeUi(ui, ui.count { it.group.enabled && !it.fullySilenced })
}

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val whileSubscribed = SharingStarted.WhileSubscribed(5_000)

    /** null until the first database emission (so screens can tell "loading" from "empty"). */
    val groups: StateFlow<List<GroupEntity>?> =
        Repo.dao.observeGroups().stateIn(viewModelScope, whileSubscribed, null)

    val alarms: StateFlow<List<AlarmEntity>> =
        Repo.dao.observeAlarms().stateIn(viewModelScope, whileSubscribed, emptyList())

    private val _exclusiveDays = MutableStateFlow(Repo.exclusiveDays)
    val exclusiveDays = _exclusiveDays.asStateFlow()

    private val _todayOverride = MutableStateFlow(Repo.todayOverride())
    val todayOverride: StateFlow<Pair<LocalDate, Long>?> = _todayOverride.asStateFlow()

    /**
     * Emits at every minute boundary; only used inside flows whose result is de-duplicated. It looks every second because
     * delay() stands still while the phone sleeps, and one long wait would leave a passed alarm on screen after waking.
     */
    private val minute: Flow<LocalDateTime> = flow {
        var shown: LocalDateTime? = null
        while (true) {
            val n = LocalDateTime.now()
            val thisMinute = n.truncatedTo(ChronoUnit.MINUTES)
            if (thisMinute != shown) {
                shown = thisMinute
                emit(n)
            }
            delay(1000L - n.nano / 1_000_000L)
        }
    }

    private val todayFlow = minute.map { it.toLocalDate() }.distinctUntilChanged()

    /** Everything the home list needs, computed off the main thread and only re-emitted when it changes. */
    val home: StateFlow<HomeUi?> = combine(groups, alarms, exclusiveDays, todayOverride, todayFlow) { g, a, ex, ov, today ->
        g?.let { buildHome(it, a, ex, ov, today) }
    }.distinctUntilChanged().flowOn(Dispatchers.Default).stateIn(viewModelScope, whileSubscribed, null)

    val dayAlarms: StateFlow<List<DayAlarmEntity>> =
        Repo.dao.observeDayAlarms().stateIn(viewModelScope, whileSubscribed, emptyList())

    val upcoming: StateFlow<Upcoming?> =
        combine(groups, alarms, exclusiveDays, todayOverride, minute) { g, a, ex, ov, n ->
            n to Schedule.upcoming(g.orEmpty(), a, n, ex, overrideFor(ov, n.toLocalDate()))
        }.combine(dayAlarms) { (n, next), d -> DayAlarms.next(next, d, n, ZoneId.systemDefault()) }
            .distinctUntilChanged().flowOn(Dispatchers.Default).stateIn(viewModelScope, whileSubscribed, null)

    /** Collected only while the "Today" sheet is open. */
    val today: StateFlow<List<Upcoming>> =
        combine(groups, alarms, exclusiveDays, todayOverride, minute) { g, a, ex, ov, n ->
            n to Schedule.remainingToday(g.orEmpty(), a, n, ex, overrideFor(ov, n.toLocalDate()))
        }.combine(dayAlarms) { (n, list), d -> DayAlarms.today(list, d, n, ZoneId.systemDefault()) }
            .distinctUntilChanged().flowOn(Dispatchers.Default).stateIn(viewModelScope, whileSubscribed, emptyList())

    /** Skipped rings still to come. */
    val skipped: StateFlow<List<Upcoming>> =
        combine(groups, alarms, exclusiveDays, todayOverride, minute) { g, a, ex, ov, n ->
            Schedule.skipped(g.orEmpty(), a, n, ex, overrideFor(ov, n.toLocalDate()))
        }.distinctUntilChanged().flowOn(Dispatchers.Default).stateIn(viewModelScope, whileSubscribed, emptyList())

    /** What the scheduler goes by: today's override, or else yesterday's, for its after-midnight alarms. */
    private fun overrideFor(shown: Pair<LocalDate, Long>?, today: LocalDate) =
        shown?.takeIf { it.first == today } ?: Repo.scheduleOverride(today)?.takeIf { it.first != today }

    private val _byDay = MutableStateFlow(Repo.groupByDay)
    val groupByDay = _byDay.asStateFlow()
    fun setGroupByDay(v: Boolean) { Repo.groupByDay = v; _byDay.value = v }

    fun setExclusiveDays(mask: Int) {
        _exclusiveDays.value = mask and Schedule.ALL_DAYS
        viewModelScope.launch { Repo.setExclusiveDays(mask) }
    }

    fun setTodayOverride(groupId: Long?) {
        val today = LocalDate.now()
        _todayOverride.value = groupId?.let { today to it }
        viewModelScope.launch { Repo.setTodayOverride(groupId, today) }
    }

    fun reorderGroup(id: Long, up: Boolean) { viewModelScope.launch { Repo.reorderGroup(id, up) } }
    fun shiftGroupToday(id: Long, delta: Int) { viewModelScope.launch { Repo.shiftGroupToday(id, delta) } }
    fun shiftGroupPermanent(id: Long, delta: Int) { viewModelScope.launch { Repo.shiftGroupPermanent(id, delta) } }

    fun setGroupEnabled(id: Long, on: Boolean) { viewModelScope.launch { Repo.setGroupEnabled(id, on) } }
    fun deleteGroup(g: GroupEntity) { viewModelScope.launch { Repo.deleteGroup(g) } }
    fun duplicateGroup(id: Long) { viewModelScope.launch { Repo.duplicateGroup(id) } }
    fun saveGroup(g: GroupEntity, done: () -> Unit) { viewModelScope.launch { Repo.saveGroup(g); done() } }

    fun setSkipNext(a: AlarmEntity, skip: Boolean) { viewModelScope.launch { Repo.setSkipNext(a, skip) } }
    fun skipGroupToday(id: Long) { viewModelScope.launch { Repo.skipGroupToday(id) } }
    fun swapToday(id: Long, todayBit: Int) {
        _exclusiveDays.value = _exclusiveDays.value or todayBit
        viewModelScope.launch { Repo.swapToday(id, todayBit) }
    }

    fun setAlarmEnabled(id: Long, on: Boolean) { viewModelScope.launch { Repo.setAlarmEnabled(id, on) } }
    fun deleteAlarm(a: AlarmEntity) { viewModelScope.launch { Repo.deleteAlarm(a) } }
    fun saveAlarm(a: AlarmEntity, done: () -> Unit) { viewModelScope.launch { Repo.saveAlarm(a); done() } }

    suspend fun loadGroup(id: Long): GroupEntity? = Repo.dao.group(id)
    suspend fun loadAlarm(id: Long): AlarmEntity? = Repo.dao.alarm(id)

    val trashedGroups: StateFlow<List<GroupEntity>> =
        Repo.dao.observeTrashedGroups().stateIn(viewModelScope, whileSubscribed, emptyList())

    val trashedAlarms: StateFlow<List<AlarmEntity>> =
        Repo.dao.observeTrashedAlarms().stateIn(viewModelScope, whileSubscribed, emptyList())

    val trashedDayAlarms: StateFlow<List<DayAlarmEntity>> =
        Repo.dao.observeTrashedDayAlarms().stateIn(viewModelScope, whileSubscribed, emptyList())

    fun saveDayAlarm(id: Long, hour: Int, minute: Int, label: String, done: (DayAlarmEntity) -> Unit) {
        viewModelScope.launch { done(Repo.saveDayAlarm(id, hour, minute, label)) }
    }
    fun putBackDayAlarm(a: DayAlarmEntity) { viewModelScope.launch { Repo.putBackDayAlarm(a) } }
    fun deleteDayAlarm(id: Long) { viewModelScope.launch { Repo.deleteDayAlarm(id) } }
    fun restoreDayAlarm(id: Long) { viewModelScope.launch { Repo.restoreDayAlarm(id) } }
    fun deleteDayAlarmForever(id: Long) { viewModelScope.launch { Repo.deleteDayAlarmForever(id) } }

    fun restoreGroup(id: Long, before: GroupEntity? = null) { viewModelScope.launch { Repo.restoreGroup(id, before) } }
    fun restoreAlarm(id: Long) { viewModelScope.launch { Repo.restoreAlarm(id) } }
    fun deleteForever(g: GroupEntity?, a: AlarmEntity?) { viewModelScope.launch { Repo.deleteForever(g, a) } }
    fun emptyTrash() { viewModelScope.launch { Repo.emptyTrash() } }

    private fun io(msg: (Throwable) -> String, block: suspend () -> String, done: (String) -> Unit) {
        viewModelScope.launch { done(runCatching { withContext(Dispatchers.IO) { block() } }.getOrElse(msg)) }
    }

    fun exportTo(uri: Uri, done: (String) -> Unit) = io({ "Export failed: ${it.message}" }, {
        val json = Repo.exportJson()
        getApplication<Application>().contentResolver.openOutputStream(uri, "wt")!!.use { it.write(json.toByteArray()) }
        "Backup saved"
    }, done)

    fun chooseBackupFolder(uri: Uri, done: (String) -> Unit) = io({ "Could not use that folder: ${it.message}" }, {
        AutoBackup.choose(getApplication(), uri)
        Reminders.rescheduleAll(getApplication()) // arms the daily time
        when {
            Repo.backupError.isNotEmpty() -> "Backup failed: ${Repo.backupError}"
            AutoBackup.lastSuccess() == null -> "Folder saved. There is nothing to back up yet"
            else -> "Backup saved"
        }
    }, done)

    fun turnOffBackup(done: () -> Unit) {
        viewModelScope.launch {
            AutoBackup.turnOff(getApplication())
            Reminders.rescheduleAll(getApplication())
            done()
        }
    }

    fun checkImportConflict(uri: Uri, onResult: (hasConflict: Boolean) -> Unit) {
        viewModelScope.launch {
            val hasConflict = runCatching {
                withContext(Dispatchers.IO) {
                    if (!Repo.hasBudgetEntries()) return@withContext false
                    val text = getApplication<Application>().contentResolver.openInputStream(uri)?.use { String(it.readBytes()) }
                        ?: return@withContext false
                    val root = org.json.JSONObject(text)
                    (root.optJSONObject("budget")?.optJSONArray("entries")?.length() ?: 0) > 0
                }
            }.getOrDefault(false)
            onResult(hasConflict)
        }
    }

    fun exportCsvTo(uri: Uri, done: (String) -> Unit) = io({ "Export failed: ${it.message}" }, {
        val dao = Repo.database.budget()
        val entries = dao.entries()
        val csv = com.daygroups.app.domain.Csv.export(entries, dao.accounts())
        // A byte order mark helps Excel read non-English notes.
        getApplication<Application>().contentResolver.openOutputStream(uri, "wt")!!.use { it.write(("\uFEFF" + csv).toByteArray()) }
        "Saved ${entries.size} transactions (CSV)"
    }, done)

    private suspend fun csvPlan(text: String): com.daygroups.app.domain.Csv.Plan {
        val dao = Repo.database.budget()
        return com.daygroups.app.domain.Csv.plan(
            text, dao.accounts(), dao.entries(), dao.categories().map { it.name }.filter { it.isNotEmpty() }, LocalDate.now()
        )
    }

    /** Reads and checks the file; writes nothing. */
    fun previewCsv(uri: Uri, done: (String?, com.daygroups.app.domain.Csv.Plan?, String) -> Unit) {
        viewModelScope.launch {
            val r = runCatching {
                withContext(Dispatchers.IO) {
                    val bytes = getApplication<Application>().contentResolver.openInputStream(uri)!!.use { input ->
                        val out = java.io.ByteArrayOutputStream()
                        val buf = ByteArray(64 * 1024)
                        while (true) {
                            val n = input.read(buf)
                            if (n < 0) break
                            out.write(buf, 0, n)
                            require(out.size() <= 20_000_000) { "The file is too large" }
                        }
                        out.toByteArray()
                    }
                    val text = com.daygroups.app.domain.Csv.decode(bytes)
                    text to csvPlan(text)
                }
            }
            r.onSuccess { done(it.first, it.second, "") }.onFailure { done(null, null, "Could not read that file: ${it.message}") }
        }
    }

    /** Checks again against the data as it is now, then adds everything in one transaction or nothing at all. Never deletes. */
    fun applyCsv(text: String, done: (String) -> Unit) {
        viewModelScope.launch {
            val msg = runCatching {
                withContext(Dispatchers.IO) {
                    val db = Repo.database
                    val n = db.withTransaction {
                        val plan = csvPlan(text)
                        check(plan.canApply) { "The data changed since the preview. Nothing was imported" }
                        val dao = db.budget()
                        plan.newCategories.forEach { dao.addCategory(com.daygroups.app.data.CategoryEntity(it)) }
                        plan.toAdd.forEach { dao.insert(it) }
                        plan.toAdd.size
                    }
                    com.daygroups.app.alarm.BudgetAlerts.post(Repo.context)
                    com.daygroups.app.widget.TodayWidget.update(Repo.context)
                    "Imported $n transaction${if (n == 1) "" else "s"}"
                }
            }.getOrElse { "Import failed: ${it.message}. Nothing was changed" }
            done(msg)
        }
    }

    fun importFrom(uri: Uri, replaceBudget: Boolean = false, done: (String) -> Unit) = io({ "Import failed: ${it.message}" }, {
        val text = getApplication<Application>().contentResolver.openInputStream(uri)!!.use { String(it.readBytes()) }
        val (g, p, b) = Repo.importJson(text, replaceBudget)
        _byDay.value = Repo.groupByDay // the backup may carry settings
        _exclusiveDays.value = Repo.exclusiveDays
        "Imported $g group${if (g == 1) "" else "s"}, $p product${if (p == 1) "" else "s"}" + when {
            b > 0 -> ", $b budget entr${if (b == 1) "y" else "ies"}"
            b < 0 -> ". Budget left out: this phone already has entries"
            else -> ""
        }
    }, done)
}

/** Sent by the launcher shortcuts in res/xml/shortcuts.xml. */
private const val ACTION_ADD_EXPENSE = "com.daygroups.app.ADD_EXPENSE"
private const val ACTION_OPEN_ROUTINE = "com.daygroups.app.OPEN_ROUTINE"
private const val ACTION_NEW_TIMER = "com.daygroups.app.NEW_TIMER"

class MainActivity : ComponentActivity() {
    /** Where a notification or the app icon's shortcut asked to go. */
    private var request by mutableStateOf<String?>(null)

    private fun requested(intent: Intent): String? = when {
        // Reopening from recents replays the old intent.
        intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0 -> null
        intent.action == ACTION_ADD_EXPENSE -> "expense"
        intent.action == ACTION_OPEN_ROUTINE -> "routine"
        intent.action == ACTION_NEW_TIMER -> "new_timer"
        intent.getBooleanExtra(BudgetAlerts.EXTRA_OPEN_BUDGET, false) -> "budget"
        intent.getBooleanExtra(Reminders.EXTRA_OPEN_ROUTINE, false) -> "routine"
        intent.getBooleanExtra(TimerNotifications.EXTRA_OPEN_TIMER, false) -> "timer"
        intent.getBooleanExtra(AutoBackup.EXTRA_OPEN_SETTINGS, false) -> "settings"
        intent.getBooleanExtra(com.daygroups.app.widget.TodayWidget.EXTRA_OPEN_ALARMS, false) -> "alarms"
        else -> null
    }

    /** Catches up a missed daily backup when the app is opened while its process is still alive. */
    override fun onStart() {
        super.onStart()
        lifecycleScope.launch { AutoBackup.run(applicationContext) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        requested(intent)?.let { request = it }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        DayGroupsApp.start(this)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        if (savedInstanceState == null) request = requested(intent)
        setContent { AppRoot(request) { request = null } }
    }
}

private const val SLIDE_MS = 360
private val Slide = CubicBezierEasing(0.2f, 0.9f, 0.25f, 1f)

@Composable
private fun AppRoot(request: String?, onHandled: () -> Unit) {
    val nav = rememberNavController()
    val vm: MainViewModel = viewModel()
    val routine: RoutineViewModel = viewModel()
    val budget: BudgetViewModel = viewModel()
    val scope = rememberCoroutineScope()
    val undo = remember { Undo(scope) }
    // Outlives the start screen, so that the dots pick up where they were on the way back.
    val wall = rememberDotWall()
    var open by rememberSaveable { mutableStateOf<Area?>(null) }
    var openNewTimer by remember { mutableStateOf(false) }
    val onStack = nav.currentBackStackEntryAsState().value?.destination?.route.let { it == null || it == "home" }

    CompositionLocalProvider(LocalUndo provides undo) {
        CardTheme((open ?: Area.ALARMS).colors) {
            Box(Modifier.fillMaxSize().background(Ink).windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout))) {
                NavHost(
                    navController = nav, startDestination = "home", modifier = Modifier.fillMaxSize(),
                    enterTransition = { slideInVertically(tween(SLIDE_MS, easing = Slide)) { it } },
                    // Stays in place under the page that slides over it.
                    exitTransition = { fadeOut(tween(1, delayMillis = SLIDE_MS)) },
                    popEnterTransition = { EnterTransition.None },
                    popExitTransition = { slideOutVertically(tween(260)) { it } }
                ) {
                    composable("home") {
                        StackScreen(open, { open = it }, nav, vm, routine, budget, wall, openNewTimer) { openNewTimer = false }
                    }
                    /** A page over the start, in the colour of the area it belongs to; with no area, of the one it was opened from. */
                    fun page(route: String, area: Area?, vararg ids: String, content: @Composable (Bundle) -> Unit) =
                        composable(route, ids.map { navArgument(it) { type = NavType.LongType } }) {
                            CardTheme((area ?: open ?: Area.ALARMS).colors) {
                                Box(Modifier.fillMaxSize().background(DgColors.Background)) { content(it.arguments ?: Bundle.EMPTY) }
                            }
                        }
                    page("product/{id}", Area.ROUTINE, "id") { ProductScreen(routine, nav, it.getLong("id")) }
                    page("shopping", Area.ROUTINE) { ShoppingScreen(routine, nav) }
                    page("history", Area.ROUTINE) { HistoryScreen(routine, nav) }
                    page("prices", Area.ROUTINE) { PricesScreen(routine, nav) }
                    page("entry/{id}", Area.MONEY, "id") { EntryScreen(budget, nav, it.getLong("id")) }
                    page("income", Area.MONEY) { EntryScreen(budget, nav, 0L, income = true) }
                    page("categories", Area.MONEY) { CategoriesScreen(budget, nav) }
                    page("reminders", Area.MONEY) { RemindersScreen(budget, nav) }
                    page("accounts", Area.MONEY) { AccountsScreen(budget, nav) }
                    page("group/{id}", Area.ALARMS, "id") { GroupDetailScreen(vm, nav, it.getLong("id")) }
                    page("groupEdit/{id}", Area.ALARMS, "id") { GroupEditScreen(vm, nav, it.getLong("id")) }
                    page("alarmEdit/{gid}/{id}", Area.ALARMS, "gid", "id") {
                        AlarmEditScreen(vm, nav, it.getLong("gid"), it.getLong("id"))
                    }
                    page("settings", null) { SettingsScreen(vm, routine, nav) }
                    page("trash", null) { TrashScreen(vm, nav) }
                    page("help", null) { HelpScreen(nav) }
                }
                SnackbarHost(
                    undo.state,
                    Modifier.align(Alignment.BottomCenter).imePadding().padding(bottom = if (onStack && open != null) DOCK_HEIGHT else 8.dp)
                ) { UndoBar(it) }
            }
            UpdatePrompt()
            RingRedirect()
        }
    }
    // After the NavHost, which is what installs the graph.
    LaunchedEffect(request) {
        if (request != null) {
            nav.popBackStack("home", inclusive = false)
            when (request) {
                "alarms" -> open = Area.ALARMS
                "routine" -> open = Area.ROUTINE
                "budget", "expense" -> open = Area.MONEY
                "timer", "new_timer" -> open = Area.TIMER
            }
            when (request) {
                "expense" -> nav.navigate("entry/0")
                "new_timer" -> openNewTimer = true
                "settings" -> nav.navigate("settings")
            }
            onHandled()
        }
    }
}

@Composable
private fun UndoBar(data: SnackbarData) {
    Row(
        Modifier.padding(horizontal = 12.dp, vertical = 8.dp).fillMaxWidth().clip(MaterialTheme.shapes.medium)
            .background(MaterialTheme.colorScheme.inverseSurface)
            .padding(start = 18.dp, end = 6.dp, top = 6.dp, bottom = 6.dp).heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            data.visuals.message, Modifier.weight(1f), color = MaterialTheme.colorScheme.inverseOnSurface,
            style = MaterialTheme.typography.bodyMedium, maxLines = 3, overflow = TextOverflow.Ellipsis
        )
        data.visuals.actionLabel?.let {
            TextButton(onClick = { data.performAction() }) {
                Text(it, color = MaterialTheme.colorScheme.inverseOnSurface, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
private fun UpdatePrompt() {
    val ctx = LocalContext.current.applicationContext
    val update by Updater.ready.collectAsState()
    var laterVersion by remember { mutableStateOf<Long?>(null) }
    LaunchedEffect(Unit) { Updater.autoCheck(ctx) }
    update?.takeIf { it.versionCode != laterVersion }?.let { f ->
        LedgerConfirm(
            title = "Update ready",
            body = "Version ${f.versionName} (build ${f.versionCode}) is downloaded and checked. Android will ask you to confirm the install. Your alarms and data are kept.",
            action = "Install", dismissText = "Later",
            onDismiss = { laterVersion = f.versionCode },
            onConfirm = { Updater.install(ctx) }
        )
    }
}

/**
 * While something rings, opening the app always leads to the screen that stops it, even after its own window was left
 * and its notification swiped away. It is the alarm's own activity: a dialog as tall as the screen gets pushed down by
 * the status bar on some phones, with the button running off the bottom.
 */
@Composable
private fun RingRedirect() {
    val ctx = LocalContext.current
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(owner) {
        owner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            RingState.current.map { it != null }.distinctUntilChanged().collect { if (it) ctx.startActivity(RingActivity.fromApp(ctx)) }
        }
    }
}
