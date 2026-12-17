package com.purge.mobile

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File
import java.nio.file.Files

class FolderSearchTest {
    @Test
    fun searchFoldsDiacriticsSkipsLockedAndCaps() {
        val root = Files.createTempDirectory("s").toFile()
        File(root, "Ảnh Đẹp").mkdirs()
        File(root, "Ảnh Đẹp/b.txt").writeText("x")
        File(root, "locked/anh-secret.txt").apply { parentFile!!.mkdirs(); writeText("x") }
        File(root, "many").mkdirs()
        repeat(5) { File(root, "many/anh$it").writeText("x") }

        val names = searchTree(root, " anh ", { it.name != "locked" }).map { it.name }
        assertEquals(setOf("Ảnh Đẹp", "anh0", "anh1", "anh2", "anh3", "anh4"), names.toSet())
        assertEquals(listOf("Ảnh Đẹp"), searchTree(root, "ANH ĐẸP", { true }).map { it.name })
        assertEquals(2, searchTree(root, "anh", { true }, limit = 2).size)
        assertEquals(emptyList<File>(), searchTree(root, "  ", { true }))
        File(root, "Báo_cáo-năm.txt").writeText("x")
        assertEquals(listOf("Báo_cáo-năm.txt"), searchTree(root, "bao cao nam", { true }).map { it.name })
    }
}
