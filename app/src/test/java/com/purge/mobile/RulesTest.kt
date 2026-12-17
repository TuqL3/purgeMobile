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
    }

    @Test
    fun neverTouchesProtectedPaths() {
        assertFalse(Rules.canEnter("Android/data"))
        assertFalse(Rules.canEnter("Android/obb"))
        assertFalse(Rules.canEnter("Android/data/com.whatsapp"))
        assertTrue(Rules.canEnter("Android/media/com.whatsapp/WhatsApp/Media"))
        assertFalse(Rules.canEnter("Android/media/com.whatsapp/WhatsApp/Media/.Statuses"))
        assertFalse(Rules.canEnter("WhatsApp/.Shared"))
        assertTrue(Rules.canEnter("DCIM/.thumbnails"))

        val root = Files.createTempDirectory("root").toFile()
        val appData = File(root, "Android/data/x/f").apply { parentFile!!.mkdirs(); writeText("a") }
        val hidden = File(root, ".secret/a.tmp").apply { parentFile!!.mkdirs(); writeText("a") }
        File(root, "Download").mkdirs()
        assertFalse(Rules.isDeletable(root, appData))
        val shared = File(root, "Android/media/com.x/v.mp4").apply { parentFile!!.mkdirs(); writeText("a") }
        assertTrue(Rules.isDeletable(root, shared))
        assertFalse(Rules.isDeletable(root, File(root, "Android/media")))
        assertFalse(Rules.isDeletable(root, hidden))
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
        val keptItem = Item(original.path, original.length(), 0, Verdict(Category.LARGE, Safety.CHECK, ""))
        scanner.delete(listOf(dup, keptItem))
        assertFalse(original.exists())
        assertTrue(copy.exists())
        root.deleteRecursively()
    }
}
