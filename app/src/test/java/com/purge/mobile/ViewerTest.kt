package com.purge.mobile

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class ViewerTest {
    @Test
    fun previewKind() {
        assertEquals(PreviewKind.IMAGE, previewKindOf("/s/DCIM/Camera/IMG_1.JPG"))
        assertEquals(PreviewKind.IMAGE, previewKindOf("/s/DCIM/.thumbnails/123456")) // cache file without extension
        assertEquals(PreviewKind.NONE, previewKindOf("/s/DCIM/.thumbnails/.thumbdata4--1967290299"))
        assertEquals(PreviewKind.IMAGE, previewKindOf("/s/DCIM/Camera/.trashed-1700000000-IMG.jpg"))
        assertEquals(PreviewKind.VIDEO, previewKindOf("/s/Movies/a.mp4"))
        assertEquals(PreviewKind.AUDIO, previewKindOf("/s/Music/a.opus"))
        assertEquals(PreviewKind.PDF, previewKindOf("/s/Download/a.pdf"))
        assertEquals(PreviewKind.TEXT, previewKindOf("/s/Documents/logs/sync.log"))
        assertEquals(PreviewKind.NONE, previewKindOf("/s/Download/a.zip"))
        assertEquals(PreviewKind.NONE, previewKindOf("/s/Music/Old", isDirectory = true))
    }

    @Test
    fun readHeadCutsLongFiles() {
        val dir = Files.createTempDirectory("txt").toFile()
        val short = File(dir, "a.txt").apply { writeText("hello") }
        val long = File(dir, "b.txt").apply { writeText("x".repeat(50)) }
        val exact = File(dir, "c.txt").apply { writeText("y".repeat(10)) }
        assertEquals("hello" to false, readHead(short, 10))
        val (body, cut) = readHead(long, 10)
        assertEquals(10, body.length)
        assertTrue(cut)
        assertFalse(readHead(exact, 10).second) // exactly at the limit is not "cut"
        dir.deleteRecursively()
    }
}
