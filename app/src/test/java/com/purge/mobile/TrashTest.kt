package com.purge.mobile

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class TrashTest {
    private fun root() = Files.createTempDirectory("trash").toFile()
    private fun file(root: File, rel: String, text: String) = File(root, rel).apply { parentFile!!.mkdirs(); writeText(text) }

    @Test
    fun trashRestoreAndSurviveRestart() {
        val root = root()
        val a = file(root, "Pictures/Trip/a.jpg", "aaaa")
        val trip = File(root, "Pictures/Trip")
        var clock = 1_000L
        val trash = Trash(listOf(root)) { clock }

        val e = trash.put(a)!!
        assertFalse(a.exists())
        assertEquals(4L, e.size)
        assertEquals("aaaa", e.file.readText())
        val folder = trash.put(trip)!! // now empty, but a folder still goes in whole
        assertTrue(folder.isDir)

        // A new instance (app restart) reads the index back.
        val again = Trash(listOf(root)) { clock }
        assertEquals(listOf(folder.id, e.id).toSet(), again.list().map { it.id }.toSet())

        // Restore recreates the missing parent folder; a taken name gets " (1)".
        assertEquals(a.path, again.restore(e)!!.path)
        assertEquals("aaaa", a.readText())
        val b = file(root, "Download/b.pdf", "bb")
        val eb = again.put(b)!!
        file(root, "Download/b.pdf", "other")
        assertEquals("b (1).pdf", again.restore(eb)!!.name)
        assertEquals(listOf(folder.id), again.list().map { it.id })

        // Older than 7 days: purged for good, newer ones stay.
        clock += 8 * Rules.DAY
        val c = again.put(file(root, "Download/c.zip", "ccc"))!!
        assertEquals(1 to 0L, again.purgeOlderThan(Trash.KEEP_DAYS))
        assertEquals(listOf(c.id), again.list().map { it.id })
        assertEquals(1 to 3L, again.empty())
        assertTrue(again.list().isEmpty())
        root.deleteRecursively()
    }

    @Test
    fun trashIsInvisibleToScannerAndFolderMap() {
        val root = root()
        val big = file(root, "Movies/a.mp4", "x")
        val trash = Trash(listOf(root))
        trash.put(big)!!
        val inTrash = File(root, Trash.DIR)
        assertFalse(Rules.canEnter(Trash.DIR))
        assertTrue(Rules.canEnter("Documents/${Trash.DIR}")) // only the top-level one is Purge's
        assertFalse(Rules.canPick(root, inTrash))
        assertFalse(Rules.canPick(root, inTrash.listFiles()!!.first { it.isDirectory }))
        assertFalse(FileOps(listOf(root)).canReceive(inTrash))
        val scanner = Scanner(root)
        scanner.scan()
        assertNull(scanner.folderSizes[inTrash.path])
        assertEquals(0L, scanner.folderSizes[root.path] ?: 0L)
        root.deleteRecursively()
    }

    @Test
    fun scannerTrashesOnlyWhatPassesTheChecks() {
        val root = root()
        val now = 1_000 * Rules.DAY
        val apk = file(root, "Download/app.apk", "apk")
        val changed = file(root, "Download/old.apk", "old")
        val items = Scanner(root, now).scan()
        changed.writeText("changed since the scan")
        val trash = Trash(listOf(root))
        val (n, bytes) = Scanner(root, now).delete(items.filter { it.verdict.category == Category.APKS }, trash)
        assertEquals(1 to 3L, n to bytes)
        assertFalse(apk.exists())
        assertTrue(changed.exists())
        assertEquals(apk.path, trash.list().single().original)

        // Hand-picked folder goes in whole; protected folders never do.
        val docs = File(root, "Documents/Work").apply { mkdirs() }
        file(root, "Documents/Work/w.txt", "ww")
        assertEquals(1 to 2L, Scanner(root).deletePicked(listOf(docs.path, File(root, "Download").path), trash))
        assertTrue(File(root, "Download").exists())
        assertNotNull(trash.list().firstOrNull { it.original == docs.path && it.isDir })
        root.deleteRecursively()
    }

    @Test
    fun historyNewestFirstAndFreedTotal() {
        val f = File(Files.createTempDirectory("hist").toFile(), "history.tsv")
        val h = History(f)
        h.add(History.TRASHED, 2, 500, freed = false, time = 1)
        h.add(History.DELETED, 0, 0, freed = true, time = 2) // nothing removed: not recorded
        h.add(History.PURGED, 2, 500, freed = true, time = 3)
        val list = History(f).list()
        assertEquals(listOf(3L, 1L), list.map { it.time })
        assertEquals(500L, list.filter { it.freed }.sumOf { it.bytes })
        f.parentFile!!.deleteRecursively()
    }

    @Test
    fun reviewFixes() {
        val root = Files.createTempDirectory("rv").toFile()
        val trash = Trash(listOf(root))
        // A name with \r is refused, never moved into the trash where the index could not find it.
        val cr = File(root, "a\rb.txt").apply { writeText("x") }
        assertNull(trash.put(cr))
        assertTrue(cr.exists())
        // Purging the same entry twice counts once.
        val e = trash.put(File(root, "p.txt").apply { writeText("12345") })!!
        assertEquals(1 to 5L, trash.purge(listOf(e)))
        assertEquals(0 to 0L, trash.purge(listOf(e)))
        // Nobody can make their own .PurgeTrash, by rename or new folder.
        val ops = FileOps(listOf(root))
        val stuff = File(root, "Stuff").apply { mkdirs() }
        assertTrue(ops.rename(stuff, Trash.DIR).isFailure)
        assertTrue(stuff.exists())
        File(root, Trash.DIR).deleteRecursively()
        assertTrue(ops.newFolder(root, Trash.DIR).isFailure)
        // A folder holding an excluded folder cannot be picked (delete, move, rename).
        Rules.excluded = setOf("Stuff/Private")
        try {
            File(stuff, "Private/secret.jpg").apply { parentFile!!.mkdirs(); writeText("x") }
            assertFalse(Rules.canPick(root, stuff))
            assertEquals(0 to 0L, Scanner(root).deletePicked(listOf(stuff.path)))
            assertTrue(File(stuff, "Private/secret.jpg").exists())
        } finally {
            Rules.excluded = emptySet()
        }
        root.deleteRecursively()
    }
}
