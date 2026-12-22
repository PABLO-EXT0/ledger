@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.daygroups.app.ui

import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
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
import java.time.Instant
import java.time.ZoneId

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

    loaded?.let { initial ->
        AlarmForm(
            title = if (alarmId == 0L) "New alarm" else "Edit alarm", initial = initial, group = group,
            onClose = { nav.popBackStack() },
            onSave = { a -> if (alarms.any { Schedule.sameAlarm(a, it) }) twin = a else save(a) }
        )
    }
}

@Composable
private fun AlarmForm(
    title: String, initial: AlarmEntity, group: GroupEntity?, onClose: () -> Unit, onSave: (AlarmEntity) -> Unit
) {
    val time = rememberTimeInput(initial.hour * 60 + initial.minute)
    var label by rememberSaveable { mutableStateOf(initial.label) }
    var nextDay by rememberSaveable { mutableStateOf(initial.nextDay) }
    var sound by rememberSaveable { mutableStateOf(initial.soundUri) }
    var vib by rememberSaveable { mutableStateOf(initial.vibration) }
    var snooze by rememberSaveable { mutableIntStateOf(initial.snoozeMinutes) }
    var rec by rememberSaveable { mutableIntStateOf(initial.recurrence) }
    var customDays by rememberSaveable { mutableIntStateOf(initial.customDaysMask) }
    var onceDay by rememberSaveable { mutableStateOf(initial.oneTimeEpochDay) }
    var pickDate by remember { mutableStateOf(false) }
    val past = rec == REC_ONCE && onceDay?.let {
        Schedule.onceIsPast(it, time.hour, time.minute, nextDay, Instant.now(), ZoneId.systemDefault())
    } == true
    val valid = (rec != REC_CUSTOM || customDays != 0) && (rec != REC_ONCE || onceDay != null) && !past

    Page(
        title, onClose, closeIcon = Icons.Default.Close, closeLabel = "Close",
        foot = {
            // The keyboard for the label needs the room.
            if (!WindowInsets.isImeVisible) TimeKeys(time)
            Spacer(Modifier.height(8.dp))
            PrimaryButton("Save ${time.text}", enabled = valid) {
                onSave(
                    initial.copy(
                        hour = time.hour, minute = time.minute, label = label.trim(), nextDay = nextDay,
                        soundUri = sound, vibration = vib, snoozeMinutes = snooze,
                        recurrence = rec, customDaysMask = customDays, oneTimeEpochDay = onceDay
                    )
                )
            }
        }
    ) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 18.dp, end = 18.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            TypedTimeFigure(time)
            Text("Type it: 6 3 0 is 6:30." + (group?.let { " In ${it.name}." } ?: ""))
            LedgerField(label, "Label", { label = it }, placeholder = "What is this alarm for?")

            SettingsSection("Repeats") {
                Segments(listOf(REC_GROUP to "Group days", REC_CUSTOM to "Custom", REC_ONCE to "Once"), rec) { rec = it }
                when (rec) {
                    REC_GROUP -> Text(group?.let { "Follows the group: ${Fmt.days(it.daysMask)}" } ?: "Follows the group's days")
                    REC_CUSTOM -> {
                        CompactDayRow(customDays) { customDays = it }
                        if (customDays == 0) Text("Pick at least one day.", color = DgColors.Error)
                    }
                    else -> {
                        WideButton({ pickDate = true }, Modifier.fillMaxWidth()) { Text(if (onceDay == null) "Pick a date" else Fmt.date(onceDay)) }
                        if (onceDay == null) Text("Pick the date it should ring.", color = DgColors.Error)
                        if (past) Text("That time has already passed, so it would never ring.", color = DgColors.Error)
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).padding(end = 10.dp)) {
                        Text("Rings after midnight", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "Belongs to the day but rings on the next calendar day (e.g. a 12:30 AM bedtime).",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    DgSwitch(nextDay, "Rings after midnight") { nextDay = it }
                }
            }

            SettingsSection("Sound and alerts") {
                SoundField(title = "Alarm sound", uri = sound, emptyLabel = "Use group sound", onChange = { sound = it })
                Text("Vibration", style = MaterialTheme.typography.titleSmall)
                Segments(listOf<Pair<Int?, String>>(null to "Group default", VIB_ON to "On", VIB_OFF to "Off"), vib) { vib = it }
                Text("Snooze, in minutes", style = MaterialTheme.typography.titleSmall)
                Segments(listOf(5, 10, 15, 20, 30).map { it to "$it" }, snooze) { snooze = it }
            }
        }
    }
    if (pickDate) DateDialog(onceDay, { pickDate = false }) { onceDay = it }
}
