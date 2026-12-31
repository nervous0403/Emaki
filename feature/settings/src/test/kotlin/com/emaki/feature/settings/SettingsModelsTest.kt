package com.emaki.feature.settings

import com.emaki.domain.download.DownloadLabel
import com.emaki.domain.maintenance.BackupError
import com.emaki.domain.maintenance.BackupRestoreSummary
import com.emaki.domain.maintenance.DownloadMigrationErrors
import com.emaki.domain.maintenance.OrphanCleanupResult
import com.emaki.domain.maintenance.StorageUsage
import com.emaki.domain.settings.DownloadNamingRule
import com.emaki.domain.settings.DownloadSettings
import com.emaki.domain.settings.ImageSourceChoice
import com.emaki.domain.settings.ProxyMode
import com.emaki.domain.settings.SettingsGroup
import com.emaki.domain.settings.SettingsTransferError
import com.emaki.domain.settings.SiteChoice
import com.emaki.domain.settings.TagDisplayMode
import com.emaki.domain.settings.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsModelsTest {
    @Test
    fun canonicalCategoriesKeepOrderAndResetGroupMapping() {
        assertEquals(
            listOf(
                SettingsCategory.GENERAL,
                SettingsCategory.READING,
                SettingsCategory.DOWNLOAD,
                SettingsCategory.SITE_NETWORK,
                SettingsCategory.ADVANCED,
                SettingsCategory.ABOUT,
            ),
            SettingsCategory.entries.toList(),
        )
        assertEquals(SettingsGroup.APPEARANCE, SettingsCategory.GENERAL.resetGroup)
        assertEquals(SettingsGroup.READING, SettingsCategory.READING.resetGroup)
        assertEquals(SettingsGroup.DOWNLOAD, SettingsCategory.DOWNLOAD.resetGroup)
        assertEquals(SettingsGroup.NETWORK, SettingsCategory.SITE_NETWORK.resetGroup)
        assertEquals(SettingsGroup.ADVANCED, SettingsCategory.ADVANCED.resetGroup)
        assertNull(SettingsCategory.ABOUT.resetGroup)
        assertEquals(6, SettingsCategory.entries.size)
    }

    @Test
    fun homeLayoutGroupsEntriesInPrototypeOrder() {
        assertEquals(
            listOf(
                SettingsHomeEntry.APPEARANCE,
                SettingsHomeEntry.READING,
                SettingsHomeEntry.DOWNLOAD,
            ),
            SettingsHomeLayout.groups[0].entries,
        )
        assertEquals(
            listOf(
                SettingsHomeEntry.SITE,
                SettingsHomeEntry.NETWORK,
            ),
            SettingsHomeLayout.groups[1].entries,
        )
        assertEquals(
            listOf(SettingsHomeEntry.ADVANCED, SettingsHomeEntry.ABOUT),
            SettingsHomeLayout.groups[2].entries,
        )
        assertEquals(3, SettingsHomeLayout.groups.size)
        assertEquals(SettingsCategory.SITE_NETWORK, SettingsHomeEntry.SITE.category)
        assertEquals(SettingsCategory.GENERAL, SettingsHomeEntry.APPEARANCE.category)
    }

    @Test
    fun searchFilterMatchesChineseKeywordsEnglishTokensAndMultipleTokens() {
        assertEquals(SettingsSearchEntries.all, filterSettingsSearch("   "))

        val brightness = filterSettingsSearch("亮度")
        assertEquals(listOf("reading_brightness"), brightness.map { it.id })

        val theme = filterSettingsSearch("主题")
        assertEquals(listOf("general_theme"), theme.map { it.id })

        val concurrency = filterSettingsSearch("并发")
        assertEquals(listOf("download_concurrency"), concurrency.map { it.id })

        val label = filterSettingsSearch("标签")
        assertTrue(label.any { it.id == "download_default_label" })
        assertTrue(label.any { it.id == "general_tag_display" })

        val tagDisplay = filterSettingsSearch("双语")
        assertEquals(listOf("general_tag_display"), tagDisplay.map { it.id })
        assertTrue(filterSettingsSearch("tag language").any { it.id == "general_tag_display" })

        val multi = filterSettingsSearch("翻页 双页")
        assertEquals(listOf("reading_page_mode"), multi.map { it.id })

        val english = filterSettingsSearch("BRIGHTNESS")
        assertEquals(listOf("reading_brightness"), english.map { it.id })

        val diagnostics = filterSettingsSearch("诊断")
        assertEquals(
            setOf("network_diagnostics", "advanced_diagnostics_export"),
            diagnostics.map { it.id }.toSet(),
        )
        assertTrue(filterSettingsSearch("诊断包").any { it.id == "advanced_diagnostics_export" })

        assertTrue(filterSettingsSearch("不存在的关键词").isEmpty())
    }

    @Test
    fun searchFilterFindsNewNetworkAdvancedAndAboutEntries() {
        assertEquals(
            setOf("network_doh", "network_doh_endpoint"),
            filterSettingsSearch("doh").map { it.id }.toSet(),
        )
        assertTrue(filterSettingsSearch("hosts").any { it.id == "network_hosts" })
        assertTrue(filterSettingsSearch("内置").any { it.id == "network_builtin_hosts" })
        assertTrue(filterSettingsSearch("代理").any { it.id == "network_proxy" })
        assertTrue(filterSettingsSearch("诊断").any { it.id == "network_diagnostics" })
        assertTrue(filterSettingsSearch("导出").any { it.id == "advanced_export" })
        assertTrue(filterSettingsSearch("导入").any { it.id == "advanced_import" })
        assertTrue(filterSettingsSearch("清空缓存").any { it.id == "advanced_clear_cache" })
        assertTrue(filterSettingsSearch("清空历史").any { it.id == "advanced_clear_history" })
        assertTrue(filterSettingsSearch("verbose").any { it.id == "advanced_verbose_logging" })
        assertTrue(filterSettingsSearch("开源许可").any { it.id == "about_licenses" })
        assertTrue(filterSettingsSearch("隐私").any { it.id == "about_privacy" })
        assertTrue(filterSettingsSearch("版本").any { it.id == "about_version" })
    }

    @Test
    fun searchEntriesKeepUniqueIdsAndTargetImplementedCategories() {
        val ids = SettingsSearchEntries.all.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
        assertTrue(SettingsSearchEntries.all.none { it.id == "account" })
        assertTrue(SettingsSearchEntries.all.any { it.id == "reading_preload" })
        assertTrue(SettingsSearchEntries.all.any { it.id == "download_default_label" })
        assertTrue(SettingsSearchEntries.all.any { it.id == "site" && it.category == SettingsCategory.SITE_NETWORK })
        assertTrue(SettingsSearchEntries.all.any { it.id == "advanced_export" && it.category == SettingsCategory.ADVANCED })
        assertTrue(SettingsSearchEntries.all.any { it.id == "about_licenses" && it.category == SettingsCategory.ABOUT })
        assertTrue(SettingsSearchEntries.all.none { it.id == "about" || it.id == "advanced" || it.id == "network" })
    }

    @Test
    fun effectiveDefaultLabelFallsBackToBuiltInDefaultWhenMissing() {
        val labels = listOf(
            DownloadLabel(id = 1L, name = "默认", isDefault = true),
            DownloadLabel(id = 2L, name = "画集", isDefault = false),
        )
        assertEquals(2L, effectiveDefaultLabelId(DownloadSettings(defaultLabelId = 2L), labels))
        assertEquals("画集", effectiveDefaultLabel(DownloadSettings(defaultLabelId = 2L), labels)?.name)

        val missing = DownloadSettings(defaultLabelId = 99L)
        assertEquals(1L, effectiveDefaultLabelId(missing, labels))
        assertEquals("默认", effectiveDefaultLabel(missing, labels)?.name)
        assertEquals(DownloadSettings.DEFAULT_LABEL_ID, effectiveDefaultLabelId(missing, emptyList()))
        assertNull(effectiveDefaultLabel(missing, emptyList()))
    }

    @Test
    fun themeSiteImageSourceAndProxySummariesCoverEveryValue() {
        assertEquals(R.string.settings_theme_system, ThemeMode.SYSTEM.summaryLabelRes)
        assertEquals(R.string.settings_theme_paper, ThemeMode.PAPER.summaryLabelRes)
        assertEquals(R.string.settings_theme_ink, ThemeMode.INK.summaryLabelRes)
        assertEquals(R.string.settings_theme_black, ThemeMode.BLACK.summaryLabelRes)
        assertEquals(R.string.settings_theme_option_system, ThemeMode.SYSTEM.segmentLabelRes)
        assertEquals(R.string.settings_theme_option_black, ThemeMode.BLACK.segmentLabelRes)
        assertEquals(R.string.settings_site_ehentai, SiteChoice.EHENTAI.labelRes)
        assertEquals(R.string.settings_site_exhentai, SiteChoice.EXHENTAI.labelRes)
        assertEquals(R.string.settings_image_source_ehgt, ImageSourceChoice.EHGT.labelRes)
        assertEquals(R.string.settings_image_source_hath, ImageSourceChoice.HATH.labelRes)
        assertEquals(R.string.settings_image_source_ehgt_desc, ImageSourceChoice.EHGT.descriptionRes)
        assertEquals(R.string.settings_image_source_hath_desc, ImageSourceChoice.HATH.descriptionRes)
        assertEquals(R.string.settings_proxy_mode_system, ProxyMode.SYSTEM.labelRes)
        assertEquals(R.string.settings_proxy_mode_none, ProxyMode.NONE.labelRes)
        assertEquals(R.string.settings_proxy_mode_manual, ProxyMode.MANUAL.labelRes)
        assertEquals(R.string.settings_general_tag_display_english, TagDisplayMode.ENGLISH.segmentLabelRes)
        assertEquals(R.string.settings_general_tag_display_chinese, TagDisplayMode.CHINESE.segmentLabelRes)
        assertEquals(R.string.settings_general_tag_display_both, TagDisplayMode.BOTH.segmentLabelRes)
    }

    @Test
    fun searchFilterFindsBackupStorageAndOrphanEntries() {
        assertTrue(filterSettingsSearch("备份").any { it.id == "advanced_backup_export" })
        assertTrue(filterSettingsSearch("恢复备份").any { it.id == "advanced_backup_import" })
        assertTrue(filterSettingsSearch("backup").any { it.id == "advanced_backup_export" })
        assertTrue(filterSettingsSearch("存储占用").any { it.id == "advanced_storage_usage" })
        assertTrue(filterSettingsSearch("存储空间").any { it.id == "advanced_storage_usage" })
        assertTrue(filterSettingsSearch("孤儿").any { it.id == "advanced_clean_orphans" })
        assertTrue(filterSettingsSearch("orphan").any { it.id == "advanced_clean_orphans" })
        assertTrue(
            SettingsSearchEntries.all.filter { it.id.startsWith("advanced_") }
                .all { it.category == SettingsCategory.ADVANCED },
        )
    }

    @Test
    fun storageFormattingHelpersCoverBytesAndTreeUris() {
        assertEquals("0 B", formatStorageBytes(0L))
        assertEquals("512 B", formatStorageBytes(512L))
        assertEquals("1023 B", formatStorageBytes(1023L))
        assertEquals("1 KB", formatStorageBytes(1024L))
        assertEquals("1.5 KB", formatStorageBytes(1536L))
        assertEquals("1 MB", formatStorageBytes(1024L * 1024L))
        assertEquals("12.5 MB", formatStorageBytes(12L * 1024L * 1024L + 512L * 1024L))
        assertEquals("2 GB", formatStorageBytes(2L * 1024L * 1024L * 1024L))
        assertEquals("0 B", formatStorageBytes(-5L))

        assertEquals(
            "primary:Emaki",
            customStorageLabel("content://com.android.externalstorage.documents/tree/primary%3AEmaki"),
        )
        assertEquals(
            "primary:nested",
            customStorageLabel("content://authority/tree/primary%3AEmaki/document/primary%3Anested"),
        )
        assertEquals("plain", customStorageLabel("plain"))
        assertEquals(10L, StorageUsage(1, 2, 3, 4).totalBytes)
    }

    @Test
    fun backupAndMigrationErrorsMapToReadableErrors() {
        assertEquals(BackupImportError.EMPTY, BackupError.EMPTY.toImportError())
        assertEquals(BackupImportError.MALFORMED, BackupError.MALFORMED.toImportError())
        assertEquals(BackupImportError.UNSUPPORTED_VERSION, BackupError.UNSUPPORTED_VERSION.toImportError())
        assertEquals(BackupImportError.CHECKSUM_MISMATCH, BackupError.CHECKSUM_MISMATCH.toImportError())
        assertEquals(BackupImportError.NO_DATA, BackupError.NO_DATA.toImportError())
        assertEquals(BackupImportError.INVALID_VALUES, BackupError.INVALID_VALUES.toImportError())

        assertEquals(
            StorageMigrationError.INVALID_TREE_URI,
            storageMigrationErrorOf(DownloadMigrationErrors.INVALID_TREE_URI),
        )
        assertEquals(
            StorageMigrationError.NO_COMPLETED_DOWNLOADS,
            storageMigrationErrorOf(DownloadMigrationErrors.NO_COMPLETED_DOWNLOADS),
        )
        assertEquals(
            StorageMigrationError.SAF_UNAVAILABLE,
            storageMigrationErrorOf(DownloadMigrationErrors.SAF_UNAVAILABLE),
        )
        assertEquals(
            StorageMigrationError.SOURCE_MISSING,
            storageMigrationErrorOf(DownloadMigrationErrors.SOURCE_MISSING),
        )
        assertEquals(
            StorageMigrationError.WRITE_FAILED,
            storageMigrationErrorOf(DownloadMigrationErrors.WRITE_FAILED),
        )
        assertEquals(
            StorageMigrationError.VERIFY_FAILED,
            storageMigrationErrorOf(DownloadMigrationErrors.VERIFY_FAILED),
        )
        assertEquals(
            StorageMigrationError.RECORD_FAILED,
            storageMigrationErrorOf(DownloadMigrationErrors.RECORD_FAILED),
        )
        assertEquals(StorageMigrationError.FAILED, storageMigrationErrorOf(null))
        assertEquals(StorageMigrationError.FAILED, storageMigrationErrorOf("IOException"))

        assertEquals(R.string.settings_download_naming_rule_option_gid_title, DownloadNamingRule.GID_AND_TITLE.optionLabelRes)
        assertEquals(R.string.settings_download_naming_rule_option_title, DownloadNamingRule.TITLE.optionLabelRes)
        assertEquals(R.string.settings_download_naming_rule_option_title_gid, DownloadNamingRule.TITLE_AND_GID.optionLabelRes)
        assertEquals(R.string.settings_download_naming_rule_option_gid_only, DownloadNamingRule.GID_ONLY.optionLabelRes)
    }

    @Test
    fun backupAndStorageNoticesExposeSeverityAndDefaults() {
        assertFalse(SettingsNotice.OrphansCleaned(OrphanCleanupResult()).isError)
        assertFalse(SettingsNotice.BackupExported.isError)
        assertTrue(SettingsNotice.BackupExportFailed.isError)
        assertFalse(SettingsNotice.BackupImported(BackupRestoreSummary()).isError)
        assertFalse(SettingsNotice.StorageMigrated(1, 2, 3).isError)

        assertEquals(0, BackupRestoreSummary().totalRecords)
        assertEquals(
            45,
            BackupRestoreSummary(
                settingsRestored = true,
                historyRestored = 1,
                bookmarksRestored = 2,
                favoriteFoldersRestored = 3,
                favoriteGalleriesRestored = 4,
                subscriptionsRestored = 5,
                uploaderBlocksRestored = 6,
                labelsRestored = 7,
                tasksRestored = 8,
                pagesRestored = 9,
            ).totalRecords,
        )
    }

    @Test
    fun noticeSeverityAndTransferErrorMapping() {
        assertFalse(SettingsNotice.Reset(SettingsCategory.SITE_NETWORK).isError)
        assertTrue(SettingsNotice.UpdateFailed.isError)
        assertFalse(SettingsNotice.NetworkUpdated.isError)
        assertFalse(SettingsNotice.CacheCleared.isError)
        assertFalse(SettingsNotice.HistoryCleared.isError)
        assertTrue(SettingsNotice.MaintenanceFailed.isError)
        assertFalse(SettingsNotice.SettingsCopied.isError)
        assertTrue(SettingsNotice.SettingsExportFailed.isError)
        assertFalse(SettingsNotice.SettingsImported.isError)

        assertEquals(SettingsImportError.EMPTY, SettingsTransferError.EMPTY.toImportError())
        assertEquals(SettingsImportError.MALFORMED, SettingsTransferError.MALFORMED.toImportError())
        assertEquals(SettingsImportError.UNSUPPORTED_VERSION, SettingsTransferError.UNSUPPORTED_VERSION.toImportError())
        assertEquals(SettingsImportError.NO_SETTINGS, SettingsTransferError.NO_SETTINGS.toImportError())
        assertEquals(SettingsImportError.INVALID_VALUES, SettingsTransferError.INVALID_VALUES.toImportError())
    }

    @Test
    fun openSourceLicenseRegistryHasUniqueIdsAndAliases() {
        val ids = OpenSourceLicenses.groups.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
        assertEquals(OpenSourceLicenses.groups.sumOf { it.catalogAliases.size }, OpenSourceLicenses.allCatalogAliases.size)
        assertTrue(OpenSourceLicenses.groups.all { it.name.isNotBlank() && it.license.isNotBlank() && it.url.isNotBlank() })
        assertTrue(OpenSourceLicenses.groups.all { it.libraries.isNotEmpty() })
        val emaki = OpenSourceLicenses.groups.first { it.id == "emaki" }
        assertEquals("GPL-3.0", emaki.license)
        assertTrue(emaki.catalogAliases.isEmpty())
        val licenses = OpenSourceLicenses.groups.map { it.license }.toSet()
        assertTrue("Apache-2.0" in licenses)
        assertTrue("MIT" in licenses)
    }
}
