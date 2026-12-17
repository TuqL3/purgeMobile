package com.purge.mobile

import java.io.File

/** Cleaning history: one line per finished delete, trash or purge, in a small file in the app's private storage. */
class History(private val file: File) {
    /** [freed] is false for a move into the trash: that space is freed only when the trash lets go of it. */
    data class Record(val time: Long, val kind: String, val count: Int, val bytes: Long, val freed: Boolean)

    companion object {
        const val DELETED = "Xóa vĩnh viễn"
        const val TRASHED = "Chuyển vào thùng rác"
        const val PURGED = "Xóa khỏi thùng rác"
        const val AUTO_PURGED = "Thùng rác tự dọn sau ${Trash.KEEP_DAYS} ngày"
    }

    /** Records nothing for an operation that removed nothing. */
    fun add(kind: String, count: Int, bytes: Long, freed: Boolean, time: Long = System.currentTimeMillis()) {
        if (count > 0) file.appendText("$time\t$count\t$bytes\t${if (freed) 1 else 0}\t$kind\n")
    }

    /** Newest first. */
    fun list(): List<Record> {
        if (!file.isFile) return emptyList()
        return file.readLines().mapNotNull { line ->
            val p = line.split('\t', limit = 5)
            if (p.size < 5) return@mapNotNull null
            Record(p[0].toLongOrNull() ?: return@mapNotNull null, p[4], p[1].toIntOrNull() ?: 0, p[2].toLongOrNull() ?: 0, p[3] == "1")
        }.asReversed()
    }
}
