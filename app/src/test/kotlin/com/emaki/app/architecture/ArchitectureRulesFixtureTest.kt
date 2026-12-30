package com.emaki.app.architecture

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ArchitectureRulesFixtureTest {
    @Test
    fun featureImportingDataIsRejected() {
        val violations = ArchitectureRules.featureViolations(
            SourceFileInfo(
                packageName = "com.emaki.feature.gallery",
                imports = listOf("com.emaki.data.gallery.GalleryRepositoryImpl"),
            ),
        )
        assertEquals(listOf("com.emaki.data.gallery.GalleryRepositoryImpl"), violations)
    }

    @Test
    fun featureImportingForbiddenCoreModulesIsRejected() {
        val violations = ArchitectureRules.featureViolations(
            SourceFileInfo(
                packageName = "com.emaki.feature.gallery.ui",
                imports = listOf(
                    "com.emaki.core.network.HttpClientFactory",
                    "com.emaki.core.database.EmakiDatabase",
                    "com.emaki.core.preferences.SettingsStore",
                ),
            ),
        )
        assertEquals(3, violations.size)
    }

    @Test
    fun featureImportingAnotherFeatureIsRejected() {
        val violations = ArchitectureRules.featureViolations(
            SourceFileInfo(
                packageName = "com.emaki.feature.gallery",
                imports = listOf("com.emaki.feature.reader.ReaderRoute"),
            ),
        )
        assertEquals(listOf("com.emaki.feature.reader.ReaderRoute"), violations)
    }

    @Test
    fun featureImportingOwnFeatureAndAllowedModulesIsAccepted() {
        val violations = ArchitectureRules.featureViolations(
            SourceFileInfo(
                packageName = "com.emaki.feature.gallery",
                imports = listOf(
                    "com.emaki.feature.gallery.GalleryViewModel",
                    "com.emaki.domain.gallery.GalleryRepository",
                    "com.emaki.core.common.AppResult",
                    "com.emaki.core.designsystem.FolioTokens",
                    "androidx.compose.runtime.Composable",
                    "kotlinx.coroutines.flow.StateFlow",
                ),
            ),
        )
        assertTrue(violations.isEmpty())
    }

    @Test
    fun domainImportingAndroidOrCoreModulesIsRejected() {
        val violations = ArchitectureRules.domainViolations(
            SourceFileInfo(
                packageName = "com.emaki.domain.gallery",
                imports = listOf(
                    "android.content.Context",
                    "androidx.lifecycle.ViewModel",
                    "com.emaki.core.network.HttpClientFactory",
                    "com.emaki.core.common.AppError",
                    "com.emaki.data.GalleryRepositoryImpl",
                ),
            ),
        )
        assertEquals(
            listOf(
                "android.content.Context",
                "androidx.lifecycle.ViewModel",
                "com.emaki.core.network.HttpClientFactory",
                "com.emaki.data.GalleryRepositoryImpl",
            ),
            violations,
        )
    }

    @Test
    fun domainImportingOnlyKotlinOwnModuleAndSharedKernelIsAccepted() {
        val violations = ArchitectureRules.domainViolations(
            SourceFileInfo(
                packageName = "com.emaki.domain.gallery",
                imports = listOf(
                    "com.emaki.domain.gallery.GalleryRepository",
                    "com.emaki.core.common.result.AppResult",
                    "com.emaki.core.common.time.Clock",
                    "kotlinx.coroutines.flow.Flow",
                    "javax.inject.Inject",
                ),
            ),
        )
        assertTrue(violations.isEmpty())
    }

    @Test
    fun featureDrivingDownloadQueueEventsIsRejected() {
        val featureFile = SourceFileInfo(
            packageName = "com.emaki.feature.downloads",
            imports = listOf("com.emaki.domain.download.DownloadTaskEvent"),
            text = "DownloadTaskEvent.Start",
        )
        val engineFile = SourceFileInfo(
            packageName = "com.emaki.download",
            imports = listOf("com.emaki.domain.download.DownloadTaskEvent"),
            text = "DownloadTaskEvent.Start",
        )
        assertTrue(ArchitectureRules.downloadTransitionViolations(featureFile))
        assertTrue(!ArchitectureRules.downloadTransitionViolations(engineFile))
        assertTrue(
            !ArchitectureRules.downloadTransitionViolations(
                SourceFileInfo(packageName = "com.emaki.feature.gallery", imports = emptyList(), text = "DownloadRequest"),
            ),
        )
    }

    @Test
    fun dataImportingFeatureOrAppIsRejected() {
        val violations = ArchitectureRules.dataViolations(
            SourceFileInfo(
                packageName = "com.emaki.data.gallery",
                imports = listOf(
                    "com.emaki.feature.gallery.GalleryViewModel",
                    "com.emaki.app.EmakiApplication",
                    "com.emaki.domain.gallery.GalleryRepository",
                    "com.emaki.core.network.HttpClientFactory",
                ),
            ),
        )
        assertEquals(
            listOf(
                "com.emaki.feature.gallery.GalleryViewModel",
                "com.emaki.app.EmakiApplication",
            ),
            violations,
        )
    }
}
