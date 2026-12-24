@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.daygroups.app.ui

import android.graphics.BitmapFactory
import android.provider.Settings
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.daygroups.app.R
import com.daygroups.app.Repo
import com.daygroups.app.RoutineRepo
import com.daygroups.app.data.LOG_COUNTED
import com.daygroups.app.data.LOG_DONE
import com.daygroups.app.data.LOG_SKIP
import com.daygroups.app.data.ProductEntity
import com.daygroups.app.data.ST_ACTIVE
import com.daygroups.app.data.ST_PAUSED
import com.daygroups.app.data.ST_RETIRED
import com.daygroups.app.domain.ProductSort
import com.daygroups.app.domain.Routine
import com.daygroups.app.domain.StatusFilter
import com.daygroups.app.ui.theme.Area
import com.daygroups.app.ui.theme.DgColors
import com.daygroups.app.ui.theme.Inverted
import com.daygroups.app.util.Fmt
import com.daygroups.app.util.Search
import java.time.LocalDate
import java.time.YearMonth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Today's progress and what comes next, for the start of the app. */
@Composable
fun routineFace(vm: RoutineViewModel): Face {
    val data by vm.data.collectAsStateWithLifecycle()
    val now by rememberMinute()
    val d = data ?: return Face.Empty
    val today = Routine.routineDay(now)
    val (done, due) = Routine.progress(d.products, d.logs, today)
    val next = Routine.nextUp(d.products, d.logs, now)
    val title = when {
        next != null -> next.first.name
        d.products.isEmpty() -> "Nothing in your routine yet"
        due == 0 -> "Nothing due today"
        else -> "All done today"
    }
    return Face("$done/$due", "", title, if (next == null) "" else "next, ${Fmt.SLOT_NAMES[next.second].lowercase()}", stepsOf(d, today))
}

/** Every step that counts today, in the order of the day. */
@Composable
private fun stepsOf(d: RoutineData, today: LocalDate): Strip = remember(d, today) {
    Strip.Steps(
        (0..2).flatMap { slot ->
            val (done, due) = Routine.progress(d.products, d.logs, today, slot)
            List(due) { it < done }
        }
    )
}

@Composable
fun RoutineAction(vm: RoutineViewModel) {
    val data by vm.data.collectAsStateWithLifecycle()
    val now by rememberMinute()
    val undo = LocalUndo.current
    val (p, slot) = data?.let { Routine.nextUp(it.products, it.logs, now) } ?: return
    val day = Routine.routineDay(now).toEpochDay()
    GoButton("Done", {
        TapGuard.routineDone.run {
            vm.setLog(p.id, slot, LOG_DONE)
            undo.offer("${p.name} ticked", { vm.restoreLog(day, p.id, slot, null) })
        }
    }, icon = R.drawable.ic_tick, description = "Tick ${p.name}")
}

@Composable
fun RoutinePage(vm: RoutineViewModel, nav: NavController) {
    val data by vm.data.collectAsStateWithLifecycle()
    val days by vm.days.collectAsStateWithLifecycle()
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

    Page(
        Area.ROUTINE.title, null,
        actions = {
            IconButton(onClick = { searching = !searching; if (!searching) query = "" }) {
                Icon(Icons.Default.Search, if (searching) "Close product search" else "Search products")
            }
            IconButton(onClick = { nav.navigate("settings") }) { Icon(painterResource(R.drawable.ic_settings), "Settings") }
        }
    ) {
        val d = data ?: return@Page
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

        if (searching) SearchField(query, "Product name or category", { query = it }, Modifier.padding(horizontal = 18.dp, vertical = 6.dp))
        LazyColumn(
            Modifier.fillMaxWidth().weight(1f),
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 6.dp, bottom = 28.dp)
        ) {
            if (query.isBlank()) {
                item(key = "figure") {
                    val streak = days?.let { Routine.streak(it, today, due, done) } ?: 0
                    Column(Modifier.clearAndSetSemantics { contentDescription = "Done today: $done of $due. Streak: ${daysText(streak)}" }) {
                        Hero(Area.ROUTINE, "$done/$due", stepsOf(d, today), "$done of $due")
                        Say(
                            (if (due == 0) "Nothing due today" else if (done >= due) "Done for today" else "${due - done} to go") +
                                if (streak > 0) "\n$streak day streak" else ""
                        )
                    }
                }
                if (low.isNotEmpty()) item(key = "low") {
                    Column(Modifier.padding(bottom = 8.dp)) {
                        low.forEach { p ->
                            RuledRow(onClick = { open(p.id) }, onClickLabel = "Open product") {
                                Icon(Icons.Default.Warning, null, tint = DgColors.Error, modifier = Modifier.size(20.dp))
                                Text(
                                    "${p.name}: ${daysText(Routine.daysLeft(p)!!)} left", color = DgColors.Error,
                                    style = MaterialTheme.typography.titleSmall
                                )
                            }
                        }
                    }
                }
                item(key = "view") { Segments(listOf(false to "Today", true to "Week"), week) { week = it } }
                if (week) items(7, key = { "week$it" }) { i -> WeekDay(i, d.products) }
                else Fmt.SLOT_NAMES.forEachIndexed { slot, name ->
                    val rows = d.products.filter { Routine.isDue(it, slot, today) }
                    if (rows.isEmpty()) return@forEachIndexed
                    val open0 = Routine.pending(d.products, d.logs, slot, today).isNotEmpty()
                    item(key = "slot$slot") {
                        val day = today.toEpochDay()
                        SectionTitle(
                            name, if (open0) "All done" else null, trailingDescription = "All done, $name",
                            onTrailing = if (open0) {
                                { vm.allDone(slot, day) { ids -> undo.offer("$name marked done", { vm.undoAllDone(slot, day, ids) }) } }
                            } else null
                        )
                    }
                    items(rows.chunked(2), key = { pair -> "slot$slot:${pair[0].id}" }) { pair ->
                        Row(
                            Modifier.fillMaxWidth().padding(bottom = 12.dp).height(IntrinsicSize.Min),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            pair.forEach { p ->
                                val before = states[p.id to slot]
                                val eff = effective.first { it.id == p.id }
                                ProductTile(
                                    eff, name, before, Modifier.weight(1f).fillMaxHeight(),
                                    onOpen = { open(p.id) },
                                    onTimer = {
                                        requestNotif()
                                        val timerId = Repo.startTimer(eff.timerSeconds, eff.name)
                                        undo.offer("${eff.name} timer started", { Repo.cancelTimer(timerId) })
                                    }
                                ) { state ->
                                    vm.setLog(p.id, slot, state)
                                    if (state != null) undo.offer(
                                        "${p.name} ${if (state == LOG_SKIP) "skipped" else "ticked"}",
                                        { vm.restoreLog(today.toEpochDay(), p.id, slot, before) }
                                    )
                                }
                            }
                            if (pair.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
                item(key = "more") {
                    Column {
                        SectionTitle("More")
                        listOf("shopping" to "Shopping list", "history" to "History", "prices" to "Price history").forEach { (to, label) ->
                            RuledRow(onClick = { nav.navigate(to) }) {
                                Text(label, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                                if (to == "shopping") Text("${Routine.needToBuy(effective).size}", style = MaterialTheme.typography.titleMedium)
                                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null)
                            }
                        }
                    }
                }
                item(key = "money") { MoneyBlock(effective, d, today) }
            }
            if (effective.isEmpty()) item(key = "empty") {
                EmptyState(Icons.Default.CheckCircle, "No products yet", "Add what you use to build your routine.")
            } else {
                item(key = "all") {
                    Column {
                        SectionTitle("All products", if (listed.size == effective.size) "${effective.size}" else "${listed.size} of ${effective.size}")
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                if (listed.isEmpty()) item(key = "none") {
                    Text(
                        if (query.isNotBlank()) "No products match \"${query.trim()}\"." else "No products match these filters.",
                        Modifier.padding(vertical = 12.dp)
                    )
                }
                items(listed, key = { it.id }) { p -> ProductRow(p) { open(p.id) } }
            }
            item(key = "new") {
                WideButton({ nav.navigate("product/0") }, Modifier.fillMaxWidth().padding(top = 14.dp)) {
                    Icon(painterResource(R.drawable.ic_add), null, Modifier.size(20.dp))
                    Text("New product")
                }
            }
        }
    }
}

/** A "Label: value ▾" chip that opens its choices. */
@Composable
private fun <T> Menu(
    label: String, options: List<T>, selected: T, name: (T) -> String,
    active: Boolean = false, onPick: (T) -> Unit
) {
    var open by remember { mutableStateOf(false) }
    Box {
        Chip(active, { open = true }, pick = false) { Text("$label: ${name(selected)} ▾", maxLines = 1, overflow = TextOverflow.Ellipsis) }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            options.forEach { o ->
                DropdownMenuItem(
                    text = { Text(name(o), style = if (o == selected) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodyLarge) },
                    onClick = { open = false; onPick(o) },
                    trailingIcon = if (o == selected) { { Icon(painterResource(R.drawable.ic_tick), "Selected", Modifier.size(18.dp)) } } else null
                )
            }
        }
    }
}

fun daysText(days: Int) = "$days day${if (days == 1) "" else "s"}"

/** One step of the routine: tapping it anywhere ticks it, and it fills. */
@Composable
private fun ProductTile(
    p: ProductEntity, slot: String, state: Int?, modifier: Modifier,
    onOpen: () -> Unit, onTimer: () -> Unit, onSet: (Int?) -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val source = remember { MutableInteractionSource() }
    var menu by remember { mutableStateOf(false) }
    val skipped = state == LOG_SKIP
    val done = state == LOG_DONE || state == LOG_COUNTED
    Inverted(done) {
        Column(
            modifier.heightIn(min = 132.dp).squish(source)
                .gel(if (skipped) Gum.HOLLOW else if (done) Gum.STRONG else Gum.MILD, corner = 30.dp, bevel = if (skipped) 10.dp else 16.dp)
                .toggleable(done, source, null, role = Role.Checkbox) {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onSet(if (it) LOG_DONE else null)
                }
                .semantics {
                    contentDescription = listOf(p.name, slot, p.instructions).filter { it.isNotBlank() }.joinToString(", ")
                    if (skipped) stateDescription = "Skipped today"
                }
        ) {
            Row(Modifier.padding(start = 18.dp, end = 14.dp, top = 15.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    p.name, Modifier.weight(1f), maxLines = 3, overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.titleMedium.copy(fontSize = 19.sp, lineHeight = 22.sp, fontWeight = FontWeight.Bold)
                )
                Thumbnail(p.picture, 36.dp)
            }
            Column(Modifier.weight(1f).padding(start = 18.dp, end = 14.dp, top = 4.dp)) {
                val small = MaterialTheme.typography.bodySmall
                val left = Routine.daysLeft(p)
                when {
                    skipped -> Text("Skipped today", style = small)
                    done -> Text("Done", style = small)
                    else -> {
                        if (p.instructions.isNotBlank()) Text(p.instructions, style = small, maxLines = 3, overflow = TextOverflow.Ellipsis)
                        if (p.optional) Text("Optional", style = small)
                        if (Routine.isLow(p) && left != null) Text("${daysText(left)} left", style = small.copy(fontWeight = FontWeight.Bold), color = DgColors.Error)
                    }
                }
            }
            Row(
                Modifier.fillMaxWidth().padding(start = 6.dp, end = 6.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.End
            ) {
                if (p.timerSeconds > 0 && !done && !skipped) {
                    val label = if (p.timerSeconds % 60 == 0) "${p.timerSeconds / 60} min" else "${p.timerSeconds} s"
                    TileButton("▶ $label", "Start $label timer for ${p.name}", onTimer)
                }
                if (skipped) TileButton("Undo", "Undo skip of ${p.name}") { onSet(null) }
                Box {
                    IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, "More for ${p.name}") }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        if (!skipped) DropdownMenuItem(text = { Text("Skip today") }, onClick = { menu = false; onSet(LOG_SKIP) })
                        DropdownMenuItem(text = { Text("Open product") }, onClick = { menu = false; onOpen() })
                    }
                }
            }
        }
    }
}

@Composable
private fun TileButton(text: String, description: String, onClick: () -> Unit) {
    Box(
        Modifier.clip(MaterialTheme.shapes.small).clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description }.heightIn(min = 48.dp).padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center
    ) { Text(text, style = MaterialTheme.typography.labelMedium, maxLines = 1) }
}

@Composable
private fun WeekDay(index: Int, products: List<ProductEntity>) {
    Column {
        SectionTitle(Fmt.DAY_FULL[index])
        var any = false
        Fmt.SLOT_NAMES.forEachIndexed { slot, name ->
            val names = products.filter { it.status == ST_ACTIVE && it.daysFor(slot) and (1 shl index) != 0 }
            if (names.isNotEmpty()) {
                any = true
                Row(Modifier.padding(vertical = 3.dp)) {
                    Text(name, Modifier.width(92.dp), style = MaterialTheme.typography.titleSmall)
                    Text(names.joinToString(", ") { it.name + if (it.optional) " (optional)" else "" }, Modifier.weight(1f))
                }
            }
        }
        if (!any) Text("Nothing scheduled")
    }
}

@Composable
private fun MoneyBlock(effective: List<ProductEntity>, d: RoutineData, today: LocalDate) {
    Column {
        SectionTitle("What it costs")
        listOf(
            "To buy in the next 30 days" to Routine.needToBuy(effective).sumOf { it.price.toLong() },
            "Spent this month" to Routine.spentIn(d.purchases, d.products, YearMonth.from(today)),
            "Average per month" to Routine.monthlyAverage(effective).toLong()
        ).forEach { (label, amount) ->
            RuledRow {
                Text(label, Modifier.weight(1f))
                Text(Fmt.cur(amount), style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

@Composable
private fun ProductRow(p: ProductEntity, onOpen: () -> Unit) {
    RuledRow(onClick = onOpen, onClickLabel = "Open product") {
        Thumbnail(p.picture, 44.dp)
        Column(Modifier.weight(1f)) {
            Text(p.name, style = MaterialTheme.typography.titleMedium)
            val sub = listOf(p.category, Fmt.cur(p.price)).filter { it.isNotBlank() }.joinToString(", ")
            Text(sub, style = MaterialTheme.typography.bodySmall)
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
            else -> DgColors.Text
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
