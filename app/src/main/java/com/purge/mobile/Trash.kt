package com.purge.mobile

import java.io.File
import java.nio.file.Files
import java.nio.file.LinkOption

/**
 * Purge's own trash: a hidden ".PurgeTrash" folder at the top of each volume. Trashing is a rename on the same
 * volume, so it is instant; an index file there keeps where each item came from, so the trash survives restarts.
 * Callers check [Rules] before trashing. Plain JVM so it is unit-tested.
 */
class Trash(private val roots: List<File>, private val now: () -> Long = System::currentTimeMillis) {
    /** [file] is where the item sits inside the trash. */
    data class Entry(val id: String, val original: String, val deletedAt: Long, val size: Long, val isDir: Boolean, val file: File)

    companion object {
        const val DIR = ".PurgeTrash"
        const val KEEP_DAYS = 7
        private const val INDEX = "index.tsv"
    }

    private val ops = FileOps(roots)

    private fun rootOf(path: String) = roots.firstOrNull { path.startsWith(it.path + "/") }
    private fun dirOf(root: File) = File(root, DIR)
    private fun exists(f: File) = Files.exists(f.toPath(), LinkOption.NOFOLLOW_LINKS)

    /** One line per item: id, deleted-at, size, isDir, original path (last, so it may hold tabs). */
    private fun read(root: File): List<Entry> {
        val index = File(dirOf(root), INDEX)
        if (!index.isFile) return emptyList()
        return index.readLines().mapNotNull { line ->
            val p = line.split('\t', limit = 5)
            val at = p.getOrNull(1)?.toLongOrNull() ?: return@mapNotNull null
            if (p.size < 5) return@mapNotNull null
            Entry(p[0], p[4], at, p[2].toLongOrNull() ?: 0, p[3] == "1", File(dirOf(root), "${p[0]}/${File(p[4]).name}"))
        }
    }

    private fun line(e: Entry) = "${e.id}\t${e.deletedAt}\t${e.size}\t${if (e.isDir) 1 else 0}\t${e.original}\n"

    /** Write-then-rename so a crash never leaves half an index. False when the disk refused (full, read-only). */
    private fun write(root: File, entries: List<Entry>): Boolean = runCatching {
        val tmp = File(dirOf(root), "$INDEX.tmp")
        tmp.writeText(entries.joinToString("") { line(it) })
        tmp.renameTo(File(dirOf(root), INDEX))
    }.getOrDefault(false)

    /** One line added without rewriting the index, so trashing thousands of files stays linear. */
    private fun append(root: File, e: Entry): Boolean = runCatching {
        val index = File(dirOf(root), INDEX)
        // A torn last line from a crash must not swallow this one.
        val torn = index.length() > 0 && index.readBytes().last() != '\n'.code.toByte()
        index.appendText((if (torn) "\n" else "") + line(e))
        true
    }.getOrDefault(false)

    /** The index without [id] and without entries whose item is gone. */
    private fun others(root: File, id: String?) = read(root).filter { it.id != id && exists(it.file) }

    /** Everything in the trash on every volume, newest first. */
    @Synchronized
    fun list(): List<Entry> = roots.flatMap { read(it) }.filter { exists(it.file) }.sortedByDescending { it.deletedAt }

    /** Moves [f] into its volume's trash. Null if it could not be moved (it stays where it was). */
    @Synchronized
    fun put(f: File): Entry? {
        val root = rootOf(f.path) ?: return null
        if ('\n' in f.path || '\r' in f.path) return null // the index holds one item per line
        val dir = dirOf(root)
        if (!dir.isDirectory && !dir.mkdirs()) return null
        runCatching { File(dir, ".nomedia").createNewFile() } // keeps trashed photos out of the gallery
        val t = now()
        var id = t.toString()
        var i = 0
        while (exists(File(dir, id))) id = "$t-${++i}"
        val box = File(dir, id)
        val e = Entry(id, f.path, t, ops.sizeOf(f), Files.isDirectory(f.toPath(), LinkOption.NOFOLLOW_LINKS), File(box, f.name))
        // Index first: a crash right after leaves an entry with no file (ignored), never a trashed file nobody knows of.
        if (!append(root, e)) return null // no index line, no move: the item stays where it was
        if (box.mkdir() && f.renameTo(e.file)) return e
        box.delete()
        write(root, others(root, id))
        return null
    }

    /** Puts [e] back where it was, recreating missing folders; a taken name gets " (1)". Returns where it landed. */
    @Synchronized
    fun restore(e: Entry): File? {
        val root = rootOf(e.original) ?: return null
        val original = File(e.original)
        val parent = original.parentFile ?: return null
        if (!parent.isDirectory && !parent.mkdirs()) return null
        val target = ops.freeName(parent, original.name)
        if (!e.file.renameTo(target)) return null
        File(dirOf(root), e.id).delete()
        write(root, others(root, e.id))
        return target
    }

    /** Deletes [e] for good. False if anything of it is left. */
    @Synchronized
    fun deleteForever(e: Entry): Boolean {
        val root = rootOf(e.original) ?: return false
        // Only what the index still holds: a stale row (purged twice, id reused) must not count or delete anything.
        if (read(root).none { it.id == e.id && it.original == e.original } || !exists(e.file)) return false
        if (!ops.deleteTree(File(dirOf(root), e.id))) return false
        write(root, others(root, e.id))
        return true
    }

    /** Deletes [entries] for good. Returns (items deleted, bytes freed). */
    fun purge(entries: List<Entry>): Pair<Int, Long> {
        val gone = entries.filter { deleteForever(it) }
        return gone.size to gone.sumOf { it.size }
    }

    fun empty(): Pair<Int, Long> = purge(list())

    fun purgeOlderThan(days: Int): Pair<Int, Long> = purge(list().filter { now() - it.deletedAt > days * Rules.DAY })
}
