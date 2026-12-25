@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.daygroups.app.ui

import android.provider.Settings
import android.text.format.DateFormat
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.daygroups.app.R
import com.daygroups.app.Repo
import com.daygroups.app.data.AlarmEntity
import com.daygroups.app.domain.DayAlarms
import com.daygroups.app.domain.Schedule
import com.daygroups.app.domain.Selection
import com.daygroups.app.domain.Upcoming
import com.daygroups.app.ui.theme.Area
import com.daygroups.app.ui.theme.DgColors
import com.daygroups.app.ui.theme.LocalPalette
import com.daygroups.app.util.Fmt
import com.daygroups.app.util.Perms
import com.daygroups.app.util.Search
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.util.Locale

/** The next alarm, for the start of the app. */
@Composable
fun alarmsFace(vm: MainViewModel): Face {
    val groups by vm.groups.collectAsStateWithLifecycle()
    val next by vm.upcoming.collectAsStateWithLifecycle()
    val now by rememberMinute()
    val is24 = is24Hour()
    val strip = daySoFar(vm, now)
    val skipped by vm.skipped.collectAsStateWithLifecycle()
    val left = if (skipped.isEmpty()) "" else "${skipped.size} skipped"
    val u = next ?: return if (groups == null) Face.Empty else Face("Off", "", "No alarm coming up", "", strip, note = left)
    val time = Fmt.time(u.alarm.hour, u.alarm.minute, is24)
    val figure = time.substringBefore(' ')
    val unit = time.substringAfter(' ', "")
    if (left.isEmpty()) return Face(figure, unit, labelOf(u.alarm), whenText(u.trigger, now), strip)
    // The figures look the same before and after a skip, so another day is named large, on a line under the label.
    val days = ChronoUnit.DAYS.between(now.toLocalDate(), u.trigger.toLocalDate())
    val day = when {
        !u.trigger.isAfter(now) || days == 0L -> ""
        days == 1L -> "Tomorrow"
        else -> u.trigger.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.getDefault())
    }
    return Face(figure, unit, labelOf(u.alarm), "", strip, day, "${untilText(u.trigger, now)}, $left")
}

/** The day as a line, with what still rings today. */
@Composable
private fun daySoFar(vm: MainViewModel, now: LocalDateTime): Strip {
    val today by vm.today.collectAsStateWithLifecycle()
    fun part(t: LocalDateTime) = (t.hour * 60 + t.minute) / 1440f
    return Strip.Day(today.map { it.trigger }.filter { it.toLocalDate() == now.toLocalDate() }.sorted().map(::part), part(now))
}

/** With little room ([tight]), the two buttons stand side by side and the second is only its plus. */
@Composable
fun AlarmsAction(vm: MainViewModel, tight: Boolean) {
    val next by vm.upcoming.collectAsStateWithLifecycle()
    val skip = rememberSkip(vm)
    val editDay = rememberDayAlarmEditor(vm)
    val once: @Composable (String) -> Unit = {
        GoButton(it, { editDay(null) }, icon = R.drawable.ic_add, description = DayAlarms.NAME, main = next == null)
    }
    val skipped by vm.skipped.collectAsStateWithLifecycle()
    val now by rememberMinute()
    val u = next?.takeIf { canSkip(it, now, skipped) }
    val skipOne: @Composable (Upcoming) -> Unit = { GoButton("Skip", { skip(it) }, description = "Skip ${labelOf(it.alarm)} once") }
    when {
        u == null -> once("Once")
        tight -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            once("")
            skipOne(u)
        }
        else -> {
            skipOne(u)
            once("Once")
        }
    }
}

private val Upcoming.isOneDay get() = DayAlarms.isDayAlarm(alarm.id)

/**
 * Not for a one-day alarm, one that is ringing (the skip would land on the ring after it), or one with a skip already
 * pending, as there is room for only one.
 */
private fun canSkip(u: Upcoming, now: LocalDateTime, skipped: List<Upcoming>) =
    !u.isOneDay && u.trigger.isAfter(now) && skipped.none { it.alarm.id == u.alarm.id }

private fun labelOf(a: AlarmEntity) = a.label.ifBlank { "Alarm" }

@Composable
fun is24Hour(): Boolean {
    val ctx = LocalContext.current
    return remember { DateFormat.is24HourFormat(ctx) }
}

/** Skips one ring of an alarm, with a way back. */
@Composable
private fun rememberSkip(vm: MainViewModel): (Upcoming) -> Unit {
    val undo = LocalUndo.current
    val is24 = is24Hour()
    return { u ->
        // The button may have been drawn before the alarm went off.
        if (u.trigger.isAfter(LocalDateTime.now())) TapGuard.alarmSkip.run {
            vm.setSkipNext(u.alarm, true)
            undo.offer("Skipped ${Fmt.time(u.alarm.hour, u.alarm.minute, is24)}", { vm.setSkipNext(u.alarm, false) })
        }
    }
}

private fun untilText(trigger: LocalDateTime, now: LocalDateTime): String {
    val m = ChronoUnit.MINUTES.between(now, trigger)
    if (m <= 0) return "ringing now"
    val h = m / 60
    val mm = m % 60
    return when {
        h == 0L -> "in $mm min"
        h >= 48L -> "in ${h / 24} days"
        mm == 0L -> "in $h h"
        else -> "in $h h $mm min"
    }
}

/** [untilText], with the day in front when that is not today. */
private fun whenText(trigger: LocalDateTime, now: LocalDateTime): String {
    val day = Fmt.badge(trigger, now)
    val name = if (!trigger.isAfter(now) || day == "Today") "" else if (day == "Tomorrow") "tomorrow, " else "$day, "
    return name + untilText(trigger, now)
}

/** This week from Monday, today in a ring. [shown], the day of the next alarm, is marked thinly when it is another one. */
@Composable
fun WeekStrip(today: LocalDate, shown: LocalDate?, modifier: Modifier = Modifier) {
    val look = LocalPalette.current
    val monday = today.minusDays(today.dayOfWeek.value - 1L)
    val said = "Today is ${today.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.UK)} ${today.dayOfMonth} " +
        today.month.getDisplayName(TextStyle.FULL, Locale.UK)
    val corner = RoundedCornerShape(18.dp)
    Row(modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = said }, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        repeat(7) { i ->
            val day = monday.plusDays(i.toLong())
            val ring = when (day) {
                today -> Modifier.background(look.accent.copy(alpha = 0.14f), corner)
                    .border(3.5.dp, Brush.verticalGradient(listOf(look.gel.glow, look.gel.body)), corner)
                shown -> Modifier.border(1.5.dp, LocalContentColor.current.copy(alpha = 0.45f), corner)
                else -> Modifier
            }
            val ink = LocalContentColor.current.copy(alpha = if (day == today || day == shown) 1f else 0.7f)
            Column(Modifier.weight(1f).then(ring).padding(vertical = 7.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(Fmt.DAY_NAMES[i], color = ink, fontSize = 12.sp, maxLines = 1)
                Text("${day.dayOfMonth}", color = ink, fontSize = 17.sp, maxLines = 1)
            }
        }
    }
}

@Composable
fun AlarmsPage(vm: MainViewModel, nav: NavController) {
    val home by vm.home.collectAsStateWithLifecycle()
    val byDay by vm.groupByDay.collectAsStateWithLifecycle()
    val todayOverride by vm.todayOverride.collectAsStateWithLifecycle()
    val is24 = is24Hour()
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val undo = LocalUndo.current
    var tick by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { tick++ }
    val missing = remember(tick) { Perms.missing(ctx) }
    val requestNotif = rememberNotifRequester()

    var picking by remember { mutableStateOf(false) }
    var reordering by remember { mutableStateOf(false) }
    var searching by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var sel by remember { mutableStateOf(Selection()) }
    val oneDay by vm.dayAlarms.collectAsStateWithLifecycle()
    val editDay = rememberDayAlarmEditor(vm)
    val editDayById = { pseudoId: Long -> oneDay.find { DayAlarms.pseudoId(it.id) == pseudoId }?.let { editDay(it) }; Unit }
    val oneDayShown = remember(oneDay, query) { oneDay.filter { Search.matches(query, it.label, DayAlarms.NAME) } }
    val visible = remember(home, query) {
        home?.groups.orEmpty().let { gs -> if (query.isBlank()) gs else gs.filter { Search.group(it, query) } }
    }
    val selection = sel.within(visible.map { it.group.id })
    BackHandler(enabled = selection.active) { sel = Selection() }

    // Follows the clock, so the list moves on when midnight passes with the page open.
    val clock = rememberMinute()
    val todayDate by remember { derivedStateOf { clock.value.toLocalDate() } }
    val today = todayDate.dayOfWeek.value - 1 // Mon = 0

    val slab: @Composable (GroupUi, Int, Int, Modifier) -> Unit = { g, day, index, mod ->
        val id = g.group.id
        GroupSlab(
            ui = g, is24 = is24, day = day, todayEpoch = todayDate.toEpochDay(), modifier = mod,
            selecting = selection.active, selected = id in selection,
            onSelect = { sel = if (selection.active) selection.toggle(id) else selection.add(id) },
            onToggle = { on ->
                if (on) requestNotif()
                vm.setGroupEnabled(id, on)
            },
            onOpen = { nav.navigate("group/$id") },
            onMove = if (reordering && !selection.active && index >= 0) { up -> vm.reorderGroup(id, up) } else null,
            canUp = index > 0, canDown = index < visible.lastIndex
        )
    }

    Page(
        title = if (selection.active) "${selection.count} selected" else Area.ALARMS.title,
        onClose = if (selection.active) { { sel = Selection() } } else null,
        closeLabel = "Close selection",
        closeIcon = Icons.Default.Close,
        actions = {
            if (selection.active) {
                val ids = visible.map { it.group.id }
                MiniButton({ sel = if (selection.allSelected(ids)) Selection() else selection.selectAll(ids) }) {
                    Text(if (selection.allSelected(ids)) "None" else "All")
                }
            } else {
                IconButton(onClick = { searching = !searching; if (!searching) query = "" }) {
                    Icon(Icons.Default.Search, if (searching) "Close alarm search" else "Search alarm groups")
                }
                IconButton(onClick = { nav.navigate("help") }) { Icon(painterResource(R.drawable.ic_help), "Help") }
                IconButton(onClick = { nav.navigate("settings") }) { Icon(painterResource(R.drawable.ic_settings), "Settings") }
            }
        },
        foot = if (!selection.active) null else {
            {
                fun enable(on: Boolean) {
                    val ids = selection.ids
                    sel = Selection()
                    if (on) requestNotif()
                    scope.launch { ids.forEach { Repo.setGroupEnabled(it, on) } }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    WideButton({ enable(true) }, Modifier.weight(1f)) { Text("On") }
                    WideButton({ enable(false) }, Modifier.weight(1f)) { Text("Off") }
                    WideButton({
                        val ids = selection.ids
                        sel = Selection()
                        scope.launch {
                            val prev = ids.fold(emptyMap<Long, Long?>()) { acc, id ->
                                if (visible.firstOrNull { it.group.id == id }?.group?.enabled == true) acc + Repo.skipGroupToday(id) else acc
                            }
                            if (prev.isEmpty()) undo.offer("Nothing left to skip today in the selected groups", {})
                            else undo.offer("Skipped today's remaining alarms of ${ids.size} groups", { scope.launch { Repo.restoreSkips(prev) } })
                        }
                    }, Modifier.weight(1.7f)) { Text("Skip today", maxLines = 1) }
                    WideButton({
                        val groups = visible.filter { it.group.id in selection.ids }.map { it.group }
                        sel = Selection()
                        scope.launch {
                            groups.forEach { Repo.deleteGroup(it) }
                            undo.offer(
                                "Moved ${groups.size} ${if (groups.size == 1) "group" else "groups"} to trash",
                                { scope.launch { groups.forEach { Repo.restoreGroup(it.id, it) } } }
                            )
                        }
                    }, Modifier.weight(1.3f)) { Text("Delete", color = DgColors.Error, maxLines = 1) }
                }
            }
        }
    ) {
        // Above the list, so the day stays in sight however far it is scrolled.
        val coming by vm.upcoming.collectAsStateWithLifecycle()
        WeekStrip(todayDate, coming?.trigger?.toLocalDate(), Modifier.padding(horizontal = 14.dp, vertical = 4.dp))
        if (searching) SearchField(query, "Group or alarm label", { query = it }, Modifier.padding(horizontal = 18.dp, vertical = 6.dp))
        LazyColumn(
            Modifier.fillMaxWidth().weight(1f),
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 6.dp, bottom = 28.dp)
        ) {
            if (query.isBlank()) {
                item(key = "next") {
                    NextAlarm(vm, is24, onChange = { a ->
                        if (DayAlarms.isDayAlarm(a.id)) editDayById(a.id) else nav.navigate("alarmEdit/${a.groupId}/${a.id}")
                    }) {
                        val groups = home?.groups.orEmpty()
                        when (groups.size) {
                            0 -> nav.navigate("groupEdit/0")
                            1 -> nav.navigate("alarmEdit/${groups[0].group.id}/0")
                            else -> picking = true
                        }
                    }
                }
                if (missing.isNotEmpty()) item(key = "setup") { SetupCard(missing) { nav.navigate("settings") } }
                item(key = "skipped") { Skipped(vm, is24) { u -> nav.navigate("group/${u.group.id}") } }
                item(key = "later") {
                    LaterToday(vm, is24) { u -> if (u.isOneDay) editDayById(u.alarm.id) else nav.navigate("group/${u.group.id}") }
                }
            }
            item(key = "oneDay") { OneDaySection(oneDayShown, is24, query.isBlank(), { editDay(null) }, { editDay(it) }) }

            val ui = home ?: return@LazyColumn
            val todayBit = 1 shl today
            item(key = "header") {
                Column {
                    val canReorder = !byDay && query.isBlank() && ui.groups.size > 1 && !selection.active
                    SectionTitle(
                        text = "Groups",
                        trailing = when {
                            canReorder -> if (reordering) "Done" else "Reorder"
                            ui.groups.isEmpty() -> null
                            else -> "${ui.activeCount} on"
                        },
                        onTrailing = if (canReorder) { { reordering = !reordering } } else null
                    )
                    if (ui.groups.size > 1) Segments(listOf(false to "All", true to "By day"), byDay, Modifier.padding(bottom = 8.dp)) {
                        reordering = false
                        vm.setGroupByDay(it)
                    }
                }
            }
            if (ui.groups.isEmpty()) item(key = "empty") {
                EmptyState(
                    Icons.Default.Notifications, "No groups yet",
                    "A group is a set of alarms for certain days. Make your first one below."
                )
            } else if (visible.isEmpty() && oneDayShown.isEmpty()) item(key = "noResults") {
                EmptyState(Icons.Default.Search, "No results", "No group or alarm label matches \"${query.trim()}\".")
            }
            if (!byDay && reordering) {
                // The order the groups were put in, which is also their order within a day.
                itemsIndexed(visible, key = { _, g -> g.group.id }) { i, g -> slab(g, -1, i, Modifier.animateItem()) }
            } else if (!byDay) {
                // Each group once, under the day it runs next, today first.
                visible.groupBy { Schedule.daysAway(it.group, todayDate) }.toSortedMap().forEach { (away, rows) ->
                    item(key = "head$away") { DayHeading(Schedule.dayHeading(away, todayDate), Modifier.animateItem()) }
                    items(rows, key = { it.group.id }) { g -> slab(g, -1, -1, Modifier.animateItem()) }
                }
            } else for (k in 0..6) {
                val d = (today + k) % 7
                val rows = visible.filter { (it.group.daysMask and (1 shl d)) != 0 }
                if (rows.isEmpty()) continue
                item(key = "day$d") { DayHeading(Fmt.DAY_FULL[d] + if (k == 0) ", today" else "", Modifier.animateItem()) }
                items(rows, key = { "d${d}_${it.group.id}" }) { g -> slab(g, d, -1, Modifier.animateItem()) }
            }
            item(key = "newGroup") {
                WideButton({ nav.navigate("groupEdit/0") }, Modifier.fillMaxWidth().padding(top = 5.dp)) {
                    Icon(painterResource(R.drawable.ic_add), null, Modifier.size(20.dp))
                    Text("New group")
                }
            }

            val runsToday = ui.groups.filter { (it.group.daysMask and todayBit) != 0 }
            val overrideId = todayOverride?.takeIf { it.first == todayDate }?.second
            if (query.isBlank() && (runsToday.size > 1 || overrideId != null)) item(key = "swap") {
                OnlyToday(runsToday, todayBit, overrideId, { vm.setTodayOverride(it) }, { vm.setTodayOverride(null) })
            }
        }
    }

    if (picking) LedgerSheet("Which group?", { picking = false }) {
        Column {
            home?.groups.orEmpty().forEach { g ->
                RuledRow(onClick = { picking = false; nav.navigate("alarmEdit/${g.group.id}/0") }) {
                    Column(Modifier.weight(1f)) {
                        Text(g.group.name, style = MaterialTheme.typography.titleMedium)
                        Text(Fmt.days(g.group.daysMask), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}

@Composable
private fun DayHeading(text: String, modifier: Modifier) {
    Text(text, style = MaterialTheme.typography.titleMedium, modifier = modifier.padding(top = 14.dp, bottom = 6.dp).semantics { heading() })
}

@Composable
private fun SetupCard(missing: List<String>, onFix: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 8.dp).gel(corner = 28.dp, bevel = 14.dp)
            .padding(start = 21.dp, end = 14.dp, top = 14.dp, bottom = 14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Column(Modifier.weight(1f)) {
            Text("Alarms may not ring", color = DgColors.Error, style = MaterialTheme.typography.titleMedium)
            Text("To set up: ${missing.joinToString(", ")}", style = MaterialTheme.typography.bodySmall)
        }
        GoButton("Fix", onFix)
    }
}

@Composable
private fun NextAlarm(vm: MainViewModel, is24: Boolean, onChange: (AlarmEntity) -> Unit, onNew: () -> Unit) {
    val next by vm.upcoming.collectAsStateWithLifecycle()
    val now by rememberMinute()
    val skip = rememberSkip(vm)
    val skipped by vm.skipped.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxWidth()) {
        val u = next
        if (u == null) {
            Hero(Area.ALARMS, "Off", daySoFar(vm, now), "Off")
            Say("No alarm coming up.\nTurn a group on to hear from it.")
        } else {
            val time = Fmt.time(u.alarm.hour, u.alarm.minute, is24)
            Hero(Area.ALARMS, time.substringBefore(' '), daySoFar(vm, now), time)
            Say("${labelOf(u.alarm)}\n${if (is24) "" else "${time.substringAfter(' ')}, "}${whenText(u.trigger, now)}")
        }
        Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (u != null) {
                if (canSkip(u, now, skipped)) WideButton({ skip(u) }, Modifier.weight(1.15f)) { Text("Skip once", maxLines = 1) }
                WideButton({ onChange(u.alarm) }, Modifier.weight(1f)) { Text("Change", maxLines = 1) }
            }
            WideButton(onNew, Modifier.weight(1f), primary = true) {
                Icon(painterResource(R.drawable.ic_add), null, Modifier.size(20.dp))
                Text(if (u == null) "New alarm" else "New", maxLines = 1)
            }
        }
    }
}

/** Rings that were skipped and have not passed yet, each with a way back. Nothing at all when there are none. */
@Composable
private fun Skipped(vm: MainViewModel, is24: Boolean, onOpen: (Upcoming) -> Unit) {
    val skipped by vm.skipped.collectAsStateWithLifecycle()
    val now by rememberMinute()
    if (skipped.isEmpty()) return
    Column {
        SectionTitle("Skipped")
        skipped.forEach { u ->
            val time = Fmt.time(u.alarm.hour, u.alarm.minute, is24)
            RuledRow(onClick = { onOpen(u) }, onClickLabel = "Open ${u.group.name}") {
                TimeText(time, size = 27.sp, modifier = Modifier.widthIn(min = 92.dp))
                Column(Modifier.weight(1f)) {
                    Text(labelOf(u.alarm), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        "${Fmt.badge(u.trigger, now)} · ${u.group.name}",
                        style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                }
                MiniButton(
                    { TapGuard.bringBack.run { vm.setSkipNext(u.alarm, false) } },
                    Modifier.semantics { contentDescription = "Bring back ${labelOf(u.alarm)} at $time" }
                ) { Text("Bring back") }
            }
        }
    }
}

/** The rest of today's alarms: three of them, or all once asked for. */
@Composable
private fun LaterToday(vm: MainViewModel, is24: Boolean, onOpen: (Upcoming) -> Unit) {
    val next by vm.upcoming.collectAsStateWithLifecycle()
    val today by vm.today.collectAsStateWithLifecycle()
    val skip = rememberSkip(vm)
    val skipped by vm.skipped.collectAsStateWithLifecycle()
    val now by rememberMinute()
    var all by rememberSaveable { mutableStateOf(false) }
    val rest = today.filter { it.alarm.id != next?.alarm?.id }
    val few = Schedule.laterToday(today, next)
    if (rest.isEmpty()) return
    Column {
        SectionTitle(
            "Later today", if (rest.size > few.size) (if (all) "Fewer" else "All ${rest.size}") else null,
            onTrailing = if (rest.size > few.size) { { all = !all } } else null
        )
        (if (all) rest else few).forEach { u ->
            RuledRow(onClick = { onOpen(u) }, onClickLabel = "Open ${u.group.name}") {
                TimeText(Fmt.time(u.alarm.hour, u.alarm.minute, is24), size = 27.sp, modifier = Modifier.widthIn(min = 92.dp))
                Column(Modifier.weight(1f)) {
                    Text(labelOf(u.alarm), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(u.group.name, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (canSkip(u, now, skipped)) MiniButton({ skip(u) }, Modifier.semantics { contentDescription = "Skip ${labelOf(u.alarm)}" }) { Text("Skip") }
            }
        }
    }
}

/** One tap picks the group that rings today on its own. */
@Composable
private fun OnlyToday(groups: List<GroupUi>, todayBit: Int, overrideId: Long?, onPick: (Long) -> Unit, onReset: () -> Unit) {
    val haptic = LocalHapticFeedback.current
    fun tap(action: () -> Unit) { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); action() }
    Column {
        SectionTitle(
            "Only one group today", if (overrideId != null) "Reset" else null,
            onTrailing = if (overrideId != null) { { tap(onReset) } } else null
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for (u in groups) {
                val on = if (overrideId != null) u.group.id == overrideId else u.group.enabled && (u.silencedMask and todayBit) == 0
                Chip(on, { tap { onPick(u.group.id) } }) { Text(u.group.name, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            }
        }
    }
}

/** A group as one big switch. The arrow opens it; holding it starts a selection. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun GroupSlab(
    ui: GroupUi, is24: Boolean, day: Int, todayEpoch: Long, modifier: Modifier,
    selecting: Boolean, selected: Boolean, onSelect: () -> Unit,
    onToggle: (Boolean) -> Unit, onOpen: () -> Unit,
    onMove: ((up: Boolean) -> Unit)?, canUp: Boolean, canDown: Boolean
) {
    val g = ui.group
    val haptic = LocalHapticFeedback.current
    // In the by-day view a slab is dimmed when its group is silenced on that particular day.
    val live = !g.enabled || (!ui.fullySilenced && (day < 0 || (ui.silencedMask and (1 shl day)) == 0))
    val alpha by animateFloatAsState(if (live) 1f else 0.6f, tween(180), label = "alpha")
    val source = remember { MutableInteractionSource() }

    Row(
        modifier.fillMaxWidth().padding(bottom = 12.dp).graphicsLayer { this.alpha = alpha; compositingStrategy = CompositingStrategy.ModulateAlpha }.height(IntrinsicSize.Min),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Row(
            Modifier.weight(1f).fillMaxHeight().heightIn(min = 76.dp).squish(source).gel(corner = 30.dp, bevel = 15.dp)
                .combinedClickable(
                    source, null,
                    onClickLabel = if (selecting) "Select ${g.name}" else if (g.enabled) "Turn off" else "Turn on",
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        if (selecting) onSelect() else onToggle(!g.enabled)
                    },
                    onLongClickLabel = "Select groups", onLongClick = onSelect
                )
                .semantics {
                    if (selecting) this.selected = selected
                    else { role = Role.Switch; toggleableState = ToggleableState(g.enabled) }
                }
                .padding(start = 21.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    g.name, style = MaterialTheme.typography.titleMedium.copy(fontSize = 20.sp, lineHeight = 24.sp),
                    color = if (g.enabled) DgColors.Text else DgColors.Secondary, maxLines = 2, overflow = TextOverflow.Ellipsis
                )
                val small = MaterialTheme.typography.bodySmall
                Text(Fmt.days(g.daysMask), style = small, color = DgColors.Secondary)
                Text(
                    if (ui.count == 0) "No alarms yet"
                    else if (ui.count == 1) Fmt.key(ui.firstKey, is24)
                    else "${Fmt.key(ui.firstKey, is24)} to ${Fmt.key(ui.lastKey, is24)}, ${ui.count} alarms",
                    style = small, color = DgColors.Secondary
                )
                if (g.shiftEpochDay == todayEpoch && g.shiftMinutes != 0) {
                    Text("Shifted ${if (g.shiftMinutes > 0) "+" else ""}${g.shiftMinutes} min today", style = small, color = DgColors.Warn)
                }
                if (ui.isTodayOverride) Text("The only one today", style = small, color = DgColors.Good)
                else if (ui.overriddenTodayBy != null) Text("Quiet today, ${ui.overriddenTodayBy} rings instead", style = small, color = DgColors.Warn)
                if (g.enabled && ui.silencedBy != null) Text(ui.silencedBy, style = small, color = DgColors.Error)
            }
            DgSwitch(g.enabled, g.name, null)
        }
        when {
            selecting -> IconButton(onClick = onSelect) {
                Icon(Icons.Default.CheckCircle, if (selected) "Deselect ${g.name}" else "Select ${g.name}", tint = if (selected) DgColors.Accent else DgColors.Muted)
            }
            onMove != null -> Column {
                IconButton(onClick = { onMove(true) }, enabled = canUp) { Icon(painterResource(R.drawable.ic_up), "Move ${g.name} up") }
                IconButton(onClick = { onMove(false) }, enabled = canDown) { Icon(painterResource(R.drawable.ic_down), "Move ${g.name} down") }
            }
            else -> IconButton(onClick = onOpen) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Open ${g.name}") }
        }
    }
}
