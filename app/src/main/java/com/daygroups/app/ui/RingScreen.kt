package com.daygroups.app.ui

import android.content.Intent
import android.os.SystemClock
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.coerceAtMost
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.daygroups.app.Repo
import com.daygroups.app.alarm.AlarmScheduler
import com.daygroups.app.alarm.AlarmService
import com.daygroups.app.alarm.RingInfo
import com.daygroups.app.ui.theme.Area
import com.daygroups.app.ui.theme.CardTheme
import com.daygroups.app.ui.theme.DgColors
import com.daygroups.app.ui.theme.Ink
import com.daygroups.app.ui.theme.isNight
import java.time.LocalTime
import kotlin.math.roundToInt

private const val HOLD_MS = 1200f
private const val SETTLE_MS = 700L

/**
 * What a ringing alarm or timer shows, over the lock screen and inside the app: most of the screen snoozes on a tap,
 * the bottom has to be held to stop.
 */
@Composable
fun RingScreen(info: RingInfo) {
    val ctx = LocalContext.current
    fun send(action: String) {
        ctx.startService(Intent(ctx, AlarmService::class.java).setAction(action).putExtra(AlarmScheduler.EXTRA_ID, info.alarmId))
    }
    val isTimer = info.alarmId >= Repo.TIMER_BASE
    val area = if (isTimer) Area.TIMER else Area.ALARMS
    val night = remember { isNight(LocalTime.now()) }
    // It can appear under a finger that was already on its way to something else.
    val shownAt = remember(info) { SystemClock.uptimeMillis() }

    BoxWithConstraints(Modifier.fillMaxSize().background(Ink).systemBarsPadding().padding(3.dp)) {
        val holdHeight = (maxHeight * 0.26f).coerceAtMost(190.dp)
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            // Bright at night too: this is the one screen that has to wake someone up.
            CardTheme(area.colors(false)) {
                Column(
                    Modifier.weight(1f).fillMaxWidth().clip(MaterialTheme.shapes.extraLarge).background(DgColors.Background)
                        .clickable(role = Role.Button) {
                            if (SystemClock.uptimeMillis() - shownAt > SETTLE_MS) send(AlarmService.ACTION_SNOOZE)
                        }
                        .padding(horizontal = 20.dp, vertical = 24.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        info.label + "\n" + info.groupName, maxLines = 4, overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.headlineSmall.copy(fontSize = 32.sp, lineHeight = 36.sp)
                    )
                    Box(Modifier.weight(1f).padding(vertical = 12.dp), contentAlignment = Alignment.CenterStart) {
                        Fig(info.timeText.substringBefore(' '), unit = info.timeText.substringAfter(' ', ""), size = 210.dp)
                    }
                    Text(
                        if (isTimer) "Tap for one more minute" else "Tap to snooze ${info.snoozeMinutes} min",
                        style = MaterialTheme.typography.titleLarge
                    )
                }
            }
            CardTheme(area.colors(night)) {
                // Fresh for every ring, so a finger still holding cannot stop the next one too.
                key(info.alarmId) {
                    HoldToStop(Modifier.fillMaxWidth().height(holdHeight)) { send(AlarmService.ACTION_DISMISS) }
                }
            }
        }
    }
}

/** Fills from the bottom while held; screen readers get it as a plain button. */
@Composable
private fun HoldToStop(modifier: Modifier, onStop: () -> Unit) {
    val haptic = LocalHapticFeedback.current
    var holding by remember { mutableStateOf(false) }
    val progress = remember { Animatable(0f) }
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

    val fill = DgColors.Background
    Box(
        modifier
            .clip(MaterialTheme.shapes.extraLarge)
            .background(DgColors.Tint)
            .drawBehind {
                val h = size.height * progress.value.coerceIn(0f, 1f)
                drawRect(fill, Offset(0f, size.height - h), Size(size.width, h))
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
        Text(if (holding) "Keep holding" else "Hold to stop", style = MaterialTheme.typography.displaySmall)
    }
}
