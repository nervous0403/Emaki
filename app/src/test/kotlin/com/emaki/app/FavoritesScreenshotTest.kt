package com.emaki.app

import android.app.Application
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.emaki.core.common.result.AppError
import com.emaki.core.designsystem.theme.EmakiTheme
import com.emaki.core.designsystem.theme.FolioThemeMode
import com.emaki.core.testing.FakeGalleryData
import com.emaki.domain.library.FavoriteFolder
import com.emaki.domain.library.FavoriteOrder
import com.emaki.feature.library.BookmarksActions
import com.emaki.feature.library.BookmarksUiState
import com.emaki.feature.library.FavoritesActions
import com.emaki.feature.library.FavoritesNotice
import com.emaki.feature.library.FavoritesUiState
import com.emaki.feature.library.FolderDialogMode
import com.emaki.feature.library.FolderNameDialogState
import com.emaki.feature.library.FolderNameError
import com.emaki.feature.library.HistoryActions
import com.emaki.feature.library.HistoryUiState
import com.emaki.feature.library.LibraryScreen
import com.emaki.feature.library.LibraryTab
import com.emaki.feature.library.LibraryTabCounts
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Instant

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, sdk = [36])
class FavoritesScreenshotTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val updatedAt: Long = Instant.parse("2026-12-23T10:00:00Z").toEpochMilli()

    private fun folders(): List<FavoriteFolder> = listOf(
        FavoriteFolder(index = 0, name = "默认", count = 36, updatedAt = updatedAt),
        FavoriteFolder(index = 1, name = "画集", count = 12, updatedAt = updatedAt),
        FavoriteFolder(index = 2, name = "待读", count = 8, updatedAt = updatedAt),
    ) + (3..9).map { index ->
        FavoriteFolder(index = index, name = "Favorites $index", count = 0, updatedAt = updatedAt)
    }

    private fun contentState(
        items: List<com.emaki.domain.gallery.GallerySummary> = FakeGalleryData.items(pageIndex = 0, count = 6),
    ) = FavoritesUiState(
        accountResolved = true,
        signedIn = true,
        folders = folders(),
        selectedFolder = 0,
        order = FavoriteOrder.FAVORITED,
        items = items,
        hasMore = true,
        nextCursor = "2301191-1622386290",
    )

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun contentCompactPaper() = capture(FolioThemeMode.Paper, "favorites_compact_paper.png", contentState())

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun contentCompactInk() = capture(FolioThemeMode.Ink, "favorites_compact_ink.png", contentState())

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun contentCompactBlack() = capture(FolioThemeMode.Black, "favorites_compact_black.png", contentState())

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun signedOutCompactPaper() = capture(
        FolioThemeMode.Paper,
        "favorites_compact_signed_out_paper.png",
        FavoritesUiState(accountResolved = true, signedIn = false),
    )

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun snapshotCompactPaper() = capture(
        FolioThemeMode.Paper,
        "favorites_compact_snapshot_paper.png",
        contentState().copy(
            items = emptyList(),
            mirrorItems = FakeGalleryData.items(pageIndex = 0, count = 4),
            showingSnapshot = true,
            snapshotReadOnly = true,
            refreshError = AppError.Offline,
            hasMore = false,
            nextCursor = null,
        ),
    )

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun selectionCompactPaper() = capture(
        FolioThemeMode.Paper,
        "favorites_compact_selection_paper.png",
        contentState().copy(
            selectionMode = true,
            selectedGids = setOf(1L, 3L),
        ),
    )

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun moveSheetCompactPaper() = capture(
        FolioThemeMode.Paper,
        "favorites_compact_move_paper.png",
        contentState().copy(
            selectionMode = true,
            selectedGids = setOf(1L, 3L),
            moveDialogOpen = true,
        ),
    )

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun deleteConfirmCompactPaper() = capture(
        FolioThemeMode.Paper,
        "favorites_compact_delete_paper.png",
        contentState().copy(
            selectionMode = true,
            selectedGids = setOf(1L, 3L),
            deleteConfirmOpen = true,
        ),
    )

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun folderRenameCompactPaper() = capture(
        FolioThemeMode.Paper,
        "favorites_compact_folder_rename_paper.png",
        contentState().copy(
            folderDialog = FolderNameDialogState(
                mode = FolderDialogMode.RENAME,
                folderIndex = 0,
                name = "默认",
            ),
        ),
    )

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun folderCreateCompactPaper() = capture(
        FolioThemeMode.Paper,
        "favorites_compact_folder_create_paper.png",
        contentState().copy(
            folderDialog = FolderNameDialogState(
                mode = FolderDialogMode.CREATE,
                folderIndex = 3,
                name = "",
                error = FolderNameError.EMPTY,
            ),
        ),
    )

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun emptyCompactPaper() = capture(
        FolioThemeMode.Paper,
        "favorites_compact_empty_paper.png",
        contentState(items = emptyList()).copy(hasMore = false, nextCursor = null),
    )

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun errorCompactPaper() = capture(
        FolioThemeMode.Paper,
        "favorites_compact_error_paper.png",
        contentState(items = emptyList()).copy(
            refreshError = AppError.Network(),
            hasMore = false,
            nextCursor = null,
        ),
    )

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun loadingCompactPaper() = capture(
        FolioThemeMode.Paper,
        "favorites_compact_loading_paper.png",
        contentState(items = emptyList()).copy(initialLoading = true, hasMore = false, nextCursor = null),
    )

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun noticeCompactPaper() = capture(
        FolioThemeMode.Paper,
        "favorites_compact_notice_paper.png",
        contentState().copy(notice = FavoritesNotice.Moved(count = 2, folderIndex = 1)),
    )

    @Test
    @Config(qualifiers = "zh-rCN-w700dp-h900dp-xhdpi")
    fun contentMediumPaper() = capture(
        FolioThemeMode.Paper,
        "favorites_medium_paper.png",
        contentState(items = FakeGalleryData.items(pageIndex = 0, count = 6)),
        compact = false,
        expanded = false,
    )

    @Test
    @Config(qualifiers = "zh-rCN-w1280dp-h800dp-xhdpi")
    fun contentExpandedPaper() = capture(
        FolioThemeMode.Paper,
        "favorites_expanded_paper.png",
        contentState(items = FakeGalleryData.items(pageIndex = 0, count = 10)),
        compact = false,
        expanded = true,
    )

    @Test
    @Config(qualifiers = "zh-rCN-w1280dp-h800dp-xhdpi")
    fun contentExpandedInk() = capture(
        FolioThemeMode.Ink,
        "favorites_expanded_ink.png",
        contentState(items = FakeGalleryData.items(pageIndex = 0, count = 10)),
        compact = false,
        expanded = true,
    )

    @Test
    @Config(qualifiers = "zh-rCN-w1280dp-h800dp-xhdpi")
    fun contentExpandedBlack() = capture(
        FolioThemeMode.Black,
        "favorites_expanded_black.png",
        contentState(items = FakeGalleryData.items(pageIndex = 0, count = 10)),
        compact = false,
        expanded = true,
    )

    @Test
    @Config(qualifiers = "zh-rCN-w1280dp-h800dp-xhdpi")
    fun selectionExpandedPaper() = capture(
        FolioThemeMode.Paper,
        "favorites_expanded_selection_paper.png",
        contentState(items = FakeGalleryData.items(pageIndex = 0, count = 10)).copy(
            selectionMode = true,
            selectedGids = setOf(1L, 2L, 4L),
        ),
        compact = false,
        expanded = true,
    )

    @Test
    @Config(qualifiers = "zh-rCN-w1280dp-h800dp-xhdpi")
    fun moreExpandedPaper() = capture(
        FolioThemeMode.Paper,
        "favorites_expanded_more_paper.png",
        contentState(items = FakeGalleryData.items(pageIndex = 0, count = 10)).copy(moreOpen = true),
        compact = false,
        expanded = true,
    )

    private fun capture(
        theme: FolioThemeMode,
        fileName: String,
        state: FavoritesUiState,
        compact: Boolean = true,
        expanded: Boolean = false,
        historyState: HistoryUiState = staticHistoryState(),
        bookmarksState: BookmarksUiState = staticBookmarksState(),
    ) {
        composeRule.setContent {
            EmakiTheme(themeMode = theme) {
                LibraryScreen(
                    selectedTab = LibraryTab.FAVORITES,
                    counts = LibraryTabCounts(
                        favorites = state.folders.sumOf { it.count },
                        history = historyState.allCount,
                        bookmarks = bookmarksState.items.size,
                    ),
                    favoritesState = state,
                    favoritesActions = FavoritesActions(),
                    historyState = historyState,
                    historyActions = HistoryActions(),
                    bookmarksState = bookmarksState,
                    bookmarksActions = BookmarksActions(),
                    onSelectTab = {},
                    compact = compact,
                    expanded = expanded,
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("src/test/screenshots/$fileName")
    }
}
