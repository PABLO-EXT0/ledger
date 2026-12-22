package com.daygroups.app

import com.daygroups.app.util.UpdateFeed
import org.junit.Assert.*
import org.junit.Test

class UpdateFeedTest {
    private val h = "A".repeat(64)
    private fun json(code: Long, apk: String = "https://github.com/x/y/a.apk") =
        """{"versionName":"1.0","versionCode":$code,"apk":"$apk","sha256":"$h"}"""

    @Test fun parsesAndLowercasesHash() {
        val f = UpdateFeed.parse(json(102))
        assertEquals(102L, f.versionCode); assertEquals("a".repeat(64), f.sha256)
    }
    @Test fun newerOnlyWhenHigher() {
        val f = UpdateFeed.parse(json(102))
        assertTrue(UpdateFeed.isNewer(f, 101)); assertFalse(UpdateFeed.isNewer(f, 102)); assertFalse(UpdateFeed.isNewer(f, 103))
    }
    @Test fun rejectsBadFeed() {
        assertThrows(Exception::class.java) { UpdateFeed.parse("{}") }
        assertThrows(Exception::class.java) { UpdateFeed.parse(json(5).replace(h, "zz")) }
    }
    @Test fun apkMustComeFromTheSameReleasesOverHttps() {
        val feed = "https://github.com/PABLO-EXT0/ledger/releases/latest/download/latest.json"
        fun ok(apk: String) = UpdateFeed.trusted(feed, apk)
        // The exact form release.yml writes.
        assertTrue(ok("https://github.com/PABLO-EXT0/ledger/releases/latest/download/Ledger-android.apk"))
        assertTrue(ok("https://github.com/pablo-ext0/Ledger/releases/latest/download/Ledger-android.apk"))
        assertFalse(ok("http://github.com/PABLO-EXT0/ledger/releases/latest/download/Ledger-android.apk"))
        assertFalse(ok("https://evil.example/PABLO-EXT0/ledger/releases/x.apk"))
        assertFalse(ok("https://github.com/someone/ledger/releases/latest/download/x.apk"))
        assertFalse(ok("https://github.com/PABLO-EXT0/ledger/releases/../../../other/x.apk"))
    }
}
