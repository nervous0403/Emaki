package com.emaki.app

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Scans production Compose sources for hardcoded user-visible copy. The component gallery
 * (`FolioComponentGallery.kt`) is a developer-only catalog that is not reachable from the app
 * and is intentionally excluded.
 */
class HardcodedCopyScanTest {
    private val repoRoot: File = resolveRepoRoot()

    private val literalPatterns = listOf(
        Regex("""\bText\(\s*"([^"]*)""""),
        Regex("""\btext\s*=\s*"([^"]*)""""),
        Regex("""\bcontentDescription\s*=\s*"([^"]*)""""),
    )

    private val allowedLiterals = setOf("", "/", "Aa", "01", "Emaki", "content:", "content: ")

    @Test
    fun productionComposeCodeHasNoHardcodedCopy() {
        val violations = mutableListOf<String>()
        sourceFiles().forEach { file ->
            file.readLines(Charsets.UTF_8).forEachIndexed { index, rawLine ->
                val line = rawLine.substringBefore("//").trim()
                if (line.startsWith("*") || line.startsWith("/*")) return@forEachIndexed
                literalPatterns.forEach { pattern ->
                    pattern.findAll(line).forEach { match ->
                        val literal = match.groupValues[1]
                        val dynamic = '$' in literal
                        if (!dynamic && literal !in allowedLiterals) {
                            violations += "${file.relativeTo(repoRoot).path}:${index + 1}: \"$literal\""
                        }
                    }
                }
            }
        }
        assertEquals(violations.joinToString("\n"), emptyList<String>(), violations)
    }

    private fun sourceFiles(): List<File> {
        val roots = listOf(
            File(repoRoot, "app/src/main/kotlin"),
            File(repoRoot, "download/src/main/kotlin"),
            File(repoRoot, "core/designsystem/src/main/kotlin"),
        ) + File(repoRoot, "feature").listFiles().orEmpty().map { File(it, "src/main/kotlin") }
        return roots.filter { it.isDirectory }.flatMap { root ->
            root.walkTopDown()
                .filter { it.isFile && it.extension == "kt" }
                .filterNot { it.name == "FolioComponentGallery.kt" }
                .toList()
        }
    }

    private fun resolveRepoRoot(): File {
        var dir: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
        while (dir != null) {
            if (File(dir, "settings.gradle.kts").isFile) return dir
            dir = dir.parentFile
        }
        error("repository root not found from ${System.getProperty("user.dir")}")
    }
}
