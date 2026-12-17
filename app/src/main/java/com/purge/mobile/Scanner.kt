package com.purge.mobile

import java.io.File
import java.nio.file.Files
import java.security.MessageDigest

// Pure JVM code (no android.*) so the safety rules run in plain unit tests.

enum class Safety(val label: String) { SAFE("Safe to clean"), CHECK("Check first") }

enum class Category(val title: String) {
    JUNK("Junk"),
    EMPTY_FOLDERS("Empty folders"),
    TRASH("Gallery trash"),
    APKS("APK files"),
    OLD_DOWNLOADS("Old downloads"),
    DUPLICATES("Duplicates"),
    LARGE("Large files"),
}

data class Verdict(val category: Category, val safety: Safety, val reason: String)

/** [keep] is the copy a duplicate matches; the duplicate is deleted only while that copy survives. */
data class Item(
    val path: String,
    val size: Long,
    val modified: Long,
    val verdict: Verdict,
    val keep: String? = null,
)

/** Allowlist: a file no rule recognises is never listed, so it can never be deleted. */
object Rules {
    const val DAY = 86_400_000L
    const val LARGE_BYTES = 50L * 1024 * 1024
    const val DUP_MIN_BYTES = 100L * 1024
    const val OLD_DOWNLOAD_DAYS = 90L

    private val TEMP_EXT = setOf("crdownload", "part", "partial", "tmp", "temp")
    private val APK_EXT = setOf("apk", "apks", "xapk", "apkm")

    /** Folders Android creates; never deleted, even when empty. */
    private val STANDARD_DIRS = setOf(
        "Alarms", "Android", "Android/media", "Audiobooks", "DCIM", "Documents", "Download", "Movies", "Music",
        "Notifications", "Pictures", "Podcasts", "Recordings", "Ringtones",
    )

    private fun parentOf(rel: String) = rel.substringBeforeLast('/', "")
    private fun nameOf(rel: String) = rel.substringAfterLast('/')
    private fun inThumbs(rel: String) = nameOf(parentOf(rel)) == ".thumbnails"

    /**
     * Android/data and Android/obb hold other apps' private data and are never entered. Android/media is
     * shared media (WhatsApp, Telegram… keep photos and videos there since Android 11) and is scanned.
     * Hidden folders belong to apps, except thumbnail caches.
     */
    fun canEnter(rel: String): Boolean {
        if (rel.startsWith("Android/") && rel != "Android/media" && !rel.startsWith("Android/media/")) return false
        val name = nameOf(rel)
        return !name.startsWith(".") || name == ".thumbnails"
    }

    /** Hidden files belong to apps. Exceptions: the .thumbdata caches inside thumbnail folders, and the
     *  .trashed- / .pending- files MediaStore makes. Other dot-files in thumbnail folders are system
     *  markers (.nomedia keeps them out of the gallery, .database_uuid ties them to MediaProvider). */
    fun isHiddenFile(rel: String): Boolean {
        val name = nameOf(rel)
        if (!name.startsWith(".")) return false
        if (inThumbs(rel)) return !name.startsWith(".thumbdata")
        return !name.startsWith(".trashed-") && !name.startsWith(".pending-")
    }

    /** [rel] is relative to the storage root, e.g. "Download/a.apk". First matching rule wins. */
    fun classify(rel: String, size: Long, modified: Long, now: Long): Verdict? {
        if (isHiddenFile(rel)) return null
        val ext = nameOf(rel).substringAfterLast('.', "").lowercase()
        val age = now - modified
        return when {
            inThumbs(rel) ->
                Verdict(Category.JUNK, Safety.SAFE, "Thumbnail cache; rebuilt automatically")
            nameOf(rel).startsWith(".pending-") && age > DAY ->
                Verdict(Category.JUNK, Safety.SAFE, "Unfinished save an app abandoned")
            nameOf(rel).startsWith(".trashed-") ->
                Verdict(Category.TRASH, Safety.CHECK, "In the gallery trash; Android removes it within 30 days")
            ext in TEMP_EXT && age > DAY ->
                Verdict(Category.JUNK, Safety.SAFE, "Unfinished download or temp file, untouched for over a day")
            ext == "log" && age > DAY ->
                Verdict(Category.JUNK, Safety.SAFE, "Log file, untouched for over a day")
            ext in APK_EXT ->
                Verdict(Category.APKS, Safety.CHECK, "App installer; deleting it does not uninstall the app")
            rel.startsWith("Download/") && age > OLD_DOWNLOAD_DAYS * DAY ->
                Verdict(Category.OLD_DOWNLOADS, Safety.CHECK, "Downloaded over $OLD_DOWNLOAD_DAYS days ago")
            size >= LARGE_BYTES ->
                Verdict(Category.LARGE, Safety.CHECK, "Personal file over 50 MB")
            else -> null
        }
    }

    fun emptyFolder(rel: String): Verdict? =
        if (rel in STANDARD_DIRS || nameOf(rel).startsWith(".")) null else Verdict(Category.EMPTY_FOLDERS, Safety.SAFE, "Empty folder")

    /** Re-checked right before every delete: inside root, reachable by the scanner, not a standard folder. */
    fun isDeletable(root: File, target: File): Boolean {
        val base = root.canonicalPath + "/"
        val path = target.canonicalPath
        if (!path.startsWith(base) || !target.exists()) return false
        val rel = path.removePrefix(base)
        if (rel in STANDARD_DIRS) return false
        val parts = rel.split('/')
        val ancestorsOk = (1 until parts.size).all { canEnter(parts.subList(0, it).joinToString("/")) }
        return ancestorsOk && if (target.isDirectory) canEnter(rel) else !isHiddenFile(rel)
    }
}

class Scanner(private val root: File, private val now: Long = System.currentTimeMillis()) {
    private companion object { const val HEAD_BYTES = 64L * 1024 }

    private fun rel(f: File) = f.path.removePrefix(root.path).trimStart('/')

    /** [onProgress] gets the number of files checked so far and the folder being read. */
    fun scan(onProgress: (Int, String) -> Unit = { _, _ -> }): List<Item> {
        val items = mutableListOf<Item>()
        val dupCandidates = mutableListOf<File>()
        val stack = ArrayDeque(listOf(root))
        var seen = 0
        while (stack.isNotEmpty()) {
            val dir = stack.removeLast()
            val children = dir.listFiles() ?: continue
            onProgress(seen, rel(dir))
            if (children.isEmpty() && dir != root) {
                Rules.emptyFolder(rel(dir))?.let { items += Item(dir.path, 0, dir.lastModified(), it) }
            }
            for (f in children) {
                val r = rel(f)
                if (Files.isSymbolicLink(f.toPath())) continue
                if (f.isDirectory) {
                    if (Rules.canEnter(r)) stack += f
                    continue
                }
                if (Rules.isHiddenFile(r)) continue
                val size = f.length()
                val v = Rules.classify(r, size, f.lastModified(), now)
                if (v != null) items += Item(f.path, size, f.lastModified(), v)
                // Junk and trash are going away anyway; a duplicate of them is not worth flagging.
                if (v?.category != Category.JUNK && v?.category != Category.TRASH && size >= Rules.DUP_MIN_BYTES) dupCandidates += f
                seen++
            }
        }
        onProgress(seen, "Comparing files for duplicates")
        val dups = duplicates(dupCandidates)
        val dupPaths = dups.map { it.path }.toSet()
        return items.filterNot { it.path in dupPaths } + dups
    }

    /** Same size, then same first 64 KB, then same full SHA-256. The oldest copy is kept and not listed. */
    private fun duplicates(files: List<File>): List<Item> =
        files.groupBy { it.length() }.values.filter { it.size > 1 }
            .flatMap { sameSize -> sameSize.groupBy { sha256(it, HEAD_BYTES) }.filterKeys { it != null }.values.filter { it.size > 1 } }
            .flatMap { sameHead ->
                if (sameHead[0].length() <= HEAD_BYTES) listOf(sameHead)
                else sameHead.groupBy { sha256(it) }.filterKeys { it != null }.values.filter { it.size > 1 }
            }
            .flatMap { group ->
                val keep = group.minBy { it.lastModified() }
                group.filter { it != keep }.map {
                    Item(
                        it.path, it.length(), it.lastModified(),
                        Verdict(Category.DUPLICATES, Safety.CHECK, "Same content as ${rel(keep)}; that older copy is kept"),
                        keep = keep.path,
                    )
                }
            }

    /** Hash of the first [limit] bytes (whole file by default); null if unreadable. */
    private fun sha256(f: File, limit: Long = Long.MAX_VALUE): String? = runCatching {
        val md = MessageDigest.getInstance("SHA-256")
        f.inputStream().use { input ->
            val buf = ByteArray(1 shl 16)
            var left = limit
            while (left > 0) {
                val n = input.read(buf, 0, minOf(buf.size.toLong(), left).toInt())
                if (n < 0) break
                md.update(buf, 0, n)
                left -= n
            }
        }
        md.digest().joinToString("") { "%02x".format(it) }
    }.getOrNull()

    /** Permanent delete (shared storage has no trash). Returns (items deleted, bytes freed). */
    fun delete(items: List<Item>): Pair<Int, Long> {
        val batch = items.map { it.path }.toSet()
        var count = 0
        var bytes = 0L
        for (item in items) {
            val f = File(item.path)
            if (!Rules.isDeletable(root, f)) continue
            val keep = item.keep
            if (keep != null && (keep in batch || !File(keep).exists())) continue
            if (f.isDirectory) {
                if (f.list()?.isEmpty() == true && f.delete()) count++
            } else {
                if (f.length() != item.size) continue // changed since the scan
                if (f.delete()) {
                    count++
                    bytes += item.size
                }
            }
        }
        return count to bytes
    }
}
