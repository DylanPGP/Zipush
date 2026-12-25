package com.zipush.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class StringsParityTest {
    private val langs = listOf("values", "values-es", "values-pt", "values-ru")

    private fun text(dir: String): String {
        val f = File("src/main/res/$dir/strings.xml")
        assertTrue("Missing ${f.path} (working dir: ${File(".").absolutePath})", f.exists())
        return f.readText()
    }

    private fun keys(dir: String): Set<String> =
        Regex("<string name=\"([^\"]+)\"").findAll(text(dir)).map { it.groupValues[1] }.toSet()

    private fun formats(s: String): List<String> = Regex("%\\d\\$[sd]").findAll(s).map { it.value }.sorted().toList()

    private fun values(dir: String): Map<String, String> =
        Regex("<string name=\"([^\"]+)\">(.*?)</string>", RegexOption.DOT_MATCHES_ALL).findAll(text(dir)).associate { it.groupValues[1] to it.groupValues[2] }

    @Test fun allLanguagesHaveSameKeys() {
        val en = keys("values")
        for (l in langs.drop(1)) {
            val k = keys(l)
            assertEquals("$l is missing: ${en - k}", emptySet<String>(), en - k)
            assertEquals("$l has extra: ${k - en}", emptySet<String>(), k - en)
        }
    }

    @Test fun placeholdersMatchTheEnglishOnes() {
        val en = values("values")
        for (l in langs.drop(1)) {
            val v = values(l)
            for ((k, s) in en) assertEquals("$l/$k", formats(s), formats(v[k].orEmpty()))
        }
    }

    @Test fun onlyFourLanguagesAreShipped() {
        val dirs = File("src/main/res").listFiles { f -> f.isDirectory && f.name.startsWith("values") }!!.map { it.name }.toSet()
        assertEquals(langs.toSet(), dirs)
    }

    @Test fun everyStringUsedInCodeExists() {
        val defined = keys("values")
        val used = HashSet<String>()
        File("src/main/java").walkTopDown().filter { it.extension == "kt" }.forEach { f ->
            Regex("R\\.string\\.([A-Za-z0-9_]+)").findAll(f.readText()).forEach { used += it.groupValues[1] }
        }
        File("src/main/res").walkTopDown().filter { it.extension == "xml" && !it.path.contains("values") }.forEach { f ->
            Regex("@string/([A-Za-z0-9_]+)").findAll(f.readText()).forEach { used += it.groupValues[1] }
        }
        used += Regex("@string/([A-Za-z0-9_]+)").findAll(File("src/main/AndroidManifest.xml").readText()).map { it.groupValues[1] }
        assertEquals("Used but not defined: ${used - defined}", emptySet<String>(), used - defined)
    }
}
