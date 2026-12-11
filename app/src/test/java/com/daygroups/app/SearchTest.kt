package com.daygroups.app

import com.daygroups.app.data.*
import com.daygroups.app.domain.Budget
import com.daygroups.app.ui.GroupUi
import com.daygroups.app.util.Search
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchTest {
    private val accounts = Budget.DEFAULT_ACCOUNTS
    private fun e(note: String = "", cat: String = "", acc: Int = ACC_BANK, to: Int = -1) =
        EntryEntity(0, 0, acc, TX_PAY, 10, to, cat, note)

    @Test fun blankQueryMatchesEverything() {
        assertTrue(Search.matches("", "x"))
        assertTrue(Search.matches("   ", null))
        assertTrue(Search.matches("", *emptyArray<String>()))
    }

    @Test fun caseInsensitiveAndTrimmed() {
        assertTrue(Search.matches("COFFEE", "Morning coffee"))
        assertTrue(Search.matches("  coffee ", "Morning COFFEE"))
        assertFalse(Search.matches("tea", "Morning coffee", null))
    }

    @Test fun entryMatchesNoteCategoryAndAccounts() {
        val bankName = Budget.accountName(ACC_BANK, accounts)
        val cashName = Budget.accountName(ACC_CASH, accounts)
        assertTrue(Search.entry(e(note = "Lunch with Sam"), accounts, "sam"))
        assertTrue(Search.entry(e(cat = "Groceries"), accounts, "grocer"))
        assertTrue(Search.entry(e(), accounts, bankName.uppercase()))
        assertTrue(Search.entry(e(acc = ACC_BANK, to = ACC_CASH), accounts, cashName.lowercase()))
        assertFalse(Search.entry(e(note = "x"), accounts, "zzzz"))
        assertTrue(Search.entry(e(), accounts, ""))
    }

    @Test fun productMatchesNameAndCategory() {
        val p = ProductEntity(name = "Vitamin C Serum", category = "Skin")
        assertTrue(Search.product(p, "serum"))
        assertTrue(Search.product(p, "SKIN"))
        assertFalse(Search.product(p, "hair"))
    }

    @Test fun groupMatchesNameOrAlarmLabel() {
        val g = GroupUi(GroupEntity(name = "Work days"), 2, 0, 0, 0, null, labels = listOf("Standup", "Gym"))
        assertTrue(Search.group(g, "WORK"))
        assertTrue(Search.group(g, "gym"))
        assertFalse(Search.group(g, "swim"))
        assertEquals(true, Search.group(g, ""))
    }
}
