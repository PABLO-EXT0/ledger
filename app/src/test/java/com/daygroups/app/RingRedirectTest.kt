package com.daygroups.app

import android.content.Intent
import android.os.Looper
import com.daygroups.app.alarm.RingActivity
import com.daygroups.app.alarm.RingInfo
import com.daygroups.app.alarm.RingState
import com.daygroups.app.ui.MainActivity
import java.util.concurrent.TimeUnit
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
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
class RingRedirectTest {
    private val ring = RingInfo(1, "Wake up", "Weekday mornings", "6:30 AM", null, false, 10)

    @After fun quiet() { RingState.current.value = null }

    private fun run(ms: Long) = repeat((ms / 16).toInt()) { shadowOf(Looper.getMainLooper()).idleFor(16, TimeUnit.MILLISECONDS) }

    /** One test, because Compose only draws for the first one in a process here. */
    @Test fun `the app leads to the ringing screen and that leaves the app`() {
        ShadowChoreographer.setFrameDelay(java.time.Duration.ofMillis(16))
        ShadowChoreographer.setPaused(true)
        backGoesHomeAndTheRingClosesWhenItEnds()
        appLeadsToTheRingEachTimeItIsOpened()
    }

    private fun backGoesHomeAndTheRingClosesWhenItEnds() {
        RingState.current.value = ring
        val ctx = org.robolectric.RuntimeEnvironment.getApplication()
        val screen = Robolectric.buildActivity(RingActivity::class.java, RingActivity.fromApp(ctx)).setup().get()
        run(300)
        screen.onBackPressedDispatcher.onBackPressed()
        assertTrue(Intent.CATEGORY_HOME in shadowOf(screen).nextStartedActivity.categories)
        assertFalse(screen.isFinishing)

        RingState.current.value = null
        run(300)
        assertTrue(screen.isFinishing)
    }

    private fun appLeadsToTheRingEachTimeItIsOpened() {
        val app = Robolectric.buildActivity(MainActivity::class.java).setup()
        val started = shadowOf(app.get())
        run(300)
        assertNull(started.nextStartedActivity)

        RingState.current.value = ring
        run(300)
        assertEquals(RingActivity::class.java.name, started.nextStartedActivity.component!!.className)
        assertNull(started.nextStartedActivity)
        assertNull(ShadowDialog.getLatestDialog())

        app.pause()
        run(100)
        app.resume()
        run(300)
        assertEquals(RingActivity::class.java.name, started.nextStartedActivity.component!!.className)

        app.pause()
        RingState.current.value = null
        app.resume()
        run(300)
        assertNull(started.nextStartedActivity)
    }
}
