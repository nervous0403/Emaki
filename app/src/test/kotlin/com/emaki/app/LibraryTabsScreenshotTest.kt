package com.emaki.app

import android.app.Application
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.emaki.core.designsystem.theme.EmakiTheme
import com.emaki.core.designsystem.theme.FolioThemeMode
import com.emaki.feature.library.BookmarksActions
import com.emaki.feature.library.BookmarksNotice
import com.emaki.feature.library.BookmarksUiState
import com.emaki.feature.library.FavoritesActions
import com.emaki.feature.library.FavoritesUiState
import com.emaki.feature.library.HistoryActions
import com.emaki.feature.library.HistoryNotice
import com.emaki.feature.library.HistoryUiState
import com.emaki.feature.library.LibraryScreen
import com.emaki.feature.library.LibraryTab
import com.emaki.feature.library.LibraryTabCounts
import com.github.takahirom.roborazzi.captureRoboImage
import java.time.LocalDate
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, sdk = [36])
class LibraryTabsScreenshotTest {
    @get:Rule
    val composeRule = createComposeRule()

    private fun historyState(): HistoryUiState = staticHistoryState()

    private fun bookmarksState(): BookmarksUiState = staticBookmarksState()

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun historyCompactPaper() = capture(
        FolioThemeMode.Paper,
        "library_history_compact_paper.png",
        LibraryTab.HISTORY,
        historyState = historyState(),
    )

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun historyCompactInk() = capture(
        FolioThemeMode.Ink,
        "library_history_compact_ink.png",
        LibraryTab.HISTORY,
        historyState = historyState(),
    )

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun historyCompactBlack() = capture(
        FolioThemeMode.Black,
        "library_history_compact_black.png",
        LibraryTab.HISTORY,
        historyState = historyState(),
    )

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun historySearchEmptyCompactPaper() = capture(
        FolioThemeMode.Paper,
        "library_history_compact_search_empty_paper.png",
        LibraryTab.HISTORY,
        historyState = historyState().copy(
            groups = emptyList(),
            keywordInput = "missing",
            activeKeyword = "missing",
        ),
    )

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun historyFilterActiveCompactPaper() = capture(
        FolioThemeMode.Paper,
        "library_history_compact_filter_active_paper.png",
        LibraryTab.HISTORY,
        historyState = historyState().copy(
            dateFilterStart = LocalDate.of(2026, 12, 23),
        ),
    )

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun historyClearConfirmCompactPaper() = capture(
        FolioThemeMode.Paper,
        "library_history_compact_clear_confirm_paper.png",
        LibraryTab.HISTORY,
        historyState = historyState().copy(clearConfirmOpen = true),
    )

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun historyEmptyCompactPaper() = capture(
        FolioThemeMode.Paper,
        "library_history_compact_empty_paper.png",
        LibraryTab.HISTORY,
        historyState = HistoryUiState(),
    )

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun historyNoticeCompactPaper() = capture(
        FolioThemeMode.Paper,
        "library_history_compact_notice_paper.png",
        LibraryTab.HISTORY,
        historyState = historyState().copy(notice = HistoryNotice.Cleared),
    )

    @Test
    @Config(qualifiers = "zh-rCN-w700dp-h900dp-xhdpi")
    fun historyMediumPaper() = capture(
        FolioThemeMode.Paper,
        "library_history_medium_paper.png",
        LibraryTab.HISTORY,
        historyState = historyState(),
        compact = false,
        expanded = false,
    )

    @Test
    @Config(qualifiers = "zh-rCN-w1280dp-h800dp-xhdpi")
    fun historyExpandedPaper() = capture(
        FolioThemeMode.Paper,
        "library_history_expanded_paper.png",
        LibraryTab.HISTORY,
        historyState = historyState(),
        compact = false,
        expanded = true,
    )

    @Test
    @Config(qualifiers = "zh-rCN-w1280dp-h800dp-xhdpi")
    fun historyExpandedInk() = capture(
        FolioThemeMode.Ink,
        "library_history_expanded_ink.png",
        LibraryTab.HISTORY,
        historyState = historyState(),
        compact = false,
        expanded = true,
    )

    @Test
    @Config(qualifiers = "zh-rCN-w1280dp-h800dp-xhdpi")
    fun historyExpandedBlack() = capture(
        FolioThemeMode.Black,
        "library_history_expanded_black.png",
        LibraryTab.HISTORY,
        historyState = historyState(),
        compact = false,
        expanded = true,
    )

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun bookmarksCompactPaper() = capture(
        FolioThemeMode.Paper,
        "library_bookmarks_compact_paper.png",
        LibraryTab.BOOKMARKS,
        bookmarksState = bookmarksState(),
    )

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun bookmarksCompactInk() = capture(
        FolioThemeMode.Ink,
        "library_bookmarks_compact_ink.png",
        LibraryTab.BOOKMARKS,
        bookmarksState = bookmarksState(),
    )

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun bookmarksCompactBlack() = capture(
        FolioThemeMode.Black,
        "library_bookmarks_compact_black.png",
        LibraryTab.BOOKMARKS,
        bookmarksState = bookmarksState(),
    )

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun bookmarksEmptyCompactPaper() = capture(
        FolioThemeMode.Paper,
        "library_bookmarks_compact_empty_paper.png",
        LibraryTab.BOOKMARKS,
        bookmarksState = BookmarksUiState(),
    )

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun bookmarksClearConfirmCompactPaper() = capture(
        FolioThemeMode.Paper,
        "library_bookmarks_compact_clear_confirm_paper.png",
        LibraryTab.BOOKMARKS,
        bookmarksState = bookmarksState().copy(clearConfirmOpen = true),
    )

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun bookmarksNoticeCompactPaper() = capture(
        FolioThemeMode.Paper,
        "library_bookmarks_compact_notice_paper.png",
        LibraryTab.BOOKMARKS,
        bookmarksState = bookmarksState().copy(notice = BookmarksNotice.Removed),
    )

    @Test
    @Config(qualifiers = "zh-rCN-w700dp-h900dp-xhdpi")
    fun bookmarksMediumPaper() = capture(
        FolioThemeMode.Paper,
        "library_bookmarks_medium_paper.png",
        LibraryTab.BOOKMARKS,
        bookmarksState = bookmarksState(),
        compact = false,
        expanded = false,
    )

    @Test
    @Config(qualifiers = "zh-rCN-w1280dp-h800dp-xhdpi")
    fun bookmarksExpandedPaper() = capture(
        FolioThemeMode.Paper,
        "library_bookmarks_expanded_paper.png",
        LibraryTab.BOOKMARKS,
        bookmarksState = bookmarksState(),
        compact = false,
        expanded = true,
    )

    @Test
    @Config(qualifiers = "zh-rCN-w1280dp-h800dp-xhdpi")
    fun bookmarksExpandedInk() = capture(
        FolioThemeMode.Ink,
        "library_bookmarks_expanded_ink.png",
        LibraryTab.BOOKMARKS,
        bookmarksState = bookmarksState(),
        compact = false,
        expanded = true,
    )

    @Test
    @Config(qualifiers = "zh-rCN-w1280dp-h800dp-xhdpi")
    fun bookmarksExpandedBlack() = capture(
        FolioThemeMode.Black,
        "library_bookmarks_expanded_black.png",
        LibraryTab.BOOKMARKS,
        bookmarksState = bookmarksState(),
        compact = false,
        expanded = true,
    )

    private fun capture(
        theme: FolioThemeMode,
        fileName: String,
        selectedTab: LibraryTab,
        historyState: HistoryUiState = staticHistoryState(),
        bookmarksState: BookmarksUiState = staticBookmarksState(),
        compact: Boolean = true,
        expanded: Boolean = false,
    ) {
        composeRule.setContent {
            EmakiTheme(themeMode = theme) {
                LibraryScreen(
                    selectedTab = selectedTab,
                    counts = LibraryTabCounts(
                        favorites = 56,
                        history = historyState.allCount,
                        bookmarks = bookmarksState.items.size,
                    ),
                    favoritesState = FavoritesUiState(accountResolved = true, signedIn = true),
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
