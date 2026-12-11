package com.daygroups.app

import com.daygroups.app.data.CategoryEntity
import com.daygroups.app.domain.Restore
import org.junit.Assert.assertEquals
import org.junit.Test

class RestoreTest {
    @Test fun insertAtPutsItemBackInItsPlace() {
        val c = CategoryEntity("Food", 100)
        val rest = listOf(CategoryEntity("A"), CategoryEntity("B"), CategoryEntity("C"))
        assertEquals(listOf(rest[0], c, rest[1], rest[2]), Restore.insertAt(rest, c, 1))
        assertEquals(rest + c, Restore.insertAt(rest, c, 99))
        assertEquals(listOf(c) + rest, Restore.insertAt(rest, c, -3))
    }

    @Test fun changedKeepsOnlyWhatSkipTodayTouched() {
        val before = mapOf(1L to null, 2L to 500L, 3L to 700L)
        val after = mapOf(1L to 900L, 2L to 500L, 3L to 800L)
        assertEquals(mapOf(1L to null, 3L to 700L), Restore.changed(before, after))
        assertEquals(emptyMap<Long, Long?>(), Restore.changed(before, before))
    }

    @Test fun keysSurviveOnlyWhenRemindersCameAlong() {
        assertEquals("r1:2026-12", Restore.keyToKeep("r1:2026-12", true))
        assertEquals(null, Restore.keyToKeep("r1:2026-12", false))
        assertEquals(null, Restore.keyToKeep(null, true))
    }
}
