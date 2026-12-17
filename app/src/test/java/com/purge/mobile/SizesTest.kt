package com.purge.mobile

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

class SizesTest {
    private val r = "/s/0"
    private val roots = listOf(File(r))
    private fun sizes() = hashMapOf(
        r to 100L, "$r/Pictures" to 60L, "$r/Pictures/Trip" to 50L, "$r/Pictures/Trip/Day1" to 20L,
        "$r/Documents" to 40L,
    )

    @Test
    fun deleteMoveCopyRename() {
        // A 10-byte file deleted: every ancestor shrinks, up to the volume.
        val del = sizes().apply { shiftSizes(this, roots, "$r/Pictures/Trip/a.jpg", null, 10) }
        assertEquals(listOf(90L, 50L, 40L, 40L), listOf(r, "$r/Pictures", "$r/Pictures/Trip", "$r/Documents").map { del[it] })

        // A folder moved: its inner sizes go with it, old keys disappear.
        val mv = sizes().apply { shiftSizes(this, roots, "$r/Pictures/Trip", "$r/Documents/Trip", 50) }
        assertEquals(100L, mv[r])
        assertEquals(10L, mv["$r/Pictures"])
        assertEquals(90L, mv["$r/Documents"])
        assertEquals(20L, mv["$r/Documents/Trip/Day1"])
        assertEquals(null, mv["$r/Pictures/Trip"])
        assertEquals(null, mv["$r/Pictures/Trip/Day1"])

        // A copy keeps the source and adds to the destination.
        val cp = sizes().apply { shiftSizes(this, roots, "$r/Pictures/Trip", "$r/Documents/Trip (1)", 50, copy = true) }
        assertEquals(listOf(150L, 60L, 90L, 50L, 50L), listOf(r, "$r/Pictures", "$r/Documents", "$r/Pictures/Trip", "$r/Documents/Trip (1)").map { cp[it] })

        // A rename re-keys the folder; totals stay.
        val rn = sizes().apply { shiftSizes(this, roots, "$r/Pictures/Trip", "$r/Pictures/Holiday", 50) }
        assertEquals(listOf(100L, 60L, 50L, 20L, null), listOf(r, "$r/Pictures", "$r/Pictures/Holiday", "$r/Pictures/Holiday/Day1", "$r/Pictures/Trip").map { rn[it] })

        // Restored from the trash: only arrives.
        val back = sizes().apply { shiftSizes(this, roots, null, "$r/Documents/x.pdf", 5) }
        assertEquals(listOf(105L, 45L), listOf(r, "$r/Documents").map { back[it] })
    }
}
