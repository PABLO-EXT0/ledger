@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.daygroups.app.ui

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.daygroups.app.data.GroupEntity
import com.daygroups.app.ui.sand.SandNumber
import com.daygroups.app.ui.theme.DgColors
import com.daygroups.app.ui.theme.Inverted
import com.daygroups.app.ui.theme.LocalPalette
import com.daygroups.app.ui.theme.Raised
import com.daygroups.app.util.Fmt
import java.time.LocalDate
import java.time.LocalDateTime
import kotlinx.coroutines.delay

/** Small tag. */
@Composable
fun Pill(text: String, bg: Color, fg: Color) {
    Text(
        text, color = fg, style = MaterialTheme.typography.labelSmall,
        modifier = Modifier.background(bg, RoundedCornerShape(12.dp)).padding(horizontal = 9.dp, vertical = 3.dp)
    )
}

/** A clock time in large figures, with a smaller AM or PM. */
@Composable
fun TimeText(text: String, color: Color = LocalContentColor.current, size: TextUnit = 34.sp, modifier: Modifier = Modifier) {
    val small = if (color == DgColors.Text) DgColors.Secondary else color
    Text(
        buildAnnotatedString {
            append(text.substringBefore(' '))
            if (' ' in text) withStyle(SpanStyle(fontSize = size * 0.55f, color = small)) { append(" " + text.substringAfter(' ')) }
        },
        modifier, color = color, style = MaterialTheme.typography.displaySmall.copy(fontSize = size, lineHeight = size * 1.08f),
        maxLines = 1, softWrap = false
    )
}

/**
 * A large figure. It is sized in dp, so a large system font cannot push it off the screen, and shrinks to the space it
 * is given. From [GEL_FROM] up it is made of gel, where there are pictures of all of it.
 */
@Composable
fun Fig(text: String, modifier: Modifier = Modifier, size: Dp = 148.dp, color: Color = LocalContentColor.current) {
    if (LocalPalette.current.sand) {
        if (size >= GEL_FROM) return SandNumber(text, modifier.heightIn(max = size).height(size * 0.86f).semantics { contentDescription = text })
    } else if (LocalPalette.current.classic) { if (size >= GEL_FROM) return DotText(text, size, modifier) }
    else if (size >= GEL_FROM) LocalPalette.current.area()?.let { if (GelDigits.can(it, text)) return GelFigure(text, it, size, modifier) }
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val style = MaterialTheme.typography.displayLarge
    val template = text.map { if (it.isDigit()) '0' else it }.joinToString("")
    // Width at 100 px; it scales with the size.
    val widthPer100 = remember(template, style, density) {
        with(density) { measurer.measure(template, style.copy(fontSize = 100f.toSp()), softWrap = false, maxLines = 1).size.width }
    }
    BoxWithConstraints(modifier) {
        with(density) {
            var px = size.toPx()
            if (constraints.hasBoundedHeight) px = minOf(px, constraints.maxHeight / FIG_LINE)
            if (constraints.hasBoundedWidth && widthPer100 > 0) px = minOf(px, constraints.maxWidth * 100f / widthPer100)
            px = px.coerceAtLeast(12f)
            Text(
                text, color = color, maxLines = 1, softWrap = false, overflow = TextOverflow.Visible,
                style = style.copy(
                    fontSize = px.toSp(), lineHeight = (px * FIG_LINE).toSp(),
                    lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None)
                )
            )
        }
    }
}

/** Smaller figures read better as plain type. */
private val GEL_FROM = 100.dp

/** Room for the tail of a comma, which hangs below the line. */
private const val FIG_LINE = 1.08f

/** What a figure means: one strong line, and quieter ones under it. */
@Composable
fun Say(text: String, modifier: Modifier = Modifier) {
    val first = text.substringBefore('\n')
    Column(modifier.padding(top = 12.dp, bottom = 14.dp).semantics(mergeDescendants = true) { }) {
        Text(first, style = MaterialTheme.typography.headlineSmall)
        if (first != text) Text(text.substringAfter('\n'), color = DgColors.Secondary, style = MaterialTheme.typography.bodyLarge)
    }
}

/** The way out of a page that has none of its own because it can also be a part of the start. */
val LocalPageBack = staticCompositionLocalOf<(() -> Unit)?> { null }

/**
 * One full screen: a header with the way out ([onClose], where there is one), a title and [actions], then the body.
 * [foot] stays put under a scrolling body, or beside it where the screen is too low for both.
 */
@Composable
fun Page(
    title: String, onClose: (() -> Unit)?, modifier: Modifier = Modifier,
    closeLabel: String = "Back", closeIcon: ImageVector = Icons.AutoMirrored.Filled.ArrowBack,
    actions: @Composable RowScope.() -> Unit = {}, foot: (@Composable ColumnScope.() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val out = onClose ?: LocalPageBack.current
    Column(modifier.fillMaxSize().imePadding()) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(start = 6.dp, end = 10.dp, top = 4.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            if (out != null) IconButton(onClick = out) {
                if (onClose != null) Icon(closeIcon, closeLabel) else Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back")
            }
            Text(
                title, Modifier.padding(start = if (out == null) 16.dp else 0.dp).weight(1f).semantics { heading() }, maxLines = 1, overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.titleMedium.copy(fontSize = 20.sp)
            )
            actions()
        }
        val config = LocalConfiguration.current
        if (foot != null && config.screenHeightDp < 520 && config.screenWidthDp > config.screenHeightDp) {
            Row(Modifier.weight(1f).fillMaxWidth()) {
                Column(Modifier.weight(1f).fillMaxHeight(), content = content)
                Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()).padding(horizontal = 14.dp, vertical = 8.dp), content = foot)
            }
            return@Column
        }
        Column(Modifier.weight(1f).fillMaxWidth(), content = content)
        if (foot != null) {
            Box(Modifier.fillMaxWidth().height(2.dp).background(DgColors.Tint))
            Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp).padding(top = 8.dp, bottom = 14.dp), content = foot)
        }
    }
}

/** The most likely next step, in the colour of its area; quieter when it is not the [main] one. */
@Composable
fun GoButton(
    text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: Int? = null, description: String? = null,
    main: Boolean = true
) {
    val color = if (main) DgColors.OnAccent else DgColors.Text
    val source = remember { MutableInteractionSource() }
    Row(
        modifier.squish(source).gel(if (main) Gum.STRONG else Gum.MILD, bevel = 18.dp).clickable(source, null, role = Role.Button, onClick = onClick)
            .then(if (description == null) Modifier else Modifier.semantics { contentDescription = description })
            .heightIn(min = 50.dp).widthIn(min = 50.dp).padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)
    ) {
        if (icon != null) Icon(painterResource(icon), null, Modifier.size(20.dp), tint = color)
        if (text.isNotEmpty()) Text(
            text, color = color, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = if (description == null) Modifier else Modifier.clearAndSetSemantics { }
        )
    }
}

/** A wide button: in the strong gel when [primary], the mild one otherwise. */
@Composable
fun WideButton(
    onClick: () -> Unit, modifier: Modifier = Modifier, primary: Boolean = false, enabled: Boolean = true,
    minHeight: Dp = 56.dp, corner: Dp = 30.dp, content: @Composable RowScope.() -> Unit
) {
    val source = remember { MutableInteractionSource() }
    Box(
        modifier.squish(source, corner).gel(if (primary) Gum.STRONG else Gum.MILD, corner, alpha = if (enabled) 1f else 0.4f)
            .clickable(source, null, enabled = enabled, role = Role.Button, onClick = onClick),
        propagateMinConstraints = true
    ) {
        Inverted(primary && enabled) {
            Row(
                Modifier.alpha(if (enabled) 1f else 0.6f).heightIn(min = minHeight).padding(horizontal = 16.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)
            ) {
                ProvideTextStyle(MaterialTheme.typography.titleSmall.copy(textAlign = TextAlign.Center)) { content() }
            }
        }
    }
}

/** A small tinted button inside a row or a heading. */
@Composable
fun MiniButton(
    onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, content: @Composable RowScope.() -> Unit
) {
    val source = remember { MutableInteractionSource() }
    Row(
        modifier.minimumInteractiveComponentSize().squish(source).gel(corner = 22.dp, bevel = 14.dp, alpha = if (enabled) 1f else 0.4f)
            .clickable(source, null, enabled = enabled, role = Role.Button, onClick = onClick)
            .alpha(if (enabled) 1f else 0.6f).heightIn(min = 44.dp).padding(horizontal = 15.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center
    ) { ProvideTextStyle(MaterialTheme.typography.labelLarge) { content() } }
}

/** A choice: strong gel when picked. With [pick] off it is a plain button in the same shape, such as one that opens a menu. */
@Composable
fun Chip(
    selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, minHeight: Dp = 46.dp, pick: Boolean = true,
    label: @Composable () -> Unit
) {
    val source = remember { MutableInteractionSource() }
    Box(
        modifier.squish(source, 24.dp).choice(selected, 24.dp, 15.dp)
            .then(
                if (pick) Modifier.selectable(selected, source, null, role = Role.RadioButton, onClick = onClick)
                else Modifier.clickable(source, null, role = Role.Button, onClick = onClick)
            ),
        propagateMinConstraints = true
    ) {
        Inverted(selected) {
            Box(Modifier.heightIn(min = minHeight).padding(horizontal = 14.dp, vertical = 6.dp), contentAlignment = Alignment.Center) {
                ProvideTextStyle(MaterialTheme.typography.labelLarge.copy(textAlign = TextAlign.Center)) { label() }
            }
        }
    }
}

/** What lies under one of several choices: strong gel when it is picked, or the plain accent colour in the Classic look. */
@Composable
private fun Modifier.choice(on: Boolean, corner: Dp, bevel: Dp): Modifier =
    if (on && LocalPalette.current.classic) background(DgColors.Accent, RoundedCornerShape(flatCorner(corner)))
    else gel(if (on) Gum.STRONG else Gum.MILD, corner, bevel)

/** Two or three choices side by side, the same width. */
@Composable
fun <T> Segments(options: List<Pair<T, String>>, selected: T, modifier: Modifier = Modifier, onPick: (T) -> Unit) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
        options.forEach { (v, name) ->
            Chip(v == selected, { onPick(v) }, Modifier.weight(1f), 52.dp) { Text(name, maxLines = 2, overflow = TextOverflow.Ellipsis) }
        }
    }
}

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
            WideButton(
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
            if (uri != null) MiniButton(onClick = { onChange(null) }, Modifier.padding(start = 8.dp)) { Text("Reset") }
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
            DialogButton("OK", main = true) {
                state.selectedDateMillis?.let { onPick(Math.floorDiv(it, 86_400_000L)) }
                onDismiss()
            }
        },
        dismissButton = { DialogButton("Cancel", onClick = onDismiss) }
    ) { DatePicker(state = state) }
}

/** Section heading, with an optional figure or small button on the right. */
@Composable
fun SectionTitle(text: String, trailing: String? = null, onTrailing: (() -> Unit)? = null, trailingDescription: String? = null) {
    Row(
        Modifier.fillMaxWidth().padding(top = 12.dp).heightIn(min = 44.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(text, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f).semantics { heading() })
        val described = if (trailingDescription == null) Modifier else Modifier.clearAndSetSemantics { contentDescription = trailingDescription }
        if (trailing != null) {
            if (onTrailing != null) MiniButton(onTrailing) { Text(trailing, described) }
            else Text(trailing, described, style = MaterialTheme.typography.labelLarge)
        }
    }
}

/** A line under whatever it is applied to. */
@Composable
fun Modifier.hairline(): Modifier {
    val color = DgColors.Tint
    return drawBehind {
        val w = 1.dp.toPx()
        drawLine(color, Offset(0f, size.height - w / 2), Offset(size.width, size.height - w / 2), w)
    }
}

/** A list line: at least 58dp tall, ruled underneath, tappable when [onClick] is given, filled when [selected]. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun RuledRow(
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    onClick: (() -> Unit)? = null,
    onClickLabel: String? = null,
    onLongClick: (() -> Unit)? = null,
    onLongClickLabel: String? = null,
    content: @Composable RowScope.() -> Unit
) {
    val source = remember { MutableInteractionSource() }
    val clicks = when {
        onClick != null && onLongClick != null -> Modifier.combinedClickable(
            source, null, onClickLabel = onClickLabel, onClick = onClick, onLongClickLabel = onLongClickLabel, onLongClick = onLongClick
        )
        onClick != null -> Modifier.clickable(source, null, onClickLabel = onClickLabel, onClick = onClick)
        else -> Modifier
    }
    Inverted(selected) {
        Row(
            modifier.fillMaxWidth().squish(source, 20.dp)
                .then(
                    if (selected) Modifier.gel(Gum.STRONG, corner = 26.dp, bevel = 16.dp).then(clicks).padding(horizontal = 16.dp)
                    else clicks.hairline()
                )
                .heightIn(min = 58.dp).padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            content = content
        )
    }
}

/** A bar that fills with [fraction]; striped once it is over the limit. [marker] is where it should be by now. */
@Composable
fun Meter(fraction: Float, modifier: Modifier = Modifier, marker: Float? = null) {
    val p = LocalPalette.current
    if (p.classic) return FlatMeter(fraction, modifier, marker)
    Canvas(modifier.fillMaxWidth().height(16.dp)) {
        val round = 8.dp
        gel(p.hollow, Offset.Zero, size, round, 6.dp, hollow = true)
        val in_ = 2.dp.toPx()
        val room = size.width - 2 * in_
        val tall = size.height - 2 * in_
        val w = room * fraction.coerceIn(0f, 1f)
        if (fraction > 0f) gel(p.gel.copy(lamp = false), Offset(in_, in_), Size(maxOf(w, tall), tall), round, 6.dp)
        if (fraction > 1f) clipRect(in_ + tall / 2, in_, size.width - in_ - tall / 2, in_ + tall) { stripes(p.card.copy(alpha = 0.75f)) }
        if (marker != null) {
            val x = in_ + room * marker.coerceIn(0f, 1f)
            drawRoundRect(p.text, Offset(x - 1.5.dp.toPx(), -2.dp.toPx()), Size(3.dp.toPx(), size.height + 4.dp.toPx()), CornerRadius(1.5.dp.toPx()))
        }
    }
}

/** Diagonal lines over the whole canvas. */
fun DrawScope.stripes(color: Color) {
    val step = 11.dp.toPx()
    var x = -size.height
    while (x < size.width) {
        drawLine(color, Offset(x, size.height), Offset(x + size.height, 0f), 3.dp.toPx())
        x += step
    }
}

@Composable
fun PrimaryButton(text: String, enabled: Boolean = true, onClick: () -> Unit) {
    WideButton(onClick, Modifier.fillMaxWidth(), primary = true, enabled = enabled) { Text(text) }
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

/** A switch with a haptic tick and a spoken description. A null [onChange] leaves the tap to the row around it. */
@Composable
fun DgSwitch(checked: Boolean, label: String, onChange: ((Boolean) -> Unit)?) {
    val haptic = LocalHapticFeedback.current
    val at by animateFloatAsState(if (checked) 1f else 0f, spring(dampingRatio = 0.55f, stiffness = 420f), label = "switch")
    val p = LocalPalette.current
    Box(
        Modifier.size(66.dp, 48.dp)
            .then(
                if (onChange == null) Modifier else Modifier.toggleable(
                    checked, interactionSource = remember { MutableInteractionSource() }, indication = null, role = Role.Switch
                ) { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); onChange(it) }
                    .semantics { contentDescription = label }
            ),
        contentAlignment = Alignment.Center
    ) {
        if (p.classic) Canvas(Modifier.size(54.dp, 32.dp)) {
            val t = at.coerceIn(0f, 1f)
            drawRoundRect(lerp(p.tint, p.accent, t), cornerRadius = CornerRadius(size.height / 2))
            drawCircle(lerp(p.muted, p.onAccent, t), 10.dp.toPx(), Offset(size.height / 2 + (size.width - size.height) * t, size.height / 2))
        } else Canvas(Modifier.size(62.dp, 36.dp)) {
            gel(p.hollow, Offset.Zero, size, 18.dp, 10.dp, hollow = true)
            // A drop that is pulled long on its way across.
            val t = at.coerceIn(0f, 1f)
            val edge = 4.dp.toPx()
            val d = size.height - 2 * edge
            val long = d + 4 * t * (1 - t) * 13.dp.toPx()
            val x = (edge + (size.width - 2 * edge - d) * at - (long - d) / 2).coerceIn(edge / 2, size.width - edge / 2 - long)
            if (t < 1f) gel(p.mild, Offset(x, edge), Size(long, d), 14.dp, 11.dp)
            if (t > 0f) gel(p.strong, Offset(x, edge), Size(long, d), 14.dp, 11.dp, alpha = t)
        }
    }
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
        Icon(icon, null, Modifier.size(36.dp))
        Text(title, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        Text(hint, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
    }
}

/** M T W T F S S. Filled = the group runs that day; struck through = silenced by an exclusive day. */
@Composable
fun DayDots(mask: Int, silenced: Int = 0, modifier: Modifier = Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Fmt.DAY_LETTERS.forEachIndexed { i, l ->
            val bit = 1 shl i
            val muted = (silenced and bit) != 0
            val runs = (mask and bit) != 0 && !muted
            Box(
                Modifier.defaultMinSize(30.dp, 32.dp).dayMark(runs, muted),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    l, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = if (runs) { if (LocalPalette.current.classic) DgColors.Background else DgColors.OnAccent }
                    else if (muted) DgColors.Error else DgColors.Text,
                    textDecoration = if (muted) TextDecoration.LineThrough else null
                )
            }
        }
    }
}

/** Bottom sheet with a title and a scrollable body that keeps clear of the keyboard. */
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
        containerColor = Raised,
        dragHandle = { BottomSheetDefaults.DragHandle(color = DgColors.Muted) }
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
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(title, Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleLarge)
                if (trailing != null) trailing()
            }
            content()
        }
    }
}

/** The piece a day of the week stands on. */
@Composable
private fun Modifier.dayMark(runs: Boolean, muted: Boolean): Modifier {
    if (!LocalPalette.current.classic) return gel(if (runs) Gum.STRONG else Gum.HOLLOW, corner = 13.dp, bevel = if (runs) 10.dp else 6.dp)
    val shape = RoundedCornerShape(9.dp)
    return if (runs) background(DgColors.Accent, shape) else border(2.dp, if (muted) DgColors.Error else DgColors.Soft, shape)
}

/** An answer at the foot of a dialog. */
@Composable
fun DialogButton(text: String, main: Boolean = false, color: Color? = null, onClick: () -> Unit) {
    if (LocalPalette.current.classic) return TextButton(onClick = onClick) { Text(text, color = color ?: DgColors.Accent) }
    val source = remember { MutableInteractionSource() }
    Box(
        Modifier.padding(start = 8.dp, top = 4.dp, bottom = 4.dp).squish(source).gel(if (main) Gum.STRONG else Gum.MILD, corner = 24.dp, bevel = 15.dp)
            .clickable(source, null, role = Role.Button, onClick = onClick).heightIn(min = 48.dp).padding(horizontal = 20.dp),
        contentAlignment = Alignment.Center
    ) { Text(text, color = color ?: if (main) DgColors.OnAccent else DgColors.Text, style = MaterialTheme.typography.labelLarge) }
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
        containerColor = Raised,
        title = { Text(title) },
        text = { Text(body) },
        confirmButton = {
            DialogButton(action, main = !destructive, color = if (destructive) DgColors.Error else null, onClick = onConfirm)
        },
        dismissButton = { DialogButton(dismissText, onClick = onDismiss) }
    )
}

/** Mon..Sun as seven toggles, and one more for all of them. */
@Composable
fun CompactDayRow(mask: Int, onChange: (Int) -> Unit) {
    val all = (mask and 127) == 127
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        Fmt.DAY_LETTERS.forEachIndexed { i, l ->
            val bit = 1 shl i
            DayKey(l, Fmt.DAY_FULL[i], (mask and bit) != 0, Modifier.weight(1f)) { onChange(mask xor bit) }
        }
        DayKey("All", "Every day", all, Modifier.weight(1.3f)) { onChange(if (all) 0 else 127) }
    }
}

@Composable
private fun DayKey(text: String, name: String, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    Box(
        modifier.height(52.dp).squish(source, 18.dp).choice(on, 18.dp, 13.dp)
            .toggleable(on, source, null, role = Role.Checkbox) { onClick() }.semantics { contentDescription = name },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text, Modifier.clearAndSetSemantics { }, color = if (!on) DgColors.Text else if (LocalPalette.current.classic) DgColors.Background else DgColors.OnAccent, maxLines = 1,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
        )
    }
}

@Composable
internal fun ledgerFieldColors() = TextFieldDefaults.colors(
    focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent,
    focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
    focusedLabelColor = DgColors.Accent, unfocusedLabelColor = DgColors.Secondary,
    focusedPlaceholderColor = DgColors.Muted, unfocusedPlaceholderColor = DgColors.Muted,
    focusedLeadingIconColor = DgColors.Text, unfocusedLeadingIconColor = DgColors.Text,
    cursorColor = DgColors.Text, focusedTextColor = DgColors.Text, unfocusedTextColor = DgColors.Text
)

private val FieldShape = RoundedCornerShape(20.dp)

/** The hollow a field is. */
@Composable
private fun Modifier.field() = gel(Gum.HOLLOW, corner = 20.dp, bevel = 9.dp)

/** Filled text field. */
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
        placeholder = if (placeholder.isEmpty()) null else { { Text(placeholder) } },
        singleLine = singleLine,
        colors = ledgerFieldColors(),
        shape = FieldShape,
        textStyle = MaterialTheme.typography.titleMedium,
        modifier = Modifier.fillMaxWidth().field()
    )
}

/** Search box with its own way to clear it. */
@Composable
fun SearchField(value: String, placeholder: String, onChange: (String) -> Unit, modifier: Modifier = Modifier) {
    TextField(
        value = value, onValueChange = onChange, singleLine = true, shape = FieldShape, colors = ledgerFieldColors(),
        textStyle = MaterialTheme.typography.titleSmall,
        placeholder = { Text(placeholder) },
        leadingIcon = { Icon(Icons.Default.Search, null) },
        trailingIcon = if (value.isEmpty()) null else {
            { IconButton(onClick = { onChange("") }) { Icon(Icons.Default.Close, "Clear search") } }
        },
        modifier = modifier.fillMaxWidth().field().semantics { contentDescription = placeholder }
    )
}

/** Numeric text field accepting at most [digits] ASCII digits. */
@Composable
fun LedgerNumberField(value: String, label: String, digits: Int, onChange: (String) -> Unit) {
    TextField(
        value = value,
        onValueChange = { s -> onChange(s.filter { c -> c in '0'..'9' }.take(digits)) },
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        colors = ledgerFieldColors(),
        shape = FieldShape,
        textStyle = MaterialTheme.typography.titleMedium,
        modifier = Modifier.fillMaxWidth().field()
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
        trailing = { MiniButton(onClick = onDismiss) { Text("Done") } }
    ) {
        Segments(listOf(false to "Today only", true to "Permanently"), permanent) { permanent = it }
        Text(
            if (permanent) "Permanently moves every alarm in this group and clears any today-only shift."
            else "Shifts today's alarms only. Future days stay unchanged.",
            style = MaterialTheme.typography.bodySmall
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
                MiniButton(onClick = onClearToday) { Text("Clear") }
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(-60 to "−60m", -30 to "−30m", -15 to "−15m", 15 to "+15m", 30 to "+30m", 60 to "+60m").forEach { (delta, label) ->
                Chip(
                    selected = false, pick = false,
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

/** The bar of the Classic look. */
@Composable
private fun FlatMeter(fraction: Float, modifier: Modifier, marker: Float?) {
    val on = DgColors.Accent
    val off = DgColors.Tint
    val cut = DgColors.Background
    Canvas(modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(5.dp))) {
        drawRect(off)
        val w = size.width * fraction.coerceIn(0f, 1f)
        drawRect(on, size = Size(w, size.height))
        if (fraction > 1f) stripes(off)
        if (marker != null) {
            val x = size.width * marker.coerceIn(0f, 1f)
            drawRect(if (x < w) cut else on, Offset(x - 1.5.dp.toPx(), 0f), Size(3.dp.toPx(), size.height))
        }
    }
}
