package com.purge.mobile

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class UpdaterTest {
    @Test
    fun isNewer() {
        assertTrue(Updater.isNewer("v0.2", "0.1"))
        assertTrue(Updater.isNewer("v0.10", "0.9"))
        assertTrue(Updater.isNewer("1.0", "0.9.9"))
        assertFalse(Updater.isNewer("v0.1", "0.1"))
        assertFalse(Updater.isNewer("v0.1.0", "0.1"))
        assertFalse(Updater.isNewer("0.1", "0.2"))
    }

    @Test
    fun downloadCopiesAllBytesAndReportsProgress() {
        val dir = Files.createTempDirectory("upd").toFile()
        val src = File(dir, "src.apk").apply { writeBytes(ByteArray(300 * 1024) { (it % 251).toByte() }) }
        val dest = File(dir, "purge.apk").apply { writeText("stale") }
        var last = 0f
        Updater.download(src.toURI().toString(), dest) { last = it }
        assertArrayEquals(src.readBytes(), dest.readBytes())
        assertEquals(1f, last)
        assertFalse(File(dest.path + ".part").exists())
        dir.deleteRecursively()
    }
}
