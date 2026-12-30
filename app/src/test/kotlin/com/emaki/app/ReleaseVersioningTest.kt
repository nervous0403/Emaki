package com.emaki.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.Properties

/**
 * E8-04: guards the single-source release version, the tag-triggered release workflow and the
 * README / plan doc drift guards. Mirrors tools/release/verify_version.sh.
 */
class ReleaseVersioningTest {
    private val root: File = generateSequence(File(System.getProperty("user.dir").orEmpty()).absoluteFile) {
        it.parentFile
    }.firstOrNull { File(it, "version.properties").isFile }
        ?: error("version.properties not found walking up from ${System.getProperty("user.dir")}")

    private val properties = Properties().apply {
        File(root, "version.properties").inputStream().use { load(it) }
    }
    private val versionName = properties.getProperty("versionName").orEmpty().trim()
    private val versionCode = properties.getProperty("versionCode").orEmpty().trim().toInt()

    private val versionPattern = Regex("""^(\d+)\.(\d+)\.(\d+)(-rc\.([1-8]))?$""")

    @Test
    fun versionNameFollowsSemverWithOptionalRcSuffix() {
        assertTrue("versionName '$versionName' must be MAJOR.MINOR.PATCH or MAJOR.MINOR.PATCH-rc.N (N=1..8)", versionPattern.matches(versionName))
    }

    @Test
    fun versionCodeFollowsMonotonicFormula() {
        val match = requireNotNull(versionPattern.matchEntire(versionName)) { "invalid versionName: $versionName" }
        val major = match.groupValues[1].toInt()
        val minor = match.groupValues[2].toInt()
        val patch = match.groupValues[3].toInt()
        val suffix = if (match.groupValues[5].isEmpty()) 9 else match.groupValues[5].toInt()
        val expected = major * 1_000_000 + minor * 1_000 + patch * 10 + suffix
        assertEquals(
            "versionCode must equal MAJOR*1_000_000 + MINOR*1_000 + PATCH*10 + (rcN or 9 for final)",
            expected,
            versionCode,
        )
        assertTrue("versionCode must fit Android's range", versionCode in 1..2_100_000_000)
    }

    @Test
    fun buildConfigUsesVersionProperties() {
        assertEquals(versionName, BuildConfig.VERSION_NAME)
        assertEquals(versionCode, BuildConfig.VERSION_CODE)
    }

    @Test
    fun releaseWorkflowIsTagTriggeredAndSignsWithSecrets() {
        val workflowFile = File(root, ".github/workflows/release.yml")
        assertTrue("release workflow missing", workflowFile.isFile)
        val workflow = workflowFile.readText()
        assertTrue(workflow.contains("tags:"))
        assertTrue(workflow.contains("'v*'"))
        assertTrue(workflow.contains("EMAKI_RELEASE_KEYSTORE_BASE64"))
        assertTrue(workflow.contains("EMAKI_RELEASE_KEY_ALIAS"))
        assertTrue(workflow.contains("assembleRelease"))
        assertTrue(workflow.contains("apksigner"))
        assertTrue(workflow.contains("sha256sum"))
        assertTrue(workflow.contains("gh release create"))
        val script = File(root, "tools/release/verify_version.sh")
        assertTrue("version verification script missing", script.isFile)
        assertTrue(script.readText().contains("versionCode"))
    }

    @Test
    fun signingMaterialIsGitIgnored() {
        val ignore = File(root, ".gitignore").readText()
        assertTrue(ignore.contains("keystore.properties"))
        assertTrue(ignore.contains("*.keystore"))
        assertTrue(ignore.contains("*.p12"))
        assertTrue(ignore.contains("*.jks"))
    }

    @Test
    fun ciAndReleaseWorkflowsRunInstrumentedTestsOnEmulator() {
        val ci = File(root, ".github/workflows/ci.yml").readText()
        assertTrue("ci.yml must run on a nightly schedule", ci.contains("schedule:"))
        assertTrue("ci.yml must define the instrumented job", ci.contains("instrumented:"))
        assertTrue("ci.yml must use the emulator runner", ci.contains("android-emulator-runner"))
        assertTrue("ci.yml must run connectedDebugAndroidTest", ci.contains("connectedDebugAndroidTest"))
        assertTrue("ci.yml must self-check release tooling", ci.contains("Release tooling self-check"))
        assertTrue("ci.yml must compile instrumented tests", ci.contains("compileDebugAndroidTestKotlin"))
        val release = File(root, ".github/workflows/release.yml").readText()
        assertTrue("release.yml must run instrumented tests before publishing", release.contains("instrumented:"))
        assertTrue("release.yml must gate release on verify + instrumented", release.contains("needs: [verify, instrumented]"))
        assertTrue("release.yml must use the emulator runner", release.contains("android-emulator-runner"))
    }

    @Test
    fun readmeBaselineCountsMatchScreenshotBaselines() {
        val screenshotsDir = File(root, "app/src/test/screenshots")
        val actual = screenshotsDir.listFiles { file -> file.isFile && file.extension == "png" }?.size ?: 0
        assertTrue("expected checked-in screenshot baselines", actual > 0)
        val readme = File(root, "README.md").readText()
        val readmeCounts = Regex("""基线共\s*(\d+)\s*张""").findAll(readme)
            .map { it.groupValues[1].toInt() }
            .toList()
        assertTrue("README.md must state the baseline count as 基线共 N 张", readmeCounts.isNotEmpty())
        readmeCounts.forEach { count ->
            assertEquals(
                "README.md baseline count must match app/src/test/screenshots ($actual PNG files)",
                actual,
                count,
            )
        }
        val screenshotsReadme = File(root, "app/src/test/screenshots/README.md").readText()
        val docCount = Regex("""当前\s*(\d+)\s*张""").find(screenshotsReadme)?.groupValues?.get(1)?.toInt()
        assertEquals(
            "app/src/test/screenshots/README.md must state the actual baseline count ($actual)",
            actual,
            docCount,
        )
    }

    @Test
    fun readmeStatusAndPlanDocsReferenceCurrentVersion() {
        val readme = File(root, "README.md").readText()
        val statusLine = readme.lineSequence().firstOrNull { it.contains("当前状态") }
            ?: error("README.md must contain a 当前状态 line")
        assertTrue("README 当前状态 must mention $versionName", statusLine.contains(versionName))
        val planReadme = File(root, "docs/plan/README.md").readText()
        assertTrue("docs/plan/README.md must mention current version $versionName", planReadme.contains(versionName))
    }
}
