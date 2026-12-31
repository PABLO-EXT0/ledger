package com.daygroups.app

import android.app.Application
import android.content.Context
import android.os.Looper
import com.daygroups.app.ui.theme.Area
import com.daygroups.app.ui.theme.Look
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

/** Which look the app starts in, and what follows it. */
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

    @Test fun `a new phone starts in Classic`() {
        stored().edit().clear().commit()
        Look.load(app)
        assertEquals(Look.CLASSIC, Look.now)
    }

    @Test fun `a phone that had Jelly chosen starts in Classic`() {
        Look.set(app, Look.JELLY)
        Look.load(app)
        assertEquals(Look.CLASSIC, Look.now)
        // The stored choice is left as it was, for when Jelly is offered again.
        assertEquals("JELLY", stored().getString("theme", null))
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
        }
    }
}
