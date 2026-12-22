@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.daygroups.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.daygroups.app.R
import com.daygroups.app.Repo
import com.daygroups.app.data.ACC_CASH
import com.daygroups.app.data.MoneyReminderEntity
import com.daygroups.app.data.TX_ADD
import com.daygroups.app.data.TX_PAY
import com.daygroups.app.data.TX_SALARY
import com.daygroups.app.domain.Budget
import com.daygroups.app.domain.Due
import com.daygroups.app.ui.theme.DgColors
import com.daygroups.app.util.Fmt

/** The salary and bill reminders themselves; the ones due are answered on the Budget tab. */
@Composable
fun RemindersScreen(vm: BudgetViewModel, nav: NavController) {
    val undo = LocalUndo.current
    val data by vm.data.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf<MoneyReminderEntity?>(null) }
    var removing by remember { mutableStateOf<MoneyReminderEntity?>(null) }
    val askNotifications = rememberNotifRequester()

    Page("Salary and bills", { nav.popBackStack() }, actions = {
        data?.let { d ->
            GoButton("Add", {
                askNotifications()
                val defaultAcc = d.accounts.firstOrNull { !it.archived }?.id ?: ACC_CASH
                editing = MoneyReminderEntity(name = "", amount = 0, account = defaultAcc, type = TX_PAY, dayOfMonth = 0)
            }, icon = R.drawable.ic_add, description = "Add reminder")
        }
    }) {
        val d = data ?: return@Page
        val hidden = Repo.budgetHidden
        val billsTotal = remember(d.reminders) { d.reminders.filter { it.type == TX_PAY }.sumOf { it.amount.toLong() } }
        val incomeTotal = remember(d.reminders) {
            d.reminders.filter { it.type == TX_SALARY || it.type == TX_ADD }.sumOf { it.amount.toLong() }
        }

        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, bottom = 28.dp)
        ) {
            if (d.reminders.isEmpty()) {
                item {
                    EmptyState(
                        Icons.Default.Notifications,
                        "No reminders yet",
                        "Add monthly bills or salary reminders to see when they come due."
                    )
                }
            } else {
                item {
                    Column(Modifier.padding(top = 8.dp, bottom = 4.dp)) {
                        val totals = "Bills −${Fmt.masked(Fmt.money(billsTotal), hidden)}, " +
                            "Income +${Fmt.masked(Fmt.money(incomeTotal), hidden)}"
                        Text(
                            totals,
                            Modifier.amountDesc(hidden, totals),
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            "A notice at ${Due.HOUR}:00 on the day, with Log it. Only reminders set to post automatically log themselves.",
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(top = 4.dp, bottom = 8.dp)
                        )
                    }
                }
                items(d.reminders, key = { it.id }) { r ->
                    val isIncome = r.type == TX_SALARY || r.type == TX_ADD
                    val kindLabel = if (r.type == TX_PAY) {
                        r.category.ifEmpty { "Pay" }
                    } else {
                        Budget.TYPE_NAMES.getOrElse(r.type) { "Entry" }
                    }
                    RuledRow(onClick = { editing = r }, onClickLabel = "Edit reminder") {
                        Column(Modifier.weight(1f)) {
                            Text(r.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                "$kindLabel, ${Budget.accountName(r.account, d.accounts)}, day ${r.dayOfMonth}",
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        val amount = (if (isIncome) "+" else "−") + Fmt.masked(Fmt.cur(r.amount), hidden)
                        Text(
                            amount,
                            Modifier.amountDesc(hidden, amount),
                            color = if (isIncome) DgColors.Good else DgColors.Text,
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                }
            }
        }
    }

    val d = data ?: return
    editing?.let { r ->
        ReminderSheet(
            r = r,
            d = d,
            onDismiss = { editing = null },
            onSave = { made ->
                vm.saveReminder(made)
                editing = null
            },
            onDelete = {
                editing = null
                removing = r
            }
        )
    }
    removing?.let { r ->
        LedgerConfirm(
            title = "Delete ${r.name}?",
            body = "Entries already logged stay in the log.",
            action = "Delete",
            destructive = true,
            onDismiss = { removing = null },
            onConfirm = {
                vm.deleteReminder(r.id) { old ->
                    undo.offer("Deleted \"${old.name}\"", { vm.restoreReminder(old) })
                }
                removing = null
            }
        )
    }
}

@Composable
private fun ReminderSheet(
    r: MoneyReminderEntity,
    d: BudgetData,
    onDismiss: () -> Unit,
    onSave: (MoneyReminderEntity) -> Unit,
    onDelete: () -> Unit
) {
    val names = remember(d.categories) { d.categories.map { it.name }.filter { it != Budget.TOTAL } }
    val ordered = remember(names, d.entries) { Budget.categoryOrder(names, d.entries) }
    var name by remember(r.id) { mutableStateOf(r.name) }
    var amount by remember(r.id) { mutableStateOf(if (r.amount > 0) r.amount.toString() else "") }
    var account by remember(r.id) { mutableIntStateOf(r.account) }
    var incomeType by remember(r.id) { mutableIntStateOf(if (r.type == TX_ADD) TX_ADD else TX_SALARY) }
    var type by remember(r.id) { mutableIntStateOf(if (r.type == TX_SALARY || r.type == TX_ADD) r.type else TX_PAY) }
    var category by remember(r.id) { mutableStateOf(if (r.id == 0L) ordered.firstOrNull().orEmpty() else r.category) }
    var day by remember(r.id) { mutableStateOf(if (r.dayOfMonth > 0) r.dayOfMonth.toString() else "") }
    var autoPost by remember(r.id) { mutableStateOf(r.autoPost) }

    val accountOptions = remember(d.accounts, account) {
        d.accounts.filter { !it.archived || it.id == account }
    }
    val parsedAmount = amount.toIntOrNull() ?: 0
    val parsedDay = day.toIntOrNull() ?: 0
    val made = r.copy(
        name = name.trim(),
        amount = parsedAmount,
        account = account,
        type = type,
        category = if (type == TX_PAY) category else if (type == TX_ADD) "Other" else "",
        dayOfMonth = parsedDay,
        autoPost = autoPost
    )
    val isValid = Due.valid(made, d.accounts)
    val dayInvalid = day.isNotEmpty() && parsedDay !in 1..31
    val amountInvalid = amount.isNotEmpty() && parsedAmount <= 0

    LedgerSheet(
        title = if (r.id == 0L) "New reminder" else "Edit reminder",
        onDismiss = onDismiss,
        trailing = if (r.id != 0L) {
            {
                MiniButton(onClick = onDelete) {
                    Text("Delete", color = DgColors.Error)
                }
            }
        } else null
    ) {
        Segments(listOf(false to "Monthly bill", true to "Income"), type != TX_PAY) { type = if (it) incomeType else TX_PAY }
        if (type != TX_PAY) Segments(listOf(TX_SALARY to "Salary", TX_ADD to "Other income"), type) {
            incomeType = it
            type = it
        }

        LedgerField(name, "Name", { name = it.take(30) })

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.weight(1f)) {
                LedgerNumberField(amount, "Amount (${Fmt.currency})", 9) { amount = it }
            }
            Box(Modifier.weight(1f)) {
                LedgerNumberField(day, "Day (1–31)", 2) { day = it }
            }
        }

        when {
            dayInvalid -> Text("Day must be between 1 and 31", style = MaterialTheme.typography.bodySmall, color = DgColors.Error)
            amountInvalid -> Text("Amount must be greater than 0", style = MaterialTheme.typography.bodySmall, color = DgColors.Error)
            !isValid -> Text(
                "Enter a name, amount, and day of month (1–31).",
                style = MaterialTheme.typography.bodySmall
            )
        }

        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Account", style = MaterialTheme.typography.bodySmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                accountOptions.forEach { acc ->
                    Chip(acc.id == account, { account = acc.id }) { Text(acc.name) }
                }
            }
        }

        if (type == TX_PAY) {
            // A reminder may carry a category that was deleted since.
            val all = if (category.isEmpty() || category in ordered) ordered else ordered + category
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Category", style = MaterialTheme.typography.bodySmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    all.forEach { cat ->
                        Chip(cat == category, { category = cat }) { Text(cat) }
                    }
                }
            }
        }

        Row(
            Modifier.fillMaxWidth().heightIn(min = 48.dp)
                .semantics(mergeDescendants = true) { stateDescription = if (autoPost) "On" else "Off" }
                .clickable(role = Role.Switch) { autoPost = !autoPost },
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text("Post automatically")
                Text(
                    "Log it at ${Due.HOUR}:00 on the day, once per month. Off: you tap Log it.",
                    style = MaterialTheme.typography.bodySmall
                )
            }
            DgSwitch(autoPost, "Post automatically", null)
        }

        PrimaryButton("Save reminder", enabled = isValid) { onSave(made) }
    }
}
