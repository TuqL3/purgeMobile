package com.purge.mobile

const val UNUSED_DAYS = 30
const val USAGE_WINDOW_DAYS = 90
const val NO_RECORD_DAYS = USAGE_WINDOW_DAYS + 1

/** Days since the app was last used, or null while it is in recent use. No record in the window counts as [NO_RECORD_DAYS]. */
fun daysUnused(lastUsed: Long, now: Long): Int? {
    if (lastUsed <= 0) return NO_RECORD_DAYS
    val days = ((now - lastUsed) / Rules.DAY).toInt()
    return if (days >= UNUSED_DAYS) days else null
}

fun unusedLabel(days: Int) = if (days > USAGE_WINDOW_DAYS) "Không dùng hơn $USAGE_WINDOW_DAYS ngày" else "Không dùng $days ngày"
