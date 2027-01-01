package com.daygroups.app.ui.sand

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.daygroups.app.Repo
import com.daygroups.app.domain.SandDay
import com.daygroups.app.ui.BudgetViewModel
import com.daygroups.app.ui.Page
import com.daygroups.app.ui.RoutineViewModel
import com.daygroups.app.ui.theme.Area
import com.daygroups.app.ui.theme.DgColors
import com.daygroups.app.util.Fmt
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter

/** The month as a shelf of jars, one for each day. */
@Composable
fun JarsScreen(routine: RoutineViewModel, budget: BudgetViewModel, nav: NavController) {
    val all = rememberSandDays(routine, budget)
    var back by rememberSaveable { mutableIntStateOf(0) }
    val month = YearMonth.from(all.today).minusMonths(back.toLong())
    var picked by rememberSaveable { mutableLongStateOf(all.today.toEpochDay()) }
    val shown = LocalDate.ofEpochDay(picked).takeIf { YearMonth.from(it) == month }
        ?: if (back == 0) all.today else month.atEndOfMonth()
    val first = all.days.keys.minOrNull()?.let { YearMonth.from(LocalDate.ofEpochDay(it)) } ?: YearMonth.from(all.today)

    Page(
        month.format(DateTimeFormatter.ofPattern(if (month.year == all.today.year) "MMMM" else "MMMM yyyy")), { nav.popBackStack() },
        actions = {
            IconButton(onClick = { back++ }, enabled = month > first) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Earlier month") }
            IconButton(onClick = { back-- }, enabled = back > 0) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Later month") }
        }
    ) {
        val config = LocalConfiguration.current
        val pick = { d: LocalDate -> picked = d.toEpochDay() }
        if (config.screenWidthDp > config.screenHeightDp) Row(Modifier.fillMaxSize().padding(horizontal = 14.dp)) {
            Day(shown, all, Modifier.weight(0.8f).fillMaxHeight())
            Shelf(month, shown, all, pick, Modifier.weight(1f).fillMaxHeight())
        } else Column(Modifier.fillMaxSize().padding(horizontal = 14.dp)) {
            Day(shown, all, Modifier.weight(0.3f).fillMaxWidth())
            Shelf(month, shown, all, pick, Modifier.weight(0.7f).fillMaxWidth().padding(top = 8.dp, bottom = 8.dp))
        }
    }
}

/** The picked day large, its sand pouring in, and what it was made of. */
@Composable
private fun Day(date: LocalDate, all: SandDays, modifier: Modifier) {
    val ctx = LocalContext.current.applicationContext
    val day = all.days[date.toEpochDay()] ?: SandDay()
    val fill = remember(date) { Animatable(if (sandStill(ctx)) 1f else 0f) }
    LaunchedEffect(date) { fill.animateTo(1f, tween(700, easing = FastOutSlowInEasing)) }
    val hidden = Repo.budgetHidden
    val lines = buildList {
        if (day.due > 0) add("${day.done} of ${day.due} routine" to Area.ROUTINE.sandColor)
        if (day.entries > 0) add("${Fmt.masked(Fmt.money(day.spent), hidden)} spent" to Area.MONEY.sandColor)
        if (day.alarms > 0) add((if (day.alarms == 1) "Alarms rang once" else "Alarms rang ${day.alarms} times") to Area.ALARMS.sandColor)
        if (day.timers > 0) add((if (day.timers == 1) "1 timer ran out" else "${day.timers} timers ran out") to Area.TIMER.sandColor)
    }
    val name = if (date == all.today) "Today" else date.format(DateTimeFormatter.ofPattern("EEEE d"))
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(20.dp)) {
        Canvas(Modifier.weight(0.4f).fillMaxHeight().padding(vertical = 4.dp)) {
            val w = minOf(size.width, size.height * 0.75f)
            jar(bedLayers(day), SandColors, (size.width - w) / 2, 0f, w, size.height, fill.value)
        }
        Column(Modifier.weight(0.6f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(name, style = MaterialTheme.typography.titleLarge, maxLines = 1)
            if (lines.isEmpty()) Text("Nothing in this one", color = DgColors.Secondary, style = MaterialTheme.typography.bodyMedium)
            lines.forEach { (text, color) -> Text(text, color = color, style = MaterialTheme.typography.titleSmall, maxLines = 1) }
            if (all.streak > 0) Text(
                "${all.streak} day streak", Modifier.padding(top = 6.dp), color = DgColors.Secondary, style = MaterialTheme.typography.bodyMedium
            )
        }
    }
}

@Composable
private fun Shelf(month: YearMonth, shown: LocalDate, all: SandDays, onPick: (LocalDate) -> Unit, modifier: Modifier) {
    val lead = month.atDay(1).dayOfWeek.value - 1
    val cells = lead + month.lengthOfMonth()
    val rows = (cells + 6) / 7
    Column(modifier) {
        Row(Modifier.fillMaxWidth()) {
            listOf("M", "T", "W", "T", "F", "S", "S").forEach {
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { Text(it, color = DgColors.Secondary, style = MaterialTheme.typography.labelSmall) }
            }
        }
        repeat(rows) { row ->
            Row(Modifier.weight(1f).fillMaxWidth()) {
                repeat(7) { column ->
                    val n = row * 7 + column - lead + 1
                    val date = if (n in 1..month.lengthOfMonth()) month.atDay(n) else null
                    Box(Modifier.weight(1f).fillMaxHeight()) {
                        if (date != null) JarCell(date, all, date == shown, onPick)
                    }
                }
            }
        }
    }
}

@Composable
private fun JarCell(date: LocalDate, all: SandDays, on: Boolean, onPick: (LocalDate) -> Unit) {
    val day = all.days[date.toEpochDay()]
    val future = date > all.today
    val spoken = date.format(DateTimeFormatter.ofPattern("d MMMM")) + when {
        future -> ", still to come"
        day == null || day.empty -> ", empty"
        else -> ""
    }
    Column(
        Modifier.fillMaxSize().padding(2.dp).clip(MaterialTheme.shapes.small)
            .then(if (on) Modifier.background(DgColors.Tint) else Modifier)
            .clickable(enabled = !future) { onPick(date) }
            .clearAndSetSemantics { contentDescription = spoken; selected = on; onClick { onPick(date); true } }
            .padding(2.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Canvas(Modifier.weight(1f).fillMaxWidth()) {
            val w = minOf(size.width * 0.8f, size.height * 0.7f)
            val h = minOf(size.height, w * 1.6f)
            val empty = day == null || day.empty
            jar(if (empty) IntArray(5) else bedLayers(day!!), SandColors, (size.width - w) / 2, size.height - h, w, h, glass = if (future) 0.25f else 1f)
        }
        Text("${date.dayOfMonth}", color = if (future) DgColors.Muted.copy(alpha = 0.4f) else Color.Unspecified, style = MaterialTheme.typography.labelSmall, maxLines = 1)
    }
}
