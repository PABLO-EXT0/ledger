@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.daygroups.app.ui

import com.daygroups.app.ui.theme.Look
import androidx.compose.ui.semantics.selected
import android.net.Uri
import android.provider.Settings
import android.text.format.DateFormat
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.daygroups.app.Repo
import com.daygroups.app.alarm.AlarmScheduler
import com.daygroups.app.alarm.AutoBackup
import com.daygroups.app.domain.Backups
import com.daygroups.app.domain.Budget
import com.daygroups.app.domain.Routine
import com.daygroups.app.ui.theme.DgColors
import com.daygroups.app.util.Fmt
import com.daygroups.app.util.Perms
import com.daygroups.app.util.Updater
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(vm: MainViewModel, routine: RoutineViewModel, nav: NavController) {
    val ctx = LocalContext.current
    val exclusive by vm.exclusiveDays.collectAsStateWithLifecycle()
    val toast = { m: String -> Toast.makeText(ctx, m, Toast.LENGTH_LONG).show() }
    val scope = rememberCoroutineScope()
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { u ->
        if (u != null) vm.exportTo(u, toast)
    }
    var pendingImport by remember { mutableStateOf<Uri?>(null) }
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u ->
        if (u != null) vm.checkImportConflict(u) { conflict ->
            if (conflict) pendingImport = u else vm.importFrom(u, false, toast)
        }
    }
    val csvExport = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { u ->
        if (u != null) vm.exportCsvTo(u, toast)
    }
    var csvPreview by remember { mutableStateOf<Pair<String, com.daygroups.app.domain.Csv.Plan>?>(null) }
    val csvImporter = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u ->
        if (u != null) vm.previewCsv(u) { text, plan, err ->
            if (text != null && plan != null) csvPreview = text to plan else toast(err)
        }
    }
    var tick by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { tick++ }
    val ok = remember(tick) { listOf(Perms.notifications(ctx), Perms.exact(ctx), Perms.fullScreen(ctx), Perms.battery(ctx)) }

    Page("Settings", { nav.popBackStack() }) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            SettingsSection("Look") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(Look.SAND, Look.CLASSIC).forEach { look ->
                        WideButton(
                            { Look.set(ctx, look) },
                            Modifier.weight(1f).semantics { selected = Look.now == look }, primary = Look.now == look
                        ) { Text(look.title) }
                    }
                }
            }
            SettingsSection("Exclusive days") {
                Text(
                    "On the days you pick, only one group rings: the one you switched on last. Any other group " +
                        "that runs that day is silenced for that day only and keeps ringing on its other days.",
                    style = MaterialTheme.typography.bodySmall, color = DgColors.Secondary
                )
                CompactDayRow(exclusive) { vm.setExclusiveDays(it) }
            }

            var currency by remember { mutableStateOf(Fmt.currency) }
            SettingsSection("Currency") {
                Text(
                    "Only the label changes. Amounts are not converted.",
                    style = MaterialTheme.typography.bodySmall, color = DgColors.Secondary
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Fmt.CURRENCIES.forEach { c ->
                        Chip(
                            selected = c == currency,
                            onClick = { currency = c; Repo.setCurrency(c) },
                            label = { Text(c) }
                        )
                    }
                }
            }

            ReminderSection(routine)

            SettingsSection("Backup and trash") {
                Text(
                    "Export saves groups, alarms, your routine, your budget and your settings to a file. Import adds the groups and products you do not have yet; next to groups already here they arrive switched off. Budget entries are restored only if this phone has none, salary and bill reminders only if it has none, and settings only on a phone with no data yet.",
                    style = MaterialTheme.typography.bodySmall, color = DgColors.Secondary
                )
                Column {
                    NavRow("Export backup") { export.launch("ledger-backup.json") }
                    NavRow("Import backup") { importer.launch(arrayOf("*/*")) }
                    NavRow("Trash") { nav.navigate("trash") }
                }
                Text(
                    "CSV saves your budget transactions as a spreadsheet file, with accounts and categories by name. Importing a CSV only adds transactions: it shows what it found first, skips lines already in your log, and changes nothing if any line is wrong.",
                    style = MaterialTheme.typography.bodySmall, color = DgColors.Secondary
                )
                Column {
                    NavRow("Export transactions (CSV)") { csvExport.launch("ledger-transactions.csv") }
                    NavRow("Import transactions (CSV)") { csvImporter.launch(arrayOf("text/*", "application/csv", "application/vnd.ms-excel", "*/*")) }
                }
                AutoBackupRows(vm, tick, toast) { tick++ }
            }

            SettingsSection("Updates") {
                Text(
                    "Ledger checks GitHub for a newer release when it opens, at most once a day, and asks before installing. Nothing is sent except the request for the version file and the download.",
                    style = MaterialTheme.typography.bodySmall, color = DgColors.Secondary
                )
                NavRow("Check for updates") { scope.launch { toast(Updater.check(ctx)) } }
            }

            SettingsSection("Reliability checklist") {
                Column {
                    PermRow("Notifications", "Needed for the lock-screen alarm, Snooze and Dismiss.", ok[0]) { Perms.notificationSettings(ctx) }
                    PermRow("Exact alarms", "Lets alarms fire on the exact minute.", ok[1]) { Perms.exactSettings(ctx) }
                    PermRow("Full-screen alarm", "Lets the alarm screen appear over the lock screen.", ok[2]) { Perms.fullScreenSettings(ctx) }
                    PermRow("Battery optimization", "Set to unrestricted so the phone does not kill alarms.", ok[3]) { Perms.batterySettings(ctx) }
                }
            }

            SettingsSection("Oppo / Realme / Xiaomi / Vivo / Huawei") {
                Text(
                    "These phones also need Auto-start enabled. This opens it if your phone allows it, otherwise this app's settings page.",
                    style = MaterialTheme.typography.bodySmall, color = DgColors.Secondary
                )
                Column {
                    NavRow("Auto-start settings") { Perms.autostart(ctx) }
                    NavRow("App settings") { Perms.appDetails(ctx) }
                    NavRow("Help & reliability") { nav.navigate("help") }
                }
            }

            PrimaryButton("Ring a test alarm in 1 minute") {
                AlarmScheduler.scheduleAt(ctx, Repo.TEST_ID, System.currentTimeMillis() + 60_000L)
                Toast.makeText(ctx, "Test alarm in 1 minute. Lock your phone and wait.", Toast.LENGTH_LONG).show()
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    csvPreview?.let { (text, plan) ->
        LedgerSheet("Import transactions", { csvPreview = null }) {
            val body = when {
                plan.fileError != null -> plan.fileError
                else -> buildString {
                    append("${plan.toAdd.size} new transaction${if (plan.toAdd.size == 1) "" else "s"} to add")
                    append("\n${plan.duplicates} already in your log (skipped)")
                    if (plan.newCategories.isNotEmpty()) append("\nNew categories: ${plan.newCategories.joinToString(", ")}")
                    append("\n${plan.rejected.size} rejected line${if (plan.rejected.size == 1) "" else "s"}")
                    plan.rejected.take(8).forEach { append("\n  Line ${it.row}: ${it.reason}") }
                    if (plan.rejected.size > 8) append("\n  and ${plan.rejected.size - 8} more")
                    if (plan.rejected.isNotEmpty()) append("\nFix these lines and import again. Nothing has been changed.")
                    else if (plan.toAdd.isEmpty()) append("\nNothing to add.")
                    else append("\nNothing is deleted. Apply adds these transactions.")
                }
            }
            Text(body, style = MaterialTheme.typography.bodyMedium)
            if (plan.canApply) {
                PrimaryButton("Add ${plan.toAdd.size} transaction${if (plan.toAdd.size == 1) "" else "s"}") {
                    csvPreview = null
                    vm.applyCsv(text, toast)
                }
            }
            MiniButton(onClick = { csvPreview = null }, modifier = Modifier.fillMaxWidth()) {
                Text(if (plan.canApply) "Cancel" else "Close")
            }
        }
    }

    pendingImport?.let { uri ->
        LedgerSheet("Budget already has entries", { pendingImport = null }) {
            Text(
                "This backup also has budget entries. Keep your current budget (groups and products still import), or replace your budget with the backup?",
                style = MaterialTheme.typography.bodyMedium
            )
            PrimaryButton("Replace with backup") {
                pendingImport = null
                vm.importFrom(uri, replaceBudget = true, toast)
            }
            WideButton(
                onClick = {
                    pendingImport = null
                    vm.importFrom(uri, replaceBudget = false, toast)
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Keep current") }
            MiniButton(
                onClick = { pendingImport = null },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Cancel") }
        }
    }
}

/** [version] is bumped on resume and after each change, because preferences are not observable. */
@Composable
private fun AutoBackupRows(vm: MainViewModel, version: Int, toast: (String) -> Unit, changed: () -> Unit) {
    val ctx = LocalContext.current
    val requestNotif = rememberNotifRequester()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { u ->
        if (u != null) vm.chooseBackupFolder(u) { toast(it); changed() }
    }
    val folder = remember(version) { Repo.backupFolder }
    val last = remember(version) { AutoBackup.lastSuccess() }
    val failing = remember(version) { Repo.backupFailingSince }
    Text(
        "Automatic backup writes this file to a folder you choose, every day around ${Backups.TIME / 60}:00, and keeps the newest " +
            "${Backups.KEEP}. The files are not encrypted, and they contain your money log.",
        style = MaterialTheme.typography.bodySmall, color = DgColors.Secondary
    )
    if (folder != null) Column {
        val id = Uri.decode(folder.substringAfterLast('/'))
        Text("Folder: ${id.substringAfter(':').ifEmpty { id }}")
        Text(
            if (last == null) "No backup saved yet" else "Last saved ${Fmt.date(last.toLocalDate().toEpochDay())}, " +
                Fmt.time(last.hour, last.minute, DateFormat.is24HourFormat(ctx)),
            style = MaterialTheme.typography.bodySmall, color = DgColors.Secondary
        )
        if (failing > 0) Text(
            "Failing since ${Fmt.date(failing)}: ${Repo.backupError}",
            style = MaterialTheme.typography.bodySmall, color = DgColors.Error
        )
    }
    Column {
        NavRow(if (folder == null) "Choose backup folder" else "Change backup folder") {
            requestNotif()
            picker.launch(null)
        }
        if (folder != null) {
            MiniButton(onClick = { vm.turnOffBackup(changed) }) { Text("Turn off") }
        }
    }
}

@Composable
private fun NavRow(title: String, onClick: () -> Unit) {
    RuledRow(onClick = onClick) {
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null)
    }
}

@Composable
private fun ReminderSection(vm: RoutineViewModel) {
    val ctx = LocalContext.current
    val is24 = remember { DateFormat.is24HourFormat(ctx) }
    val requestNotif = rememberNotifRequester()
    var version by remember { mutableIntStateOf(0) } // preferences are not observable
    var editing by remember { mutableStateOf<Int?>(null) }

    SettingsSection("Routine reminders") {
        Fmt.SLOT_NAMES.forEachIndexed { slot, name ->
            val on = remember(version) { Repo.reminderOn(slot) }
            val minutes = remember(version) { Repo.reminderTime(slot) }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(name, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                MiniButton(
                    onClick = { editing = slot },
                    modifier = Modifier.semantics { contentDescription = "$name reminder time ${Fmt.time(minutes / 60, minutes % 60, is24)}" }
                ) { Text(Fmt.time(minutes / 60, minutes % 60, is24)) }
                DgSwitch(on, "$name reminder") {
                    if (it) requestNotif()
                    vm.setReminder(slot, it, minutes)
                    version++
                }
            }
        }
        WideButton(modifier = Modifier.fillMaxWidth(), onClick = {
            if (!vm.testNotification()) {
                requestNotif()
                Toast.makeText(ctx, "Allow notifications for Ledger, then try again.", Toast.LENGTH_LONG).show()
            }
        }) { Text("Test notification") }
    }

    editing?.let { slot ->
        TimeSheet("${Fmt.SLOT_NAMES[slot]} reminder", Repo.reminderTime(slot), { editing = null }) { minutes ->
            vm.setReminder(slot, Repo.reminderOn(slot), minutes)
            version++
            editing = null
        }
    }
}

@Composable
private fun PermRow(title: String, desc: String, ok: Boolean, onFix: () -> Unit) {
    RuledRow {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(desc, style = MaterialTheme.typography.bodySmall)
        }
        if (ok) Text("OK", style = MaterialTheme.typography.labelLarge)
        else GoButton("Fix", onFix, description = "Fix $title")
    }
}
