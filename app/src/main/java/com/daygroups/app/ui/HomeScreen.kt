@file:OptIn(ExperimentalMaterial3Api::class)

package com.daygroups.app.ui

import android.text.format.DateFormat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.ui.semantics.stateDescription
import com.daygroups.app.domain.Selection
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.daygroups.app.R
import com.daygroups.app.Repo
import com.daygroups.app.domain.Schedule
import com.daygroups.app.domain.Upcoming
import com.daygroups.app.ui.theme.DgColors
import com.daygroups.app.util.Fmt
import com.daygroups.app.util.Perms
import com.daygroups.app.util.Search
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.launch

@Composable
fun HomeScreen(vm: MainViewModel, nav: NavController) {
    val home by vm.home.collectAsStateWithLifecycle()
    val byDay by vm.groupByDay.collectAsStateWithLifecycle()
    val todayOverride by vm.todayOverride.collectAsStateWithLifecycle()
    val ctx = LocalContext.current
    val is24 = remember { DateFormat.is24HourFormat(ctx) }
    val scope = rememberCoroutineScope()
    val undo = LocalUndo.current
    var tick by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { tick++ }
    val missing = remember(tick) { Perms.missing(ctx) }
    val requestNotif = rememberNotifRequester()

    var infoFor by remember { mutableStateOf<GroupUi?>(null) }
    var shiftForId by remember { mutableStateOf<Long?>(null) }
    var showToday by remember { mutableStateOf(false) }
    var reordering by remember { mutableStateOf(false) }
    var searching by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var sel by remember { mutableStateOf(Selection()) }
    val visibleGroups = remember(home, query) {
        home?.groups.orEmpty().let { gs -> if (query.isBlank()) gs else gs.filter { Search.group(it, query) } }
    }
    val selection = sel.within(visibleGroups.map { it.group.id })
    BackHandler(enabled = selection.active) { sel = Selection() }

    val todayDate = remember(tick) { LocalDate.now() }
    val today = todayDate.dayOfWeek.value - 1 // Mon = 0
    val todayEpoch = todayDate.toEpochDay()
    val row: @Composable (GroupUi, Int, Boolean, Boolean, Boolean, () -> Unit, () -> Unit, Modifier) -> Unit =
        { g, day, isReordering, canUp, canDown, onUp, onDown, mod ->
            GroupRow(
                ui = g, is24 = is24, day = day, todayEpoch = todayEpoch,
                selecting = selection.active, selected = g.group.id in selection,
                onSelect = { sel = selection.add(g.group.id) },
                onToggleSelect = { sel = selection.toggle(g.group.id) },
                reordering = isReordering, canMoveUp = canUp, canMoveDown = canDown,
                onMoveUp = onUp, onMoveDown = onDown,
                modifier = mod,
                onToggle = { on ->
                    if (on) requestNotif()
                    vm.setGroupEnabled(g.group.id, on)
                },
                onOpen = { nav.navigate("group/${g.group.id}") },
                onInfo = { infoFor = g },
                onEdit = { nav.navigate("groupEdit/${g.group.id}") },
                onShift = { shiftForId = g.group.id },
                onDuplicate = { vm.duplicateGroup(g.group.id) },
                onSkipToday = {
                    scope.launch {
                        val prev = Repo.skipGroupToday(g.group.id)
                        undo.offer("Skipped today's remaining alarms of \"${g.group.name}\"", { scope.launch { Repo.restoreSkips(prev) } })
                    }
                },
                onDelete = {
                    vm.deleteGroup(g.group)
                    undo.offer("Moved \"${g.group.name}\" to trash", { vm.restoreGroup(g.group.id) })
                }
            )
        }

    fun applyEnabled(ids: Set<Long>, on: Boolean) {
        sel = Selection()
        if (on) requestNotif()
        scope.launch { ids.forEach { Repo.setGroupEnabled(it, on) } }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(undo.state) },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { nav.navigate("groupEdit/0") },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                shape = CircleShape
            ) { Icon(painterResource(R.drawable.ic_add), "New group") }
        }
    ) { pad ->
        Column(Modifier.fillMaxSize().padding(pad)) {
        if (selection.active) SelectionBar(
            count = selection.count,
            allSelected = selection.allSelected(visibleGroups.map { it.group.id }),
            onClose = { sel = Selection() },
            onSelectAll = {
                val ids = visibleGroups.map { it.group.id }
                sel = if (selection.allSelected(ids)) Selection() else selection.selectAll(ids)
            },
            onEnable = { on -> applyEnabled(selection.ids, on) },
            onSkip = {
                val ids = selection.ids
                sel = Selection()
                scope.launch {
                    val prev = ids.fold(emptyMap<Long, Long?>()) { acc, id ->
                        if (visibleGroups.firstOrNull { it.group.id == id }?.group?.enabled == true) acc + Repo.skipGroupToday(id) else acc
                    }
                    if (prev.isEmpty()) undo.offer("Nothing left to skip today in the selected groups", {})
                    else undo.offer("Skipped today's remaining alarms of ${ids.size} groups", { scope.launch { Repo.restoreSkips(prev) } })
                }
            },
            onDelete = {
                val groups = visibleGroups.filter { it.group.id in selection.ids }.map { it.group }
                sel = Selection()
                scope.launch {
                    groups.forEach { Repo.deleteGroup(it) }
                    undo.offer(
                        "Moved ${groups.size} ${if (groups.size == 1) "group" else "groups"} to trash",
                        { scope.launch { groups.forEach { Repo.restoreGroup(it.id) } } }
                    )
                }
            }
        )
        if (searching) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) {
                    LedgerField(query, "Search alarm groups", { query = it }, placeholder = "Group or alarm label")
                }
                if (query.isNotEmpty()) {
                    IconButton(onClick = { query = "" }) {
                        Icon(Icons.Default.Close, "Clear alarm search", tint = DgColors.Secondary)
                    }
                }
            }
        }
        LazyColumn(
            modifier = Modifier.fillMaxWidth().weight(1f),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 96.dp)
        ) {
            item(key = "title") {
                DayHeader(
                    searching = searching,
                    onSearch = { searching = !searching; if (!searching) query = "" },
                    onHelp = { nav.navigate("help") },
                    onSettings = { nav.navigate("settings") }
                )
            }
            if (missing.isNotEmpty()) item(key = "setup") { SetupRow(missing) { nav.navigate("settings") } }
            item(key = "next") { NextBlock(vm, is24) { showToday = true } }

            val ui = home
            if (ui != null) {
                val todayBit = 1 shl today
                val shownGroups = if (query.isBlank()) ui.groups else ui.groups.filter { Search.group(it, query) }
                val runsToday = ui.groups.filter { (it.group.daysMask and todayBit) != 0 }
                val activeOverrideId = todayOverride?.takeIf { it.first == todayDate }?.second
                if (runsToday.size > 1 || activeOverrideId != null) item(key = "swap") {
                    SwapStrip(
                        groups = runsToday,
                        todayBit = todayBit,
                        today = today,
                        todayOverrideId = activeOverrideId,
                        onPick = { vm.setTodayOverride(it) },
                        onReset = { vm.setTodayOverride(null) }
                    )
                }
                item(key = "header") {
                    Column(Modifier.padding(top = 8.dp)) {
                        val canReorder = !byDay && query.isBlank() && ui.groups.size > 1 && !selection.active
                        SectionTitle(
                            text = "Groups",
                            trailing = when {
                                canReorder -> if (reordering) "Done" else "Reorder"
                                ui.groups.isEmpty() -> null
                                else -> "${ui.activeCount} active"
                            },
                            onTrailing = if (canReorder) { { reordering = !reordering } } else null
                        )
                        Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(selected = !byDay, onClick = { vm.setGroupByDay(false) }, label = { Text("All") })
                            FilterChip(
                                selected = byDay,
                                onClick = { reordering = false; vm.setGroupByDay(true) },
                                label = { Text("By day") }
                            )
                        }
                    }
                }
                if (ui.groups.isEmpty()) item(key = "empty") {
                    EmptyState(
                        Icons.Default.Notifications, "No groups yet",
                        "A group is a set of alarms for certain days. Tap + to make your first one."
                    )
                } else if (shownGroups.isEmpty()) item(key = "noResults") {
                    EmptyState(Icons.Default.Search, "No results", "No group or alarm label matches \"${query.trim()}\".")
                }
                if (!byDay) {
                    itemsIndexed(shownGroups, key = { _, g -> g.group.id }) { idx, g ->
                        row(
                            g, -1, reordering && !selection.active, idx > 0, idx < shownGroups.lastIndex,
                            { vm.reorderGroup(g.group.id, up = true) },
                            { vm.reorderGroup(g.group.id, up = false) },
                            Modifier.animateItem()
                        )
                    }
                } else {
                    for (k in 0..6) {
                        val d = (today + k) % 7
                        val rows = shownGroups.filter { (it.group.daysMask and (1 shl d)) != 0 }
                        if (rows.isEmpty()) continue
                        item(key = "day$d") {
                            Text(
                                Fmt.DAY_FULL[d] + if (k == 0) ", today" else "",
                                style = MaterialTheme.typography.titleLarge.copy(fontSize = 16.sp),
                                color = if (k == 0) MaterialTheme.colorScheme.primary else DgColors.Secondary,
                                modifier = Modifier.animateItem().padding(top = 18.dp)
                            )
                        }
                        items(rows, key = { "d${d}_${it.group.id}" }) { g ->
                            row(g, d, false, false, false, {}, {}, Modifier.animateItem())
                        }
                    }
                }
            }
        }
        }
    }

    infoFor?.let { u ->
        val g = u.group
        val sound = remember(g.soundUri) { soundTitle(ctx, g.soundUri, "Default alarm sound") }
        LedgerSheet(
            title = g.name,
            onDismiss = { infoFor = null },
            trailing = { TextButton(onClick = { infoFor = null }) { Text("Close") } }
        ) {
            if (g.description.isNotBlank()) DetailRow("Description", g.description)
            DetailRow("Repeats", Fmt.days(g.daysMask))
            DetailRow("Window", Fmt.window(g))
            DetailRow("Sound", sound)
            DetailRow("Vibration", Fmt.vib(g.vibration))
            DetailRow("Alarms", "${u.count}")
            DetailRow("Status", if (g.enabled) "On" else "Off")
            if (g.shiftEpochDay == todayEpoch && g.shiftMinutes != 0) {
                val sign = if (g.shiftMinutes > 0) "+" else ""
                DetailRow("Today's shift", "$sign${g.shiftMinutes} min", MaterialTheme.colorScheme.primary)
            }
            if (u.isTodayOverride) {
                DetailRow("Today", "Today-only preset override", MaterialTheme.colorScheme.primary)
            }
            u.overriddenTodayBy?.let {
                DetailRow("Today", "Overridden by $it", DgColors.Secondary)
            }
            u.silencedBy?.let { DetailRow("Silenced", it, MaterialTheme.colorScheme.error) }
        }
    }

    shiftForId?.let { id ->
        val target = home?.groups?.find { it.group.id == id }?.group
        if (target != null) {
            ShiftGroupSheet(
                group = target,
                onDismiss = { shiftForId = null },
                onShiftToday = { delta -> vm.shiftGroupToday(id, delta) },
                onShiftPermanent = { delta -> vm.shiftGroupPermanent(id, delta) },
                onClearToday = { vm.shiftGroupToday(id, 0) }
            )
        }
    }

    if (showToday) TodaySheet(vm, is24) { showToday = false }
}

/** Today's weekday as the screen title, with the date under it. */
@Composable
private fun DayHeader(searching: Boolean, onSearch: () -> Unit, onHelp: () -> Unit, onSettings: () -> Unit) {
    val now by rememberMinute()
    Row(Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(
                Fmt.DAY_FULL[now.dayOfWeek.value - 1], style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier.semantics { heading() }
            )
            Text(
                now.format(DateTimeFormatter.ofPattern("d MMMM")),
                color = DgColors.Secondary, style = MaterialTheme.typography.bodySmall
            )
        }
        IconButton(onClick = onSearch) {
            Icon(
                Icons.Default.Search,
                if (searching) "Close alarm search" else "Search alarm groups",
                tint = if (searching) MaterialTheme.colorScheme.primary else DgColors.Secondary
            )
        }
        IconButton(onClick = onHelp) { Icon(painterResource(R.drawable.ic_help), "Help", tint = DgColors.Secondary) }
        IconButton(onClick = onSettings) { Icon(painterResource(R.drawable.ic_settings), "Settings", tint = DgColors.Secondary) }
    }
}

@Composable
private fun SetupRow(missing: List<String>, onFix: () -> Unit) {
    RuledRow {
        Icon(Icons.Default.Warning, null, tint = DgColors.Warn, modifier = Modifier.size(20.dp))
        Column(Modifier.weight(1f)) {
            Text("Alarms may not ring reliably", style = MaterialTheme.typography.titleSmall, color = DgColors.Warn)
            Text(
                "To set up: ${missing.joinToString(", ")}",
                color = DgColors.Secondary, style = MaterialTheme.typography.bodySmall
            )
        }
        TextButton(onClick = onFix) { Text("Fix") }
    }
}

private fun untilText(trigger: LocalDateTime, now: LocalDateTime): String {
    val m = ChronoUnit.MINUTES.between(now, trigger)
    if (m <= 0) return "ringing now"
    val h = m / 60
    val mm = m % 60
    return when {
        h == 0L -> "in $mm min"
        mm == 0L -> "in $h h"
        else -> "in $h h $mm min"
    }
}

/**
 * The next alarm as a large figure, with up to three that follow today. The clock is only read by
 * [Countdown], so the rest re-composes when the alarms change.
 */
@Composable
private fun NextBlock(vm: MainViewModel, is24: Boolean, onClick: () -> Unit) {
    val next by vm.upcoming.collectAsStateWithLifecycle()
    val today by vm.today.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxWidth().clickable(onClickLabel = "Show today's alarms", onClick = onClick)) {
        val u = next
        if (u == null) {
            Column(Modifier.fillMaxWidth().hairline().padding(vertical = 24.dp)) {
                Text("Nothing scheduled", style = MaterialTheme.typography.displaySmall)
                Text("Turn a group on to see its next alarm here.", color = DgColors.Secondary)
            }
        } else {
            Column(Modifier.fillMaxWidth().hairline().padding(top = 16.dp, bottom = 16.dp)) {
                Countdown(u.trigger)
                BigTime(Fmt.time(u.alarm.hour, u.alarm.minute, is24))
                Text(
                    u.alarm.label.ifBlank { "Alarm" }, style = MaterialTheme.typography.titleMedium.copy(fontSize = 17.sp),
                    maxLines = 2, overflow = TextOverflow.Ellipsis
                )
                Text(
                    u.group.name, color = DgColors.Muted, style = MaterialTheme.typography.bodySmall,
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
            }
        }
        for (l in Schedule.laterToday(today, u)) {
            RuledRow {
                Column(Modifier.weight(1f)) {
                    Text(
                        l.alarm.label.ifBlank { "Alarm" }, style = MaterialTheme.typography.titleSmall.copy(fontSize = 15.sp),
                        maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        l.group.name, color = DgColors.Muted, style = MaterialTheme.typography.bodySmall,
                        maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                }
                TimeText(Fmt.time(l.alarm.hour, l.alarm.minute, is24), size = 17.sp)
            }
        }
    }
}

@Composable
private fun Countdown(trigger: LocalDateTime) {
    val now by rememberMinute()
    val day = Fmt.badge(trigger, now)
    Text(
        "Next alarm, " + (if (trigger.isAfter(now) && day != "Today") "${day.replaceFirstChar { if (day == "Tomorrow") it.lowercaseChar() else it }}, " else "") +
            untilText(trigger, now),
        color = DgColors.Secondary, style = MaterialTheme.typography.bodySmall
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun GroupRow(
    ui: GroupUi,
    is24: Boolean,
    day: Int,
    todayEpoch: Long,
    selecting: Boolean,
    selected: Boolean,
    onSelect: () -> Unit,
    onToggleSelect: () -> Unit,
    reordering: Boolean,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    modifier: Modifier = Modifier,
    onToggle: (Boolean) -> Unit,
    onOpen: () -> Unit,
    onInfo: () -> Unit,
    onEdit: () -> Unit,
    onShift: () -> Unit,
    onDuplicate: () -> Unit,
    onSkipToday: () -> Unit,
    onDelete: () -> Unit
) {
    val g = ui.group
    // In the by-day view a row is dimmed when its group is silenced on that particular day.
    val live = g.enabled && !ui.fullySilenced && (day < 0 || (ui.silencedMask and (1 shl day)) == 0)
    val alpha by animateFloatAsState(if (live) 1f else 0.6f, tween(180), label = "alpha")
    var menu by remember { mutableStateOf(false) }

    Column(
        modifier
            .fillMaxWidth()
            // ModulateAlpha fades in place; the default would render every row into an offscreen buffer.
            .graphicsLayer { this.alpha = alpha; compositingStrategy = CompositingStrategy.ModulateAlpha }
            .then(if (selected) Modifier.background(DgColors.GoldDim).semantics { stateDescription = "Selected" } else Modifier)
            .then(
                if (reordering) Modifier
                else Modifier.combinedClickable(
                    onClickLabel = if (selecting) (if (selected) "Deselect ${g.name}" else "Select ${g.name}") else "Open ${g.name}",
                    onClick = if (selecting) onToggleSelect else onOpen,
                    onLongClickLabel = "Select groups",
                    onLongClick = onSelect
                )
            )
            .hairline()
            .padding(vertical = 12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(end = 8.dp)) {
                Text(
                    g.name, style = MaterialTheme.typography.titleMedium.copy(fontSize = 17.sp),
                    maxLines = 2, overflow = TextOverflow.Ellipsis
                )
                val alarms = "${ui.count} alarm${if (ui.count == 1) "" else "s"}"
                Text(
                    if (ui.count > 0) "${Fmt.key(ui.firstKey, is24)} to ${Fmt.key(ui.lastKey, is24)} · $alarms" else alarms,
                    color = DgColors.Muted, style = MaterialTheme.typography.bodySmall
                )
            }
            if (selecting) {
                Icon(
                    Icons.Default.CheckCircle, null,
                    tint = if (selected) DgColors.Gold else DgColors.Track,
                    modifier = Modifier.padding(end = 12.dp)
                )
            } else if (reordering) {
                IconButton(onClick = onMoveUp, enabled = canMoveUp) {
                    Icon(
                        painterResource(R.drawable.ic_up),
                        "Move ${g.name} up",
                        tint = if (canMoveUp) DgColors.Secondary else DgColors.Track
                    )
                }
                IconButton(onClick = onMoveDown, enabled = canMoveDown) {
                    Icon(
                        painterResource(R.drawable.ic_down),
                        "Move ${g.name} down",
                        tint = if (canMoveDown) DgColors.Secondary else DgColors.Track
                    )
                }
            } else {
                DgSwitch(checked = g.enabled, label = "${g.name} on or off", onChange = onToggle)
                Box {
                    IconButton(onClick = { menu = true }) {
                        Icon(Icons.Default.MoreVert, "More options for ${g.name}", tint = DgColors.Muted)
                    }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(text = { Text("Info") }, onClick = { menu = false; onInfo() })
                        DropdownMenuItem(text = { Text("Edit group") }, onClick = { menu = false; onEdit() })
                        DropdownMenuItem(text = { Text("Shift times") }, onClick = { menu = false; onShift() })
                        if (g.enabled) DropdownMenuItem(text = { Text("Skip today") }, onClick = { menu = false; onSkipToday() })
                        DropdownMenuItem(text = { Text("Duplicate group") }, onClick = { menu = false; onDuplicate() })
                        DropdownMenuItem(
                            text = { Text("Delete", color = MaterialTheme.colorScheme.error) },
                            onClick = { menu = false; onDelete() }
                        )
                    }
                }
            }
        }
        DayDots(g.daysMask, if (g.enabled) ui.silencedMask else 0, Modifier.padding(top = 6.dp))
        if (g.shiftEpochDay == todayEpoch && g.shiftMinutes != 0) {
            val sign = if (g.shiftMinutes > 0) "+" else ""
            Text(
                "Today's times shifted $sign${g.shiftMinutes} min",
                color = MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(top = 6.dp)
            )
        }
        if (ui.isTodayOverride) {
            Text(
                "Today-only preset override",
                color = MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(top = 4.dp)
            )
        } else if (ui.overriddenTodayBy != null) {
            Text(
                "Overridden today by ${ui.overriddenTodayBy}",
                color = DgColors.Secondary,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(top = 4.dp)
            )
        }
        if (g.enabled && ui.silencedBy != null) {
            Text(
                ui.silencedBy, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(top = 6.dp).semantics { contentDescription = ui.silencedBy }
            )
        }
    }
}

@Composable
private fun SelectionBar(
    count: Int,
    allSelected: Boolean,
    onClose: () -> Unit,
    onSelectAll: () -> Unit,
    onEnable: (Boolean) -> Unit,
    onSkip: () -> Unit,
    onDelete: () -> Unit
) {
    var menu by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onClose) { Icon(Icons.Default.Close, "Close selection") }
        Text(
            "$count selected", Modifier.weight(1f).semantics { heading() },
            style = MaterialTheme.typography.titleLarge.copy(fontSize = 18.sp)
        )
        TextButton(
            onClick = onSelectAll,
            modifier = Modifier.semantics { contentDescription = if (allSelected) "Deselect all groups" else "Select all shown groups" }
        ) { Text("All") }
        IconButton(onClick = onDelete) {
            Icon(Icons.Default.Delete, "Delete $count selected groups", tint = MaterialTheme.colorScheme.error)
        }
        Box {
            IconButton(onClick = { menu = true }) {
                Icon(Icons.Default.MoreVert, "More actions for selected groups", tint = DgColors.Secondary)
            }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(text = { Text("Turn on") }, onClick = { menu = false; onEnable(true) })
                DropdownMenuItem(text = { Text("Turn off") }, onClick = { menu = false; onEnable(false) })
                DropdownMenuItem(text = { Text("Skip today") }, onClick = { menu = false; onSkip() })
            }
        }
    }
}

@Composable
private fun TodaySheet(vm: MainViewModel, is24: Boolean, onDismiss: () -> Unit) {
    val list by vm.today.collectAsStateWithLifecycle()
    val now by rememberMinute()
    val undo = LocalUndo.current
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 24.dp)) {
            Text("Today's alarms", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(bottom = 8.dp).semantics { heading() })
            if (list.isEmpty()) Text("Nothing else rings today.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            LazyColumn {
                items(list, key = { it.alarm.id }) { u ->
                    TodayRow(u, is24, now, onSkip = {
                        vm.setSkipNext(u.alarm, true)
                        undo.offer("Skipped ${Fmt.time(u.alarm.hour, u.alarm.minute, is24)}", {
                            vm.setSkipNext(u.alarm, false)
                        })
                    })
                }
            }
        }
    }
}

@Composable
private fun TodayRow(u: Upcoming, is24: Boolean, now: LocalDateTime, onSkip: () -> Unit) {
    RuledRow {
        Column(Modifier.weight(1f)) {
            Text(u.alarm.label.ifBlank { "Alarm" }, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(u.group.name, style = MaterialTheme.typography.bodySmall, color = DgColors.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Column(horizontalAlignment = Alignment.End) {
            TimeText(Fmt.time(u.alarm.hour, u.alarm.minute, is24), size = 18.sp)
            Text(untilText(u.trigger, now), style = MaterialTheme.typography.bodySmall, color = DgColors.Muted)
        }
        TextButton(onClick = onSkip, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)) {
            Text("Skip")
        }
    }
}

/** One-tap "which preset rings today". Only shown when two or more groups run today (or an override is active). */
@Composable
private fun SwapStrip(
    groups: List<GroupUi>,
    todayBit: Int,
    today: Int,
    todayOverrideId: Long?,
    onPick: (Long) -> Unit,
    onReset: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    Column(Modifier.fillMaxWidth().padding(top = 12.dp)) {
        Text(
            "Today only · ${Fmt.DAY_NAMES[today]}",
            style = MaterialTheme.typography.bodySmall, color = DgColors.Secondary,
            modifier = Modifier.padding(bottom = 2.dp)
        )
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (u in groups) {
                val selected = if (todayOverrideId != null) u.group.id == todayOverrideId
                else u.group.enabled && (u.silencedMask and todayBit) == 0
                FilterChip(
                    selected = selected,
                    onClick = { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); onPick(u.group.id) },
                    label = { Text(u.group.name, maxLines = 1) }
                )
            }
            if (todayOverrideId != null) {
                FilterChip(
                    selected = false,
                    onClick = { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); onReset() },
                    label = { Text("Reset", maxLines = 1) }
                )
            }
        }
    }
}
