package com.purge.mobile

import java.io.File
import java.nio.file.Files
import java.security.MessageDigest

// Pure JVM code (no android.*) so the safety rules run in plain unit tests.

enum class Safety(val label: String) { SAFE("Safe to clean"), CHECK("Check first") }

enum class Category(val title: String) {
    JUNK("Junk"),
    EMPTY_FOLDERS("Empty folders"),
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
    const val LARGE_BYTES = 100L * 1024 * 1024
    const val DUP_MIN_BYTES = 1024L * 1024
    const val OLD_DOWNLOAD_DAYS = 90L

    private val TEMP_EXT = setOf("crdownload", "part", "partial", "tmp", "temp")
    private val APK_EXT = setOf("apk", "apks", "xapk", "apkm")
    private val THUMB_DIRS = setOf(
        "DCIM/.thumbnails", "Pictures/.thumbnails", "Movies/.thumbnails", "Music/.thumbnails",
    )

    /** Top-level folders Android creates; never deleted, even when empty. */
    private val STANDARD_DIRS = setOf(
        "Alarms", "Android", "Audiobooks", "DCIM", "Documents", "Download", "Movies", "Music",
        "Notifications", "Pictures", "Podcasts", "Recordings", "Ringtones",
    )

    private fun parentOf(rel: String) = rel.substringBeforeLast('/', "")
    private fun nameOf(rel: String) = rel.substringAfterLast('/')

    /** Android/ holds other apps' data; hidden folders belong to apps, except gallery thumbnail caches. */
    fun canEnter(rel: String): Boolean =
        rel != "Android" && !rel.startsWith("Android/") &&
            (!nameOf(rel).startsWith(".") || rel in THUMB_DIRS)

    /** Hidden files belong to apps. In thumbnail caches only the cache files themselves are fair game:
     *  .nomedia keeps those thumbnails out of the gallery and is never touched. */
    fun isHiddenFile(rel: String): Boolean {
        val name = nameOf(rel)
        return name == ".nomedia" || (name.startsWith(".") && parentOf(rel) !in THUMB_DIRS)
    }

    /** [rel] is relative to the storage root, e.g. "Download/a.apk". First matching rule wins. */
    fun classify(rel: String, size: Long, modified: Long, now: Long): Verdict? {
        if (isHiddenFile(rel)) return null
        val ext = nameOf(rel).substringAfterLast('.', "").lowercase()
        val age = now - modified
        return when {
            parentOf(rel) in THUMB_DIRS ->
                Verdict(Category.JUNK, Safety.SAFE, "Gallery thumbnail cache; rebuilt automatically")
            ext in TEMP_EXT && age > DAY ->
                Verdict(Category.JUNK, Safety.SAFE, "Unfinished download or temp file, untouched for over a day")
            ext == "log" && age > DAY ->
                Verdict(Category.JUNK, Safety.SAFE, "Log file, untouched for over a day")
            ext in APK_EXT ->
                Verdict(Category.APKS, Safety.CHECK, "App installer; deleting it does not uninstall the app")
            rel.startsWith("Download/") && age > OLD_DOWNLOAD_DAYS * DAY ->
                Verdict(Category.OLD_DOWNLOADS, Safety.CHECK, "Downloaded over $OLD_DOWNLOAD_DAYS days ago")
            size >= LARGE_BYTES ->
                Verdict(Category.LARGE, Safety.CHECK, "Personal file over 100 MB")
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

    private fun rel(f: File) = f.path.removePrefix(root.path).trimStart('/')

    /** [onProgress] gets the number of files checked so far. */
    fun scan(onProgress: (Int) -> Unit = {}): List<Item> {
        val items = mutableListOf<Item>()
        val dupCandidates = mutableListOf<File>()
        val stack = ArrayDeque(listOf(root))
        var seen = 0
        while (stack.isNotEmpty()) {
            val dir = stack.removeLast()
            val children = dir.listFiles() ?: continue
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
                if (v?.category != Category.JUNK && size >= Rules.DUP_MIN_BYTES) dupCandidates += f
                if (++seen % 200 == 0) onProgress(seen)
            }
        }
        onProgress(seen)
        val dups = duplicates(dupCandidates)
        val dupPaths = dups.map { it.path }.toSet()
        return items.filterNot { it.path in dupPaths } + dups
    }

    /** Same size, then same SHA-256. The oldest copy is kept and not listed as a duplicate. */
    private fun duplicates(files: List<File>): List<Item> =
        files.groupBy { it.length() }.values.filter { it.size > 1 }
            .flatMap { sameSize -> sameSize.groupBy(::sha256).filterKeys { it != null }.values.filter { it.size > 1 } }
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

    private fun sha256(f: File): String? = runCatching {
        val md = MessageDigest.getInstance("SHA-256")
        f.inputStream().use { input ->
            val buf = ByteArray(1 shl 16)
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                md.update(buf, 0, n)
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
