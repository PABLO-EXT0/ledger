package com.daygroups.app.ui

import android.os.SystemClock

/**
 * For buttons that move on to the next thing once pressed: a second press right after is a double tap,
 * not a wish for the next one. The web screens do the same with J.once.
 */
class TapGuard(private val clock: () -> Long = SystemClock::elapsedRealtime) {
    private var last: Long? = null

    fun run(action: () -> Unit) {
        val now = clock()
        if (last?.let { now - it in 0 until GAP_MS } == true) return
        last = now
        action()
    }

    companion object {
        const val GAP_MS = 600L

        // One for each kind of press, shared by every button that does it.
        val alarmSkip = TapGuard()
        val bringBack = TapGuard()
        val routineDone = TapGuard()
        val dueSkip = TapGuard()
        val timerCancel = TapGuard()
    }
}
