@file:OptIn(ExperimentalMaterial3Api::class)

package com.daygroups.app.ui

import android.content.ActivityNotFoundException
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.daygroups.app.data.ProductEntity
import com.daygroups.app.domain.DayMark
import com.daygroups.app.domain.Routine
import com.daygroups.app.ui.theme.DgColors
import com.daygroups.app.ui.theme.LocalPalette
import com.daygroups.app.util.Fmt
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter

@Composable
private fun ExtraScreen(title: String, nav: NavController, content: @Composable () -> Unit) {
    Page(title, { nav.popBackStack() }) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(start = 18.dp, end = 18.dp, top = 8.dp, bottom = 24.dp),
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

    Page("Shopping list", { nav.popBackStack() }) {
        val d = data ?: return@Page
        val list = remember(d, today) { Routine.needToBuy(d.effective(today)) }
        if (list.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(horizontal = 18.dp), contentAlignment = Alignment.Center) {
                EmptyState(Icons.Default.ShoppingCart, "Nothing to buy", "No product runs out in the next 30 days.")
            }
            return@Page
        }
        val total = Fmt.cur(list.sumOf { it.price.toLong() })
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, bottom = 24.dp)
        ) {
            item { SectionTitle("Running out within 30 days") }
            items(list, key = { it.id }) { p ->
                RuledRow {
                    Column(Modifier.weight(1f)) {
                        Text(p.name, style = MaterialTheme.typography.titleSmall)
                        Text("${daysText(Routine.daysLeft(p)!!)} left", style = MaterialTheme.typography.bodySmall)
                    }
                    Text(Fmt.cur(p.price), style = MaterialTheme.typography.titleMedium)
                    MiniButton(onClick = { buying = p }) { Text("Bought") }
                }
            }
            item {
                RuledRow {
                    Text("Total", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                    Text(total, style = MaterialTheme.typography.headlineSmall)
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

private val MARKS = listOf(DayMark.COMPLETE to "Complete", DayMark.PARTIAL to "Partly", DayMark.MISSED to "Missed")

/** A gummy when complete, a pale one when partly done, only an outline when missed. */
@Composable
private fun Modifier.marked(mark: DayMark, corner: Dp): Modifier = then(
    when (mark) {
        DayMark.COMPLETE -> Modifier.gel(Gum.STRONG, corner, corner * 0.75f)
        DayMark.PARTIAL -> Modifier.gel(if (LocalPalette.current.classic) Gum.HOLLOW else Gum.MILD, corner, corner * 0.6f)
        DayMark.MISSED -> Modifier.border(2.dp, DgColors.Error, RoundedCornerShape(corner))
        DayMark.NONE -> Modifier
    }
)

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
        Column {
            Fig("$streak", size = 150.dp)
            Say("${if (streak == 1) "day" else "days"} in a row with everything done")
        }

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
                            it, Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.bodySmall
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
                                DayCell(date, mark, date == today, Modifier.weight(1f))
                            }
                        }
                        repeat(7 - week.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                MARKS.forEach { (mark, name) ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(Modifier.size(20.dp).marked(mark, 8.dp))
                        Text(name, style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
            Text("Plain: nothing due or no record.", style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun DayCell(date: LocalDate, mark: DayMark, isToday: Boolean, modifier: Modifier) {
    val shape = RoundedCornerShape(16.dp)
    val name = MARKS.firstOrNull { it.first == mark }?.second ?: "Nothing recorded"
    Box(
        modifier.aspectRatio(1f).marked(mark, 16.dp)
            .then(if (isToday && mark != DayMark.COMPLETE) Modifier.border(2.dp, DgColors.Text, shape) else Modifier)
            .clearAndSetSemantics { contentDescription = "${Fmt.date(date.toEpochDay())}, ${if (isToday) "today, " else ""}$name" },
        contentAlignment = Alignment.Center
    ) {
        Text(
            date.dayOfMonth.toString(), color = if (mark == DayMark.COMPLETE) DgColors.OnAccent else DgColors.Text,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold)
        )
    }
}

@Composable
fun PricesScreen(vm: RoutineViewModel, nav: NavController) {
    val data by vm.data.collectAsStateWithLifecycle()

    Page("Price history", { nav.popBackStack() }) {
        val d = data ?: return@Page
        if (d.purchases.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(horizontal = 18.dp), contentAlignment = Alignment.Center) {
                EmptyState(Icons.Default.CheckCircle, "No purchases yet", "Use \"Bought\" on a product to log one.")
            }
            return@Page
        }
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(start = 18.dp, end = 18.dp, top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Already newest first, and grouping keeps that order.
            d.purchases.groupBy { it.name }.forEach { (name, list) ->
                Column {
                    SectionTitle(name)
                    list.forEach { b ->
                        RuledRow {
                            Text(Fmt.date(b.day), Modifier.weight(1f))
                            Text("${b.qty} x ${Fmt.cur(b.unitPrice)}")
                        }
                    }
                }
            }
        }
    }
}
