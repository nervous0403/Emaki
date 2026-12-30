package com.emaki.app

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Guards the E8-02 i18n contract: every module's default strings have complete English and
 * Traditional Chinese counterparts with identical keys and format placeholders.
 */
class LocaleResourcesParityTest {
    private val repoRoot: File = resolveRepoRoot()

    @Test
    fun everyModuleHasEnglishAndTraditionalChineseStringsWithMatchingKeys() {
        val modules = stringModules()
        assertTrue("expected multiple modules with strings.xml", modules.size >= 8)
        val problems = mutableListOf<String>()
        modules.forEach { moduleDir ->
            val defaultFile = File(moduleDir, "values/strings.xml")
            val defaultStrings = parseStrings(defaultFile)
            listOf("en", "zh-rTW").forEach { locale ->
                val localized = File(moduleDir, "values-$locale/strings.xml")
                if (!localized.isFile) {
                    problems += "${moduleDir.name}${File.separator}values-$locale/strings.xml is missing"
                    return@forEach
                }
                val localizedStrings = parseStrings(localized)
                val missing = defaultStrings.keys - localizedStrings.keys
                val extra = localizedStrings.keys - defaultStrings.keys
                if (missing.isNotEmpty()) problems += "${moduleDir.name} [$locale] missing keys: ${missing.sorted()}"
                if (extra.isNotEmpty()) problems += "${moduleDir.name} [$locale] unknown keys: ${extra.sorted()}"
                defaultStrings.keys.intersect(localizedStrings.keys).forEach { key ->
                    val expected = placeholders(defaultStrings.getValue(key))
                    val actual = placeholders(localizedStrings.getValue(key))
                    if (expected != actual) {
                        problems += "${moduleDir.name} [$locale] $key placeholders $actual != $expected"
                    }
                    if (localizedStrings.getValue(key).isBlank()) {
                        problems += "${moduleDir.name} [$locale] $key is blank"
                    }
                }
            }
        }
        assertEquals(problems.joinToString("\n"), emptyList<String>(), problems)
    }

    private fun stringModules(): List<File> {
        val modules = mutableListOf<File>()
        val candidates = listOf(
            File(repoRoot, "app/src/main/res"),
            File(repoRoot, "core/designsystem/src/main/res"),
            File(repoRoot, "download/src/main/res"),
        ) + File(repoRoot, "feature").listFiles().orEmpty().map { File(it, "src/main/res") }
        candidates.filter { File(it, "values/strings.xml").isFile }.forEach { modules += it }
        return modules
    }

    private fun parseStrings(file: File): Map<String, String> {
        val document = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file)
        val nodes = document.getElementsByTagName("string")
        val result = LinkedHashMap<String, String>()
        for (index in 0 until nodes.length) {
            val element = nodes.item(index) as org.w3c.dom.Element
            result[element.getAttribute("name")] = element.textContent
        }
        return result
    }

    private fun placeholders(text: String): List<String> =
        Regex("""%%|%(\d+\$)?[-#+ 0,(]*\d*(\.\d+)?[a-zA-Z]""").findAll(text).map { it.value }.sorted().toList()

    private fun resolveRepoRoot(): File {
        var dir: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
        while (dir != null) {
            if (File(dir, "settings.gradle.kts").isFile) return dir
            dir = dir.parentFile
        }
        error("repository root not found from ${System.getProperty("user.dir")}")
    }
}
