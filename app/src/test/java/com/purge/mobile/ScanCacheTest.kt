package com.purge.mobile

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class ScanCacheTest {
    @Test
    fun roundTripKeepsAwkwardPaths() {
        val v = Verdict(Category.DUPLICATES, Safety.CHECK, Msg("reason_duplicate", "tab\there\nnew\\line\r\u001f"))
        val items = listOf(
            Item("/s/a\tb\nc\\d\r.bin", 12, 34, v, keep = "/s/k\tk"),
            Item("/s/plain", 0, 1, Verdict(Category.EMPTY_FOLDERS, Safety.SAFE, Msg("reason_empty_folder"))),
        )
        val sizes = mapOf("/s" to 99L, "/s/x\ty" to 5L)
        val (i2, s2) = ScanCache.parse(ScanCache.serialize(items, sizes))
        assertEquals(items, i2)
        assertEquals(sizes, s2)
        assertNull(i2[1].keep)
        assertTrue(ScanCache.parse("garbage\nI\tx").first.isEmpty()) // wrong header: ignored
    }

    @Test
    fun oldCacheWithVietnameseReasonStillReads() {
        // Written before reasons became keys: the text has no key, so it comes back as a Msg that shows as it is.
        val old = "purge-scan-cache-1\nI\t/s/a\t5\t6\tJUNK\tSAFE\tThư mục rỗng\t\n"
        assertEquals(Msg("Thư mục rỗng"), ScanCache.parse(old).first.single().verdict.reason)
        assertEquals(Msg("x", 1, 2L, "s"), Msg.decode(Msg("x", 1, 2L, "s").encode()))
    }

    @Test
    fun stillValidDropsGoneAndChanged() {
        val root = Files.createTempDirectory("cache").toFile()
        val same = File(root, "same").apply { writeText("abc") }
        val grew = File(root, "grew").apply { writeText("abc") }
        val dir = File(root, "dir").apply { mkdir() }
        val v = Verdict(Category.LARGE, Safety.CHECK, Msg("reason_large", 50L))
        val items = listOf(
            Item(same.path, 3, 0, v), Item(grew.path, 2, 0, v), Item(File(root, "gone").path, 3, 0, v), Item(dir.path, 0, 0, v),
        )
        assertEquals(listOf(same.path, dir.path), ScanCache.stillValid(items).map { it.path })
        val f = File(root, "c.tsv")
        ScanCache.save(f, items, mapOf("x" to 1L))
        assertEquals(items to mapOf("x" to 1L), ScanCache.load(f))
        assertFalse(File(root, "c.tsv.tmp").exists())
        root.deleteRecursively()
    }

    @Test
    fun parallelScanEqualsSequential() {
        val a = Files.createTempDirectory("pa").toFile()
        val b = Files.createTempDirectory("pb").toFile()
        val old = System.currentTimeMillis() - 100 * Rules.DAY
        var n = 0
        fun file(root: File, rel: String, size: Int, same: Int? = null) =
            File(root, rel).apply { parentFile!!.mkdirs(); writeBytes(ByteArray(size) { (same ?: n++ % 7).toByte() }); setLastModified(old + n * 1000L) }
        for (root in listOf(a, b)) {
            for (d in 0 until 8) for (i in 0 until 5) file(root, "Dir$d/sub/f$i.txt", 10 + i)
            file(root, "Download/x.apk", 5)
            file(root, "Download/old.pdf", 5)
            file(root, "DCIM/.thumbnails/t", 5)
            File(root, "Dir0/empty/deeper").mkdirs()
            File(root, "Dir1/.hidden").mkdirs()
        }
        // Duplicates across top folders and volumes: same size and content.
        for ((r, rel) in listOf(a to "Dir2/dup.bin", a to "Dir5/dup.bin", b to "Dir3/dup.bin")) file(r, rel, Rules.DUP_MIN_BYTES.toInt(), same = 9)
        val seq = Scanner(listOf(a, b), threads = 1)
        val par = Scanner(listOf(a, b), threads = 4)
        val one = seq.scan().sortedBy { it.path }
        val many = par.scan { _, _ -> }.sortedBy { it.path }
        assertEquals(one, many)
        assertEquals(seq.folderSizes, par.folderSizes)
        assertEquals(seq.photos.sortedBy { it.path }, par.photos.sortedBy { it.path })
        // Expected content, not just agreement: the empty tree is listed once, three copies leave two duplicates.
        assertEquals(listOf(File(a, "Dir0/empty").path, File(b, "Dir0/empty").path), many.filter { it.verdict.category == Category.EMPTY_FOLDERS }.map { it.path })
        assertEquals(2, many.count { it.verdict.category == Category.DUPLICATES })
        assertEquals(a.walkTopDown().filter { it.isFile }.sumOf { it.length() }, par.folderSizes[a.path])
        a.deleteRecursively(); b.deleteRecursively()
    }
}
