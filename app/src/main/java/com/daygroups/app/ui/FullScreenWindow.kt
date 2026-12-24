package com.daygroups.app.ui

import android.os.Build
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.WindowManager
import androidx.activity.ComponentDialog
import androidx.activity.addCallback
import android.view.Window
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCompositionContext
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.lifecycle.findViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import com.daygroups.app.R

/** The window this is in, where that is not the activity's own. */
internal val LocalWindow = staticCompositionLocalOf<Window?> { null }

/**
 * A window over everything in the app, open sheets and dialogs too, that covers the whole screen.
 *
 * Compose's own Dialog cannot do that: it takes its height from the configuration, which up to Android 14 leaves out the
 * system bars, so the window ends up too short and floats in the middle with the app showing above and below.
 */
@Composable
fun FullScreenWindow(onBack: () -> Unit, content: @Composable () -> Unit) {
    val view = LocalView.current
    val parent = rememberCompositionContext()
    val back by rememberUpdatedState(onBack)
    val shown by rememberUpdatedState(content)

    DisposableEffect(view) {
        // The activity's theme, because a dialog theme would make the window float.
        val dialog = ComponentDialog(view.context, R.style.Theme_DayGroups)
        val inside = ComposeView(view.context).apply {
            // The activity's, so that the drawing stops when the app is left.
            setViewTreeLifecycleOwner(view.findViewTreeLifecycleOwner())
            setParentCompositionContext(parent)
            setContent { CompositionLocalProvider(LocalWindow provides dialog.window) { shown() } }
        }
        dialog.setContentView(inside)
        dialog.setCanceledOnTouchOutside(false)
        dialog.onBackPressedDispatcher.addCallback(dialog) { back() }
        dialog.window?.let { w ->
            w.setLayout(MATCH_PARENT, MATCH_PARENT)
            WindowCompat.setDecorFitsSystemWindows(w, false)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) w.isNavigationBarContrastEnforced = false
            // Under the camera hole as well.
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                w.attributes = w.attributes.apply { layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS }
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                w.attributes = w.attributes.apply { layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES }
            }
        }
        dialog.show()
        onDispose {
            dialog.dismiss()
            inside.disposeComposition()
        }
    }
}
