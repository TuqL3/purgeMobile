package com.purge.mobile

import android.content.Context

/** App settings in SharedPreferences. Times are epoch millis; 0 means never. */
object Prefs {
    private fun sp(ctx: Context) = ctx.getSharedPreferences("purge", Context.MODE_PRIVATE)

    /** Volume-relative folders the app never scans or touches. */
    fun excluded(ctx: Context): Set<String> = sp(ctx).getStringSet("excluded", null)?.toSet().orEmpty()
    fun setExcluded(ctx: Context, set: Set<String>) = sp(ctx).edit().putStringSet("excluded", set).apply()

    fun reminder(ctx: Context) = sp(ctx).getBoolean("reminder", false)
    fun setReminder(ctx: Context, on: Boolean) {
        // The 7-day clock starts when the reminder is switched on if nothing was ever cleaned.
        if (on && lastCleaned(ctx) == 0L) markCleaned(ctx)
        sp(ctx).edit().putBoolean("reminder", on).apply()
    }

    fun lastCleaned(ctx: Context) = sp(ctx).getLong("lastCleaned", 0)
    fun markCleaned(ctx: Context) = sp(ctx).edit().putLong("lastCleaned", System.currentTimeMillis()).apply()

    fun lastNotified(ctx: Context) = sp(ctx).getLong("lastNotified", 0)
    fun markNotified(ctx: Context) = sp(ctx).edit().putLong("lastNotified", System.currentTimeMillis()).apply()
}
