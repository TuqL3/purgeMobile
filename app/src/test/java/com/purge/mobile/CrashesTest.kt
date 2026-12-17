package com.purge.mobile

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CrashesTest {
    @Test fun dropsOldestWholeEntriesOverCap() {
        var log = ""
        for (i in 1..10) log = Crashes.trim(log, "e$i" + "x".repeat(100), cap = 400)
        assertTrue(log.length <= 400)
        assertTrue(log.contains("e10"))
        assertTrue(!log.contains("e1x"))
        assertEquals(log.split("\n=====\n").filter { it.isNotBlank() }.size, log.split("\n=====\n").filter { it.isNotBlank() }.distinct().size)
    }

    @Test fun keepsLoneOversizeEntryTail() {
        assertEquals(50, Crashes.trim("", "a".repeat(500), cap = 50).length)
    }
}
