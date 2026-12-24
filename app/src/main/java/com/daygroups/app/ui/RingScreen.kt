package com.daygroups.app.ui

import android.app.Activity
import android.content.Intent
import android.os.SystemClock
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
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
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.daygroups.app.Repo
import com.daygroups.app.alarm.AlarmScheduler
import com.daygroups.app.alarm.AlarmService
import com.daygroups.app.alarm.RingInfo
import com.daygroups.app.ui.theme.Area
import com.daygroups.app.ui.theme.CardTheme
import com.daygroups.app.ui.theme.DgColors
import com.daygroups.app.ui.theme.LocalPalette
import com.daygroups.app.ui.theme.Look
import com.daygroups.app.ui.theme.Part
import kotlin.math.PI
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

private const val HOLD_S = 1.2f
private const val SETTLE_MS = 700L

/** A finger that leaves sooner than this meant to tap. */
private const val TAP_MS = 350L

/** How a finger on the number stands: how far it is squeezed, and the springs that follow it. */
@Stable
private class Squeeze(private val still: Boolean) {
    var time = 0f
    /** 0 to 1 over the time it takes to stop. */
    var hold = 0f
    var held = false
    /** 1 is flat. */
    var flat = 0f
    private var speed = 0f
    private var sag = 0f
    private val kick = FloatArray(MAX)
    private val kickSpeed = FloatArray(MAX)
    private var beat = -1

    var frame by mutableLongStateOf(0L)

    val pulse get() = if (still) 0.35f else (0.5f + 0.5f * sin(time * 5.2f - 1.4f)).pow(1.6f)
    val boil get() = if (still) 0f else (0.45f + 0.55f * pulse) * (0.55f + flat.coerceIn(0f, 1f) * 1.3f)

    fun give(i: Int) = (kick.getOrElse(i) { 0f } - flat * 0.79f).coerceIn(-0.83f, 0.4f)

    /** Melts a little, for the moment before the screen goes. */
    fun snoozed() { sag = 0.5f }

    /** Returns true once it has been held long enough. */
    fun step(dt: Float): Boolean {
        time += dt
        val before = hold
        hold = (hold + if (held) dt / HOLD_S else -dt * 3.4f).coerceIn(0f, 1f)
        val to = if (held) min(1f, 0.16f + hold * 0.86f) else sag
        // Should nothing come of the tap, the number stands up again.
        sag = max(0f, sag - dt * 0.5f)
        if (still) flat = to else {
            var left = dt
            while (left > 0f) {
                val h = min(left, 1f / 120f)
                speed += ((to - flat) * 260f - speed * 13f) * h
                flat += speed * h
                for (i in 0 until MAX) {
                    kickSpeed[i] += (-kick[i] * 300f - kickSpeed[i] * 7f) * h
                    kick[i] += kickSpeed[i] * h
                }
                left -= h
            }
            // Every beat goes through the digits from left to right.
            val n = (time / (PI.toFloat() * 2 / 5.2f)).toInt()
            if (n != beat) { beat = n; for (i in 0 until MAX) kickSpeed[i] += 2.4f - 0.25f * i }
        }
        frame++
        return before < 1f && hold >= 1f
    }

    private companion object { const val MAX = 8 }
}

/**
 * What a ringing alarm or timer shows, over the lock screen and inside the app: the time in boiling gel on a ground that
 * beats. A tap snoozes. Holding squeezes the number flat, and once it gives up, the ringing stops.
 */
@Composable
fun RingScreen(info: RingInfo) {
    if (Look.classic) ClassicRingScreen(info) else GelRingScreen(info)
}

@Composable
private fun GelRingScreen(info: RingInfo) {
    val ctx = LocalContext.current
    fun send(action: String) {
        ctx.startService(Intent(ctx, AlarmService::class.java).setAction(action).putExtra(AlarmScheduler.EXTRA_ID, info.alarmId))
    }
    val isTimer = info.alarmId >= Repo.TIMER_BASE
    val area = if (isTimer) Area.TIMER else Area.ALARMS
    // It can appear under a finger that was already on its way to something else.
    // The app may have been asleep since another part of the day.
    val shownAt = remember(info) { Part.refresh(); SystemClock.uptimeMillis() }
    val time = info.timeText.substringBefore(' ')
    val still = remember { motionOff(ctx) }
    // Fresh for every ring, so a finger still holding cannot stop the next one too.
    val squeeze = remember(info.alarmId) { Squeeze(still) }
    val snooze = {
        if (SystemClock.uptimeMillis() - shownAt > SETTLE_MS) {
            squeeze.snoozed()
            send(AlarmService.ACTION_SNOOZE)
        }
    }

    CardTheme(area.colors) {
        val p = LocalPalette.current
        BarIcons(!p.dark)
        val beat = lerp(p.card, p.gel.body, if (p.gel.lamp) 0.2f else if (p.dark) 0.12f else 0.3f)
        BoxWithConstraints(Modifier.fillMaxSize().drawBehind {
            squeeze.frame
            drawRect(lerp(p.card, beat, squeeze.pulse * (1 - squeeze.hold * 0.8f)))
        }) {
            val low = maxHeight < 480.dp
            // The same room on both sides, so that the text stays in the middle under the time with a bar or camera on one side.
            val safe = WindowInsets.systemBars.union(WindowInsets.displayCutout).asPaddingValues()
            val side = maxOf(safe.calculateLeftPadding(LayoutDirection.Ltr), safe.calculateRightPadding(LayoutDirection.Ltr))
            Column(
                Modifier.fillMaxSize()
                    .padding(top = safe.calculateTopPadding(), bottom = safe.calculateBottomPadding() + if (low) 12.dp else 22.dp)
                    .padding(horizontal = side + 14.dp)
            ) {
                key(info.alarmId) {
                    HoldToStop(info, time, area, squeeze, low, Modifier.weight(1f).fillMaxWidth(), snooze) { send(AlarmService.ACTION_DISMISS) }
                }
                Spacer(Modifier.height(if (low) 6.dp else 18.dp))
                WideButton(snooze, Modifier.fillMaxWidth().padding(horizontal = 6.dp), minHeight = if (low) 58.dp else 84.dp, corner = 42.dp) {
                    Text(
                        if (isTimer) "Tap for one more minute" else "Tap to snooze ${info.snoozeMinutes} min",
                        style = MaterialTheme.typography.titleLarge.copy(fontSize = 22.sp, textAlign = TextAlign.Center)
                    )
                }
            }
        }
    }
}

/** The number with its words: squeezed flat while held, a tap snoozes; screen readers get it as a plain button that stops. */
@Composable
private fun HoldToStop(
    info: RingInfo, time: String, area: Area, squeeze: Squeeze, low: Boolean, modifier: Modifier, onTap: () -> Unit, onStop: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    var holding by remember { mutableStateOf(false) }
    val stop by rememberUpdatedState(onStop)
    val tap by rememberUpdatedState(onTap)
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(squeeze) {
        owner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            var last = 0L
            while (true) withFrameNanos { t ->
                val done = squeeze.step(if (last == 0L) 0.016f else ((t - last) / 1e9f).coerceIn(0.001f, 0.1f))
                last = t
                if (done) {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    stop()
                }
            }
        }
    }

    Column(
        modifier
            .pointerInput(squeeze) {
                awaitEachGesture {
                    awaitFirstDown()
                    val from = SystemClock.uptimeMillis()
                    squeeze.held = true
                    holding = true
                    val up = try { waitForUpOrCancellation() } finally { squeeze.held = false; holding = false }
                    if (up != null && SystemClock.uptimeMillis() - from < TAP_MS) tap()
                }
            }
            .semantics(mergeDescendants = true) {
                role = Role.Button
                onClick(label = "Stop") { stop(); true }
            },
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        RingTime(info.timeText, time, area, squeeze, Modifier.weight(1f).fillMaxWidth())
        Text(
            info.label, maxLines = if (low) 1 else 3, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
            style = MaterialTheme.typography.titleLarge.copy(fontSize = 32.sp, lineHeight = 36.sp)
        )
        val unit = info.timeText.substringAfter(' ', "")
        val under = listOf(if (unit.isEmpty()) "" else info.timeText, info.groupName).filter { it.isNotBlank() }.joinToString(", ")
        if (under.isNotEmpty()) Text(under, color = DgColors.Text, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
        Text(
            if (holding) "Keep holding" else "Hold to stop", Modifier.padding(top = if (low) 2.dp else 18.dp),
            style = MaterialTheme.typography.titleLarge.copy(fontSize = 24.sp)
        )
    }
}

@Composable
private fun RingTime(spoken: String, time: String, area: Area, squeeze: Squeeze, modifier: Modifier) {
    val res = LocalContext.current.resources
    val p = LocalPalette.current
    val digits = remember(time, area, p.dark) { GelDigits.of(res, area, p.dark, time) }
    if (digits == null) {
        // Digits of another script, or a picture that would not load: the time has to be there all the same.
        Box(modifier.semantics { contentDescription = spoken }, contentAlignment = Alignment.Center) {
            with(LocalDensity.current) { Text(time, maxLines = 1, softWrap = false, style = MaterialTheme.typography.displayLarge.copy(fontSize = 96.dp.toSp(), lineHeight = 104.dp.toSp())) }
        }
        return
    }
    Box(modifier.semantics { contentDescription = spoken }.drawBehind {
        squeeze.frame
        val wide = GelDigits.width(digits)
        // Room to swell on every side.
        val em = min(size.width * 0.94f / wide, min(size.height * 0.84f, 330.dp.toPx()) / GelDigits.TALL)
        val stretch = 1f - 0.12f * squeeze.flat.coerceIn(0f, 1f)
        if (em > 0f) drawIntoCanvas {
            GelDigits.draw(
                it.nativeCanvas, digits, p.gel, (size.width - wide * em) / 2, (size.height - GelDigits.TALL * em) / 2 + em * 0.3f * squeeze.flat.coerceIn(0f, 1f) * stretch,
                em, squeeze.time, squeeze.boil, squeeze::give
            )
        }
    })
}

/** Dark icons in the system bars on a light ground, for the window this is in. */
@Composable
internal fun BarIcons(dark: Boolean) {
    val view = LocalView.current
    val window = (view.context as? Activity)?.window ?: return
    SideEffect {
        WindowCompat.getInsetsController(window, view).run {
            isAppearanceLightStatusBars = dark
            isAppearanceLightNavigationBars = dark
        }
    }
}
