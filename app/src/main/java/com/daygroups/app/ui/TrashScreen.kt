@file:OptIn(ExperimentalMaterial3Api::class)

package com.daygroups.app.ui

import android.text.format.DateFormat
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.daygroups.app.Repo
import com.daygroups.app.util.Fmt

@Composable
fun TrashScreen(vm: MainViewModel, nav: NavController) {
    val groups by vm.trashedGroups.collectAsStateWithLifecycle()
    val trashedAlarms by vm.trashedAlarms.collectAsStateWithLifecycle()
    val live by vm.groups.collectAsStateWithLifecycle()
    val ctx = LocalContext.current
    val is24 = remember { DateFormat.is24HourFormat(ctx) }
    // Alarms trashed together with their group are restored with the group, so list only loose ones.
    val loose = remember(trashedAlarms, live) {
        val names = live.orEmpty().associate { it.id to it.name }
        trashedAlarms.filter { it.groupId in names }.map { it to names.getValue(it.groupId) }
    }
    var confirmEmpty by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Trash", modifier = Modifier.semantics { heading() }) },
                navigationIcon = {
                    IconButton(onClick = { nav.popBackStack() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
                },
                actions = {
                    if (groups.isNotEmpty() || loose.isNotEmpty()) {
                        TextButton(onClick = { confirmEmpty = true }) {
                            Text("Empty", color = MaterialTheme.colorScheme.error)
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
            )
        }
    ) { pad ->
        if (groups.isEmpty() && loose.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(pad), contentAlignment = Alignment.Center) {
                EmptyState(Icons.Default.Delete, "Trash is empty", "Deleted groups and alarms stay here for ${Repo.TRASH_DAYS} days.")
            }
        } else {
            LazyColumn(
                Modifier.fillMaxSize().padding(pad),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp)
            ) {
                item {
                    Text(
                        "Items are deleted for good after ${Repo.TRASH_DAYS} days. Restored groups come back switched off.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.fillMaxWidth().hairline().padding(bottom = 12.dp)
                    )
                }
                items(groups, key = { "g${it.id}" }) { g ->
                    val n = trashedAlarms.count { it.groupId == g.id && it.deletedAt == g.deletedAt }
                    TrashRow(
                        title = g.name, sub = "Group · $n alarm${if (n == 1) "" else "s"} · ${Fmt.days(g.daysMask)}",
                        onRestore = { vm.restoreGroup(g.id) }, onForever = { vm.deleteForever(g, null) }
                    )
                }
                items(loose, key = { "a${it.first.id}" }) { (a, groupName) ->
                    TrashRow(
                        title = "${Fmt.time(a.hour, a.minute, is24)}  ${a.label.ifBlank { "Alarm" }}",
                        sub = "Alarm · $groupName",
                        onRestore = { vm.restoreAlarm(a.id) }, onForever = { vm.deleteForever(null, a) }
                    )
                }
            }
        }
    }

    if (confirmEmpty) LedgerConfirm(
        title = "Empty trash?",
        body = "Everything in the trash is deleted permanently. This cannot be undone.",
        action = "Delete forever",
        destructive = true,
        onDismiss = { confirmEmpty = false },
        onConfirm = { vm.emptyTrash(); confirmEmpty = false }
    )
}

@Composable
private fun TrashRow(title: String, sub: String, onRestore: () -> Unit, onForever: () -> Unit) {
    Column(Modifier.fillMaxWidth().hairline().padding(vertical = 12.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onClick = onRestore) { Text("Restore") }
            TextButton(onClick = onForever) { Text("Delete forever", color = MaterialTheme.colorScheme.error) }
        }
    }
}
