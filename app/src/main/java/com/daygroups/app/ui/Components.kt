@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.daygroups.app.ui

import android.Manifest
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.heading
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchColors
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.daygroups.app.data.GroupEntity
import com.daygroups.app.ui.theme.DgColors
import com.daygroups.app.util.Fmt
import java.time.LocalDate
import java.time.LocalDateTime
import kotlinx.coroutines.delay

/** Small quiet tag. */
@Composable
fun Pill(text: String, bg: Color, fg: Color) {
    Text(
        text, color = fg, style = MaterialTheme.typography.labelSmall,
        modifier = Modifier.background(bg, MaterialTheme.shapes.small).padding(horizontal = 8.dp, vertical = 3.dp)
    )
}

@Composable
fun TimeText(text: String, color: Color = MaterialTheme.colorScheme.onBackground, size: TextUnit = 34.sp) {
    Text(text, color = color, style = MaterialTheme.typography.displaySmall.copy(fontSize = size), maxLines = 1)
}

/** The one large figure on a screen. Sized in dp so a large system font cannot push it off the screen. */
@Composable
fun BigTime(text: String, modifier: Modifier = Modifier, height: Dp = 88.dp) {
    val size = with(LocalDensity.current) { height.toSp() }
    Row(modifier) {
        Text(
            text.substringBefore(' '), color = MaterialTheme.colorScheme.primary, maxLines = 1,
            style = MaterialTheme.typography.displayLarge.copy(fontSize = size, lineHeight = size * 1.1f),
            modifier = Modifier.alignByBaseline()
        )
        if (' ' in text) Text(
            " " + text.substringAfter(' '), color = MaterialTheme.colorScheme.primary,
            style = MaterialTheme.typography.headlineSmall, modifier = Modifier.alignByBaseline()
        )
    }
}

@Composable
fun dgSwitchColors(): SwitchColors = SwitchDefaults.colors(
    checkedTrackColor = MaterialTheme.colorScheme.primary,
    checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
    checkedBorderColor = MaterialTheme.colorScheme.primary,
    uncheckedTrackColor = DgColors.Track,
    uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant,
    uncheckedBorderColor = DgColors.Track
)

fun soundTitle(ctx: Context, uri: String?, fallback: String): String {
    if (uri == null) return fallback
    return runCatching { RingtoneManager.getRingtone(ctx, Uri.parse(uri))?.getTitle(ctx) }.getOrNull() ?: fallback
}

/** Returns a lambda that asks for POST_NOTIFICATIONS (Android 13+) if it has not been granted yet. */
@Composable
fun rememberNotifRequester(): () -> Unit {
    val ctx = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    return remember {
        {
            if (Build.VERSION.SDK_INT >= 33 &&
                ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            ) {
                launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }
}

@Suppress("DEPRECATION")
private fun pickedUri(i: Intent?): Uri? =
    if (Build.VERSION.SDK_INT >= 33) i?.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI, Uri::class.java)
    else i?.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)

/** Ringtone picker row. uri == null means "inherit / default". */
@Composable
fun SoundField(title: String, uri: String?, emptyLabel: String, onChange: (String?) -> Unit) {
    val ctx = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        if (r.resultCode == Activity.RESULT_OK) onChange(pickedUri(r.data)?.toString())
    }
    val name = remember(uri) { soundTitle(ctx, uri, emptyLabel) }
    Column(Modifier.fillMaxWidth()) {
        Text(title, style = MaterialTheme.typography.titleSmall)
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 6.dp)) {
            OutlinedButton(
                onClick = {
                    val i = Intent(RingtoneManager.ACTION_RINGTONE_PICKER).apply {
                        putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALARM)
                        putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
                        putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
                        putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, title)
                        if (uri != null) putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, Uri.parse(uri))
                    }
                    launcher.launch(i)
                },
                modifier = Modifier.weight(1f)
            ) { Text(name, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            if (uri != null) TextButton(onClick = { onChange(null) }) { Text("Reset") }
        }
    }
}

/** Mon..Sun toggle chips plus Select All. */
@Composable
fun DayChips(mask: Int, onChange: (Int) -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Fmt.DAY_NAMES.forEachIndexed { i, n ->
                val bit = 1 shl i
                FilterChip(
                    selected = (mask and bit) != 0,
                    onClick = { onChange(mask xor bit) },
                    label = { Text(n) }
                )
            }
        }
        TextButton(onClick = { onChange(if (mask == 127) 0 else 127) }) {
            Text(if (mask == 127) "Clear all" else "Select all")
        }
    }
}

@Composable
fun DateDialog(initialEpochDay: Long?, onDismiss: () -> Unit, maxEpochDay: Long? = null, onPick: (Long) -> Unit) {
    val state = rememberDatePickerState(
        initialSelectedDateMillis = (initialEpochDay ?: LocalDate.now().toEpochDay()) * 86_400_000L,
        selectableDates = if (maxEpochDay == null) DatePickerDefaults.AllDates else object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long) = Math.floorDiv(utcTimeMillis, 86_400_000L) <= maxEpochDay
            override fun isSelectableYear(year: Int) = year <= LocalDate.ofEpochDay(maxEpochDay).year
        }
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = {
                state.selectedDateMillis?.let { onPick(Math.floorDiv(it, 86_400_000L)) }
                onDismiss()
            }) { Text("OK") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    ) { DatePicker(state = state) }
}

/** Section heading underlined in gold, with an optional figure on the right. */
@Composable
fun SectionTitle(text: String, trailing: String? = null, onTrailing: (() -> Unit)? = null, trailingDescription: String? = null) {
    Column(Modifier.fillMaxWidth().padding(top = 12.dp)) {
        Row(Modifier.padding(bottom = 6.dp), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(text, style = MaterialTheme.typography.titleLarge.copy(fontSize = 18.sp), modifier = Modifier.weight(1f).semantics { heading() })
            if (trailing != null) Text(
                trailing, style = MaterialTheme.typography.titleLarge.copy(fontSize = 14.sp), color = DgColors.Muted,
                modifier = (if (onTrailing == null) Modifier else
                    Modifier.clickable(role = Role.Button, onClick = onTrailing).heightIn(min = 48.dp).padding(start = 20.dp, top = 16.dp))
                    .then(if (trailingDescription == null) Modifier else Modifier.clearAndSetSemantics { contentDescription = trailingDescription })
            )
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.primary)
    }
}

/** A line under whatever it is applied to. */
fun Modifier.hairline(): Modifier = drawBehind {
    val w = 1.dp.toPx()
    drawLine(DgColors.Hairline, Offset(0f, size.height - w / 2), Offset(size.width, size.height - w / 2), w)
}

/** A list line: at least 56dp tall, ruled underneath, tappable when [onClick] is given. */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun RuledRow(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    onClickLabel: String? = null,
    onLongClick: (() -> Unit)? = null,
    onLongClickLabel: String? = null,
    content: @Composable RowScope.() -> Unit
) {
    Row(
        modifier.fillMaxWidth()
            .then(
                when {
                    onClick != null && onLongClick != null -> Modifier.combinedClickable(
                        onClickLabel = onClickLabel, onClick = onClick,
                        onLongClickLabel = onLongClickLabel, onLongClick = onLongClick
                    )
                    onClick != null -> Modifier.clickable(onClickLabel = onClickLabel, onClick = onClick)
                    else -> Modifier
                }
            )
            .hairline().heightIn(min = 56.dp).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        content = content
    )
}

/** A ruler of 2dp ticks, the first [fraction] of them in [color], with an optional [marker] line. */
@Composable
fun TickRuler(fraction: Float, color: Color, modifier: Modifier = Modifier, marker: Float? = null) {
    Canvas(modifier.fillMaxWidth().height(10.dp)) {
        val tick = 2.dp.toPx()
        val count = (size.width / (tick * 3)).toInt().coerceAtLeast(2)
        val step = (size.width - tick) / (count - 1)
        val lit = (fraction.coerceIn(0f, 1f) * count).toInt()
        repeat(count) { i ->
            drawRect(if (i < lit) color else DgColors.Track, Offset(i * step, 0f), Size(tick, size.height))
        }
        if (marker != null) {
            val pad = 2.dp.toPx()
            val x = marker.coerceIn(0f, 1f) * (size.width - tick)
            drawRect(DgColors.Text, Offset(x, -pad), Size(tick, size.height + pad * 2))
        }
    }
}

@Composable
fun PrimaryButton(text: String, enabled: Boolean = true, onClick: () -> Unit) {
    Button(
        onClick = onClick, enabled = enabled, shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
    ) { Text(text) }
}

/** Current time, refreshed once a minute while the screen is visible. Read it only where it is shown. */
@Composable
fun rememberMinute(): State<LocalDateTime> {
    val state = remember { mutableStateOf(LocalDateTime.now()) }
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(owner) {
        owner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                val n = LocalDateTime.now()
                state.value = n
                delay(60_000L - (n.second * 1000L + n.nano / 1_000_000L))
            }
        }
    }
    return state
}

/** Switch with a haptic tick and a spoken description. */
@Composable
fun DgSwitch(checked: Boolean, label: String, onChange: (Boolean) -> Unit) {
    val haptic = LocalHapticFeedback.current
    Switch(
        checked = checked,
        onCheckedChange = { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); onChange(it) },
        colors = dgSwitchColors(),
        modifier = Modifier.semantics { contentDescription = label }
    )
}

/** A headed group of controls; no box. */
@Composable
fun SettingsSection(title: String, trailing: String? = null, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionTitle(title, trailing)
        content()
    }
}

/** Placeholder for empty lists: says what is missing and what to do. */
@Composable
fun EmptyState(icon: ImageVector, title: String, hint: String, modifier: Modifier = Modifier) {
    Column(
        modifier.fillMaxWidth().padding(vertical = 40.dp, horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(icon, null, Modifier.size(32.dp), tint = DgColors.Muted)
        Text(title, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        Text(hint, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
    }
}

/** M T W T F S S. Gold on a disc = the group runs that day; struck through = silenced by an exclusive day. */
@Composable
fun DayDots(mask: Int, silenced: Int = 0, modifier: Modifier = Modifier) {
    val warn = MaterialTheme.colorScheme.error
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Fmt.DAY_LETTERS.forEachIndexed { i, l ->
            val bit = 1 shl i
            val runs = (mask and bit) != 0
            val muted = (silenced and bit) != 0
            Box(
                Modifier
                    .defaultMinSize(minWidth = 24.dp, minHeight = 24.dp)
                    .clip(CircleShape)
                    .background(if (runs && !muted) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
                    .then(if (muted) Modifier.border(1.dp, warn, CircleShape) else Modifier),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    l, style = MaterialTheme.typography.labelMedium,
                    color = if (muted) warn else if (runs) MaterialTheme.colorScheme.onPrimaryContainer else DgColors.Muted,
                    textDecoration = if (muted) TextDecoration.LineThrough else null
                )
            }
        }
    }
}

/** Standard Ledger modal bottom sheet with Fraunces title, gold hairline, and scrollable IME-aware body. */
@Composable
fun LedgerSheet(
    title: String,
    onDismiss: () -> Unit,
    trailing: (@Composable RowScope.() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(Modifier.fillMaxWidth()) {
                Row(
                    Modifier.fillMaxWidth().padding(bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        title,
                        style = MaterialTheme.typography.titleLarge,
                        color = DgColors.Text,
                        modifier = Modifier.weight(1f)
                    )
                    if (trailing != null) trailing()
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.primary)
            }
            content()
        }
    }
}

/** Confirmation dialog on the Sheet surface with optional destructive confirm button tint. */
@Composable
fun LedgerConfirm(
    title: String,
    body: String,
    action: String,
    destructive: Boolean = false,
    dismissText: String = "Cancel",
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        title = { Text(title) },
        text = { Text(body) },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(
                    action,
                    color = if (destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                )
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(dismissText) } }
    )
}

/** Single horizontal row of 7 circular Mon..Sun day buttons plus an All pill. */
@Composable
fun CompactDayRow(mask: Int, onChange: (Int) -> Unit) {
    val all = (mask and 127) == 127
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Fmt.DAY_LETTERS.forEachIndexed { i, l ->
            val bit = 1 shl i
            val selected = (mask and bit) != 0
            Box(
                Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(if (selected) DgColors.GoldDim else Color.Transparent)
                    .border(1.dp, if (selected) DgColors.Gold else DgColors.Hairline, CircleShape)
                    .clickable(role = Role.Checkbox) { onChange(mask xor bit) }
                    .semantics { contentDescription = Fmt.DAY_FULL[i]; stateDescription = if (selected) "Selected" else "Not selected" },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    l,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (selected) DgColors.OnGoldDim else DgColors.Muted
                )
            }
        }
        Box(
            Modifier
                .height(36.dp)
                .clip(CircleShape)
                .background(if (all) DgColors.GoldDim else Color.Transparent)
                .border(1.dp, if (all) DgColors.Gold else DgColors.Hairline, CircleShape)
                .clickable(role = Role.Button) { onChange(if (all) 0 else 127) }
                .padding(horizontal = 10.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                "All",
                style = MaterialTheme.typography.labelMedium,
                color = if (all) DgColors.OnGoldDim else DgColors.Muted
            )
        }
    }
}

@Composable
private fun ledgerFieldColors() = TextFieldDefaults.colors(
    focusedContainerColor = Color.Transparent,
    unfocusedContainerColor = Color.Transparent,
    focusedIndicatorColor = MaterialTheme.colorScheme.primary,
    unfocusedIndicatorColor = DgColors.Hairline,
    focusedLabelColor = MaterialTheme.colorScheme.primary,
    unfocusedLabelColor = DgColors.Muted,
    cursorColor = MaterialTheme.colorScheme.primary,
    focusedTextColor = DgColors.Text,
    unfocusedTextColor = DgColors.Text
)

/** Ledger-styled transparent text field with gold focus underline. */
@Composable
fun LedgerField(
    value: String,
    label: String,
    onChange: (String) -> Unit,
    singleLine: Boolean = true,
    placeholder: String = ""
) {
    TextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        placeholder = if (placeholder.isEmpty()) null else { { Text(placeholder, color = DgColors.Muted) } },
        singleLine = singleLine,
        colors = ledgerFieldColors(),
        modifier = Modifier.fillMaxWidth()
    )
}

/** Ledger-styled numeric text field accepting at most [digits] ASCII digits. */
@Composable
fun LedgerNumberField(value: String, label: String, digits: Int, onChange: (String) -> Unit) {
    TextField(
        value = value,
        onValueChange = { s -> onChange(s.filter { c -> c in '0'..'9' }.take(digits)) },
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        colors = ledgerFieldColors(),
        modifier = Modifier.fillMaxWidth()
    )
}

/** Clean two-column key/value row used in detail sheets and expanded rows. */
@Composable
fun DetailRow(label: String, value: String, valueColor: Color = DgColors.Text) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.Top
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = DgColors.Muted, modifier = Modifier.weight(0.36f))
        Text(value, style = MaterialTheme.typography.bodySmall, color = valueColor, modifier = Modifier.weight(0.64f))
    }
}

/** Shared bottom sheet to shift every alarm in a group today-only or permanently. */
@Composable
fun ShiftGroupSheet(
    group: GroupEntity,
    onDismiss: () -> Unit,
    onShiftToday: (Int) -> Unit,
    onShiftPermanent: (Int) -> Unit,
    onClearToday: () -> Unit
) {
    var permanent by remember { mutableStateOf(false) }
    val todayEpoch = remember { LocalDate.now().toEpochDay() }
    val hasShift = group.shiftEpochDay == todayEpoch && group.shiftMinutes != 0

    LedgerSheet(
        title = "Shift ${group.name}",
        onDismiss = onDismiss,
        trailing = { TextButton(onClick = onDismiss) { Text("Done") } }
    ) {
        val modes = listOf(false to "Today only", true to "Permanently")
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            modes.forEachIndexed { i, (isPerm, label) ->
                SegmentedButton(
                    selected = permanent == isPerm,
                    onClick = { permanent = isPerm },
                    shape = SegmentedButtonDefaults.itemShape(i, modes.size),
                    label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                )
            }
        }
        Text(
            if (permanent) "Permanently moves every alarm in this group and clears any today-only shift."
            else "Shifts today's alarms only. Future days stay unchanged.",
            style = MaterialTheme.typography.bodySmall,
            color = DgColors.Secondary
        )
        if (hasShift) {
            val sign = if (group.shiftMinutes > 0) "+" else ""
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Today's shift: $sign${group.shiftMinutes} min",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = onClearToday) { Text("Clear today's shift") }
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(-60 to "−60m", -30 to "−30m", -15 to "−15m", 15 to "+15m", 30 to "+30m", 60 to "+60m").forEach { (delta, label) ->
                FilterChip(
                    selected = false,
                    onClick = {
                        if (permanent) {
                            onShiftPermanent(delta)
                            onDismiss()
                        } else {
                            onShiftToday(delta)
                        }
                    },
                    label = { Text(label, maxLines = 1) }
                )
            }
        }
    }
}
