package com.purge.mobile

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Vietnamese (default) and English must define the same strings, and every Msg key written in code must exist. */
class LocalizationTest {
    private val res = File("src/main/res")
    private val nameRe = Regex("""<(?:string|plurals)\s+name="([^"]+)"([^>]*)>""")

    private fun names(dir: String): Set<String> =
        File(res, dir).listFiles { f -> f.name.startsWith("strings") && f.extension == "xml" }!!.flatMap { f ->
            nameRe.findAll(f.readText()).filter { "translatable=\"false\"" !in it.groupValues[2] }.map { it.groupValues[1] }.toList()
        }.toSet()

    @Test
    fun englishMatchesVietnamese() {
        val vi = names("values")
        val en = names("values-en")
        assertEquals("missing in English", emptySet<String>(), vi - en)
        assertEquals("extra in English", emptySet<String>(), en - vi)
    }

    @Test
    fun everyMsgKeyAndEnumNameHasText() {
        val vi = names("values")
        val enumKeys = Category.entries.flatMap { listOf("cat_$it", "cat_${it}_blurb") } + Safety.entries.flatMap { listOf("safety_$it", "safety_${it}_explain") }
        assertEquals(emptyList<String>(), enumKeys.filter { it !in vi })
        val used = File("src/main/java").walkTopDown().filter { it.extension == "kt" }
            .flatMap { Regex("""\bMsg\("([A-Za-z0-9_]+)"""").findAll(it.readText()).map { m -> m.groupValues[1] } }.toSet()
        assertTrue(used.size > 10)
        assertEquals(emptyList<String>(), used.filter { it !in vi }.sorted())
    }

    @Test
    fun noLiteralDoublePercent() {
        // "%%" only turns into "%" when the string is formatted with arguments; without any it shows as "%%".
        for (dir in listOf("values", "values-en")) {
            Regex("<string name=\"([^\"]+)\"([^>]*)>([^<]*)</string>").findAll(File(res, "$dir/strings.xml").readText()).forEach { m ->
                val (name, attrs, text) = m.destructured
                if ("%%" in text) assertTrue("$dir/$name shows %% literally", Regex("%\\d+\\$").containsMatchIn(text) && "formatted=\"false\"" !in attrs)
            }
        }
    }
}
