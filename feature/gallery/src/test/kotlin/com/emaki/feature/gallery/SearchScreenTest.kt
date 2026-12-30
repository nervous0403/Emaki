package com.emaki.feature.gallery

import android.app.Application
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import com.emaki.core.common.result.AppError
import com.emaki.core.designsystem.components.FolioDateJump
import com.emaki.core.designsystem.theme.EmakiTheme
import com.emaki.core.designsystem.theme.FolioThemeMode
import com.emaki.core.testing.FakeGalleryData
import com.emaki.domain.gallery.GalleryCategory
import com.emaki.domain.gallery.GallerySummary
import com.emaki.domain.search.QuickSearch
import com.emaki.domain.search.SearchFlag
import com.emaki.domain.search.SearchHistoryEntry
import com.emaki.domain.search.SearchQuery
import com.emaki.domain.search.SearchResultSort
import com.emaki.domain.search.TagSuggestion
import com.emaki.domain.settings.TagDisplayMode
import com.emaki.domain.tag.EmptyTagTranslations
import com.emaki.domain.tag.TagTranslations
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [36], qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
class SearchScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val historyEntry = SearchHistoryEntry("k1", "artist:foo", null, 1L)
    private val quickPreset = QuickSearch(id = 1, name = "中文", keyword = "language:chinese")

    @Test
    fun inputShowsHistorySuggestionsQuickSearchesAndInvokesActions() {
        var submitted: String? = null
        var appliedHistory: SearchHistoryEntry? = null
        var appliedPreset: QuickSearch? = null
        var cleared = 0
        setScreen(
            state = SearchScreenState(
                phase = SearchPhase.INPUT,
                queryInput = "gla",
                filters = SearchFilters(minRating = 4),
                history = listOf(historyEntry),
                suggestions = SuggestionsUiState.Content(listOf(TagSuggestion("female", "glasses"))),
                quickSearches = listOf(quickPreset),
            ),
            onSubmitSearch = { submitted = it },
            onClearHistory = { cleared += 1 },
            onApplyHistory = { appliedHistory = it },
            onApplyQuickSearch = { appliedPreset = it },
        )

        composeRule.onNodeWithText("搜索历史").assertExists()
        composeRule.onNodeWithText("搜索建议").assertExists()
        composeRule.onNodeWithText("快速搜索").assertExists()
        composeRule.onNodeWithText("female:").assertExists()
        composeRule.onNodeWithText("glasses").assertExists()
        composeRule.onNodeWithText("中文").assertExists()
        composeRule.onNodeWithTag("search_filter_badge").assertExists()
        composeRule.onNodeWithTag("search_filter_badge").assertTextEquals("1")

        composeRule.onNodeWithText("artist:foo").performClick()
        assertEquals(historyEntry, appliedHistory)
        assertNull(submitted)

        composeRule.onNodeWithText("glasses").performClick()
        assertEquals("female:glasses", submitted)

        composeRule.onNodeWithText("中文").performClick()
        assertEquals(quickPreset, appliedPreset)

        composeRule.onNodeWithTag("search_history_clear").performClick()
        assertEquals(1, cleared)

        submitted = "unset"
        composeRule.onNodeWithTag("search_submit").performClick()
        assertNull(submitted)
    }

    @Test
    fun inputSuggestionsShowOriginalKeywordsWithoutTranslation() {
        var submitted: String? = null
        setScreen(
            state = SearchScreenState(
                phase = SearchPhase.INPUT,
                queryInput = "gla",
                suggestions = SuggestionsUiState.Content(listOf(TagSuggestion("female", "glasses"))),
            ),
            onSubmitSearch = { submitted = it },
            tagTranslations = FakeTagTranslations,
            tagDisplayMode = TagDisplayMode.CHINESE,
        )

        composeRule.onNodeWithTag("search_suggestion_female:glasses", useUnmergedTree = true).assertExists()
        composeRule.onNodeWithText("glasses", useUnmergedTree = true).assertExists()
        composeRule.onNodeWithTag("search_suggestion_translation_female:glasses", useUnmergedTree = true).assertDoesNotExist()
        composeRule.onNodeWithText("眼镜", useUnmergedTree = true).assertDoesNotExist()
        composeRule.onNodeWithTag("search_suggestion_female:glasses").performClick()
        assertEquals("female:glasses", submitted)
    }

    @Test
    fun quickImportDialogValidatesBlankAndSubmitsJson() {
        var imported: String? = null
        setScreen(
            state = SearchScreenState(phase = SearchPhase.INPUT),
            onImportQuickSearches = { imported = it },
        )

        composeRule.onNodeWithTag("search_quick_import").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("导入快速搜索").assertExists()
        composeRule.onNodeWithTag("quick_import_confirm").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("请输入快速搜索 JSON").assertExists()
        assertNull(imported)

        composeRule.onNodeWithTag("quick_import_input").performTextInput("[]")
        composeRule.onNodeWithTag("quick_import_confirm").performClick()
        composeRule.waitForIdle()
        assertEquals("[]", imported)
    }

    @Test
    fun panelBuildsFiltersWithValidationAndApply() {
        var applied: SearchFilters? = null
        setScreen(
            state = SearchScreenState(phase = SearchPhase.INPUT),
            onApplyFilters = { applied = it },
        )

        composeRule.onNodeWithTag("search_filter_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("搜索与筛选").assertExists()

        composeRule.onNodeWithTag("search_category_MISC").performScrollTo().performClick()
        composeRule.mainClock.advanceTimeBy(400)
        composeRule.onNodeWithTag("search_include_input").performScrollTo().performTextInput("female:glasses")
        composeRule.onNodeWithTag("search_include_add").performScrollTo().performClick()
        composeRule.onNodeWithTag("search_exclude_input").performScrollTo().performTextInput("-male:glasses")
        composeRule.onNodeWithTag("search_exclude_add").performScrollTo().performClick()
        composeRule.onNodeWithText("评分优先").performScrollTo().performClick()
        composeRule.onNodeWithTag("search_rating_4").performScrollTo().performClick()
        composeRule.onNodeWithTag("search_flag_SNAME").performScrollTo().performClick()
        composeRule.onNodeWithTag("search_page_from").performScrollTo().performTextInput("30")
        composeRule.onNodeWithTag("search_page_to").performScrollTo().performTextInput("10")
        composeRule.onNodeWithTag("search_panel_apply").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("页数范围无效：最小页数不能大于最大页数").assertExists()
        assertNull(applied)

        composeRule.onNodeWithTag("search_page_to").performScrollTo().performTextReplacement("50")
        composeRule.onNodeWithTag("search_panel_apply").performClick()
        composeRule.waitForIdle()

        assertEquals(
            SearchFilters(
                hiddenCategories = setOf(GalleryCategory.MISC),
                includeTags = listOf("female:glasses"),
                excludeTags = listOf("male:glasses"),
                sort = SearchSortOption.RATING,
                advanceFlags = setOf(SearchFlag.SNAME),
                minRating = 4,
                pageFrom = 30,
                pageTo = 50,
            ),
            applied,
        )
    }

    @Test
    fun panelResetClearsDraftAndHelpTogglesText() {
        var applied: SearchFilters? = null
        setScreen(
            state = SearchScreenState(
                phase = SearchPhase.INPUT,
                filters = SearchFilters(minRating = 5, includeTags = listOf("tag")),
            ),
            onApplyFilters = { applied = it },
        )

        composeRule.onNodeWithTag("search_filter_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("search_help_toggle").performScrollTo().performClick()
        composeRule.onNodeWithTag("search_help_text").performScrollTo().assertExists()
        composeRule.onNodeWithTag("search_open_site").performScrollTo().assertExists()

        composeRule.onNodeWithTag("search_panel_reset").performClick()
        composeRule.onNodeWithTag("search_panel_apply").performClick()
        composeRule.waitForIdle()

        assertEquals(SearchFilters(), applied)
    }

    @Test
    fun panelInExpandedDialogAppliesReset() {
        var applied: SearchFilters? = null
        setScreen(
            state = SearchScreenState(
                phase = SearchPhase.INPUT,
                filters = SearchFilters(hiddenCategories = setOf(GalleryCategory.MANGA)),
            ),
            onApplyFilters = { applied = it },
            compact = false,
            expanded = true,
        )

        composeRule.onNodeWithTag("search_filter_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("search_panel_reset").performClick()
        composeRule.onNodeWithTag("search_panel_apply").performClick()
        composeRule.waitForIdle()

        assertEquals(SearchFilters(), applied)
    }

    @Test
    fun panelFooterActionsStayFixedWhileContentScrolls() {
        var applied: SearchFilters? = null
        setScreen(
            state = SearchScreenState(phase = SearchPhase.INPUT),
            onApplyFilters = { applied = it },
        )

        composeRule.onNodeWithTag("search_filter_button").performClick()
        composeRule.waitForIdle()
        val initialApply = composeRule.onNodeWithTag("search_panel_apply").fetchSemanticsNode().boundsInRoot

        composeRule.onNodeWithTag("search_open_site").performScrollTo()
        composeRule.waitForIdle()
        val scrolledApply = composeRule.onNodeWithTag("search_panel_apply").fetchSemanticsNode().boundsInRoot
        assertEquals(initialApply.top, scrolledApply.top, 1f)
        composeRule.onNodeWithTag("search_panel_apply").assertIsDisplayed()
        composeRule.onNodeWithTag("search_panel_reset").assertIsDisplayed()

        composeRule.onNodeWithTag("search_panel_apply").performClick()
        composeRule.waitForIdle()
        assertEquals(SearchFilters(), applied)
    }

    @Test
    fun panelCategoryDoubleClickSelectsOnlyThatCategory() {
        var applied: SearchFilters? = null
        setScreen(
            state = SearchScreenState(phase = SearchPhase.INPUT),
            onApplyFilters = { applied = it },
        )

        composeRule.onNodeWithTag("search_filter_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("search_category_MISC").performTouchInput { doubleClick(center) }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("search_panel_apply").performClick()
        composeRule.waitForIdle()

        assertEquals(
            GalleryCategory.entries
                .filter { it != GalleryCategory.UNKNOWN && it != GalleryCategory.MISC }
                .toSet(),
            applied?.hiddenCategories,
        )
    }

    @Test
    fun resultsShowSummaryChipsCountCardClicksAndPageJumpValidation() {
        var opened: GallerySummary? = null
        var resetCount = 0
        var jumped: Int? = null
        val filters = SearchFilters(
            hiddenCategories = setOf(GalleryCategory.MISC),
            sort = SearchSortOption.RATING,
            minRating = 4,
            pageFrom = 10,
            pageTo = 50,
        )
        val query = SearchQuery(
            keyword = "keyword",
            hiddenCategories = setOf(GalleryCategory.MISC),
            resultSort = SearchResultSort.RATING,
            minRating = 4,
            pageFrom = 10,
            pageTo = 50,
            dateJump = "jump=1d",
        )
        setScreen(
            state = SearchScreenState(
                phase = SearchPhase.RESULTS,
                activeQuery = query,
                filters = filters,
                items = listOf(FakeGalleryData.summary(1), FakeGalleryData.summary(2)),
                listStatus = GalleryListStatus.Content,
                headerCount = "1,000+",
                totalPages = 5,
            ),
            onOpenGallery = { opened = it },
            onResetFilters = { resetCount += 1 },
            onJumpToPage = { jumped = it },
        )

        composeRule.onNodeWithText("搜索结果").assertExists()
        composeRule.onNodeWithText("共 1,000+ 条").assertExists()
        composeRule.onNodeWithText("隐藏 1 类").assertExists()
        composeRule.onNodeWithText("排序：评分优先").assertExists()
        composeRule.onNodeWithText("4★").assertExists()
        composeRule.onNodeWithText("页数 10–50").assertExists()
        composeRule.onNodeWithText("日期：昨天").assertExists()
        composeRule.onNodeWithTag("search_filter_badge").assertTextEquals("5")

        composeRule.onNodeWithText("画廊 01").performClick()
        assertEquals(1L, opened?.gid)

        composeRule.onNodeWithTag("search_reset_filters").performClick()
        assertEquals(1, resetCount)

        composeRule.onNodeWithTag("search_jump").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("跳页").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("jump_page_input").performTextInput("9")
        composeRule.onNodeWithTag("jump_page_confirm").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("页码超出范围（1–5）").assertExists()
        assertNull(jumped)

        composeRule.onNodeWithTag("jump_page_input").performTextReplacement("3")
        composeRule.onNodeWithTag("jump_page_confirm").performClick()
        composeRule.waitForIdle()
        assertEquals(3, jumped)
    }

    @Test
    fun dateJumpDialogHandlesRelativeAndDateModes() {
        val jumps = mutableListOf<String>()
        setScreen(
            state = resultsState(),
            onJumpToDate = { jumps += it.param },
        )

        composeRule.onNodeWithTag("search_jump").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("日期跳转").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("date_jump_confirm").performClick()
        composeRule.waitForIdle()
        assertEquals(listOf("jump=1d"), jumps)

        composeRule.onNodeWithTag("search_jump").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("日期跳转").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("date_jump_mode_date").performClick()
        composeRule.onNodeWithTag("date_jump_input").performTextInput("2000-01-01")
        composeRule.onNodeWithTag("date_jump_confirm").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("日期超出可选范围（2007-03-20 至今天）").assertExists()

        composeRule.onNodeWithTag("date_jump_input").performTextReplacement("2020-01-01")
        composeRule.onNodeWithTag("date_jump_confirm").performClick()
        composeRule.waitForIdle()
        assertEquals(listOf("jump=1d", "seek=2020-01-01"), jumps)
    }

    @Test
    fun dateJumpDialogWorksInExpandedDialogMode() {
        var jump: String? = null
        setScreen(
            state = resultsState(),
            onJumpToDate = { jump = it.param },
            compact = false,
            expanded = true,
        )

        composeRule.onNodeWithTag("search_jump").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("日期跳转").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("date_jump_node_WEEK_1").performClick()
        composeRule.onNodeWithTag("date_jump_confirm").performClick()
        composeRule.waitForIdle()
        assertEquals("jump=1w", jump)
    }

    @Test
    fun resultsEmptyStateWithFiltersShowsResetAction() {
        var resets = 0
        setScreen(
            state = SearchScreenState(
                phase = SearchPhase.RESULTS,
                activeQuery = SearchQuery(keyword = "x", minRating = 4),
                filters = SearchFilters(minRating = 4),
                listStatus = GalleryListStatus.Empty,
            ),
            onResetFilters = { resets += 1 },
        )

        composeRule.onNodeWithText("没有找到匹配的画廊").assertExists()
        composeRule.onNodeWithText("调整关键词或重置筛选后再试。").assertExists()
        composeRule.onNodeWithTag("search_reset_filters").performClick()
        assertEquals(1, resets)
    }

    @Test
    fun resultsEmptyStateWithoutFiltersOffersEditQuery() {
        var edits = 0
        setScreen(
            state = SearchScreenState(
                phase = SearchPhase.RESULTS,
                activeQuery = SearchQuery(keyword = "x"),
                listStatus = GalleryListStatus.Empty,
            ),
            onEditQuery = { edits += 1 },
        )

        composeRule.onNodeWithText("修改关键词").performClick()
        assertEquals(1, edits)
    }

    @Test
    fun resultsErrorShowsRestrictedTitleMessageAndRetry() {
        var retries = 0
        setScreen(
            state = SearchScreenState(
                phase = SearchPhase.RESULTS,
                activeQuery = SearchQuery(keyword = "x"),
                listStatus = GalleryListStatus.Error(AppError.SiteChallenge(reason = "CAPTCHA")),
            ),
            onRetry = { retries += 1 },
        )

        composeRule.onNodeWithText("站点验证").assertExists()
        composeRule.onNodeWithText("站点要求验证，请稍后重试或切换网络。").assertExists()
        composeRule.onNodeWithText("重试").performClick()
        assertEquals(1, retries)
    }

    private fun resultsState(): SearchScreenState = SearchScreenState(
        phase = SearchPhase.RESULTS,
        activeQuery = SearchQuery(keyword = "keyword"),
        items = listOf(FakeGalleryData.summary(1)),
        listStatus = GalleryListStatus.Content,
        totalPages = 5,
    )

    private fun setScreen(
        state: SearchScreenState,
        onQueryChange: (String) -> Unit = {},
        onSubmitSearch: (String?) -> Unit = {},
        onApplyFilters: (SearchFilters) -> Unit = {},
        onResetFilters: () -> Unit = {},
        onApplyHistory: (SearchHistoryEntry) -> Unit = {},
        onRefresh: () -> Unit = {},
        onRetry: () -> Unit = {},
        onRetryAppend: () -> Unit = {},
        onOpenGallery: (GallerySummary) -> Unit = {},
        onJumpToPage: (Int) -> Unit = {},
        onJumpToDate: (FolioDateJump) -> Unit = {},
        onBack: () -> Unit = {},
        onEditQuery: () -> Unit = {},
        onClearHistory: () -> Unit = {},
        onApplyQuickSearch: (QuickSearch) -> Unit = {},
        onImportQuickSearches: (String) -> Unit = {},
        compact: Boolean = true,
        expanded: Boolean = false,
        tagTranslations: TagTranslations = EmptyTagTranslations,
        tagDisplayMode: TagDisplayMode = TagDisplayMode.ENGLISH,
    ) {
        composeRule.setContent {
            EmakiTheme(themeMode = FolioThemeMode.Paper) {
                SearchScreen(
                    state = state,
                    onQueryChange = onQueryChange,
                    onSubmitSearch = onSubmitSearch,
                    onApplyFilters = onApplyFilters,
                    onResetFilters = onResetFilters,
                    onApplyHistory = onApplyHistory,
                    onRefresh = onRefresh,
                    onRetry = onRetry,
                    onRetryAppend = onRetryAppend,
                    onOpenGallery = onOpenGallery,
                    onJumpToPage = onJumpToPage,
                    onJumpToDate = onJumpToDate,
                    onBack = onBack,
                    onEditQuery = onEditQuery,
                    onClearHistory = onClearHistory,
                    onApplyQuickSearch = onApplyQuickSearch,
                    onImportQuickSearches = onImportQuickSearches,
                    onItemAccess = {},
                    compact = compact,
                    expanded = expanded,
                    tagTranslations = tagTranslations,
                    tagDisplayMode = tagDisplayMode,
                )
            }
        }
    }
}
