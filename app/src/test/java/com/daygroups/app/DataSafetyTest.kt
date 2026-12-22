package com.daygroups.app

import com.daygroups.app.data.AccountEntity
import com.daygroups.app.data.EntryEntity
import com.daygroups.app.data.TX_PAY
import com.daygroups.app.domain.Backups
import com.daygroups.app.domain.Csv
import com.daygroups.app.domain.Restore
import java.time.LocalDate
import java.time.LocalDateTime
import org.junit.Assert.*
import org.junit.Test

class DataSafetyTest {
    private val today = LocalDate.parse("2026-12-22")
    private fun name(d: Int) = "ledger-auto-2026-12-$d.json"

    @Test fun aWriteNeverTakesAnExistingName() {
        assertEquals("ledger-auto-2026-12-22.json", Backups.freeName(today, emptyList()))
        val taken = listOf("ledger-auto-2026-12-22.json", "ledger-auto-2026-12-22-2.json")
        assertEquals("ledger-auto-2026-12-22-3.json", Backups.freeName(today, taken))
        assertTrue(Backups.isOurs("ledger-auto-2026-12-22-3.json"))
    }

    @Test fun rotationNeverTouchesAnotherInstallsFiles() {
        val theirs = (10..19).map { name(it) to 9_000L }
        val current = name(22)
        assertEquals(emptyList<String>(), Backups.toDelete(theirs + (current to 10L), current, today, setOf(current)))
    }

    @Test fun rotationSparesAMuchRicherOldFileAndTheNewOne() {
        val old = (10..19).map { name(it) to if (it == 10) 9_000L else 100L }
        val current = name(22)
        val own = (old.map { it.first } + current).toSet()
        val gone = Backups.toDelete(old + (current to 100L), current, today, own)
        assertFalse(name(10) in gone)
        assertFalse(current in gone)
        assertTrue(name(11) in gone)
        // Once the new copy is comparable, the old one rotates out like any other.
        assertTrue(name(10) in Backups.toDelete(old + (current to 8_000L), current, today, own))
    }

    @Test fun futureDatedFilesDoNotPushOutTheNewOne() {
        val later = (23..30).map { name(it) to 100L }
        val current = name(22)
        assertEquals(emptyList<String>(), Backups.toDelete(later + (current to 100L), current, today, (later.map { it.first } + current).toSet()))
    }

    @Test fun sameDayRewriteRemovesOnlyTheEarlierCopy() {
        val a = name(22)
        val b = "ledger-auto-2026-12-22-2.json"
        assertEquals(listOf(a), Backups.toDelete(listOf(a to 100L, b to 101L), b, today, setOf(a, b)))
    }

    @Test fun aSuccessInTheFutureDoesNotStopBackups() {
        assertTrue(Backups.due(LocalDateTime.parse("2027-06-01T21:00"), LocalDateTime.parse("2026-12-22T08:00")))
    }

    @Test fun formulaGuardCoversLeadingBlanksAndRoundTrips() {
        for (s in listOf("=1", " =1", "\t=1", "\r=1", "\thello", "'=1", "  @x", "'' -a")) {
            assertEquals("'$s", Csv.guard(s))
            assertEquals(s, Csv.unguard(Csv.guard(s)))
        }
        for (s in listOf("hello", " hello", "'quoted", "-12", "")) {
            assertEquals(s, Csv.guard(s))
            assertEquals(s, Csv.unguard(s))
        }
    }

    @Test fun nonUtf8IsRefused() {
        assertEquals("é,ع", Csv.decode("é,ع".toByteArray()))
        assertThrows(Csv.CsvException::class.java) { Csv.decode(byteArrayOf('a'.code.toByte(), 0xE9.toByte(), ','.code.toByte())) }
    }

    @Test fun accountsThatShareANameRoundTripThroughCsv() {
        val accounts = listOf(AccountEntity(0, "Cash"), AccountEntity(1, "cash"), AccountEntity(2, "Bank"))
        val entries = listOf(EntryEntity(1, 20_000, 0, TX_PAY, 5), EntryEntity(2, 20_000, 1, TX_PAY, 6))
        val csv = Csv.export(entries, accounts)
        val plan = Csv.plan(csv, accounts, emptyList(), emptyList(), today)
        assertNull(plan.fileError)
        assertEquals(emptyList<Csv.Rejected>(), plan.rejected)
        assertEquals(listOf(0, 1), plan.toAdd.map { it.account })
    }

    @Test fun productsMatchOneToOne() {
        val m = Restore.matchProducts(listOf("Soap" to false, "soap" to true), listOf("Soap", "Soap", "Soap"))
        assertEquals(listOf(Restore.Match.Replace(1), Restore.Match.Skip, Restore.Match.Add), m)
    }

    @Test fun accountsMatchByNameOnceEach() {
        val backup = listOf(AccountEntity(1, "Cash"), AccountEntity(2, "Cash"), AccountEntity(3, "Gone"))
        val local = listOf(AccountEntity(2, "cash"), AccountEntity(5, "Cash"))
        assertEquals(mapOf(2 to 2, 1 to 5), Restore.matchAccounts(backup, local))
    }
}
