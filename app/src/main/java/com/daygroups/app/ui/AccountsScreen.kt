@file:OptIn(ExperimentalMaterial3Api::class)

package com.daygroups.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.daygroups.app.R
import com.daygroups.app.Repo
import com.daygroups.app.data.AccountEntity
import com.daygroups.app.domain.Budget
import com.daygroups.app.domain.Money
import com.daygroups.app.domain.Restore
import com.daygroups.app.ui.theme.DgColors
import com.daygroups.app.util.Fmt

/** Manage budget accounts: add, rename, toggle investment tracking, reorder, archive, and restore. */
@Composable
fun AccountsScreen(vm: BudgetViewModel, nav: NavController) {
    val data by vm.data.collectAsStateWithLifecycle()
    var sheet by remember { mutableStateOf<AccountSheetState?>(null) }

    Page("Accounts", { nav.popBackStack() }, actions = {
        GoButton("Add", { sheet = AccountSheetState(null) }, icon = R.drawable.ic_add, description = "Add account")
    }) {
        val d = data ?: return@Page
        val hidden = Repo.budgetHidden
        val money = remember(d.entries, d.accounts) { Budget.accountMap(d.entries, d.accounts) }
        val active = remember(d.accounts) { d.accounts.filter { !it.archived } }
        val archived = remember(d.accounts) { d.accounts.filter { it.archived } }

        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, bottom = 28.dp)
        ) {
            itemsIndexed(active, key = { _, acc -> acc.id }) { idx, acc ->
                val m = money[acc.id] ?: Money(0L, 0L)
                val sub = listOfNotNull(
                    if (acc.tracksInvest) "Tracks investments" else null,
                    if (m.invested > 0) "Invested ${Fmt.masked(Fmt.money(m.invested), hidden)}" else null
                ).joinToString(", ")
                RuledRow(onClick = { sheet = AccountSheetState(acc) }, onClickLabel = "Edit ${acc.name}") {
                    Column(Modifier.weight(1f)) {
                        Text(acc.name, style = MaterialTheme.typography.titleMedium)
                        if (sub.isNotEmpty()) Text(sub, Modifier.amountDesc(hidden, sub), style = MaterialTheme.typography.bodySmall)
                    }
                    val balance = Fmt.masked(Fmt.money(m.balance), hidden)
                    Text(
                        balance,
                        Modifier.amountDesc(hidden, balance),
                        color = if (m.balance < 0) DgColors.Error else DgColors.Text,
                        style = MaterialTheme.typography.titleMedium
                    )
                    Row {
                        IconButton(
                            onClick = { vm.moveAccount(acc.id, up = true) },
                            enabled = idx > 0
                        ) {
                            Icon(
                                painterResource(R.drawable.ic_up),
                                "Move ${acc.name} up"
                            )
                        }
                        IconButton(
                            onClick = { vm.moveAccount(acc.id, up = false) },
                            enabled = idx < active.lastIndex
                        ) {
                            Icon(
                                painterResource(R.drawable.ic_down),
                                "Move ${acc.name} down"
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
                            Text(acc.name, style = MaterialTheme.typography.titleMedium)
                            val balance = Fmt.masked(Fmt.money(m.balance), hidden)
                            Text(
                                balance,
                                Modifier.amountDesc(hidden, balance),
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        MiniButton(onClick = { vm.setAccountArchived(acc.id, false) }) { Text("Restore") }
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
            accounts = data?.accounts.orEmpty(),
            usedBy = data?.reminders.orEmpty().filter { it.account == s.account?.id }.map { it.name },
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
    accounts: List<AccountEntity>,
    /** Reminders that pay from or into this account. */
    usedBy: List<String>,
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
        val taken = name.trim() != existing?.name && Budget.nameTaken(name.take(30), accounts, existing?.id)
        if (taken) Text("Another account has that name.", color = DgColors.Error)
        Row(
            Modifier.fillMaxWidth().padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text("Tracks investments", style = MaterialTheme.typography.titleSmall)
                Text(
                    "Enables Invest and Withdraw on this account.",
                    style = MaterialTheme.typography.bodySmall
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
                MiniButton({ negative = !negative }, Modifier.semantics {
                    contentDescription = "Amount sign"
                    stateDescription = if (negative) "Negative, minus" else "Positive, plus"
                }) { Text(if (negative) "−" else "+", style = MaterialTheme.typography.titleLarge) }
                Box(Modifier.weight(1f)) {
                    LedgerNumberField(starting, "Starting balance (optional)", 9) { starting = it }
                }
            }
        }
        if (existing != null) {
            MiniButton(
                onClick = { onArchive(existing.id) },
                enabled = canArchive && usedBy.isEmpty(),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    if (canArchive) "Archive account" else "Cannot archive the last account",
                    color = if (canArchive && usedBy.isEmpty()) DgColors.Error else DgColors.Text
                )
            }
            if (usedBy.isNotEmpty()) Text(
                "To archive it, first move or delete these reminders: ${usedBy.joinToString(", ")}.",
                style = MaterialTheme.typography.bodySmall
            )
        }
        PrimaryButton("Save", enabled = name.isNotBlank() && !taken) {
            val raw = starting.toIntOrNull() ?: 0
            onSave(name, tracksInvest, if (negative) -raw else raw)
        }
    }
}
