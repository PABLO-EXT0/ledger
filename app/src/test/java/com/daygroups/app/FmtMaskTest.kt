package com.daygroups.app

import com.daygroups.app.util.Fmt
import org.junit.Assert.assertEquals
import org.junit.Test

class FmtMaskTest {
    @Test fun hiddenMasksText() {
        assertEquals("••••", Fmt.masked("1,234", true))
    }

    @Test fun visibleKeepsText() {
        assertEquals("1,234", Fmt.masked("1,234", false))
    }

    @Test fun descIsStable() {
        assertEquals("Amount hidden", Fmt.HIDDEN_DESC)
    }
}
