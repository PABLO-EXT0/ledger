package com.daygroups.app

import android.app.Application
import com.daygroups.app.ui.sand.Bed
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The sand at the foot of the start screen. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class SandBedTest {
    private val full = intArrayOf(7, 22, 30, 24, 20)

    private fun bed(rows: Int) = Bed().apply {
        size(271, rows)
        pour(full, still = true)
        rest()
    }

    private fun Bed.rest() {
        var left = 2000
        while (active && left-- > 0) step()
    }

    @Test fun `a full day fits in a low bed`() {
        // It used to push most of itself out through the floor.
        val grains = bed(38).grains
        assertTrue("$grains grains", grains > 271 * 38 / 2)
    }

    @Test fun `swiping through the sand loses none of it`() {
        for (rows in intArrayOf(38, 63)) {
            val bed = bed(rows)
            val before = bed.grains
            repeat(10) {
                for (x in 0 until 270 step 9) {
                    bed.dig(x, rows - 8, if (it % 2 == 0) 6f else -6f, 4f)
                    bed.step()
                }
            }
            bed.rest()
            assertEquals(before, bed.grains)
        }
    }
}
