package com.daygroups.app.alarm

import android.content.Intent
import android.os.Bundle
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.daygroups.app.ui.BigTime
import com.daygroups.app.ui.theme.DayGroupsTheme
import com.daygroups.app.ui.theme.DgColors
import kotlin.math.roundToInt

/** Shown over the lock screen when an alarm rings (launched by the notification's full-screen intent). */
class RingActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        setContent {
            DayGroupsTheme {
                val info by RingState.current.collectAsStateWithLifecycle()
                LaunchedEffect(info) { if (info == null) finish() }
                info?.let { i ->
                    RingScreen(
                        i,
                        onDismiss = { send(AlarmService.ACTION_DISMISS) },
                        onSnooze = { send(AlarmService.ACTION_SNOOZE) }
                    )
                }
            }
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) return true
        return super.onKeyDown(keyCode, event)
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) return true
        return super.onKeyUp(keyCode, event)
    }

    private fun send(action: String) {
        startService(Intent(this, AlarmService::class.java).setAction(action))
    }
}

@Composable
private fun RingScreen(info: RingInfo, onDismiss: () -> Unit, onSnooze: () -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .background(DgColors.Background)
            .systemBarsPadding()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        // Scrolls so a long label at a large font size can never push the buttons off screen.
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top = 64.dp)
        ) {
            Text(
                info.groupName, color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(12.dp))
            BigTime(info.timeText)
            Spacer(Modifier.height(8.dp))
            Text(info.label, color = DgColors.Text, style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
        }
        Column(verticalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.padding(top = 16.dp, bottom = 32.dp)) {
            OutlinedButton(
                onClick = onSnooze,
                shape = MaterialTheme.shapes.medium,
                border = BorderStroke(1.dp, DgColors.Hairline),
                modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp)
            ) {
                Text("Snooze ${info.snoozeMinutes} min", style = MaterialTheme.typography.titleMedium.copy(fontSize = 20.sp))
            }
            HoldToDismissButton(onDismiss = onDismiss)
        }
    }
}

@Composable
private fun HoldToDismissButton(onDismiss: () -> Unit) {
    val haptic = LocalHapticFeedback.current
    var holding by remember { mutableStateOf(false) }
    val progress = remember { Animatable(0f) }
    val currentOnDismiss by rememberUpdatedState(onDismiss)

    LaunchedEffect(holding) {
        if (holding) {
            val remainingMs = (1200f * (1f - progress.value)).roundToInt().coerceAtLeast(1)
            progress.animateTo(1f, tween(durationMillis = remainingMs, easing = LinearEasing))
            if (progress.value >= 1f) {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                currentOnDismiss()
            }
        } else {
            progress.animateTo(0f, tween(durationMillis = 180))
        }
    }

    val shape = MaterialTheme.shapes.medium
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .clip(shape)
            .background(DgColors.Raised)
            .border(1.dp, DgColors.Gold, shape)
            .pointerInput(Unit) {
                detectTapGestures(
                    onPress = {
                        holding = true
                        try {
                            awaitRelease()
                        } finally {
                            holding = false
                        }
                    }
                )
            }
            .semantics {
                onClick(label = "Dismiss") {
                    currentOnDismiss()
                    true
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Box(
            Modifier
                .matchParentSize()
                .drawBehind {
                    val p = progress.value.coerceIn(0f, 1f)
                    if (p > 0f) drawRect(DgColors.Gold, size = Size(size.width * p, size.height))
                }
        )
        Text(
            text = if (holding) "Keep holding…" else "Hold to dismiss",
            color = if (progress.value > 0.5f) DgColors.OnGold else DgColors.Text,
            style = MaterialTheme.typography.titleMedium.copy(fontSize = 20.sp)
        )
    }
}
