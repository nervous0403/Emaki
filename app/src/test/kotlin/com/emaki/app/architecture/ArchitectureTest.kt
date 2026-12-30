package com.emaki.app.architecture

import com.emaki.app.architecture.ArchitectureRules.isIn
import com.lemonappdev.konsist.api.Konsist
import org.junit.Assert.assertTrue
import org.junit.Test

class ArchitectureTest {
    private val productionFiles: List<SourceFileInfo> by lazy {
        Konsist.scopeFromProduction().files.mapNotNull { file ->
            val packageName = file.packagee?.name ?: return@mapNotNull null
            SourceFileInfo(
                packageName = packageName,
                imports = file.imports.map { it.name },
                text = file.text,
            )
        }
    }

    @Test
    fun productionScopeCoversAllLayers() {
        val packages = productionFiles.map { it.packageName }
        assertTrue(
            "Konsist production scope is missing domain sources",
            packages.any { it.isIn("com.emaki.domain") },
        )
        assertTrue(
            "Konsist production scope is missing feature sources",
            packages.any { it.isIn("com.emaki.feature") },
        )
        assertTrue(
            "Konsist production scope is missing data sources",
            packages.any { it.isIn("com.emaki.data") },
        )
        assertTrue(
            "Konsist production scope is missing core sources",
            packages.any { it.isIn("com.emaki.core") },
        )
    }

    @Test
    fun featureModulesDoNotDependOnForbiddenModulesOrOtherFeatures() {
        val violations = productionFiles
            .filter { it.packageName.isIn("com.emaki.feature") }
            .flatMap { file ->
                ArchitectureRules.featureViolations(file).map { "${file.packageName} -> $it" }
            }
        assertTrue("Forbidden feature dependencies: $violations", violations.isEmpty())
    }

    @Test
    fun domainDoesNotDependOnAndroidOrOtherModules() {
        val violations = productionFiles
            .filter { it.packageName.isIn("com.emaki.domain") }
            .flatMap { file ->
                ArchitectureRules.domainViolations(file).map { "${file.packageName} -> $it" }
            }
        assertTrue("Forbidden domain dependencies: $violations", violations.isEmpty())
    }

    @Test
    fun dataDoesNotDependOnFeaturesOrApp() {
        val violations = productionFiles
            .filter { it.packageName.isIn("com.emaki.data") }
            .flatMap { file ->
                ArchitectureRules.dataViolations(file).map { "${file.packageName} -> $it" }
            }
        assertTrue("Forbidden data dependencies: $violations", violations.isEmpty())
    }

    @Test
    fun downloadInfrastructureIsOnlyReferencedInsideDownloadModule() {
        val violations = productionFiles
            .filter { file ->
                !file.packageName.isIn("com.emaki.download") &&
                    file.imports.any { it.isIn("com.emaki.download") }
            }
            .map { it.packageName }
        assertTrue(
            "Only the :download module may start or reference download service internals: $violations",
            violations.isEmpty(),
        )
    }

    @Test
    fun downloadQueueTransitionsAreOnlyDrivenByRepositoryOrDownloadEngine() {
        val violations = productionFiles
            .filter { file -> ArchitectureRules.downloadTransitionViolations(file) }
            .map { it.packageName }
        assertTrue(
            "DownloadTaskEvent/DownloadPageEvent must only be driven by :data/:download/:domain: $violations",
            violations.isEmpty(),
        )
    }

    @Test
    fun downloadDaoWritesAreOnlyReachableFromRepositoryOrDownloadEngine() {
        val violations = productionFiles
            .filter { file ->
                file.imports.any { it.isIn("com.emaki.core.database.dao.DownloadDao") } &&
                    !file.packageName.isIn("com.emaki.data") &&
                    !file.packageName.isIn("com.emaki.download") &&
                    !file.packageName.isIn("com.emaki.core.database")
            }
            .map { it.packageName }
        assertTrue(
            "DownloadDao must only be used by the :data repository or :download engine: $violations",
            violations.isEmpty(),
        )
    }
}
