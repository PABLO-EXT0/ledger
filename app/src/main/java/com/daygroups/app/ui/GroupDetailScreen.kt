@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.daygroups.app.ui

import android.text.format.DateFormat
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.daygroups.app.R
import com.daygroups.app.data.AlarmEntity
import com.daygroups.app.data.GroupEntity
import com.daygroups.app.data.REC_CUSTOM
import com.daygroups.app.data.REC_ONCE
import com.daygroups.app.domain.Schedule
import com.daygroups.app.ui.theme.DgColors
import com.daygroups.app.util.Fmt

@Composable
fun GroupDetailScreen(vm: MainViewModel, nav: NavController, groupId: Long) {
    val groups by vm.groups.collectAsStateWithLifecycle()
    val all by vm.alarms.collectAsStateWithLifecycle()
    val exclusive by vm.exclusiveDays.collectAsStateWithLifecycle()
    val todayOverride by vm.todayOverride.collectAsStateWithLifecycle()
    val nowState = rememberMinute()
    val ctx = LocalContext.current
    val is24 = remember { DateFormat.is24HourFormat(ctx) }
    val requestNotif = rememberNotifRequester()
    var showShift by remember { mutableStateOf(false) }

    val list = groups ?: return // still loading
    val group = list.firstOrNull { it.id == groupId }
    if (group == null) {
        LaunchedEffect(Unit) { nav.popBackStack() }
        return
    }
    val alarms = remember(all, groupId) { all.filter { it.groupId == groupId }.sortedBy { it.sortKey } }
    val duplicates = remember(alarms) { Schedule.duplicateIds(alarms) }
    val silenced = remember(list, exclusive, groupId) { Schedule.suppressedDays(list, exclusive)[groupId] ?: 0 }
    val activeOverride = remember(todayOverride, list, nowState.value) {
        todayOverride?.takeIf { (d, id) -> d == nowState.value.toLocalDate() && list.any { it.id == id && it.enabled } }
    }
    val todayEpoch = nowState.value.toLocalDate().toEpochDay()
    val hasTodayShift = group.shiftEpochDay == todayEpoch && group.shiftMinutes != 0
    // Reads the clock inside derivedStateOf: the list only recomposes when the NEXT alarm actually changes.
    val nextId by remember(group, alarms, silenced, activeOverride) {
        derivedStateOf {
            if (!group.enabled) null else {
                val from = nowState.value.minusSeconds(60)
                alarms.filter { it.enabled }
                    .mapNotNull { a -> Schedule.nextTrigger(group, a, from, silenced, activeOverride)?.let { a.id to it } }
                    .minByOrNull { it.second }?.first
            }
        }
    }
    val undo = LocalUndo.current

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(undo.state) },
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(group.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(Fmt.days(group.daysMask), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                },
                navigationIcon = {
                    IconButton(onClick = { nav.popBackStack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back")
                    }
                },
                actions = {
                    IconButton(onClick = { showShift = true }) {
                        Icon(painterResource(R.drawable.ic_clock), "Shift times")
                    }
                    IconButton(onClick = { nav.navigate("groupEdit/$groupId") }) {
                        Icon(Icons.Default.Edit, "Edit group")
                    }
                    Box(Modifier.padding(end = 8.dp)) {
                        DgSwitch(checked = group.enabled, label = "${group.name} on or off") { on ->
                            if (on) requestNotif()
                            vm.setGroupEnabled(groupId, on)
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { nav.navigate("alarmEdit/$groupId/0") },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                shape = CircleShape
            ) { Icon(painterResource(R.drawable.ic_add), "Add alarm") }
        }
    ) { pad ->
        if (alarms.isEmpty()) {
            Column(Modifier.fillMaxSize().padding(pad).padding(horizontal = 20.dp)) {
                if (hasTodayShift) TodayShiftBanner(group.shiftMinutes) { vm.shiftGroupToday(groupId, 0) }
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    EmptyState(Icons.Default.Notifications, "No alarms yet", "Tap + to put the first alarm in this group.")
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(pad),
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 96.dp)
            ) {
                item(key = "days") {
                    Column(Modifier.fillMaxWidth().hairline().padding(bottom = 12.dp)) {
                        DayDots(group.daysMask, if (group.enabled) silenced else 0)
                        if (group.enabled && silenced != 0) {
                            Text(
                                "Silenced on ${Fmt.days(silenced)} by an exclusive day",
                                color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(top = 6.dp)
                            )
                        }
                        if (hasTodayShift) {
                            TodayShiftBanner(group.shiftMinutes) { vm.shiftGroupToday(groupId, 0) }
                        }
                    }
                }
                items(alarms, key = { it.id }) { a ->
                    AlarmRow(
                        modifier = Modifier.animateItem(),
                        a = a, group = group, is24 = is24,
                        isNext = a.id == nextId,
                        isDuplicate = a.id in duplicates,
                        nowState = nowState, silenced = silenced,
                        todayOverride = activeOverride,
                        onToggle = { vm.setAlarmEnabled(a.id, it) },
                        onSkip = { vm.setSkipNext(a, it) },
                        onEdit = { nav.navigate("alarmEdit/$groupId/${a.id}") },
                        onDelete = {
                            vm.deleteAlarm(a)
                            undo.offer("Alarm moved to trash", { vm.restoreAlarm(a.id) })
                        }
                    )
                }
            }
        }
    }

    if (showShift) {
        ShiftGroupSheet(
            group = group,
            onDismiss = { showShift = false },
            onShiftToday = { delta -> vm.shiftGroupToday(groupId, delta) },
            onShiftPermanent = { delta -> vm.shiftGroupPermanent(groupId, delta) },
            onClearToday = { vm.shiftGroupToday(groupId, 0) }
        )
    }
}

@Composable
private fun TodayShiftBanner(shiftMinutes: Int, onClear: () -> Unit) {
    val sign = if (shiftMinutes > 0) "+" else ""
    Row(
        Modifier.fillMaxWidth().padding(top = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            "Today's times shifted $sign$shiftMinutes min",
            color = MaterialTheme.colorScheme.primary,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.weight(1f)
        )
        TextButton(onClick = onClear, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)) {
            Text("Clear")
        }
    }
}

@Composable
private fun AlarmRow(
    modifier: Modifier = Modifier,
    a: AlarmEntity,
    group: GroupEntity,
    is24: Boolean,
    isNext: Boolean,
    isDuplicate: Boolean,
    nowState: State<java.time.LocalDateTime>,
    silenced: Int,
    todayOverride: Pair<java.time.LocalDate, Long>?,
    onToggle: (Boolean) -> Unit,
    onSkip: (Boolean) -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val ctx = LocalContext.current
    var expanded by remember { mutableStateOf(false) }
    val muted = MaterialTheme.colorScheme.onSurfaceVariant

    Column(
        modifier
            .fillMaxWidth()
            .clickable(onClickLabel = if (expanded) "Hide details" else "Show details") { expanded = !expanded }
            .hairline()
            .alpha(if (group.enabled && a.enabled) 1f else 0.6f)
            .padding(vertical = 12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f)) {
                Row {
                    TimeText(
                        Fmt.time(a.hour, a.minute, is24), size = 34.sp,
                        color = if (isNext) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onBackground
                    )
                    if (a.nextDay) Text("  +1 day", style = MaterialTheme.typography.bodySmall, color = muted)
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        a.label.ifBlank { "Alarm" },
                        style = MaterialTheme.typography.titleMedium, color = muted,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (isNext) Pill("Next", MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.onPrimary)
                    if (isDuplicate) Pill("Duplicate", DgColors.Raised, DgColors.Warn)
                }
            }
            DgSwitch(checked = a.enabled, label = "${a.label.ifBlank { "Alarm" }} at ${Fmt.time(a.hour, a.minute, is24)}", onChange = onToggle)
        }
        if (!group.enabled) {
            Text("Group is off", style = MaterialTheme.typography.bodySmall, color = muted)
        }
        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically(tween(160)) + fadeIn(tween(160)),
            exit = shrinkVertically(tween(120)) + fadeOut(tween(100))
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.padding(top = 10.dp)) {
                val sound = soundTitle(
                    ctx, a.soundUri ?: group.soundUri,
                    "Default alarm sound"
                ) + if (a.soundUri == null) " (from group)" else ""
                val vib = if (a.vibration == null) "${Fmt.vib(group.vibration)} (from group)" else Fmt.vib(a.vibration)
                val next = if (group.enabled && a.enabled) Schedule.nextTrigger(group, a, nowState.value, silenced, todayOverride) else null
                val repeats = when (a.recurrence) {
                    REC_CUSTOM -> Fmt.days(a.customDaysMask)
                    REC_ONCE -> "Once, ${Fmt.date(a.oneTimeEpochDay)}"
                    else -> "Group days"
                }
                DetailRow("Sound", sound)
                DetailRow("Vibration", vib)
                DetailRow("Repeats", repeats)
                DetailRow("Snooze", "${a.snoozeMinutes} min")
                DetailRow("Next ring", next?.let { Fmt.dateTime(it, is24) } ?: "Not scheduled")
                val skipped = a.skipTrigger != null && a.skipTrigger > nowState.value.atZone(java.time.ZoneId.systemDefault()).toEpochSecond()
                if (skipped) DetailRow("Status", "Next ring skipped", MaterialTheme.colorScheme.error)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (group.enabled && a.enabled) TextButton(onClick = { onSkip(!skipped) }) {
                        Text(if (skipped) "Undo skip" else "Skip next")
                    }
                    TextButton(onClick = onEdit) {
                        Icon(Icons.Default.Edit, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Edit")
                    }
                    TextButton(
                        onClick = onDelete,
                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                    ) {
                        Icon(Icons.Default.Delete, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Delete")
                    }
                }
            }
        }
    }
}
