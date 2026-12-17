package com.purge.mobile

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.DataOutputStream
import java.io.File

class VideoPlanTest {
    private val min = 60_000_000L // one minute in µs
    private val mb = 1024L * 1024

    @Test
    fun capsLongSideKeepsAspectAndEvenSides() {
        val p = VideoPlan.of(1920, 1080, 0, 30, min, 200 * mb, 128_000)
        assertEquals(1280 to 720, p.width to p.height)
        assertEquals(2_500_000, p.videoBps)
        // Portrait stored as landscape + rotation: size from the coded frame, rotation kept for the header.
        val r = VideoPlan.of(3840, 2160, -90, 30, min, 600 * mb, 0)
        assertEquals(Triple(1280, 720, 270), Triple(r.width, r.height, r.rotation))
        // Odd sizes round to even; small videos are not upscaled.
        val s = VideoPlan.of(1001, 563, 0, 30, min, 80 * mb, 0)
        assertEquals(1000 to 562, s.width to s.height)
        val tall = VideoPlan.of(1080, 2400, 0, 30, min, 300 * mb, 0)
        assertEquals(576 to 1280, tall.width to tall.height)
        assertEquals(0, VideoPlan.of(1280, 720, 45, 30, min, mb, 0).rotation)
    }

    @Test
    fun bitrateScalesWithPixelsAndFrameRate() {
        assertEquals(2_500_000 * 3 / 2, VideoPlan.of(1920, 1080, 0, 60, min, 200 * mb, 0).videoBps)
        assertEquals(625_000, VideoPlan.of(640, 360, 0, 30, min, 200 * mb, 0).videoBps)
        assertEquals(30, VideoPlan.of(640, 360, 0, 0, min, 200 * mb, 0).fps) // unknown frame rate
    }

    @Test
    fun estimateAndWorthIt() {
        // 2.5 Mbps + 128 kbps for 60 s ≈ 19.7 MB + 2%.
        val p = VideoPlan.of(1920, 1080, 0, 30, min, 200 * mb, 128_000)
        assertEquals((2_628_000L * 60 / 8) * 102 / 100, p.estimatedBytes)
        assertTrue(p.worthIt)
        assertEquals(91, p.savedPercent)
        // Already lean: 21 MB for the same minute would only drop to ~91%.
        assertFalse(VideoPlan.of(1920, 1080, 0, 30, min, 21 * mb, 128_000).worthIt)
        assertFalse(VideoPlan.worth(80, 100))
        assertTrue(VideoPlan.worth(79, 100))
    }

    @Test(expected = IllegalArgumentException::class)
    fun unknownDurationIsRefused() {
        VideoPlan.of(1920, 1080, 0, 30, 0, 200 * mb, 0)
    }

    @Test
    fun copiesMovieHeaderTime() {
        fun mp4(version: Int, time: Long): File = File.createTempFile("vid", ".mp4").apply {
            deleteOnExit()
            DataOutputStream(outputStream()).use { o ->
                o.writeInt(16); o.writeBytes("ftypisom"); o.writeInt(0)
                val mvhd = if (version == 1) 8 + 4 + 16 else 8 + 4 + 8
                o.writeInt(8 + 8 + 4 + mvhd); o.writeBytes("moov")
                o.writeInt(12); o.writeBytes("free"); o.writeInt(0) // a box before mvhd is skipped
                o.writeInt(mvhd); o.writeBytes("mvhd"); o.writeInt(version shl 24)
                if (version == 1) { o.writeLong(time); o.writeLong(time) } else { o.writeInt(time.toInt()); o.writeInt(time.toInt()) }
            }
        }
        val src = mp4(0, 3_786_000_000L) // past 2^31: read as unsigned
        assertEquals(3_786_000_000L, mvhdTime(src))
        val dst = mp4(1, 1L)
        setMvhdTime(dst, mvhdTime(src)!!)
        assertEquals(3_786_000_000L, mvhdTime(dst))
        assertNull(mvhdTime(File.createTempFile("vid", ".mkv").apply { deleteOnExit(); writeBytes(ByteArray(40)) }))
    }
}
