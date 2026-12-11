package com.daygroups.app

import com.daygroups.app.data.*
import com.daygroups.app.domain.Budget
import com.daygroups.app.domain.Csv
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class CsvTest {
    private val today = LocalDate.of(2026, 12, 5)
    private val accounts = Budget.DEFAULT_ACCOUNTS
    private val bank = accounts.first { it.id == ACC_BANK }
    private val cash = accounts.first { it.id == ACC_CASH }
    private val cats = Budget.DEFAULT_CATEGORIES

    private fun e(day: LocalDate, type: Int, amount: Int, acc: Int = ACC_BANK, to: Int = -1, cat: String = "", note: String = "") =
        EntryEntity(0, day.toEpochDay(), acc, type, amount, to, cat, note)

    private fun plan(text: String, existing: List<EntryEntity> = emptyList(), categories: List<String> = cats) =
        Csv.plan(text, accounts, existing, categories, today)

    @Test fun escapesCommasQuotesAndNewlines() {
        assertEquals("plain", Csv.escape("plain"))
        assertEquals("\"a,b\"", Csv.escape("a,b"))
        assertEquals("\"say \"\"hi\"\"\"", Csv.escape("say \"hi\""))
        assertEquals("\"l1\nl2\"", Csv.escape("l1\nl2"))
    }

    @Test fun parsesQuotedFieldsWithEmbeddedSeparators() {
        val rows = Csv.parse("a,\"b,c\",\"d\"\"e\",\"x\r\ny\"\r\n1,2,3,4\n")
        assertEquals(listOf(listOf("a", "b,c", "d\"e", "x\r\ny"), listOf("1", "2", "3", "4")), rows)
    }

    @Test fun toleratesBomLfCrAndNoFinalNewline() {
        assertEquals(listOf(listOf("a", "b"), listOf("c", "d")), Csv.parse("﻿a,b\rc,d"))
        assertEquals(listOf(listOf("a", "b"), listOf("c", "")), Csv.parse("a,b\n\nc,"))
    }

    @Test fun emptyQuotedFieldIsNotABlankLine() {
        assertEquals(listOf(listOf("")), Csv.parse("\"\"\n"))
    }

    @Test fun malformedQuotingIsAnError() {
        for (bad in listOf("a,\"b", "a\"b,c", "\"a\"b,c")) {
            var failed = false
            try { Csv.parse(bad) } catch (ex: Csv.CsvException) { failed = true }
            assertTrue(bad, failed)
        }
    }

    @Test fun roundTripKeepsEveryFieldIncludingAwkwardNotes() {
        val entries = listOf(
            e(today, TX_PAY, 120, ACC_BANK, cat = "Food", note = "lunch, \"big\" one\nsecond line"),
            e(today.minusDays(3), TX_SALARY, 9000, ACC_BANK),
            e(today.minusDays(2), TX_TRANSFER, 500, ACC_BANK, to = ACC_CASH, note = "  spaced  "),
            e(today.minusDays(1), TX_CORRECT, -40, ACC_CASH)
        ).mapIndexed { i, x -> x.copy(id = i + 1L) }
        val csv = Csv.export(entries, accounts)
        val p = plan(csv)
        assertNull(p.fileError)
        assertTrue(p.rejected.toString(), p.rejected.isEmpty())
        assertEquals(entries.map { it.copy(id = 0) }.sortedBy { it.day }, p.toAdd)
    }

    @Test fun roundTripWithBomAndIntoPopulatedLogSkipsDuplicates() {
        val entries = listOf(e(today, TX_PAY, 10, cat = "Food"), e(today, TX_PAY, 10, cat = "Food"))
        val csv = "﻿" + Csv.export(entries, accounts)
        val p = plan(csv, existing = listOf(entries[0].copy(id = 7)))
        assertEquals(1, p.duplicates)
        assertEquals(1, p.toAdd.size)
        assertEquals(entries[0], p.toAdd[0])
    }

    @Test fun keyedExistingEntryStillCountsAsDuplicate() {
        val posted = e(today, TX_PAY, 10, cat = "Food", note = "Rent").copy(id = 3, sourceKey = "r1:2026-12")
        val csv = Csv.export(listOf(posted), accounts)
        val p = plan(csv, existing = listOf(posted))
        assertEquals(1, p.duplicates)
        assertTrue(p.toAdd.isEmpty())
    }

    @Test fun formulaLikeTextIsQuotedOnExportAndRestoredOnImport() {
        val notes = listOf("=1+1", "+x", "@sum", "-cmd", "'=odd", "-5", "'plain", "ok")
        val entries = notes.map { e(today, TX_PAY, 10, cat = "Food", note = it) }
        val csv = Csv.export(entries, accounts)
        assertTrue(csv.contains("'=1+1"))
        assertTrue(csv.contains(",-5\r\n"))
        val p = plan(csv)
        assertTrue(p.rejected.toString(), p.rejected.isEmpty())
        assertEquals(notes, p.toAdd.map { it.note })
    }

    @Test fun matchesAccountsAndCategoriesByNameIgnoringCase() {
        val csv = "date,account,type,amount,to_account,category,note\n2026-12-01, ${bank.name.uppercase()} ,pay,50,,food,\n" +
            "2026-12-01,${bank.name},transfer,20,${cash.name.lowercase()},,\n"
        val p = plan(csv)
        assertTrue(p.rejected.toString(), p.rejected.isEmpty())
        assertEquals("Food", p.toAdd[0].category)
        assertEquals(cash.id, p.toAdd[1].toAccount)
        assertTrue(p.newCategories.isEmpty())
    }

    @Test fun unknownCategoryIsReportedOnceAsNew() {
        val csv = "date,account,type,amount,category\n2026-12-01,${bank.name},pay,5,Pets\n2026-12-02,${bank.name},pay,6,pets\n"
        val p = plan(csv)
        assertEquals(listOf("Pets"), p.newCategories)
        assertEquals("Pets", p.toAdd[1].category)
    }

    @Test fun columnsCanComeInAnyOrderAndOptionalOnesMayBeMissing() {
        val p = plan("Amount,Type,Account,Date\n7,pay,${bank.name},2026-12-01\n")
        assertTrue(p.canApply)
        assertEquals(7, p.toAdd[0].amount)
    }

    @Test fun badRowsAreRejectedAndBlockTheWholeImport() {
        val n = bank.name
        val csv = "date,account,type,amount,to_account,category,note\n" +
            "2026-12-01,$n,pay,5,,,ok\n" +
            "not-a-date,$n,pay,5,,,\n" +
            "2026-12-01,Nowhere,pay,5,,,\n" +
            "2026-12-01,$n,gift,5,,,\n" +
            "2026-12-01,$n,pay,abc,,,\n" +
            "2026-12-01,$n,pay,0,,,\n" +
            "2027-01-01,$n,pay,5,,,\n" +
            "2026-12-01,$n,transfer,5,$n,,\n" +
            "2026-12-01,$n,pay,5,${cash.name},,\n" +
            "2026-12-01,$n,pay,5,,,,extra\n"
        val p = plan(csv)
        assertEquals(listOf(3, 4, 5, 6, 7, 8, 9, 10, 11), p.rejected.map { it.row })
        assertEquals(1, p.toAdd.size)
        assertFalse(p.canApply)
    }

    @Test fun fileLevelProblems() {
        assertNotNull(plan("").fileError)
        assertNotNull(plan("date,account,type\n").fileError)
        assertNotNull(plan("date,account,type,amount\n").fileError)
        assertNotNull(plan("date,account,type,amount\n\"unclosed").fileError)
        assertFalse(plan("date,account,type,amount\n").canApply)
    }

    @Test fun everythingValidAndNewCanBeApplied() {
        val p = plan("date,account,type,amount\n2026-12-01,${bank.name},salary,100\n")
        assertTrue(p.canApply)
        assertEquals(0, p.duplicates)
    }
}
