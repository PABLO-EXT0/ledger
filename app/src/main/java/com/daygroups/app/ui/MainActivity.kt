package com.daygroups.app.ui

import com.daygroups.app.alarm.AutoBackup
import androidx.lifecycle.lifecycleScope
import android.app.Application
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.daygroups.app.alarm.Reminders
import com.daygroups.app.alarm.TimerNotifications
import com.daygroups.app.alarm.BudgetAlerts
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Text
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.daygroups.app.Repo
import androidx.room.withTransaction
import com.daygroups.app.data.AlarmEntity
import com.daygroups.app.data.GroupEntity
import com.daygroups.app.domain.Schedule
import com.daygroups.app.domain.Upcoming
import com.daygroups.app.ui.theme.DayGroupsTheme
import com.daygroups.app.util.Fmt
import androidx.compose.runtime.Immutable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalDateTime
import com.daygroups.app.ui.theme.DgColors
import com.daygroups.app.R
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.graphics.Color
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.foundation.layout.RowScope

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

    /** Emits at every minute boundary; only used inside flows whose result is de-duplicated. */
    private val minute: Flow<LocalDateTime> = flow {
        while (true) {
            val n = LocalDateTime.now()
            emit(n)
            delay(60_000L - (n.second * 1000L + n.nano / 1_000_000L))
        }
    }

    private val todayFlow = minute.map { it.toLocalDate() }.distinctUntilChanged()

    /** Everything the home list needs, computed off the main thread and only re-emitted when it changes. */
    val home: StateFlow<HomeUi?> = combine(groups, alarms, exclusiveDays, todayOverride, todayFlow) { g, a, ex, ov, today ->
        g?.let { buildHome(it, a, ex, ov, today) }
    }.distinctUntilChanged().flowOn(Dispatchers.Default).stateIn(viewModelScope, whileSubscribed, null)

    val upcoming: StateFlow<Upcoming?> =
        combine(groups, alarms, exclusiveDays, todayOverride, minute) { g, a, ex, ov, n ->
            Schedule.upcoming(g.orEmpty(), a, n, ex, ov?.takeIf { it.first == n.toLocalDate() })
        }.distinctUntilChanged().flowOn(Dispatchers.Default).stateIn(viewModelScope, whileSubscribed, null)

    /** Collected only while the "Today" sheet is open. */
    val today: StateFlow<List<Upcoming>> =
        combine(groups, alarms, exclusiveDays, todayOverride, minute) { g, a, ex, ov, n ->
            Schedule.remainingToday(g.orEmpty(), a, n, ex, ov?.takeIf { it.first == n.toLocalDate() })
        }.distinctUntilChanged().flowOn(Dispatchers.Default).stateIn(viewModelScope, whileSubscribed, emptyList())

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

    fun restoreGroup(id: Long) { viewModelScope.launch { Repo.restoreGroup(id) } }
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
        if (Repo.backupError.isEmpty()) "Backup saved" else "Backup failed: ${Repo.backupError}"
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
                    val text = String(bytes, Charsets.UTF_8)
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
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        if (savedInstanceState == null) request = requested(intent)
        setContent { DayGroupsTheme { AppRoot(request) { request = null } } }
    }
}

@Composable
private fun AppRoot(request: String?, onHandled: () -> Unit) {
    val nav = rememberNavController()
    val vm: MainViewModel = viewModel()
    val routine: RoutineViewModel = viewModel()
    val budget: BudgetViewModel = viewModel()
    val scope = rememberCoroutineScope()
    val undo = remember { Undo(scope) }
    val appCtx = androidx.compose.ui.platform.LocalContext.current.applicationContext
    val update by com.daygroups.app.util.Updater.ready.collectAsState()
    var laterVersion by remember { mutableStateOf<Long?>(null) }
    LaunchedEffect(Unit) { com.daygroups.app.util.Updater.autoCheck(appCtx) }
    update?.takeIf { it.versionCode != laterVersion }?.let { f ->
        LedgerConfirm(
            title = "Update ready",
            body = "Version ${f.versionName} (build ${f.versionCode}) is downloaded and checked. Android will ask you to confirm the install. Your alarms and data are kept.",
            action = "Install", dismissText = "Later",
            onDismiss = { laterVersion = f.versionCode },
            onConfirm = { com.daygroups.app.util.Updater.install(appCtx) }
        )
    }
    var openNewTimer by remember { mutableStateOf(false) }
    val route = nav.currentBackStackEntryAsState().value?.destination?.route
    val tabs = route == "home" || route == "routine" || route == "budget" || route == "timer"
    CompositionLocalProvider(LocalUndo provides undo) {
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
    // Bar owns the bottom inset while visible, so the screens above must not pad for it again.
    Box(Modifier.weight(1f).then(if (tabs) Modifier.consumeWindowInsets(WindowInsets.navigationBars) else Modifier)) {
    NavHost(
        navController = nav,
        startDestination = "home",
        enterTransition = { fadeIn(tween(140)) + slideInHorizontally(tween(180)) { it / 14 } },
        exitTransition = { fadeOut(tween(90)) },
        popEnterTransition = { fadeIn(tween(140)) },
        popExitTransition = { fadeOut(tween(100)) + slideOutHorizontally(tween(160)) { it / 14 } }
    ) {
        composable("home") { HomeScreen(vm, nav) }
        composable("routine") { RoutineScreen(routine, nav) }
        composable("product/{id}", listOf(navArgument("id") { type = NavType.LongType })) {
            ProductScreen(routine, nav, it.arguments!!.getLong("id"))
        }
        composable("budget") { BudgetScreen(budget, routine, nav) }
        composable("entry/{id}", listOf(navArgument("id") { type = NavType.LongType })) {
            EntryScreen(budget, nav, it.arguments!!.getLong("id"))
        }
        composable("categories") { CategoriesScreen(budget, nav) }
        composable("reminders") { RemindersScreen(budget, nav) }
        composable("accounts") { AccountsScreen(budget, nav) }
        composable("shopping") { ShoppingScreen(routine, nav) }
        composable("history") { HistoryScreen(routine, nav) }
        composable("prices") { PricesScreen(routine, nav) }
        composable("timer") { TimerScreen(nav = nav, openNew = openNewTimer, onOpenNewHandled = { openNewTimer = false }) }
        composable("group/{id}", listOf(navArgument("id") { type = NavType.LongType })) {
            GroupDetailScreen(vm, nav, it.arguments!!.getLong("id"))
        }
        composable("groupEdit/{id}", listOf(navArgument("id") { type = NavType.LongType })) {
            GroupEditScreen(vm, nav, it.arguments!!.getLong("id"))
        }
        composable(
            "alarmEdit/{gid}/{id}",
            listOf(navArgument("gid") { type = NavType.LongType }, navArgument("id") { type = NavType.LongType })
        ) {
            AlarmEditScreen(vm, nav, it.arguments!!.getLong("gid"), it.arguments!!.getLong("id"))
        }
        composable("settings") { SettingsScreen(vm, routine, nav) }
        composable("trash") { TrashScreen(vm, nav) }
        composable("help") { HelpScreen(nav) }
    }
    }
    if (tabs) {
        HorizontalDivider()
        NavigationBar(containerColor = MaterialTheme.colorScheme.background) {
            val colors = NavigationBarItemDefaults.colors(
                selectedIconColor = MaterialTheme.colorScheme.primary, selectedTextColor = MaterialTheme.colorScheme.primary,
                unselectedIconColor = DgColors.Muted, unselectedTextColor = DgColors.Muted, indicatorColor = Color.Transparent
            )
            @Composable
            fun RowScope.tab(to: String, icon: Int, label: String, onClick: () -> Unit) = NavigationBarItem(
                selected = route == to, onClick = { if (route != to) onClick() }, colors = colors,
                icon = { Icon(painterResource(icon), null) }, label = { Text(label) }
            )
            tab("home", R.drawable.ic_alarms, "Alarms") { nav.navigate("home") { popUpTo("home") { inclusive = true } } }
            tab("routine", R.drawable.ic_routine, "Routine") { nav.navigate("routine") { popUpTo("home") } }
            tab("budget", R.drawable.ic_budget, "Budget") { nav.navigate("budget") { popUpTo("home") } }
            tab("timer", R.drawable.ic_timer, "Timer") { nav.navigate("timer") { popUpTo("home") } }
        }
    }
    }
    }
    // After the NavHost, which is what installs the graph.
    LaunchedEffect(request) {
        if (request != null) {
            if (request == "new_timer") openNewTimer = true
            nav.navigate(
                when (request) {
                    "expense" -> "budget"
                    "new_timer" -> "timer"
                    else -> request
                }
            ) { popUpTo("home") }
            if (request == "expense") nav.navigate("entry/0")
            onHandled()
        }
    }
}
