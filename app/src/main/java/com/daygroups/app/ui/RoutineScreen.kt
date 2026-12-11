@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.daygroups.app.ui

import android.graphics.BitmapFactory
import androidx.compose.ui.semantics.heading
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.daygroups.app.R
import com.daygroups.app.Repo
import com.daygroups.app.domain.ProductSort
import com.daygroups.app.domain.StatusFilter
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.TextButton
import com.daygroups.app.RoutineRepo
import com.daygroups.app.data.LOG_COUNTED
import com.daygroups.app.data.LOG_DONE
import com.daygroups.app.data.LOG_SKIP
import com.daygroups.app.data.ProductEntity
import com.daygroups.app.data.ST_ACTIVE
import com.daygroups.app.data.ST_PAUSED
import com.daygroups.app.data.ST_RETIRED
import com.daygroups.app.domain.Routine
import com.daygroups.app.ui.theme.DgColors
import com.daygroups.app.util.Fmt
import com.daygroups.app.util.Search
import java.time.LocalDate
import java.time.YearMonth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun RoutineScreen(vm: RoutineViewModel, nav: NavController) {
    val data by vm.data.collectAsStateWithLifecycle()
    val now by rememberMinute()
    val today = Routine.routineDay(now)
    var week by rememberSaveable { mutableStateOf(false) }
    val requestNotif = rememberNotifRequester()
    val undo = LocalUndo.current
    var sort by remember { mutableStateOf(ProductSort.entries.firstOrNull { it.name == Repo.productSort } ?: ProductSort.DAYS) }
    var status by remember { mutableStateOf(StatusFilter.entries.firstOrNull { it.name == Repo.productStatus } ?: StatusFilter.ALL) }
    var category by remember { mutableStateOf(Repo.productCategory) }
    var searching by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }

    LaunchedEffect(Unit) { requestNotif() }
    LaunchedEffect(today) { vm.settle() }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.settle() }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(undo.state) },
        topBar = {
            TopAppBar(
                title = { Text("Routine", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.semantics { heading() }) },
                actions = {
                    IconButton(onClick = {
                        searching = !searching
                        if (!searching) query = ""
                    }) {
                        Icon(
                            Icons.Default.Search,
                            contentDescription = if (searching) "Close product search" else "Search products",
                            tint = if (searching) MaterialTheme.colorScheme.primary else DgColors.Secondary
                        )
                    }
                    IconButton(onClick = { nav.navigate("settings") }) {
                        Icon(painterResource(R.drawable.ic_settings), "Settings", tint = DgColors.Secondary)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { nav.navigate("product/0") },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                shape = CircleShape
            ) { Icon(painterResource(R.drawable.ic_add), "Add product") }
        }
    ) { pad ->
        val d = data ?: return@Scaffold
        val effective = remember(d, today) { d.effective(today) }
        val states = remember(d, today) { d.logsOn(today).associate { (it.productId to it.slot) to it.state } }
        val low = effective.filter(Routine::isLow)
        val (done, due) = Routine.progress(d.products, d.logs, today)
        val open = { id: Long -> nav.navigate("product/$id") }
        val categories = effective.map { it.category }.filter { it.isNotBlank() }.distinct().sortedBy { it.lowercase() }
        // A remembered category that no product has any more must not hide the whole list.
        val picked = category?.takeIf { it in categories }
        val listed = remember(effective, sort, picked, status, query) {
            Routine.listed(effective, sort, picked, status).filter { Search.product(it, query) }
        }

        Column(Modifier.fillMaxSize().padding(pad)) {
        if (searching) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) {
                    LedgerField(query, "Search products", { query = it }, placeholder = "Name or category")
                }
                if (query.isNotEmpty()) {
                    IconButton(onClick = { query = "" }) {
                        Icon(Icons.Default.Close, "Clear product search", tint = DgColors.Secondary)
                    }
                }
            }
        }
        LazyColumn(
            Modifier.fillMaxWidth().weight(1f),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 104.dp)
        ) {
            if (low.isNotEmpty()) item {
                Column {
                    low.forEach { p ->
                        RuledRow(onClick = { open(p.id) }, onClickLabel = "Open product") {
                            Icon(Icons.Default.Warning, null, tint = DgColors.Warn, modifier = Modifier.size(20.dp))
                            Text("${p.name}: ${daysText(Routine.daysLeft(p)!!)} left", color = DgColors.Warn)
                        }
                    }
                }
            }
            item {
                Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    DoneFigure(done, due)
                    TickRuler(if (due == 0) 0f else done.toFloat() / due, MaterialTheme.colorScheme.primary)
                    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                        listOf(false to "Today", true to "Week").forEachIndexed { i, (v, label) ->
                            SegmentedButton(
                                selected = week == v, onClick = { week = v },
                                shape = SegmentedButtonDefaults.itemShape(i, 2), label = { Text(label) }
                            )
                        }
                    }
                }
            }
            if (week) {
                items(7) { i -> WeekDay(i, d.products) }
            } else {
                Fmt.SLOT_NAMES.forEachIndexed { slot, name ->
                    val rows = d.products.filter { Routine.isDue(it, slot, today) }
                    if (rows.isNotEmpty()) item {
                        val (slotDone, slotDue) = Routine.progress(d.products, d.logs, today, slot)
                        Column {
                            SectionTitle(name, if (slotDue == 0) null else "$slotDone of $slotDue")
                            rows.forEach { p ->
                                val before = states[p.id to slot]
                                val eff = effective.first { it.id == p.id }
                                CheckRow(
                                    p = eff,
                                    slot = name,
                                    state = before,
                                    onOpen = { open(p.id) },
                                    onTimer = {
                                        requestNotif()
                                        val timerId = Repo.startTimer(eff.timerSeconds, eff.name)
                                        undo.offer("${eff.name} timer started", { Repo.cancelTimer(timerId) })
                                    }
                                ) { now ->
                                    vm.setLog(p.id, slot, now)
                                    if (now != null) undo.offer(
                                        "${p.name} ${if (now == LOG_SKIP) "skipped" else "ticked"}",
                                        { vm.restoreLog(today.toEpochDay(), p.id, slot, before) }
                                    )
                                }
                            }
                            if (Routine.pending(d.products, d.logs, slot, today).isNotEmpty()) {
                                TextButton(
                                    onClick = {
                                        val day = today.toEpochDay()
                                        vm.allDone(slot, day) { ids -> undo.offer("$name marked done", { vm.undoAllDone(slot, day, ids) }) }
                                    },
                                    modifier = Modifier.align(Alignment.End).semantics { contentDescription = "All done, $name" }
                                ) { Text("All done") }
                            }
                        }
                    }
                }
            }
            item { MoneyBlock(effective, d, today) }
            item {
                Column(Modifier.padding(top = 12.dp)) {
                    listOf("shopping" to "Shopping list", "history" to "History", "prices" to "Price history").forEach { (to, label) ->
                        RuledRow(onClick = { nav.navigate(to) }) {
                            Text(label, Modifier.weight(1f))
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = DgColors.Muted)
                        }
                    }
                }
            }
            if (effective.isEmpty()) {
                item { EmptyState(Icons.Default.CheckCircle, "No products yet", "Add what you use to build your routine.") }
            } else {
                item {
                    Column {
                        SectionTitle("All products", if (listed.size == effective.size) "${effective.size}" else "${listed.size} of ${effective.size}")
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Menu("Sort", ProductSort.entries, sort, { it.label }) { sort = it; Repo.productSort = it.name }
                            Menu("Category", listOf<String?>(null) + categories, picked, { it ?: "All" }, active = picked != null) {
                                category = it; Repo.productCategory = it
                            }
                            Menu("Status", StatusFilter.entries, status, { it.label }, active = status != StatusFilter.ALL) {
                                status = it; Repo.productStatus = it.name
                            }
                        }
                    }
                }
                if (listed.isEmpty()) item {
                    Text(
                        if (query.isNotBlank()) "No products match \"${query.trim()}\"." else "No products match these filters.",
                        color = DgColors.Secondary
                    )
                }
                items(listed, key = { it.id }) { p -> ProductRow(p) { open(p.id) } }
            }
        }
        }
    }
}

/** How much of today's routine is done, as the screen's large figure. */
@Composable
private fun DoneFigure(done: Int, due: Int) {
    if (due == 0) {
        Text("Nothing due today", style = MaterialTheme.typography.headlineSmall)
        return
    }
    Column(Modifier.clearAndSetSemantics { contentDescription = "Done today: $done of $due" }) {
        Text("Done today", style = MaterialTheme.typography.bodySmall, color = DgColors.Secondary)
        Row {
            Text(
                "$done", style = MaterialTheme.typography.displayMedium, color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.alignByBaseline()
            )
            Text(" / $due", style = MaterialTheme.typography.headlineMedium, color = DgColors.Muted, modifier = Modifier.alignByBaseline())
        }
    }
}

/** A "Label: value ▾" Ledger filter chip that opens its choices. */
@Composable
private fun <T> Menu(
    label: String, options: List<T>, selected: T, name: (T) -> String,
    active: Boolean = false, onPick: (T) -> Unit
) {
    var open by remember { mutableStateOf(false) }
    Box {
        FilterChip(
            selected = active,
            onClick = { open = true },
            label = { Text("$label: ${name(selected)} ▾", maxLines = 1) }
        )
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            options.forEach { o ->
                DropdownMenuItem(
                    text = { Text(name(o), color = if (o == selected) MaterialTheme.colorScheme.primary else DgColors.Text) },
                    onClick = { open = false; onPick(o) }
                )
            }
        }
    }
}

fun daysText(days: Int) = "$days day${if (days == 1) "" else "s"}"

@Composable
private fun CheckRow(
    p: ProductEntity, slot: String, state: Int?,
    onOpen: () -> Unit, onTimer: () -> Unit, onSet: (Int?) -> Unit
) {
    var menu by remember { mutableStateOf(false) }
    val skipped = state == LOG_SKIP
    val ticked = state == LOG_DONE || state == LOG_COUNTED
    RuledRow {
        TickBox(ticked, "${p.name}, $slot") { onSet(if (it) LOG_DONE else null) }
        Thumbnail(p.picture, 40.dp)
        Column(Modifier.weight(1f).clickable(onClickLabel = "Open product", onClick = onOpen)) {
            Text(
                p.name, style = MaterialTheme.typography.titleSmall.copy(fontSize = 15.sp),
                color = if (ticked || skipped) DgColors.Muted else DgColors.Text,
                textDecoration = if (ticked || skipped) TextDecoration.LineThrough else null
            )
            if (p.instructions.isNotBlank()) {
                Text(p.instructions, style = MaterialTheme.typography.bodySmall, color = DgColors.Secondary)
            }
            if (skipped) Text("Skipped today", style = MaterialTheme.typography.bodySmall, color = DgColors.Secondary)
            StockPill(p)
            if (p.optional) Pill("Optional", DgColors.Raised, DgColors.Secondary)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (p.timerSeconds > 0) {
                val label = if (p.timerSeconds % 60 == 0) "${p.timerSeconds / 60}m" else "${p.timerSeconds}s"
                Box(
                    Modifier
                        .clip(CircleShape)
                        .border(1.dp, MaterialTheme.colorScheme.primary, CircleShape)
                        .clickable(role = Role.Button, onClickLabel = "Start $label timer for ${p.name}") { onTimer() }
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        "▶ $label",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1
                    )
                }
            }
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, "More for ${p.name}", tint = DgColors.Muted) }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(
                        text = { Text(if (skipped) "Undo skip" else "Skip today") },
                        onClick = { menu = false; onSet(if (skipped) null else LOG_SKIP) }
                    )
                }
            }
        }
    }
}

/** A 24dp box that fills gold when ticked, inside a 48dp touch target. */
@Composable
private fun TickBox(checked: Boolean, label: String, onChange: (Boolean) -> Unit) {
    val haptic = LocalHapticFeedback.current
    val gold = MaterialTheme.colorScheme.primary
    Box(
        Modifier.size(48.dp)
            .toggleable(checked, role = Role.Checkbox) { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); onChange(it) }
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center
    ) {
        Box(
            Modifier.size(24.dp).clip(MaterialTheme.shapes.small)
                .background(if (checked) gold else Color.Transparent)
                .border(1.5.dp, if (checked) gold else DgColors.Muted, MaterialTheme.shapes.small),
            contentAlignment = Alignment.Center
        ) {
            if (checked) Icon(painterResource(R.drawable.ic_tick), null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onPrimary)
        }
    }
}

@Composable
private fun WeekDay(index: Int, products: List<ProductEntity>) {
    SettingsSection(Fmt.DAY_FULL[index]) {
        var any = false
        Fmt.SLOT_NAMES.forEachIndexed { slot, name ->
            val names = products.filter { it.status == ST_ACTIVE && it.daysFor(slot) and (1 shl index) != 0 }
            if (names.isNotEmpty()) {
                any = true
                Column {
                    Text(name, style = MaterialTheme.typography.titleSmall)
                    names.forEach {
                        Text(it.name + if (it.optional) " (optional)" else "", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        if (!any) Text("Nothing scheduled", color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun MoneyBlock(effective: List<ProductEntity>, d: RoutineData, today: LocalDate) {
    Column {
        SectionTitle("Money")
        listOf(
            "Need to buy (next 30 days)" to Routine.needToBuy(effective).sumOf { it.price },
            "Spent this month" to Routine.spentIn(d.purchases, d.products, YearMonth.from(today)),
            "Average per month" to Routine.monthlyAverage(effective)
        ).forEach { (label, amount) ->
            RuledRow {
                Text(label, Modifier.weight(1f), color = DgColors.Secondary)
                Text(Fmt.cur(amount), style = MaterialTheme.typography.titleLarge.copy(fontSize = 18.sp))
            }
        }
    }
}

@Composable
private fun ProductRow(p: ProductEntity, onOpen: () -> Unit) {
    RuledRow(onClick = onOpen, onClickLabel = "Open product") {
        Thumbnail(p.picture, 40.dp)
        Column(Modifier.weight(1f)) {
            Text(p.name, style = MaterialTheme.typography.titleSmall.copy(fontSize = 15.sp))
            val sub = listOf(p.category, Fmt.cur(p.price)).filter { it.isNotBlank() }.joinToString(" · ")
            Text(sub, style = MaterialTheme.typography.bodySmall, color = DgColors.Muted)
        }
        StockPill(p)
    }
}

/** Stock state, told by its text colour. [p] must already include today's ticks. */
@Composable
fun StockPill(p: ProductEntity) {
    val days = Routine.daysLeft(p)
    val (text, color) = when {
        p.status == ST_RETIRED -> "Retired" to DgColors.Muted
        p.status == ST_PAUSED -> "Paused" to DgColors.Muted
        p.usesLeft == null -> "Not opened" to DgColors.Muted
        days == null -> "Opened" to DgColors.Muted
        else -> "${daysText(days)} left" to when {
            p.restock && days <= 7 -> DgColors.Error
            p.restock && days <= 10 -> DgColors.Warn
            else -> DgColors.Muted
        }
    }
    Text(text, color = color, style = MaterialTheme.typography.labelMedium)
}

/** A product picture, or nothing if it has none. */
@Composable
fun Thumbnail(name: String?, size: Dp) {
    if (name == null) return
    val image by produceState<ImageBitmap?>(null, name) {
        value = withContext(Dispatchers.IO) { BitmapFactory.decodeFile(RoutineRepo.pictureFile(name).path)?.asImageBitmap() }
    }
    image?.let { Image(it, null, Modifier.size(size).clip(MaterialTheme.shapes.small), contentScale = ContentScale.Crop) }
}
