package com.purge.mobile

import android.graphics.Bitmap
import android.media.ThumbnailUtils
import android.util.Size
import java.io.File

data class Photo(val path: String, val size: Long, val modified: Long)

/** Pure JVM part: hashing math and grouping, no android.* (unit-tested). */
object SimilarPhotos {
    const val WINDOW_MS = 2 * 60_000L // burst shots are taken within minutes of each other
    const val MAX_DISTANCE = 10 // of 64 bits

    private val EXT = setOf("jpg", "jpeg", "png", "webp", "heic")
    fun isPhoto(name: String) = name.substringAfterLast('.', "").lowercase() in EXT

    /** dHash: [gray] is a 9-wide, 8-high grid (72 values, row-major); one bit per "left pixel brighter than right". */
    fun dHash(gray: IntArray): Long {
        var h = 0L
        for (y in 0 until 8) for (x in 0 until 8) {
            h = (h shl 1) or if (gray[y * 9 + x] > gray[y * 9 + x + 1]) 1L else 0L
        }
        return h
    }

    fun distance(a: Long, b: Long) = java.lang.Long.bitCount(a xor b)

    private fun folder(p: Photo) = p.path.substringBeforeLast('/')

    /** Same folder, each photo within [WINDOW_MS] of the previous one by time. Only these are worth decoding. */
    fun clusters(photos: List<Photo>): List<List<Photo>> =
        photos.groupBy(::folder).values.flatMap { inFolder ->
            val out = mutableListOf<MutableList<Photo>>()
            for (p in inFolder.sortedBy { it.modified }) {
                val last = out.lastOrNull()
                if (last != null && p.modified - last.last().modified <= WINDOW_MS) last += p else out += mutableListOf(p)
            }
            out.filter { it.size > 1 }
        }

    /** In each group of look-alikes the largest file stays (most detail); the rest are listed, pointing at it. */
    fun group(photos: List<Photo>, hashOf: (Photo) -> Long?): List<Item> =
        clusters(photos).flatMap { cluster ->
            val groups = mutableListOf<MutableList<Pair<Photo, Long>>>()
            for (p in cluster) {
                val h = hashOf(p) ?: continue
                // Compare with the group's first photo only, so a slow drift cannot chain unrelated shots.
                val g = groups.firstOrNull { distance(it[0].second, h) <= MAX_DISTANCE }
                if (g != null) g += p to h else groups += mutableListOf(p to h)
            }
            groups.filter { it.size > 1 }.flatMap { g ->
                val keep = g.map { it.first }.maxWith(compareBy<Photo>({ it.size }, { -it.modified }))
                val name = keep.path.substringAfterLast('/')
                g.map { it.first }.filter { it != keep }.map {
                    Item(it.path, it.size, it.modified, Verdict(Category.SIMILAR, Safety.CHECK, "Gần giống $name, ảnh đó được giữ lại"), keep = keep.path)
                }
            }
        }
}

/** Android part: decodes only photos that have a neighbour shot, with hashes cached so rescans are fast. */
class SimilarFinder(cacheDir: File) {
    private val cacheFile = File(cacheDir, "similar-hashes.tsv")

    private fun key(p: Photo) = "${p.path}\t${p.size}\t${p.modified}"

    private fun load(): Map<String, Long> = runCatching {
        cacheFile.readLines().mapNotNull { l ->
            val i = l.lastIndexOf('\t')
            l.substring(i + 1).toLongOrNull()?.let { l.substring(0, i) to it }
        }.toMap()
    }.getOrDefault(emptyMap())

    private fun hash(p: Photo): Long? = runCatching {
        val thumb = ThumbnailUtils.createImageThumbnail(File(p.path), Size(64, 64), null)
        val small = Bitmap.createScaledBitmap(thumb, 9, 8, true)
        val px = IntArray(72).also { small.getPixels(it, 0, 9, 0, 0, 9, 8) }
        SimilarPhotos.dHash(IntArray(72) { i ->
            val c = px[i]
            (299 * (c shr 16 and 0xFF) + 587 * (c shr 8 and 0xFF) + 114 * (c and 0xFF)) / 1000
        })
    }.getOrNull()

    fun find(files: List<File>): List<Item> {
        val photos = files.map { Photo(it.path, it.length(), it.lastModified()) }
        val cached = load()
        val used = LinkedHashMap<String, Long>() // only photos still on disk are written back
        val items = SimilarPhotos.group(photos) { p ->
            (cached[key(p)] ?: hash(p))?.also { used[key(p)] = it }
        }
        runCatching { cacheFile.writeText(used.entries.joinToString("\n") { "${it.key}\t${it.value}" }) }
        return items
    }
}
