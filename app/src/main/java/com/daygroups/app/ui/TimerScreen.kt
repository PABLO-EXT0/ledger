@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.daygroups.app.ui

import android.text.format.DateFormat
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import com.daygroups.app.ui.theme.DgColors
import com.daygroups.app.util.Fmt
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.delay

private val QUICK = listOf(5, 10, 15, 20, 25, 30) // minutes

private fun duration(seconds: Int) = Timers.clock(seconds * 1000L)

private fun title(p: Preset) =
    p.name.ifEmpty { if (p.seconds % 60 == 0 && p.seconds < 3600) "${p.seconds / 60} min" else duration(p.seconds) }

@Composable
fun TimerScreen(nav: NavController? = null, openNew: Boolean = false, onOpenNewHandled: () -> Unit = {}) {
    var timers by remember { mutableStateOf(Repo.timers()) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var presets by remember { mutableStateOf(Repo.timerPresets) }
    var picked by rememberSaveable { mutableLongStateOf(0L) }
    var editing by rememberSaveable { mutableStateOf(false) }
    // null = closed, "" = new timer, otherwise the saved timer being changed.
    var sheet by rememberSaveable { mutableStateOf<String?>(null) }
    val requestNotif = rememberNotifRequester()
    val undo = LocalUndo.current
    val ctx = LocalContext.current
    val is24 = remember { DateFormat.is24HourFormat(ctx) }

    fun refresh() {
        now = System.currentTimeMillis()
        timers = Repo.timers()
    }

    val owner = LocalLifecycleOwner.current
    LaunchedEffect(owner) {
        owner.repeatOnLifecycle(Lifecycle.State.STARTED) { while (true) { refresh(); delay(250) } }
    }
    // Covers the notification permission having just been granted.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { Repo.showTimers() }

    LaunchedEffect(openNew) {
        if (openNew) {
            sheet = ""
            onOpenNewHandled()
        }
    }

    fun start(seconds: Int, name: String = "") {
        requestNotif()
        Repo.startTimer(seconds, name)
        picked = 0L
        refresh()
    }

    fun savePresets(list: List<Preset>) {
        presets = list.distinct().sortedBy { it.seconds }
        Repo.timerPresets = presets
        if (presets.isEmpty()) editing = false
    }

    fun ends(t: Timer): String {
        val at = Instant.ofEpochMilli(t.end).atZone(ZoneId.systemDefault())
        return Fmt.time(at.hour, at.minute, is24)
    }

    fun toggle(t: Timer) {
        if (t.paused) Repo.resumeTimer(t.id) else Repo.pauseTimer(t.id)
        refresh()
    }

    val ordered = Timers.ordered(timers, now)
    val main = ordered.find { it.id == picked } ?: ordered.firstOrNull()
    val running = ordered.count { !it.paused }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(undo.state) },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { sheet = "" },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                shape = CircleShape
            ) { Icon(painterResource(R.drawable.ic_add), "New timer") }
        }
    ) { pad ->
        LazyColumn(
            Modifier.fillMaxSize().padding(pad),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 96.dp)
        ) {
            item(key = "title") {
                Row(
                    Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Timer", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.semantics { heading() })
                        Text(
                            when {
                                running > 0 -> "$running running"
                                ordered.isNotEmpty() -> "${ordered.size} paused"
                                else -> "Nothing running"
                            },
                            color = DgColors.Secondary, style = MaterialTheme.typography.bodySmall
                        )
                    }
                    if (nav != null) IconButton(onClick = { nav.navigate("settings") }) {
                        Icon(painterResource(R.drawable.ic_settings), "Settings", tint = DgColors.Secondary)
                    }
                }
            }
            if (main != null) item(key = "main") {
                MainTimer(
                    main, now, if (main.paused) "Paused" else "Ends ${ends(main)}",
                    // Holding it picked: pausing or adding time must not swap another timer under the thumb.
                    onAdd = { picked = main.id; Repo.addMinute(main.id); refresh() },
                    onToggle = { picked = main.id; toggle(main) },
                    onRestart = { picked = main.id; Repo.restartTimer(main.id); refresh() },
                    onCancel = {
                        val snapshot = main
                        val leftAtCancel = main.remaining(now)
                        Repo.cancelTimer(main.id)
                        refresh()
                        undo.offer("Timer canceled", { Repo.restoreTimer(snapshot, leftAtCancel); refresh() })
                    }
                )
            }
            items(ordered.filter { it.id != main?.id }, key = { it.id }) { t ->
                OtherTimer(t, now, if (t.paused) "Paused" else "Ends ${ends(t)}", { picked = t.id }, { picked = main?.id ?: 0L; toggle(t) })
            }
            item(key = "quick") {
                Column {
                    SectionTitle("Quick start")
                    QUICK.chunked(3).forEach { row ->
                        Row { row.forEachIndexed { i, m -> QuickCell(m, ruledRight = i < 2) { start(m * 60) } } }
                    }
                }
            }
            if (presets.isNotEmpty()) {
                item(key = "saved") {
                    SectionTitle("Saved", if (editing) "Done" else "Edit", onTrailing = { editing = !editing })
                }
                items(presets, key = { "p${it.seconds}:${it.name}" }) { p ->
                    RuledRow(
                        onClick = { if (editing) sheet = Timers.formatPresets(listOf(p)) else start(p.seconds, p.name) },
                        onClickLabel = if (editing) "Change" else "Start"
                    ) {
                        Text(title(p), Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(duration(p.seconds), style = MaterialTheme.typography.titleLarge.copy(fontSize = 18.sp), maxLines = 1)
                        if (editing) IconButton(onClick = {
                            val before = presets
                            savePresets(presets - p)
                            // Written straight to storage: the screen may be gone by the time Undo is tapped.
                            undo.offer("Saved timer removed", {
                                Repo.timerPresets = before
                                presets = before
                            })
                        }) { Icon(Icons.Default.Close, "Remove ${title(p)}", tint = DgColors.Secondary) }
                        else Circle(R.drawable.ic_play)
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

/** A gold-ringed icon, the look of the small round buttons in a row. */
@Composable
private fun Circle(icon: Int, description: String? = null) {
    Box(Modifier.size(36.dp).border(1.dp, MaterialTheme.colorScheme.primary, CircleShape), contentAlignment = Alignment.Center) {
        Icon(painterResource(icon), description, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
    }
}

@Composable
private fun MainTimer(
    t: Timer, now: Long, state: String,
    onAdd: () -> Unit, onToggle: () -> Unit, onRestart: () -> Unit, onCancel: () -> Unit
) {
    val clock = Timers.clock(t.remaining(now))
    Column(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 8.dp)) {
        Text(
            if (t.name.isEmpty()) state else "${t.name} · ${state.replaceFirstChar { it.lowercase() }}",
            color = DgColors.Secondary, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis
        )
        // Hours need a smaller figure to stay on one line.
        BigTime(clock.padStart(5, '0'), height = if (clock.length > 5) 68.dp else 88.dp)
        TickRuler(t.fraction(now), if (t.paused) DgColors.Muted else DgColors.Gold, Modifier.padding(top = 4.dp).height(14.dp))
        Row(Modifier.fillMaxWidth().padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Outline("+1 min", onClick = onAdd)
            Filled(if (t.paused) "Resume" else "Pause", if (t.paused) R.drawable.ic_play else R.drawable.ic_pause, onClick = onToggle)
            if (!(t.paused && t.total > 0)) Outline("Cancel", onClick = onCancel)
        }
        if (t.paused && t.total > 0) {
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Outline("Restart", onClick = onRestart)
                Outline("Cancel", onClick = onCancel)
            }
        }
    }
}

@Composable
private fun RowScope.Outline(text: String, enabled: Boolean = true, onClick: () -> Unit) {
    OutlinedButton(
        onClick, Modifier.weight(1f).heightIn(min = 48.dp), enabled = enabled, shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, DgColors.Hairline),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = DgColors.Text),
        contentPadding = PaddingValues(horizontal = 8.dp)
    ) { Text(text, maxLines = 1, softWrap = false) }
}

@Composable
private fun RowScope.Filled(text: String, icon: Int, weight: Float = 1f, enabled: Boolean = true, onClick: () -> Unit) {
    Button(
        onClick, Modifier.weight(weight).heightIn(min = 48.dp), enabled = enabled, shape = MaterialTheme.shapes.medium,
        contentPadding = PaddingValues(horizontal = 8.dp)
    ) {
        Icon(painterResource(icon), null, Modifier.padding(end = 6.dp).size(16.dp))
        Text(text, maxLines = 1, softWrap = false)
    }
}

@Composable
private fun OtherTimer(t: Timer, now: Long, state: String, onPick: () -> Unit, onToggle: () -> Unit) {
    Column(Modifier.fillMaxWidth().clickable(onClickLabel = "Show large", onClick = onPick).hairline().padding(vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f)) {
                Text(t.name.ifEmpty { "Timer" }, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(state, color = DgColors.Muted, style = MaterialTheme.typography.bodySmall)
            }
            Text(
                Timers.clock(t.remaining(now)), style = MaterialTheme.typography.headlineMedium,
                color = if (t.paused) DgColors.Muted else DgColors.Text, maxLines = 1
            )
            IconButton(onClick = onToggle) {
                Circle(if (t.paused) R.drawable.ic_play else R.drawable.ic_pause, if (t.paused) "Resume" else "Pause")
            }
        }
        TickRuler(t.fraction(now), if (t.paused) DgColors.Muted else DgColors.Gold, Modifier.padding(top = 4.dp).height(8.dp))
    }
}

@Composable
private fun RowScope.QuickCell(minutes: Int, ruledRight: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.weight(1f)
            .clickable(role = Role.Button, onClick = onClick)
            .clearAndSetSemantics { contentDescription = "Start $minutes minutes"; this.role = Role.Button; this.onClick { onClick(); true } }
            .hairline()
            .drawBehind {
                if (ruledRight) {
                    val w = 1.dp.toPx()
                    drawLine(DgColors.Hairline, Offset(size.width - w / 2, 0f), Offset(size.width - w / 2, size.height), w)
                }
            }
            .heightIn(min = 68.dp).padding(vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Row {
            Text("$minutes", style = MaterialTheme.typography.headlineMedium.copy(fontSize = 30.sp), modifier = Modifier.alignByBaseline())
            Text(" min", style = MaterialTheme.typography.bodySmall, color = DgColors.Muted, modifier = Modifier.alignByBaseline())
        }
    }
}

/** New timer, or a change to a saved one: type the time, optionally name it. */
@Composable
private fun TimerSheet(old: Preset?, onDismiss: () -> Unit, onSave: (Preset) -> Unit, onStart: (Preset) -> Unit) {
    var digits by rememberSaveable { mutableStateOf(Timers.digits(old?.seconds ?: 0)) }
    var name by rememberSaveable { mutableStateOf(old?.name.orEmpty()) }
    val seconds = Timers.seconds(digits)
    fun result() = Preset(seconds, name.trim())

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(Modifier.imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 16.dp)) {
            SectionTitle(if (old == null) "New timer" else "Saved timer")
            TypedTime(digits)
            TextField(
                name, { name = it.take(40) }, placeholder = { Text("Name, optional") }, singleLine = true,
                modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Name, optional" },
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent,
                    unfocusedIndicatorColor = DgColors.Hairline
                )
            )
            if (!WindowInsets.isImeVisible) NumberPad(
                corner = "00", onCorner = { digits = Timers.type(digits, "00") },
                onDigit = { digits = Timers.type(digits, it) }, onErase = { digits = digits.dropLast(1) }, ruled = true
            )
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Outline("Save", enabled = seconds > 0) { onSave(result()) }
                Filled("Start", R.drawable.ic_play, weight = 2f, enabled = seconds > 0) { onStart(result()) }
            }
        }
    }
}

/** The typed digits as 00h 00m 00s. Sized in dp so a large system font cannot wrap it. */
@Composable
private fun TypedTime(digits: String) {
    val padded = digits.padStart(6, '0')
    val parts = listOf(padded.substring(0, 2), padded.substring(2, 4), padded.substring(4))
    val size = with(LocalDensity.current) { 56.dp.toSp() }
    val color = if (digits.isEmpty()) DgColors.Muted else MaterialTheme.colorScheme.primary
    Row(
        Modifier.fillMaxWidth().padding(vertical = 8.dp)
            .clearAndSetSemantics { contentDescription = "${parts[0]} hours ${parts[1]} minutes ${parts[2]} seconds" },
        horizontalArrangement = Arrangement.Center
    ) {
        parts.zip(listOf("h", "m", "s")).forEach { (n, unit) ->
            Text(
                n, color = color, maxLines = 1, modifier = Modifier.alignByBaseline(),
                style = MaterialTheme.typography.displayMedium.copy(fontSize = size, lineHeight = size * 1.15f)
            )
            Text(unit, color = DgColors.Muted, modifier = Modifier.alignByBaseline().padding(start = 2.dp).width(24.dp))
        }
    }
}
