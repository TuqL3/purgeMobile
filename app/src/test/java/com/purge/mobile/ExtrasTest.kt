package com.purge.mobile

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExtrasTest {
    private val day = Rules.DAY
    private val now = 1_000 * day

    private fun chat(rel: String, ageDays: Long) = Rules.classify(rel, 10, now - ageDays * day, now)

    @Test
    fun messagingMedia() {
        val v = chat("Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Images/a.jpg", 45)!!
        assertEquals(Category.MESSAGING to Safety.CHECK, v.category to v.safety)
        assertEquals(Msg("reason_chat_received", "WhatsApp", 45L), v.reason)
        assertEquals(Msg("reason_chat_sent", "WhatsApp", 45L), chat("WhatsApp/Media/WhatsApp Images/Sent/a.jpg", 45)!!.reason)
        for (rel in listOf("Telegram/Telegram Video/a.mp4", "Android/media/org.telegram.messenger/Telegram/a.jpg", "Pictures/Zalo/a.jpg", "DCIM/Zalo/a.jpg", "Zalo/a.jpg"))
            assertEquals(rel, Category.MESSAGING, chat(rel, 31)?.category)
        assertNull(chat("Telegram/Telegram Images/a.jpg", 29)) // too recent
        assertNull(chat("Android/media/com.whatsapp/WhatsApp/Media/.Statuses/a.jpg", 100)) // hidden folder wins
        // Beats the large-file rule, but junk still wins over it.
        assertEquals(Category.MESSAGING, Rules.classify("WhatsApp/Media/a.mp4", Rules.LARGE_BYTES, now - 40 * day, now)?.category)
        assertEquals(Category.JUNK, chat("WhatsApp/Media/a.tmp", 40)?.category)
    }

    @Test
    fun similarPhotos() {
        fun photo(name: String, size: Long, t: Long, dir: String = "DCIM/Camera") = Photo("/s/$dir/$name", size, t)
        val a = photo("a.jpg", 100, 0); val b = photo("b.jpg", 300, 60_000); val c = photo("c.jpg", 200, 100_000)
        val far = photo("far.jpg", 500, 10 * 60_000) // alone: beyond the window
        val other = photo("o.jpg", 100, 0, "DCIM/Other") // alone in its folder
        assertEquals(setOf(a, b, c), SimilarPhotos.clusters(listOf(a, b, c, far, other)).single().toSet())
        val hashes = mapOf(a to 0L, b to 0b111L, c to -1L) // a~b (3 bits), c far from both
        val items = SimilarPhotos.group(listOf(a, b, c)) { hashes[it] }
        assertEquals(listOf(a.path), items.map { it.path })
        assertEquals(b.path, items.single().keep) // largest stays
        assertEquals(Msg("reason_similar", "b.jpg"), items.single().verdict.reason)
        assertEquals(3, SimilarPhotos.distance(0, 0b10101))
        val flat = IntArray(72) { 5 }
        assertEquals(0L, SimilarPhotos.dHash(flat))
        assertEquals(-1L, SimilarPhotos.dHash(IntArray(72) { 100 - it % 9 })) // brightness falls to the right: all bits set
    }

    @Test
    fun unusedApps() {
        assertNull(daysUnused(now - 29 * day, now))
        assertEquals(45, daysUnused(now - 45 * day, now))
        assertEquals(NO_RECORD_DAYS, daysUnused(0, now))
        assertEquals(Msg("unused_days", 45), unusedLabel(45))
        assertEquals(Msg("unused_over", 90), unusedLabel(NO_RECORD_DAYS))
    }

    @Test
    fun oldScreenshots() {
        val v = chat("DCIM/Screenshots/a.png", 45)!!
        assertEquals(Category.SCREENSHOTS to Safety.CHECK, v.category to v.safety)
        assertEquals(Msg("reason_screenshot", 45L), v.reason)
        for (rel in listOf("Pictures/Screenshots/a.png", "Pictures/Screenshots/Sub/a.png", "Movies/Screenshots/a.mp4"))
            assertEquals(rel, Category.SCREENSHOTS, chat(rel, 31)?.category)
        assertNull(chat("DCIM/Screenshots/a.png", 29)) // too recent
        assertNull(chat("DCIM/MyScreenshots/a.png", 100)) // exact folder name only
        assertEquals(Category.JUNK, chat("DCIM/Screenshots/a.tmp", 40)?.category) // junk wins
        assertEquals(Category.SCREENSHOTS, Rules.classify("DCIM/Screenshots/a.mp4", Rules.LARGE_BYTES, now - 40 * day, now)?.category) // beats large
        assertEquals(Category.SCREENSHOTS, chat("Download/Screenshots/a.png", 100)?.category) // before old-downloads
    }

    private fun blurry(g: IntArray, w: Int, h: Int) = Blur.stats(g, w, h).let { Blur.isBlurry(it.first, it.second) }

    @Test
    fun blurryPhotos() {
        val n = 64
        val sharp = IntArray(n * n) { if ((it % n / 16 + it / n / 16) % 2 == 0) 0 else 255 } // 16px checkerboard
        assertTrue(!blurry(sharp, n, n))
        // Box blur (radius 6) applied twice: edges smeared over ~24px, the pattern still has contrast.
        var soft = sharp
        repeat(2) {
            val src = soft
            soft = IntArray(n * n) { i ->
                var sum = 0
                for (dy in -6..6) for (dx in -6..6) sum += src[(i / n + dy).coerceIn(0, n - 1) * n + (i % n + dx).coerceIn(0, n - 1)]
                sum / 169
            }
        }
        val (lap, std) = Blur.stats(soft, n, n)
        assertTrue("std $std should stay high so only the Laplacian trips", std > Blur.MIN_STDDEV)
        assertTrue("lap $lap", lap < Blur.MIN_LAPLACIAN_VAR)
        assertTrue(blurry(soft, n, n))
        assertTrue(blurry(IntArray(n * n), n, n)) // uniform black
        assertTrue(blurry(IntArray(n * n) { 3 + it % 2 }, n, n)) // near-uniform
    }
}
