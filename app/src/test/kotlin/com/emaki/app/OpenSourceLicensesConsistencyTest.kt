package com.emaki.app

import com.emaki.feature.settings.OpenSourceLicenses
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Guards the About-page license registry against drifting from the runtime Gradle dependencies. */
class OpenSourceLicensesConsistencyTest {
    private fun repoRoot(): File {
        var dir: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
        while (dir != null) {
            if (File(dir, "settings.gradle.kts").isFile && File(dir, "gradle/libs.versions.toml").isFile) {
                return dir
            }
            dir = dir.parentFile
        }
        error("repo root not found from ${System.getProperty("user.dir")}")
    }

    private fun repoFile(relative: String): File {
        val file = File(repoRoot(), relative)
        require(file.exists()) { "missing repo file: $relative" }
        return file
    }

    @Test
    fun licenseRegistryCoversEveryRuntimeCatalogDependency() {
        val catalogKeys = parseCatalogKeys(repoFile("gradle/libs.versions.toml"))
        val runtimeAliases = collectRuntimeAliases()
        val covered = OpenSourceLicenses.allCatalogAliases

        assertTrue("registry aliases missing from catalog: ${covered - catalogKeys}", catalogKeys.containsAll(covered))
        assertTrue(
            "runtime dependencies missing from About license registry: ${runtimeAliases - covered}",
            runtimeAliases.all { it in covered },
        )
        assertTrue("expected runtime dependencies to be discovered", runtimeAliases.size >= 20)
        assertTrue("okhttp must be listed", "okhttp" in runtimeAliases && "okhttp" in covered)
        assertTrue("jsoup must be listed", "jsoup" in runtimeAliases && "jsoup" in covered)
    }

    private fun parseCatalogKeys(toml: File): Set<String> {
        val keys = mutableSetOf<String>()
        var inLibraries = false
        toml.readLines(Charsets.UTF_8).forEach { line ->
            val trimmed = line.trim()
            if (trimmed.startsWith("[")) {
                inLibraries = trimmed == "[libraries]"
                return@forEach
            }
            if (inLibraries && trimmed.isNotEmpty() && !trimmed.startsWith("#") && '=' in trimmed) {
                keys += trimmed.substringBefore('=').trim()
            }
        }
        return keys
    }

    private fun collectRuntimeAliases(): Set<String> {
        val aliases = mutableSetOf<String>()
        val root = repoFile("settings.gradle.kts").parentFile!!
        val moduleBuilds = root.walkTopDown()
            .maxDepth(3)
            .filter { it.isFile && it.name == "build.gradle.kts" }
            .filterNot { it.invariantSeparatorsPath.contains("/build/") }
            .filterNot { it.invariantSeparatorsPath.contains("/build-logic/") }
            .filterNot { it.invariantSeparatorsPath.contains("/core/testing/") }
            // :benchmark is a test-only Macrobenchmark module and never ships in the APK.
            .filterNot { it.invariantSeparatorsPath.contains("/benchmark/") }
            .toList()
        val runtimePattern = Regex("""^\s*(implementation|api)\(\s*(?:platform\()?libs\.([a-z0-9.]+)""")
        moduleBuilds.forEach { file ->
            file.readLines().forEach { line ->
                runtimePattern.find(line)?.let { match ->
                    aliases += match.groupValues[2].replace('.', '-')
                }
            }
        }
        val conventionDir = repoFile("build-logic/convention/src/main/kotlin/com/emaki/buildlogic")
        val conventionPattern = Regex("""add\("implementation".*library\("([a-z0-9-]+)"\)""")
        conventionDir.listFiles()
            ?.filter { it.isFile && it.extension == "kt" }
            ?.forEach { file ->
                file.readLines().forEach { line ->
                    conventionPattern.find(line)?.let { match -> aliases += match.groupValues[1] }
                }
            }
        return aliases
    }
}
