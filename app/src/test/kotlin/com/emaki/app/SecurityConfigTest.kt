package com.emaki.app

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Document
import org.w3c.dom.Element
import org.w3c.dom.Node

/**
 * Guards the E8-03 security baseline: backup disabled, cleartext blocked, exported components
 * limited to the launcher activity, network security config pinned to system CAs, backup rules
 * excluding every data domain, and production code free of WebView bridges / SSL bypasses.
 */
class SecurityConfigTest {
    private val repoRoot: File = resolveRepoRoot()

    @Test
    fun appManifestDisablesBackupAndCleartextAndPinsNetworkConfig() {
        val app = parseXml(File(repoRoot, "app/src/main/AndroidManifest.xml")).documentElement
        val application = app.childElements("application").single()
        assertEquals("false", application.attr("android:allowBackup"))
        assertEquals("false", application.attr("android:usesCleartextTraffic"))
        assertEquals("@xml/network_security_config", application.attr("android:networkSecurityConfig"))
        assertEquals("@xml/backup_rules", application.attr("android:fullBackupContent"))
        assertEquals("@xml/data_extraction_rules", application.attr("android:dataExtractionRules"))
        val declaredPermissions = manifestFiles()
            .flatMap { parseXml(it).documentElement.childElements("uses-permission") }
            .mapNotNull { it.attr("android:name") }
            .toSet()
        assertTrue(
            "unexpected permission requested: ${declaredPermissions - ALLOWED_PERMISSIONS}",
            declaredPermissions.all { it in ALLOWED_PERMISSIONS },
        )
    }

    @Test
    fun mainActivityUsesSingleTopSoHotDeepLinksReachOnNewIntent() {
        val app = parseXml(File(repoRoot, "app/src/main/AndroidManifest.xml")).documentElement
        val activity = app.childElements("application").single().childElements("activity").single()
        assertEquals(".MainActivity", activity.attr("android:name"))
        assertEquals("singleTop", activity.attr("android:launchMode"))
    }

    @Test
    fun networkSecurityConfigRejectsCleartextAndTrustsOnlySystemCas() {
        val config = parseXml(
            File(repoRoot, "app/src/main/res/xml/network_security_config.xml"),
        ).documentElement
        val base = config.childElements("base-config").single()
        assertEquals("false", base.getAttribute("cleartextTrafficPermitted"))
        val anchors = base.childElements("trust-anchors").single().childElements("certificates")
        assertEquals(listOf("system"), anchors.map { it.getAttribute("src") })
        assertTrue(config.childElements("domain-config").isEmpty())
        assertTrue(config.childElements("debug-overrides").isEmpty())
    }

    @Test
    fun onlyLauncherActivityIsExportedAcrossAllModules() {
        val exported = mutableListOf<String>()
        manifestFiles().forEach { file ->
            val root = parseXml(file).documentElement
            root.childElements("application")
                .flatMap { it.childElements() }
                .filter { it.attr("android:exported") == "true" }
                .forEach { component ->
                    exported += "${file.relativeTo(repoRoot).invariantSeparatorsPath}:${component.tagName}:${component.attr("android:name")}"
                }
        }
        assertEquals(
            listOf("app/src/main/AndroidManifest.xml:activity:.MainActivity"),
            exported,
        )
    }

    @Test
    fun backupAndTransferRulesExcludeEveryDataDomain() {
        listOf(
            "app/src/main/res/xml/backup_rules.xml",
            "app/src/main/res/xml/data_extraction_rules.xml",
        ).forEach { path ->
            val root = parseXml(File(repoRoot, path)).documentElement
            val excludes = buildList {
                addAll(root.childElements("exclude"))
                root.childElements("cloud-backup").forEach { addAll(it.childElements("exclude")) }
                root.childElements("device-transfer").forEach { addAll(it.childElements("exclude")) }
            }
            val domains = excludes.map { it.getAttribute("domain") }.toSet()
            assertEquals(
                "missing excluded domains in $path",
                setOf("root", "file", "database", "sharedpref", "external"),
                domains,
            )
        }
    }

    @Test
    fun productionWebViewCodeNeverAddsJavascriptBridgesOrAcceptsSslErrors() {
        val banned = listOf(
            Regex("""addJavascriptInterface\s*\("""),
            Regex("""handler\??\.proceed\s*\("""),
            Regex("""setWebContentsDebuggingEnabled\s*\(\s*true\s*\)"""),
            Regex("""setAllowFileAccessFromFileURLs\s*\(\s*true\s*\)"""),
            Regex("""setAllowUniversalAccessFromFileURLs\s*\(\s*true\s*\)"""),
            Regex("""usesCleartextTraffic\s*=\s*"true""""),
        )
        val violations = productionSources().flatMap { file ->
            file.readLines(Charsets.UTF_8).mapIndexedNotNull { index, line ->
                val code = line.substringBefore("//")
                if (banned.any { it.containsMatchIn(code) }) {
                    "${file.relativeTo(repoRoot).invariantSeparatorsPath}:${index + 1}"
                } else {
                    null
                }
            }
        }
        assertEquals(violations.joinToString("\n"), emptyList<String>(), violations)
    }

    private fun manifestFiles(): List<File> = repoRoot.walkTopDown()
        .filter { it.isFile && it.name == "AndroidManifest.xml" }
        .filterNot { it.invariantSeparatorsPath.contains("/build/") }
        .filter { it.invariantSeparatorsPath.contains("/src/main/") }
        .toList()

    private fun productionSources(): List<File> = repoRoot.walkTopDown()
        .filter { it.isFile && it.extension == "kt" }
        .filterNot { it.invariantSeparatorsPath.contains("/build/") }
        .filter { it.invariantSeparatorsPath.contains("/src/main/kotlin/") }
        .toList()

    private fun parseXml(file: File): Document {
        require(file.isFile) { "missing ${file.path}" }
        return DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file)
    }

    private fun Element.childElements(tag: String? = null): List<Element> = buildList {
        var node: Node? = firstChild
        while (node != null) {
            if (node is Element && (tag == null || node.tagName == tag)) add(node)
            node = node.nextSibling
        }
    }

    private fun Element.attr(qualifiedName: String): String? =
        getAttribute(qualifiedName).takeIf { it.isNotEmpty() }

    private fun resolveRepoRoot(): File {
        var dir: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
        while (dir != null) {
            if (File(dir, "settings.gradle.kts").isFile && File(dir, "gradle/libs.versions.toml").isFile) {
                return dir
            }
            dir = dir.parentFile
        }
        error("repository root not found from ${System.getProperty("user.dir")}")
    }

    private companion object {
        val ALLOWED_PERMISSIONS = setOf(
            "android.permission.INTERNET",
            "android.permission.ACCESS_NETWORK_STATE",
            "android.permission.FOREGROUND_SERVICE",
            "android.permission.FOREGROUND_SERVICE_DATA_SYNC",
            "android.permission.POST_NOTIFICATIONS",
            "android.permission.WAKE_LOCK",
        )
    }
}
