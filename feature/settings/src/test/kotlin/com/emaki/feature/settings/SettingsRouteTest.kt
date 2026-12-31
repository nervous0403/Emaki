package com.emaki.feature.settings

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import com.emaki.core.common.result.AppError
import com.emaki.core.common.result.AppResult
import com.emaki.core.common.time.Clock
import com.emaki.core.designsystem.theme.EmakiTheme
import com.emaki.core.designsystem.theme.FolioThemeMode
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
import com.emaki.domain.network.DnsDiagnostics
import com.emaki.domain.network.HostsDiagnostics
import com.emaki.domain.network.HostsRejectReason
import com.emaki.domain.network.HostsRejectSummary
import com.emaki.domain.network.ImageSourceDiagnostics
import com.emaki.domain.network.ImageSourceHealthSummary
import com.emaki.domain.network.NetworkDiagnostics
import com.emaki.domain.network.NetworkFailureSummary
import com.emaki.domain.network.ProxyDiagnostics
import com.emaki.domain.settings.AdvancedSettings
import com.emaki.domain.settings.AppLanguage
import com.emaki.domain.settings.AppSettings
import com.emaki.domain.settings.AppearanceSettings
import com.emaki.domain.settings.TagDisplayMode
import com.emaki.domain.settings.DownloadNamingRule
import com.emaki.domain.settings.DownloadSettings
import com.emaki.domain.settings.HostsOverrideEntry
import com.emaki.domain.settings.ImageSourceChoice
import com.emaki.domain.settings.NetworkSettings
import com.emaki.domain.settings.PageScaleMode
import com.emaki.domain.settings.PageTurningMode
import com.emaki.domain.settings.ProxyMode
import com.emaki.domain.settings.ReadingDirection
import com.emaki.domain.settings.ReadingSettings
import com.emaki.domain.update.AppReleaseInfo
import com.emaki.domain.settings.SettingsImportOutcome
import com.emaki.domain.settings.SettingsTransferError
import com.emaki.domain.settings.SiteChoice
import com.emaki.domain.settings.ThemeMode
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [36], qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
class SettingsRouteTest {
    private val dispatcher = UnconfinedTestDispatcher()

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule(dispatcher)

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val defaultLabels = listOf(
        DownloadLabel(id = 1L, name = "默认", isDefault = true),
        DownloadLabel(id = 2L, name = "画集", isDefault = false),
    )

    private class Harness(
        val viewModel: SettingsViewModel,
        val settings: FakeSettingsRepository,
        val maintenance: FakeMaintenanceRepository,
        val diagnostics: FakeNetworkDiagnosticsRepository,
        val transfer: FakeSettingsTransferRepository,
        val backup: FakeBackupRepository,
        val migration: FakeDownloadMigrationRepository,
        val uploaderBlocks: FakeUploaderBlockRepository,
        val diagnosticsPackage: FakeDiagnosticsPackageRepository,
    )

    private fun setRoute(
        settings: AppSettings = AppSettings(),
        labels: List<DownloadLabel> = defaultLabels,
        diagnostics: NetworkDiagnostics = NetworkDiagnostics(),
        compact: Boolean = true,
        expanded: Boolean = false,
        appVersionName: String = "0.1.0",
        appVersionCode: Int = 1,
        isDebugBuild: Boolean = true,
        configureTransfer: FakeSettingsTransferRepository.() -> Unit = {},
        configureMaintenance: FakeMaintenanceRepository.() -> Unit = {},
        configureBackup: FakeBackupRepository.() -> Unit = {},
        configureMigration: FakeDownloadMigrationRepository.() -> Unit = {},
        configureUploaderBlocks: FakeUploaderBlockRepository.() -> Unit = {},
        configureDiagnosticsPackage: FakeDiagnosticsPackageRepository.() -> Unit = {},
        configureUpdate: FakeAppUpdateRepository.() -> Unit = {},
    ): Harness {
        val settingsRepository = FakeSettingsRepository(settings)
        val downloadRepository = FakeDownloadRepository().apply { labelsFlow.value = labels }
        val maintenanceRepository = FakeMaintenanceRepository().apply(configureMaintenance)
        val diagnosticsRepository = FakeNetworkDiagnosticsRepository(diagnostics)
        val transferRepository = FakeSettingsTransferRepository().apply(configureTransfer)
        val backupRepository = FakeBackupRepository().apply(configureBackup)
        val migrationRepository = FakeDownloadMigrationRepository().apply(configureMigration)
        val uploaderBlockRepository = FakeUploaderBlockRepository().apply(configureUploaderBlocks)
        val diagnosticsPackageRepository =
            FakeDiagnosticsPackageRepository().apply(configureDiagnosticsPackage)
        val updateRepository = FakeAppUpdateRepository().apply(configureUpdate)
        val viewModel = SettingsViewModel(
            settingsRepository,
            downloadRepository,
            maintenanceRepository,
            diagnosticsRepository,
            transferRepository,
            backupRepository,
            migrationRepository,
            uploaderBlockRepository,
            diagnosticsPackageRepository,
            updateRepository,
            Clock { 1_700_000_000_000L },
        )
        composeRule.setContent {
            EmakiTheme(themeMode = FolioThemeMode.Paper) {
                SettingsRoute(
                    viewModel = viewModel,
                    appVersionName = appVersionName,
                    appVersionCode = appVersionCode,
                    isDebugBuild = isDebugBuild,
                    compact = compact,
                    expanded = expanded,
                )
            }
        }
        composeRule.waitForIdle()
        return Harness(
            viewModel,
            settingsRepository,
            maintenanceRepository,
            diagnosticsRepository,
            transferRepository,
            backupRepository,
            migrationRepository,
            uploaderBlockRepository,
            diagnosticsPackageRepository,
        )
    }

    private fun richDiagnostics(): NetworkDiagnostics = NetworkDiagnostics(
        site = SiteChoice.EXHENTAI,
        siteHost = "exhentai.org",
        imageSource = ImageSourceDiagnostics(
            primary = ImageSourceChoice.HATH,
            active = ImageSourceChoice.EHGT,
            health = listOf(
                ImageSourceHealthSummary(ImageSourceChoice.HATH, consecutiveFailures = 2, coolingDown = true),
                ImageSourceHealthSummary(ImageSourceChoice.EHGT, consecutiveFailures = 0, coolingDown = false),
            ),
        ),
        dns = DnsDiagnostics(
            dohEnabled = true,
            endpoint = "https://dns.example/dns-query",
            endpointValid = true,
            dohHealthy = false,
            fallbackActive = true,
            lastFailureHost = "exhentai.org",
            lastFailureKind = "UnknownHostException",
            consecutiveFailures = 2,
        ),
        hosts = HostsDiagnostics(
            enabled = true,
            configuredCount = 2,
            acceptedCount = 1,
            rejected = listOf(
                HostsRejectSummary("evil.example", HostsRejectReason.HOST_NOT_ALLOWED),
            ),
        ),
        proxy = ProxyDiagnostics(
            mode = ProxyMode.MANUAL,
            host = "127.0.0.1",
            port = 7890,
            fallbackToSystem = false,
        ),
        rateLimitMaxConcurrent = 4,
        rateLimitCoolingHosts = listOf("exhentai.org"),
        recentFailures = listOf(
            NetworkFailureSummary(
                timestampMillis = 1_000L,
                client = "site",
                method = "GET",
                host = "exhentai.org",
                statusCode = 500,
                errorType = "Http",
                durationMillis = 120L,
                attempt = 1,
                maxAttempts = 2,
            ),
        ),
        verboseLogging = true,
    )

    @Test
    fun compactHomeShowsGroupsSummariesAndOpensCategory() {
        setRoute(
            settings = AppSettings(network = NetworkSettings(site = SiteChoice.EHENTAI)),
        )

        composeRule.onNodeWithTag("settings_screen").assertExists()
        composeRule.onNodeWithTag("settings_account_card").assertDoesNotExist()
        composeRule.onNodeWithTag("settings_home_account").assertDoesNotExist()
        composeRule.onAllNodesWithText("账号与登录").assertCountEquals(0)
        composeRule.onNodeWithText("跟随系统").assertExists()
        composeRule.onNodeWithText("E-Hentai").assertExists()
        composeRule.onNodeWithText("图片源 EHGT · DoH 关").assertExists()
        composeRule.onNodeWithText("0.1.0").assertExists()
        composeRule.onNodeWithText("通用").assertExists()
        composeRule.onNodeWithText("站点与网络").assertExists()
        composeRule.onNodeWithText("高级").assertExists()

        composeRule.onNodeWithTag("settings_home_site").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_category_page_site_network").assertExists()
        composeRule.onNodeWithTag("settings_row_network_account").assertDoesNotExist()
        composeRule.onNodeWithTag("settings_row_network_cookies").assertDoesNotExist()
        composeRule.onNodeWithTag("settings_back").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_home_site").assertExists()
    }

    @Test
    fun appearanceThemeSelectionPersistsAndUpdatesPreviewImmediately() {
        val harness = setRoute()

        composeRule.onNodeWithText("外观").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_category_page_general").assertExists()
        composeRule.onNodeWithText("主题预览 · 跟随系统").assertExists()
        composeRule.onNodeWithText("简体中文").assertExists()

        composeRule.onNodeWithText("墨").performClick()
        composeRule.waitForIdle()
        assertEquals(ThemeMode.INK, harness.settings.current.appearance.themeMode)
        composeRule.onNodeWithText("主题预览 · 墨").assertExists()

        composeRule.onNodeWithText("English").performClick()
        composeRule.waitForIdle()
        assertEquals(AppLanguage.EN, harness.settings.current.appearance.language)

        composeRule.onNodeWithTag("settings_back").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_home_appearance").assertExists()
    }

    @Test
    fun tagDisplayModeOptionsPersistFromAppearancePage() {
        val harness = setRoute()

        composeRule.onNodeWithText("外观").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_row_general_tag_display").performScrollTo()
        composeRule.onNodeWithText("英文").assertExists()
        composeRule.onNodeWithText("中文").assertExists()
        composeRule.onNodeWithText("双语").assertExists()
        assertEquals(TagDisplayMode.ENGLISH, harness.settings.current.appearance.tagDisplayMode)

        composeRule.onNodeWithText("双语").performClick()
        composeRule.waitForIdle()
        assertEquals(TagDisplayMode.BOTH, harness.settings.current.appearance.tagDisplayMode)

        composeRule.onNodeWithText("中文").performClick()
        composeRule.waitForIdle()
        assertEquals(TagDisplayMode.CHINESE, harness.settings.current.appearance.tagDisplayMode)
    }

    @Test
    fun galleryColumnOptionsOnPhoneOfferAutoAndOneToThreeColumns() {
        val harness = setRoute()

        composeRule.onNodeWithText("外观").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_row_general_gallery_columns").performScrollTo()
        composeRule.onNodeWithText("3 列").assertExists()
        composeRule.onNodeWithText("4 列").assertDoesNotExist()

        composeRule.onNodeWithText("3 列").performClick()
        composeRule.waitForIdle()
        assertEquals(3, harness.settings.current.appearance.galleryColumns)
    }

    @Test
    @Config(qualifiers = "zh-rCN-w1280dp-h800dp-xhdpi")
    fun galleryColumnOptionsOnWideScreensOfferAutoAndFourToSixColumns() {
        val harness = setRoute(compact = false, expanded = true)

        composeRule.onNodeWithTag("settings_row_general_gallery_columns").performScrollTo()
        composeRule.onNodeWithText("4 列").assertExists()
        composeRule.onNodeWithText("5 列").assertExists()
        composeRule.onNodeWithText("6 列").assertExists()
        composeRule.onNodeWithText("1 列").assertDoesNotExist()

        composeRule.onNodeWithText("5 列").performClick()
        composeRule.waitForIdle()
        assertEquals(5, harness.settings.current.appearance.galleryColumns)
    }

    @Test
    fun readingControlsPersistAndResetOnlyCurrentGroup() {
        val harness = setRoute(
            settings = AppSettings(
                appearance = AppearanceSettings(themeMode = ThemeMode.INK),
                reading = ReadingSettings(
                    brightnessPercent = 30,
                    keepScreenOn = false,
                    preloadNextPage = false,
                ),
                download = DownloadSettings(concurrentTasks = 6),
            ),
        )

        composeRule.onNodeWithText("阅读设置").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_category_page_reading").assertExists()
        composeRule.onNodeWithText("双页").assertDoesNotExist()
        composeRule.onNodeWithText("左右").assertIsSelected()
        composeRule.onNodeWithText("上下").assertExists()

        composeRule.onNodeWithText("上下").performClick()
        composeRule.waitForIdle()
        assertEquals(PageTurningMode.VERTICAL, harness.settings.current.reading.pageTurningMode)

        composeRule.onNodeWithText("原图").performClick()
        composeRule.waitForIdle()
        assertEquals(PageScaleMode.ORIGINAL, harness.settings.current.reading.scaleMode)

        composeRule.onNodeWithText("左→右").performClick()
        composeRule.waitForIdle()
        assertEquals(ReadingDirection.LEFT_TO_RIGHT, harness.settings.current.reading.direction)

        composeRule.onNodeWithTag("settings_reading_keep_screen_on").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertTrue(harness.settings.current.reading.keepScreenOn)

        composeRule.onNodeWithTag("settings_reading_status_bar").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertFalse(harness.settings.current.reading.showStatusBar)

        composeRule.onNodeWithTag("settings_reading_volume_keys").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertTrue(harness.settings.current.reading.volumeKeysTurnPage)

        composeRule.onNodeWithTag("settings_reading_preload").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertTrue(harness.settings.current.reading.preloadNextPage)

        composeRule.onNodeWithTag("settings_reading_auto_turn").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertTrue(harness.settings.current.reading.autoTurnEnabled)
        composeRule.onNodeWithTag("settings_reading_auto_turn_interval_slider")
            .performScrollTo()
            .performTouchInput {
                click(Offset(width * 0.5f, height / 2f))
            }
        composeRule.waitForIdle()
        assertEquals(31, harness.settings.current.reading.autoTurnIntervalSeconds)

        composeRule.onNodeWithText("512 MB").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(512, harness.settings.current.reading.cacheLimitMb)

        composeRule.onNodeWithTag("settings_reading_brightness_slider")
            .performScrollTo()
            .performTouchInput {
                click(Offset(width * 0.9f, height / 2f))
            }
        composeRule.waitForIdle()
        assertTrue(harness.settings.current.reading.brightnessPercent >= 85)

        composeRule.onNodeWithTag("settings_reset_reading").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(ReadingSettings(), harness.settings.current.reading)
        assertEquals(ThemeMode.INK, harness.settings.current.appearance.themeMode)
        assertEquals(6, harness.settings.current.download.concurrentTasks)
        composeRule.onNodeWithText("已恢复「阅读设置」默认设置，仅影响当前分组。").assertExists()

        composeRule.onNodeWithTag("settings_notice_dismiss").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_notice").assertDoesNotExist()

        composeRule.onNodeWithTag("settings_back").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_home_reading").assertExists()
    }

    @Test
    @Config(qualifiers = "zh-rCN-w1280dp-h800dp-xhdpi")
    fun wideScreensKeepDoublePageOption() {
        val harness = setRoute(
            settings = AppSettings(reading = ReadingSettings(pageTurningMode = PageTurningMode.HORIZONTAL)),
            compact = false,
            expanded = true,
        )

        composeRule.onNodeWithTag("settings_category_reading").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_row_reading_page_mode").performScrollTo()
        composeRule.onNodeWithText("双页").assertExists()

        composeRule.onNodeWithText("双页").performClick()
        composeRule.waitForIdle()
        assertEquals(PageTurningMode.DOUBLE_PAGE, harness.settings.current.reading.pageTurningMode)
    }

    @Test
    fun downloadSettingsPersistAndShowHonestStorageInfo() {
        val harness = setRoute()

        composeRule.onNodeWithText("下载设置").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_category_page_download").assertExists()
        composeRule.onNodeWithTag("settings_download_concurrency_value").assertTextEquals("3")

        composeRule.onNodeWithTag("settings_download_concurrency_plus").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_download_concurrency_value").assertTextEquals("4")
        assertEquals(4, harness.settings.current.download.concurrentTasks)

        composeRule.onNodeWithTag("settings_download_concurrency_minus").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_download_concurrency_value").assertTextEquals("3")
        assertEquals(3, harness.settings.current.download.concurrentTasks)

        composeRule.onNodeWithText("默认标签").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_label_picker").assertExists()
        composeRule.onNodeWithTag("settings_label_option_2").performClick()
        composeRule.waitForIdle()
        assertEquals(2L, harness.settings.current.download.defaultLabelId)
        composeRule.onNodeWithTag("settings_label_picker").assertDoesNotExist()
        composeRule.onNodeWithText("画集").assertExists()

        composeRule.onNodeWithText("存储位置").performScrollTo()
        composeRule.onNodeWithText("应用私有目录").assertExists()
        composeRule.onNodeWithText("命名规则").assertExists()
        composeRule.onNodeWithText("{gid}_{title}").assertExists()

        composeRule.onNodeWithTag("settings_reset_download").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(DownloadSettings(), harness.settings.current.download)
        composeRule.onNodeWithTag("settings_download_concurrency_value").assertTextEquals("3")
        composeRule.onNodeWithText("默认").assertExists()
        composeRule.onNodeWithText("已恢复「下载设置」默认设置，仅影响当前分组。").assertExists()
    }

    @Test
    fun downloadNamingRulePickerAndStorageMigrationDialogPersistAndRollBack() {
        val harness = setRoute(
            settings = AppSettings(
                download = DownloadSettings(
                    storageLocation = "content://com.android.externalstorage.documents/tree/primary%3AEmaki",
                ),
            ),
        )

        composeRule.onNodeWithText("下载设置").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("自定义目录 · primary:Emaki").performScrollTo().assertExists()

        composeRule.onNodeWithTag("settings_row_download_naming_rule").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_naming_rule_picker").assertExists()
        composeRule.onNodeWithTag("settings_naming_rule_option_TITLE").performClick()
        composeRule.waitForIdle()
        assertEquals(DownloadNamingRule.TITLE, harness.settings.current.download.namingRule)
        composeRule.onNodeWithTag("settings_naming_rule_picker").assertDoesNotExist()
        composeRule.onNodeWithText("{title}").assertExists()

        val treeUri = "content://com.android.externalstorage.documents/tree/primary%3ADownloads"
        harness.viewModel.prepareStorageMigration(treeUri)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_storage_migration_dialog").assertExists()
        composeRule.onNodeWithText("迁移到自定义目录").assertExists()

        harness.migration.result = AppResult.Failure(
            AppError.Storage(DownloadMigrationErrors.VERIFY_FAILED),
        )
        composeRule.onNodeWithTag("settings_storage_migration_confirm").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_storage_migration_error").assertExists()
        composeRule.onNodeWithText("校验失败（回读内容不一致），已回滚本次写入。").assertExists()
        composeRule.onNodeWithTag("settings_storage_migration_cancel").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_storage_migration_dialog").assertDoesNotExist()
        assertEquals(listOf(treeUri), harness.migration.requestedTreeUris)

        harness.migration.result = AppResult.Success(
            DownloadMigrationResult(exportedTasks = 1, exportedFiles = 2, exportedBytes = 2048L),
        )
        harness.viewModel.prepareStorageMigration(treeUri)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_storage_migration_confirm").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_storage_migration_dialog").assertDoesNotExist()
        composeRule.onNodeWithText("已迁移 1 个已完成下载（2 个文件，2 KB）到自定义目录并校验通过，已记录存储位置。")
            .assertExists()
    }

    @Test
    fun advancedBackupStorageUsageAndOrphanCleanupAreInteractive() {
        val usage = StorageUsage(
            downloadBytes = 12L * 1024L * 1024L,
            cacheBytes = 3L * 1024L * 1024L,
            databaseBytes = 512L * 1024L,
            apkBytes = 31L * 1024L * 1024L,
            orphanFiles = 3,
            orphanBytes = 1_500L,
        )
        val harness = setRoute(
            configureMaintenance = {
                storageUsageResult = AppResult.Success(usage)
                orphanCleanupResult = AppResult.Success(
                    OrphanCleanupResult(removedFiles = 3, removedDirs = 1, freedBytes = 1_500L),
                )
            },
            configureBackup = {
                exportResult = AppResult.Success("{\"format\":\"emaki.backup\",\"version\":1}")
                importOutcome = AppResult.Success(
                    BackupImportOutcome.Imported(
                        BackupRestoreSummary(
                            settingsRestored = true,
                            historyRestored = 1,
                            labelsRestored = 1,
                            tasksRestored = 1,
                            pagesRestored = 2,
                        ),
                    ),
                )
            },
        )

        composeRule.onNodeWithTag("settings_home_advanced").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("settings_storage_usage_card").performScrollTo().assertExists()
        composeRule.onNodeWithTag("settings_storage_usage_download_value").performScrollTo().assertTextEquals("12 MB")
        composeRule.onNodeWithTag("settings_storage_usage_cache_value").assertTextEquals("3 MB")
        composeRule.onNodeWithTag("settings_storage_usage_database_value").assertTextEquals("512 KB")
        composeRule.onNodeWithTag("settings_storage_usage_apk_value").assertTextEquals("31 MB")
        composeRule.onNodeWithTag("settings_storage_usage_total_value").assertTextEquals("46.5 MB")
        composeRule.onNodeWithTag("settings_storage_usage_orphans").assertTextEquals("孤儿文件 3 个 · 1.5 KB")

        composeRule.onNodeWithTag("settings_row_advanced_clean_orphans").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_confirm_dialog").assertExists()
        composeRule.onNodeWithText("清理孤儿下载文件？").assertExists()
        composeRule.onNodeWithTag("settings_confirm_cancel").performClick()
        composeRule.waitForIdle()
        assertEquals(0, harness.maintenance.cleanOrphanCalls)
        composeRule.onNodeWithTag("settings_row_advanced_clean_orphans").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_confirm_action").performClick()
        composeRule.waitForIdle()
        assertEquals(1, harness.maintenance.cleanOrphanCalls)
        composeRule.onNodeWithText("已清理孤儿下载文件 3 个（1.5 KB），不影响进行中与已完成下载。")
            .assertExists()

        harness.viewModel.exportBackupTo { payload -> payload == "{\"format\":\"emaki.backup\",\"version\":1}" }
        composeRule.waitForIdle()
        assertEquals(1, harness.backup.exportCalls)
        composeRule.onNodeWithText("备份已导出到所选文件。").assertExists()
        harness.viewModel.exportBackupTo { false }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("导出备份失败，未写入文件。").assertExists()

        harness.viewModel.openBackupImport("{\"backup\":true}", "emaki-backup.json")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_backup_import_dialog").assertExists()
        composeRule.onNodeWithTag("settings_backup_import_file").assertTextEquals("文件：emaki-backup.json")
        composeRule.onNodeWithTag("settings_backup_import_submit").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_backup_import_dialog").assertDoesNotExist()
        composeRule.onNodeWithText(
            "备份已恢复：历史 1、书签 0、收藏夹 0、收藏 0、订阅 0、屏蔽上传者 0、标签 1、下载任务 1；设置已恢复。",
        ).assertExists()

        harness.backup.importOutcome = AppResult.Success(
            BackupImportOutcome.Rejected(BackupError.CHECKSUM_MISMATCH),
        )
        harness.viewModel.openBackupImport("tampered", "bad.json")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_backup_import_submit").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_backup_import_error").assertExists()
        composeRule.onNodeWithText("备份文件校验和不匹配，文件可能已损坏或被修改。").assertExists()
        composeRule.onNodeWithTag("settings_backup_import_cancel").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_backup_import_dialog").assertDoesNotExist()
    }

    @Test
    fun downloadConcurrencyStepperRespectsBounds() {
        val harness = setRoute(
            settings = AppSettings(download = DownloadSettings(concurrentTasks = 1)),
        )

        composeRule.onNodeWithText("下载设置").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_download_concurrency_minus").assertIsNotEnabled()
        composeRule.onNodeWithTag("settings_download_concurrency_plus").assertIsEnabled()

        composeRule.onNodeWithTag("settings_download_concurrency_plus").performClick()
        composeRule.waitForIdle()
        assertEquals(2, harness.settings.current.download.concurrentTasks)
        composeRule.onNodeWithTag("settings_download_concurrency_minus").assertIsEnabled()
    }

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h540dp-xhdpi")
    fun searchFiltersResultsLocatesTargetInSubpageAndBackClosesSearch() {
        setRoute()

        composeRule.onNodeWithTag("settings_search").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_search_page").assertExists()

        composeRule.onNodeWithTag("settings_search_input").performTextInput("亮度")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_search_result_reading_brightness").assertExists()
        composeRule.onNodeWithTag("settings_search_result_general_theme").assertDoesNotExist()

        composeRule.onNodeWithTag("settings_search_result_reading_brightness").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_search_page").assertDoesNotExist()
        composeRule.onNodeWithTag("settings_category_page_reading").assertExists()
        composeRule.onNodeWithTag("settings_row_reading_brightness").assertIsDisplayed()

        composeRule.onNodeWithTag("settings_back").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_home_appearance").assertExists()

        composeRule.onNodeWithTag("settings_search").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_search_input").performTextInput("zzzz")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_search_empty").assertExists()

        composeRule.onNodeWithTag("settings_search_back").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_home_appearance").assertExists()
    }

    @Test
    fun siteNetworkPageShowsDiagnosticsAndEditsNetworkSettings() {
        val harness = setRoute(
            settings = AppSettings(network = NetworkSettings(site = SiteChoice.EXHENTAI)),
            diagnostics = richDiagnostics(),
        )

        composeRule.onNodeWithTag("settings_home_site").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_category_page_site_network").assertExists()
        composeRule.onNodeWithTag("settings_site_ex_hint").assertExists()

        composeRule.onNodeWithText("ExHentai · exhentai.org").assertExists()
        composeRule.onNodeWithText("主 HATH · 当前 EHGT").assertExists()
        composeRule.onNodeWithText("HATH：冷却中").assertExists()
        composeRule.onNodeWithText("失败回退系统 DNS · 连续失败 2 次").assertExists()
        composeRule.onNodeWithText("https://dns.example/dns-query").assertExists()
        composeRule.onNodeWithText("最近 DoH 失败：exhentai.org（UnknownHostException）").assertExists()
        composeRule.onNodeWithText("已启用 · 接受 1 / 2 条").assertExists()
        composeRule.onNodeWithText("忽略 evil.example：不在白名单").assertExists()
        composeRule.onNodeWithText("127.0.0.1:7890").assertExists()
        composeRule.onNodeWithText("每主机并发上限 4").assertExists()
        composeRule.onNodeWithText("冷却主机：exhentai.org").assertExists()
        composeRule.onNodeWithTag("settings_diagnostics_verbose").assertExists()
        composeRule.onNodeWithText("详细网络日志").assertExists()
        composeRule.onNodeWithText("exhentai.org · GET HTTP 500 · 120 ms · 尝试 1/2").assertExists()

        val refreshesBefore = harness.diagnostics.refreshCount
        composeRule.onNodeWithTag("settings_diagnostics_refresh").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertTrue(harness.diagnostics.refreshCount > refreshesBefore)

        composeRule.onNodeWithText("E-Hentai").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(SiteChoice.EHENTAI, harness.settings.current.network.site)
        composeRule.onNodeWithTag("settings_site_ex_hint").assertDoesNotExist()
        composeRule.onNodeWithText("网络配置已更新，后续请求按新策略执行；已加载的页面需重新加载后生效。").assertExists()

        composeRule.onNodeWithText("HATH").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(ImageSourceChoice.HATH, harness.settings.current.network.imageSource)
        composeRule.onNodeWithText("H@H 缓存节点（hath.network）").assertExists()

        composeRule.onNodeWithTag("settings_network_doh_switch").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertTrue(harness.settings.current.network.dohEnabled)

        composeRule.onNodeWithText("DoH 端点").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_doh_editor").assertExists()
        composeRule.onNodeWithTag("settings_doh_input").performTextReplacement("http://insecure.example/dns-query")
        composeRule.onNodeWithTag("settings_doh_save").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_doh_error").assertExists()
        composeRule.onNodeWithText("端点必须使用 HTTPS").assertExists()
        assertEquals(NetworkSettings.DEFAULT_DOH_ENDPOINT, harness.settings.current.network.dohEndpoint)
        composeRule.onNodeWithTag("settings_doh_input").performTextReplacement("https://doh.example/dns-query")
        composeRule.onNodeWithTag("settings_doh_save").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_doh_editor").assertDoesNotExist()
        assertEquals("https://doh.example/dns-query", harness.settings.current.network.dohEndpoint)

        composeRule.onNodeWithTag("settings_network_proxy_switch").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_proxy_editor").assertExists()
        assertEquals(ProxyMode.SYSTEM, harness.settings.current.network.proxyMode)
        composeRule.onNodeWithTag("settings_proxy_save").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_proxy_host_error").assertExists()
        composeRule.onNodeWithTag("settings_proxy_port_error").assertExists()
        composeRule.onNodeWithTag("settings_proxy_host_input").performTextInput("127.0.0.1")
        composeRule.onNodeWithTag("settings_proxy_port_input").performTextInput("70000")
        composeRule.onNodeWithTag("settings_proxy_save").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("端口须为 1–65535 的整数").assertExists()
        composeRule.onNodeWithTag("settings_proxy_port_input").performTextReplacement("7890")
        composeRule.onNodeWithTag("settings_proxy_save").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_proxy_editor").assertDoesNotExist()
        assertEquals(ProxyMode.MANUAL, harness.settings.current.network.proxyMode)
        assertEquals("127.0.0.1", harness.settings.current.network.proxyHost)
        assertEquals(7890, harness.settings.current.network.proxyPort)
        composeRule.onNodeWithTag("settings_row_network_proxy_server").assertExists()

        composeRule.onNodeWithTag("settings_network_proxy_switch").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(ProxyMode.NONE, harness.settings.current.network.proxyMode)
        assertEquals("127.0.0.1", harness.settings.current.network.proxyHost)
        assertEquals(7890, harness.settings.current.network.proxyPort)

        composeRule.onNodeWithTag("settings_network_proxy_switch").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(ProxyMode.MANUAL, harness.settings.current.network.proxyMode)
        composeRule.onNodeWithTag("settings_proxy_editor").assertDoesNotExist()

        composeRule.onNodeWithTag("settings_network_builtin_hosts_switch").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertFalse(harness.settings.current.network.builtInHostsEnabled)
        composeRule.onNodeWithTag("settings_network_builtin_hosts_switch").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertTrue(harness.settings.current.network.builtInHostsEnabled)

        composeRule.onNodeWithTag("settings_network_hosts_switch").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertTrue(harness.settings.current.network.hostsOverrideEnabled)

        composeRule.onNodeWithText("Hosts 条目").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_hosts_editor").assertExists()
        composeRule.onNodeWithTag("settings_hosts_input")
            .performTextReplacement("e-hentai.org=203.0.113.10\noops")
        composeRule.onNodeWithTag("settings_hosts_save").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_hosts_error").assertExists()
        composeRule.onNodeWithText("第 2 行格式无效（应为 host=ip[,ip]）").assertExists()
        assertTrue(harness.settings.current.network.hostsOverrides.isEmpty())
        composeRule.onNodeWithTag("settings_hosts_input").performTextReplacement("e-hentai.org=203.0.113.10")
        composeRule.onNodeWithTag("settings_hosts_save").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_hosts_editor").assertDoesNotExist()
        assertEquals(
            listOf(HostsOverrideEntry("e-hentai.org", listOf("203.0.113.10"))),
            harness.settings.current.network.hostsOverrides,
        )
        composeRule.onNodeWithText("1 条").assertExists()

        composeRule.onNodeWithTag("settings_reset_site_network").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(NetworkSettings(), harness.settings.current.network)
        assertEquals(AdvancedSettings(), harness.settings.current.advanced)
        composeRule.onNodeWithText("已恢复「站点与网络」默认设置，仅影响当前分组。").assertExists()

        composeRule.onNodeWithTag("settings_back").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_home_site").assertExists()
    }

    @Test
    fun advancedPageExportsImportsClearsAndTogglesVerboseLogging() {
        val harness = setRoute(
            isDebugBuild = true,
            configureTransfer = {
                exportResult = AppResult.Success("{\"format\":\"emaki.settings\",\"version\":1}")
            },
        )

        composeRule.onNodeWithTag("settings_home_advanced").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_category_page_advanced").assertExists()
        composeRule.onNodeWithText("Debug").assertExists()

        composeRule.onNodeWithText("导出设置").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_export_dialog").assertExists()
        composeRule.onNodeWithTag("settings_export_payload").assertExists()
        composeRule.onNodeWithTag("settings_export_copy").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_export_dialog").assertDoesNotExist()
        composeRule.onNodeWithText("已复制导出内容到剪贴板。").assertExists()
        assertEquals(1, harness.transfer.exportCalls)

        composeRule.onNodeWithText("导入设置").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_import_dialog").assertExists()
        composeRule.onNodeWithTag("settings_import_input").performTextReplacement("{\"format\":\"emaki.settings\"}")
        composeRule.onNodeWithTag("settings_import_submit").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_import_dialog").assertDoesNotExist()
        composeRule.onNodeWithText("设置已导入并生效。").assertExists()
        assertEquals(listOf("{\"format\":\"emaki.settings\"}"), harness.transfer.importedPayloads)

        harness.transfer.importOutcome = AppResult.Success(
            SettingsImportOutcome.Rejected(SettingsTransferError.INVALID_VALUES),
        )
        composeRule.onNodeWithText("导入设置").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_import_input").performTextReplacement("broken")
        composeRule.onNodeWithTag("settings_import_submit").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_import_error").assertExists()
        composeRule.onNodeWithText("设置值无效或已损坏，未修改任何设置。").assertExists()
        composeRule.onNodeWithTag("settings_import_cancel").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_import_dialog").assertDoesNotExist()

        composeRule.onNodeWithText("清空缓存").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_confirm_dialog").assertExists()
        composeRule.onNodeWithText("清空缓存？").assertExists()
        composeRule.onNodeWithTag("settings_confirm_cancel").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_confirm_dialog").assertDoesNotExist()
        assertEquals(0, harness.maintenance.clearCacheCalls)
        composeRule.onNodeWithText("清空缓存").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_confirm_action").performClick()
        composeRule.waitForIdle()
        assertEquals(1, harness.maintenance.clearCacheCalls)
        composeRule.onNodeWithText("已清空缓存（仅缓存类数据与阅读缓存目录，收藏/历史/下载未受影响）。").assertExists()

        composeRule.onNodeWithText("清空阅读历史").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("清空阅读历史？").assertExists()
        composeRule.onNodeWithTag("settings_confirm_action").performClick()
        composeRule.waitForIdle()
        assertEquals(1, harness.maintenance.clearHistoryCalls)
        composeRule.onNodeWithText("已清空阅读历史。").assertExists()

        composeRule.onNodeWithTag("settings_advanced_verbose_logging").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertTrue(harness.settings.current.advanced.verboseNetworkLogging)
        composeRule.onNodeWithText("网络配置已更新，后续请求按新策略执行；已加载的页面需重新加载后生效。").assertExists()

        composeRule.onNodeWithTag("settings_reset_advanced").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertFalse(harness.settings.current.advanced.verboseNetworkLogging)
        composeRule.onNodeWithText("已恢复「高级设置」默认设置，仅影响当前分组。").assertExists()

        composeRule.onNodeWithTag("settings_back").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_home_advanced").assertExists()
    }

    @Test
    fun advancedFailurePathsSurfaceNotices() {
        val harness = setRoute(
            configureTransfer = { exportResult = AppResult.Failure(AppError.Storage("io")) },
            configureMaintenance = { clearHistoryResult = AppResult.Failure(AppError.Storage("locked")) },
        )

        composeRule.onNodeWithTag("settings_home_advanced").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText("导出设置").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_export_dialog").assertDoesNotExist()
        composeRule.onNodeWithText("导出设置失败，请稍后重试。").assertExists()

        composeRule.onNodeWithText("清空阅读历史").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_confirm_action").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("清理失败，请稍后重试；现有数据未改变。").assertExists()
        assertEquals(1, harness.maintenance.clearHistoryCalls)
    }

    @Test
    fun aboutPageShowsVersionLicensesPrivacyAndHonestProjectInfo() {
        setRoute(appVersionName = "0.1.0", appVersionCode = 7, isDebugBuild = false)

        composeRule.onNodeWithTag("settings_home_about").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_category_page_about").assertExists()
        composeRule.onNodeWithTag("settings_about_header").assertExists()
        composeRule.onNodeWithText("版本 0.1.0 · Release").assertExists()

        composeRule.onNodeWithTag("settings_about_version").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("0.1.0").assertExists()
        composeRule.onNodeWithTag("settings_about_version_code").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("7").assertExists()
        composeRule.onNodeWithTag("settings_about_build").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("settings_about_license").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("settings_about_check_update").performScrollTo().assertIsDisplayed()

        composeRule.onNodeWithTag("settings_about_project_icon").assertExists()
        composeRule.onNodeWithTag("settings_about_privacy").performScrollTo().assertIsDisplayed()
        for (index in 0..3) {
            composeRule.onNodeWithTag("settings_about_privacy_item_$index").assertExists()
        }
        composeRule.onNodeWithTag("settings_about_project").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("nervous0403/Emaki").assertExists()
        composeRule.onNodeWithTag("settings_about_license_emaki").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("settings_about_license_androidx").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("settings_about_license_jsoup").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("更新检查仅通过 GitHub Releases 获取最新版本信息，不发送任何账号或阅读数据。")
            .performScrollTo()
            .assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithText("GPL-3.0").fetchSemanticsNodes().isNotEmpty())
        assertTrue(composeRule.onAllNodesWithText("MIT").fetchSemanticsNodes().isNotEmpty())
        composeRule.onNodeWithTag("settings_reset_about").assertDoesNotExist()
    }

    @Test
    fun aboutCheckUpdateShowsReleaseDialogWhenNewerVersionExists() {
        setRoute(
            appVersionName = "1.0.0",
            configureUpdate = {
                result = AppResult.Success(
                    AppReleaseInfo(
                        version = "1.1.0",
                        tagName = "v1.1.0",
                        notes = "新增翻页动画与更新检查",
                        releaseUrl = "https://github.com/nervous0403/Emaki/releases/tag/v1.1.0",
                        downloadUrl = "https://example.com/emaki.apk",
                    ),
                )
            },
        )

        composeRule.onNodeWithTag("settings_home_about").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_about_check_update").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_update_dialog").assertExists()
        composeRule.onNodeWithTag("settings_update_dialog_version")
            .assertTextEquals("当前版本 1.0.0 → 最新版本 1.1.0")
        composeRule.onNodeWithTag("settings_update_dialog_notes").assertTextEquals("新增翻页动画与更新检查")
        composeRule.onNodeWithTag("settings_update_dialog_close").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_update_dialog").assertDoesNotExist()
    }

    @Test
    @Config(qualifiers = "zh-rCN-w1280dp-h360dp-xhdpi")
    fun expandedCanonicalSwitchesCategoryKeepsScrollAndShowsRealPages() {
        setRoute(
            compact = false,
            expanded = true,
        )

        composeRule.onNodeWithTag("settings_account_card").assertDoesNotExist()
        composeRule.onNodeWithTag("settings_category_general").assertIsSelected()
        composeRule.onNodeWithTag("settings_category_page_general").assertExists()

        composeRule.onNodeWithTag("settings_category_reading").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_category_reading").assertIsSelected()
        composeRule.onNodeWithTag("settings_category_page_reading").assertExists()

        composeRule.onNodeWithTag("settings_row_reading_preload").performScrollTo()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_row_reading_preload").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_row_reading_page_mode").assertIsNotDisplayed()

        composeRule.onNodeWithTag("settings_category_download").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_category_page_download").assertExists()

        composeRule.onNodeWithTag("settings_category_reading").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_row_reading_preload").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_row_reading_page_mode").assertIsNotDisplayed()

        composeRule.onNodeWithTag("settings_category_site_network").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_category_page_site_network").assertExists()
        composeRule.onNodeWithTag("settings_row_network_site").assertExists()
        composeRule.onNodeWithTag("settings_reset_site_network").assertExists()

        composeRule.onNodeWithTag("settings_category_advanced").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_category_page_advanced").assertExists()
        composeRule.onNodeWithTag("settings_row_advanced_export").assertExists()
        composeRule.onNodeWithTag("settings_reset_advanced").assertExists()

        composeRule.onNodeWithTag("settings_category_about").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_category_page_about").assertExists()
        composeRule.onNodeWithTag("settings_about_header").assertExists()
        composeRule.onNodeWithTag("settings_reset_about").assertDoesNotExist()
    }

    @Test
    @Config(qualifiers = "zh-rCN-w1280dp-h800dp-xhdpi")
    fun expandedSearchSelectsCategoryAndLabelPickerUsesDialog() {
        setRoute(compact = false, expanded = true)

        composeRule.onNodeWithTag("settings_search").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_search_input").performTextInput("并发")
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("settings_search_result_download_concurrency").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_category_page_download").assertExists()
        composeRule.onNodeWithTag("settings_category_download").assertIsSelected()

        composeRule.onNodeWithText("默认标签").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_label_picker").assertExists()
        composeRule.onNodeWithTag("settings_label_option_2").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_label_picker").assertDoesNotExist()

        composeRule.onNodeWithTag("settings_search").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_search_input").performTextReplacement("doh")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_search_result_network_doh").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_category_page_site_network").assertExists()
        composeRule.onNodeWithTag("settings_row_network_doh").assertExists()
    }

    @Test
    fun systemBackClosesSearchThenSubpageBeforeLeavingSettings() {
        setRoute()

        composeRule.onNodeWithText("外观").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_category_page_general").assertExists()

        pressBack()
        composeRule.onNodeWithTag("settings_home_appearance").assertExists()
        composeRule.onNodeWithTag("settings_category_page_general").assertDoesNotExist()

        composeRule.onNodeWithTag("settings_search").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_search_page").assertExists()

        pressBack()
        composeRule.onNodeWithTag("settings_search_page").assertDoesNotExist()
        composeRule.onNodeWithTag("settings_home_appearance").assertExists()
    }

    @Test
    fun advancedBlockedUploadersDialogUnblocksSingleAndAll() {
        val harness = setRoute(
            configureUploaderBlocks = { blocked.value = listOf("alice", "bob") },
        )

        composeRule.onNodeWithTag("settings_home_advanced").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_row_advanced_blocked_uploaders").performScrollTo().assertExists()
        composeRule.onNodeWithText("2 位").assertExists()

        composeRule.onNodeWithTag("settings_row_advanced_blocked_uploaders").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_blocked_uploaders_dialog").assertExists()
        composeRule.onNodeWithTag("settings_blocked_uploader_alice").assertExists()
        composeRule.onNodeWithTag("settings_blocked_uploader_bob").assertExists()

        composeRule.onNodeWithTag("settings_blocked_uploader_unblock_alice").performClick()
        composeRule.waitForIdle()
        assertEquals(listOf("alice"), harness.uploaderBlocks.unblockRequests)
        assertEquals(listOf("bob"), harness.uploaderBlocks.blocked.value)
        composeRule.onNodeWithTag("settings_blocked_uploader_alice").assertDoesNotExist()
        composeRule.onNodeWithText("已解除屏蔽：alice").assertExists()

        composeRule.onNodeWithTag("settings_blocked_uploaders_unblock_all").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_confirm_dialog").assertExists()
        composeRule.onNodeWithText("解除全部屏蔽？").assertExists()
        composeRule.onNodeWithTag("settings_confirm_action").performClick()
        composeRule.waitForIdle()
        assertTrue(harness.uploaderBlocks.blocked.value.isEmpty())
        composeRule.onNodeWithTag("settings_blocked_uploaders_empty").assertExists()
        composeRule.onNodeWithText("已解除全部屏蔽（1 位上传者）。").assertExists()

        composeRule.onNodeWithTag("settings_blocked_uploaders_close").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_blocked_uploaders_dialog").assertDoesNotExist()
        composeRule.onNodeWithTag("settings_row_advanced_blocked_uploaders").assertExists()

        // Failure keeps the uploader listed and surfaces an error notice.
        harness.uploaderBlocks.blocked.value = listOf("carol")
        harness.uploaderBlocks.onUnblock = { AppResult.Failure(AppError.Storage("io")) }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_row_advanced_blocked_uploaders").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_blocked_uploader_unblock_carol").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_blocked_uploader_carol").assertExists()
        composeRule.onNodeWithText("解除屏蔽失败，请稍后重试；现有数据未改变。").assertExists()
    }

    @Test
    fun advancedDiagnosticsExportShowsRedactedPayloadAndCopies() {
        val harness = setRoute(
            configureDiagnosticsPackage = {
                exportResult = AppResult.Success("{\"format\":\"emaki.diagnostics\",\"version\":1}")
            },
        )

        composeRule.onNodeWithTag("settings_home_advanced").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_row_advanced_diagnostics_export")
            .performScrollTo()
            .assertExists()
        composeRule.onNodeWithText("导出诊断包").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_diagnostics_export_dialog").assertExists()
        composeRule.onNodeWithTag("settings_diagnostics_export_payload").assertExists()
        assertEquals(1, harness.diagnosticsPackage.exportCalls)

        composeRule.onNodeWithTag("settings_diagnostics_export_copy").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_diagnostics_export_dialog").assertDoesNotExist()
        composeRule.onNodeWithText("已复制诊断包到剪贴板。").assertExists()

        harness.diagnosticsPackage.exportResult = AppResult.Failure(AppError.Storage("io"))
        composeRule.runOnUiThread { harness.viewModel.openDiagnosticsExport() }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_diagnostics_export_dialog").assertDoesNotExist()
        composeRule.onNodeWithText("生成诊断包失败，请稍后重试。").assertExists()
    }

    private fun pressBack() {
        composeRule.runOnUiThread {
            composeRule.activity.onBackPressedDispatcher.onBackPressed()
        }
        composeRule.waitForIdle()
    }
}
