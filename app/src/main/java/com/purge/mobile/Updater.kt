package com.purge.mobile

import org.json.JSONObject
import java.io.File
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

    /**
     * Streams [url] into [dest] through a temporary ".part" file, reporting progress 0..1 when the size is
     * known. Throws on an HTTP error or a short download, so a half-written APK is never left at [dest].
     */
    fun download(url: String, dest: File, onProgress: (Float) -> Unit = {}) {
        val conn = URL(url).openConnection()
        conn.connectTimeout = 15_000
        conn.readTimeout = 30_000
        if (conn is HttpURLConnection && conn.responseCode != HttpURLConnection.HTTP_OK) {
            throw MsgException(Msg("main_update_http", conn.responseCode))
        }
        val total = conn.contentLengthLong
        val part = File(dest.path + ".part")
        conn.getInputStream().use { input ->
            part.outputStream().use { out ->
                val buf = ByteArray(1 shl 16)
                var done = 0L
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    out.write(buf, 0, n)
                    done += n
                    if (total > 0) onProgress(done.toFloat() / total)
                }
            }
        }
        if (total > 0 && part.length() != total) {
            part.delete()
            throw MsgException(Msg("main_update_interrupted"))
        }
        dest.delete()
        if (!part.renameTo(dest)) throw MsgException(Msg("main_update_save"))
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
