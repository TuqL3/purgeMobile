package com.purge.mobile

import java.io.File
import java.nio.file.Files
import java.nio.file.LinkOption

/** Move, copy, rename and new folder for the folder map. Plain JVM so the rules are unit-tested. */
class FileOps(private val roots: List<File>) {

    data class Outcome(val done: Int, val failed: Int, val bytes: Long)

    private fun rootOf(f: File): File? {
        val p = f.canonicalPath
        return roots.firstOrNull { p == it.canonicalPath || p.startsWith(it.canonicalPath + "/") }
    }

    private fun isDir(f: File) = Files.isDirectory(f.toPath(), LinkOption.NOFOLLOW_LINKS)

    /** A folder things can be put into: inside a storage volume and reachable by the scanner. */
    fun canReceive(dir: File): Boolean {
        val root = rootOf(dir) ?: return false
        if (!dir.isDirectory) return false
        val rel = dir.canonicalPath.removePrefix(root.canonicalPath).trimStart('/')
        if (rel.isEmpty()) return true
        val parts = rel.split('/')
        return (1..parts.size).all { Rules.canEnter(parts.subList(0, it).joinToString("/")) }
    }

    /** [name] in [dir], or "name (1).ext", "name (2).ext"… when taken. */
    fun freeName(dir: File, name: String): File {
        var f = File(dir, name)
        if (!Files.exists(f.toPath(), LinkOption.NOFOLLOW_LINKS)) return f
        val dot = name.lastIndexOf('.').takeIf { it > 0 } ?: name.length
        val base = name.substring(0, dot)
        val ext = name.substring(dot)
        var i = 1
        while (Files.exists(f.toPath(), LinkOption.NOFOLLOW_LINKS)) f = File(dir, "$base (${i++})$ext")
        return f
    }

    /** Null when [name] is usable as a file name, else why not (shown to the user). */
    fun nameProblem(name: String): String? = when {
        name.isBlank() -> "Tên không được để trống"
        name == "." || name == ".." -> "Tên không hợp lệ"
        '/' in name || '\u0000' in name -> "Tên không được chứa dấu /"
        name.toByteArray().size > 255 -> "Tên quá dài"
        else -> null
    }

    /** Bytes of regular files under [f], symlinks not followed. */
    fun sizeOf(f: File): Long =
        if (isDir(f)) f.listFiles().orEmpty().sumOf { sizeOf(it) }
        else if (Files.isSymbolicLink(f.toPath())) 0 else f.length()

    /**
     * Copies or moves [sources] into [dest]. A name already taken gets " (1)". A folder never goes into
     * itself. A move inside one volume is a rename; across volumes it copies, then deletes the source only
     * once every byte is copied. [moved] gets each source, where it landed and its bytes. [progress] gets bytes
     * done and total.
     */
    fun transfer(
        sources: List<File>, dest: File, move: Boolean,
        moved: (File, File, Long) -> Unit = { _, _, _ -> },
        progress: (Long, Long) -> Unit = { _, _ -> },
    ): Outcome {
        if (!canReceive(dest)) return Outcome(0, sources.size, 0)
        val total = sources.sumOf { sizeOf(it) }
        var copied = 0L
        var done = 0
        var bytes = 0L
        val destPath = dest.canonicalPath
        for (src in sources) {
            val root = rootOf(src)
            val srcPath = runCatching { src.canonicalPath }.getOrNull()
            val ok = root != null && srcPath != null && Rules.canPick(root, src) &&
                destPath != srcPath && !destPath.startsWith("$srcPath/") &&
                !(move && src.parentFile?.canonicalPath == destPath) // moving to where it already is
            if (!ok) continue
            val size = sizeOf(src)
            val target = freeName(dest, src.name)
            val success = if (move && src.renameTo(target)) {
                copied += size
                progress(copied, total)
                true
            } else {
                val whole = copyTree(src, target) { n -> copied += n; progress(copied, total) }
                if (!whole) deleteTree(target) // no half copies left behind
                whole && (!move || deleteTree(src))
            }
            if (success) {
                done++
                bytes += size
                moved(src, target, size)
            }
        }
        return Outcome(done, sources.size - done, bytes)
    }

    private fun copyTree(src: File, target: File, copied: (Long) -> Unit): Boolean {
        val p = src.toPath()
        return when {
            Files.isSymbolicLink(p) -> true // links are not copied
            isDir(src) -> target.mkdirs() && src.listFiles().orEmpty().all { copyTree(it, File(target, it.name), copied) }
            else -> runCatching {
                src.inputStream().use { input ->
                    target.outputStream().use { out ->
                        val buf = ByteArray(256 * 1024)
                        while (true) {
                            val n = input.read(buf)
                            if (n < 0) break
                            out.write(buf, 0, n)
                            copied(n.toLong())
                        }
                    }
                }
                target.setLastModified(src.lastModified())
                true
            }.getOrDefault(false)
        }
    }

    internal fun deleteTree(f: File): Boolean {
        if (isDir(f)) f.listFiles()?.forEach { deleteTree(it) }
        return f.delete() || !Files.exists(f.toPath(), LinkOption.NOFOLLOW_LINKS)
    }

    /** Renames [f] in place. Returns the new file, or an error to show. */
    fun rename(f: File, newName: String): Result<File> {
        val name = newName.trim()
        nameProblem(name)?.let { return Result.failure(IllegalArgumentException(it)) }
        val root = rootOf(f) ?: return Result.failure(IllegalArgumentException("Không đổi tên được mục này"))
        if (!Rules.canPick(root, f)) return Result.failure(IllegalArgumentException("Mục này được bảo vệ"))
        val target = File(f.parentFile, name)
        if (target.name == f.name) return Result.success(f)
        // Same name in another case is allowed: on case-insensitive storage it is the file itself.
        if (target.exists() && !target.name.equals(f.name, ignoreCase = true)) {
            return Result.failure(IllegalArgumentException("Đã có mục tên này"))
        }
        return if (f.renameTo(target)) Result.success(target) else Result.failure(IllegalStateException("Không đổi tên được"))
    }

    /** Creates folder [name] in [parent]. Returns it, or an error to show. */
    fun newFolder(parent: File, name: String): Result<File> {
        val n = name.trim()
        nameProblem(n)?.let { return Result.failure(IllegalArgumentException(it)) }
        if (!canReceive(parent)) return Result.failure(IllegalArgumentException("Không tạo được thư mục ở đây"))
        val dir = File(parent, n)
        if (dir.exists()) return Result.failure(IllegalArgumentException("Đã có mục tên này"))
        return if (dir.mkdir()) Result.success(dir) else Result.failure(IllegalStateException("Không tạo được thư mục"))
    }
}
