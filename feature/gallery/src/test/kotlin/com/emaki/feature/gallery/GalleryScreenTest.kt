package com.emaki.feature.gallery

import android.app.Application
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.dp
import com.emaki.core.common.result.AppError
import com.emaki.core.designsystem.theme.EmakiTheme
import com.emaki.core.designsystem.theme.FolioThemeMode
import com.emaki.core.testing.FakeGalleryData
import com.emaki.domain.gallery.GalleryCategory
import com.emaki.domain.gallery.GalleryMarkers
import com.emaki.domain.gallery.GalleryReadProgress
import com.emaki.domain.gallery.GallerySummary
import com.emaki.domain.search.QuickSearch
import com.emaki.domain.search.SearchHistoryEntry
import com.emaki.domain.search.SearchQuery
import com.emaki.domain.search.TagSuggestion
import com.emaki.domain.settings.TagDisplayMode
import com.emaki.domain.tag.EmptyTagTranslations
import com.emaki.domain.tag.TagTranslations
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [36], qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
class GalleryScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun galleryPageShowsOnlyTopSearchAndWaterfallCards() {
        var opened: GallerySummary? = null
        val items = listOf(
            FakeGalleryData.summary(index = 1, pinned = true),
            FakeGalleryData.summary(index = 2),
        )
        setScreen(
            state = GalleryScreenState(
                items = items,
                listStatus = GalleryListStatus.Content,
                totalPages = 52,
            ),
            onOpenGallery = { opened = it },
        )

        composeRule.onNodeWithTag("gallery_search_input").assertExists()
        composeRule.onNodeWithTag("search_filter_button").assertExists()
        composeRule.onNodeWithTag("search_submit").assertExists()
        composeRule.onNodeWithTag("gallery_grid").assertExists()
        composeRule.onNodeWithText("画廊 02").assertExists()
        composeRule.onNodeWithText("@uploader1 · 17 页").assertExists()
        composeRule.onNodeWithText("置顶").assertExists()
        composeRule.onAllNodesWithText("中文").assertCountEquals(2)
        composeRule.onNodeWithTag("gallery_fab").assertExists()

        // Top bar, in-page channel tabs and the section header are gone.
        composeRule.onNodeWithText("画廊").assertDoesNotExist()
        composeRule.onNodeWithText("最新更新").assertDoesNotExist()
        composeRule.onNodeWithText("首页").assertDoesNotExist()
        composeRule.onNodeWithText("订阅").assertDoesNotExist()
        composeRule.onNodeWithText("热门").assertDoesNotExist()
        composeRule.onNodeWithText("排行榜").assertDoesNotExist()

        composeRule.onNodeWithText("画廊 01").performClick()
        assertEquals(1L, opened?.gid)
    }

    @Test
    fun cardStatusBadgesFloatAtCoverTopLeftAsColoredSquares() {
        val items = listOf(
            FakeGalleryData.summary(index = 1),
            FakeGalleryData.summary(index = 2),
        )
        setScreen(
            state = GalleryScreenState(
                items = items,
                listStatus = GalleryListStatus.Content,
            ),
            cardMarkers = GalleryMarkers(
                favoritedGids = setOf(1L),
                downloadedGids = setOf(1L),
            ),
        )

        composeRule.onAllNodesWithText("已下载", useUnmergedTree = true).assertCountEquals(1)
        composeRule.onAllNodesWithText("已收藏", useUnmergedTree = true).assertCountEquals(1)
        composeRule.onAllNodesWithText("中文", useUnmergedTree = true).assertCountEquals(2)

        val cover = composeRule.onNodeWithTag("gallery_cover_1", useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot
        val downloaded = composeRule.onNodeWithText("已下载", useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot
        val favorited = composeRule.onNodeWithText("已收藏", useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot
        val language = composeRule.onAllNodesWithText("中文", useUnmergedTree = true)[0]
            .fetchSemanticsNode().boundsInRoot
        listOf(downloaded, favorited, language).forEach { badge ->
            assertTrue("badge should be inside the cover", badge.left >= cover.left && badge.right <= cover.right)
            assertTrue("badge should be inside the cover", badge.top >= cover.top && badge.bottom <= cover.bottom)
        }
        assertTrue("badges start at the top-left corner", downloaded.left - cover.left < cover.width / 4f)
        assertTrue("badges start at the top-left corner", downloaded.top - cover.top < cover.height / 4f)
        assertTrue("badges flow from the top-left", favorited.left >= downloaded.right - 1f)
    }

    @Test
    fun readProgressShowsCoverBarAndCompletedBadgeFromLocalHistory() {
        val items = listOf(
            FakeGalleryData.summary(index = 1),
            FakeGalleryData.summary(index = 2),
            FakeGalleryData.summary(index = 3),
        )
        setScreen(
            state = GalleryScreenState(
                items = items,
                listStatus = GalleryListStatus.Content,
            ),
            cardMarkers = GalleryMarkers(
                readProgress = mapOf(
                    1L to GalleryReadProgress(readPage = 12, totalPages = 24),
                    2L to GalleryReadProgress(readPage = 30, totalPages = 30),
                ),
            ),
        )

        // Unread gallery 3 has no bar; gallery 1 is half read; gallery 2 is complete.
        composeRule.onAllNodesWithText("已读完", useUnmergedTree = true).assertCountEquals(1)
        composeRule.onAllNodes(
            SemanticsMatcher.expectValue(
                SemanticsProperties.ProgressBarRangeInfo,
                ProgressBarRangeInfo(0.5f, 0f..1f),
            ),
            useUnmergedTree = true,
        ).assertCountEquals(1)
        composeRule.onAllNodes(
            SemanticsMatcher.expectValue(
                SemanticsProperties.ProgressBarRangeInfo,
                ProgressBarRangeInfo(1f, 0f..1f),
            ),
            useUnmergedTree = true,
        ).assertCountEquals(1)

        // The progress bar hugs the bottom edge of its cover.
        val cover = composeRule.onNodeWithTag("gallery_cover_1", useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot
        val bar = composeRule.onNode(
            SemanticsMatcher.expectValue(
                SemanticsProperties.ProgressBarRangeInfo,
                ProgressBarRangeInfo(0.5f, 0f..1f),
            ),
            useUnmergedTree = true,
        ).fetchSemanticsNode().boundsInRoot
        assertTrue("bar should sit at the cover bottom", bar.bottom <= cover.bottom + 1f)
        assertTrue("bar should span the cover width", bar.width >= cover.width - 1f)
        assertTrue("bar should hug the bottom edge", cover.bottom - bar.bottom < cover.height / 4f)
    }

    @Test
    fun waterfallCoversFollowEachThumbnailAspectRatio() {
        val items = listOf(
            FakeGalleryData.summary(index = 1).copy(thumbWidth = 250, thumbHeight = 141),
            FakeGalleryData.summary(index = 2).copy(thumbWidth = 250, thumbHeight = 354),
            FakeGalleryData.summary(index = 3),
        )
        setScreen(
            state = GalleryScreenState(
                items = items,
                listStatus = GalleryListStatus.Content,
            ),
        )

        val wide = composeRule.onNodeWithTag("gallery_cover_1", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val tall = composeRule.onNodeWithTag("gallery_cover_2", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val fallback = composeRule.onNodeWithTag("gallery_cover_3", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot

        assertEquals(wide.width, tall.width, 1f)
        assertEquals(wide.width, fallback.width, 1f)
        assertEquals(141f / 250f, wide.height / wide.width, 0.03f)
        assertEquals(354f / 250f, tall.height / tall.width, 0.03f)
        assertEquals(4f / 3f, fallback.height / fallback.width, 0.03f)
        assertTrue("short landscape cover should be shorter than a tall cover", wide.height < tall.height)
    }

    @Test
    fun cardRatingSitsRightOfCategoryStamp() {
        val items = listOf(
            FakeGalleryData.summary(index = 1, category = GalleryCategory.DOUJINSHI),
        )
        setScreen(
            state = GalleryScreenState(
                items = items,
                listStatus = GalleryListStatus.Content,
            ),
        )

        val category = composeRule.onNodeWithText("DOUJINSHI", useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot
        val rating = composeRule.onNodeWithContentDescription("评分 4.5", useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot
        assertTrue(
            "rating $rating should sit right of the category stamp $category",
            rating.left >= category.right - 1f,
        )
        assertTrue("rating should share the category row", rating.top < category.bottom)
    }

    @Test
    fun topSearchBarEditsSubmitsAndClearsInPlace() {
        var queryChange: String? = null
        var submits = 0
        var exits = 0
        setScreen(
            state = GalleryScreenState(
                items = listOf(FakeGalleryData.summary(1)),
                listStatus = GalleryListStatus.Content,
            ),
            searchState = SearchScreenState(queryInput = "artist:foo"),
            searchActions = GallerySearchActions(
                onQueryChange = { queryChange = it },
                onSubmitSearch = { submits += 1 },
                onExitSearch = { exits += 1 },
            ),
        )

        composeRule.onNodeWithTag("gallery_search_input").performTextReplacement("artist:foo bar")
        assertEquals("artist:foo bar", queryChange)

        composeRule.onNodeWithTag("search_submit").performClick()
        assertEquals(1, submits)

        composeRule.onNodeWithContentDescription("清空搜索").performClick()
        assertEquals(1, exits)
    }

    @Test
    fun filterPanelLaysCategoriesOutAsTwoColumnsOfFiveLargerCellsAndApplies() {
        var applied: SearchFilters? = null
        setScreen(
            state = GalleryScreenState(
                items = listOf(FakeGalleryData.summary(1)),
                listStatus = GalleryListStatus.Content,
            ),
            searchActions = GallerySearchActions(onApplyFilters = { applied = it }),
        )

        composeRule.onNodeWithTag("search_filter_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("搜索与筛选").assertExists()

        val names = listOf(
            "DOUJINSHI", "MANGA",
            "ARTIST_CG", "GAME_CG",
            "WESTERN", "NON_H",
            "IMAGE_SET", "COSPLAY",
            "ASIAN_PORN", "MISC",
        )
        val minHeightPx = with(composeRule.density) { 44.dp.toPx() }
        val bounds = names.associateWith { name ->
            composeRule.onNodeWithTag("search_category_$name").fetchSemanticsNode().boundsInRoot
        }
        for (row in 0 until 5) {
            val left = bounds.getValue(names[row * 2])
            val right = bounds.getValue(names[row * 2 + 1])
            assertEquals(left.top, right.top, 1f)
            assertTrue("left cell should sit left of right cell", left.right < right.left)
            assertEquals(left.width, right.width, 1f)
            assertTrue("category cells should be larger", left.height >= minHeightPx)
            if (row > 0) {
                val previous = bounds.getValue(names[(row - 1) * 2])
                assertTrue("rows should stack vertically", left.top > previous.bottom)
                assertEquals(previous.left, left.left, 1f)
            }
        }

        composeRule.onNodeWithTag("search_category_MISC").performScrollTo().performClick()
        composeRule.onNodeWithTag("search_category_DOUJINSHI").performScrollTo().performClick()
        composeRule.mainClock.advanceTimeBy(400)
        composeRule.onNodeWithTag("search_panel_apply").performClick()
        composeRule.waitForIdle()
        assertEquals(
            SearchFilters(hiddenCategories = setOf(GalleryCategory.MISC, GalleryCategory.DOUJINSHI)),
            applied,
        )
    }

    @Test
    fun searchResultsRenderInlineWithSummaryCardsAndExit() {
        var opened: GallerySummary? = null
        var exits = 0
        var resets = 0
        setScreen(
            state = GalleryScreenState(
                items = listOf(FakeGalleryData.summary(1)),
                listStatus = GalleryListStatus.Content,
            ),
            searchState = SearchScreenState(
                queryInput = "keyword",
                phase = SearchPhase.RESULTS,
                activeQuery = SearchQuery(
                    keyword = "keyword",
                    hiddenCategories = setOf(GalleryCategory.MISC),
                    minRating = 4,
                ),
                filters = SearchFilters(
                    hiddenCategories = setOf(GalleryCategory.MISC),
                    minRating = 4,
                ),
                items = listOf(FakeGalleryData.summary(3), FakeGalleryData.summary(4)),
                listStatus = GalleryListStatus.Content,
                headerCount = "1,000+",
                totalPages = 5,
            ),
            searchActions = GallerySearchActions(
                onResetFilters = { resets += 1 },
                onExitSearch = { exits += 1 },
            ),
            onOpenGallery = { opened = it },
        )

        composeRule.onNodeWithText("隐藏 1 类").assertExists()
        composeRule.onNodeWithText("4★").assertExists()
        composeRule.onNodeWithText("共 1,000+ 条").assertExists()
        composeRule.onNodeWithTag("search_section_header").assertExists()
        composeRule.onNodeWithTag("search_grid").assertExists()
        composeRule.onNodeWithTag("gallery_grid").assertDoesNotExist()
        composeRule.onNodeWithTag("gallery_fab").assertExists()

        composeRule.onNodeWithText("画廊 03").performClick()
        assertEquals(3L, opened?.gid)

        composeRule.onNodeWithTag("search_reset_filters").performClick()
        assertEquals(1, resets)

        composeRule.onNodeWithTag("search_exit").performClick()
        assertEquals(1, exits)
    }

    @Test
    fun searchHelperShowsSuggestionsHistoryAndQuickSearchesWhenFocused() {
        var appliedHistory: SearchHistoryEntry? = null
        var appliedQuick: QuickSearch? = null
        var submitted: String? = null
        val historyEntry = SearchHistoryEntry("k1", "artist:foo", null, 1L)
        val preset = QuickSearch(id = 1, name = "中文", keyword = "language:chinese")
        setScreen(
            state = GalleryScreenState(
                items = listOf(FakeGalleryData.summary(1)),
                listStatus = GalleryListStatus.Content,
            ),
            searchState = SearchScreenState(
                phase = SearchPhase.INPUT,
                suggestions = SuggestionsUiState.Content(listOf(TagSuggestion("female", "glasses"))),
                history = listOf(historyEntry),
                quickSearches = listOf(preset),
            ),
            searchActions = GallerySearchActions(
                onSubmitSearch = { submitted = it },
                onApplyHistory = { appliedHistory = it },
                onApplyQuickSearch = { appliedQuick = it },
            ),
        )

        composeRule.onNodeWithTag("gallery_search_helper").assertDoesNotExist()
        composeRule.onNodeWithTag("gallery_search_input").performTextInput("gla")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("gallery_search_helper").assertExists()
        composeRule.onNodeWithText("搜索历史").assertExists()
        composeRule.onNodeWithText("artist:foo").performClick()
        assertEquals(historyEntry, appliedHistory)

        composeRule.onNodeWithTag("quick_search_1").performClick()
        assertEquals(preset, appliedQuick)

        composeRule.onNodeWithTag("search_suggestion_female:glasses").performClick()
        assertEquals("female:glasses", submitted)
    }

    @Test
    fun searchHelperShowsOriginalKeywordsWithoutTranslation() {
        var submitted: String? = null
        setScreen(
            state = GalleryScreenState(
                items = listOf(FakeGalleryData.summary(1)),
                listStatus = GalleryListStatus.Content,
            ),
            searchState = SearchScreenState(
                phase = SearchPhase.INPUT,
                suggestions = SuggestionsUiState.Content(listOf(TagSuggestion("female", "glasses"))),
            ),
            searchActions = GallerySearchActions(onSubmitSearch = { submitted = it }),
            tagTranslations = FakeTagTranslations,
            tagDisplayMode = TagDisplayMode.BOTH,
        )

        composeRule.onNodeWithTag("gallery_search_input").performTextInput("gla")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("search_suggestion_female:glasses", useUnmergedTree = true).assertExists()
        composeRule.onNodeWithText("glasses", useUnmergedTree = true).assertExists()
        composeRule.onNodeWithTag("search_suggestion_translation_female:glasses", useUnmergedTree = true).assertDoesNotExist()
        composeRule.onNodeWithText("眼镜", useUnmergedTree = true).assertDoesNotExist()
        composeRule.onNodeWithTag("search_suggestion_female:glasses").performClick()
        assertEquals("female:glasses", submitted)
    }

    @Test
    fun quickActionsFabExpandsCollapsesAndRunsRefresh() {
        var refreshes = 0
        setScreen(
            state = GalleryScreenState(
                items = listOf(FakeGalleryData.summary(1)),
                listStatus = GalleryListStatus.Content,
            ),
            onRefresh = { refreshes += 1 },
        )

        composeRule.onNodeWithTag("gallery_quick_refresh").assertDoesNotExist()
        composeRule.onNodeWithTag("gallery_fab").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("gallery_quick_top").assertExists()
        composeRule.onNodeWithTag("gallery_quick_refresh").assertExists()
        composeRule.onNodeWithTag("gallery_quick_jump").assertExists()

        composeRule.onNodeWithTag("gallery_fab").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("gallery_quick_refresh").assertDoesNotExist()

        composeRule.onNodeWithTag("gallery_fab").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("gallery_quick_refresh").performClick()
        composeRule.waitForIdle()
        assertEquals(1, refreshes)
        composeRule.onNodeWithTag("gallery_quick_refresh").assertDoesNotExist()
    }

    @Test
    fun quickActionsBackToTopScrollsToFirstCard() {
        val items = FakeGalleryData.items(pageIndex = 0, count = 25)
        setScreen(
            state = GalleryScreenState(
                items = items,
                listStatus = GalleryListStatus.Content,
                totalPages = 1,
            ),
        )
        composeRule.onNodeWithTag("gallery_grid").performScrollToIndex(20)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("gallery_card_1").assertDoesNotExist()

        composeRule.onNodeWithTag("gallery_fab").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("gallery_quick_top").performClick()
        composeRule.waitUntil(TIMEOUT) {
            composeRule.onAllNodesWithText("画廊 01").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("gallery_card_1").assertExists()
        composeRule.onNodeWithTag("gallery_quick_top").assertDoesNotExist()
    }

    @Test
    fun quickActionsBackToTopScrollsSearchResultsToTop() {
        val items = FakeGalleryData.items(pageIndex = 0, count = 25, prefix = "搜索结果")
        setScreen(
            state = GalleryScreenState(
                items = listOf(FakeGalleryData.summary(1)),
                listStatus = GalleryListStatus.Content,
            ),
            searchState = SearchScreenState(
                queryInput = "keyword",
                phase = SearchPhase.RESULTS,
                activeQuery = SearchQuery(keyword = "keyword"),
                items = items,
                listStatus = GalleryListStatus.Content,
            ),
        )
        composeRule.onNodeWithTag("search_grid").performScrollToIndex(20)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("gallery_card_1").assertDoesNotExist()

        composeRule.onNodeWithTag("gallery_fab").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("gallery_quick_top").performClick()
        composeRule.waitUntil(TIMEOUT) {
            composeRule.onAllNodesWithText("搜索结果 01").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("gallery_card_1").assertExists()
    }

    @Test
    fun quickJumpOpensDialogAndValidatesRangeBeforeConfirm() {
        var jumped: Int? = null
        setScreen(
            state = GalleryScreenState(
                items = listOf(FakeGalleryData.summary(1)),
                listStatus = GalleryListStatus.Content,
                totalPages = 5,
            ),
            onJumpToPage = { jumped = it },
        )

        composeRule.onNodeWithTag("gallery_fab").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("gallery_quick_jump").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("jump_page_input").assertExists()
        composeRule.onNodeWithText("页码范围 1–5").assertExists()

        composeRule.onNodeWithTag("jump_page_input").performTextInput("0")
        composeRule.onNodeWithTag("jump_page_confirm").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("请输入有效的页码").assertExists()
        assertNull(jumped)

        composeRule.onNodeWithTag("jump_page_input").performTextReplacement("9")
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
    fun emptyStateShowsMessageAndRefreshAction() {
        var refreshes = 0
        setScreen(
            state = GalleryScreenState(
                listStatus = GalleryListStatus.Empty,
            ),
            onRefresh = { refreshes += 1 },
        )

        composeRule.onNodeWithText("还没有画廊").assertExists()
        composeRule.onNodeWithText("下拉刷新或点击刷新，获取最新内容。").assertExists()
        composeRule.onNodeWithText("刷新").performClick()
        assertEquals(1, refreshes)
    }

    @Test
    fun errorStateShowsMappedMessageAndRetries() {
        var retries = 0
        setScreen(
            state = GalleryScreenState(
                listStatus = GalleryListStatus.Error(AppError.Offline),
            ),
            onRetry = { retries += 1 },
        )

        composeRule.onNodeWithText("加载失败").assertExists()
        composeRule.onNodeWithText("当前处于离线状态，请检查网络连接。").assertExists()
        composeRule.onNodeWithText("重试").performClick()
        assertEquals(1, retries)
    }

    @Test
    fun skeletonIsShownWhileInitialLoading() {
        setScreen(
            state = GalleryScreenState(
                listStatus = GalleryListStatus.Loading,
            ),
        )

        composeRule.onNodeWithTag("gallery_skeleton").assertExists()
        composeRule.onNodeWithTag("gallery_empty").assertDoesNotExist()
        composeRule.onNodeWithTag("gallery_grid").assertDoesNotExist()
    }

    @Test
    fun expandedLayoutKeepsTopSearchWaterfallAndFab() {
        setScreen(
            state = GalleryScreenState(
                items = listOf(FakeGalleryData.summary(1), FakeGalleryData.summary(2)),
                listStatus = GalleryListStatus.Content,
            ),
            compact = false,
            expanded = true,
        )

        composeRule.onNodeWithTag("gallery_grid").assertExists()
        composeRule.onNodeWithTag("gallery_search_input").assertExists()
        composeRule.onNodeWithTag("gallery_fab").assertExists()
        composeRule.onNodeWithText("画廊 01").assertExists()
    }

    @Test
    fun foldableAndTabletLayoutsHideChannelTabsJustLikeCompact() {
        setScreen(
            state = GalleryScreenState(
                items = listOf(FakeGalleryData.summary(1)),
                listStatus = GalleryListStatus.Content,
            ),
            compact = false,
            expanded = false,
        )
        composeRule.onNodeWithTag("gallery_grid").assertExists()
        composeRule.onAllNodesWithText("首页").assertCountEquals(0)
        composeRule.onAllNodesWithText("订阅").assertCountEquals(0)
        composeRule.onAllNodesWithText("热门").assertCountEquals(0)
        composeRule.onAllNodesWithText("排行榜").assertCountEquals(0)
    }

    @Test
    fun appendFooterShowsLoadingAndErrorRetry() {
        var appendRetries = 0
        setScreen(
            state = GalleryScreenState(
                items = listOf(FakeGalleryData.summary(1)),
                listStatus = GalleryListStatus.Content,
                appendStatus = GalleryAppendStatus.Error(AppError.Timeout),
            ),
            onRetryAppend = { appendRetries += 1 },
        )

        composeRule.onNodeWithText("加载更多失败").assertExists()
        composeRule.onNodeWithText("请求超时，请稍后重试。").assertExists()
        composeRule.onNodeWithTag("gallery_append_retry").performClick()
        assertEquals(1, appendRetries)
    }

    @Test
    fun appendLoadingShowsProgressText() {
        setScreen(
            state = GalleryScreenState(
                items = listOf(FakeGalleryData.summary(1)),
                listStatus = GalleryListStatus.Content,
                appendStatus = GalleryAppendStatus.Loading,
            ),
        )

        composeRule.onNodeWithText("加载中…").assertExists()
    }

    @Test
    fun refreshErrorBannerKeepsContentAndRetries() {
        var refreshes = 0
        setScreen(
            state = GalleryScreenState(
                items = listOf(FakeGalleryData.summary(1)),
                listStatus = GalleryListStatus.Content,
                refreshError = AppError.Http(500),
            ),
            onRefresh = { refreshes += 1 },
        )

        composeRule.onNodeWithText("画廊 01").assertExists()
        composeRule.onNodeWithText("刷新失败：服务器返回异常状态，请稍后重试。").assertExists()
        composeRule.onNodeWithTag("gallery_refresh_retry").performClick()
        assertEquals(1, refreshes)
    }

    private fun setScreen(
        state: GalleryScreenState,
        onRefresh: () -> Unit = {},
        onRetry: () -> Unit = {},
        onRetryAppend: () -> Unit = {},
        onOpenGallery: (GallerySummary) -> Unit = {},
        onJumpToPage: (Int) -> Unit = {},
        compact: Boolean = true,
        expanded: Boolean = false,
        searchState: SearchScreenState = SearchScreenState(),
        searchActions: GallerySearchActions = GallerySearchActions(),
        tagTranslations: TagTranslations = EmptyTagTranslations,
        tagDisplayMode: TagDisplayMode = TagDisplayMode.ENGLISH,
        cardMarkers: GalleryMarkers = GalleryMarkers(),
    ) {
        composeRule.setContent {
            EmakiTheme(themeMode = FolioThemeMode.Paper) {
                GalleryScreen(
                    state = state,
                    onRefresh = onRefresh,
                    onRetry = onRetry,
                    onRetryAppend = onRetryAppend,
                    onOpenGallery = onOpenGallery,
                    onJumpToPage = onJumpToPage,
                    compact = compact,
                    expanded = expanded,
                    searchState = searchState,
                    searchActions = searchActions,
                    tagTranslations = tagTranslations,
                    tagDisplayMode = tagDisplayMode,
                    cardMarkers = cardMarkers,
                )
            }
        }
    }

    private companion object {
        const val TIMEOUT = 5_000L
    }
}
