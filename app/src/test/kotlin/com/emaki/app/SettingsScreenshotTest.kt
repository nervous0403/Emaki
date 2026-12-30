package com.emaki.app

import android.app.Application
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.emaki.core.designsystem.theme.EmakiTheme
import com.emaki.core.designsystem.theme.FolioThemeMode
import com.emaki.domain.settings.DohEndpointProblem
import com.emaki.domain.settings.DownloadNamingRule
import com.emaki.domain.settings.DownloadSettings
import com.emaki.domain.settings.ImageSourceChoice
import com.emaki.domain.settings.NetworkSettings
import com.emaki.domain.settings.ProxyMode
import com.emaki.domain.settings.SiteChoice
import com.emaki.feature.settings.BackupImportDialogState
import com.emaki.feature.settings.BackupImportError
import com.emaki.feature.settings.DohEditorState
import com.emaki.feature.settings.HostsEditorState
import com.emaki.feature.settings.ImportDialogState
import com.emaki.feature.settings.SettingsActions
import com.emaki.feature.settings.SettingsCategory
import com.emaki.feature.settings.SettingsConfirmAction
import com.emaki.feature.settings.SettingsImportError
import com.emaki.feature.settings.SettingsNotice
import com.emaki.feature.settings.SettingsScreen
import com.emaki.feature.settings.SettingsUiState
import com.emaki.feature.settings.StorageMigrationDialogState
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, sdk = [36])
class SettingsScreenshotTest {
    @get:Rule
    val composeRule = createComposeRule()

    private fun baseState(): SettingsUiState = staticSettingsState()

    private fun siteNetworkState(): SettingsUiState = staticSettingsState(
        selectedCategory = SettingsCategory.SITE_NETWORK,
        openCategory = SettingsCategory.SITE_NETWORK,
        network = NetworkSettings(
            site = SiteChoice.EXHENTAI,
            imageSource = ImageSourceChoice.HATH,
            dohEnabled = true,
            dohEndpoint = "https://dns.example/dns-query",
            proxyMode = ProxyMode.MANUAL,
            proxyHost = "127.0.0.1",
            proxyPort = 7890,
        ),
        diagnostics = staticSettingsDiagnostics(),
    )

    private fun advancedState(): SettingsUiState = staticSettingsState(
        selectedCategory = SettingsCategory.ADVANCED,
        openCategory = SettingsCategory.ADVANCED,
    )

    private fun aboutState(): SettingsUiState = staticSettingsState(
        selectedCategory = SettingsCategory.ABOUT,
        openCategory = SettingsCategory.ABOUT,
    )

    private val sampleExportPayload = """
        {
          "format": "emaki.settings",
          "version": 1,
          "exportedAt": 1766000000000,
          "appearance": { "themeMode": "SYSTEM", "language": "SYSTEM" },
          "reading": { "pageTurningMode": "DOUBLE_PAGE", "cacheLimitMb": 256 },
          "download": { "concurrentTasks": 3, "defaultLabelId": 1 },
          "network": { "site": "E-HENTAI", "dohEnabled": false },
          "advanced": { "verboseNetworkLogging": false }
        }
    """.trimIndent()

    private val sampleDiagnosticsPayload = """
        {
          "format": "emaki.diagnostics",
          "version": 1,
          "generatedAt": 1766000000000,
          "app": { "versionName": "1.0.0-rc.3", "versionCode": 1000003, "buildType": "release" },
          "device": { "sdkInt": 35 },
          "redacted": ["cookies", "uconfig", "url_tokens", "request_headers", "page_content"],
          "network": {
            "site": "EHENTAI",
            "siteHost": "e-hentai.org",
            "proxy": { "mode": "MANUAL", "host": "127.0.0.1", "port": 7890, "fallbackToSystem": false },
            "recentFailures": []
          },
          "parseFailures": [
            { "timestampMillis": 1766000000000, "pageType": "gallery", "missingFields": ["items"] }
          ]
        }
    """.trimIndent()

    private fun capture(
        theme: FolioThemeMode,
        fileName: String,
        state: SettingsUiState,
        compact: Boolean = true,
        expanded: Boolean = false,
        appVersionCode: Int = 1,
        isDebugBuild: Boolean = false,
    ) {
        composeRule.setContent {
            EmakiTheme(themeMode = theme) {
                SettingsScreen(
                    state = state,
                    actions = SettingsActions(),
                    appVersionName = "0.1.0",
                    appVersionCode = appVersionCode,
                    isDebugBuild = isDebugBuild,
                    compact = compact,
                    expanded = expanded,
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("src/test/screenshots/$fileName")
    }

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun compactPaper() = capture(FolioThemeMode.Paper, "settings_compact_paper.png", baseState())

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun compactInk() = capture(FolioThemeMode.Ink, "settings_compact_ink.png", baseState())

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun compactBlack() = capture(FolioThemeMode.Black, "settings_compact_black.png", baseState())

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun compactAppearancePaper() = capture(
        FolioThemeMode.Paper,
        "settings_compact_appearance_paper.png",
        baseState().copy(openCategory = SettingsCategory.GENERAL),
    )

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun compactReadingPaper() = capture(
        FolioThemeMode.Paper,
        "settings_compact_reading_paper.png",
        baseState().copy(openCategory = SettingsCategory.READING),
    )

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun compactReadingInk() = capture(
        FolioThemeMode.Ink,
        "settings_compact_reading_ink.png",
        baseState().copy(openCategory = SettingsCategory.READING),
    )

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun compactReadingBlack() = capture(
        FolioThemeMode.Black,
        "settings_compact_reading_black.png",
        baseState().copy(openCategory = SettingsCategory.READING),
    )

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun compactDownloadPaper() = capture(
        FolioThemeMode.Paper,
        "settings_compact_download_paper.png",
        baseState().copy(openCategory = SettingsCategory.DOWNLOAD),
    )

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun compactLabelPickerPaper() = capture(
        FolioThemeMode.Paper,
        "settings_compact_label_picker_paper.png",
        baseState().copy(openCategory = SettingsCategory.DOWNLOAD, labelPickerOpen = true),
    )

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun compactResetNoticePaper() = capture(
        FolioThemeMode.Paper,
        "settings_compact_reset_notice_paper.png",
        baseState().copy(
            openCategory = SettingsCategory.READING,
            notice = SettingsNotice.Reset(SettingsCategory.READING),
        ),
    )

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun compactSearchPaper() = capture(
        FolioThemeMode.Paper,
        "settings_compact_search_paper.png",
        baseState().copy(searchOpen = true),
    )

    @Test
    @Config(qualifiers = "zh-rCN-w700dp-h900dp-xhdpi")
    fun mediumPaper() = capture(
        FolioThemeMode.Paper,
        "settings_medium_paper.png",
        baseState(),
        compact = false,
    )

    @Test
    @Config(qualifiers = "zh-rCN-w1280dp-h800dp-xhdpi")
    fun expandedPaper() = capture(
        FolioThemeMode.Paper,
        "settings_expanded_paper.png",
        baseState().copy(selectedCategory = SettingsCategory.READING),
        compact = false,
        expanded = true,
    )

    @Test
    @Config(qualifiers = "zh-rCN-w1280dp-h800dp-xhdpi")
    fun expandedInk() = capture(
        FolioThemeMode.Ink,
        "settings_expanded_ink.png",
        baseState().copy(selectedCategory = SettingsCategory.READING),
        compact = false,
        expanded = true,
    )

    @Test
    @Config(qualifiers = "zh-rCN-w1280dp-h800dp-xhdpi")
    fun expandedBlack() = capture(
        FolioThemeMode.Black,
        "settings_expanded_black.png",
        baseState().copy(selectedCategory = SettingsCategory.READING),
        compact = false,
        expanded = true,
    )

    @Test
    @Config(qualifiers = "zh-rCN-w1280dp-h800dp-xhdpi")
    fun expandedGeneralPaper() = capture(
        FolioThemeMode.Paper,
        "settings_expanded_general_paper.png",
        baseState().copy(selectedCategory = SettingsCategory.GENERAL),
        compact = false,
        expanded = true,
    )

    @Test
    @Config(qualifiers = "zh-rCN-w1280dp-h800dp-xhdpi")
    fun expandedDownloadPaper() = capture(
        FolioThemeMode.Paper,
        "settings_expanded_download_paper.png",
        baseState().copy(selectedCategory = SettingsCategory.DOWNLOAD),
        compact = false,
        expanded = true,
    )

    @Test
    @Config(qualifiers = "zh-rCN-w1280dp-h800dp-xhdpi")
    fun expandedSearchPaper() = capture(
        FolioThemeMode.Paper,
        "settings_expanded_search_paper.png",
        baseState().copy(selectedCategory = SettingsCategory.READING, searchOpen = true),
        compact = false,
        expanded = true,
    )

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun compactSiteNetworkPaper() = capture(
        FolioThemeMode.Paper,
        "settings_compact_site_network_paper.png",
        siteNetworkState(),
    )

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun compactSiteNetworkInk() = capture(
        FolioThemeMode.Ink,
        "settings_compact_site_network_ink.png",
        siteNetworkState(),
    )

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun compactDohEditorPaper() = capture(
        FolioThemeMode.Paper,
        "settings_compact_doh_editor_paper.png",
        siteNetworkState().copy(
            dohEditor = DohEditorState(
                endpoint = "http://dns.example/dns-query",
                problem = DohEndpointProblem.HTTPS_REQUIRED,
            ),
        ),
    )

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun compactHostsEditorPaper() = capture(
        FolioThemeMode.Paper,
        "settings_compact_hosts_editor_paper.png",
        siteNetworkState().copy(
            hostsEditor = HostsEditorState(
                text = "e-hentai.org=203.0.113.10\noops",
                invalidLines = listOf(2),
            ),
        ),
    )

    private fun blockedUploadersState(): SettingsUiState = staticSettingsState(
        selectedCategory = SettingsCategory.ADVANCED,
        openCategory = SettingsCategory.ADVANCED,
        blockedUploaders = listOf("bulk_uploader", "maverih345456"),
        blockedUploadersOpen = true,
    )

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun compactBlockedUploadersDialogPaper() =
        capture(FolioThemeMode.Paper, "settings_compact_blocked_uploaders_paper.png", blockedUploadersState())

    @Test
    @Config(qualifiers = "zh-rCN-w1280dp-h800dp-xhdpi")
    fun expandedBlockedUploadersDialogPaper() = capture(
        FolioThemeMode.Paper,
        "settings_expanded_blocked_uploaders_paper.png",
        blockedUploadersState(),
        compact = false,
        expanded = true,
    )

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun compactAdvancedPaper() = capture(
        FolioThemeMode.Paper,
        "settings_compact_advanced_paper.png",
        advancedState(),
    )

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun compactAdvancedConfirmBlack() = capture(
        FolioThemeMode.Black,
        "settings_compact_advanced_confirm_black.png",
        advancedState().copy(confirmAction = SettingsConfirmAction.CLEAR_CACHE),
    )

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun compactImportDialogPaper() = capture(
        FolioThemeMode.Paper,
        "settings_compact_import_dialog_paper.png",
        advancedState().copy(
            importDialog = ImportDialogState(
                text = "{\"format\":\"emaki.settings\",\"version\":9}",
                error = SettingsImportError.UNSUPPORTED_VERSION,
            ),
        ),
    )

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun compactExportDialogPaper() = capture(
        FolioThemeMode.Paper,
        "settings_compact_export_dialog_paper.png",
        advancedState().copy(exportPayload = sampleExportPayload),
    )

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun compactDiagnosticsExportDialogPaper() = capture(
        FolioThemeMode.Paper,
        "settings_compact_diagnostics_export_dialog_paper.png",
        advancedState().copy(diagnosticsExportPayload = sampleDiagnosticsPayload),
    )

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun compactAboutPaper() = capture(
        FolioThemeMode.Paper,
        "settings_compact_about_paper.png",
        aboutState(),
    )

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun compactAboutInk() = capture(
        FolioThemeMode.Ink,
        "settings_compact_about_ink.png",
        aboutState(),
    )

    @Test
    @Config(qualifiers = "zh-rCN-w1280dp-h800dp-xhdpi")
    fun expandedSiteNetworkPaper() = capture(
        FolioThemeMode.Paper,
        "settings_expanded_site_network_paper.png",
        siteNetworkState(),
        compact = false,
        expanded = true,
    )

    @Test
    @Config(qualifiers = "zh-rCN-w1280dp-h800dp-xhdpi")
    fun expandedAdvancedPaper() = capture(
        FolioThemeMode.Paper,
        "settings_expanded_advanced_paper.png",
        advancedState(),
        compact = false,
        expanded = true,
    )

    @Test
    @Config(qualifiers = "zh-rCN-w1280dp-h800dp-xhdpi")
    fun expandedDiagnosticsExportDialogPaper() = capture(
        FolioThemeMode.Paper,
        "settings_expanded_diagnostics_export_dialog_paper.png",
        advancedState().copy(diagnosticsExportPayload = sampleDiagnosticsPayload),
        compact = false,
        expanded = true,
    )

    @Test
    @Config(qualifiers = "zh-rCN-w1280dp-h800dp-xhdpi")
    fun expandedAboutPaper() = capture(
        FolioThemeMode.Paper,
        "settings_expanded_about_paper.png",
        aboutState(),
        compact = false,
        expanded = true,
    )

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun compactOrphansConfirmBlack() = capture(
        FolioThemeMode.Black,
        "settings_compact_advanced_orphans_confirm_black.png",
        advancedState().copy(confirmAction = SettingsConfirmAction.CLEAN_ORPHANS),
    )

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun compactBackupImportDialogPaper() = capture(
        FolioThemeMode.Paper,
        "settings_compact_backup_import_dialog_paper.png",
        advancedState().copy(
            backupImportDialog = BackupImportDialogState(
                payload = "{\"format\":\"emaki.backup\",\"version\":1}",
                fileName = "emaki-backup-20261225-101500.json",
                error = BackupImportError.CHECKSUM_MISMATCH,
            ),
        ),
    )

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun compactDownloadCustomStoragePaper() = capture(
        FolioThemeMode.Paper,
        "settings_compact_download_custom_paper.png",
        baseState().copy(
            openCategory = SettingsCategory.DOWNLOAD,
            download = DownloadSettings(
                storageLocation = "content://com.android.externalstorage.documents/tree/primary%3AEmaki",
                namingRule = DownloadNamingRule.TITLE_AND_GID,
            ),
        ),
    )

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun compactNamingRulePickerPaper() = capture(
        FolioThemeMode.Paper,
        "settings_compact_naming_rule_picker_paper.png",
        baseState().copy(
            openCategory = SettingsCategory.DOWNLOAD,
            namingRulePickerOpen = true,
        ),
    )

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun compactStorageMigrationDialogPaper() = capture(
        FolioThemeMode.Paper,
        "settings_compact_storage_migration_dialog_paper.png",
        baseState().copy(
            openCategory = SettingsCategory.DOWNLOAD,
            storageMigration = StorageMigrationDialogState(
                treeUri = "content://com.android.externalstorage.documents/tree/primary%3AEmaki",
            ),
        ),
    )
}
