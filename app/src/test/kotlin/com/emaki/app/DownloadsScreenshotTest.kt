package com.emaki.app

import android.app.Application
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.emaki.core.designsystem.theme.EmakiTheme
import com.emaki.core.designsystem.theme.FolioThemeMode
import com.emaki.feature.downloads.DownloadNotice
import com.emaki.feature.downloads.DownloadStatusTab
import com.emaki.feature.downloads.DownloadsActions
import com.emaki.feature.downloads.DownloadsScreen
import com.emaki.feature.downloads.DownloadsUiState
import com.emaki.feature.downloads.LabelManagerState
import com.emaki.feature.downloads.TaskRenameDialogState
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
class DownloadsScreenshotTest {
    @get:Rule
    val composeRule = createComposeRule()

    private fun baseState(): DownloadsUiState = staticDownloadsState()

    private fun emptyState(): DownloadsUiState {
        val labels = staticDownloadLabels()
        return DownloadsUiState(
            labels = labels,
            tabCounts = mapOf(
                DownloadStatusTab.ALL to 0,
                DownloadStatusTab.ACTIVE to 0,
                DownloadStatusTab.COMPLETED to 0,
                DownloadStatusTab.FAILED to 0,
            ),
        )
    }

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun compactPaper() = capture(FolioThemeMode.Paper, "downloads_compact_paper.png", baseState())

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun compactInk() = capture(FolioThemeMode.Ink, "downloads_compact_ink.png", baseState())

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun compactBlack() = capture(FolioThemeMode.Black, "downloads_compact_black.png", baseState())

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun selectionCompactPaper() = capture(
        FolioThemeMode.Paper,
        "downloads_compact_selection_paper.png",
        baseState().copy(
            selectionMode = true,
            selectedTaskIds = setOf(1L, 2L),
        ),
    )

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun sortMenuCompactPaper() = capture(
        FolioThemeMode.Paper,
        "downloads_compact_sort_paper.png",
        baseState().copy(sortMenuOpen = true),
    )

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun moreMenuCompactPaper() = capture(
        FolioThemeMode.Paper,
        "downloads_compact_more_paper.png",
        baseState().copy(moreOpen = true),
    )

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun labelManagerCompactPaper() = capture(
        FolioThemeMode.Paper,
        "downloads_compact_labels_paper.png",
        baseState().copy(labelManagerOpen = true),
    )

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun labelCreateCompactPaper() = capture(
        FolioThemeMode.Paper,
        "downloads_compact_label_create_paper.png",
        baseState().copy(
            labelManagerOpen = true,
            labelManager = LabelManagerState(creating = true, draft = "收藏"),
        ),
    )

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun labelDeleteConfirmCompactPaper() = capture(
        FolioThemeMode.Paper,
        "downloads_compact_label_delete_paper.png",
        baseState().copy(
            labelManagerOpen = true,
            labelManager = LabelManagerState(deleteConfirmLabelId = 2L),
        ),
    )

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun moveCompactPaper() = capture(
        FolioThemeMode.Paper,
        "downloads_compact_move_paper.png",
        baseState().copy(
            selectionMode = true,
            selectedTaskIds = setOf(1L, 2L),
            moveDialogOpen = true,
            moveTargetLabelId = 2L,
        ),
    )

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun deleteConfirmCompactPaper() = capture(
        FolioThemeMode.Paper,
        "downloads_compact_delete_paper.png",
        baseState().copy(
            selectionMode = true,
            selectedTaskIds = setOf(1L, 2L),
            deleteConfirmOpen = true,
        ),
    )

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun reorderCompactPaper() = capture(
        FolioThemeMode.Paper,
        "downloads_compact_reorder_paper.png",
        baseState().copy(
            reorderOpen = true,
            reorderIds = listOf(6L, 8L, 9L),
        ),
    )

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun renameTaskCompactPaper() = capture(
        FolioThemeMode.Paper,
        "downloads_compact_rename_paper.png",
        baseState().copy(
            taskRename = TaskRenameDialogState(
                taskId = 1L,
                originalTitle = "月下的图书馆",
                draft = "月下的图书馆",
            ),
        ),
    )

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun noticeCompactPaper() = capture(
        FolioThemeMode.Paper,
        "downloads_compact_notice_paper.png",
        baseState().copy(notice = DownloadNotice.Moved(2, "画集")),
    )

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun emptyCompactPaper() = capture(
        FolioThemeMode.Paper,
        "downloads_compact_empty_paper.png",
        emptyState(),
    )

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun searchEmptyCompactPaper() = capture(
        FolioThemeMode.Paper,
        "downloads_compact_search_empty_paper.png",
        baseState().copy(
            keywordInput = "missing",
            activeKeyword = "missing",
            entries = emptyList(),
            tabCounts = mapOf(
                DownloadStatusTab.ALL to 0,
                DownloadStatusTab.ACTIVE to 0,
                DownloadStatusTab.COMPLETED to 0,
                DownloadStatusTab.FAILED to 0,
            ),
        ),
    )

    @Test
    @Config(qualifiers = "zh-rCN-w700dp-h900dp-xhdpi")
    fun mediumPaper() = capture(
        FolioThemeMode.Paper,
        "downloads_medium_paper.png",
        baseState(),
        compact = false,
        expanded = false,
    )

    @Test
    @Config(qualifiers = "zh-rCN-w1280dp-h800dp-xhdpi")
    fun expandedPaper() = capture(
        FolioThemeMode.Paper,
        "downloads_expanded_paper.png",
        baseState().copy(focusedTaskId = 1L),
        compact = false,
        expanded = true,
    )

    @Test
    @Config(qualifiers = "zh-rCN-w1280dp-h800dp-xhdpi")
    fun expandedInk() = capture(
        FolioThemeMode.Ink,
        "downloads_expanded_ink.png",
        baseState().copy(focusedTaskId = 1L),
        compact = false,
        expanded = true,
    )

    @Test
    @Config(qualifiers = "zh-rCN-w1280dp-h800dp-xhdpi")
    fun expandedBlack() = capture(
        FolioThemeMode.Black,
        "downloads_expanded_black.png",
        baseState().copy(focusedTaskId = 1L),
        compact = false,
        expanded = true,
    )

    @Test
    @Config(qualifiers = "zh-rCN-w1280dp-h800dp-xhdpi")
    fun expandedSelectionPaper() = capture(
        FolioThemeMode.Paper,
        "downloads_expanded_selection_paper.png",
        baseState().copy(
            selectionMode = true,
            selectedTaskIds = setOf(1L, 2L),
            focusedTaskId = 2L,
        ),
        compact = false,
        expanded = true,
    )

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun compactCompletedDetailPaper() = capture(
        FolioThemeMode.Paper,
        "downloads_compact_completed_paper.png",
        baseState().copy(
            focusedTaskId = 3L,
            detailOpen = true,
            detailPages = staticCompletedDownloadPages(),
        ),
    )

    @Test
    @Config(qualifiers = "zh-rCN-w1280dp-h800dp-xhdpi")
    fun expandedCompletedDetailPaper() = capture(
        FolioThemeMode.Paper,
        "downloads_expanded_completed_paper.png",
        baseState().copy(
            focusedTaskId = 3L,
            detailPages = staticCompletedDownloadPages(),
        ),
        compact = false,
        expanded = true,
    )

    private fun capture(
        theme: FolioThemeMode,
        fileName: String,
        state: DownloadsUiState,
        compact: Boolean = true,
        expanded: Boolean = false,
    ) {
        composeRule.setContent {
            EmakiTheme(themeMode = theme) {
                DownloadsScreen(
                    state = state,
                    actions = DownloadsActions(),
                    compact = compact,
                    expanded = expanded,
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("src/test/screenshots/$fileName")
    }
}
