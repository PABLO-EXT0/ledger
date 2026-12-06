package com.daygroups.app.ui

import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.staticCompositionLocalOf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * One "Undo" bar shared by the screens, so it survives leaving the screen where something was deleted.
 * A screen that can be underneath it shows [state] in its Scaffold.
 */
class Undo(private val scope: CoroutineScope) {
    val state = SnackbarHostState()

    /** Shows [message] for a few seconds; [expired] runs if the chance to undo passes. */
    fun offer(message: String, undo: () -> Unit, expired: () -> Unit = {}) {
        scope.launch {
            state.currentSnackbarData?.dismiss()
            val result = state.showSnackbar(message, "Undo", duration = SnackbarDuration.Short)
            if (result == SnackbarResult.ActionPerformed) undo() else expired()
        }
    }
}

val LocalUndo = staticCompositionLocalOf<Undo> { error("No Undo provided") }
