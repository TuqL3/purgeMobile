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
                    Item(it.path, it.size, it.modified, Verdict(Category.SIMILAR, Safety.CHECK, Msg("reason_similar", name)), keep = keep.path)
                }
            }
        }
}

/** Pure JVM blur test on a small grayscale grid (unit-tested). */
object Blur {
    // shortcut: fixed global thresholds tuned for ~256px grids, deliberately low so only clearly soft or flat frames
    // are flagged. A genuinely smooth shot (clear sky, plain wall, night) can still trip them; it is only ever listed
    // as "Review first". Upgrade to per-image relative sharpness if users report misses.
    // Measured on the emulator through ThumbnailUtils: sharp photos ~3000, a heavily blurred one 54. Desktop
    // decoders score lower; calibrate against the phone, not against a PC.
    const val MIN_LAPLACIAN_VAR = 100.0
    const val MIN_STDDEV = 6.0 // of 0..255 gray: pocket / lens-covered / black frames
    const val MIN_BYTES = 20L * 1024 // tiny files are stickers and thumbnails, not photos

    /** (variance of the 4-neighbour Laplacian over interior pixels, stddev of gray). [gray] is [w]x[h], row-major. */
    fun stats(gray: IntArray, w: Int, h: Int): Pair<Double, Double> {
        val mean = gray.average()
        val std = Math.sqrt(gray.sumOf { (it - mean) * (it - mean) } / gray.size)
        if (w < 3 || h < 3) return 0.0 to std
        var sum = 0.0
        var sq = 0.0
        for (y in 1 until h - 1) for (x in 1 until w - 1) {
            val i = y * w + x
            val l = (4 * gray[i] - gray[i - 1] - gray[i + 1] - gray[i - w] - gray[i + w]).toDouble()
            sum += l
            sq += l * l
        }
        val n = (w - 2) * (h - 2)
        return (sq / n - (sum / n) * (sum / n)) to std
    }

    fun isBlurry(lapVar: Double, std: Double) = lapVar < MIN_LAPLACIAN_VAR || std < MIN_STDDEV
    fun reason(std: Double) = Msg(if (std < MIN_STDDEV) "reason_blur_flat" else "reason_blur_soft")
}

/**
 * Android part: decodes photos at reduced size and caches the results (path+size+mtime) in one file, so rescans
 * are fast. Cache line: path, size, mtime, dHash, laplacian variance, stddev ("-" = not computed yet).
 */
class SimilarFinder(cacheDir: File) {
    private class Entry(var hash: Long? = null, var lap: Double? = null, var std: Double? = null)

    private val cacheFile = File(cacheDir, "similar-hashes.tsv")
    private val cache = load()
    private val used = HashSet<String>() // only photos still on disk are written back

    private fun key(p: Photo) = "${p.path}\t${p.size}\t${p.modified}"

    private fun load(): MutableMap<String, Entry> = runCatching {
        cacheFile.readLines().mapNotNull { l ->
            val f = l.split('\t')
            // Old lines (path, size, mtime, hash) stay readable: the blur fields are just missing.
            if (f.size < 4) null else f.take(3).joinToString("\t") to Entry(f[3].toLongOrNull(), f.getOrNull(4)?.toDoubleOrNull(), f.getOrNull(5)?.toDoubleOrNull())
        }.toMap(HashMap())
    }.getOrDefault(HashMap())

    private fun save() {
        fun v(x: Any?) = x?.toString() ?: "-"
        runCatching { cacheFile.writeText(cache.filterKeys { it in used }.entries.joinToString("\n") { (k, e) -> "$k\t${v(e.hash)}\t${v(e.lap)}\t${v(e.std)}" }) }
    }

    private fun gray(c: Int) = (299 * (c shr 16 and 0xFF) + 587 * (c shr 8 and 0xFF) + 114 * (c and 0xFF)) / 1000

    private fun hash(p: Photo): Long? = runCatching {
        val thumb = ThumbnailUtils.createImageThumbnail(File(p.path), Size(64, 64), null)
        val small = Bitmap.createScaledBitmap(thumb, 9, 8, true)
        val px = IntArray(72).also { small.getPixels(it, 0, 9, 0, 0, 9, 8) }
        SimilarPhotos.dHash(IntArray(72) { gray(px[it]) })
    }.getOrNull()

    private fun blur(p: Photo): Pair<Double, Double>? = runCatching {
        val bmp = ThumbnailUtils.createImageThumbnail(File(p.path), Size(256, 256), null)
        val px = IntArray(bmp.width * bmp.height).also { bmp.getPixels(it, 0, bmp.width, 0, 0, bmp.width, bmp.height) }
        Blur.stats(IntArray(px.size) { gray(px[it]) }, bmp.width, bmp.height)
    }.getOrNull()

    fun find(files: List<File>): List<Item> {
        val photos = files.map { Photo(it.path, it.length(), it.lastModified()) }
        val items = SimilarPhotos.group(photos) { p ->
            val e = cache.getOrPut(key(p)) { Entry() }
            (e.hash ?: hash(p)?.also { e.hash = it })?.also { used += key(p) }
        }
        save()
        return items
    }

    fun findBlurry(files: List<File>): List<Item> {
        val items = files.filter { it.length() >= Blur.MIN_BYTES }.mapNotNull { f ->
            val p = Photo(f.path, f.length(), f.lastModified())
            val e = cache.getOrPut(key(p)) { Entry() }
            if (e.lap == null || e.std == null) blur(p)?.let { e.lap = it.first; e.std = it.second }
            used += key(p)
            val (lap, std) = e.lap?.let { it to e.std!! } ?: return@mapNotNull null
            if (Blur.isBlurry(lap, std)) Item(p.path, p.size, p.modified, Verdict(Category.BLURRY, Safety.CHECK, Blur.reason(std))) else null
        }
        save()
        return items
    }
}
