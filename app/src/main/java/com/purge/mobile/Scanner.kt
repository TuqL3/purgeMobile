package com.purge.mobile

import java.io.File
import java.nio.file.Files
import java.nio.file.LinkOption
import java.security.MessageDigest
import java.util.concurrent.Callable
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger

// Pure JVM code (no android.*) so the safety rules run in plain unit tests.

/** Display text lives in resources: see [labelMsg] and [explainMsg] in Msg.kt. */
enum class Safety { SAFE, CHECK }

/** Display text lives in resources: see [titleMsg] and [blurbMsg] in Msg.kt. */
enum class Category { JUNK, EMPTY_FOLDERS, TRASH, APKS, OLD_DOWNLOADS, DUPLICATES, LARGE, MESSAGING, SCREENSHOTS, SIMILAR, BLURRY }

data class Verdict(val category: Category, val safety: Safety, val reason: Msg)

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
    const val MESSAGING_DAYS = 30L
    const val SCREENSHOT_DAYS = 30L

    private val TEMP_EXT = setOf("crdownload", "part", "partial", "tmp", "temp")
    private val APK_EXT = setOf("apk", "apks", "xapk", "apkm")

    /** Folders Android creates; never deleted, even when empty. */
    private val STANDARD_DIRS = setOf(
        "Alarms", "Android", "Android/media", "Audiobooks", "DCIM", "Documents", "Download", "Movies", "Music",
        "Notifications", "Pictures", "Podcasts", "Recordings", "Ringtones",
    )

    /** Media folders of chat apps (WhatsApp legacy and Android 11+ paths, Telegram, Zalo exports). */
    private val MESSAGING_DIRS = listOf(
        "Android/media/com.whatsapp/WhatsApp/Media/" to "WhatsApp", "WhatsApp/Media/" to "WhatsApp",
        "Telegram/" to "Telegram", "Android/media/org.telegram.messenger/" to "Telegram",
        "Pictures/Zalo/" to "Zalo", "DCIM/Zalo/" to "Zalo", "Zalo/" to "Zalo",
    )

    private fun parentOf(rel: String) = rel.substringBeforeLast('/', "")
    private fun nameOf(rel: String) = rel.substringAfterLast('/')
    private fun inThumbs(rel: String) = nameOf(parentOf(rel)) == ".thumbnails"

    /**
     * Every folder is scanned except Android/data and Android/obb (other apps' private data; Android 11+
     * blocks them for every app anyway). Android/media is shared media: WhatsApp, Telegram… keep photos
     * and videos there since Android 11. Purge's own trash is never listed, picked or moved into.
     */
    fun canEnter(rel: String): Boolean =
        rel != Trash.DIR && (!rel.startsWith("Android/") || rel == "Android/media" || rel.startsWith("Android/media/")) &&
            excluded.none { rel == it || rel.startsWith("$it/") }

    /** Volume-relative folders the user excluded in Settings; never scanned or touched. */
    // shortcut: global mutable set, fine for a single-activity app; pass it explicitly if Rules ever runs concurrently with different settings.
    @Volatile var excluded: Set<String> = emptySet()

    /** Inside a hidden folder an app owns (any ".name" folder on the path except a thumbnail cache). */
    fun inHiddenFolder(rel: String): Boolean =
        parentOf(rel).split('/').any { it.startsWith(".") && it != ".thumbnails" }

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
        // Apps keep working data in hidden folders: only ever surface big files there, never as "safe".
        if (inHiddenFolder(rel)) {
            return if (size >= LARGE_BYTES) Verdict(Category.LARGE, Safety.CHECK, Msg("reason_hidden_folder")) else null
        }
        val ext = nameOf(rel).substringAfterLast('.', "").lowercase()
        val age = now - modified
        val chatApp = MESSAGING_DIRS.firstOrNull { rel.startsWith(it.first) }?.second
        return when {
            inThumbs(rel) ->
                Verdict(Category.JUNK, Safety.SAFE, Msg("reason_thumbs"))
            nameOf(rel).startsWith(".pending-") && age > DAY ->
                Verdict(Category.JUNK, Safety.SAFE, Msg("reason_pending"))
            nameOf(rel).startsWith(".trashed-") ->
                Verdict(Category.TRASH, Safety.CHECK, Msg("reason_gallery_trash"))
            ext in TEMP_EXT && age > DAY ->
                Verdict(Category.JUNK, Safety.SAFE, Msg("reason_temp"))
            ext == "log" && age > DAY ->
                Verdict(Category.JUNK, Safety.SAFE, Msg("reason_log"))
            ext in APK_EXT ->
                Verdict(Category.APKS, Safety.CHECK, Msg("reason_apk"))
            chatApp != null && age > MESSAGING_DAYS * DAY -> {
                Verdict(Category.MESSAGING, Safety.CHECK, Msg(if ("/Sent/" in rel) "reason_chat_sent" else "reason_chat_received", chatApp, age / DAY))
            }
            "Screenshots" in parentOf(rel).split('/') && age > SCREENSHOT_DAYS * DAY ->
                Verdict(Category.SCREENSHOTS, Safety.CHECK, Msg("reason_screenshot", age / DAY))
            rel.startsWith("Download/") && age > OLD_DOWNLOAD_DAYS * DAY ->
                Verdict(Category.OLD_DOWNLOADS, Safety.CHECK, Msg("reason_old_download", OLD_DOWNLOAD_DAYS))
            size >= LARGE_BYTES ->
                Verdict(Category.LARGE, Safety.CHECK, Msg("reason_large", LARGE_BYTES / (1024 * 1024)))
            else -> null
        }
    }

    /** Apps may expect their hidden folders to exist, so only visible empty folders are listed. */
    fun emptyFolder(rel: String): Verdict? =
        if (rel in STANDARD_DIRS || rel.split('/').any { it.startsWith(".") }) null
        else Verdict(Category.EMPTY_FOLDERS, Safety.SAFE, Msg("reason_empty_folder"))

    /** Top-level folders Android and apps expect (DCIM, Download, Android…): never deleted, even by hand. */
    fun isProtected(rel: String): Boolean = rel.isEmpty() || rel in STANDARD_DIRS

    /**
     * Files and folders the user picks by hand in the folder map: anything inside [root] the scanner can
     * reach, except the protected top-level folders. Checked again right before deleting.
     */
    fun canPick(root: File, target: File): Boolean {
        val base = root.canonicalPath + "/"
        val path = target.canonicalPath
        if (!path.startsWith(base) || !target.exists()) return false
        val rel = path.removePrefix(base)
        if (isProtected(rel)) return false
        // A folder holding an excluded folder would take it along on delete, move or rename.
        if (excluded.any { it.startsWith("$rel/") }) return false
        val parts = rel.split('/')
        return (1..parts.size).all { canEnter(parts.subList(0, it).joinToString("/")) }
    }

    /** Re-checked right before every delete: inside root, reachable by the scanner, not a standard folder. */
    fun isDeletable(root: File, target: File): Boolean {
        val base = root.canonicalPath + "/"
        val path = target.canonicalPath
        if (!path.startsWith(base) || !target.exists()) return false
        val rel = path.removePrefix(base)
        if (rel in STANDARD_DIRS) return false
        val parts = rel.split('/')
        val ancestorsOk = (1 until parts.size).all { canEnter(parts.subList(0, it).joinToString("/")) }
        return ancestorsOk && if (target.isDirectory) canEnter(rel) && emptyFolder(rel) != null else !isHiddenFile(rel)
    }
}

/** Scans every storage volume in [roots] (internal storage first, then SD cards / USB drives). [threads] bounds the parallel walk and hashing. */
class Scanner(private val roots: List<File>, private val now: Long = System.currentTimeMillis(), private val threads: Int = 4) {
    constructor(root: File, now: Long = System.currentTimeMillis()) : this(listOf(root), now)

    companion object {
        private const val HEAD_BYTES = 64L * 1024

        /** Passed as the folder to the progress callback while duplicates are compared (NUL never occurs in a path). */
        const val COMPARING = "\u0000comparing"
    }

    /** Bytes under every folder seen (absolute path), hidden files included; filled by [scan]. */
    val folderSizes = HashMap<String, Long>()

    /** Photos under DCIM/ and Pictures/ seen by the last [scan] (outside hidden folders): input for similar-photo search. */
    val photos = mutableListOf<File>()

    private fun rootOf(path: String) = roots.firstOrNull { path == it.path || path.startsWith(it.path + "/") }
    private fun rel(f: File): String {
        val r = rootOf(f.path) ?: return f.path
        return f.path.removePrefix(r.path).trimStart('/')
    }

    /** What one walker found; merged after all walkers finish, so no walker shares mutable state. */
    private class Found {
        val items = mutableListOf<Item>()
        val dupCandidates = mutableListOf<File>()
        val photos = mutableListOf<File>()
        val sizes = HashMap<String, Long>()
        val visited = mutableListOf<File>()
        val hasContent = HashSet<String>() // folders with a file, link, hidden or locked folder somewhere below
    }

    private fun addSize(sizes: MutableMap<String, Long>, file: File, size: Long) {
        val root = rootOf(file.path) ?: return
        var d = file.parentFile
        while (d != null) {
            sizes.merge(d.path, size, Long::plus)
            if (d.path == root.path) break
            d = d.parentFile
        }
    }

    /** Walks [start] depth-first into [out]. With [defer], folders directly below [start] are queued there instead of entered. */
    private fun walk(start: File, out: Found, seen: AtomicInteger, onProgress: (Int, String) -> Unit, defer: MutableList<File>? = null) {
        val stack = ArrayDeque(listOf(start))
        fun markContent(dir: File) {
            var d: File? = dir
            while (d != null && out.hasContent.add(d.path) && d !in roots) d = d.parentFile
        }
        while (stack.isNotEmpty()) {
            val dir = stack.removeLast()
            val children = dir.listFiles() ?: continue
            out.visited += dir
            onProgress(seen.get(), rel(dir))
            for (f in children) {
                val r = rel(f)
                if (Files.isSymbolicLink(f.toPath())) { markContent(dir); continue }
                if (f.isDirectory) {
                    if (Rules.canEnter(r)) { if (defer != null) defer += f else stack += f }
                    // An app's hidden folder, even empty, or a folder Android locks, keeps its parent.
                    if (f.name.startsWith(".") || !Rules.canEnter(r)) markContent(dir)
                    continue
                }
                markContent(dir)
                val size = f.length()
                addSize(out.sizes, f, size)
                if (Rules.isHiddenFile(r)) continue
                if ((r.startsWith("DCIM/") || r.startsWith("Pictures/")) && !Rules.inHiddenFolder(r) && SimilarPhotos.isPhoto(f.name)) out.photos += f
                val v = Rules.classify(r, size, f.lastModified(), now)
                if (v != null) out.items += Item(f.path, size, f.lastModified(), v)
                // Junk and trash are going away anyway; a duplicate of them is not worth flagging.
                if (v?.category != Category.JUNK && v?.category != Category.TRASH && size >= Rules.DUP_MIN_BYTES) out.dupCandidates += f
                seen.incrementAndGet()
            }
        }
    }

    private fun <T, R> pmap(pool: ExecutorService, list: List<T>, f: (T) -> R): List<R> =
        pool.invokeAll(list.map { Callable { f(it) } }).map { it.get() }

    /** [onProgress] gets the number of files checked so far and the folder being read; it may be called from several threads. */
    fun scan(onProgress: (Int, String) -> Unit = { _, _ -> }): List<Item> {
        folderSizes.clear()
        photos.clear()
        val seen = AtomicInteger()
        val pool = Executors.newFixedThreadPool(threads)
        try {
            // Each volume's top folders are walked concurrently; the volume's own files are read here first.
            // shortcut: one huge top-level folder is walked by one thread, split deeper if that dominates.
            val parts = mutableListOf<Found>()
            val subtrees = mutableListOf<File>()
            for (root in roots) parts += Found().also { walk(root, it, seen, onProgress, subtrees) }
            parts += pmap(pool, subtrees) { dir -> Found().also { walk(dir, it, seen, onProgress) } }

            val items = parts.flatMapTo(mutableListOf()) { it.items }
            val dupCandidates = parts.flatMap { it.dupCandidates }
            val visited = parts.flatMap { it.visited }
            val hasContent = parts.flatMapTo(HashSet()) { it.hasContent }
            parts.forEach { p ->
                photos += p.photos
                p.sizes.forEach { (k, v) -> folderSizes.merge(k, v, Long::plus) }
            }
            // Empty trees: list only the topmost folder that may go, so one clean removes the whole tree.
            val empty = visited.filter { it !in roots && it.path !in hasContent }.associateBy { it.path }
            fun eligible(d: File) = Rules.emptyFolder(rel(d))
            for (d in empty.values) {
                val v = eligible(d) ?: continue
                val parent = d.parentFile
                if (parent != null && parent.path in empty && eligible(parent) != null) continue // parent covers it
                items += Item(d.path, 0, d.lastModified(), v)
            }
            onProgress(seen.get(), COMPARING)
            val dups = duplicates(dupCandidates, pool)
            val dupPaths = dups.map { it.path }.toSet()
            return items.filterNot { it.path in dupPaths } + dups
        } finally {
            pool.shutdown()
        }
    }

    /** Same size, then same first 64 KB, then same full SHA-256 (hashed in parallel). One copy is kept and not
     *  listed: a copy outside hidden app folders first (an app may purge its own copy later), then the oldest. */
    private fun duplicates(files: List<File>, pool: ExecutorService): List<Item> {
        val sameSize = files.groupBy { it.length() }.values.filter { it.size > 1 }
        val flat = sameSize.flatten()
        val heads = flat.zip(pmap(pool, flat) { sha256(it, HEAD_BYTES) }).toMap()
        val sameHead = sameSize.flatMap { g -> g.groupBy { heads[it] }.filterKeys { it != null }.values.filter { it.size > 1 } }
        val big = sameHead.filter { it[0].length() > HEAD_BYTES }.flatten()
        val fulls = big.zip(pmap(pool, big) { sha256(it) }).toMap()
        return sameHead
            .flatMap { g -> if (g[0].length() <= HEAD_BYTES) listOf(g) else g.groupBy { fulls[it] }.filterKeys { it != null }.values.filter { it.size > 1 } }
            .flatMap { group ->
                val keep = group.minWith(compareBy<File>({ Rules.inHiddenFolder(rel(it)) }, { it.lastModified() }, { it.path }))
                group.filter { it != keep }.map {
                    Item(
                        it.path, it.length(), it.lastModified(),
                        Verdict(Category.DUPLICATES, Safety.CHECK, Msg("reason_duplicate", rel(keep))),
                        keep = keep.path,
                    )
                }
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

    /** Deletes for good, or moves files into [trash] when given. Returns (items removed, bytes). */
    fun delete(items: List<Item>, trash: Trash? = null): Pair<Int, Long> {
        val batch = items.map { it.path }.toSet()
        var count = 0
        var bytes = 0L
        for (item in items) {
            val f = File(item.path)
            val root = rootOf(item.path) ?: continue
            if (!Rules.isDeletable(root, f)) continue
            val keep = item.keep
            if (keep != null && (keep in batch || !File(keep).exists())) continue
            if (f.isDirectory) {
                if (isEmptyTree(f, root) && deleteEmptyTree(f)) count++
            } else {
                if (f.length() != item.size) continue // changed since the scan
                if (if (trash != null) trash.put(f) != null else f.delete()) {
                    count++
                    bytes += item.size
                }
            }
        }
        return count to bytes
    }

    /**
     * Deletes paths the user picked in the folder map, folders with everything inside, or moves them into
     * [trash] when given. Returns how many picked paths are fully gone and the bytes of files removed.
     * Symlinks are removed, never followed.
     */
    fun deletePicked(paths: List<String>, trash: Trash? = null): Pair<Int, Long> {
        var count = 0
        var bytes = 0L
        for (p in paths) {
            val f = File(p)
            val root = rootOf(p) ?: continue
            if (!Rules.canPick(root, f)) continue
            bytes += if (trash != null) trash.put(f)?.size ?: 0 else deleteTree(f)
            if (!Files.exists(f.toPath(), LinkOption.NOFOLLOW_LINKS)) count++
        }
        return count to bytes
    }

    /** Only folders below [dir], none hidden or locked, and no file or link anywhere: checked again right before deleting. */
    private fun isEmptyTree(dir: File, root: File): Boolean {
        val children = dir.listFiles() ?: return false
        return children.all { c ->
            val rel = c.path.removePrefix(root.path).trimStart('/')
            !Files.isSymbolicLink(c.toPath()) && c.isDirectory && !c.name.startsWith(".") &&
                Rules.canEnter(rel) && isEmptyTree(c, root)
        }
    }

    private fun deleteEmptyTree(dir: File): Boolean {
        dir.listFiles()?.forEach { deleteEmptyTree(it) }
        return dir.delete() // File.delete refuses a folder that is not empty
    }

    private fun deleteTree(f: File): Long {
        var bytes = 0L
        if (Files.isDirectory(f.toPath(), LinkOption.NOFOLLOW_LINKS)) {
            f.listFiles()?.forEach { bytes += deleteTree(it) }
            f.delete()
        } else {
            val size = if (Files.isSymbolicLink(f.toPath())) 0 else f.length()
            if (f.delete()) bytes += size
        }
        return bytes
    }
}

/**
 * Folder sizes after one item changed place, so the folder map stays right without a rescan. [from] left its
 * folders (deleted, trashed, moved, renamed; null when it comes from outside the map, like the trash) and [to]
 * arrived (null when gone). [bytes] is the item's size. Sizes of folders inside a moved folder move with it;
 * a copy keeps them at [from] too.
 */
fun shiftSizes(sizes: MutableMap<String, Long>, roots: List<File>, from: String?, to: String?, bytes: Long, copy: Boolean = false) {
    if (from == to) return
    fun ancestors(path: String, delta: Long) {
        val root = roots.firstOrNull { path.startsWith(it.path + "/") } ?: return
        var d = File(path).parentFile
        while (d != null) {
            sizes.merge(d.path, delta, Long::plus)
            if (d.path == root.path) break
            d = d.parentFile
        }
    }
    // Only folders are keys; skip the full pass for files.
    val inner = if (from != null && from in sizes) sizes.filterKeys { it == from || it.startsWith("$from/") } else emptyMap()
    if (to != null) {
        if (from != null) inner.forEach { (k, v) -> sizes[to + k.removePrefix(from)] = v }
        ancestors(to, bytes)
    }
    if (from != null && !copy) {
        inner.keys.forEach(sizes::remove)
        ancestors(from, -bytes)
    }
}

/** Bytes under [dir] and under each folder inside it, keyed by path; links not followed. */
fun sizesUnder(dir: File): Map<String, Long> {
    val out = HashMap<String, Long>()
    fun walk(d: File): Long = d.listFiles().orEmpty().sumOf { f ->
        when {
            Files.isSymbolicLink(f.toPath()) -> 0L
            f.isDirectory -> walk(f)
            else -> f.length()
        }
    }.also { out[d.path] = it }
    walk(dir)
    return out
}
