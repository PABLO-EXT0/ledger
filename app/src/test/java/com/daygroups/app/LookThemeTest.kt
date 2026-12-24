package com.daygroups.app

import android.app.Application
import android.content.Context
import android.os.Looper
import com.daygroups.app.ui.theme.Area
import com.daygroups.app.ui.theme.Look
import com.daygroups.app.ui.theme.Part
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** The choice of look: what is kept, and what follows it. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class LookThemeTest {
    private val app get() = RuntimeEnvironment.getApplication()
    private fun stored() = app.createDeviceProtectedStorageContext().getSharedPreferences("look", Context.MODE_PRIVATE)

    @After fun back() {
        Look.set(app, Look.JELLY)
        // Compose hears of a change on the main thread; left waiting there, it would stop the clock for the next class.
        shadowOf(Looper.getMainLooper()).idle()
    }

    @Test fun `an update starts in Jelly`() {
        stored().edit().clear().commit()
        Look.load(app)
        assertEquals(Look.JELLY, Look.now)
    }

    @Test fun `the choice is kept where it can be read before the first unlock`() {
        Look.set(app, Look.CLASSIC)
        assertEquals("CLASSIC", stored().getString("theme", null))
        Look.set(app, Look.JELLY)
        stored().edit().putString("theme", "CLASSIC").commit()
        Look.load(app)
        assertTrue(Look.classic)
    }

    @Test fun `a value that cannot be read gives Jelly`() {
        stored().edit().putString("theme", "PLASMA").commit()
        Look.load(app)
        assertEquals(Look.JELLY, Look.now)
        stored().edit().putInt("theme", 4).commit()
        Look.load(app)
        assertEquals(Look.JELLY, Look.now)
    }

    @Test fun `the colours follow the look`() {
        for (area in Area.entries) {
            Look.set(app, Look.CLASSIC)
            val classic = area.colors
            assertTrue(classic.classic)
            assertTrue(classic.strong.flat && classic.mild.flat && classic.inverse().strong.flat)
            // A finished step lays its strong piece inside the turned colours: it must not vanish into the text on it.
            assertEquals(classic.accent, classic.inverse().strong.body)
            Look.set(app, Look.JELLY)
            assertFalse(area.colors.classic)
            assertEquals(area.at(Part.now), area.colors)
        }
    }
}
