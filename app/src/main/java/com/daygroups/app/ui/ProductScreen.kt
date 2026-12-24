@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.daygroups.app.ui

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.coerceAtMost
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.daygroups.app.Repo
import com.daygroups.app.RoutineRepo
import com.daygroups.app.data.ProductEntity
import com.daygroups.app.data.ST_ACTIVE
import com.daygroups.app.data.ST_PAUSED
import com.daygroups.app.data.ST_RETIRED
import com.daygroups.app.domain.Budget
import com.daygroups.app.domain.Routine
import com.daygroups.app.domain.Schedule
import com.daygroups.app.ui.theme.DgColors
import com.daygroups.app.util.Fmt
import kotlinx.coroutines.launch

@Composable
fun ProductScreen(vm: RoutineViewModel, nav: NavController, productId: Long) {
    val data by vm.data.collectAsStateWithLifecycle()
    val now by rememberMinute()
    val today = Routine.routineDay(now)

    Page(if (productId == 0L) "New product" else "Edit product", { nav.popBackStack() }) {
        val d = data ?: return@Page
        val stored = if (productId == 0L) remember { ProductEntity(name = "") } else d.products.find { it.id == productId }
        if (stored == null) {
            EmptyState(Icons.Default.Info, "Product not found", "It has been deleted.")
        } else {
            ProductForm(vm, nav, stored, Routine.effective(stored, d.logsOn(today)), d.products)
        }
    }
}

private enum class Ask { OPEN, BOUGHT, STILL, RAN_OUT, DELETE }

private val CONTACT_TIMERS = listOf(0 to "None", 60 to "1m", 120 to "2m", 180 to "3m", 240 to "4m", 300 to "5m", 600 to "10m")

/** [stored] is the live database row: fields that stock actions change are re-read whenever it changes. */
@Composable
private fun ProductForm(
    vm: RoutineViewModel,
    nav: NavController,
    stored: ProductEntity,
    effective: ProductEntity,
    allProducts: List<ProductEntity>
) {
    val ctx = LocalContext.current
    val isNew = stored.id == 0L
    var name by remember { mutableStateOf(stored.name) }
    var category by remember { mutableStateOf(stored.category) }
    var price by remember(stored.price) { mutableStateOf(if (isNew) "" else stored.price.toString()) }
    var picture by remember { mutableStateOf(stored.picture) }
    var instructions by remember { mutableStateOf(stored.instructions) }
    var morning by remember { mutableIntStateOf(stored.morningDays) }
    var shower by remember { mutableIntStateOf(stored.showerDays) }
    var night by remember { mutableIntStateOf(stored.nightDays) }
    var timerSeconds by remember { mutableIntStateOf(stored.timerSeconds) }
    // Keyed on the stored value: editing the schedule must not reset what was typed.
    var typedDays by remember(stored.usesPerPack) { mutableStateOf<String?>(null) }
    // Until something is typed, the field follows the schedule being edited: the pack keeps its number of uses.
    val shownDays = if (isNew) "" else
        Routine.packDays(stored.copy(morningDays = morning, showerDays = shower, nightDays = night)).toString()
    val days = typedDays ?: shownDays
    var spares by remember(stored.spares) { mutableStateOf(stored.spares.toString()) }
    var optional by remember { mutableStateOf(stored.optional) }
    var restock by remember { mutableStateOf(stored.restock) }
    var health by remember { mutableStateOf(stored.health) }
    var status by remember(stored.status) { mutableIntStateOf(stored.status) }
    var ask by remember { mutableStateOf<Ask?>(null) }
    var saved by remember { mutableStateOf(false) }

    val existingCategories = remember(allProducts) {
        allProducts.map { it.category.trim() }.filter { it.isNotEmpty() }.distinct().sortedBy { it.lowercase() }
    }

    // A picture copied in but never saved is removed again.
    val kept by rememberUpdatedState(stored.picture)
    DisposableEffect(Unit) {
        onDispose { picture?.let { if (!saved && it != kept) RoutineRepo.pictureFile(it).delete() } }
    }
    val scope = rememberCoroutineScope()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            runCatching { vm.savePicture(uri) }
                .onSuccess { new ->
                    picture?.let { if (it != kept) RoutineRepo.pictureFile(it).delete() }
                    picture = new
                }
                .onFailure { Toast.makeText(ctx, "Could not read that picture. Try another one.", Toast.LENGTH_LONG).show() }
        }
    }

    val daysValid = (days.toIntOrNull() ?: 0) >= 1 || (!isNew && days == shownDays)
    val valid = name.isNotBlank() && daysValid

    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (!isNew) SettingsSection("Stock") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        Routine.daysLeft(effective)?.let { "About ${daysText(it)} left" }
                            ?: if (effective.usesLeft == null) "Not opened" else "Opened",
                        style = MaterialTheme.typography.headlineSmall
                    )
                    Text("Spare packs: ${effective.spares}")
                }
                StockPill(effective)
            }
            val opened = effective.usesLeft != null
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    WideButton(
                        enabled = !opened || effective.spares > 0,
                        onClick = { if (opened) ask = Ask.OPEN else vm.openPack(stored.id) },
                        modifier = Modifier.weight(1f)
                    ) { Text("Open bottle", maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    WideButton(
                        onClick = { ask = Ask.BOUGHT },
                        modifier = Modifier.weight(1f)
                    ) { Text("Bought", maxLines = 1, overflow = TextOverflow.Ellipsis) }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    WideButton(
                        enabled = opened,
                        onClick = { ask = Ask.STILL },
                        modifier = Modifier.weight(1f)
                    ) { Text("Adjust days", maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    WideButton(
                        enabled = opened,
                        onClick = { ask = Ask.RAN_OUT },
                        modifier = Modifier.weight(1f)
                    ) { Text("Ran out", maxLines = 1, overflow = TextOverflow.Ellipsis) }
                }
            }
        }

        SettingsSection("Product") {
            LedgerField(name, "Name", { name = it })
            if (name.isBlank()) Text("Enter a name.", color = DgColors.Error)
            LedgerField(category, "Category", { category = it })
            if (existingCategories.isNotEmpty()) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    existingCategories.forEach { cat ->
                        Chip(
                            selected = category.trim().equals(cat, ignoreCase = true),
                            onClick = { category = cat },
                            label = { Text(cat) }
                        )
                    }
                }
            }
            LedgerNumberField(price, "Price (${Fmt.currency})", 6) { price = it }
            LedgerField(instructions, "Instructions", { instructions = it }, singleLine = false)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Thumbnail(picture, 64.dp)
                WideButton(onClick = {
                    picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                }) { Text(if (picture == null) "Add picture" else "Change picture") }
                if (picture != null) MiniButton(onClick = {
                    picture?.let { if (it != kept) RoutineRepo.pictureFile(it).delete() }
                    picture = null
                }) { Text("Remove") }
            }
        }

        SettingsSection("Schedule") {
            Text("Morning", style = MaterialTheme.typography.titleSmall)
            CompactDayRow(morning) { morning = it }
            Text("Shower", style = MaterialTheme.typography.titleSmall)
            CompactDayRow(shower) { shower = it }
            Text("Night", style = MaterialTheme.typography.titleSmall)
            CompactDayRow(night) { night = it }
            Text("Contact timer", style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                CONTACT_TIMERS.forEach { (sec, label) ->
                    Chip(
                        selected = timerSeconds == sec,
                        onClick = { timerSeconds = sec },
                        label = { Text(label) }
                    )
                }
            }
        }

        SettingsSection("Packs") {
            LedgerNumberField(days, "One pack lasts (days)", 4) { typedDays = it }
            if (!daysValid) Text("Enter at least 1 day.", color = DgColors.Error)
            LedgerNumberField(spares, "Spare packs", 3) { spares = it }
            Toggle("Optional", "Never counts against progress; uses stock only when ticked.", optional) { optional = it }
            Toggle("Warn before running out", "Warns 10 days before the last pack runs out and includes it in forecasts.", restock) { restock = it }
            Toggle("Health", "Counts toward Spent this month and Average per month in Routine.", health) { health = it }
            Text("Status", style = MaterialTheme.typography.titleSmall)
            Segments(listOf(ST_ACTIVE to "Active", ST_PAUSED to "Paused", ST_RETIRED to "Retired"), status) { status = it }
        }

        PrimaryButton("Save product", enabled = valid && !saved) {
            saved = true
            vm.save(
                stored.copy(
                    name = name.trim(), category = category.trim(), price = price.toIntOrNull() ?: 0, picture = picture,
                    instructions = instructions.trim(), morningDays = morning, showerDays = shower, nightDays = night,
                    optional = optional, restock = restock, status = status, spares = spares.toIntOrNull() ?: 0,
                    timerSeconds = timerSeconds, health = health
                ),
                if (!isNew && days == shownDays) null else days.toInt()
            )
            nav.popBackStack()
        }
        if (!isNew) MiniButton(onClick = { ask = Ask.DELETE }, modifier = Modifier.fillMaxWidth()) {
            Text("Delete product", color = DgColors.Error)
        }
        Spacer(Modifier.height(24.dp))
    }

    val dismiss = { ask = null }
    val undo = LocalUndo.current
    when (ask) {
        Ask.OPEN -> LedgerConfirm(
            title = "Open a new pack?",
            body = "The open pack is dropped and a spare takes its place.",
            action = "Open pack",
            onDismiss = dismiss
        ) {
            dismiss()
            vm.openPack(stored.id)
        }
        Ask.RAN_OUT -> LedgerConfirm(
            title = "Pack ran out?",
            body = "Ends the open pack now and opens a spare if you have one.",
            action = "End pack",
            onDismiss = dismiss
        ) {
            dismiss()
            vm.ranOut(stored.id)
        }
        Ask.DELETE -> LedgerConfirm(
            title = "Delete ${stored.name}?",
            body = "Its ticks are removed too. Past spending is kept.",
            action = "Delete",
            destructive = true,
            onDismiss = dismiss
        ) {
            dismiss()
            vm.delete(stored) { gone ->
                undo.offer("${stored.name} deleted", { vm.restore(gone) }, { vm.dropPicture(gone) })
            }
            nav.popBackStack()
        }
        Ask.BOUGHT -> PurchaseSheet(stored, vm, dismiss)
        Ask.STILL -> {
            var left by remember { mutableStateOf("") }
            LedgerSheet("Adjust days left", dismiss) {
                LedgerNumberField(left, "Days left in the open pack", 4) { left = it }
                PrimaryButton("Save days", enabled = (left.toIntOrNull() ?: 0) >= 1) {
                    vm.stillHave(stored.id, left.toInt())
                    dismiss()
                }
            }
        }
        null -> Unit
    }
}

/** Shared bottom sheet to log a pack purchase and optionally record a budget expense. */
@Composable
internal fun PurchaseSheet(product: ProductEntity, vm: RoutineViewModel, onDismiss: () -> Unit) {
    val accounts by remember { Repo.database.budget().observeAccounts() }.collectAsStateWithLifecycle(initialValue = emptyList())
    val activeAccounts = remember(accounts) { accounts.ifEmpty { Budget.DEFAULT_ACCOUNTS }.filter { !it.archived } }
    val rawCategories by remember { Repo.database.budget().observeCategories() }.collectAsStateWithLifecycle(initialValue = emptyList())
    val budgetCategories = remember(rawCategories) {
        val list = rawCategories.map { it.name }.filter { it != Budget.TOTAL }
        list.ifEmpty { Budget.DEFAULT_CATEGORIES }
    }

    var qty by remember { mutableIntStateOf(1) }
    var each by remember { mutableStateOf(product.price.toString()) }
    var paid by remember { mutableIntStateOf(Repo.boughtAccount) }
    var budgetCategory by remember { mutableStateOf(Budget.HEALTH) }

    // The remembered account may be archived or gone; wait for the real list before judging.
    LaunchedEffect(accounts) {
        if (accounts.isNotEmpty() && activeAccounts.none { it.id == paid }) paid = -1
    }

    LaunchedEffect(budgetCategories) {
        if (budgetCategory !in budgetCategories) {
            budgetCategory = if (Budget.HEALTH in budgetCategories) Budget.HEALTH else budgetCategories.firstOrNull() ?: Budget.HEALTH
        }
    }

    val total = (qty.toLong() * (each.toIntOrNull() ?: 0)).coerceAtMost(Budget.MAX_AMOUNT.toLong()).toInt()

    LedgerSheet(
        title = "Log purchase",
        onDismiss = onDismiss,
        trailing = {
            Text(
                "Total ${Fmt.cur(total)}",
                style = MaterialTheme.typography.titleMedium
            )
        }
    ) {
        if (product.name.isNotBlank()) {
            Text(product.name, style = MaterialTheme.typography.titleSmall)
        }
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                StepButton("−", "Decrease quantity", enabled = qty > 1) { if (qty > 1) qty-- }
                Text(
                    "$qty",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(horizontal = 8.dp)
                )
                StepButton("+", "Increase quantity", enabled = qty < 999) { if (qty < 999) qty++ }
            }
            Box(Modifier.weight(1f)) {
                LedgerNumberField(each, "Price per pack (${Fmt.currency})", 6) { each = it }
            }
        }
        Text("Paid from", style = MaterialTheme.typography.titleSmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            (listOf(-1 to "Don't log") + activeAccounts.map { it.id to it.name }).forEach { (v, l) ->
                Chip(selected = paid == v, onClick = { paid = v }, label = { Text(l) })
            }
        }
        if (paid >= 0) {
            Text("Budget category", style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                budgetCategories.forEach { cat ->
                    Chip(selected = budgetCategory == cat, onClick = { budgetCategory = cat }, label = { Text(cat) })
                }
            }
        }
        PrimaryButton("Save purchase", enabled = qty >= 1 && each.isNotEmpty()) {
            vm.bought(product.id, qty, each.toInt(), paid.takeIf { it >= 0 }, budgetCategory)
            onDismiss()
        }
    }
}

@Composable
private fun StepButton(symbol: String, description: String, enabled: Boolean, onClick: () -> Unit) {
    MiniButton(onClick, Modifier.semantics { contentDescription = description }, enabled) {
        Text(symbol, style = MaterialTheme.typography.titleLarge)
    }
}

@Composable
private fun Toggle(title: String, hint: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(hint, style = MaterialTheme.typography.bodySmall)
        }
        DgSwitch(checked, title, onChange)
    }
}
