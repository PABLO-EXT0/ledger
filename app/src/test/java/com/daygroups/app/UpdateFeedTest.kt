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
    @Test fun hostMustMatch() {
        assertTrue(UpdateFeed.sameHost("https://github.com/a/latest.json", "https://github.com/b/x.apk"))
        assertFalse(UpdateFeed.sameHost("https://github.com/a/latest.json", "https://evil.example/x.apk"))
    }
}
