package com.emaki.app

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Guards the E8-01 design walkthrough coverage matrix: every required baseline must be checked in.
 * The human-readable baseline README lives in app/src/test/screenshots/README.md.
 */
class ScreenshotCoverageTest {
    private val screenshotsDir: File = resolveScreenshotsDir()

    private val themes = listOf("paper", "ink", "black")

    private val readerNightBaselines = listOf(
        "reader_compact_hud.png",
        "reader_compact_hud_hidden.png",
        "reader_compact_offline_partial.png",
        "reader_compact_settings_sheet.png",
        "reader_compact_toc.png",
        "reader_compact_brightness.png",
        "reader_compact_page_menu.png",
        "reader_compact_guide.png",
        "reader_compact_loading.png",
        "reader_compact_list_error.png",
        "reader_compact_empty.png",
        "reader_compact_page_error.png",
        "reader_compact_last_page.png",
        "reader_compact_bookmarked_notice.png",
        "reader_expanded_spread_hud.png",
        "reader_expanded_spread_hud_hidden.png",
        "reader_expanded_spread_cover.png",
        "reader_expanded_spread_last_single.png",
        "reader_expanded_spread_loading.png",
        "reader_expanded_spread_page_error.png",
        "reader_expanded_spread_settings_sheet.png",
        "reader_expanded_spread_guide.png",
        "reader_compact_animated_toggle.png",
        "reader_compact_animation_first_frame_only.png",
        "reader_expanded_spread_animation.png",
        "reader_expanded_spread_thumbnails.png",
        "reader_compact_auto_turn_paused.png",
        "reader_landscape_phone_spread.png",
    )

    private val pageMatrix: Map<String, List<String>> = mapOf(
        "00 设计系统 · 组件画廊" to themes.map { "component_gallery_$it.png" },
        "01 画廊列表 · 壳层" to themes.flatMap {
            listOf("shell_compact_$it.png", "shell_medium_$it.png", "shell_expanded_$it.png")
        } + listOf(
            "shell_expanded_selected_paper.png",
            "shell_short_wide_paper.png",
            "shell_compact_drawer_paper.png",
            "shell_compact_drawer_ink.png",
            "shell_short_wide_drawer_paper.png",
        ),
        "01 画廊列表 · 列表/搜索/长按" to themes.flatMap {
            listOf(
                "gallery_compact_$it.png",
                "gallery_expanded_list_$it.png",
                "search_compact_input_$it.png",
                "search_compact_results_$it.png",
                "search_expanded_results_$it.png",
                "card_menu_compact_$it.png",
                "card_menu_expanded_$it.png",
            )
        },
        "02 画廊详情 · 详情/评论/预览" to themes.flatMap {
            listOf(
                "detail_compact_$it.png",
                "detail_expanded_$it.png",
                "comments_compact_$it.png",
                "comments_expanded_$it.png",
                "preview_compact_$it.png",
                "preview_expanded_$it.png",
            )
        },
        "03 阅读器 · Night" to readerNightBaselines,
        "04 下载 · Compact/Expanded" to themes.flatMap {
            listOf("downloads_compact_$it.png", "downloads_expanded_$it.png")
        },
        "05 资料库 · 收藏/历史/书签/订阅/热门/排行" to themes.flatMap {
            listOf(
                "favorites_compact_$it.png",
                "favorites_expanded_$it.png",
                "library_history_compact_$it.png",
                "library_history_expanded_$it.png",
                "library_bookmarks_compact_$it.png",
                "library_bookmarks_expanded_$it.png",
                "subscriptions_compact_$it.png",
                "subscriptions_expanded_$it.png",
                "popular_compact_$it.png",
                "popular_expanded_$it.png",
                "toplist_compact_$it.png",
                "toplist_expanded_$it.png",
            )
        },
        "06 设置 · 首页与阅读设置" to themes.flatMap {
            listOf(
                "settings_compact_$it.png",
                "settings_expanded_$it.png",
                "settings_compact_reading_$it.png",
            )
        },
    )

    private val keyStates: Map<String, List<String>> = mapOf(
        "加载" to listOf(
            "gallery_compact_skeleton_paper.png",
            "gallery_expanded_list_skeleton_paper.png",
            "detail_compact_loading_paper.png",
            "favorites_compact_loading_paper.png",
            "reader_compact_loading.png",
            "reader_expanded_spread_loading.png",
        ),
        "空态" to listOf(
            "gallery_compact_empty_paper.png",
            "gallery_expanded_list_empty_paper.png",
            "favorites_compact_empty_paper.png",
            "library_history_compact_empty_paper.png",
            "library_history_compact_search_empty_paper.png",
            "library_bookmarks_compact_empty_paper.png",
            "downloads_compact_empty_paper.png",
            "downloads_compact_search_empty_paper.png",
            "subscriptions_compact_empty_paper.png",
            "popular_compact_empty_paper.png",
            "comments_compact_empty_paper.png",
            "preview_compact_empty_paper.png",
            "reader_compact_empty.png",
        ),
        "错误" to listOf(
            "gallery_compact_error_paper.png",
            "gallery_expanded_list_error_paper.png",
            "detail_compact_unavailable_paper.png",
            "favorites_compact_error_paper.png",
            "subscriptions_compact_error_paper.png",
            "popular_compact_error_paper.png",
            "toplist_compact_error_paper.png",
            "comments_compact_error_paper.png",
            "preview_compact_error_paper.png",
            "reader_compact_list_error.png",
            "reader_compact_page_error.png",
            "reader_expanded_spread_page_error.png",
        ),
        "选择模式" to listOf(
            "downloads_compact_selection_paper.png",
            "downloads_expanded_selection_paper.png",
            "favorites_compact_selection_paper.png",
            "favorites_expanded_selection_paper.png",
        ),
        "弹层/对话框" to listOf(
            "card_menu_compact_paper.png",
            "detail_compact_archive_options_paper.png",
            "detail_compact_torrents_paper.png",
            "detail_expanded_archive_options_paper.png",
            "downloads_compact_delete_paper.png",
            "downloads_compact_labels_paper.png",
            "downloads_compact_rename_paper.png",
            "downloads_compact_reorder_paper.png",
            "favorites_compact_delete_paper.png",
            "favorites_compact_folder_create_paper.png",
            "library_history_compact_clear_confirm_paper.png",
            "library_bookmarks_compact_clear_confirm_paper.png",
            "subscriptions_compact_add_dialog_paper.png",
            "search_compact_panel_sort_paper.png",
            "search_expanded_panel_sort_paper.png",
            "settings_compact_blocked_uploaders_paper.png",
            "settings_expanded_blocked_uploaders_paper.png",
            "settings_compact_diagnostics_export_dialog_paper.png",
            "settings_expanded_diagnostics_export_dialog_paper.png",
            "settings_compact_export_dialog_paper.png",
            "settings_compact_import_dialog_paper.png",
            "settings_compact_backup_import_dialog_paper.png",
            "settings_compact_storage_migration_dialog_paper.png",
            "settings_compact_advanced_confirm_black.png",
            "reader_compact_settings_sheet.png",
            "reader_compact_page_menu.png",
            "reader_expanded_spread_settings_sheet.png",
        ),
        "列表已读进度" to listOf(
            "gallery_compact_read_progress_paper.png",
            "gallery_expanded_list_read_progress_paper.png",
        ),
        "无障碍：200% 字体" to listOf(
            "a11y_font200_gallery_paper.png",
            "a11y_font200_detail_paper.png",
            "a11y_font200_reader_hud.png",
            "a11y_font200_settings_paper.png",
            "a11y_font200_downloads_paper.png",
        ),
        "无障碍：RTL 镜像" to listOf(
            "a11y_rtl_shell_paper.png",
            "a11y_rtl_settings_paper.png",
            "a11y_rtl_downloads_paper.png",
        ),
    )

    @Test
    fun designBoardMatrixIsComplete() {
        val missing = pageMatrix.flatMap { (section, names) ->
            names.filterNot { File(screenshotsDir, it).isValidBaseline() }.map { "$section -> $it" }
        }
        assertEquals("Missing design-board baselines:\n${missing.joinToString("\n")}", emptyList<String>(), missing)
    }

    @Test
    fun keyStatesAreCovered() {
        val missing = keyStates.flatMap { (state, names) ->
            names.filterNot { File(screenshotsDir, it).isValidBaseline() }.map { "$state -> $it" }
        }
        assertEquals("Missing key-state baselines:\n${missing.joinToString("\n")}", emptyList<String>(), missing)
    }

    @Test
    fun everyCheckedInBaselineIsAValidPng() {
        val pngs = screenshotsDir.listFiles { file -> file.isFile && file.extension == "png" }?.toList().orEmpty()
        assertTrue("screenshots directory is empty: $screenshotsDir", pngs.isNotEmpty())
        val invalid = pngs.filterNot { it.isValidBaseline() }.map { it.name }
        assertEquals("Invalid PNG baselines:\n${invalid.joinToString("\n")}", emptyList<String>(), invalid)
    }

    private fun File.isValidBaseline(): Boolean {
        if (!isFile || length() < MIN_PNG_BYTES) return false
        val header = ByteArray(PNG_SIGNATURE.size)
        inputStream().use { stream ->
            if (stream.read(header) != header.size) return false
        }
        return header.contentEquals(PNG_SIGNATURE)
    }

    private fun resolveScreenshotsDir(): File {
        var dir: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
        while (dir != null) {
            val moduleRelative = File(dir, "src/test/screenshots")
            if (moduleRelative.isDirectory && File(dir, "src/test/kotlin/com/emaki/app").isDirectory) {
                return moduleRelative
            }
            val repoRelative = File(dir, "app/src/test/screenshots")
            if (repoRelative.isDirectory) return repoRelative
            dir = dir.parentFile
        }
        error("screenshots directory not found from ${System.getProperty("user.dir")}")
    }

    private companion object {
        const val MIN_PNG_BYTES = 512
        val PNG_SIGNATURE = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
    }
}
