@file:OptIn(ExperimentalMaterial3Api::class)

package com.daygroups.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.daygroups.app.R
import com.daygroups.app.Repo
import com.daygroups.app.data.CategoryEntity
import com.daygroups.app.domain.Budget
import com.daygroups.app.ui.theme.DgColors
import com.daygroups.app.util.Fmt
import java.time.LocalDate
import java.time.YearMonth

@Composable
fun CategoriesScreen(vm: BudgetViewModel, nav: NavController) {
    val undo = LocalUndo.current
    val data by vm.data.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf<CategoryEntity?>(null) }
    var removing by remember { mutableStateOf<String?>(null) }
    var adding by remember { mutableStateOf(false) }

    Page("Categories and limits", { nav.popBackStack() }, actions = {
        GoButton("Add", { adding = true }, icon = R.drawable.ic_add, description = "Add category")
    }) {
        val d = data ?: return@Page
        val month = YearMonth.from(LocalDate.now())
        val totalSpent = remember(d.entries, month) { Budget.spent(d.entries, month) }
        val byCategory = remember(d.entries, month) { Budget.byCategory(d.entries, month) }
        // The total limit has no row until it is first set.
        val total = d.categories.firstOrNull { it.name == Budget.TOTAL } ?: CategoryEntity(Budget.TOTAL)
        val categories = remember(d.categories) { d.categories.filter { it.name != Budget.TOTAL } }

        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, bottom = 28.dp)
        ) {
            item { SectionTitle("Overall") }
            item { LimitRow("All spending", total, totalSpent) { editing = total } }
            item { SectionTitle("Categories") }
            items(categories, key = { it.name }) { c ->
                LimitRow(c.name, c, byCategory[c.name] ?: 0L) { editing = c }
            }
        }
    }

    editing?.let { c ->
        var limit by remember(c.name) { mutableStateOf(if (c.monthLimit > 0) c.monthLimit.toString() else "") }
        LedgerSheet(
            title = c.name.ifEmpty { "All spending" },
            onDismiss = { editing = null },
            trailing = if (c.name != Budget.TOTAL) {
                {
                    MiniButton(onClick = { editing = null; removing = c.name }) {
                        Text("Delete", color = DgColors.Error)
                    }
                }
            } else null
        ) {
            LedgerNumberField(limit, "Monthly limit, ${Fmt.currency} (empty for none)", 9) { limit = it }
            PrimaryButton("Save") {
                vm.setLimit(c.name, limit.toIntOrNull() ?: 0)
                editing = null
            }
        }
    }

    removing?.let { name ->
        LedgerConfirm(
            title = "Delete $name?",
            body = "Past entries keep the name. Its limit is removed.",
            action = "Delete",
            destructive = true,
            onDismiss = { removing = null },
            onConfirm = {
                vm.deleteCategory(name) { c, i ->
                    undo.offer("Deleted \"${c.name}\"", { vm.restoreCategory(c, i) })
                }
                removing = null
            }
        )
    }

    if (adding) {
        val existing = data?.categories.orEmpty()
        var name by remember { mutableStateOf("") }
        val trimmed = name.trim()
        val duplicate = trimmed.isNotEmpty() &&
            existing.any { it.name != Budget.TOTAL && it.name.equals(trimmed, ignoreCase = true) }
        LedgerSheet(title = "Add category", onDismiss = { adding = false }) {
            LedgerField(name, "Category name", { name = it.take(30) })
            if (duplicate) {
                Text(
                    "Category already exists",
                    style = MaterialTheme.typography.bodySmall,
                    color = DgColors.Error
                )
            }
            PrimaryButton("Add category", enabled = trimmed.isNotEmpty() && !duplicate) {
                vm.addCategory(trimmed)
                adding = false
            }
        }
    }
}

@Composable
private fun LimitRow(name: String, c: CategoryEntity, spent: Long, onClick: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clickable(onClickLabel = "Set limit", onClick = onClick)
            .hairline()
            .heightIn(min = 56.dp)
            .padding(vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically)
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(name, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            val hidden = Repo.budgetHidden
            val spentText = Fmt.masked(Fmt.money(spent), hidden)
            val text = if (c.monthLimit > 0) "$spentText of ${Fmt.masked(Fmt.money(c.monthLimit.toLong()), hidden)}"
            else "$spentText spent"
            Text(
                text,
                Modifier.amountDesc(hidden, text),
                color = when (Budget.level(spent, c.monthLimit)) {
                    2 -> DgColors.Error
                    1 -> DgColors.Warn
                    else -> DgColors.Text
                }
            )
        }
        if (c.monthLimit > 0) {
            Meter(spent.toFloat() / c.monthLimit)
        }
    }
}
