package com.daygroups.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.daygroups.app.R
import com.daygroups.app.alarm.PlaceStore
import com.daygroups.app.data.DayAlarmEntity
import com.daygroups.app.domain.DayAlarms
import com.daygroups.app.ui.theme.DgColors
import com.daygroups.app.ui.theme.LocalPalette
import com.daygroups.app.util.Fmt
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

private fun dayName(day: Long, today: LocalDate): String = when (day - today.toEpochDay()) {
    0L -> "today"
    1L -> "tomorrow"
    else -> Fmt.date(day)
}

/**
 * Returns a lambda that opens the one-day alarm sheet, for a new alarm (null) or an existing one. The sheet and
 * the notification request live where this is called.
 */
@Composable
fun rememberDayAlarmEditor(vm: MainViewModel): (DayAlarmEntity?) -> Unit {
    val requestNotif = rememberNotifRequester()
    val undo = LocalUndo.current
    val is24 = is24Hour()
    var shown by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<DayAlarmEntity?>(null) }
    val openPlace = LocalOpenPlace.current
    if (shown) {
        val old = editing
        DayAlarmSheet(
            old,
            onDismiss = { shown = false },
            onPlace = { shown = false; openPlace(0) },
            onSave = { minutes, label ->
                shown = false
                requestNotif()
                vm.saveDayAlarm(old?.id ?: 0, minutes / 60, minutes % 60, label) { a ->
                    undo.offer(
                        "Rings ${dayName(a.day, LocalDate.now())} at ${Fmt.time(a.hour, a.minute, is24)}",
                        { if (old == null) vm.deleteDayAlarm(a.id) else vm.putBackDayAlarm(old) }
                    )
                }
            },
            onDelete = {
                shown = false
                old?.let { a ->
                    vm.deleteDayAlarm(a.id)
                    undo.offer("Alarm moved to trash", { vm.restoreDayAlarm(a.id) })
                }
            }
        )
    }
    return { a -> editing = a; shown = true }
}

/** Type a time, name it if wanted, save. It says which day it will ring before anything is saved. */
@Composable
private fun DayAlarmSheet(old: DayAlarmEntity?, onDismiss: () -> Unit, onPlace: () -> Unit, onSave: (minutes: Int, label: String) -> Unit, onDelete: () -> Unit) {
    val now by rememberMinute()
    val time = rememberTimeInput(old?.let { it.hour * 60 + it.minute } ?: ((LocalDateTime.now().hour + 1) % 24 * 60))
    var label by rememberSaveable { mutableStateOf(old?.label.orEmpty()) }
    // Recomputed each minute, so a time that has just gone by moves to tomorrow.
    val zone = ZoneId.systemDefault()
    val ms = remember(now, time.minutes) { System.currentTimeMillis() }
    val today = Instant.ofEpochMilli(ms).atZone(zone).toLocalDate()
    val unchanged = old != null && old.hour == time.hour && old.minute == time.minute && (DayAlarms.due(old, zone) ?: 0) > ms
    val day = if (unchanged) old!!.day else DayAlarms.nextDay(time.hour, time.minute, ms, zone)
    val name = dayName(day, today)
    LedgerSheet(if (old == null) DayAlarms.NAME else "Edit one-day alarm", onDismiss) {
        TypedTimeFigure(time)
        Text("Rings once, $name. It deletes itself when that day is over.", style = MaterialTheme.typography.titleSmall)
        TimeKeys(time)
        LedgerField(label, "Label (optional)", { label = it }, placeholder = "What is this alarm for?")
        PrimaryButton("Save for $name, ${time.text}") { onSave(time.minutes, label.trim()) }
        if (old == null) WideButton(onPlace, Modifier.fillMaxWidth()) { Text("Ring at a place instead") }
        if (old != null) WideButton(onDelete, Modifier.fillMaxWidth()) { Text("Delete", color = DgColors.Error) }
    }
}

/** The one-day alarms, set apart from the groups by their dashed outline and day tag. */
@Composable
fun OneDaySection(
    alarms: List<DayAlarmEntity>, is24: Boolean, showButton: Boolean, onNew: () -> Unit, onOpen: (DayAlarmEntity) -> Unit
) {
    val places by PlaceStore.flow.collectAsStateWithLifecycle()
    if (!showButton && alarms.isEmpty() && places.isEmpty()) return
    val now by rememberMinute()
    val today = now.toLocalDate()
    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
        SectionTitle("Just for the day")
        alarms.forEach { OneDayRow(it, is24, today) { onOpen(it) } }
        PlaceRows(places)
        if (showButton) WideButton(onNew, Modifier.fillMaxWidth()) {
            Icon(painterResource(R.drawable.ic_add), null, Modifier.size(20.dp))
            Text(DayAlarms.NAME)
        }
    }
}

@Composable
private fun OneDayRow(a: DayAlarmEntity, is24: Boolean, today: LocalDate, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val tag = when {
        a.missed -> "Missed"
        a.done -> "Done"
        a.snoozeAt != null -> Instant.ofEpochMilli(a.snoozeAt).atZone(ZoneId.systemDefault()).toLocalTime()
            .let { "Snoozed to ${Fmt.time(it.hour, it.minute, is24)}" }
        else -> dayName(a.day, today).replaceFirstChar { it.uppercase() } + " only"
    }
    val ground = oneTimeGround()
    Row(
        Modifier.fillMaxWidth().squish(source).then(ground)
            .clickable(source, null, onClickLabel = "Edit", role = Role.Button, onClick = onClick)
            .heightIn(min = 66.dp).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        TimeText(Fmt.time(a.hour, a.minute, is24), size = 27.sp, modifier = Modifier.widthIn(min = 92.dp))
        Column(Modifier.weight(1f)) {
            Text(a.label.ifBlank { "Alarm" }, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(tag, style = MaterialTheme.typography.labelLarge, color = if (a.missed) DgColors.Error else DgColors.Accent)
        }
    }
}

/** The outline that sets the one-time alarms apart: a dashed frame in Classic. */
@Composable
fun oneTimeGround(): Modifier {
    val line = DgColors.Accent
    return if (!LocalPalette.current.classic) Modifier.gel(corner = 28.dp, bevel = 14.dp) else Modifier.drawBehind {
        val w = 1.5.dp.toPx()
        drawRoundRect(
            line, Offset(w / 2, w / 2), Size(size.width - w, size.height - w), CornerRadius(14.dp.toPx()),
            style = Stroke(w, pathEffect = PathEffect.dashPathEffect(floatArrayOf(8.dp.toPx(), 6.dp.toPx())))
        )
    }
}
