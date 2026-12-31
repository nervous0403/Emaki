package com.emaki.feature.settings

import androidx.annotation.StringRes
import com.emaki.domain.download.DownloadLabel
import com.emaki.domain.maintenance.BackupError
import com.emaki.domain.maintenance.BackupRestoreSummary
import com.emaki.domain.maintenance.DownloadMigrationErrors
import com.emaki.domain.maintenance.OrphanCleanupResult
import com.emaki.domain.maintenance.StorageUsage
import com.emaki.domain.network.NetworkDiagnostics
import com.emaki.domain.settings.AdvancedSettings
import com.emaki.domain.settings.AppLanguage
import com.emaki.domain.settings.AppearanceSettings
import com.emaki.domain.settings.DohEndpointProblem
import com.emaki.domain.settings.DownloadNamingRule
import com.emaki.domain.settings.DownloadSettings
import com.emaki.domain.settings.ImageSourceChoice
import com.emaki.domain.settings.NetworkSettings
import com.emaki.domain.settings.PageScaleMode
import com.emaki.domain.settings.PageTurnAnimation
import com.emaki.domain.settings.PageTurningMode
import com.emaki.domain.settings.ProxyMode
import com.emaki.domain.settings.ReadingDirection
import com.emaki.domain.settings.ReadingSettings
import com.emaki.domain.settings.SettingsGroup
import com.emaki.domain.settings.SettingsTransferError
import com.emaki.domain.settings.SiteChoice
import com.emaki.domain.settings.TagDisplayMode
import com.emaki.domain.settings.ThemeMode
import com.emaki.domain.update.AppReleaseInfo
import java.util.Locale

/** Canonical settings categories: the left list on Expanded and the pushed subpages on Compact. */
enum class SettingsCategory {
    GENERAL,
    READING,
    DOWNLOAD,
    SITE_NETWORK,
    ADVANCED,
    ABOUT,
}

val SettingsCategory.id: String
    get() = when (this) {
        SettingsCategory.GENERAL -> "general"
        SettingsCategory.READING -> "reading"
        SettingsCategory.DOWNLOAD -> "download"
        SettingsCategory.SITE_NETWORK -> "site_network"
        SettingsCategory.ADVANCED -> "advanced"
        SettingsCategory.ABOUT -> "about"
    }

@get:StringRes
val SettingsCategory.titleRes: Int
    get() = when (this) {
        SettingsCategory.GENERAL -> R.string.settings_category_general
        SettingsCategory.READING -> R.string.settings_category_reading
        SettingsCategory.DOWNLOAD -> R.string.settings_category_download
        SettingsCategory.SITE_NETWORK -> R.string.settings_category_site_network
        SettingsCategory.ADVANCED -> R.string.settings_category_advanced
        SettingsCategory.ABOUT -> R.string.settings_category_about
    }

@get:StringRes
val SettingsCategory.subtitleRes: Int
    get() = when (this) {
        SettingsCategory.GENERAL -> R.string.settings_category_general_sub
        SettingsCategory.READING -> R.string.settings_category_reading_sub
        SettingsCategory.DOWNLOAD -> R.string.settings_category_download_sub
        SettingsCategory.SITE_NETWORK -> R.string.settings_category_site_network_sub
        SettingsCategory.ADVANCED -> R.string.settings_category_advanced_sub
        SettingsCategory.ABOUT -> R.string.settings_category_about_sub
    }

@get:StringRes
val SettingsCategory.kickerRes: Int
    get() = when (this) {
        SettingsCategory.GENERAL -> R.string.settings_kicker_general
        SettingsCategory.READING -> R.string.settings_kicker_reading
        SettingsCategory.DOWNLOAD -> R.string.settings_kicker_download
        SettingsCategory.SITE_NETWORK -> R.string.settings_kicker_site_network
        SettingsCategory.ADVANCED -> R.string.settings_kicker_advanced
        SettingsCategory.ABOUT -> R.string.settings_kicker_about
    }

/** Resettable categories map to their settings group; resetting touches just that group. */
val SettingsCategory.resetGroup: SettingsGroup?
    get() = when (this) {
        SettingsCategory.GENERAL -> SettingsGroup.APPEARANCE
        SettingsCategory.READING -> SettingsGroup.READING
        SettingsCategory.DOWNLOAD -> SettingsGroup.DOWNLOAD
        SettingsCategory.SITE_NETWORK -> SettingsGroup.NETWORK
        SettingsCategory.ADVANCED -> SettingsGroup.ADVANCED
        SettingsCategory.ABOUT -> null
    }

enum class SettingsHomeEntry(
    val id: String,
    val category: SettingsCategory,
) {
    APPEARANCE("appearance", SettingsCategory.GENERAL),
    READING("reading", SettingsCategory.READING),
    DOWNLOAD("download", SettingsCategory.DOWNLOAD),
    SITE("site", SettingsCategory.SITE_NETWORK),
    NETWORK("network", SettingsCategory.SITE_NETWORK),
    ADVANCED("advanced", SettingsCategory.ADVANCED),
    ABOUT("about", SettingsCategory.ABOUT),
}

@get:StringRes
val SettingsHomeEntry.titleRes: Int
    get() = when (this) {
        SettingsHomeEntry.APPEARANCE -> R.string.settings_entry_appearance
        SettingsHomeEntry.READING -> R.string.settings_entry_reading
        SettingsHomeEntry.DOWNLOAD -> R.string.settings_entry_download
        SettingsHomeEntry.SITE -> R.string.settings_entry_site
        SettingsHomeEntry.NETWORK -> R.string.settings_entry_network
        SettingsHomeEntry.ADVANCED -> R.string.settings_entry_advanced
        SettingsHomeEntry.ABOUT -> R.string.settings_entry_about
    }

@get:StringRes
val SettingsHomeEntry.subtitleRes: Int
    get() = when (this) {
        SettingsHomeEntry.APPEARANCE -> R.string.settings_entry_appearance_sub
        SettingsHomeEntry.READING -> R.string.settings_entry_reading_sub
        SettingsHomeEntry.DOWNLOAD -> R.string.settings_entry_download_sub
        SettingsHomeEntry.SITE -> R.string.settings_entry_site_sub
        SettingsHomeEntry.NETWORK -> R.string.settings_entry_network_sub
        SettingsHomeEntry.ADVANCED -> R.string.settings_entry_advanced_sub
        SettingsHomeEntry.ABOUT -> R.string.settings_entry_about_sub
    }

data class SettingsHomeGroup(
    @param:StringRes val titleRes: Int,
    val entries: List<SettingsHomeEntry>,
)

object SettingsHomeLayout {
    val groups: List<SettingsHomeGroup> = listOf(
        SettingsHomeGroup(
            titleRes = R.string.settings_group_general,
            entries = listOf(
                SettingsHomeEntry.APPEARANCE,
                SettingsHomeEntry.READING,
                SettingsHomeEntry.DOWNLOAD,
            ),
        ),
        SettingsHomeGroup(
            titleRes = R.string.settings_group_site_network,
            entries = listOf(
                SettingsHomeEntry.SITE,
                SettingsHomeEntry.NETWORK,
            ),
        ),
        SettingsHomeGroup(
            titleRes = R.string.settings_group_advanced,
            entries = listOf(
                SettingsHomeEntry.ADVANCED,
                SettingsHomeEntry.ABOUT,
            ),
        ),
    )
}

@get:StringRes
val ThemeMode.summaryLabelRes: Int
    get() = when (this) {
        ThemeMode.SYSTEM -> R.string.settings_theme_system
        ThemeMode.PAPER -> R.string.settings_theme_paper
        ThemeMode.INK -> R.string.settings_theme_ink
        ThemeMode.BLACK -> R.string.settings_theme_black
    }

@get:StringRes
val ThemeMode.segmentLabelRes: Int
    get() = when (this) {
        ThemeMode.SYSTEM -> R.string.settings_theme_option_system
        ThemeMode.PAPER -> R.string.settings_theme_option_paper
        ThemeMode.INK -> R.string.settings_theme_option_ink
        ThemeMode.BLACK -> R.string.settings_theme_option_black
    }

@get:StringRes
val AppLanguage.segmentLabelRes: Int
    get() = when (this) {
        AppLanguage.SYSTEM -> R.string.settings_general_language_system
        AppLanguage.ZH_CN -> R.string.settings_general_language_zh_cn
        AppLanguage.ZH_TW -> R.string.settings_general_language_zh_tw
        AppLanguage.EN -> R.string.settings_general_language_en
    }

@get:StringRes
val TagDisplayMode.segmentLabelRes: Int
    get() = when (this) {
        TagDisplayMode.ENGLISH -> R.string.settings_general_tag_display_english
        TagDisplayMode.CHINESE -> R.string.settings_general_tag_display_chinese
        TagDisplayMode.BOTH -> R.string.settings_general_tag_display_both
    }

@get:StringRes
val SiteChoice.labelRes: Int
    get() = when (this) {
        SiteChoice.EHENTAI -> R.string.settings_site_ehentai
        SiteChoice.EXHENTAI -> R.string.settings_site_exhentai
    }

@get:StringRes
val ImageSourceChoice.labelRes: Int
    get() = when (this) {
        ImageSourceChoice.EHGT -> R.string.settings_image_source_ehgt
        ImageSourceChoice.HATH -> R.string.settings_image_source_hath
    }

@get:StringRes
val ImageSourceChoice.descriptionRes: Int
    get() = when (this) {
        ImageSourceChoice.EHGT -> R.string.settings_image_source_ehgt_desc
        ImageSourceChoice.HATH -> R.string.settings_image_source_hath_desc
    }

@get:StringRes
val ProxyMode.labelRes: Int
    get() = when (this) {
        ProxyMode.SYSTEM -> R.string.settings_proxy_mode_system
        ProxyMode.NONE -> R.string.settings_proxy_mode_none
        ProxyMode.MANUAL -> R.string.settings_proxy_mode_manual
    }

@StringRes
fun DohEndpointProblem.messageRes(): Int = when (this) {
    DohEndpointProblem.BLANK -> R.string.settings_doh_error_blank
    DohEndpointProblem.MALFORMED -> R.string.settings_doh_error_malformed
    DohEndpointProblem.HTTPS_REQUIRED -> R.string.settings_doh_error_https
    DohEndpointProblem.CREDENTIALS_NOT_ALLOWED -> R.string.settings_doh_error_credentials
    DohEndpointProblem.FRAGMENT_NOT_ALLOWED -> R.string.settings_doh_error_fragment
}

/** Effective default label id for new downloads; deleted/missing selections fall back to built-in 默认. */
fun effectiveDefaultLabelId(download: DownloadSettings, labels: List<DownloadLabel>): Long =
    download.defaultLabelId.takeIf { id -> labels.any { it.id == id } }
        ?: labels.firstOrNull { it.isDefault }?.id
        ?: DownloadSettings.DEFAULT_LABEL_ID

fun effectiveDefaultLabel(download: DownloadSettings, labels: List<DownloadLabel>): DownloadLabel? {
    val id = effectiveDefaultLabelId(download, labels)
    return labels.firstOrNull { it.id == id } ?: labels.firstOrNull { it.isDefault }
}

@get:StringRes
val DownloadNamingRule.optionLabelRes: Int
    get() = when (this) {
        DownloadNamingRule.GID_AND_TITLE -> R.string.settings_download_naming_rule_option_gid_title
        DownloadNamingRule.TITLE -> R.string.settings_download_naming_rule_option_title
        DownloadNamingRule.TITLE_AND_GID -> R.string.settings_download_naming_rule_option_title_gid
        DownloadNamingRule.GID_ONLY -> R.string.settings_download_naming_rule_option_gid_only
    }

@get:StringRes
val PageTurnAnimation.segmentLabelRes: Int
    get() = when (this) {
        PageTurnAnimation.DEFAULT -> R.string.settings_reading_animation_default
        PageTurnAnimation.COVER -> R.string.settings_reading_animation_cover
        PageTurnAnimation.PUSH -> R.string.settings_reading_animation_push
    }

/** Human-readable tail of a persisted SAF tree URI (e.g. `primary:Emaki`). */
fun customStorageLabel(uri: String): String {
    val raw = uri.substringAfter("/tree/", missingDelimiterValue = uri)
        .substringAfterLast("/document/")
        .substringAfterLast("/")
    val decoded = runCatching { java.net.URLDecoder.decode(raw, "UTF-8") }.getOrDefault(raw)
    return decoded.ifBlank { uri }
}

/** Compact byte size for storage rows and notices (e.g. `512 B`, `1.5 KB`, `23 MB`). */
fun formatStorageBytes(bytes: Long): String {
    val safe = bytes.coerceAtLeast(0L)
    if (safe < 1024L) return "$safe B"
    var value = safe.toDouble() / 1024.0
    var unitIndex = 0
    while (value >= 1024.0 && unitIndex < STORAGE_UNITS.lastIndex) {
        value /= 1024.0
        unitIndex += 1
    }
    val text = if (value >= 100.0) {
        String.format(Locale.getDefault(), "%.0f", value)
    } else {
        String.format(Locale.getDefault(), "%.1f", value).removeSuffix(".0")
    }
    return "$text ${STORAGE_UNITS[unitIndex]}"
}

private val STORAGE_UNITS = listOf("KB", "MB", "GB", "TB")

data class SettingsSearchEntry(
    val id: String,
    val category: SettingsCategory,
    @param:StringRes val titleRes: Int,
    val searchText: String,
)

/** Flat search index across settings pages; ids double as scroll targets in category content. */
object SettingsSearchEntries {
    val all: List<SettingsSearchEntry> = listOf(
        SettingsSearchEntry(
            id = "general_theme",
            category = SettingsCategory.GENERAL,
            titleRes = R.string.settings_general_theme,
            searchText = "外观 主题 主题模式 跟随系统 纸 墨 纯黑 深色 浅色 theme appearance paper ink black dark",
        ),
        SettingsSearchEntry(
            id = "general_language",
            category = SettingsCategory.GENERAL,
            titleRes = R.string.settings_general_language,
            searchText = "语言 简体中文 language locale",
        ),
        SettingsSearchEntry(
            id = "general_gallery_title_lines",
            category = SettingsCategory.GENERAL,
            titleRes = R.string.settings_general_gallery_title_lines,
            searchText = "画廊 标题行数 标题 显示行数 省略 gallery title lines",
        ),
        SettingsSearchEntry(
            id = "general_gallery_columns",
            category = SettingsCategory.GENERAL,
            titleRes = R.string.settings_general_gallery_columns,
            searchText = "画廊 瀑布流 显示列数 列数 自动 宽屏 手机 列 gallery waterfall columns auto",
        ),
        SettingsSearchEntry(
            id = "general_tag_display",
            category = SettingsCategory.GENERAL,
            titleRes = R.string.settings_general_tag_display,
            searchText = "标签 翻译 标签显示 显示语言 英文 中文 双语 tag translation language display",
        ),
        SettingsSearchEntry(
            id = "reading_page_mode",
            category = SettingsCategory.READING,
            titleRes = R.string.settings_reading_page_mode,
            searchText = "翻页 翻页方式 左右 上下 双页 页面 page turning mode",
        ),
        SettingsSearchEntry(
            id = "reading_page_animation",
            category = SettingsCategory.READING,
            titleRes = R.string.settings_reading_page_animation,
            searchText = "翻页动画 动画 默认 覆盖 推入 page turn animation",
        ),
        SettingsSearchEntry(
            id = "reading_scale",
            category = SettingsCategory.READING,
            titleRes = R.string.settings_reading_scale,
            searchText = "缩放 适宽 适高 原图 scale fit",
        ),
        SettingsSearchEntry(
            id = "reading_direction",
            category = SettingsCategory.READING,
            titleRes = R.string.settings_reading_direction,
            searchText = "阅读方向 方向 左到右 右到左 日式漫画 direction",
        ),
        SettingsSearchEntry(
            id = "reading_brightness",
            category = SettingsCategory.READING,
            titleRes = R.string.settings_reading_brightness,
            searchText = "亮度 屏幕 滑条 brightness",
        ),
        SettingsSearchEntry(
            id = "reading_keep_screen_on",
            category = SettingsCategory.READING,
            titleRes = R.string.settings_reading_keep_screen_on,
            searchText = "保持屏幕常亮 常亮 屏幕 keep screen on",
        ),
        SettingsSearchEntry(
            id = "reading_status_bar",
            category = SettingsCategory.READING,
            titleRes = R.string.settings_reading_status_bar,
            searchText = "显示状态栏 状态栏 status bar",
        ),
        SettingsSearchEntry(
            id = "reading_volume_keys",
            category = SettingsCategory.READING,
            titleRes = R.string.settings_reading_volume_keys,
            searchText = "音量键翻页 音量键 交互 volume keys",
        ),
        SettingsSearchEntry(
            id = "reading_preload",
            category = SettingsCategory.READING,
            titleRes = R.string.settings_reading_preload,
            searchText = "预加载下一页 预加载 缓存相邻页 交互 preload next page",
        ),
        SettingsSearchEntry(
            id = "reading_auto_turn",
            category = SettingsCategory.READING,
            titleRes = R.string.settings_reading_auto_turn,
            searchText = "自动翻页 自动 翻页间隔 间隔 自动播放 auto page turn interval",
        ),
        SettingsSearchEntry(
            id = "reading_cache_limit",
            category = SettingsCategory.READING,
            titleRes = R.string.settings_reading_cache_limit,
            searchText = "缓存上限 缓存 cache limit mb",
        ),
        SettingsSearchEntry(
            id = "download_concurrency",
            category = SettingsCategory.DOWNLOAD,
            titleRes = R.string.settings_download_concurrency,
            searchText = "下载页并发数 页并发 并发下载数 并发 并发数 同时下载 concurrency concurrent tasks",
        ),
        SettingsSearchEntry(
            id = "download_default_label",
            category = SettingsCategory.DOWNLOAD,
            titleRes = R.string.settings_download_default_label,
            searchText = "默认标签 标签 label default",
        ),
        SettingsSearchEntry(
            id = "download_storage_location",
            category = SettingsCategory.DOWNLOAD,
            titleRes = R.string.settings_download_storage_location,
            searchText = "存储位置 存储 目录 saf storage location",
        ),
        SettingsSearchEntry(
            id = "download_naming_rule",
            category = SettingsCategory.DOWNLOAD,
            titleRes = R.string.settings_download_naming_rule,
            searchText = "命名规则 命名 naming rule",
        ),
        SettingsSearchEntry(
            id = "site",
            category = SettingsCategory.SITE_NETWORK,
            titleRes = R.string.settings_entry_site,
            searchText = "站点选择 站点 e-hentai exhentai site",
        ),
        SettingsSearchEntry(
            id = "network_image_source",
            category = SettingsCategory.SITE_NETWORK,
            titleRes = R.string.settings_network_image_source,
            searchText = "图片源 图片源偏好 ehgt hath image source",
        ),
        SettingsSearchEntry(
            id = "network_doh",
            category = SettingsCategory.SITE_NETWORK,
            titleRes = R.string.settings_network_doh,
            searchText = "doh dns over https 加密 dns dns-over-https",
        ),
        SettingsSearchEntry(
            id = "network_doh_endpoint",
            category = SettingsCategory.SITE_NETWORK,
            titleRes = R.string.settings_network_doh_endpoint,
            searchText = "doh 端点 endpoint dns-query",
        ),
        SettingsSearchEntry(
            id = "network_proxy",
            category = SettingsCategory.SITE_NETWORK,
            titleRes = R.string.settings_network_proxy,
            searchText = "代理 proxy 手动 直连 系统",
        ),
        SettingsSearchEntry(
            id = "network_hosts",
            category = SettingsCategory.SITE_NETWORK,
            titleRes = R.string.settings_network_hosts,
            searchText = "hosts 覆盖 hosts 主机 ip 替换 hosts override",
        ),
        SettingsSearchEntry(
            id = "network_builtin_hosts",
            category = SettingsCategory.SITE_NETWORK,
            titleRes = R.string.settings_network_builtin_hosts,
            searchText = "内置 hosts 直连 sni dns 污染 built-in hosts",
        ),
        SettingsSearchEntry(
            id = "network_diagnostics",
            category = SettingsCategory.SITE_NETWORK,
            titleRes = R.string.settings_network_diagnostics,
            searchText = "连接诊断 诊断 最近失败 网络状态 diagnostics",
        ),
        SettingsSearchEntry(
            id = "advanced_export",
            category = SettingsCategory.ADVANCED,
            titleRes = R.string.settings_advanced_export,
            searchText = "导出设置 导出 export json",
        ),
        SettingsSearchEntry(
            id = "advanced_import",
            category = SettingsCategory.ADVANCED,
            titleRes = R.string.settings_advanced_import,
            searchText = "导入设置 导入 import json",
        ),
        SettingsSearchEntry(
            id = "advanced_backup_export",
            category = SettingsCategory.ADVANCED,
            titleRes = R.string.settings_advanced_backup_export,
            searchText = "备份 备份到文件 完整备份 导出备份 备份文件 saf backup export",
        ),
        SettingsSearchEntry(
            id = "advanced_backup_import",
            category = SettingsCategory.ADVANCED,
            titleRes = R.string.settings_advanced_backup_import,
            searchText = "恢复备份 从备份恢复 导入备份 备份文件 restore backup import",
        ),
        SettingsSearchEntry(
            id = "advanced_storage_usage",
            category = SettingsCategory.ADVANCED,
            titleRes = R.string.settings_storage_usage_title,
            searchText = "存储占用 存储空间 占用 统计 下载文件 缓存 数据库 安装包 storage usage",
        ),
        SettingsSearchEntry(
            id = "advanced_clean_orphans",
            category = SettingsCategory.ADVANCED,
            titleRes = R.string.settings_advanced_clean_orphans,
            searchText = "清理孤儿下载文件 孤儿 下载目录 残留 清理 orphan cleanup",
        ),
        SettingsSearchEntry(
            id = "advanced_clear_cache",
            category = SettingsCategory.ADVANCED,
            titleRes = R.string.settings_advanced_clear_cache,
            searchText = "清空缓存 清理缓存 缓存 cache clear",
        ),
        SettingsSearchEntry(
            id = "advanced_clear_history",
            category = SettingsCategory.ADVANCED,
            titleRes = R.string.settings_advanced_clear_history,
            searchText = "清空阅读历史 清空历史 历史 history clear",
        ),
        SettingsSearchEntry(
            id = "advanced_blocked_uploaders",
            category = SettingsCategory.ADVANCED,
            titleRes = R.string.settings_advanced_blocked_uploaders,
            searchText = "屏蔽 上传者 屏蔽列表 黑名单 解除 uploader blocked block",
        ),
        SettingsSearchEntry(
            id = "advanced_verbose_logging",
            category = SettingsCategory.ADVANCED,
            titleRes = R.string.settings_advanced_verbose_logging,
            searchText = "详细网络日志 网络日志 调试 实验 verbose log debugging",
        ),
        SettingsSearchEntry(
            id = "advanced_diagnostics_export",
            category = SettingsCategory.ADVANCED,
            titleRes = R.string.settings_advanced_diagnostics_export,
            searchText = "导出诊断包 诊断包 诊断 排障 缺失字段 diagnostics package export",
        ),
        SettingsSearchEntry(
            id = "about_version",
            category = SettingsCategory.ABOUT,
            titleRes = R.string.settings_about_version,
            searchText = "版本号 版本 构建信息 version build",
        ),
        SettingsSearchEntry(
            id = "about_check_update",
            category = SettingsCategory.ABOUT,
            titleRes = R.string.settings_about_check_update,
            searchText = "检查更新 更新 新版本 升级 github release update check",
        ),
        SettingsSearchEntry(
            id = "about_licenses",
            category = SettingsCategory.ABOUT,
            titleRes = R.string.settings_about_licenses,
            searchText = "开源许可 许可 开源 license open source",
        ),
        SettingsSearchEntry(
            id = "about_privacy",
            category = SettingsCategory.ABOUT,
            titleRes = R.string.settings_about_privacy,
            searchText = "隐私说明 隐私 privacy",
        ),
    )
}

fun filterSettingsSearch(
    query: String,
    entries: List<SettingsSearchEntry> = SettingsSearchEntries.all,
    titleFor: (SettingsSearchEntry) -> String = { "" },
): List<SettingsSearchEntry> {
    val tokens = query.trim().lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
    if (tokens.isEmpty()) return entries
    return entries.filter { entry ->
        val haystack = (entry.searchText + " " + entry.id.replace('_', ' ') + " " + titleFor(entry)).lowercase()
        tokens.all { token -> haystack.contains(token) }
    }
}

data class DohEditorState(
    val endpoint: String = "",
    val problem: DohEndpointProblem? = null,
)

data class ProxyEditorState(
    val host: String = "",
    val port: String = "",
    val hostBlank: Boolean = false,
    val portBlank: Boolean = false,
    val portInvalid: Boolean = false,
)

data class HostsEditorState(
    val text: String = "",
    val invalidLines: List<Int> = emptyList(),
)

enum class SettingsConfirmAction {
    CLEAR_CACHE,
    CLEAR_HISTORY,
    CLEAN_ORPHANS,
    UNBLOCK_ALL_UPLOADERS,
}

enum class BackupImportError {
    EMPTY,
    MALFORMED,
    UNSUPPORTED_VERSION,
    CHECKSUM_MISMATCH,
    NO_DATA,
    INVALID_VALUES,
    FAILED,
}

fun BackupError.toImportError(): BackupImportError = when (this) {
    BackupError.EMPTY -> BackupImportError.EMPTY
    BackupError.MALFORMED -> BackupImportError.MALFORMED
    BackupError.UNSUPPORTED_VERSION -> BackupImportError.UNSUPPORTED_VERSION
    BackupError.CHECKSUM_MISMATCH -> BackupImportError.CHECKSUM_MISMATCH
    BackupError.NO_DATA -> BackupImportError.NO_DATA
    BackupError.INVALID_VALUES -> BackupImportError.INVALID_VALUES
}

data class BackupImportDialogState(
    val payload: String = "",
    val fileName: String? = null,
    val busy: Boolean = false,
    val error: BackupImportError? = null,
)

enum class StorageMigrationError {
    INVALID_TREE_URI,
    NO_COMPLETED_DOWNLOADS,
    SAF_UNAVAILABLE,
    SOURCE_MISSING,
    WRITE_FAILED,
    VERIFY_FAILED,
    RECORD_FAILED,
    FAILED,
}

fun storageMigrationErrorOf(detail: String?): StorageMigrationError = when (detail) {
    DownloadMigrationErrors.INVALID_TREE_URI -> StorageMigrationError.INVALID_TREE_URI
    DownloadMigrationErrors.NO_COMPLETED_DOWNLOADS -> StorageMigrationError.NO_COMPLETED_DOWNLOADS
    DownloadMigrationErrors.SAF_UNAVAILABLE -> StorageMigrationError.SAF_UNAVAILABLE
    DownloadMigrationErrors.SOURCE_MISSING -> StorageMigrationError.SOURCE_MISSING
    DownloadMigrationErrors.WRITE_FAILED -> StorageMigrationError.WRITE_FAILED
    DownloadMigrationErrors.VERIFY_FAILED -> StorageMigrationError.VERIFY_FAILED
    DownloadMigrationErrors.RECORD_FAILED -> StorageMigrationError.RECORD_FAILED
    else -> StorageMigrationError.FAILED
}

data class StorageMigrationDialogState(
    val treeUri: String,
    val busy: Boolean = false,
    val error: StorageMigrationError? = null,
)

enum class SettingsImportError {
    EMPTY,
    MALFORMED,
    UNSUPPORTED_VERSION,
    NO_SETTINGS,
    INVALID_VALUES,
    FAILED,
}

fun SettingsTransferError.toImportError(): SettingsImportError = when (this) {
    SettingsTransferError.EMPTY -> SettingsImportError.EMPTY
    SettingsTransferError.MALFORMED -> SettingsImportError.MALFORMED
    SettingsTransferError.UNSUPPORTED_VERSION -> SettingsImportError.UNSUPPORTED_VERSION
    SettingsTransferError.NO_SETTINGS -> SettingsImportError.NO_SETTINGS
    SettingsTransferError.INVALID_VALUES -> SettingsImportError.INVALID_VALUES
}

data class ImportDialogState(
    val text: String = "",
    val error: SettingsImportError? = null,
    val importing: Boolean = false,
)

sealed interface SettingsNotice {
    val isError: Boolean

    data class Reset(val category: SettingsCategory) : SettingsNotice {
        override val isError: Boolean get() = false
    }

    data object UpdateFailed : SettingsNotice {
        override val isError: Boolean get() = true
    }

    data object NetworkUpdated : SettingsNotice {
        override val isError: Boolean get() = false
    }

    data object CacheCleared : SettingsNotice {
        override val isError: Boolean get() = false
    }

    data object HistoryCleared : SettingsNotice {
        override val isError: Boolean get() = false
    }

    data object MaintenanceFailed : SettingsNotice {
        override val isError: Boolean get() = true
    }

    data object SettingsCopied : SettingsNotice {
        override val isError: Boolean get() = false
    }

    data object SettingsExportFailed : SettingsNotice {
        override val isError: Boolean get() = true
    }

    data object SettingsImported : SettingsNotice {
        override val isError: Boolean get() = false
    }

    data class OrphansCleaned(val result: OrphanCleanupResult) : SettingsNotice {
        override val isError: Boolean get() = false
    }

    data object BackupExported : SettingsNotice {
        override val isError: Boolean get() = false
    }

    data object BackupExportFailed : SettingsNotice {
        override val isError: Boolean get() = true
    }

    data class BackupImported(val summary: BackupRestoreSummary) : SettingsNotice {
        override val isError: Boolean get() = false
    }

    data class StorageMigrated(
        val exportedTasks: Int,
        val exportedFiles: Int,
        val exportedBytes: Long,
    ) : SettingsNotice {
        override val isError: Boolean get() = false
    }

    data class UploaderUnblocked(val uploader: String) : SettingsNotice {
        override val isError: Boolean get() = false
    }

    data class UploadersUnblocked(val count: Int) : SettingsNotice {
        override val isError: Boolean get() = false
    }

    data object UnblockFailed : SettingsNotice {
        override val isError: Boolean get() = true
    }

    data object DiagnosticsCopied : SettingsNotice {
        override val isError: Boolean get() = false
    }

    data object DiagnosticsExportFailed : SettingsNotice {
        override val isError: Boolean get() = true
    }

    data object UpdateUpToDate : SettingsNotice {
        override val isError: Boolean get() = false
    }

    data object UpdateCheckFailed : SettingsNotice {
        override val isError: Boolean get() = true
    }
}

data class SettingsUiState(
    val appearance: AppearanceSettings = AppearanceSettings(),
    val reading: ReadingSettings = ReadingSettings(),
    val download: DownloadSettings = DownloadSettings(),
    val network: NetworkSettings = NetworkSettings(),
    val advanced: AdvancedSettings = AdvancedSettings(),
    val diagnostics: NetworkDiagnostics = NetworkDiagnostics(),
    val site: SiteChoice = SiteChoice.EHENTAI,
    val labels: List<DownloadLabel> = emptyList(),
    val selectedCategory: SettingsCategory = SettingsCategory.GENERAL,
    val openCategory: SettingsCategory? = null,
    val searchOpen: Boolean = false,
    val searchQuery: String = "",
    val searchResults: List<SettingsSearchEntry> = SettingsSearchEntries.all,
    val pendingScrollTarget: String? = null,
    val labelPickerOpen: Boolean = false,
    val dohEditor: DohEditorState? = null,
    val proxyEditor: ProxyEditorState? = null,
    val hostsEditor: HostsEditorState? = null,
    val confirmAction: SettingsConfirmAction? = null,
    val confirmBusy: Boolean = false,
    val exportPayload: String? = null,
    val importDialog: ImportDialogState? = null,
    val notice: SettingsNotice? = null,
    val storageUsage: StorageUsage = StorageUsage(),
    val storageUsageBusy: Boolean = false,
    val backupBusy: Boolean = false,
    val backupImportDialog: BackupImportDialogState? = null,
    val namingRulePickerOpen: Boolean = false,
    val storageMigration: StorageMigrationDialogState? = null,
    val blockedUploaders: List<String> = emptyList(),
    val blockedUploadersOpen: Boolean = false,
    val diagnosticsExportPayload: String? = null,
    val updateChecking: Boolean = false,
    val updateAvailable: AppReleaseInfo? = null,
)

data class SettingsActions(
    val onSelectCategory: (SettingsCategory) -> Unit = {},
    val onOpenCategory: (SettingsCategory) -> Unit = {},
    val onBackToHome: () -> Unit = {},
    val onSelectTheme: (ThemeMode) -> Unit = {},
    val onSelectLanguage: (AppLanguage) -> Unit = {},
    val onSetGalleryTitleLines: (Int) -> Unit = {},
    val onSetGalleryColumns: (Int) -> Unit = {},
    val onSelectTagDisplayMode: (TagDisplayMode) -> Unit = {},
    val onSetPageTurningMode: (PageTurningMode) -> Unit = {},
    val onSetPageTurnAnimation: (PageTurnAnimation) -> Unit = {},
    val onSetScaleMode: (PageScaleMode) -> Unit = {},
    val onSetDirection: (ReadingDirection) -> Unit = {},
    val onScrubBrightness: (Int) -> Unit = {},
    val onSetBrightness: (Int) -> Unit = {},
    val onSetKeepScreenOn: (Boolean) -> Unit = {},
    val onSetShowStatusBar: (Boolean) -> Unit = {},
    val onSetVolumeKeysTurnPage: (Boolean) -> Unit = {},
    val onSetPreloadNextPage: (Boolean) -> Unit = {},
    val onSetCacheLimitMb: (Int) -> Unit = {},
    val onSetAutoTurnEnabled: (Boolean) -> Unit = {},
    val onSetAutoTurnIntervalSeconds: (Int) -> Unit = {},
    val onDecrementConcurrency: () -> Unit = {},
    val onIncrementConcurrency: () -> Unit = {},
    val onOpenLabelPicker: () -> Unit = {},
    val onDismissLabelPicker: () -> Unit = {},
    val onSelectDefaultLabel: (Long) -> Unit = {},
    val onResetCategory: (SettingsCategory) -> Unit = {},
    val onOpenSearch: () -> Unit = {},
    val onCloseSearch: () -> Unit = {},
    val onSearchQueryChange: (String) -> Unit = {},
    val onSelectSearchResult: (SettingsSearchEntry) -> Unit = {},
    val onScrollTargetConsumed: () -> Unit = {},
    val onDismissNotice: () -> Unit = {},
    // Site & network
    val onSelectSite: (SiteChoice) -> Unit = {},
    val onSelectImageSource: (ImageSourceChoice) -> Unit = {},
    val onSetDohEnabled: (Boolean) -> Unit = {},
    val onOpenDohEditor: () -> Unit = {},
    val onDohDraftChange: (String) -> Unit = {},
    val onDismissDohEditor: () -> Unit = {},
    val onSubmitDohEditor: () -> Unit = {},
    val onSelectProxyMode: (ProxyMode) -> Unit = {},
    val onSetProxyEnabled: (Boolean) -> Unit = {},
    val onOpenProxyEditor: () -> Unit = {},
    val onProxyHostChange: (String) -> Unit = {},
    val onProxyPortChange: (String) -> Unit = {},
    val onDismissProxyEditor: () -> Unit = {},
    val onSubmitProxyEditor: () -> Unit = {},
    val onSetBuiltInHostsEnabled: (Boolean) -> Unit = {},
    val onSetHostsOverrideEnabled: (Boolean) -> Unit = {},
    val onOpenHostsEditor: () -> Unit = {},
    val onHostsDraftChange: (String) -> Unit = {},
    val onDismissHostsEditor: () -> Unit = {},
    val onSubmitHostsEditor: () -> Unit = {},
    val onRefreshDiagnostics: () -> Unit = {},
    // Advanced
    val onOpenExport: () -> Unit = {},
    val onDismissExport: () -> Unit = {},
    val onCopyExport: () -> Unit = {},
    val onOpenImport: () -> Unit = {},
    val onImportDraftChange: (String) -> Unit = {},
    val onDismissImport: () -> Unit = {},
    val onSubmitImport: () -> Unit = {},
    val onRequestClearCache: () -> Unit = {},
    val onRequestClearHistory: () -> Unit = {},
    val onSetVerboseLogging: (Boolean) -> Unit = {},
    // Full backup / restore (SAF)
    val onRequestBackupExport: () -> Unit = {},
    val onOpenBackupImport: () -> Unit = {},
    val onDismissBackupImport: () -> Unit = {},
    val onSubmitBackupImport: () -> Unit = {},
    // Storage management / migration
    val onRefreshStorageUsage: () -> Unit = {},
    val onRequestCleanOrphans: () -> Unit = {},
    val onOpenNamingRulePicker: () -> Unit = {},
    val onDismissNamingRulePicker: () -> Unit = {},
    val onSelectNamingRule: (DownloadNamingRule) -> Unit = {},
    val onRequestStorageMigration: () -> Unit = {},
    val onDismissStorageMigration: () -> Unit = {},
    val onConfirmStorageMigration: () -> Unit = {},
    // Blocked uploaders
    val onOpenBlockedUploaders: () -> Unit = {},
    val onDismissBlockedUploaders: () -> Unit = {},
    val onUnblockUploader: (String) -> Unit = {},
    val onRequestUnblockAllUploaders: () -> Unit = {},
    // Diagnostics package
    val onOpenDiagnosticsExport: () -> Unit = {},
    val onDismissDiagnosticsExport: () -> Unit = {},
    val onCopyDiagnosticsExport: () -> Unit = {},
    // About / updates
    val onCheckUpdate: () -> Unit = {},
    val onDismissUpdateAvailable: () -> Unit = {},
    val onOpenUrl: (String) -> Unit = {},
    // Shared confirm dialog
    val onDismissConfirm: () -> Unit = {},
    val onConfirmAction: () -> Unit = {},
)
