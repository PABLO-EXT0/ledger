package com.daygroups.app

import android.app.Application
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.daygroups.app.alarm.AlarmScheduler
import com.daygroups.app.alarm.AlarmService
import com.daygroups.app.alarm.RingInfo
import com.daygroups.app.ui.RingScreen
import com.daygroups.app.ui.theme.Look
import java.time.Duration
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowChoreographer

/** What a finger does to the ringing screen. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w390dp-h844dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RingTouchTest {
    /** Where things are, as shares of the height. */
    private val SNOOZE = 0.06f
    private val MIDDLE = 0.4f
    private val STOP = 0.91f

    private var info by mutableStateOf(RingInfo(1, "Wake up", "Mornings", "6:30 AM", null, false, 10))
    private lateinit var controller: ActivityController<ComponentActivity>
    private val activity get() = controller.get()
    private var down = 0L

    private fun run(ms: Long) = repeat((ms / 16).toInt()) { shadowOf(Looper.getMainLooper()).idleFor(16, TimeUnit.MILLISECONDS) }

    @Before fun show() {
        ShadowChoreographer.setFrameDelay(Duration.ofMillis(16))
        ShadowChoreographer.setPaused(true)
        controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        // The first half of the test is the Jelly screen, which no setting leads to for now.
        Look.set(RuntimeEnvironment.getApplication(), Look.JELLY)
        activity.setContent { RingScreen(info) }
        run(200)
    }

    private fun touch(action: Int, y: Float) {
        val now = SystemClock.uptimeMillis()
        if (action == MotionEvent.ACTION_DOWN) down = now
        val v = activity.window.decorView
        v.dispatchTouchEvent(MotionEvent.obtain(down, now, action, v.width / 2f, v.height * y, 0))
    }

    private fun press(ms: Long, y: Float) {
        touch(MotionEvent.ACTION_DOWN, y)
        run(ms)
        touch(MotionEvent.ACTION_UP, y)
        run(100)
    }

    private fun sent() = generateSequence { shadowOf(RuntimeEnvironment.getApplication()).nextStartedService }
        .map { it.action to it.getLongExtra(AlarmScheduler.EXTRA_ID, -1) }.toList()

    /** One test for everything: Compose keeps its frame clock for the life of the process, and it stops with the first test. */
    @Test fun `what a finger does`() {
        // Not in the first moment.
        press(60, SNOOZE)
        assertEquals(emptyList<Any>(), sent())
        run(700)
        press(60, SNOOZE)
        assertEquals(listOf(AlarmService.ACTION_SNOOZE to 1L), sent())

        // The number in the middle does nothing, tapped or held, and neither does a tap on the stop button.
        press(60, MIDDLE)
        press(2000, MIDDLE)
        press(60, STOP)
        assertEquals(emptyList<Any>(), sent())

        // Letting go early does nothing, holding stops once.
        press(900, STOP)
        assertEquals(emptyList<Any>(), sent())
        run(600)
        press(2500, STOP)
        assertEquals(listOf(AlarmService.ACTION_DISMISS to 1L), sent())

        // A finger still holding does not stop the next alarm.
        run(600)
        touch(MotionEvent.ACTION_DOWN, STOP)
        run(1000)
        info = info.copy(alarmId = 2)
        run(2500)
        assertEquals(emptyList<Any>(), sent())
        touch(MotionEvent.ACTION_UP, STOP)
        run(100)
        assertEquals(emptyList<Any>(), sent())
        press(1500, STOP)
        assertEquals(listOf(AlarmService.ACTION_DISMISS to 2L), sent())

        // Classic and Sand have the same order.
        try {
            listOf(Look.CLASSIC to 3L, Look.SAND to 4L).forEach { (look, id) ->
                Look.set(RuntimeEnvironment.getApplication(), look)
                info = info.copy(alarmId = id)
                run(900)
                press(60, SNOOZE)
                assertEquals(look.name, listOf(AlarmService.ACTION_SNOOZE to id), sent())
                press(60, MIDDLE)
                press(2000, MIDDLE)
                press(900, STOP)
                assertEquals("$look: the middle, and let go early", emptyList<Any>(), sent())
                run(600)
                press(2000, STOP)
                assertEquals(look.name, listOf(AlarmService.ACTION_DISMISS to id), sent())
            }
        } finally {
            Look.set(RuntimeEnvironment.getApplication(), Look.JELLY)
            // Nothing may be left waiting: the clock that Compose keeps would stay stopped for the next class.
            run(500)
            controller.pause().stop().destroy()
            run(500)
        }
    }
}
