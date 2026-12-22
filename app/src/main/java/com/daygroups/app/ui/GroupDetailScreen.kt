@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.daygroups.app.ui

import android.text.format.DateFormat
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavController
import com.daygroups.app.R
import com.daygroups.app.Repo
import com.daygroups.app.data.AlarmEntity
import com.daygroups.app.data.GroupEntity
import com.daygroups.app.data.REC_CUSTOM
import com.daygroups.app.data.REC_ONCE
import com.daygroups.app.domain.Schedule
import com.daygroups.app.ui.theme.DgColors
import com.daygroups.app.ui.theme.Inverted
import com.daygroups.app.util.Fmt
import kotlinx.coroutines.launch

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
    var showInfo by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }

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

    Page(
        title = group.name,
        onClose = { nav.popBackStack() },
        actions = {
            Box {
                IconButton(onClick = { menu = true }) {
                    Icon(Icons.Default.MoreVert, "More options for ${group.name}")
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text("Edit group") }, onClick = { menu = false; nav.navigate("groupEdit/$groupId") })
                    DropdownMenuItem(text = { Text("Shift times") }, onClick = { menu = false; showShift = true })
                    if (group.enabled) DropdownMenuItem(text = { Text("Skip today") }, onClick = {
                        menu = false
                        // The view model's scope, so that undo still works after leaving this screen.
                        vm.viewModelScope.launch {
                            val prev = Repo.skipGroupToday(groupId)
                            undo.offer(
                                "Skipped today's remaining alarms of \"${group.name}\"",
                                { vm.viewModelScope.launch { Repo.restoreSkips(prev) } }
                            )
                        }
                    })
                    DropdownMenuItem(text = { Text("Duplicate group") }, onClick = { menu = false; vm.duplicateGroup(groupId) })
                    DropdownMenuItem(text = { Text("Info") }, onClick = { menu = false; showInfo = true })
                    DropdownMenuItem(
                        text = { Text("Delete", color = MaterialTheme.colorScheme.error) },
                        onClick = {
                            menu = false
                            vm.deleteGroup(group)
                            undo.offer("Moved \"${group.name}\" to trash", { vm.restoreGroup(groupId, group) })
                        }
                    )
                }
            }
        }
    ) {
        LazyColumn(
            Modifier.fillMaxWidth().weight(1f),
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 6.dp, bottom = 28.dp)
        ) {
            item(key = "top") {
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    PowerSlab(group.name, group.enabled) { on ->
                        if (on) requestNotif()
                        vm.setGroupEnabled(groupId, on)
                    }
                    DayDots(group.daysMask, if (group.enabled) silenced else 0)
                    if (group.enabled && silenced != 0) {
                        Text(
                            "Silenced on ${Fmt.days(silenced)} by an exclusive day",
                            color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall
                        )
                    }
                    if (hasTodayShift) TodayShiftBanner(group.shiftMinutes) { vm.shiftGroupToday(groupId, 0) }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        WideButton({ showShift = true }, Modifier.weight(1.15f)) { Text("Shift times", maxLines = 1) }
                        WideButton({ nav.navigate("groupEdit/$groupId") }, Modifier.weight(0.75f)) { Text("Edit", maxLines = 1) }
                        WideButton({ nav.navigate("alarmEdit/$groupId/0") }, Modifier.weight(1.3f), primary = true) {
                            Icon(painterResource(R.drawable.ic_add), null, Modifier.size(20.dp))
                            Text("New alarm", maxLines = 1)
                        }
                    }
                }
            }
            if (alarms.isEmpty()) item(key = "empty") {
                EmptyState(Icons.Default.Notifications, "No alarms yet", "Tap New alarm to put the first one in this group.")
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

    if (showInfo) GroupInfoSheet(vm, group, alarms.size, hasTodayShift) { showInfo = false }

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

/** The whole group as one big switch: filled while it is on. */
@Composable
private fun PowerSlab(name: String, on: Boolean, onToggle: (Boolean) -> Unit) {
    val haptic = LocalHapticFeedback.current
    Inverted(on) {
        Row(
            Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium)
                .then(
                    if (on) Modifier.background(DgColors.Background)
                    else Modifier.border(3.dp, DgColors.Tint, MaterialTheme.shapes.medium)
                )
                .toggleable(on, role = Role.Switch) {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onToggle(it)
                }
                .semantics { contentDescription = "$name on or off" }
                .heightIn(min = 72.dp).padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(if (on) "On" else "Off", Modifier.weight(1f).clearAndSetSemantics { }, style = MaterialTheme.typography.titleLarge)
            DgSwitch(checked = on, label = name, onChange = null)
        }
    }
}

@Composable
private fun TodayShiftBanner(shiftMinutes: Int, onClear: () -> Unit) {
    val sign = if (shiftMinutes > 0) "+" else ""
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            "Today's times shifted $sign$shiftMinutes min",
            color = DgColors.Warn,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.weight(1f)
        )
        MiniButton(onClick = onClear) { Text("Clear") }
    }
}

@Composable
private fun GroupInfoSheet(
    vm: MainViewModel, group: GroupEntity, count: Int, hasTodayShift: Boolean, onDismiss: () -> Unit
) {
    val ctx = LocalContext.current
    val home by vm.home.collectAsStateWithLifecycle()
    val ui = home?.groups?.firstOrNull { it.group.id == group.id }
    val sound = remember(group.soundUri) { soundTitle(ctx, group.soundUri, "Default alarm sound") }
    LedgerSheet(
        title = group.name,
        onDismiss = onDismiss,
        trailing = { MiniButton(onClick = onDismiss) { Text("Close") } }
    ) {
        if (group.description.isNotBlank()) DetailRow("Description", group.description)
        DetailRow("Repeats", Fmt.days(group.daysMask))
        DetailRow("Window", Fmt.window(group))
        DetailRow("Sound", sound)
        DetailRow("Vibration", Fmt.vib(group.vibration))
        DetailRow("Alarms", "$count")
        DetailRow("Status", if (group.enabled) "On" else "Off")
        if (hasTodayShift) {
            val sign = if (group.shiftMinutes > 0) "+" else ""
            DetailRow("Today's shift", "$sign${group.shiftMinutes} min", MaterialTheme.colorScheme.primary)
        }
        if (ui?.isTodayOverride == true) DetailRow("Today", "Today-only preset override", MaterialTheme.colorScheme.primary)
        ui?.overriddenTodayBy?.let { DetailRow("Today", "Overridden by $it", DgColors.Secondary) }
        ui?.silencedBy?.let { DetailRow("Silenced", it, MaterialTheme.colorScheme.error) }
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

    val name = a.label.ifBlank { "Alarm" }
    val line = DgColors.Text

    Column(
        modifier
            .fillMaxWidth()
            .clickable(onClickLabel = if (expanded) "Hide details" else "Show details") { expanded = !expanded }
            .hairline()
            .alpha(if (group.enabled && a.enabled) 1f else 0.7f)
            .padding(vertical = 12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f)) {
                Row {
                    TimeText(
                        Fmt.time(a.hour, a.minute, is24), size = 40.sp,
                        modifier = if (a.enabled) Modifier else Modifier.drawWithContent {
                            drawContent()
                            drawLine(line, Offset(0f, size.height / 2), Offset(size.width, size.height / 2), 3.dp.toPx())
                        }
                    )
                    if (a.nextDay) Text("  +1 day", style = MaterialTheme.typography.bodySmall, color = muted)
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        name,
                        style = MaterialTheme.typography.titleMedium, color = muted,
                        textDecoration = if (a.enabled) null else TextDecoration.LineThrough,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (isNext) Pill("Next", MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.onPrimary)
                    if (isDuplicate) Pill("Duplicate", DgColors.Tint, DgColors.Warn)
                }
            }
            DgSwitch(checked = a.enabled, label = "$name at ${Fmt.time(a.hour, a.minute, is24)}", onChange = onToggle)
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
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (group.enabled && a.enabled) MiniButton(onClick = { onSkip(!skipped) }) {
                        Text(if (skipped) "Undo skip" else "Skip next")
                    }
                    MiniButton(onClick = onEdit) { Text("Edit") }
                    MiniButton(onClick = onDelete) { Text("Delete", color = MaterialTheme.colorScheme.error) }
                }
            }
        }
    }
}
