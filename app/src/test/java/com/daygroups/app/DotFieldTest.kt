package com.daygroups.app

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import com.daygroups.app.ui.DotField
import com.daygroups.app.ui.DotFont
import com.daygroups.app.ui.HUE_WHITE
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class)
class DotFieldTest {
    private val field = DotField(DotFont.of(RuntimeEnvironment.getApplication())).also { it.resize(560, 400, 10) }

    @Test fun gridFillsTheSpace() {
        assertEquals(56, field.cols)
        assertEquals(40, field.rows)
    }

    @Test fun longNumbersShrinkToFit() {
        for (text in listOf("6:30", "12/14", "1,234,567", "99:59:59", "12,345,678")) {
            val word = field.fit(text, 40, 15)
            assertTrue("$text is ${word.width} wide", word.width <= 40)
        }
    }

    @Test fun numbersSettleAndLightUp() {
        field.clear()
        field.write(field.fit("6:30", 40, 15), 2, 2, HUE_WHITE)
        field.step(0.016f)
        assertTrue(field.busy)
        repeat(60) { field.step(0.016f) }
        assertFalse(field.busy)
        val image = Bitmap.createBitmap(560, 400, Bitmap.Config.ARGB_8888)
        field.draw(Canvas(image))
        val pixels = IntArray(560 * 400).also { image.getPixels(it, 0, 560, 0, 0, 560, 400) }
        assertTrue(pixels.count { it == -1 } > 2_000)
    }

    @Test fun aWaveEndsAndLetsTheWallRest() {
        field.clear()
        field.wave(100f, 100f, 1)
        field.step(0.016f)
        assertTrue(field.busy)
        repeat(100) { field.step(0.016f) }
        assertFalse(field.busy)
    }

    @Test fun nothingIsDrawnOutsideTheGrid() {
        field.clear()
        field.write(field.fit("88:88", 56, 20), -5, 35, HUE_WHITE)
        field.finger(-50f, 900f, true)
        repeat(20) { field.step(0.016f) }
        field.draw(Canvas(Bitmap.createBitmap(560, 400, Bitmap.Config.ARGB_8888)), 123f)
    }
}
