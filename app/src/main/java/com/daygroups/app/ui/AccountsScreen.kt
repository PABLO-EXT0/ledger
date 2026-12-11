@file:OptIn(ExperimentalMaterial3Api::class)

package com.daygroups.app.ui

import androidx.compose.foundation.background
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.ui.semantics.contentDescription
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.daygroups.app.R
import com.daygroups.app.data.AccountEntity
import com.daygroups.app.domain.Budget
import com.daygroups.app.domain.Money
import com.daygroups.app.ui.theme.DgColors
import com.daygroups.app.util.Fmt

/** Manage budget accounts: add, rename, toggle investment tracking, reorder, archive, and restore. */
@Composable
fun AccountsScreen(vm: BudgetViewModel, nav: NavController) {
    val data by vm.data.collectAsStateWithLifecycle()
    var sheet by remember { mutableStateOf<AccountSheetState?>(null) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Accounts", modifier = Modifier.semantics { heading() }) },
                navigationIcon = {
                    IconButton(onClick = { nav.popBackStack() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { sheet = AccountSheetState(null) },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                shape = CircleShape
            ) { Icon(painterResource(R.drawable.ic_add), "Add account") }
        }
    ) { pad ->
        val d = data ?: return@Scaffold
        val money = remember(d.entries, d.accounts) { Budget.accountMap(d.entries, d.accounts) }
        val active = remember(d.accounts) { d.accounts.filter { !it.archived } }
        val archived = remember(d.accounts) { d.accounts.filter { it.archived } }

        LazyColumn(
            Modifier.fillMaxSize().padding(pad),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 96.dp)
        ) {
            itemsIndexed(active, key = { _, acc -> acc.id }) { idx, acc ->
                val m = money[acc.id] ?: Money(0L, 0L)
                val sub = listOfNotNull(
                    if (acc.tracksInvest) "Tracks investments" else null,
                    if (m.invested > 0) "Invested ${Fmt.money(m.invested)}" else null
                ).joinToString(" · ")
                RuledRow(onClick = { sheet = AccountSheetState(acc) }, onClickLabel = "Edit ${acc.name}") {
                    Column(Modifier.weight(1f)) {
                        Text(acc.name)
                        if (sub.isNotEmpty()) Text(sub, style = MaterialTheme.typography.bodySmall, color = DgColors.Muted)
                    }
                    Text(
                        Fmt.money(m.balance),
                        color = if (m.balance < 0) DgColors.Error else DgColors.Text,
                        style = MaterialTheme.typography.titleLarge.copy(fontSize = 18.sp)
                    )
                    Row {
                        IconButton(
                            onClick = { vm.moveAccount(acc.id, up = true) },
                            enabled = idx > 0
                        ) {
                            Icon(
                                painterResource(R.drawable.ic_up),
                                "Move ${acc.name} up",
                                tint = if (idx > 0) DgColors.Secondary else DgColors.Track
                            )
                        }
                        IconButton(
                            onClick = { vm.moveAccount(acc.id, up = false) },
                            enabled = idx < active.lastIndex
                        ) {
                            Icon(
                                painterResource(R.drawable.ic_down),
                                "Move ${acc.name} down",
                                tint = if (idx < active.lastIndex) DgColors.Secondary else DgColors.Track
                            )
                        }
                    }
                }
            }
            if (archived.isNotEmpty()) {
                item { SectionTitle("Archived") }
                itemsIndexed(archived, key = { _, acc -> acc.id }) { _, acc ->
                    val m = money[acc.id] ?: Money(0L, 0L)
                    RuledRow {
                        Column(Modifier.weight(1f)) {
                            Text(acc.name, color = DgColors.Secondary)
                            Text(
                                Fmt.money(m.balance),
                                style = MaterialTheme.typography.bodySmall,
                                color = DgColors.Muted
                            )
                        }
                        TextButton(onClick = { vm.setAccountArchived(acc.id, false) }) { Text("Restore") }
                    }
                }
            }
        }
    }

    val activeCount = data?.accounts?.count { !it.archived } ?: 0
    sheet?.let { s ->
        AccountSheet(
            existing = s.account,
            canArchive = activeCount > 1,
            onDismiss = { sheet = null },
            onSave = { name, tracksInvest, startingBalance ->
                val acc = s.account
                if (acc == null) vm.addAccount(name, tracksInvest, startingBalance)
                else vm.updateAccount(acc.id, name, tracksInvest)
                sheet = null
            },
            onArchive = { id ->
                vm.setAccountArchived(id, true)
                sheet = null
            }
        )
    }
}

private data class AccountSheetState(val account: AccountEntity?)

@Composable
private fun AccountSheet(
    existing: AccountEntity?,
    canArchive: Boolean,
    onDismiss: () -> Unit,
    onSave: (name: String, tracksInvest: Boolean, startingBalance: Int) -> Unit,
    onArchive: (Int) -> Unit
) {
    val isNew = existing == null
    var name by remember(existing?.id) { mutableStateOf(existing?.name.orEmpty()) }
    var tracksInvest by remember(existing?.id) { mutableStateOf(existing?.tracksInvest ?: false) }
    var starting by remember(existing?.id) { mutableStateOf("") }
    var negative by remember(existing?.id) { mutableStateOf(false) }

    LedgerSheet(if (isNew) "Add account" else "Edit account", onDismiss) {
        LedgerField(name, "Name", { name = it.take(30) })
        Row(
            Modifier.fillMaxWidth().padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text("Tracks investments", style = MaterialTheme.typography.titleSmall)
                Text(
                    "Enables Invest and Withdraw on this account.",
                    style = MaterialTheme.typography.bodySmall,
                    color = DgColors.Muted
                )
            }
            DgSwitch(tracksInvest, "Tracks investments") { tracksInvest = it }
        }
        if (isNew) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    Modifier
                        .clickable(role = Role.Button) { negative = !negative }
                        .semantics { contentDescription = "Amount sign"; stateDescription = if (negative) "Negative, minus" else "Positive, plus" }
                        .minimumInteractiveComponentSize()
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(if (negative) DgColors.ErrorDim else DgColors.SageDim)
                        .border(1.dp, if (negative) DgColors.Error else DgColors.Sage, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        if (negative) "−" else "+",
                        color = if (negative) DgColors.Error else DgColors.Sage,
                        style = MaterialTheme.typography.titleLarge
                    )
                }
                Box(Modifier.weight(1f)) {
                    LedgerNumberField(starting, "Starting balance (optional)", 9) { starting = it }
                }
            }
        }
        if (existing != null) {
            TextButton(
                onClick = { onArchive(existing.id) },
                enabled = canArchive,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    if (canArchive) "Archive account" else "Cannot archive the last account",
                    color = if (canArchive) MaterialTheme.colorScheme.error else DgColors.Muted
                )
            }
        }
        PrimaryButton("Save", enabled = name.isNotBlank()) {
            val raw = starting.toIntOrNull() ?: 0
            onSave(name, tracksInvest, if (negative) -raw else raw)
        }
    }
}
