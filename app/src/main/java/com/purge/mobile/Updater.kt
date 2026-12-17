package com.purge.mobile

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class Update(val version: String, val apkUrl: String)

/** Checks GitHub Releases. A release is "v<versionName>" with an .apk asset attached. */
object Updater {
    private const val LATEST = "https://api.github.com/repos/TuqL3/purgeMobile/releases/latest"

    /** "v0.10" > "0.9"; missing parts count as 0; suffixes like "-beta" are ignored. */
    fun isNewer(remote: String, current: String): Boolean {
        fun parts(v: String) = v.trimStart('v', 'V').split('.').map { it.takeWhile(Char::isDigit).toIntOrNull() ?: 0 }
        val a = parts(remote)
        val b = parts(current)
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }
            val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return false
    }

    /** Null when up to date, offline, rate-limited, or the release has no APK. */
    fun check(current: String): Update? = runCatching {
        val conn = URL(LATEST).openConnection() as HttpURLConnection
        conn.connectTimeout = 10_000
        conn.readTimeout = 10_000
        conn.setRequestProperty("Accept", "application/vnd.github+json")
        val json = conn.inputStream.bufferedReader().use { JSONObject(it.readText()) }
        val tag = json.getString("tag_name")
        if (!isNewer(tag, current)) return null
        val assets = json.getJSONArray("assets")
        val apk = (0 until assets.length()).map { assets.getJSONObject(it) }
            .firstOrNull { it.getString("name").endsWith(".apk") } ?: return null
        Update(tag, apk.getString("browser_download_url"))
    }.getOrNull()
}
