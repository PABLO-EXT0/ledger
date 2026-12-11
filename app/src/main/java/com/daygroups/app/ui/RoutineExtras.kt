@file:OptIn(ExperimentalMaterial3Api::class)

package com.daygroups.app.ui

import android.content.ActivityNotFoundException
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ShoppingCart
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.daygroups.app.data.ProductEntity
import com.daygroups.app.domain.DayMark
import com.daygroups.app.domain.Routine
import com.daygroups.app.ui.theme.DgColors
import com.daygroups.app.util.Fmt
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter

@Composable
private fun ExtraScreen(title: String, nav: NavController, content: @Composable () -> Unit) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text(title, modifier = Modifier.semantics { heading() }) },
                navigationIcon = {
                    IconButton(onClick = { nav.popBackStack() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
            )
        }
    ) { pad ->
        Column(
            Modifier.fillMaxWidth().padding(pad).verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) { content() }
    }
}

@Composable
fun ShoppingScreen(vm: RoutineViewModel, nav: NavController) {
    val data by vm.data.collectAsStateWithLifecycle()
    val now by rememberMinute()
    val today = Routine.routineDay(now)
    val ctx = LocalContext.current
    var buying by remember { mutableStateOf<ProductEntity?>(null) }
    LaunchedEffect(today) { vm.settle() }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Shopping list", modifier = Modifier.semantics { heading() }) },
                navigationIcon = {
                    IconButton(onClick = { nav.popBackStack() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
            )
        }
    ) { pad ->
        val d = data ?: return@Scaffold
        val list = remember(d, today) { Routine.needToBuy(d.effective(today)) }
        if (list.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(pad).padding(horizontal = 20.dp), contentAlignment = Alignment.Center) {
                EmptyState(Icons.Default.ShoppingCart, "Nothing to buy", "No product runs out in the next 30 days.")
            }
            return@Scaffold
        }
        val total = Fmt.cur(list.sumOf { it.price })
        LazyColumn(
            Modifier.fillMaxSize().padding(pad),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 24.dp)
        ) {
            item { SectionTitle("Running out within 30 days") }
            items(list, key = { it.id }) { p ->
                RuledRow {
                    Column(Modifier.weight(1f)) {
                        Text(p.name, style = MaterialTheme.typography.titleSmall)
                        Text("${daysText(Routine.daysLeft(p)!!)} left", style = MaterialTheme.typography.bodySmall, color = DgColors.Muted)
                    }
                    Text(Fmt.cur(p.price), style = MaterialTheme.typography.titleLarge.copy(fontSize = 17.sp))
                    TextButton(onClick = { buying = p }) { Text("Bought") }
                }
            }
            item {
                RuledRow {
                    Text("Total", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                    Text(total, style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.primary)
                }
            }
            item {
                Spacer(Modifier.height(12.dp))
                PrimaryButton("Share list") {
                    val text = list.joinToString("\n") { "- ${it.name}: ${Fmt.cur(it.price)} (${daysText(Routine.daysLeft(it)!!)} left)" }
                    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, "Shopping list\n$text\nTotal: $total")
                    try {
                        ctx.startActivity(Intent.createChooser(send, "Share shopping list"))
                    } catch (_: ActivityNotFoundException) {
                        Toast.makeText(ctx, "No app can share text.", Toast.LENGTH_LONG).show()
                    }
                }
            }
        }
    }

    buying?.let { p -> PurchaseSheet(p, vm) { buying = null } }
}

private class MarkStyle(val label: String, val symbol: String, val bg: Color, val fg: Color)

@Composable
private fun style(mark: DayMark): MarkStyle {
    val c = MaterialTheme.colorScheme
    return when (mark) {
        DayMark.COMPLETE -> MarkStyle("Complete", "✓", c.secondary, c.onSecondary)
        // Not tertiaryContainer: the time picker's AM/PM switch uses that.
        DayMark.PARTIAL -> MarkStyle("Partial", "~", DgColors.Track, DgColors.Warn)
        DayMark.MISSED -> MarkStyle("Missed", "✕", c.errorContainer, c.onErrorContainer)
        DayMark.NONE -> MarkStyle("Nothing recorded", "", Color.Transparent, c.onSurfaceVariant)
    }
}

@Composable
fun HistoryScreen(vm: RoutineViewModel, nav: NavController) {
    val data by vm.data.collectAsStateWithLifecycle()
    val days by vm.days.collectAsStateWithLifecycle()
    val now by rememberMinute()
    val today = Routine.routineDay(now)
    var back by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(today) { vm.settle() }

    ExtraScreen("History", nav) {
        val d = data ?: return@ExtraScreen
        val records = days ?: return@ExtraScreen
        val (done, due) = Routine.progress(d.products, d.logs, today)
        val byDay = remember(records) { records.associateBy { it.day } }
        val streak = Routine.streak(records, today, due, done)
        Text("Current streak: ${daysText(streak)}", style = MaterialTheme.typography.headlineSmall)

        val month = YearMonth.from(today).minusMonths(back.toLong())
        SettingsSection("Calendar") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { back++ }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Previous month") }
                Text(
                    month.format(DateTimeFormatter.ofPattern("MMMM yyyy")), Modifier.weight(1f),
                    style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center
                )
                IconButton(enabled = back > 0, onClick = { back-- }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Next month") }
            }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(Modifier.fillMaxWidth()) {
                    Fmt.DAY_LETTERS.forEach {
                        Text(
                            it, Modifier.weight(1f), textAlign = TextAlign.Center,
                            color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp
                        )
                    }
                }
                val blanks = month.atDay(1).dayOfWeek.value - 1
                val cells: List<LocalDate?> = List(blanks) { null } + (1..month.lengthOfMonth()).map { month.atDay(it) }
                cells.chunked(7).forEach { week ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        week.forEach { date ->
                            if (date == null) Spacer(Modifier.weight(1f))
                            else {
                                val record = byDay[date.toEpochDay()]
                                val mark = when {
                                    date == today -> Routine.dayMark(due, done, over = false)
                                    date.isBefore(today) && record != null -> Routine.dayMark(record.due, record.done, over = true)
                                    else -> DayMark.NONE
                                }
                                DayCell(date, style(mark), date == today, Modifier.weight(1f))
                            }
                        }
                        repeat(7 - week.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                listOf(DayMark.COMPLETE, DayMark.PARTIAL, DayMark.MISSED).forEach { m ->
                    val s = style(m)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(Modifier.size(20.dp).clip(MaterialTheme.shapes.small).background(s.bg), contentAlignment = Alignment.Center) {
                            Text(s.symbol, color = s.fg, fontSize = 11.sp)
                        }
                        Text(s.label, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            Text("Plain: nothing due or no record.", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun DayCell(date: LocalDate, s: MarkStyle, isToday: Boolean, modifier: Modifier) {
    Column(
        modifier.heightIn(min = 44.dp).clip(MaterialTheme.shapes.small).background(s.bg)
            .then(if (isToday) Modifier.border(1.5.dp, MaterialTheme.colorScheme.onBackground, MaterialTheme.shapes.small) else Modifier)
            .padding(vertical = 2.dp)
            .clearAndSetSemantics { contentDescription = "${Fmt.date(date.toEpochDay())}, ${if (isToday) "today, " else ""}${s.label}" },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(date.dayOfMonth.toString(), color = s.fg, fontWeight = if (isToday) FontWeight.Medium else FontWeight.Normal)
        if (s.symbol.isNotEmpty()) Text(s.symbol, color = s.fg, fontSize = 11.sp)
        else if (isToday) Text("•", color = s.fg, fontSize = 11.sp)
    }
}

@Composable
fun PricesScreen(vm: RoutineViewModel, nav: NavController) {
    val data by vm.data.collectAsStateWithLifecycle()

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Price history", modifier = Modifier.semantics { heading() }) },
                navigationIcon = {
                    IconButton(onClick = { nav.popBackStack() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
            )
        }
    ) { pad ->
        val d = data ?: return@Scaffold
        if (d.purchases.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(pad).padding(horizontal = 20.dp), contentAlignment = Alignment.Center) {
                EmptyState(Icons.Default.CheckCircle, "No purchases yet", "Use \"Bought\" on a product to log one.")
            }
            return@Scaffold
        }
        Column(
            Modifier.fillMaxWidth().padding(pad).verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Already newest first, and grouping keeps that order.
            d.purchases.groupBy { it.name }.forEach { (name, list) ->
                Column {
                    SectionTitle(name)
                    list.forEach { b ->
                        RuledRow {
                            Text(Fmt.date(b.day), Modifier.weight(1f), color = DgColors.Secondary)
                            Text("${b.qty} x ${Fmt.cur(b.unitPrice)}")
                        }
                    }
                }
            }
        }
    }
}
