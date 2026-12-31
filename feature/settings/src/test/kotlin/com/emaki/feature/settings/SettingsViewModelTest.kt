package com.emaki.feature.settings

import com.emaki.core.common.result.AppError
import com.emaki.core.common.result.AppResult
import com.emaki.core.common.time.Clock
import com.emaki.core.testing.FakeBackupRepository
import com.emaki.core.testing.FakeAppUpdateRepository
import com.emaki.core.testing.FakeDiagnosticsPackageRepository
import com.emaki.core.testing.FakeDownloadMigrationRepository
import com.emaki.core.testing.FakeDownloadRepository
import com.emaki.core.testing.FakeMaintenanceRepository
import com.emaki.core.testing.FakeNetworkDiagnosticsRepository
import com.emaki.core.testing.FakeSettingsRepository
import com.emaki.core.testing.FakeSettingsTransferRepository
import com.emaki.core.testing.FakeUploaderBlockRepository
import com.emaki.core.testing.MainDispatcherRule
import com.emaki.domain.download.DownloadLabel
import com.emaki.domain.maintenance.BackupError
import com.emaki.domain.maintenance.BackupImportOutcome
import com.emaki.domain.maintenance.BackupRestoreSummary
import com.emaki.domain.maintenance.DownloadMigrationErrors
import com.emaki.domain.maintenance.DownloadMigrationResult
import com.emaki.domain.maintenance.OrphanCleanupResult
import com.emaki.domain.maintenance.StorageUsage
import com.emaki.domain.network.NetworkDiagnostics
import com.emaki.domain.network.NetworkFailureSummary
import com.emaki.domain.settings.AdvancedSettings
import com.emaki.domain.settings.AppLanguage
import com.emaki.domain.settings.AppSettings
import com.emaki.domain.settings.AppearanceSettings
import com.emaki.domain.settings.DohEndpointProblem
import com.emaki.domain.settings.DownloadNamingRule
import com.emaki.domain.settings.DownloadSettings
import com.emaki.domain.settings.HostsOverrideEntry
import com.emaki.domain.settings.ImageSourceChoice
import com.emaki.domain.settings.NetworkSettings
import com.emaki.domain.settings.PageScaleMode
import com.emaki.domain.settings.PageTurnAnimation
import com.emaki.domain.settings.PageTurningMode
import com.emaki.domain.settings.ProxyMode
import com.emaki.domain.settings.ReadingDirection
import com.emaki.domain.settings.ReadingSettings
import com.emaki.domain.settings.SettingsImportOutcome
import com.emaki.domain.settings.SettingsTransferError
import com.emaki.domain.settings.SiteChoice
import com.emaki.domain.settings.TagDisplayMode
import com.emaki.domain.settings.ThemeMode
import com.emaki.domain.update.AppReleaseInfo
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule(dispatcher)

    private val labels = listOf(
        DownloadLabel(id = 1L, name = "默认", isDefault = true),
        DownloadLabel(id = 2L, name = "画集", isDefault = false),
    )

    private class Harness(
        val viewModel: SettingsViewModel,
        val repo: FakeSettingsRepository,
        val downloads: FakeDownloadRepository,
        val maintenance: FakeMaintenanceRepository,
        val diagnostics: FakeNetworkDiagnosticsRepository,
        val transfer: FakeSettingsTransferRepository,
        val backup: FakeBackupRepository,
        val migration: FakeDownloadMigrationRepository,
        val uploaderBlocks: FakeUploaderBlockRepository,
        val diagnosticsPackage: FakeDiagnosticsPackageRepository,
    )

    private fun createViewModel(
        settings: AppSettings = AppSettings(),
        downloads: FakeDownloadRepository = FakeDownloadRepository(),
        maintenance: FakeMaintenanceRepository = FakeMaintenanceRepository(),
        diagnostics: FakeNetworkDiagnosticsRepository = FakeNetworkDiagnosticsRepository(),
        transfer: FakeSettingsTransferRepository = FakeSettingsTransferRepository(),
        backup: FakeBackupRepository = FakeBackupRepository(),
        migration: FakeDownloadMigrationRepository = FakeDownloadMigrationRepository(),
        uploaderBlocks: FakeUploaderBlockRepository = FakeUploaderBlockRepository(),
        diagnosticsPackage: FakeDiagnosticsPackageRepository = FakeDiagnosticsPackageRepository(),
        updateRepository: FakeAppUpdateRepository = FakeAppUpdateRepository(),
        clock: Clock = Clock { 1_700_000_000_000L },
    ): Harness {
        val settingsRepository = FakeSettingsRepository(settings)
        downloads.labelsFlow.value = labels
        val viewModel = SettingsViewModel(
            settingsRepository,
            downloads,
            maintenance,
            diagnostics,
            transfer,
            backup,
            migration,
            uploaderBlocks,
            diagnosticsPackage,
            updateRepository,
            clock,
        )
        return Harness(
            viewModel,
            settingsRepository,
            downloads,
            maintenance,
            diagnostics,
            transfer,
            backup,
            migration,
            uploaderBlocks,
            diagnosticsPackage,
        )
    }

    @Test
    fun initialStateCombinesSettingsSiteDiagnosticsAndLabels() = runTest(dispatcher.scheduler) {
        val diagnostics = NetworkDiagnostics(
            site = SiteChoice.EXHENTAI,
            siteHost = "exhentai.org",
            recentFailures = listOf(
                NetworkFailureSummary(1_000L, "site", "GET", "exhentai.org", 404, "Http", 42L, 1, 2),
            ),
        )
        val harness = createViewModel(
            settings = AppSettings(
                appearance = AppearanceSettings(themeMode = ThemeMode.INK),
                reading = ReadingSettings(pageTurningMode = PageTurningMode.VERTICAL),
                download = DownloadSettings(concurrentTasks = 5, defaultLabelId = 2L),
                network = NetworkSettings(
                    site = SiteChoice.EXHENTAI,
                    imageSource = ImageSourceChoice.HATH,
                    dohEnabled = true,
                ),
                advanced = AdvancedSettings(verboseNetworkLogging = true),
            ),
            diagnostics = FakeNetworkDiagnosticsRepository(diagnostics),
        )
        advanceUntilIdle()

        val state = harness.viewModel.uiState.value
        assertEquals(ThemeMode.INK, state.appearance.themeMode)
        assertEquals(PageTurningMode.VERTICAL, state.reading.pageTurningMode)
        assertEquals(5, state.download.concurrentTasks)
        assertEquals(2L, state.download.defaultLabelId)
        assertEquals(SiteChoice.EXHENTAI, state.site)
        assertEquals(ImageSourceChoice.HATH, state.network.imageSource)
        assertTrue(state.network.dohEnabled)
        assertTrue(state.advanced.verboseNetworkLogging)
        assertEquals(diagnostics, state.diagnostics)
        assertEquals(labels, state.labels)
        assertEquals(SettingsCategory.GENERAL, state.selectedCategory)
        assertNull(state.openCategory)
        assertFalse(state.searchOpen)
        assertTrue(harness.diagnostics.refreshCount >= 1)
    }

    @Test
    fun appearanceAndReadingSettingsPersistThroughRepository() = runTest(dispatcher.scheduler) {
        val harness = createViewModel()
        advanceUntilIdle()

        harness.viewModel.selectTheme(ThemeMode.BLACK)
        harness.viewModel.selectLanguage(AppLanguage.EN)
        harness.viewModel.setGalleryTitleLines(2)
        harness.viewModel.setGalleryColumns(3)
        harness.viewModel.selectTagDisplayMode(TagDisplayMode.BOTH)
        harness.viewModel.setPageTurningMode(PageTurningMode.HORIZONTAL)
        harness.viewModel.setScaleMode(PageScaleMode.FIT_HEIGHT)
        harness.viewModel.setDirection(ReadingDirection.LEFT_TO_RIGHT)
        harness.viewModel.setBrightness(140)
        harness.viewModel.setKeepScreenOn(false)
        harness.viewModel.setShowStatusBar(false)
        harness.viewModel.setVolumeKeysTurnPage(true)
        harness.viewModel.setPreloadNextPage(false)
        harness.viewModel.setCacheLimitMb(512)
        harness.viewModel.setAutoTurnEnabled(true)
        harness.viewModel.setAutoTurnIntervalSeconds(12)
        advanceUntilIdle()

        val current = harness.repo.current
        assertEquals(ThemeMode.BLACK, current.appearance.themeMode)
        assertEquals(AppLanguage.EN, current.appearance.language)
        assertEquals(2, current.appearance.galleryTitleLines)
        assertEquals(3, current.appearance.galleryColumns)
        assertEquals(TagDisplayMode.BOTH, current.appearance.tagDisplayMode)
        assertEquals(PageTurningMode.HORIZONTAL, current.reading.pageTurningMode)
        assertEquals(PageScaleMode.FIT_HEIGHT, current.reading.scaleMode)
        assertEquals(ReadingDirection.LEFT_TO_RIGHT, current.reading.direction)
        assertEquals(100, current.reading.brightnessPercent)
        assertFalse(current.reading.keepScreenOn)
        assertFalse(current.reading.showStatusBar)
        assertTrue(current.reading.volumeKeysTurnPage)
        assertFalse(current.reading.preloadNextPage)
        assertEquals(512, current.reading.cacheLimitMb)
        assertTrue(current.reading.autoTurnEnabled)
        assertEquals(12, current.reading.autoTurnIntervalSeconds)
        assertEquals(100, harness.viewModel.uiState.value.reading.brightnessPercent)

        // The auto page turn interval clamps into the supported range.
        harness.viewModel.setAutoTurnIntervalSeconds(1)
        advanceUntilIdle()
        assertEquals(2, harness.repo.current.reading.autoTurnIntervalSeconds)
        harness.viewModel.setAutoTurnIntervalSeconds(999)
        advanceUntilIdle()
        assertEquals(60, harness.repo.current.reading.autoTurnIntervalSeconds)
        harness.viewModel.setAutoTurnEnabled(false)
        advanceUntilIdle()
        assertFalse(harness.repo.current.reading.autoTurnEnabled)
    }

    @Test
    fun downloadSettingsRespectConcurrencyBoundsAndDefaultLabelSelection() = runTest(dispatcher.scheduler) {
        val harness = createViewModel(
            settings = AppSettings(download = DownloadSettings(concurrentTasks = 8)),
        )
        advanceUntilIdle()

        val updatesAtMax = harness.repo.updateCount
        harness.viewModel.incrementConcurrency()
        advanceUntilIdle()
        assertEquals(8, harness.repo.current.download.concurrentTasks)
        assertEquals(updatesAtMax, harness.repo.updateCount)

        harness.viewModel.decrementConcurrency()
        advanceUntilIdle()
        assertEquals(7, harness.repo.current.download.concurrentTasks)

        val minHarness = createViewModel(
            settings = AppSettings(download = DownloadSettings(concurrentTasks = 1)),
        )
        advanceUntilIdle()
        minHarness.viewModel.decrementConcurrency()
        advanceUntilIdle()
        assertEquals(1, minHarness.repo.current.download.concurrentTasks)

        harness.viewModel.openLabelPicker()
        assertTrue(harness.viewModel.uiState.value.labelPickerOpen)
        harness.viewModel.selectDefaultLabel(2L)
        advanceUntilIdle()
        assertFalse(harness.viewModel.uiState.value.labelPickerOpen)
        assertEquals(2L, harness.repo.current.download.defaultLabelId)
        assertEquals(2L, harness.viewModel.uiState.value.download.defaultLabelId)

        harness.viewModel.dismissLabelPicker()
    }

    @Test
    fun resetCategoryOnlyTouchesCurrentGroupAndShowsNotice() = runTest(dispatcher.scheduler) {
        val harness = createViewModel(
            settings = AppSettings(
                appearance = AppearanceSettings(themeMode = ThemeMode.INK),
                reading = ReadingSettings(
                    pageTurningMode = PageTurningMode.VERTICAL,
                    brightnessPercent = 20,
                    preloadNextPage = false,
                ),
                download = DownloadSettings(concurrentTasks = 6, defaultLabelId = 2L),
                network = NetworkSettings(
                    site = SiteChoice.EXHENTAI,
                    dohEnabled = true,
                    hostsOverrides = listOf(HostsOverrideEntry("e-hentai.org", listOf("203.0.113.10"))),
                ),
                advanced = AdvancedSettings(verboseNetworkLogging = true),
            ),
        )
        advanceUntilIdle()

        harness.viewModel.resetCategory(SettingsCategory.READING)
        advanceUntilIdle()

        val afterReading = harness.repo.current
        assertEquals(ReadingSettings(), afterReading.reading)
        assertEquals(ThemeMode.INK, afterReading.appearance.themeMode)
        assertEquals(6, afterReading.download.concurrentTasks)
        assertEquals(2L, afterReading.download.defaultLabelId)
        assertEquals(SiteChoice.EXHENTAI, afterReading.network.site)
        assertTrue(afterReading.advanced.verboseNetworkLogging)
        assertEquals(SettingsNotice.Reset(SettingsCategory.READING), harness.viewModel.uiState.value.notice)

        harness.viewModel.dismissNotice()
        assertNull(harness.viewModel.uiState.value.notice)

        harness.viewModel.resetCategory(SettingsCategory.SITE_NETWORK)
        advanceUntilIdle()
        assertEquals(NetworkSettings(), harness.repo.current.network)
        assertEquals(ThemeMode.INK, harness.repo.current.appearance.themeMode)
        assertTrue(harness.repo.current.advanced.verboseNetworkLogging)
        assertEquals(SettingsNotice.Reset(SettingsCategory.SITE_NETWORK), harness.viewModel.uiState.value.notice)

        harness.viewModel.resetCategory(SettingsCategory.ADVANCED)
        advanceUntilIdle()
        assertFalse(harness.repo.current.advanced.verboseNetworkLogging)
        assertEquals(SettingsNotice.Reset(SettingsCategory.ADVANCED), harness.viewModel.uiState.value.notice)

        harness.viewModel.dismissNotice()
        val updatesBeforeAbout = harness.repo.updateCount
        harness.viewModel.resetCategory(SettingsCategory.ABOUT)
        advanceUntilIdle()
        assertEquals(updatesBeforeAbout, harness.repo.updateCount)
        assertNull(harness.viewModel.uiState.value.notice)

        harness.viewModel.resetCategory(SettingsCategory.GENERAL)
        advanceUntilIdle()
        assertEquals(ThemeMode.SYSTEM, harness.repo.current.appearance.themeMode)
        assertEquals(6, harness.repo.current.download.concurrentTasks)
        assertEquals(SettingsNotice.Reset(SettingsCategory.GENERAL), harness.viewModel.uiState.value.notice)
    }

    @Test
    fun updateAndResetFailuresSurfaceNoticeAndRecover() = runTest(dispatcher.scheduler) {
        val harness = createViewModel()
        advanceUntilIdle()

        harness.repo.failUpdatesWith = IllegalStateException("disk full")
        harness.viewModel.setKeepScreenOn(false)
        advanceUntilIdle()
        assertEquals(SettingsNotice.UpdateFailed, harness.viewModel.uiState.value.notice)
        assertTrue(harness.repo.current.reading.keepScreenOn)

        harness.repo.failUpdatesWith = null
        harness.viewModel.setKeepScreenOn(false)
        advanceUntilIdle()
        assertNull(harness.viewModel.uiState.value.notice)
        assertFalse(harness.repo.current.reading.keepScreenOn)

        harness.repo.failUpdatesWith = IllegalStateException("disk full")
        harness.viewModel.resetCategory(SettingsCategory.READING)
        advanceUntilIdle()
        assertEquals(SettingsNotice.UpdateFailed, harness.viewModel.uiState.value.notice)
        assertFalse(harness.repo.current.reading.keepScreenOn)
    }

    @Test
    fun compactNavigationOpenCategoryBackHomeAndSearchSelection() = runTest(dispatcher.scheduler) {
        val harness = createViewModel()
        advanceUntilIdle()

        harness.viewModel.openCategory(SettingsCategory.READING)
        assertEquals(SettingsCategory.READING, harness.viewModel.uiState.value.openCategory)
        assertEquals(SettingsCategory.READING, harness.viewModel.uiState.value.selectedCategory)

        harness.viewModel.backToHome()
        assertNull(harness.viewModel.uiState.value.openCategory)
        assertEquals(SettingsCategory.READING, harness.viewModel.uiState.value.selectedCategory)

        harness.viewModel.openSearch()
        assertTrue(harness.viewModel.uiState.value.searchOpen)
        assertEquals(SettingsSearchEntries.all, harness.viewModel.uiState.value.searchResults)

        harness.viewModel.onSearchQueryChange("亮度")
        assertEquals(listOf("reading_brightness"), harness.viewModel.uiState.value.searchResults.map { it.id })

        val entry = harness.viewModel.uiState.value.searchResults.single()
        harness.viewModel.selectSearchResult(entry)
        val state = harness.viewModel.uiState.value
        assertFalse(state.searchOpen)
        assertEquals("", state.searchQuery)
        assertEquals(SettingsSearchEntries.all, state.searchResults)
        assertEquals(SettingsCategory.READING, state.selectedCategory)
        assertEquals(SettingsCategory.READING, state.openCategory)
        assertEquals("reading_brightness", state.pendingScrollTarget)

        harness.viewModel.consumeScrollTarget()
        assertNull(harness.viewModel.uiState.value.pendingScrollTarget)

        val siteEntry = SettingsSearchEntries.all.first { it.id == "site" }
        harness.viewModel.selectSearchResult(siteEntry)
        assertEquals(SettingsCategory.SITE_NETWORK, harness.viewModel.uiState.value.openCategory)
        assertEquals("site", harness.viewModel.uiState.value.pendingScrollTarget)

        harness.viewModel.selectCategory(SettingsCategory.DOWNLOAD)
        assertEquals(SettingsCategory.DOWNLOAD, harness.viewModel.uiState.value.selectedCategory)
        assertNull(harness.viewModel.uiState.value.pendingScrollTarget)
    }

    @Test
    fun searchQueryChangeAndCloseResetResults() = runTest(dispatcher.scheduler) {
        val harness = createViewModel()
        advanceUntilIdle()

        harness.viewModel.openSearch()
        harness.viewModel.onSearchQueryChange("并发")
        assertEquals(listOf("download_concurrency"), harness.viewModel.uiState.value.searchResults.map { it.id })
        harness.viewModel.closeSearch()
        val state = harness.viewModel.uiState.value
        assertFalse(state.searchOpen)
        assertEquals("", state.searchQuery)
        assertEquals(SettingsSearchEntries.all, state.searchResults)
    }

    @Test
    fun newSearchEntriesOpenTheirCategoryAndScrollTarget() = runTest(dispatcher.scheduler) {
        val harness = createViewModel()
        advanceUntilIdle()

        val dohEntry = SettingsSearchEntries.all.first { it.id == "network_doh" }
        harness.viewModel.selectSearchResult(dohEntry)
        var state = harness.viewModel.uiState.value
        assertEquals(SettingsCategory.SITE_NETWORK, state.openCategory)
        assertEquals("network_doh", state.pendingScrollTarget)

        harness.viewModel.selectSearchResult(SettingsSearchEntries.all.first { it.id == "advanced_clear_cache" })
        state = harness.viewModel.uiState.value
        assertEquals(SettingsCategory.ADVANCED, state.openCategory)
        assertEquals("advanced_clear_cache", state.pendingScrollTarget)

        harness.viewModel.selectSearchResult(SettingsSearchEntries.all.first { it.id == "about_licenses" })
        state = harness.viewModel.uiState.value
        assertEquals(SettingsCategory.ABOUT, state.openCategory)
        assertEquals("about_licenses", state.pendingScrollTarget)
    }

    @Test
    fun siteNetworkSettingsPersistThroughEditorsAndRefreshDiagnostics() = runTest(dispatcher.scheduler) {
        val harness = createViewModel()
        advanceUntilIdle()
        val initialRefreshes = harness.diagnostics.refreshCount

        harness.viewModel.selectSite(SiteChoice.EXHENTAI)
        advanceUntilIdle()
        assertEquals(SiteChoice.EXHENTAI, harness.repo.current.network.site)
        assertEquals(SettingsNotice.NetworkUpdated, harness.viewModel.uiState.value.notice)
        assertTrue(harness.diagnostics.refreshCount > initialRefreshes)
        harness.viewModel.selectSite(SiteChoice.EXHENTAI)
        advanceUntilIdle()

        harness.viewModel.selectImageSource(ImageSourceChoice.HATH)
        advanceUntilIdle()
        assertEquals(ImageSourceChoice.HATH, harness.repo.current.network.imageSource)

        harness.viewModel.setDohEnabled(true)
        advanceUntilIdle()
        assertTrue(harness.repo.current.network.dohEnabled)

        harness.viewModel.openDohEditor()
        assertEquals(NetworkSettings.DEFAULT_DOH_ENDPOINT, harness.viewModel.uiState.value.dohEditor?.endpoint)
        harness.viewModel.onDohDraftChange("http://insecure.example/dns-query")
        harness.viewModel.submitDohEditor()
        assertEquals(DohEndpointProblem.HTTPS_REQUIRED, harness.viewModel.uiState.value.dohEditor?.problem)
        assertEquals(NetworkSettings.DEFAULT_DOH_ENDPOINT, harness.repo.current.network.dohEndpoint)
        harness.viewModel.onDohDraftChange("https://doh.example/dns-query")
        harness.viewModel.submitDohEditor()
        advanceUntilIdle()
        assertNull(harness.viewModel.uiState.value.dohEditor)
        assertEquals("https://doh.example/dns-query", harness.repo.current.network.dohEndpoint)
        harness.viewModel.openDohEditor()
        harness.viewModel.dismissDohEditor()
        assertNull(harness.viewModel.uiState.value.dohEditor)

        harness.viewModel.setProxyEnabled(false)
        advanceUntilIdle()
        assertEquals(ProxyMode.NONE, harness.repo.current.network.proxyMode)

        harness.viewModel.setProxyEnabled(true)
        assertTrue(harness.viewModel.uiState.value.proxyEditor != null)
        assertEquals(ProxyMode.NONE, harness.repo.current.network.proxyMode)
        harness.viewModel.submitProxyEditor()
        assertTrue(harness.viewModel.uiState.value.proxyEditor?.hostBlank == true)
        assertTrue(harness.viewModel.uiState.value.proxyEditor?.portBlank == true)
        harness.viewModel.onProxyHostChange("127.0.0.1")
        harness.viewModel.onProxyPortChange("70000")
        harness.viewModel.submitProxyEditor()
        assertTrue(harness.viewModel.uiState.value.proxyEditor?.portInvalid == true)
        harness.viewModel.onProxyPortChange("7890")
        harness.viewModel.submitProxyEditor()
        advanceUntilIdle()
        assertNull(harness.viewModel.uiState.value.proxyEditor)
        assertEquals(ProxyMode.MANUAL, harness.repo.current.network.proxyMode)
        assertEquals("127.0.0.1", harness.repo.current.network.proxyHost)
        assertEquals(7890, harness.repo.current.network.proxyPort)

        harness.viewModel.setProxyEnabled(false)
        advanceUntilIdle()
        assertEquals(ProxyMode.NONE, harness.repo.current.network.proxyMode)
        assertEquals("127.0.0.1", harness.repo.current.network.proxyHost)
        assertEquals(7890, harness.repo.current.network.proxyPort)

        harness.viewModel.setProxyEnabled(true)
        advanceUntilIdle()
        assertEquals(ProxyMode.MANUAL, harness.repo.current.network.proxyMode)
        assertNull(harness.viewModel.uiState.value.proxyEditor)

        harness.viewModel.openProxyEditor()
        harness.viewModel.onProxyHostChange("10.0.0.2")
        harness.viewModel.dismissProxyEditor()
        assertNull(harness.viewModel.uiState.value.proxyEditor)
        assertEquals("127.0.0.1", harness.repo.current.network.proxyHost)

        harness.viewModel.setBuiltInHostsEnabled(false)
        advanceUntilIdle()
        assertFalse(harness.repo.current.network.builtInHostsEnabled)
        harness.viewModel.setBuiltInHostsEnabled(true)
        advanceUntilIdle()
        assertTrue(harness.repo.current.network.builtInHostsEnabled)

        harness.viewModel.setHostsOverrideEnabled(true)
        advanceUntilIdle()
        assertTrue(harness.repo.current.network.hostsOverrideEnabled)
        harness.viewModel.openHostsEditor()
        harness.viewModel.onHostsDraftChange("e-hentai.org=203.0.113.10\nbroken")
        harness.viewModel.submitHostsEditor()
        assertEquals(listOf(2), harness.viewModel.uiState.value.hostsEditor?.invalidLines)
        assertTrue(harness.repo.current.network.hostsOverrides.isEmpty())
        harness.viewModel.onHostsDraftChange("e-hentai.org=203.0.113.10\n# note\nexhentai.org=203.0.113.20")
        harness.viewModel.submitHostsEditor()
        advanceUntilIdle()
        assertNull(harness.viewModel.uiState.value.hostsEditor)
        assertEquals(
            listOf(
                HostsOverrideEntry("e-hentai.org", listOf("203.0.113.10")),
                HostsOverrideEntry("exhentai.org", listOf("203.0.113.20")),
            ),
            harness.repo.current.network.hostsOverrides,
        )
        harness.viewModel.openHostsEditor()
        harness.viewModel.dismissHostsEditor()

        harness.viewModel.setVerboseLogging(true)
        advanceUntilIdle()
        assertTrue(harness.repo.current.advanced.verboseNetworkLogging)
        assertEquals(SettingsNotice.NetworkUpdated, harness.viewModel.uiState.value.notice)

        val beforeManualRefresh = harness.diagnostics.refreshCount
        harness.viewModel.refreshDiagnostics()
        advanceUntilIdle()
        assertEquals(beforeManualRefresh + 1, harness.diagnostics.refreshCount)
    }

    @Test
    fun networkWriteFailuresSurfaceUpdateFailedNotice() = runTest(dispatcher.scheduler) {
        val harness = createViewModel()
        advanceUntilIdle()

        harness.repo.failUpdatesWith = IllegalStateException("disk full")
        harness.viewModel.selectSite(SiteChoice.EXHENTAI)
        advanceUntilIdle()

        assertEquals(SettingsNotice.UpdateFailed, harness.viewModel.uiState.value.notice)
        assertEquals(SiteChoice.EHENTAI, harness.repo.current.network.site)
    }

    @Test
    fun clearCacheAndHistoryConfirmBeforeActing() = runTest(dispatcher.scheduler) {
        val harness = createViewModel()
        advanceUntilIdle()

        harness.viewModel.requestClearCache()
        assertEquals(SettingsConfirmAction.CLEAR_CACHE, harness.viewModel.uiState.value.confirmAction)
        harness.viewModel.dismissConfirm()
        assertNull(harness.viewModel.uiState.value.confirmAction)
        assertEquals(0, harness.maintenance.clearCacheCalls)

        harness.viewModel.requestClearCache()
        harness.viewModel.confirmAction()
        advanceUntilIdle()
        assertEquals(1, harness.maintenance.clearCacheCalls)
        assertNull(harness.viewModel.uiState.value.confirmAction)
        assertFalse(harness.viewModel.uiState.value.confirmBusy)
        assertEquals(SettingsNotice.CacheCleared, harness.viewModel.uiState.value.notice)

        harness.viewModel.requestClearHistory()
        harness.viewModel.confirmAction()
        advanceUntilIdle()
        assertEquals(1, harness.maintenance.clearHistoryCalls)
        assertEquals(SettingsNotice.HistoryCleared, harness.viewModel.uiState.value.notice)

        harness.maintenance.clearHistoryResult = AppResult.Failure(AppError.Storage("locked"))
        harness.viewModel.requestClearHistory()
        harness.viewModel.confirmAction()
        advanceUntilIdle()
        assertEquals(2, harness.maintenance.clearHistoryCalls)
        assertEquals(SettingsNotice.MaintenanceFailed, harness.viewModel.uiState.value.notice)
    }

    @Test
    fun exportShowsPayloadAndCopyClosesWithNotice() = runTest(dispatcher.scheduler) {
        val harness = createViewModel()
        harness.transfer.exportResult = AppResult.Success("{\"format\":\"emaki.settings\"}")
        advanceUntilIdle()

        harness.viewModel.openExport()
        advanceUntilIdle()
        assertEquals("{\"format\":\"emaki.settings\"}", harness.viewModel.uiState.value.exportPayload)
        assertEquals(1, harness.transfer.exportCalls)

        harness.viewModel.dismissExport()
        assertNull(harness.viewModel.uiState.value.exportPayload)

        harness.viewModel.openExport()
        advanceUntilIdle()
        harness.viewModel.onExportCopied()
        assertNull(harness.viewModel.uiState.value.exportPayload)
        assertEquals(SettingsNotice.SettingsCopied, harness.viewModel.uiState.value.notice)

        harness.transfer.exportResult = AppResult.Failure(AppError.Storage("io"))
        harness.viewModel.openExport()
        advanceUntilIdle()
        assertNull(harness.viewModel.uiState.value.exportPayload)
        assertEquals(SettingsNotice.SettingsExportFailed, harness.viewModel.uiState.value.notice)
    }

    @Test
    fun diagnosticsExportRefreshesShowsPayloadCopiesAndHandlesFailure() = runTest(dispatcher.scheduler) {
        val harness = createViewModel()
        harness.diagnosticsPackage.exportResult =
            AppResult.Success("{\"format\":\"emaki.diagnostics\",\"version\":1}")
        advanceUntilIdle()
        val refreshesBefore = harness.diagnostics.refreshCount

        harness.viewModel.openDiagnosticsExport()
        advanceUntilIdle()
        assertEquals(
            "{\"format\":\"emaki.diagnostics\",\"version\":1}",
            harness.viewModel.uiState.value.diagnosticsExportPayload,
        )
        assertEquals(1, harness.diagnosticsPackage.exportCalls)
        assertEquals(refreshesBefore + 1, harness.diagnostics.refreshCount)

        harness.viewModel.dismissDiagnosticsExport()
        assertNull(harness.viewModel.uiState.value.diagnosticsExportPayload)

        harness.viewModel.openDiagnosticsExport()
        advanceUntilIdle()
        harness.viewModel.onDiagnosticsExportCopied()
        assertNull(harness.viewModel.uiState.value.diagnosticsExportPayload)
        assertEquals(SettingsNotice.DiagnosticsCopied, harness.viewModel.uiState.value.notice)

        harness.diagnosticsPackage.exportResult = AppResult.Failure(AppError.Storage("io"))
        harness.viewModel.openDiagnosticsExport()
        advanceUntilIdle()
        assertNull(harness.viewModel.uiState.value.diagnosticsExportPayload)
        assertEquals(SettingsNotice.DiagnosticsExportFailed, harness.viewModel.uiState.value.notice)
        assertEquals(3, harness.diagnosticsPackage.exportCalls)
    }

    @Test
    fun importValidatesDialogStateAndReportsOutcome() = runTest(dispatcher.scheduler) {
        val harness = createViewModel()
        advanceUntilIdle()
        val initialRefreshes = harness.diagnostics.refreshCount

        harness.viewModel.openImport()
        assertEquals(ImportDialogState(), harness.viewModel.uiState.value.importDialog)
        harness.viewModel.submitImport()
        assertEquals(SettingsImportError.EMPTY, harness.viewModel.uiState.value.importDialog?.error)
        assertTrue(harness.transfer.importedPayloads.isEmpty())

        harness.viewModel.onImportDraftChange("{\"format\":\"emaki.settings\"}")
        assertNull(harness.viewModel.uiState.value.importDialog?.error)
        harness.viewModel.submitImport()
        advanceUntilIdle()
        assertNull(harness.viewModel.uiState.value.importDialog)
        assertEquals(SettingsNotice.SettingsImported, harness.viewModel.uiState.value.notice)
        assertEquals(listOf("{\"format\":\"emaki.settings\"}"), harness.transfer.importedPayloads)
        assertTrue(harness.diagnostics.refreshCount > initialRefreshes)

        harness.transfer.importOutcome = AppResult.Success(
            SettingsImportOutcome.Rejected(SettingsTransferError.UNSUPPORTED_VERSION),
        )
        harness.viewModel.openImport()
        harness.viewModel.onImportDraftChange("future")
        harness.viewModel.submitImport()
        advanceUntilIdle()
        assertEquals(SettingsImportError.UNSUPPORTED_VERSION, harness.viewModel.uiState.value.importDialog?.error)
        assertFalse(harness.viewModel.uiState.value.importDialog?.importing == true)

        harness.transfer.importOutcome = AppResult.Failure(AppError.Storage("io"))
        harness.viewModel.onImportDraftChange("broken")
        harness.viewModel.submitImport()
        advanceUntilIdle()
        assertEquals(SettingsImportError.FAILED, harness.viewModel.uiState.value.importDialog?.error)

        harness.viewModel.dismissImport()
        assertNull(harness.viewModel.uiState.value.importDialog)
    }

    @Test
    fun suggestedBackupFileNameUsesUtcClockTimestamp() = runTest(dispatcher.scheduler) {
        val harness = createViewModel(clock = Clock { 1_700_000_000_000L })
        assertEquals("emaki-backup-20231114-221320.json", harness.viewModel.suggestedBackupFileName())
    }

    @Test
    fun exportBackupWritesPayloadAndReportsSuccessOrFailure() = runTest(dispatcher.scheduler) {
        val harness = createViewModel()
        harness.backup.exportResult = AppResult.Success("{\"format\":\"emaki.backup\"}")
        advanceUntilIdle()

        var written: String? = null
        harness.viewModel.exportBackupTo { payload ->
            written = payload
            true
        }
        advanceUntilIdle()
        assertEquals("{\"format\":\"emaki.backup\"}", written)
        assertEquals(SettingsNotice.BackupExported, harness.viewModel.uiState.value.notice)
        assertFalse(harness.viewModel.uiState.value.backupBusy)

        harness.viewModel.exportBackupTo { false }
        advanceUntilIdle()
        assertEquals(SettingsNotice.BackupExportFailed, harness.viewModel.uiState.value.notice)

        harness.viewModel.exportBackupTo { throw IllegalStateException("io") }
        advanceUntilIdle()
        assertEquals(SettingsNotice.BackupExportFailed, harness.viewModel.uiState.value.notice)

        harness.backup.exportResult = AppResult.Failure(AppError.Storage("io"))
        harness.viewModel.exportBackupTo { true }
        advanceUntilIdle()
        assertEquals(SettingsNotice.BackupExportFailed, harness.viewModel.uiState.value.notice)
        assertEquals(4, harness.backup.exportCalls)
    }

    @Test
    fun backupImportValidatesDialogAndReportsOutcome() = runTest(dispatcher.scheduler) {
        val harness = createViewModel()
        advanceUntilIdle()
        val initialRefreshes = harness.diagnostics.refreshCount
        val summary = BackupRestoreSummary(
            settingsRestored = true,
            historyRestored = 2,
            labelsRestored = 1,
            tasksRestored = 1,
            pagesRestored = 3,
        )
        harness.backup.importOutcome = AppResult.Success(BackupImportOutcome.Imported(summary))

        harness.viewModel.openBackupImport(null, "empty.json")
        assertEquals(BackupImportError.EMPTY, harness.viewModel.uiState.value.backupImportDialog?.error)
        harness.viewModel.submitBackupImport()
        advanceUntilIdle()
        assertTrue(harness.backup.importedPayloads.isEmpty())

        harness.viewModel.openBackupImport("{\"ok\":1}", "emaki-backup.json")
        val dialog = harness.viewModel.uiState.value.backupImportDialog
        assertEquals("emaki-backup.json", dialog?.fileName)
        assertNull(dialog?.error)
        harness.viewModel.submitBackupImport()
        advanceUntilIdle()
        assertNull(harness.viewModel.uiState.value.backupImportDialog)
        assertEquals(SettingsNotice.BackupImported(summary), harness.viewModel.uiState.value.notice)
        assertEquals(listOf("{\"ok\":1}"), harness.backup.importedPayloads)
        assertTrue(harness.diagnostics.refreshCount > initialRefreshes)

        harness.backup.importOutcome = AppResult.Success(
            BackupImportOutcome.Rejected(BackupError.CHECKSUM_MISMATCH),
        )
        harness.viewModel.openBackupImport("tampered", "bad.json")
        harness.viewModel.submitBackupImport()
        advanceUntilIdle()
        assertEquals(
            BackupImportError.CHECKSUM_MISMATCH,
            harness.viewModel.uiState.value.backupImportDialog?.error,
        )
        assertFalse(harness.viewModel.uiState.value.backupImportDialog?.busy == true)
        harness.viewModel.dismissBackupImport()
        assertNull(harness.viewModel.uiState.value.backupImportDialog)

        harness.backup.importOutcome = AppResult.Failure(AppError.Storage("io"))
        harness.viewModel.openBackupImport("x", "x.json")
        harness.viewModel.submitBackupImport()
        advanceUntilIdle()
        assertEquals(BackupImportError.FAILED, harness.viewModel.uiState.value.backupImportDialog?.error)
    }

    @Test
    fun storageUsageLoadsAndOrphanCleanupRequiresConfirm() = runTest(dispatcher.scheduler) {
        val usage = StorageUsage(
            downloadBytes = 1024,
            cacheBytes = 2048,
            databaseBytes = 512,
            apkBytes = 4096,
            orphanFiles = 2,
            orphanBytes = 300,
        )
        val maintenance = FakeMaintenanceRepository().apply {
            storageUsageResult = AppResult.Success(usage)
        }
        val harness = createViewModel(maintenance = maintenance)
        advanceUntilIdle()
        assertEquals(usage, harness.viewModel.uiState.value.storageUsage)
        assertTrue(maintenance.storageUsageCalls >= 1)
        assertFalse(harness.viewModel.uiState.value.storageUsageBusy)

        val before = maintenance.storageUsageCalls
        harness.viewModel.openCategory(SettingsCategory.GENERAL)
        advanceUntilIdle()
        assertEquals(before, maintenance.storageUsageCalls)
        harness.viewModel.openCategory(SettingsCategory.DOWNLOAD)
        advanceUntilIdle()
        assertEquals(before + 1, maintenance.storageUsageCalls)
        harness.viewModel.selectCategory(SettingsCategory.ADVANCED)
        advanceUntilIdle()
        assertEquals(before + 2, maintenance.storageUsageCalls)

        maintenance.orphanCleanupResult = AppResult.Success(
            OrphanCleanupResult(removedFiles = 2, removedDirs = 1, freedBytes = 300),
        )
        harness.viewModel.requestCleanOrphans()
        assertEquals(SettingsConfirmAction.CLEAN_ORPHANS, harness.viewModel.uiState.value.confirmAction)
        harness.viewModel.dismissConfirm()
        assertEquals(0, maintenance.cleanOrphanCalls)

        harness.viewModel.requestCleanOrphans()
        harness.viewModel.confirmAction()
        advanceUntilIdle()
        assertEquals(1, maintenance.cleanOrphanCalls)
        assertEquals(
            SettingsNotice.OrphansCleaned(OrphanCleanupResult(2, 1, 300)),
            harness.viewModel.uiState.value.notice,
        )
        assertNull(harness.viewModel.uiState.value.confirmAction)

        maintenance.orphanCleanupResult = AppResult.Failure(AppError.Storage("locked"))
        harness.viewModel.requestCleanOrphans()
        harness.viewModel.confirmAction()
        advanceUntilIdle()
        assertEquals(SettingsNotice.MaintenanceFailed, harness.viewModel.uiState.value.notice)

        harness.viewModel.refreshStorageUsage()
        advanceUntilIdle()
        assertFalse(harness.viewModel.uiState.value.storageUsageBusy)
    }

    @Test
    fun namingRulePickerPersistsSelection() = runTest(dispatcher.scheduler) {
        val harness = createViewModel()
        advanceUntilIdle()
        assertFalse(harness.viewModel.uiState.value.namingRulePickerOpen)
        harness.viewModel.openNamingRulePicker()
        assertTrue(harness.viewModel.uiState.value.namingRulePickerOpen)
        harness.viewModel.dismissNamingRulePicker()
        assertFalse(harness.viewModel.uiState.value.namingRulePickerOpen)

        harness.viewModel.openNamingRulePicker()
        harness.viewModel.selectNamingRule(DownloadNamingRule.TITLE_AND_GID)
        advanceUntilIdle()
        assertFalse(harness.viewModel.uiState.value.namingRulePickerOpen)
        assertEquals(DownloadNamingRule.TITLE_AND_GID, harness.repo.current.download.namingRule)
    }

    @Test
    fun storageMigrationPreparesConfirmsAndMapsFailures() = runTest(dispatcher.scheduler) {
        val harness = createViewModel()
        harness.migration.result = AppResult.Success(
            DownloadMigrationResult(exportedTasks = 2, exportedFiles = 5, exportedBytes = 900L),
        )
        advanceUntilIdle()
        val treeUri = "content://com.android.externalstorage.documents/tree/primary%3AEmaki"

        harness.viewModel.prepareStorageMigration("   ")
        assertNull(harness.viewModel.uiState.value.storageMigration)
        harness.viewModel.prepareStorageMigration(treeUri)
        assertEquals(treeUri, harness.viewModel.uiState.value.storageMigration?.treeUri)
        harness.viewModel.dismissStorageMigration()
        assertNull(harness.viewModel.uiState.value.storageMigration)

        harness.viewModel.prepareStorageMigration(treeUri)
        harness.viewModel.confirmStorageMigration()
        advanceUntilIdle()
        assertEquals(listOf(treeUri), harness.migration.requestedTreeUris)
        assertNull(harness.viewModel.uiState.value.storageMigration)
        assertEquals(
            SettingsNotice.StorageMigrated(exportedTasks = 2, exportedFiles = 5, exportedBytes = 900L),
            harness.viewModel.uiState.value.notice,
        )

        harness.migration.result = AppResult.Failure(
            AppError.Storage(DownloadMigrationErrors.VERIFY_FAILED),
        )
        harness.viewModel.prepareStorageMigration(treeUri)
        harness.viewModel.confirmStorageMigration()
        advanceUntilIdle()
        val failedDialog = harness.viewModel.uiState.value.storageMigration
        assertEquals(StorageMigrationError.VERIFY_FAILED, failedDialog?.error)
        assertFalse(failedDialog?.busy == true)
        harness.viewModel.dismissStorageMigration()
        assertNull(harness.viewModel.uiState.value.storageMigration)

        harness.migration.result = AppResult.Failure(AppError.Storage("unexpected"))
        harness.viewModel.prepareStorageMigration("content://other/tree/x")
        harness.viewModel.confirmStorageMigration()
        advanceUntilIdle()
        assertEquals(StorageMigrationError.FAILED, harness.viewModel.uiState.value.storageMigration?.error)
    }

    @Test
    fun blockedUploadersListUnblocksSingleAndKeepsFailuresVisible() = runTest(dispatcher.scheduler) {
        val uploaderBlocks = FakeUploaderBlockRepository().apply {
            blocked.value = listOf("alice", "bob")
        }
        val harness = createViewModel(uploaderBlocks = uploaderBlocks)
        advanceUntilIdle()

        assertEquals(listOf("alice", "bob"), harness.viewModel.uiState.value.blockedUploaders)
        assertFalse(harness.viewModel.uiState.value.blockedUploadersOpen)
        harness.viewModel.openBlockedUploaders()
        assertTrue(harness.viewModel.uiState.value.blockedUploadersOpen)
        harness.viewModel.dismissBlockedUploaders()
        assertFalse(harness.viewModel.uiState.value.blockedUploadersOpen)

        harness.viewModel.unblockUploader("alice")
        advanceUntilIdle()
        assertEquals(listOf("alice"), uploaderBlocks.unblockRequests)
        assertEquals(listOf("bob"), harness.viewModel.uiState.value.blockedUploaders)
        assertEquals(SettingsNotice.UploaderUnblocked("alice"), harness.viewModel.uiState.value.notice)

        uploaderBlocks.onUnblock = { AppResult.Failure(AppError.Storage("io")) }
        harness.viewModel.unblockUploader("bob")
        advanceUntilIdle()
        assertEquals(listOf("bob"), harness.viewModel.uiState.value.blockedUploaders)
        assertEquals(SettingsNotice.UnblockFailed, harness.viewModel.uiState.value.notice)
        assertTrue(harness.viewModel.uiState.value.notice?.isError == true)
    }

    @Test
    fun requestUnblockAllConfirmsAndAttemptsEveryUploader() = runTest(dispatcher.scheduler) {
        val uploaderBlocks = FakeUploaderBlockRepository()
        val harness = createViewModel(uploaderBlocks = uploaderBlocks)
        advanceUntilIdle()

        harness.viewModel.requestUnblockAllUploaders()
        assertNull(harness.viewModel.uiState.value.confirmAction)

        uploaderBlocks.blocked.value = listOf("alice", "bob")
        advanceUntilIdle()
        harness.viewModel.requestUnblockAllUploaders()
        assertEquals(SettingsConfirmAction.UNBLOCK_ALL_UPLOADERS, harness.viewModel.uiState.value.confirmAction)
        harness.viewModel.dismissConfirm()
        assertNull(harness.viewModel.uiState.value.confirmAction)
        assertTrue(uploaderBlocks.unblockRequests.isEmpty())

        harness.viewModel.requestUnblockAllUploaders()
        harness.viewModel.confirmAction()
        advanceUntilIdle()
        assertEquals(listOf("alice", "bob"), uploaderBlocks.unblockRequests)
        assertTrue(harness.viewModel.uiState.value.blockedUploaders.isEmpty())
        assertNull(harness.viewModel.uiState.value.confirmAction)
        assertEquals(SettingsNotice.UploadersUnblocked(2), harness.viewModel.uiState.value.notice)

        uploaderBlocks.blocked.value = listOf("alice", "bob")
        uploaderBlocks.onUnblock = { uploader ->
            if (uploader == "bob") {
                AppResult.Failure(AppError.Storage("io"))
            } else {
                AppResult.Success(Unit)
            }
        }
        advanceUntilIdle()
        harness.viewModel.requestUnblockAllUploaders()
        harness.viewModel.confirmAction()
        advanceUntilIdle()
        assertEquals(SettingsNotice.UnblockFailed, harness.viewModel.uiState.value.notice)
        assertEquals(listOf("bob"), harness.viewModel.uiState.value.blockedUploaders)
    }

    @Test
    fun pageTurnAnimationPersistsThroughReadingRepository() = runTest(dispatcher.scheduler) {
        val harness = createViewModel()
        advanceUntilIdle()

        harness.viewModel.setPageTurnAnimation(PageTurnAnimation.PUSH)
        advanceUntilIdle()

        assertEquals(PageTurnAnimation.PUSH, harness.viewModel.uiState.value.reading.pageTurnAnimation)
        assertEquals(PageTurnAnimation.PUSH, harness.repo.current.reading.pageTurnAnimation)
    }

    @Test
    fun checkUpdateShowsReleaseDialogOnlyWhenCandidateIsNewer() = runTest(dispatcher.scheduler) {
        val updateRepository = FakeAppUpdateRepository(
            AppResult.Success(
                AppReleaseInfo(
                    version = "1.1.0",
                    tagName = "v1.1.0",
                    releaseUrl = "https://github.com/nervous0403/Emaki/releases/tag/v1.1.0",
                    downloadUrl = "https://example.com/emaki.apk",
                ),
            ),
        )
        val harness = createViewModel(updateRepository = updateRepository)
        advanceUntilIdle()

        harness.viewModel.checkUpdate("1.0.0")
        advanceUntilIdle()

        assertEquals(1, updateRepository.checkCalls)
        assertFalse(harness.viewModel.uiState.value.updateChecking)
        assertEquals("1.1.0", harness.viewModel.uiState.value.updateAvailable?.version)
        assertNull(harness.viewModel.uiState.value.notice)

        harness.viewModel.dismissUpdateAvailable()
        assertNull(harness.viewModel.uiState.value.updateAvailable)
    }

    @Test
    fun checkUpdateReportsUpToDateAndFailure() = runTest(dispatcher.scheduler) {
        val updateRepository = FakeAppUpdateRepository(
            AppResult.Success(AppReleaseInfo(version = "1.0.0", tagName = "v1.0.0")),
        )
        val harness = createViewModel(updateRepository = updateRepository)
        advanceUntilIdle()

        harness.viewModel.checkUpdate("1.0.0")
        advanceUntilIdle()
        assertNull(harness.viewModel.uiState.value.updateAvailable)
        assertEquals(SettingsNotice.UpdateUpToDate, harness.viewModel.uiState.value.notice)

        updateRepository.result = AppResult.Failure(AppError.Network())
        harness.viewModel.checkUpdate("1.0.0")
        advanceUntilIdle()
        assertEquals(SettingsNotice.UpdateCheckFailed, harness.viewModel.uiState.value.notice)
        assertFalse(harness.viewModel.uiState.value.updateChecking)
    }
}
