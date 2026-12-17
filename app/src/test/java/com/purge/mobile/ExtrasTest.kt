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
        assertEquals("WhatsApp · nhận 45 ngày trước", v.reason)
        assertEquals("WhatsApp · gửi 45 ngày trước", chat("WhatsApp/Media/WhatsApp Images/Sent/a.jpg", 45)!!.reason)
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
        assertTrue(items.single().verdict.reason.contains("b.jpg"))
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
        assertEquals("Không dùng 45 ngày", unusedLabel(45))
        assertEquals("Không dùng hơn 90 ngày", unusedLabel(NO_RECORD_DAYS))
    }
}
