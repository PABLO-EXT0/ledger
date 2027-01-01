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

    @Test fun `a new phone starts in Sand`() {
        stored().edit().clear().commit()
        Look.load(app)
        assertEquals(Look.SAND, Look.now)
    }

    @Test fun `what an older version stored does not keep a phone from Sand`() {
        stored().edit().clear().putString("theme", "CLASSIC").commit()
        Look.load(app)
        assertEquals(Look.SAND, Look.now)
        Look.set(app, Look.JELLY)
        Look.load(app)
        assertEquals(Look.SAND, Look.now)
    }

    @Test fun `Classic stays once chosen`() {
        Look.set(app, Look.CLASSIC)
        Look.load(app)
        assertEquals(Look.CLASSIC, Look.now)
    }

    @Test fun `the colours follow the look`() {
        for (area in Area.entries) {
            Look.set(app, Look.CLASSIC)
            val classic = area.colors
            assertTrue(classic.classic)
            assertTrue(classic.strong.flat && classic.mild.flat && classic.inverse().strong.flat)
            // A finished step lays its strong piece inside the turned colours: it must not vanish into the text on it.
            assertEquals(classic.accent, classic.inverse().strong.body)
            Look.set(app, Look.SAND)
            val sand = area.colors
            assertTrue(sand.sand && sand.classic && sand.inverse().sand)
            Look.set(app, Look.JELLY)
            assertFalse(area.colors.classic)
        }
    }
}
