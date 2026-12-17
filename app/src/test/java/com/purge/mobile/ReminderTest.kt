package com.purge.mobile

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReminderTest {
    private val day = 24L * 60 * 60 * 1000
    private val now = 100 * day
    private fun decide(free: Long, cleaned: Long, notified: Long = 0) =
        Reminder.decide(free, 100, cleaned, notified, now) { "$it GB" }

    @Test
    fun decide() {
        assertEquals(Msg("reminder_low_space", "9 GB"), decide(9, now))
        assertNull(decide(10, now)) // exactly 10% free is not low
        assertEquals(Msg("reminder_stale", 7), decide(50, now - 7 * day))
        assertNull(decide(50, now - 6 * day))
        assertNull(decide(50, 0)) // never cleaned and no baseline: stay quiet
        assertEquals(Msg("reminder_low_space", "5 GB"), decide(5, now - 30 * day)) // low space wins
        assertNull(decide(5, now - 30 * day, notified = now - day / 2)) // one per day
        assertEquals(Msg("reminder_low_space", "5 GB"), decide(5, now, notified = now - day))
        assertEquals(Msg("reminder_low_space", "5 GB"), decide(5, now, notified = now - 21 * day / 24)) // job drift must not skip a day
    }
}
