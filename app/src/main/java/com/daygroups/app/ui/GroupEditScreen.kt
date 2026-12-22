@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.daygroups.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.daygroups.app.data.GroupEntity
import com.daygroups.app.data.VIB_DEFAULT
import com.daygroups.app.data.VIB_OFF
import com.daygroups.app.data.VIB_ON
import com.daygroups.app.domain.Schedule
import com.daygroups.app.ui.theme.DgColors
import com.daygroups.app.util.Fmt
import java.time.LocalDate

@Composable
fun GroupEditScreen(vm: MainViewModel, nav: NavController, groupId: Long) {
    val loaded by produceState<GroupEntity?>(null, groupId) {
        value = if (groupId == 0L) GroupEntity(name = "", daysMask = 0) else vm.loadGroup(groupId)
    }
    Page(if (groupId == 0L) "New group" else "Edit group", { nav.popBackStack() }) {
        loaded?.let { initial ->
            GroupForm(
                initial = initial,
                onSave = { g -> vm.saveGroup(g) { nav.popBackStack() } }
            )
        }
    }
}

@Composable
private fun GroupForm(initial: GroupEntity, onSave: (GroupEntity) -> Unit) {
    var name by remember { mutableStateOf(initial.name) }
    var desc by remember { mutableStateOf(initial.description) }
    var mask by remember { mutableIntStateOf(initial.daysMask) }
    var always by remember { mutableStateOf(initial.alwaysActive) }
    var start by remember { mutableStateOf(initial.startEpochDay) }
    var end by remember { mutableStateOf(initial.endEpochDay) }
    var sound by remember { mutableStateOf(initial.soundUri) }
    var vib by remember { mutableIntStateOf(initial.vibration) }
    var pickStart by remember { mutableStateOf(false) }
    var pickEnd by remember { mutableStateOf(false) }

    val s = start
    val e = end
    val rangeOk = always || (s != null && e != null && e >= s)
    val canSave = name.isNotBlank() && mask != 0 && rangeOk

    Column(
        Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        SettingsSection("Name") {
            LedgerField(name, "Group name", { name = it })
            if (name.isBlank()) {
                Text("Enter a group name.", color = DgColors.Error, style = MaterialTheme.typography.bodySmall)
            }
            LedgerField(desc, "Description (optional)", { desc = it }, singleLine = false)
        }

        SettingsSection("Days") {
            CompactDayRow(mask) { mask = it }
            if (mask == 0) Text("Pick at least one day.", color = DgColors.Error)
        }

        SettingsSection("Schedule window") {
            Segments(listOf(true to "Always", false to "Between two dates"), always) {
                always = it
                if (!it) {
                    if (start == null) start = LocalDate.now().toEpochDay()
                    if (end == null) end = LocalDate.now().plusDays(30).toEpochDay()
                }
            }
            if (!always) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    WideButton(onClick = { pickStart = true }, modifier = Modifier.weight(1f)) {
                        Text("From ${Fmt.date(start)}", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    WideButton(onClick = { pickEnd = true }, modifier = Modifier.weight(1f)) {
                        Text("To ${Fmt.date(end)}", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                if (!rangeOk) Text("End date must be on or after the start date.", color = DgColors.Error)
            }
        }

        SettingsSection("Sound and vibration") {
            Text("Alarms in this group inherit these unless they override them.")
            SoundField(title = "Group alarm sound", uri = sound, emptyLabel = "Default alarm sound", onChange = { sound = it })
            Text("Vibration", style = MaterialTheme.typography.titleSmall)
            Segments(listOf(VIB_ON to "On", VIB_OFF to "Off", VIB_DEFAULT to "Default"), vib) { vib = it }
        }

        PrimaryButton("Save group", enabled = canSave) {
            onSave(
                initial.copy(
                    name = name.trim(), description = desc.trim(), alwaysActive = always,
                    startEpochDay = if (always) null else start, endEpochDay = if (always) null else end,
                    daysMask = mask, soundUri = sound, vibration = vib
                )
            )
        }
        Spacer(Modifier.height(24.dp))
    }

    if (pickStart) DateDialog(start, { pickStart = false }) { start = it }
    if (pickEnd) DateDialog(end, { pickEnd = false }) { end = it }
}
