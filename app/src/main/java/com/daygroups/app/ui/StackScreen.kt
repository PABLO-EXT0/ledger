package com.daygroups.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.navigation.NavController
import com.daygroups.app.domain.Routine
import com.daygroups.app.domain.Timer
import com.daygroups.app.ui.theme.Area
import com.daygroups.app.ui.theme.CardTheme
import com.daygroups.app.ui.theme.DgColors
import kotlin.math.roundToInt

/** Height of the three small cards under an open one. */
val TAB_HEIGHT = 84.dp

/** What a card says when it is not open: its [figure], with a [unit] such as AM, and one [line] about it. */
@Immutable
data class Face(val figure: String, val unit: String, val line: String)

private enum class Mode { PEEK, FULL, TAB }

/** The start of the app: four cards, one of which can take the screen while the others wait at the bottom. */
@Composable
fun StackScreen(
    open: Area?, onOpen: (Area?) -> Unit, night: Boolean, nav: NavController,
    vm: MainViewModel, routine: RoutineViewModel, budget: BudgetViewModel,
    newTimer: Boolean, onNewTimerHandled: () -> Unit
) {
    BackHandler(enabled = open != null) { onOpen(null) }
    val minute = rememberMinute()
    val routineDay by remember { derivedStateOf { Routine.routineDay(minute.value) } }
    LaunchedEffect(routineDay) { routine.settle() }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { routine.settle() }
    val pages = rememberSaveableStateHolder()
    val timers = rememberTimers()
    val close = { onOpen(null) }

    CardStack(open) { area, mode ->
        CardTheme(area.colors(night)) {
            if (area == Area.TIMER) TimerLevel(timers) else Box(Modifier.fillMaxSize().background(DgColors.Background))
            val show = { onOpen(area) }
            when (mode) {
                Mode.FULL -> pages.SaveableStateProvider(area.name) {
                    when (area) {
                        Area.ALARMS -> AlarmsPage(vm, nav, close)
                        Area.ROUTINE -> RoutinePage(routine, nav, close)
                        Area.MONEY -> MoneyPage(budget, routine, nav, close)
                        Area.TIMER -> TimerPage(timers, nav, close, newTimer, onNewTimerHandled)
                    }
                }
                Mode.PEEK -> when (area) {
                    Area.ALARMS -> Peek(area, alarmsFace(vm), show, below = alarmsCanSkip(vm)) { AlarmsAction(vm) }
                    Area.ROUTINE -> Peek(area, routineFace(routine), show) { RoutineAction(routine) }
                    Area.MONEY -> Peek(area, moneyFace(budget), show, 128.dp) { MoneyAction(nav) }
                    Area.TIMER -> Peek(area, timerFace(timers, "Timer"), show, 128.dp) { TimerAction(timers) }
                }
                Mode.TAB -> Tab(
                    area,
                    when (area) {
                        Area.ALARMS -> alarmsFace(vm)
                        Area.ROUTINE -> routineFace(routine)
                        Area.MONEY -> moneyFace(budget)
                        Area.TIMER -> timerFace(timers, "0:00")
                    }.figure,
                    show
                )
            }
        }
    }
}

/**
 * Lays the cards out and moves them between the two arrangements. Only positions and clips change while they move:
 * each card's content is measured once, at the size it ends up with.
 */
@Composable
private fun CardStack(open: Area?, card: @Composable (Area, Mode) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val density = LocalDensity.current
        val w = constraints.maxWidth.toFloat()
        val h = constraints.maxHeight.toFloat()
        val tab = with(density) { TAB_HEIGHT.toPx() }
        val target = remember(open, w, h, tab) { arrange(open, w, h, tab) }
        var from by remember { mutableStateOf(target) }
        var to by remember { mutableStateOf(target) }
        val moved = remember { Animatable(1f) }
        LaunchedEffect(target) {
            if (target == to) return@LaunchedEffect
            from = from.zip(to) { a, b -> lerp(a, b, moved.value) }
            to = target
            moved.snapTo(0f)
            moved.animateTo(1f, tween(420, easing = CubicBezierEasing(0.2f, 0.9f, 0.25f, 1f)))
        }

        Area.entries.forEachIndexed { i, area ->
            val mode = if (open == null) Mode.PEEK else if (open == area) Mode.FULL else Mode.TAB
            Box(
                Modifier.zIndex(if (mode == Mode.FULL) 1f else 0f)
                    .layout { measurable, _ ->
                        val r = lerp(from[i], to[i], moved.value)
                        val placed = measurable.measure(Constraints.fixed(r.width.roundToInt(), r.height.roundToInt()))
                        layout(placed.width, placed.height) { placed.place(r.left.roundToInt(), r.top.roundToInt()) }
                    }
                    .padding(3.dp).clip(MaterialTheme.shapes.extraLarge)
            ) {
                Crossfade(mode, animationSpec = tween(260), label = "card") { m ->
                    val r = arrange(if (m == Mode.PEEK) null else if (m == Mode.FULL) area else Area.entries.first { it != area }, w, h, tab)[i]
                    val size = with(density) { (r.width.toDp() - 6.dp) to (r.height.toDp() - 6.dp) }
                    Box(
                        Modifier.wrapContentSize(Alignment.TopStart, unbounded = true).requiredSize(size.first, size.second)
                            .then(if (m == Mode.FULL) Modifier.consumeWindowInsets(PaddingValues(bottom = TAB_HEIGHT)) else Modifier)
                    ) { card(area, m) }
                }
            }
        }
    }
}

/** Where each card goes: a stack of four (two by two on a wide screen), or one large with the rest in a row under it. */
private fun arrange(open: Area?, w: Float, h: Float, tab: Float): List<Rect> {
    var next = 0
    return Area.entries.mapIndexed { i, area ->
        when {
            open == null && w > h -> Rect(i % 2 * w / 2, i / 2 * h / 2, (i % 2 + 1) * w / 2, (i / 2 + 1) * h / 2)
            open == null -> Rect(0f, i * h / 4, w, (i + 1) * h / 4)
            open == area -> Rect(0f, 0f, w, h - tab)
            else -> Rect(next * w / 3, h - tab, (next + 1) * w / 3, h).also { next++ }
        }
    }
}

/** One closed card. With [below] the buttons get their own row, so that they do not squeeze the line of text. */
@Composable
private fun Peek(
    area: Area, face: Face, onOpen: () -> Unit, size: Dp = 142.dp, below: Boolean = false,
    actions: @Composable RowScope.() -> Unit
) {
    Column(
        Modifier.fillMaxSize().clickable(onClickLabel = "Open ${area.title}", onClick = onOpen)
            .padding(start = 18.dp, end = 12.dp, top = 12.dp, bottom = 10.dp)
    ) {
        Fig(face.figure, Modifier.weight(1f).fillMaxWidth(), face.unit, size)
        // Large text on a short screen: the second row of buttons would leave the figure no room.
        val tight = below && LocalDensity.current.fontScale > 1.15f && LocalConfiguration.current.screenHeightDp < 700
        val text = MaterialTheme.typography.bodyMedium.let { if (tight) it.copy(fontSize = 13.sp, lineHeight = 17.sp) else it }
        val line: @Composable (Modifier) -> Unit = {
            Text(
                face.line, it.padding(end = 4.dp), maxLines = 2, overflow = TextOverflow.Ellipsis,
                style = text.copy(fontWeight = FontWeight.SemiBold)
            )
        }
        if (below) line(Modifier.fillMaxWidth().padding(bottom = 4.dp))
        Row(
            Modifier.fillMaxWidth().heightIn(min = 48.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End)
        ) {
            if (!below) line(Modifier.weight(1f))
            actions()
        }
    }
}

@Composable
private fun Tab(area: Area, figure: String, onOpen: () -> Unit) {
    Column(
        Modifier.fillMaxSize().clickable(onClick = onOpen)
            .clearAndSetSemantics {
                contentDescription = "${area.title}, $figure"
                role = Role.Tab
                onClick { onOpen(); true }
            }
            .padding(horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
    ) {
        Fig(figure, size = 38.dp)
        Text(area.title, style = MaterialTheme.typography.labelSmall, maxLines = 1, modifier = Modifier.padding(top = 2.dp))
    }
}
