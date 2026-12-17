package com.purge.mobile

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class RulesTest {
    private val day = Rules.DAY
    private val now = 1_000 * day

    @Test
    fun classify() {
        assertEquals(Category.JUNK, Rules.classify("DCIM/.thumbnails/a.jpg", 10, now, now)?.category)
        assertNull(Rules.classify("Download/x.crdownload", 10, now, now)) // may still be downloading
        assertEquals(Safety.SAFE, Rules.classify("Download/x.crdownload", 10, now - 2 * day, now)?.safety)
        assertEquals(Category.APKS, Rules.classify("Download/app.apk", 10, now, now)?.category)
        assertEquals(Category.OLD_DOWNLOADS, Rules.classify("Download/a.pdf", 10, now - 100 * day, now)?.category)
        assertEquals(Category.LARGE, Rules.classify("Movies/a.mp4", Rules.LARGE_BYTES, now, now)?.category)
        assertNull(Rules.classify("Documents/a.pdf", 10, now, now))
        assertNull(Rules.classify("Pictures/.thumbnails/.nomedia", 0, 0, now)) // keeps thumbnails out of the gallery
        assertNull(Rules.classify("Pictures/.thumbnails/.database_uuid", 0, 0, now)) // MediaProvider marker
        assertNull(Rules.classify("DCIM/Camera/.nomedia", 0, 0, now))
        assertEquals(Category.JUNK, Rules.classify("DCIM/.thumbnails/.thumbdata4--1967290299", 10, now, now)?.category)
        assertNull(Rules.emptyFolder("DCIM/.thumbnails"))
        assertNull(Rules.emptyFolder("Android/media"))
        // Deeper scan: nested thumbnail caches, abandoned .pending- saves, gallery trash.
        assertEquals(Category.JUNK, Rules.classify("Android/media/com.whatsapp/WhatsApp/Media/.thumbnails/x", 10, now, now)?.category)
        assertNull(Rules.classify("DCIM/Camera/.pending-1700000000-IMG.jpg", 10, now, now)) // may still be saving
        assertEquals(Category.JUNK, Rules.classify("DCIM/Camera/.pending-1700000000-IMG.jpg", 10, now - 2 * day, now)?.category)
        assertEquals(Category.TRASH, Rules.classify("DCIM/Camera/.trashed-1700000000-IMG.jpg", 10, now, now)?.category)
        assertNull(Rules.classify("DCIM/Camera/.hidden.jpg", Rules.LARGE_BYTES, now, now))
        // Hidden app folders: only big files, never as safe; no empty-folder listing.
        val big = Rules.classify("Android/media/com.whatsapp/WhatsApp/Media/.Statuses/s.mp4", Rules.LARGE_BYTES, now, now)
        assertEquals(Category.LARGE to Safety.CHECK, big?.category to big?.safety)
        assertNull(Rules.classify("Telegram/.cache/old.tmp", 10, 0, now))
        assertNull(Rules.emptyFolder("Telegram/.cache/x"))
    }

    @Test
    fun neverTouchesProtectedPaths() {
        assertFalse(Rules.canEnter("Android/data"))
        assertFalse(Rules.canEnter("Android/obb"))
        assertFalse(Rules.canEnter("Android/data/com.whatsapp"))
        assertTrue(Rules.canEnter("Android/media/com.whatsapp/WhatsApp/Media"))
        assertTrue(Rules.canEnter("Android/media/com.whatsapp/WhatsApp/Media/.Statuses")) // full scan: hidden folders too
        assertTrue(Rules.canEnter("WhatsApp/.Shared"))
        assertTrue(Rules.canEnter("DCIM/.thumbnails"))

        val root = Files.createTempDirectory("root").toFile()
        val appData = File(root, "Android/data/x/f").apply { parentFile!!.mkdirs(); writeText("a") }
        val hidden = File(root, ".secret/a.tmp").apply { parentFile!!.mkdirs(); writeText("a") }
        File(root, "Download").mkdirs()
        assertFalse(Rules.isDeletable(root, appData))
        val shared = File(root, "Android/media/com.x/v.mp4").apply { parentFile!!.mkdirs(); writeText("a") }
        assertTrue(Rules.isDeletable(root, shared))
        assertFalse(Rules.isDeletable(root, File(root, "Android/media")))
        assertNull(Rules.classify(".secret/a.tmp", 10, 0, now)) // small files in hidden app folders are never listed
        assertFalse(Rules.isDeletable(root, File(root, "Download")))
        assertFalse(Rules.isDeletable(root, File(root, "Download/../..")))
        assertFalse(Rules.isDeletable(root, root))
        val nomedia = File(root, "DCIM/.thumbnails/.nomedia").apply { parentFile!!.mkdirs(); writeText("") }
        assertFalse(Rules.isDeletable(root, nomedia))
        root.deleteRecursively()
    }

    @Test
    fun scanDuplicatesAndDeleteGuard() {
        val root = Files.createTempDirectory("root").toFile()
        val bytes = ByteArray(Rules.DUP_MIN_BYTES.toInt()) { 1 }
        val original = File(root, "Download/a.bin").apply { parentFile!!.mkdirs(); writeBytes(bytes) }
        val copy = File(root, "Documents/b.bin").apply { parentFile!!.mkdirs(); writeBytes(bytes) }
        original.setLastModified(System.currentTimeMillis() - day)
        File(root, "Music/empty").mkdirs()
        File(root, "Movies").mkdirs() // standard folder: never listed even when empty
        File(root, "Android/data/x/old.tmp").apply { parentFile!!.mkdirs(); writeText("a"); setLastModified(0) }
        // Same size and same first 64 KB but different tail: not a duplicate.
        val head = ByteArray(200 * 1024) { 7 }
        File(root, "Music/a.mp3").writeBytes(head)
        File(root, "Music/b.mp3").writeBytes(head.copyOf().also { it[it.size - 1] = 8 })

        val scanner = Scanner(root)
        val found = scanner.scan()
        val dup = found.single { it.verdict.category == Category.DUPLICATES }
        assertEquals(copy.path, dup.path)
        assertEquals(listOf(File(root, "Music/empty").path), found.filter { it.verdict.category == Category.EMPTY_FOLDERS }.map { it.path })
        assertTrue(found.none { "Android" in it.path })

        // The kept copy is in the same batch, so the duplicate must survive.
        val keptItem = Item(original.path, original.length(), 0, Verdict(Category.LARGE, Safety.CHECK, Msg("x")))
        scanner.delete(listOf(dup, keptItem))
        assertFalse(original.exists())
        assertTrue(copy.exists())
        root.deleteRecursively()
    }

    @Test
    fun fullScanAcrossVolumes() {
        val internal = Files.createTempDirectory("internal").toFile()
        val sd = Files.createTempDirectory("sd").toFile()
        val bytes = ByteArray(200 * 1024) { 3 }
        // The older copy sits in a hidden app folder; the visible copy must be the one kept.
        val hiddenCopy = File(internal, "App/.cache/p.jpg").apply { parentFile!!.mkdirs(); writeBytes(bytes); setLastModified(System.currentTimeMillis() - 10 * day) }
        val visible = File(internal, "DCIM/Camera/p.jpg").apply { parentFile!!.mkdirs(); writeBytes(bytes) }
        visible.setLastModified(System.currentTimeMillis() - 5 * day)
        val sdCopy = File(sd, "Pictures/p.jpg").apply { parentFile!!.mkdirs(); writeBytes(bytes) } // newest
        File(internal, "App/.cache/note.txt").writeText("hidden, still counted")

        val scanner = Scanner(listOf(internal, sd))
        val dups = scanner.scan().filter { it.verdict.category == Category.DUPLICATES }
        assertEquals(setOf(hiddenCopy.path, sdCopy.path), dups.map { it.path }.toSet())
        assertTrue(dups.all { it.keep == visible.path })
        // Folder sizes roll up to each volume root, hidden files included.
        assertEquals(2L * bytes.size + "hidden, still counted".length, scanner.folderSizes[internal.path])
        assertEquals(bytes.size.toLong(), scanner.folderSizes[sd.path])
        // Deleting works on the second volume too.
        assertEquals(2, scanner.delete(dups).first)
        assertFalse(sdCopy.exists())
        assertTrue(visible.exists())
        internal.deleteRecursively()
        sd.deleteRecursively()
    }

    @Test
    fun deletePickedByHand() {
        val root = Files.createTempDirectory("picked").toFile()
        val outside = Files.createTempDirectory("outside").toFile()
        fun file(rel: String, text: String = "x") = File(root, rel).apply { parentFile!!.mkdirs(); writeText(text) }
        val album = file("Pictures/Trip/a.jpg", "12345").parentFile!!
        file("Pictures/Trip/.hidden/b.jpg", "67")
        val dcim = file("DCIM/Camera/c.jpg").parentFile!!.parentFile!!
        val appData = file("Android/data/com.app/d.bin")
        val keep = File(outside, "keep.txt").apply { writeText("keep") }
        val link = File(root, "Download/link").apply { parentFile!!.mkdirs() }
        Files.createSymbolicLink(link.toPath(), outside.toPath())

        assertFalse(Rules.canPick(root, root))          // the volume itself
        assertFalse(Rules.canPick(root, dcim))          // protected top-level folder
        assertTrue(Rules.canPick(root, File(dcim, "Camera")))
        assertFalse(Rules.canPick(root, appData))       // other apps' private data
        assertFalse(Rules.canPick(root, File(root, "Download"))) // protected

        val (n, bytes) = Scanner(root).deletePicked(listOf(album.path, dcim.path, appData.path, link.path))
        assertEquals(1, n) // only the album: DCIM and Android/data refused; the link resolves outside root
        assertEquals(7L, bytes) // a.jpg + hidden b.jpg
        assertFalse(album.exists())
        assertTrue(dcim.exists() && appData.exists())
        assertTrue(keep.exists()) // symlink target untouched
        root.deleteRecursively()
        outside.deleteRecursively()
    }

    @Test
    fun emptyFolderTreesGoInOnePass() {
        val root = Files.createTempDirectory("empty").toFile()
        fun dir(rel: String) = File(root, rel).apply { mkdirs() }
        dir("Old/Empty/Deeper")                  // whole tree empty -> only "Old" listed
        dir("Old/Empty/Other")
        dir("Work/Draft/Notes")                  // Work has a file -> only "Draft" listed
        File(root, "Work/todo.txt").writeText("x")
        dir("Keep/.cache")                       // hidden app folder keeps its parent
        dir("DCIM/Camera/2024")                  // DCIM protected -> "Camera" listed instead
        dir("Music")                             // standard empty folder: never listed

        val scanner = Scanner(root)
        val empties = scanner.scan().filter { it.verdict.category == Category.EMPTY_FOLDERS }
        val rels = empties.map { it.path.removePrefix(root.path + "/") }.toSet()
        assertEquals(setOf("Old", "Work/Draft", "DCIM/Camera"), rels)

        // A file appears after the scan: that tree is kept, the others go in full.
        File(root, "Old/Empty/Deeper/new.jpg").writeText("x")
        assertEquals(2, scanner.delete(empties).first)
        assertTrue(File(root, "Old/Empty/Deeper/new.jpg").exists())
        assertFalse(File(root, "Work/Draft").exists())
        assertTrue(File(root, "Work/todo.txt").exists())
        assertFalse(File(root, "DCIM/Camera").exists())
        assertTrue(File(root, "DCIM").exists() && File(root, "Keep/.cache").exists())
        root.deleteRecursively()
    }

    @Test
    fun excludedFoldersAreUntouchable() {
        val root = Files.createTempDirectory("root").toFile()
        val bytes = ByteArray(Rules.DUP_MIN_BYTES.toInt()) { 1 }
        File(root, "Skip/sub/a.tmp").apply { parentFile!!.mkdirs(); writeBytes(bytes); setLastModified(0) }
        File(root, "Skip2/b.tmp").apply { parentFile!!.mkdirs(); writeBytes(bytes); setLastModified(0) }
        val other = File(root, "Other/c.tmp").apply { parentFile!!.mkdirs(); writeBytes(bytes); setLastModified(0) }
        Rules.excluded = setOf("Skip")
        try {
            assertFalse(Rules.canEnter("Skip"))
            assertFalse(Rules.canEnter("Skip/sub"))
            assertTrue(Rules.canEnter("Skip2")) // a sibling with the same prefix is not excluded
            assertEquals(setOf(File(root, "Skip2/b.tmp").path, other.path), Scanner(root).scan().map { it.path }.toSet())
            assertFalse(Rules.canPick(root, File(root, "Skip/sub")))
            assertFalse(Rules.isDeletable(root, File(root, "Skip/sub/a.tmp")))
            assertFalse(FileOps(listOf(root)).canReceive(File(root, "Skip/sub")))
            assertTrue(Rules.canPick(root, other))
            assertTrue(Rules.isDeletable(root, other))
        } finally {
            Rules.excluded = emptySet()
            root.deleteRecursively()
        }
    }
}
