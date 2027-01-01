@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.daygroups.app.ui

import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableLongState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.NavController
import com.daygroups.app.R
import com.daygroups.app.Repo
import com.daygroups.app.domain.Preset
import com.daygroups.app.domain.Timer
import com.daygroups.app.domain.Timers
import com.daygroups.app.ui.sand.SandHourglass
import com.daygroups.app.ui.theme.LocalPalette
import com.daygroups.app.ui.theme.Area
import com.daygroups.app.ui.theme.DgColors
import com.daygroups.app.util.Fmt
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.delay

private val QUICK = listOf(5, 10, 15, 20, 25, 30) // minutes

private fun lengthText(seconds: Int) =
    if (seconds % 60 == 0 && seconds < 3600) "${seconds / 60} min" else Timers.clock(seconds * 1000L)

private fun title(p: Preset) = p.name.ifEmpty { lengthText(p.seconds) }

/** The running timers and the clock they are read against; ticks only while something runs. */
@Stable
class TimerClock(picked: MutableLongState) {
    var timers by mutableStateOf(Repo.timers())
        private set
    var now by mutableLongStateOf(System.currentTimeMillis())
        private set
    /** The timer that was tapped or last changed; it is shown large until another one starts. */
    var picked by picked

    val ordered get() = Timers.ordered(timers, now)
    val main: Timer? get() = ordered.let { list -> list.find { it.id == picked } ?: list.firstOrNull() }

    fun refresh() {
        now = System.currentTimeMillis()
        timers = Repo.timers()
    }

    fun start(seconds: Int, name: String = "") {
        Repo.startTimer(seconds, name)
        picked = 0L
        refresh()
    }

    /** Keeps [t] in front: pausing or adding time must not swap another timer under the thumb. */
    fun change(t: Timer, action: (Long) -> Unit) {
        picked = main?.id ?: 0L
        action(t.id)
        refresh()
    }

    fun toggle(t: Timer) = change(t) { if (t.paused) Repo.resumeTimer(it) else Repo.pauseTimer(it) }

    fun cancel(t: Timer, undo: Undo) = TapGuard.timerCancel.run {
        refresh()
        val left = t.remaining(now)
        Repo.cancelTimer(t.id)
        refresh()
        undo.offer("Timer canceled", { Repo.restoreTimer(t, left); refresh() })
    }
}

@Composable
fun rememberTimers(): TimerClock {
    val picked = rememberSaveable { mutableLongStateOf(0L) }
    val clock = remember { TimerClock(picked) }
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(owner) {
        owner.repeatOnLifecycle(Lifecycle.State.STARTED) { while (true) { clock.refresh(); delay(250) } }
    }
    // Covers the notification permission having just been granted.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { Repo.showTimers() }
    return clock
}

@Composable
fun timerFace(clock: TimerClock): Face {
    val is24 = is24Hour()
    val t = clock.main ?: return Face("Go", "", "Timer", "start one", Strip.Level(0f, false))
    val others = clock.ordered.size - 1
    return Face(
        Timers.clock(t.remaining(clock.now)), "", nameOf(t),
        (if (t.paused) "paused" else endText(t, is24)) + if (others > 0) ", $others more" else "", levelOf(t, clock.now)
    )
}

private fun levelOf(t: Timer, now: Long) = Strip.Level(t.fraction(now), !t.paused)

private fun endText(t: Timer, is24: Boolean): String {
    val at = Instant.ofEpochMilli(t.end).atZone(ZoneId.systemDefault())
    return "ends ${Fmt.time(at.hour, at.minute, is24)}"
}

private fun nameOf(t: Timer) = t.name.ifEmpty { if (t.total > 0) lengthText((t.total / 1000).toInt()) else "Timer" }

/** The timer's buttons at the start of the app; [tight] puts them side by side where the row is low. */
@Composable
fun TimerAction(clock: TimerClock, tight: Boolean) {
    val requestNotif = rememberNotifRequester()
    val undo = LocalUndo.current
    val t = clock.main
    if (t != null) {
        val pause: @Composable () -> Unit = { GoButton(if (t.paused) "Resume" else "Pause", { clock.toggle(t) }) }
        val cancel: @Composable () -> Unit = {
            GoButton(
                if (tight) "" else "Cancel", { clock.cancel(t, undo) }, icon = if (tight) R.drawable.ic_close else null,
                description = "Cancel timer", main = false
            )
        }
        if (tight) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { cancel(); pause() } else { pause(); cancel() }
    } else Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(5, 10, 25).forEach { m ->
            // These take Cancel's place, so a double tap on it must not start a timer.
            GoButton("$m", { TapGuard.timerCancel.run { requestNotif(); clock.start(m * 60) } }, description = "Start $m minutes")
        }
    }
}

@Composable
fun TimerPage(clock: TimerClock, nav: NavController, openNew: Boolean, onOpenNewHandled: () -> Unit) {
    var presets by remember { mutableStateOf(Repo.timerPresets) }
    var editing by rememberSaveable { mutableStateOf(false) }
    // null = closed, "" = new timer, otherwise the saved timer being changed.
    var sheet by rememberSaveable { mutableStateOf<String?>(null) }
    val requestNotif = rememberNotifRequester()
    val undo = LocalUndo.current
    val is24 = is24Hour()

    LaunchedEffect(openNew) {
        if (openNew) {
            sheet = ""
            onOpenNewHandled()
        }
    }

    fun start(seconds: Int, name: String = "") {
        requestNotif()
        clock.start(seconds, name)
    }

    fun savePresets(list: List<Preset>) {
        presets = list.distinct().sortedBy { it.seconds }
        Repo.timerPresets = presets
        if (presets.isEmpty()) editing = false
    }

    fun state(t: Timer) = if (t.paused) "Paused" else endText(t, is24).replaceFirstChar { it.uppercase() }

    Page(
        Area.TIMER.title, null,
        actions = { IconButton(onClick = { nav.navigate("settings") }) { Icon(painterResource(R.drawable.ic_settings), "Settings") } }
    ) {
        val main = clock.main
        LazyColumn(
            Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 6.dp, bottom = 28.dp)
        ) {
            item(key = "main") {
                Column {
                    val figure = if (main == null) "Go" else Timers.clock(main.remaining(clock.now))
                    Hero(Area.TIMER, figure, if (main == null) Strip.Level(0f, false) else levelOf(main, clock.now), figure)
                    Say(if (main == null) "Tap the minutes\nand it starts" else "${nameOf(main)}\n${state(main)}")
                    if (main != null && LocalPalette.current.sand && LocalConfiguration.current.screenHeightDp >= 700) SandHourglass(
                        main.fraction(clock.now), !main.paused, Modifier.fillMaxWidth().height(150.dp).padding(bottom = 10.dp)
                    )
                    if (main != null) MainButtons(
                        main,
                        onAdd = { clock.change(main) { Repo.addMinute(it) } },
                        onToggle = { clock.toggle(main) },
                        onRestart = { clock.change(main) { Repo.restartTimer(it) } },
                        onCancel = { clock.cancel(main, undo) }
                    )
                }
            }
            items(clock.ordered.filter { it.id != main?.id }, key = { it.id }) { t ->
                RuledRow(onClick = { clock.picked = t.id }, onClickLabel = "Show large") {
                    Column(Modifier.weight(1f)) {
                        Text(nameOf(t), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(state(t), style = MaterialTheme.typography.bodySmall)
                    }
                    Text(Timers.clock(t.remaining(clock.now)), style = MaterialTheme.typography.headlineLarge, maxLines = 1)
                    IconButton(onClick = { clock.toggle(t) }) {
                        Icon(painterResource(if (t.paused) R.drawable.ic_play else R.drawable.ic_pause), if (t.paused) "Resume" else "Pause")
                    }
                }
            }
            item(key = "quick") {
                Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(11.dp)) {
                    QUICK.chunked(3).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(11.dp)) {
                            row.forEach { m -> Minutes(m, Modifier.weight(1f)) { start(m * 60) } }
                        }
                    }
                    WideButton({ sheet = "" }, Modifier.fillMaxWidth()) { Text("Other length") }
                }
            }
            if (presets.isNotEmpty()) {
                item(key = "saved") { SectionTitle("Saved", if (editing) "Done" else "Edit", onTrailing = { editing = !editing }) }
                items(presets, key = { "p${it.seconds}:${it.name}" }) { p ->
                    RuledRow(
                        onClick = { if (editing) sheet = Timers.formatPresets(listOf(p)) else start(p.seconds, p.name) },
                        onClickLabel = if (editing) "Change" else "Start"
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(title(p), style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            if (p.name.isNotEmpty()) Text(lengthText(p.seconds), style = MaterialTheme.typography.bodySmall)
                        }
                        if (editing) IconButton(onClick = {
                            savePresets(presets - p)
                            // Written straight to storage: the screen may be gone by the time Undo is tapped.
                            undo.offer("Saved timer removed", {
                                // Only this one comes back; timers saved in the meantime stay.
                                presets = Timers.addPreset(Repo.timerPresets, p)
                                Repo.timerPresets = presets
                            })
                        }) { Icon(Icons.Default.Close, "Remove ${title(p)}") }
                        else Icon(painterResource(R.drawable.ic_play), null, Modifier.padding(12.dp).size(24.dp))
                    }
                }
            }
        }
    }

    sheet?.let { key ->
        val old = Timers.parsePresets(key).firstOrNull()
        TimerSheet(
            old,
            onDismiss = { sheet = null },
            onSave = { p ->
                savePresets(if (old == null) presets + p else presets - old + p)
                sheet = null
            },
            onStart = { p -> sheet = null; start(p.seconds, p.name) }
        )
    }
}

@Composable
private fun MainButtons(t: Timer, onAdd: () -> Unit, onToggle: () -> Unit, onRestart: () -> Unit, onCancel: () -> Unit) {
    val restart = t.paused && t.total > 0
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (!restart) WideButton(onCancel, Modifier.weight(1f)) { Text("Cancel", maxLines = 1) }
            WideButton(onAdd, Modifier.weight(1f)) { Text("+1 min", maxLines = 1) }
            WideButton(onToggle, Modifier.weight(1f), primary = true) { Text(if (t.paused) "Resume" else "Pause", maxLines = 1) }
        }
        if (restart) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            WideButton(onCancel, Modifier.weight(1f)) { Text("Cancel", maxLines = 1) }
            WideButton(onRestart, Modifier.weight(1f)) { Text("Restart", maxLines = 1) }
        }
    }
}

@Composable
private fun Minutes(minutes: Int, modifier: Modifier, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    Column(
        modifier.height(84.dp).squish(source).gel(corner = 38.dp, bevel = 21.dp)
            .clickable(source, null, role = Role.Button, onClick = onClick)
            .clearAndSetSemantics { contentDescription = "Start $minutes minutes"; role = Role.Button; onClick { onClick(); true } },
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
    ) {
        Fig("$minutes", size = 38.dp)
        Text("min", color = DgColors.Secondary, style = MaterialTheme.typography.labelSmall)
    }
}

/** New timer, or a change to a saved one: type the time, optionally name it. */
@Composable
private fun TimerSheet(old: Preset?, onDismiss: () -> Unit, onSave: (Preset) -> Unit, onStart: (Preset) -> Unit) {
    var digits by rememberSaveable { mutableStateOf(Timers.digits(old?.seconds ?: 0)) }
    var name by rememberSaveable { mutableStateOf(old?.name.orEmpty()) }
    val seconds = Timers.seconds(digits)
    fun result() = Preset(seconds, name.trim())

    LedgerSheet(if (old == null) "New timer" else "Saved timer", onDismiss) {
        val padded = digits.padStart(6, '0').chunked(2)
        Column(Modifier.clearAndSetSemantics { contentDescription = "${padded[0]} hours ${padded[1]} minutes ${padded[2]} seconds" }) {
            Fig(padded.joinToString(":"), Modifier.fillMaxWidth(), size = 110.dp)
            Text("Hours, minutes, seconds", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 4.dp))
        }
        LedgerField(name, "Name (optional)", { name = it.take(40) })
        if (!WindowInsets.isImeVisible) NumberPad(
            corner = "00", onCorner = { digits = Timers.type(digits, "00") },
            onDigit = { digits = Timers.type(digits, it) }, onErase = { digits = digits.dropLast(1) }
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            WideButton({ onSave(result()) }, Modifier.weight(1f), enabled = seconds > 0) { Text("Save") }
            WideButton({ onStart(result()) }, Modifier.weight(1.6f), primary = true, enabled = seconds > 0) { Text("Start") }
        }
    }
}
