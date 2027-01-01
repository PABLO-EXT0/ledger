package com.daygroups.app.ui

import android.content.Intent
import android.os.SystemClock
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.daygroups.app.Repo
import com.daygroups.app.alarm.AlarmScheduler
import com.daygroups.app.alarm.AlarmService
import com.daygroups.app.alarm.RingInfo
import com.daygroups.app.ui.sand.SandNumber
import com.daygroups.app.ui.sand.SandStorm
import com.daygroups.app.ui.sand.sandGround
import com.daygroups.app.ui.theme.LocalPalette
import com.daygroups.app.ui.theme.Area
import com.daygroups.app.ui.theme.CardTheme
import com.daygroups.app.ui.theme.DgColors
import com.daygroups.app.ui.theme.Ink
import kotlin.math.roundToInt

private const val HOLD_MS = 1200f
private const val CLASSIC_SETTLE_MS = 700L

/** Where the middle of the time is, as a share of the height: upright, and on a low screen, where it has to clear the snooze button. */
private const val TIME_AT = 0.3f
private const val TIME_AT_LOW = 0.36f

/**
 * The ringing screen of the Classic look. What a ringing alarm or timer shows, over the lock screen and inside the app: rings of light around the time. The
 * button at the top snoozes, and the one at the bottom has to be held to stop, which puts the lights out from the top.
 */
@Composable
internal fun ClassicRingScreen(info: RingInfo) {
    val ctx = LocalContext.current
    fun send(action: String) {
        ctx.startService(Intent(ctx, AlarmService::class.java).setAction(action).putExtra(AlarmScheduler.EXTRA_ID, info.alarmId))
    }
    val isTimer = info.alarmId >= Repo.TIMER_BASE
    val area = if (isTimer) Area.TIMER else Area.ALARMS
    // It can appear under a finger that was already on its way to something else.
    val shownAt = remember(info) { SystemClock.uptimeMillis() }
    val time = info.timeText.substringBefore(' ')
    val unit = info.timeText.substringAfter(' ', "")
    // Fresh for every ring, so a finger still holding cannot stop the next one too.
    val held = remember(info.alarmId) { Animatable(0f) }

    CardTheme(area.colors) {
        BoxWithConstraints(Modifier.fillMaxSize().sandGround()) {
            val low = maxHeight < 480.dp
            val timeHeight = minOf(76.dp, maxHeight * 0.13f)
            val at = if (low) TIME_AT_LOW else TIME_AT
            if (LocalPalette.current.sand) {
                SandStorm(area, at, { held.value }, Modifier.fillMaxSize())
                SandNumber(
                    time,
                    Modifier.padding(top = (maxHeight * at - timeHeight * 0.8f).coerceAtLeast(0.dp)).fillMaxWidth().height(timeHeight * 1.6f)
                        .padding(horizontal = 24.dp),
                    centred = true
                )
            } else DotRinging(time, area, at, { held.value }, Modifier.fillMaxSize())
            // The same room on both sides, so that the text stays in the middle under the time with a bar or camera on one side.
            val safe = WindowInsets.systemBars.union(WindowInsets.displayCutout).asPaddingValues()
            val side = maxOf(safe.calculateLeftPadding(LayoutDirection.Ltr), safe.calculateRightPadding(LayoutDirection.Ltr))
            Column(
                Modifier.fillMaxSize()
                    .padding(top = safe.calculateTopPadding(), bottom = safe.calculateBottomPadding() + 12.dp)
                    .padding(horizontal = side + 14.dp)
            ) {
                Column(
                    Modifier.weight(1f).fillMaxWidth()
                        .semantics { contentDescription = info.timeText }
                        .padding(top = this@BoxWithConstraints.maxHeight * (if (low) TIME_AT_LOW else TIME_AT) + timeHeight),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    val back = Modifier.clip(MaterialTheme.shapes.small).background(Ink).padding(horizontal = 14.dp, vertical = 3.dp)
                    if (unit.isNotEmpty()) Text(unit, back, color = DgColors.Accent, style = MaterialTheme.typography.titleMedium)
                    Text(
                        info.label, back, maxLines = if (low) 1 else 3, overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center, style = MaterialTheme.typography.titleLarge.copy(fontSize = 26.sp, lineHeight = 31.sp)
                    )
                    if (info.groupName.isNotBlank()) Text(
                        info.groupName, back, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge
                    )
                }
                key(info.alarmId) {
                    HoldButton(held, Modifier.fillMaxWidth().height(if (low) 72.dp else 104.dp)) { send(AlarmService.ACTION_DISMISS) }
                }
            }
            SnoozeButton(
                info, isTimer, low,
                { if (SystemClock.uptimeMillis() - shownAt > CLASSIC_SETTLE_MS) send(AlarmService.ACTION_SNOOZE) },
                Modifier.align(Alignment.TopCenter)
                    .padding(top = safe.calculateTopPadding() + if (low) 8.dp else 14.dp)
                    .padding(horizontal = side + 14.dp)
            )
        }
    }
}

/** Fills from the left while held; screen readers get it as a plain button. */
@Composable
private fun HoldButton(progress: Animatable<Float, AnimationVector1D>, modifier: Modifier, onStop: () -> Unit) {
    val haptic = LocalHapticFeedback.current
    var holding by remember { mutableStateOf(false) }
    val stop by rememberUpdatedState(onStop)

    LaunchedEffect(holding) {
        if (holding) {
            val left = (HOLD_MS * (1f - progress.value)).roundToInt().coerceAtLeast(1)
            progress.animateTo(1f, tween(durationMillis = left, easing = LinearEasing))
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            stop()
        } else {
            progress.animateTo(0f, tween(durationMillis = 180))
        }
    }

    // Dark enough for white words to read on it.
    val edge = DgColors.Accent
    val fill = lerp(edge, Color.Black, 0.5f)
    val rest = DgColors.Tint
    Box(
        modifier
            .clip(MaterialTheme.shapes.extraLarge)
            .background(rest)
            .border(2.dp, edge, MaterialTheme.shapes.extraLarge)
            .drawBehind {
                drawRect(fill, size = Size(size.width * progress.value.coerceIn(0f, 1f), size.height))
            }
            .pointerInput(Unit) {
                detectTapGestures(onPress = {
                    holding = true
                    try { awaitRelease() } finally { holding = false }
                })
            }
            .semantics(mergeDescendants = true) {
                role = Role.Button
                onClick(label = "Stop") { stop(); true }
            },
        contentAlignment = Alignment.Center
    ) {
        Text(
            if (holding) "Keep holding" else "Hold to stop",
            style = MaterialTheme.typography.titleLarge.copy(fontSize = 24.sp)
        )
    }
}
