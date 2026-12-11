@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.daygroups.app.ui

import android.text.format.DateFormat
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.daygroups.app.data.AlarmEntity
import com.daygroups.app.data.GroupEntity
import com.daygroups.app.data.REC_CUSTOM
import com.daygroups.app.data.REC_GROUP
import com.daygroups.app.data.REC_ONCE
import com.daygroups.app.data.VIB_OFF
import com.daygroups.app.data.VIB_ON
import com.daygroups.app.domain.Schedule
import com.daygroups.app.ui.theme.DgColors
import com.daygroups.app.util.Fmt

@Composable
fun AlarmEditScreen(vm: MainViewModel, nav: NavController, groupId: Long, alarmId: Long) {
    val group by produceState<GroupEntity?>(null, groupId) { value = vm.loadGroup(groupId) }
    val loaded by produceState<AlarmEntity?>(null, alarmId) {
        value = if (alarmId == 0L) AlarmEntity(groupId = groupId, hour = 7, minute = 0) else vm.loadAlarm(alarmId)
    }
    val requestNotif = rememberNotifRequester()
    val alarms by vm.alarms.collectAsStateWithLifecycle()
    var twin by remember { mutableStateOf<AlarmEntity?>(null) }
    val save = { a: AlarmEntity ->
        requestNotif()
        vm.saveAlarm(a) { nav.popBackStack() }
    }
    twin?.let { a ->
        LedgerConfirm(
            title = "Save anyway?",
            body = "This group already has an alarm with the same time and name.",
            action = "Save anyway",
            onDismiss = { twin = null },
            onConfirm = { twin = null; save(a) }
        )
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text(if (alarmId == 0L) "Add alarm" else "Edit alarm", modifier = Modifier.semantics { heading() }) },
                navigationIcon = {
                    IconButton(onClick = { nav.popBackStack() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
            )
        }
    ) { pad ->
        loaded?.let { initial ->
            AlarmForm(
                initial = initial,
                group = group,
                modifier = Modifier.padding(pad),
                onSave = { a -> if (alarms.any { Schedule.sameAlarm(a, it) }) twin = a else save(a) }
            )
        }
    }
}

@Composable
private fun AlarmForm(initial: AlarmEntity, group: GroupEntity?, modifier: Modifier, onSave: (AlarmEntity) -> Unit) {
    val ctx = LocalContext.current
    val is24 = remember { DateFormat.is24HourFormat(ctx) }
    var hour by remember { mutableIntStateOf(initial.hour) }
    var minute by remember { mutableIntStateOf(initial.minute) }
    var showTimePicker by remember { mutableStateOf(false) }
    var label by remember { mutableStateOf(initial.label) }
    var nextDay by remember { mutableStateOf(initial.nextDay) }
    var sound by remember { mutableStateOf(initial.soundUri) }
    var vib by remember { mutableStateOf(initial.vibration) }
    var snooze by remember { mutableIntStateOf(initial.snoozeMinutes) }
    var rec by remember { mutableIntStateOf(initial.recurrence) }
    var customDays by remember { mutableIntStateOf(initial.customDaysMask) }
    var onceDay by remember { mutableStateOf(initial.oneTimeEpochDay) }
    var pickDate by remember { mutableStateOf(false) }

    Column(
        modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        TimeCard(hour, minute, is24, group?.name) { showTimePicker = true }

        SettingsSection("Label") {
            OutlinedTextField(
                value = label, onValueChange = { label = it }, placeholder = { Text("What is this alarm for?") },
                singleLine = true, modifier = Modifier.fillMaxWidth()
            )
        }

        SettingsSection("Repeats") {
            val opts = listOf(REC_GROUP to "Group days", REC_CUSTOM to "Custom", REC_ONCE to "One-time")
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                opts.forEachIndexed { i, (v, l) ->
                    SegmentedButton(
                        selected = rec == v, onClick = { rec = v },
                        shape = SegmentedButtonDefaults.itemShape(i, opts.size),
                        label = { Text(l, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    )
                }
            }
            when (rec) {
                REC_GROUP -> Text(
                    group?.let { "Follows the group: ${Fmt.days(it.daysMask)}" } ?: "Follows the group's days",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                REC_CUSTOM -> {
                    CompactDayRow(customDays) { customDays = it }
                    if (customDays == 0) Text("Pick at least one day.", color = MaterialTheme.colorScheme.error)
                }
                else -> {
                    OutlinedButton(onClick = { pickDate = true }) {
                        Text(if (onceDay == null) "Pick a date" else Fmt.date(onceDay))
                    }
                    if (onceDay == null) Text("Pick the date it should ring.", color = MaterialTheme.colorScheme.error)
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Rings after midnight", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "Belongs to the day but rings on the next calendar day (e.g. a 12:30 AM bedtime).",
                        fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                DgSwitch(nextDay, "Rings after midnight") { nextDay = it }
            }
        }
        if (pickDate) DateDialog(onceDay, { pickDate = false }) { onceDay = it }

        SettingsSection("Sound and alerts") {
            SoundField(title = "Alarm sound", uri = sound, emptyLabel = "Use group sound", onChange = { sound = it })
            Text("Vibration", style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf<Pair<Int?, String>>(null to "Group default", VIB_ON to "On", VIB_OFF to "Off").forEach { (v, l) ->
                    FilterChip(selected = vib == v, onClick = { vib = v }, label = { Text(l) })
                }
            }
            Text("Snooze (minutes)", style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(5, 10, 15, 20, 30).forEach { m ->
                    FilterChip(selected = snooze == m, onClick = { snooze = m }, label = { Text("$m") })
                }
            }
        }

        val valid = (rec != REC_CUSTOM || customDays != 0) && (rec != REC_ONCE || onceDay != null)
        PrimaryButton("Save alarm", enabled = valid) {
            onSave(
                initial.copy(
                    hour = hour, minute = minute, label = label.trim(), nextDay = nextDay,
                    soundUri = sound, vibration = vib, snoozeMinutes = snooze,
                    recurrence = rec, customDaysMask = customDays, oneTimeEpochDay = onceDay
                )
            )
        }
        Spacer(Modifier.height(24.dp))
    }

    if (showTimePicker) {
        val state = rememberTimePickerState(initialHour = hour, initialMinute = minute, is24Hour = is24)
        LedgerSheet(title = "Set time", onDismiss = { showTimePicker = false }) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                TimePicker(state = state)
            }
            PrimaryButton("Set time") {
                hour = state.hour
                minute = state.minute
                showTimePicker = false
            }
        }
    }
}

/** Big time readout; tap to open the time picker sheet. */
@Composable
private fun TimeCard(hour: Int, minute: Int, is24: Boolean, groupName: String?, onOpenPicker: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clickable(onClickLabel = "Set time", onClick = onOpenPicker)
            .hairline()
            .padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        BigTime(Fmt.time(hour, minute, is24), Modifier.padding(8.dp))
        if (groupName != null) Text(groupName, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text("Tap the time to change it", style = MaterialTheme.typography.bodySmall, color = DgColors.Muted)
    }
}
