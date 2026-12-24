package com.daygroups.app.ui.jelly

import android.widget.FrameLayout
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imeAnimationTarget
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.daygroups.app.Repo
import com.daygroups.app.ui.theme.Area
import kotlinx.coroutines.delay

/** The web screens from edge to edge. They stay in place, asleep, while a page of the app covers them ([front] is false). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun JellyScreen(host: JellyHost, front: Boolean, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val owner = LocalLifecycleOwner.current
    var awake by remember { mutableStateOf(false) }

    val density = LocalDensity.current
    val direction = LocalLayoutDirection.current
    val bars = WindowInsets.systemBars.union(WindowInsets.displayCutout).union(WindowInsets.imeAnimationTarget)
    with(density) {
        val now = Insets(
            bars.getTop(this).toDp().value, bars.getRight(this, direction).toDp().value,
            bars.getBottom(this).toDp().value, bars.getLeft(this, direction).toDp().value
        )
        LaunchedEffect(now) { JellyCore.insets = now }
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        JellyCore.checkPermissions(ctx.applicationContext)
        Repo.showTimers() // covers the notification permission having just been granted
    }
    LaunchedEffect(owner) {
        owner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            awake = true
            try { kotlinx.coroutines.awaitCancellation() } finally { awake = false }
        }
    }
    LaunchedEffect(front, awake, host.generation) {
        if (awake && !front) delay(400) // until the page that slides over it has arrived
        host.show(awake && front)
    }
    LaunchedEffect(front, awake, host.ready) {
        if (front && awake && host.ready) JellyCore.news.collect { host.push() }
    }
    LaunchedEffect(front, awake, host.ready, host.generation) {
        if (front && awake && !host.ready) {
            delay(JellyHost.PATIENCE_MS)
            host.late()
        }
    }

    Box(modifier.fillMaxSize().background(Area.ALARMS.colors.card)) {
        key(host.generation) {
            AndroidView(
                factory = { c -> FrameLayout(c).apply { host.view(c)?.let { addView(it) } } },
                modifier = Modifier.fillMaxSize(),
                onRelease = { frame ->
                    // Taken out, not destroyed: the next activity gets it back as it is.
                    frame.getChildAt(0)?.let { v -> frame.removeView(v); host.release(v) }
                }
            )
        }
    }
}
