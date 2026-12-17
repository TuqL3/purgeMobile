package com.purge.mobile

import org.junit.Assert.assertEquals
import org.junit.Test

class WidgetTest {
    @Test
    fun freeLine() {
        assertEquals(Msg("widget_free", "8,3 GB", 83), freeText(83, 100) { "8,3 GB" })
        assertEquals(0, percentFree(5, 0))
    }
}
