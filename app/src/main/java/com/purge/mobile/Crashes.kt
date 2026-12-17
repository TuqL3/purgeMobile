package com.purge.mobile

import android.content.Context
import android.os.Build
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Local-only crash log in `filesDir/crashes.txt`. Nothing is sent anywhere; the user shares it by hand. */
object Crashes {
    const val CAP = 200_000
    private const val SEP = "\n=====\n"

    fun file(ctx: Context) = File(ctx.filesDir, "crashes.txt")

    /** Appends [entry] and drops the oldest whole entries until the log fits [cap]. */
    fun trim(existing: String, entry: String, cap: Int = CAP): String {
        val all = (existing.split(SEP).filter { it.isNotBlank() } + entry).toMutableList()
        while (all.size > 1 && all.sumOf { it.length + SEP.length } > cap) all.removeAt(0)
        return all.joinToString(SEP, postfix = SEP).takeLast(cap) // a single oversize entry keeps its tail
    }

    fun format(time: Long, version: String, thread: String, error: Throwable): String =
        "${SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date(time))} v$version " +
            "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}) ${Build.MANUFACTURER} ${Build.MODEL} thread=$thread\n" +
            error.stackTraceToString()

    fun count(ctx: Context): Int = file(ctx).takeIf { it.exists() }?.readText()?.split(SEP)?.count { it.isNotBlank() } ?: 0

    fun install(ctx: Context) {
        val app = ctx.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            runCatching {
                val f = file(app)
                f.writeText(trim(if (f.exists()) f.readText() else "", format(System.currentTimeMillis(), BuildConfig.VERSION_NAME, t.name, e)))
            }
            previous?.uncaughtException(t, e)
        }
    }
}
