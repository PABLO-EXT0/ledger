package com.daygroups.app

import android.os.Looper
import com.daygroups.app.alarm.RingInfo
import com.daygroups.app.alarm.RingState
import com.daygroups.app.ui.MainActivity
import java.util.concurrent.TimeUnit
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowChoreographer
import org.robolectric.shadows.ShadowDialog

/** Opening the app while something rings, after its notification was swiped away. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-440dpi")
class RingWindowTest {
    @After fun quiet() { RingState.current.value = null }

    private fun run(ms: Long) = repeat((ms / 16).toInt()) { shadowOf(Looper.getMainLooper()).idleFor(16, TimeUnit.MILLISECONDS) }

    @Test fun `the ringing screen covers the whole app`() {
        ShadowChoreographer.setFrameDelay(java.time.Duration.ofMillis(16))
        ShadowChoreographer.setPaused(true)
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        run(600)
        // Up to Android 14 this leaves out the system bars, which a real screen has and this one does not.
        activity.resources.configuration.screenHeightDp -= 72
        RingState.current.value = RingInfo(1, "Wake up", "Weekday mornings", "6:30 AM", null, false, 10)
        run(500)

        val ring = ShadowDialog.getLatestDialog()
        assertNotNull(ring)
        val app = activity.window.decorView
        val content = ring.window!!.decorView
        assertEquals(app.width to app.height, content.width to content.height)

        RingState.current.value = null
        run(300)
        assertFalse(ring.isShowing)
    }
}
