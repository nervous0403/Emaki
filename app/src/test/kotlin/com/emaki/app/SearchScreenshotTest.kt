package com.emaki.app

import android.app.Application
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.emaki.core.designsystem.theme.EmakiTheme
import com.emaki.core.designsystem.theme.FolioThemeMode
import com.emaki.core.testing.FakeGalleryData
import com.emaki.domain.gallery.GalleryCategory
import com.emaki.domain.search.QuickSearch
import com.emaki.domain.search.SearchHistoryEntry
import com.emaki.domain.search.SearchQuery
import com.emaki.domain.search.SearchResultSort
import com.emaki.domain.search.TagSuggestion
import com.emaki.feature.gallery.GalleryListStatus
import com.emaki.feature.gallery.SearchFilters
import com.emaki.feature.gallery.SearchPhase
import com.emaki.feature.gallery.SearchScreen
import com.emaki.feature.gallery.SearchScreenState
import com.emaki.feature.gallery.SearchSortOption
import com.emaki.feature.gallery.SuggestionsUiState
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
class SearchScreenshotTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun inputPaper() = captureInput(FolioThemeMode.Paper, "search_compact_input_paper.png")

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun inputInk() = captureInput(FolioThemeMode.Ink, "search_compact_input_ink.png")

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun inputBlack() = captureInput(FolioThemeMode.Black, "search_compact_input_black.png")

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun resultsPaper() = captureResults(FolioThemeMode.Paper, "search_compact_results_paper.png", expanded = false)

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun resultsInk() = captureResults(FolioThemeMode.Ink, "search_compact_results_ink.png", expanded = false)

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun resultsBlack() = captureResults(FolioThemeMode.Black, "search_compact_results_black.png", expanded = false)

    @Test
    @Config(qualifiers = "zh-rCN-w1280dp-h800dp-xhdpi")
    fun resultsExpandedPaper() = captureResults(FolioThemeMode.Paper, "search_expanded_results_paper.png", expanded = true)

    @Test
    @Config(qualifiers = "zh-rCN-w1280dp-h800dp-xhdpi")
    fun resultsExpandedInk() = captureResults(FolioThemeMode.Ink, "search_expanded_results_ink.png", expanded = true)

    @Test
    @Config(qualifiers = "zh-rCN-w1280dp-h800dp-xhdpi")
    fun resultsExpandedBlack() = captureResults(FolioThemeMode.Black, "search_expanded_results_black.png", expanded = true)

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun panelSortCompactPaper() = capturePanelSort(FolioThemeMode.Paper, "search_compact_panel_sort_paper.png", expanded = false)

    @Test
    @Config(qualifiers = "zh-rCN-w1280dp-h800dp-xhdpi")
    fun panelSortExpandedPaper() = capturePanelSort(FolioThemeMode.Paper, "search_expanded_panel_sort_paper.png", expanded = true)

    private fun capturePanelSort(theme: FolioThemeMode, fileName: String, expanded: Boolean) {
        composeRule.setContent {
            EmakiTheme(themeMode = theme) {
                SearchScreen(
                    state = SearchScreenState(
                        phase = SearchPhase.INPUT,
                        queryInput = "language:chinese",
                        filters = SearchFilters(sort = SearchSortOption.RATING),
                    ),
                    onQueryChange = {},
                    onSubmitSearch = {},
                    onApplyFilters = {},
                    onResetFilters = {},
                    onRefresh = {},
                    onRetry = {},
                    onRetryAppend = {},
                    onOpenGallery = {},
                    onJumpToPage = {},
                    onJumpToDate = {},
                    onBack = {},
                    onEditQuery = {},
                    onClearHistory = {},
                    onApplyQuickSearch = {},
                    onImportQuickSearches = {},
                    onItemAccess = {},
                    compact = !expanded,
                    expanded = expanded,
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("search_filter_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("search_sort_hint").performScrollTo()
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("src/test/screenshots/$fileName")
    }

    private fun captureInput(theme: FolioThemeMode, fileName: String) {
        composeRule.setContent {
            EmakiTheme(themeMode = theme) {
                SearchScreen(
                    state = SearchScreenState(
                        phase = SearchPhase.INPUT,
                        queryInput = "language:chinese",
                        filters = SearchFilters(minRating = 4),
                        history = listOf(
                            SearchHistoryEntry("k1", "language:chinese", null, 3L),
                            SearchHistoryEntry("k2", "female:glasses", null, 2L),
                            SearchHistoryEntry("k3", "artist:foo", null, 1L),
                        ),
                        suggestions = SuggestionsUiState.Content(
                            listOf(
                                TagSuggestion("female", "glasses"),
                                TagSuggestion("language", "chinese"),
                                TagSuggestion("", "mosaic censorship"),
                            ),
                        ),
                        quickSearches = listOf(
                            QuickSearch(id = 1, name = "中文同人", keyword = "language:chinese"),
                            QuickSearch(id = 2, name = "高分作品", keyword = "", minRating = 4),
                        ),
                    ),
                    onQueryChange = {},
                    onSubmitSearch = {},
                    onApplyFilters = {},
                    onResetFilters = {},
                    onRefresh = {},
                    onRetry = {},
                    onRetryAppend = {},
                    onOpenGallery = {},
                    onJumpToPage = {},
                    onJumpToDate = {},
                    onBack = {},
                    onEditQuery = {},
                    onClearHistory = {},
                    onApplyQuickSearch = {},
                    onImportQuickSearches = {},
                    onItemAccess = {},
                    compact = true,
                    expanded = false,
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("src/test/screenshots/$fileName")
    }

    private fun captureResults(theme: FolioThemeMode, fileName: String, expanded: Boolean) {
        val filters = SearchFilters(
            hiddenCategories = setOf(GalleryCategory.MISC),
            sort = SearchSortOption.RATING,
            minRating = 4,
            pageFrom = 10,
            pageTo = 50,
        )
        val query = SearchQuery(
            keyword = "language:chinese",
            hiddenCategories = setOf(GalleryCategory.MISC),
            resultSort = SearchResultSort.RATING,
            minRating = 4,
            pageFrom = 10,
            pageTo = 50,
            dateJump = "jump=1d",
        )
        composeRule.setContent {
            EmakiTheme(themeMode = theme) {
                SearchScreen(
                    state = SearchScreenState(
                        phase = SearchPhase.RESULTS,
                        activeQuery = query,
                        filters = filters,
                        items = FakeGalleryData.items(pageIndex = 0, count = 8, prefix = "搜索结果"),
                        listStatus = GalleryListStatus.Content,
                        headerCount = "1,000+",
                        totalPages = 52,
                    ),
                    onQueryChange = {},
                    onSubmitSearch = {},
                    onApplyFilters = {},
                    onResetFilters = {},
                    onRefresh = {},
                    onRetry = {},
                    onRetryAppend = {},
                    onOpenGallery = {},
                    onJumpToPage = {},
                    onJumpToDate = {},
                    onBack = {},
                    onEditQuery = {},
                    onClearHistory = {},
                    onApplyQuickSearch = {},
                    onImportQuickSearches = {},
                    onItemAccess = {},
                    compact = !expanded,
                    expanded = expanded,
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("src/test/screenshots/$fileName")
    }
}
