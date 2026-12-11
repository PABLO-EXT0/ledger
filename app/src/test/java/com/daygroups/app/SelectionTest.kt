package com.daygroups.app

import com.daygroups.app.domain.Selection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class SelectionTest {
    @Test fun emptyIsInactive() {
        assertFalse(Selection().active)
        assertEquals(0, Selection().count)
    }

    @Test fun toggleAddsAndRemovesAndLeavesModeWhenEmpty() {
        val s = Selection().toggle(1)
        assertTrue(s.active && 1L in s)
        assertFalse(s.toggle(1).active)
    }

    @Test fun addIsIdempotent() {
        assertEquals(1, Selection().add(4).add(4).count)
    }

    @Test fun selectAllOnlyCoversVisible() {
        val s = Selection(setOf(9)).selectAll(listOf(1, 2, 3))
        assertEquals(setOf(1L, 2L, 3L), s.ids)
        assertTrue(s.allSelected(listOf(1, 2, 3)))
        assertFalse(s.toggle(2).allSelected(listOf(1, 2, 3)))
        assertFalse(Selection().allSelected(emptyList()))
    }

    @Test fun withinDropsHiddenIds() {
        val s = Selection(setOf(1, 2, 3))
        assertEquals(setOf(2L), s.within(listOf(2, 5)).ids)
        assertSame(s, s.within(listOf(1, 2, 3, 4)))
        assertFalse(s.within(emptyList()).active)
    }

    @Test fun clearEmpties() {
        assertFalse(Selection(setOf(1, 2)).clear().active)
    }
}
