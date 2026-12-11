@file:OptIn(ExperimentalMaterial3Api::class)

package com.daygroups.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.daygroups.app.R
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

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Categories and limits", modifier = Modifier.semantics { heading() }) },
                navigationIcon = {
                    IconButton(onClick = { nav.popBackStack() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { adding = true },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                shape = CircleShape
            ) { Icon(painterResource(R.drawable.ic_add), "Add category") }
        }
    ) { pad ->
        val d = data ?: return@Scaffold
        val month = YearMonth.from(LocalDate.now())
        val totalSpent = remember(d.entries, month) { Budget.spent(d.entries, month) }
        val byCategory = remember(d.entries, month) { Budget.byCategory(d.entries, month) }
        // The total limit has no row until it is first set.
        val total = d.categories.firstOrNull { it.name == Budget.TOTAL } ?: CategoryEntity(Budget.TOTAL)
        val categories = remember(d.categories) { d.categories.filter { it.name != Budget.TOTAL } }

        LazyColumn(
            Modifier.fillMaxSize().padding(pad),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 104.dp)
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
                    TextButton(onClick = { editing = null; removing = c.name }) {
                        Text("Delete", color = MaterialTheme.colorScheme.error)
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
    val color = when (Budget.level(spent, c.monthLimit)) {
        2 -> DgColors.Error
        1 -> DgColors.Warn
        else -> MaterialTheme.colorScheme.primary
    }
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
            Text(name, Modifier.weight(1f))
            Text(
                if (c.monthLimit > 0) "${Fmt.money(spent)} of ${Fmt.money(c.monthLimit.toLong())}"
                else "${Fmt.money(spent)} spent",
                color = if (c.monthLimit > 0 && (color == DgColors.Error || color == DgColors.Warn)) color else DgColors.Secondary
            )
        }
        if (c.monthLimit > 0) {
            TickRuler(spent.toFloat() / c.monthLimit, color)
        }
    }
}
