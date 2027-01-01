package com.daygroups.app.ui

import com.daygroups.app.Repo
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.navigation.NavController
import com.daygroups.app.R
import com.daygroups.app.domain.Routine
import com.daygroups.app.ui.sand.SandHome
import com.daygroups.app.ui.sand.SandNumber
import com.daygroups.app.ui.sand.SandRim
import com.daygroups.app.ui.sand.SandStrip
import com.daygroups.app.ui.sand.sandGround
import com.daygroups.app.ui.theme.Look
import com.daygroups.app.ui.theme.Area
import com.daygroups.app.ui.theme.CardTheme
import com.daygroups.app.ui.theme.DgColors
import com.daygroups.app.ui.theme.LocalPalette
import java.time.format.DateTimeFormatter

/** Height of the bar under an open page. */
val DOCK_HEIGHT = 66.dp

/**
 * What an area says at the start of the app: its [figure], with a [unit] such as AM, what that is ([title]), one [line]
 * more about it, and a picture of it. A [note] takes a line of its own under those, led by the [day] when that has to
 * be seen at a glance.
 */
@Immutable
data class Face(val figure: String, val unit: String, val title: String, val line: String, val strip: Strip? = null,
    val day: String = "", val note: String = ""
) {
    val spoken get() = listOf("$figure $unit".trim(), title, line, day, note).filter { it.isNotEmpty() }.joinToString(", ")

    companion object { val Empty = Face("", "", "", "") }
}

/** The start of the app where the web screens cannot be shown: all four areas, or one of them open with a bar to the others. */
@Composable
fun StackScreen(
    open: Area?, onOpen: (Area?) -> Unit, nav: NavController,
    vm: MainViewModel, routine: RoutineViewModel, budget: BudgetViewModel,
    newTimer: Boolean, onNewTimerHandled: () -> Unit
) {
    // In the Classic look this is the start of the app, on a wall of dots.
    val wall = if (LocalPalette.current.classic && !LocalPalette.current.sand) rememberDotWall() else null
    BackHandler(enabled = open != null) { onOpen(null) }
    val minute = rememberMinute()
    val routineDay by remember { derivedStateOf { Routine.routineDay(minute.value) } }
    LaunchedEffect(routineDay) { routine.settle() }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { routine.settle() }
    val pages = rememberSaveableStateHolder()
    val timers = rememberTimers()

    CompositionLocalProvider(LocalWall provides wall) {
        Backdrop(wall, open) {
            key(open) {
                val shown = remember { Animatable(0f) }
                LaunchedEffect(Unit) { shown.animateTo(1f, tween(280)) }
                Box(Modifier.fillMaxSize().graphicsLayer { alpha = shown.value }) {
                    if (open == null) { if (Look.sand) SandHome(onOpen, nav, vm, routine, budget, timers) else Home(onOpen, nav, vm, routine, budget, timers) }
                    else CardTheme(open.colors) {
                        Column(Modifier.fillMaxSize().then(if (Look.sand) Modifier.sandGround() else Modifier)) {
                            Box(Modifier.weight(1f).consumeWindowInsets(PaddingValues(bottom = DOCK_HEIGHT))) {
                                pages.SaveableStateProvider(open.name) {
                                    when (open) {
                                        Area.ALARMS -> AlarmsPage(vm, nav)
                                        Area.ROUTINE -> RoutinePage(routine, nav)
                                        Area.MONEY -> MoneyPage(budget, routine, nav)
                                        Area.TIMER -> TimerPage(timers, nav, newTimer, onNewTimerHandled)
                                    }
                                }
                            }
                            Dock(open, onOpen)
                        }
                    }
                }
            }
        }
    }
}

/** The dots behind everything in the Classic look; nothing in Jelly. */
@Composable
private fun Backdrop(wall: DotWall?, open: Area?, content: @Composable () -> Unit) {
    if (wall != null) DotWallBox(wall, open, content = content) else Box(Modifier.fillMaxSize()) { content() }
}

@Composable
internal fun Home(
    onOpen: (Area?) -> Unit, nav: NavController,
    vm: MainViewModel, routine: RoutineViewModel, budget: BudgetViewModel, timers: TimerClock
) {
    val now by rememberMinute()
    // The same stored choice as the eye on the money page.
    var hidden by remember { mutableStateOf(Repo.budgetHidden) }
    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().height(52.dp).background(DgColors.Background).padding(start = 22.dp, end = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                now.format(DateTimeFormatter.ofPattern("EEEE d MMMM")), Modifier.weight(1f), color = DgColors.Secondary,
                style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            IconButton(onClick = { nav.navigate("settings") }) { Icon(painterResource(R.drawable.ic_settings), "Settings") }
        }
        val config = LocalConfiguration.current
        val wide = config.screenWidthDp > config.screenHeightDp
        val tight = config.screenHeightDp / (if (wide) 2 else 4) < 190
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
    }
}

/** One area at the start of the app; tapping it anywhere but on its buttons opens it. */
@Composable
internal fun AreaRow(area: Area, face: Face, onOpen: () -> Unit, modifier: Modifier, actions: @Composable () -> Unit) {
    val classic = LocalPalette.current.classic
    val sand = LocalPalette.current.sand
    Column(
        // The wall shows through in Classic.
        modifier.then(if (classic) Modifier else Modifier.background(DgColors.Background)).clickable(interactionSource = null, indication = null, onClickLabel = "Open ${area.title}", onClick = onOpen)
            .semantics { contentDescription = "${area.title}: ${face.spoken}" }
            .padding(start = 22.dp, end = 18.dp, bottom = 6.dp)
    ) {
        Row(Modifier.fillMaxWidth().clearAndSetSemantics { }, verticalAlignment = Alignment.CenterVertically) {
            val back = if (sand) Modifier else Modifier.background(DgColors.Background)
            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    face.title, back.weight(1f, fill = false).padding(end = 7.dp),
                    style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis
                )
                if (face.line.isNotEmpty()) Text(
                    face.line, back.padding(end = 7.dp), color = DgColors.Secondary,
                    style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis
                )
            }
            if (face.unit.isNotEmpty()) Text(
                face.unit, back.padding(start = 7.dp), color = DgColors.Accent, style = MaterialTheme.typography.titleSmall, maxLines = 1
            )
        }
        if (face.note.isNotEmpty()) Row(
            Modifier.fillMaxWidth().padding(top = 2.dp).clearAndSetSemantics { },
            horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically
        ) {
            if (face.day.isNotEmpty()) Text(
                face.day,
                Modifier.background(MaterialTheme.colorScheme.primary, MaterialTheme.shapes.small).padding(horizontal = 8.dp),
                color = MaterialTheme.colorScheme.onPrimary, style = MaterialTheme.typography.titleMedium, maxLines = 1
            )
            Text(
                face.note, if (sand) Modifier else Modifier.background(DgColors.Background), color = DgColors.Secondary,
                style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis
            )
        }
        Row(Modifier.weight(1f).fillMaxWidth().padding(top = 4.dp, bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (sand) SandNumber(face.figure, Modifier.weight(1f).fillMaxHeight())
            else if (classic) DotNumber(area, face.figure, 15, Modifier.weight(1f).fillMaxHeight())
            else Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.CenterStart) { HeroFigure(area, face.figure, 96.dp) }
            Column(
                Modifier.fillMaxHeight(), horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically)
            ) { actions() }
        }
        if (sand) SandStrip(face.strip) else if (classic) DotStrip(area, face.strip) else StripPicture(face.strip)
    }
}

/** The way back to all four, and straight to the others. */
@Composable
private fun Dock(open: Area, onOpen: (Area?) -> Unit) {
    Column(Modifier.fillMaxWidth().background(DgColors.Background)) {
        if (LocalPalette.current.sand) SandRim() else Spacer(Modifier.fillMaxWidth().height(1.dp).background(DgColors.Tint))
        Row(Modifier.fillMaxWidth().height(DOCK_HEIGHT - 1.dp).padding(horizontal = 6.dp)) {
            DockItem("All", R.drawable.ic_all, "Show all four", false, Modifier.weight(1f)) { onOpen(null) }
            Area.entries.forEach { a ->
                val icon = when (a) {
                    Area.ALARMS -> R.drawable.ic_alarms
                    Area.ROUTINE -> R.drawable.ic_routine
                    Area.MONEY -> R.drawable.ic_budget
                    Area.TIMER -> R.drawable.ic_timer
                }
                DockItem(a.title, icon, a.title, a == open, Modifier.weight(1f)) { onOpen(a) }
            }
        }
    }
}

@Composable
private fun DockItem(text: String, icon: Int, description: String, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val color = if (on) DgColors.Accent else DgColors.Secondary
    Column(
        modifier.fillMaxHeight().clickable(interactionSource = null, indication = null, onClick = onClick)
            .clearAndSetSemantics {
                contentDescription = description
                role = Role.Tab
                selected = on
                onClick { onClick(); true }
            },
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically)
    ) {
        Icon(painterResource(icon), null, Modifier.size(24.dp), tint = color)
        Text(
            text, color = color, maxLines = 1, softWrap = false,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = if (on) FontWeight.Bold else FontWeight.SemiBold)
        )
    }
}
