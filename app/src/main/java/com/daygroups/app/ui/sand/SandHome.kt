package com.daygroups.app.ui.sand

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.daygroups.app.R
import com.daygroups.app.Repo
import com.daygroups.app.ui.AlarmsAction
import com.daygroups.app.ui.AreaRow
import com.daygroups.app.ui.BudgetViewModel
import com.daygroups.app.ui.MainViewModel
import com.daygroups.app.ui.MoneyAction
import com.daygroups.app.ui.RoutineAction
import com.daygroups.app.ui.RoutineViewModel
import com.daygroups.app.ui.TimerAction
import com.daygroups.app.ui.TimerClock
import com.daygroups.app.ui.alarmsFace
import com.daygroups.app.ui.moneyFace
import com.daygroups.app.ui.rememberMinute
import com.daygroups.app.ui.routineFace
import com.daygroups.app.ui.theme.Area
import com.daygroups.app.ui.theme.CardTheme
import com.daygroups.app.ui.theme.DgColors
import com.daygroups.app.ui.timerFace
import java.time.format.DateTimeFormatter

/** The start of the app in Sand: the four areas, and under them the bed that collects the day. */
@Composable
internal fun SandHome(
    onOpen: (Area?) -> Unit, nav: NavController,
    vm: MainViewModel, routine: RoutineViewModel, budget: BudgetViewModel, timers: TimerClock
) {
    val ctx = LocalContext.current.applicationContext
    val haptic = LocalHapticFeedback.current
    val now by rememberMinute()
    var hidden by remember { mutableStateOf(Repo.budgetHidden) }
    val sand = rememberSandDays(routine, budget)
    val data = sand.now
    val loaded = routine.data.value != null && routine.days.value != null && budget.data.value != null
    var celebrate by remember { mutableIntStateOf(0) }
    LaunchedEffect(sand.streak, loaded) {
        if (loaded && streakGrew(ctx, sand.streak)) {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            celebrate++
        }
    }
    val jars = { nav.navigate("jars") }
    val config = LocalConfiguration.current
    val wide = config.screenWidthDp > config.screenHeightDp
    val tight = (config.screenHeightDp - 120) / (if (wide) 2 else 4) < 180
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().height(52.dp).padding(start = 22.dp, end = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                now.format(DateTimeFormatter.ofPattern(if (config.screenWidthDp < 400) "EEE d MMM" else "EEEE d MMMM")), Modifier.weight(1f),
                color = DgColors.Secondary, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            if (sand.streak > 0) Text(
                "${sand.streak} day streak",
                Modifier.clip(MaterialTheme.shapes.large).background(Area.ROUTINE.sandColor.copy(alpha = 0.18f))
                    .clickable(onClickLabel = "Open the jars", onClick = jars)
                    .padding(horizontal = 12.dp, vertical = 10.dp)
                    .clearAndSetSemantics { contentDescription = "Routine finished ${sand.streak} days in a row. Opens the jars" },
                color = Area.ROUTINE.sandColor, style = MaterialTheme.typography.labelMedium, maxLines = 1
            )
            Spacer(Modifier.width(2.dp))
            IconButton(onClick = jars) { Icon(painterResource(R.drawable.ic_jar), "Jars") }
            IconButton(onClick = { nav.navigate("settings") }) { Icon(painterResource(R.drawable.ic_settings), "Settings") }
        }
        val row: @Composable (Area, Modifier) -> Unit = { area, modifier ->
            CardTheme(area.colors) {
                val show = { onOpen(area) }
                when (area) {
                    Area.ALARMS -> AreaRow(area, alarmsFace(vm), show, modifier) { AlarmsAction(vm, tight) }
                    Area.ROUTINE -> AreaRow(area, routineFace(routine), show, modifier) { RoutineAction(routine) }
                    Area.MONEY -> AreaRow(area, moneyFace(budget, hidden), show, modifier) { MoneyAction(nav, tight, hidden) { hidden = !hidden; Repo.budgetHidden = hidden } }
                    Area.TIMER -> AreaRow(area, timerFace(timers), show, modifier) { TimerAction(timers, tight) }
                }
            }
        }
        if (wide) Area.entries.chunked(2).forEach { pair ->
            Row(Modifier.weight(1f).fillMaxWidth()) { pair.forEach { row(it, Modifier.weight(1f).fillMaxHeight()) } }
        } else Area.entries.forEach { row(it, Modifier.weight(1f).fillMaxWidth()) }
        // Lower where every bit of height counts.
        val bed = if (config.screenHeightDp < 520) 34.dp else if (tight) 58.dp else 96.dp
        SandBed(
            DayBed.bed, if (loaded) bedLayers(data) else null, celebrate,
            "Today's sand: ${data.done} routine done, ${data.entries} spends, ${data.alarms} alarms, ${data.timers} timers",
            Modifier.fillMaxWidth().height(bed), jars
        )
    }
}
