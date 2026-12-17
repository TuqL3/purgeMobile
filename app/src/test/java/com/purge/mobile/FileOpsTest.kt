package com.purge.mobile

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class FileOpsTest {
    private fun tree(): Pair<File, FileOps> {
        val root = Files.createTempDirectory("ops").toFile()
        fun file(rel: String, text: String) = File(root, rel).apply { parentFile!!.mkdirs(); writeText(text) }
        file("Pictures/Trip/a.jpg", "aaaa")
        file("Pictures/Trip/.edits/b.jpg", "bb")
        file("Pictures/c.jpg", "c")
        file("DCIM/Camera/d.jpg", "d")
        file("Android/data/com.app/e.bin", "e")
        File(root, "Documents").mkdirs()
        return root to FileOps(listOf(root))
    }

    @Test
    fun copyAndMove() {
        val (root, ops) = tree()
        val docs = File(root, "Documents")
        val trip = File(root, "Pictures/Trip")

        // Copy a folder with a hidden subfolder: everything arrives, source stays.
        val copy = ops.transfer(listOf(trip), docs, move = false)
        assertEquals(FileOps.Outcome(1, 0, 6), copy)
        assertEquals("bb", File(docs, "Trip/.edits/b.jpg").readText())
        assertTrue(File(trip, "a.jpg").exists())

        // Copy again: the taken name gets " (1)".
        ops.transfer(listOf(trip), docs, move = false)
        assertTrue(File(docs, "Trip (1)/a.jpg").exists())

        // Move a file; it leaves the source.
        val c = File(root, "Pictures/c.jpg")
        assertEquals(1, ops.transfer(listOf(c), docs, move = true).done)
        assertFalse(c.exists())
        assertEquals("c", File(docs, "c.jpg").readText())

        // Refused: into itself, to where it already is, protected sources, locked destinations.
        assertEquals(0, ops.transfer(listOf(trip), File(trip, ".edits"), move = true).done)
        assertEquals(0, ops.transfer(listOf(File(docs, "c.jpg")), docs, move = true).done)
        assertEquals(0, ops.transfer(listOf(File(root, "DCIM")), docs, move = true).done)
        assertEquals(0, ops.transfer(listOf(File(root, "DCIM/Camera/d.jpg")), File(root, "Android/data/com.app"), move = true).done)
        assertTrue(File(root, "DCIM/Camera/d.jpg").exists())
        root.deleteRecursively()
    }

    @Test
    fun moveAcrossVolumesCopiesThenDeletes() {
        val a = Files.createTempDirectory("internal").toFile()
        val b = Files.createTempDirectory("sd").toFile()
        val src = File(a, "Music/Album").apply { mkdirs() }
        File(src, "1.mp3").writeText("12345")
        val ops = FileOps(listOf(a, b))
        var last = 0L to 0L
        val out = ops.transfer(listOf(src), b, move = true) { done, total -> last = done to total }
        assertEquals(1, out.done)
        assertEquals("12345", File(b, "Album/1.mp3").readText())
        assertFalse(src.exists())
        assertEquals(5L to 5L, last)
        a.deleteRecursively()
        b.deleteRecursively()
    }

    @Test
    fun renameAndNewFolder() {
        val (root, ops) = tree()
        val trip = File(root, "Pictures/Trip")
        assertTrue(ops.rename(trip, "  ").isFailure)
        assertTrue(ops.rename(trip, "a/b").isFailure)
        assertTrue(ops.rename(trip, "..").isFailure)
        assertTrue(ops.rename(File(root, "Pictures/c.jpg"), "Trip").isFailure) // taken
        assertTrue(ops.rename(File(root, "DCIM"), "Photos").isFailure)          // protected
        val renamed = ops.rename(trip, "Holiday 2025").getOrNull()
        assertNotNull(renamed)
        assertTrue(File(root, "Pictures/Holiday 2025/a.jpg").exists())

        assertTrue(ops.newFolder(File(root, "Documents"), "Work").isSuccess)
        assertTrue(ops.newFolder(File(root, "Documents"), "Work").isFailure)    // exists
        assertTrue(ops.newFolder(File(root, "Android/data"), "x").isFailure)    // locked
        assertEquals("a (1).jpg", ops.freeName(File(root, "Pictures/Holiday 2025"), "a.jpg").name)
        root.deleteRecursively()
    }
}
