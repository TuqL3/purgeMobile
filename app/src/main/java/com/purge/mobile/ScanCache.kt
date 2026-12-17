package com.purge.mobile

import java.io.File

/** Last scan result on disk (TSV), so Home shows numbers at launch while the real scan refreshes them. Pure JVM. */
object ScanCache {
    private const val HEADER = "purge-scan-cache-1"

    // Tab and newline separate fields and lines, so they are escaped inside values.
    private fun esc(s: String) = buildString { for (c in s) when (c) { '\\' -> append("\\\\"); '\t' -> append("\\t"); '\n' -> append("\\n"); '\r' -> append("\\r"); else -> append(c) } }
    private fun unesc(s: String) = buildString {
        var i = 0
        while (i < s.length) {
            val c = s[i++]
            if (c != '\\' || i >= s.length) { append(c); continue }
            when (val n = s[i++]) { 't' -> append('\t'); 'n' -> append('\n'); 'r' -> append('\r'); else -> append(n) }
        }
    }

    fun serialize(items: List<Item>, sizes: Map<String, Long>): String = buildString {
        append(HEADER).append('\n')
        for (i in items) {
            val v = i.verdict
            append("I\t${esc(i.path)}\t${i.size}\t${i.modified}\t${v.category.name}\t${v.safety.name}\t${esc(v.reason.encode())}\t${esc(i.keep.orEmpty())}\n")
        }
        for ((p, s) in sizes) append("F\t${esc(p)}\t$s\n")
    }

    /** Unknown version or a damaged line is skipped, never an error: the cache is only a hint. */
    fun parse(text: String): Pair<List<Item>, Map<String, Long>> {
        val lines = text.split('\n')
        if (lines.firstOrNull() != HEADER) return emptyList<Item>() to emptyMap()
        val items = mutableListOf<Item>()
        val sizes = HashMap<String, Long>()
        for (line in lines.drop(1)) runCatching {
            val f = line.split('\t')
            when (f[0]) {
                "I" -> items += Item(
                    unesc(f[1]), f[2].toLong(), f[3].toLong(),
                    Verdict(Category.valueOf(f[4]), Safety.valueOf(f[5]), Msg.decode(unesc(f[6]))), unesc(f[7]).ifEmpty { null },
                )
                "F" -> sizes[unesc(f[1])] = f[2].toLong()
            }
        }
        return items to sizes
    }

    /** Only entries still on disk and unchanged in size; deleting re-checks again in [Scanner.delete]. */
    fun stillValid(items: List<Item>): List<Item> =
        items.filter { val f = File(it.path); if (it.size == 0L && f.isDirectory) true else f.isFile && f.length() == it.size }

    fun save(file: File, items: List<Item>, sizes: Map<String, Long>) {
        val tmp = File(file.path + ".tmp")
        tmp.writeText(serialize(items, sizes))
        tmp.renameTo(file) // never leave a half-written cache
    }

    fun load(file: File): Pair<List<Item>, Map<String, Long>> =
        runCatching { parse(file.readText()) }.getOrDefault(emptyList<Item>() to emptyMap())
}
