package com.emaki.feature.gallery

import android.app.Application
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import com.emaki.core.common.result.AppError
import com.emaki.core.common.result.AppResult
import com.emaki.core.designsystem.theme.EmakiTheme
import com.emaki.core.designsystem.theme.FolioThemeMode
import com.emaki.core.testing.FakeGalleryData
import com.emaki.core.testing.FakeGalleryRepository
import com.emaki.core.testing.FakeSearchRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [36], qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
class GalleryRouteTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun homeLoadsFirstPageScrollsToLoadMoreAndStopsAtLastPage() {
        val repo = FakeGalleryRepository(
            homeHandler = { page ->
                AppResult.Success(
                    if (page == 0) {
                        FakeGalleryData.page(
                            pageIndex = 0,
                            count = 25,
                            hasNext = true,
                            resultCount = "1,284",
                            totalPages = 2,
                        )
                    } else {
                        FakeGalleryData.page(pageIndex = 1, count = 3, hasNext = false, totalPages = 2)
                    },
                )
            },
        )
        setRoute(GalleryViewModel(repo))

        waitForCard(1)
        composeRule.onNodeWithText("画廊 01").assertExists()

        composeRule.onNodeWithTag("gallery_grid").performScrollToIndex(24)
        composeRule.waitUntil(TIMEOUT) { repo.homeRequests.size == 2 }
        composeRule.waitUntil(TIMEOUT) {
            composeRule.onAllNodesWithTag("gallery_card_26").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("gallery_grid").performScrollToIndex(27)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("画廊 28").assertExists()
        assertEquals(listOf(0, 1), repo.homeRequests)
    }

    @Test
    fun initialErrorShowsErrorStateAndRetryRecovers() {
        var fail = true
        val repo = FakeGalleryRepository(
            homeHandler = {
                if (fail) {
                    AppResult.Failure(AppError.Http(500))
                } else {
                    AppResult.Success(FakeGalleryData.page(pageIndex = 0, count = 2, hasNext = false))
                }
            },
        )
        setRoute(GalleryViewModel(repo))

        composeRule.waitUntil(TIMEOUT) {
            composeRule.onAllNodesWithText("加载失败").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("服务器返回异常状态，请稍后重试。").assertExists()

        fail = false
        composeRule.onNodeWithText("重试").performClick()
        waitForCard(1)

        composeRule.onNodeWithText("画廊 01").assertExists()
        assertEquals(listOf(0, 0), repo.homeRequests)
    }

    @Test
    fun emptyResultShowsEmptyStateAndRefreshReloads() {
        var first = true
        val repo = FakeGalleryRepository(
            homeHandler = {
                if (first) {
                    first = false
                    AppResult.Success(FakeGalleryData.page(pageIndex = 0, count = 0, hasNext = false))
                } else {
                    AppResult.Success(
                        FakeGalleryData.page(pageIndex = 0, count = 2, hasNext = false, resultCount = "2"),
                    )
                }
            },
        )
        setRoute(GalleryViewModel(repo))

        composeRule.waitUntil(TIMEOUT) {
            composeRule.onAllNodesWithText("还没有画廊").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("下拉刷新或点击刷新，获取最新内容。").assertExists()

        composeRule.onNodeWithText("刷新").performClick()
        waitForCard(1)

        assertEquals(listOf(0, 0), repo.homeRequests)
    }

    @Test
    fun refreshFailureKeepsItemsAndBannerRetryReloads() {
        var fail = false
        val repo = FakeGalleryRepository(
            homeHandler = {
                if (fail) {
                    AppResult.Failure(AppError.Timeout)
                } else {
                    AppResult.Success(FakeGalleryData.page(pageIndex = 0, count = 2, hasNext = false))
                }
            },
        )
        setRoute(GalleryViewModel(repo))

        waitForCard(1)
        fail = true
        composeRule.onNodeWithTag("gallery_fab").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("gallery_quick_refresh").performClick()
        composeRule.waitUntil(TIMEOUT) {
            composeRule.onAllNodesWithTag("gallery_refresh_error").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("画廊 01").assertExists()

        fail = false
        composeRule.onNodeWithTag("gallery_refresh_retry").performClick()
        composeRule.waitUntil(TIMEOUT) {
            composeRule.onAllNodesWithTag("gallery_refresh_error").fetchSemanticsNodes().isEmpty()
        }
        assertEquals(listOf(0, 0, 0), repo.homeRequests)
    }

    @Test
    fun pullToRefreshGestureReloadsFirstPage() {
        val repo = FakeGalleryRepository(
            homeHandler = { page ->
                AppResult.Success(FakeGalleryData.page(pageIndex = page, count = 2, hasNext = false))
            },
        )
        setRoute(GalleryViewModel(repo))

        waitForCard(1)
        composeRule.onNodeWithTag("gallery_grid").performTouchInput {
            swipeDown(startY = top + 1f, endY = bottom, durationMillis = 400)
        }
        composeRule.waitUntil(TIMEOUT) { repo.homeRequests.size == 2 }
        assertEquals(listOf(0, 0), repo.homeRequests)
    }

    @Test
    fun jumpToPageReloadsRequestedPage() {
        val repo = FakeGalleryRepository(
            homeHandler = { page ->
                AppResult.Success(
                    FakeGalleryData.page(
                        pageIndex = page,
                        count = 25,
                        hasNext = page < 9,
                        totalPages = 10,
                    ),
                )
            },
        )
        setRoute(GalleryViewModel(repo))

        waitForCard(1)
        composeRule.onNodeWithTag("gallery_fab").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("gallery_quick_jump").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("jump_page_input").performTextInput("3")
        composeRule.onNodeWithTag("jump_page_confirm").performClick()

        waitForCard(51)
        composeRule.onNodeWithText("画廊 51").assertExists()
        assertEquals(listOf(0, 2), repo.homeRequests)
    }

    @Test
    fun expandedGalleryDoesNotOpenDetailUntilCardClicked() {
        val repo = FakeGalleryRepository()
        val opened = mutableListOf<Long>()
        composeRule.setContent {
            EmakiTheme(themeMode = FolioThemeMode.Paper) {
                GalleryRoute(
                    viewModel = GalleryViewModel(repo),
                    searchViewModel = SearchViewModel(FakeSearchRepository()),
                    compact = false,
                    expanded = true,
                    onOpenGallery = { opened += it.gid },
                )
            }
        }

        waitForCard(1)
        composeRule.waitForIdle()
        assertTrue(opened.isEmpty())

        composeRule.onNodeWithTag("gallery_card_1").performClick()
        assertEquals(listOf(1L), opened)
    }

    @Test
    fun quickSearchRunsInlineAndExitRestoresTheChannelFeed() {
        val galleryRepo = FakeGalleryRepository()
        val searchRepo = FakeSearchRepository()
        setRoute(GalleryViewModel(galleryRepo), SearchViewModel(searchRepo))

        waitForCard(1)
        composeRule.onNodeWithTag("gallery_search_input").performTextInput("artist:foo")
        composeRule.onNodeWithTag("search_submit").performClick()
        composeRule.waitUntil(TIMEOUT) {
            composeRule.onAllNodesWithText("搜索结果 01").fetchSemanticsNodes().isNotEmpty()
        }

        assertEquals(listOf("artist:foo"), searchRepo.searchRequests.map { it.keyword })
        composeRule.onNodeWithTag("search_grid").assertExists()
        composeRule.onNodeWithTag("gallery_grid").assertDoesNotExist()

        composeRule.onNodeWithTag("search_exit").performClick()
        waitForCard(1)
        composeRule.onNodeWithTag("gallery_grid").assertExists()
        composeRule.onNodeWithTag("search_grid").assertDoesNotExist()
    }

    @Test
    fun applyingCategoryFiltersFromBrowseSearchesImmediatelyAndResetsInline() {
        val galleryRepo = FakeGalleryRepository()
        val searchRepo = FakeSearchRepository()
        setRoute(GalleryViewModel(galleryRepo), SearchViewModel(searchRepo))

        waitForCard(1)
        assertEquals(0, searchRepo.searchRequests.size)

        composeRule.onNodeWithTag("search_filter_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("search_category_MISC").performScrollTo().performClick()
        composeRule.mainClock.advanceTimeBy(400)
        composeRule.onNodeWithTag("search_panel_apply").performClick()
        composeRule.waitUntil(TIMEOUT) { searchRepo.searchRequests.size == 1 }

        val filtered = searchRepo.searchRequests[0]
        assertEquals(setOf(com.emaki.domain.gallery.GalleryCategory.MISC), filtered.hiddenCategories)
        composeRule.waitUntil(TIMEOUT) {
            composeRule.onAllNodesWithText("隐藏 1 类").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.waitUntil(TIMEOUT) {
            composeRule.onAllNodesWithText("搜索结果 01").fetchSemanticsNodes().isNotEmpty()
        }

        composeRule.onNodeWithTag("search_reset_filters").performClick()
        composeRule.waitUntil(TIMEOUT) { searchRepo.searchRequests.size == 2 }
        assertTrue(searchRepo.searchRequests[1].hiddenCategories.isEmpty())
    }

    @Test
    fun submittingSearchApplyingFiltersResettingAndExitingScrollListsToTop() {
        val galleryRepo = FakeGalleryRepository()
        val searchRepo = FakeSearchRepository()
        setRoute(GalleryViewModel(galleryRepo), SearchViewModel(searchRepo))

        waitForCard(1)
        composeRule.onNodeWithTag("gallery_grid").performScrollToIndex(20)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("gallery_card_1").assertDoesNotExist()

        composeRule.onNodeWithTag("gallery_search_input").performTextInput("artist:foo")
        composeRule.onNodeWithTag("search_submit").performClick()
        composeRule.waitUntil(TIMEOUT) {
            composeRule.onAllNodesWithText("搜索结果 01").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("gallery_card_1").assertExists()

        composeRule.onNodeWithTag("search_grid").performScrollToIndex(20)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("gallery_card_1").assertDoesNotExist()

        // Applying filters re-runs the search and scrolls the results back to the top.
        composeRule.onNodeWithTag("search_filter_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("search_category_MISC").performScrollTo().performClick()
        composeRule.mainClock.advanceTimeBy(400)
        composeRule.onNodeWithTag("search_panel_apply").performClick()
        composeRule.waitUntil(TIMEOUT) { searchRepo.searchRequests.size == 2 }
        composeRule.waitUntil(TIMEOUT) {
            composeRule.onAllNodesWithText("搜索结果 01").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("gallery_card_1").assertExists()

        // Resetting filters also scrolls back to the top.
        composeRule.onNodeWithTag("search_grid").performScrollToIndex(20)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("gallery_card_1").assertDoesNotExist()
        composeRule.onNodeWithTag("search_reset_filters").performClick()
        composeRule.waitUntil(TIMEOUT) { searchRepo.searchRequests.size == 3 }
        composeRule.waitUntil(TIMEOUT) {
            composeRule.onAllNodesWithText("搜索结果 01").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("gallery_card_1").assertExists()

        // Leaving search returns to the feed at the top.
        composeRule.onNodeWithTag("search_grid").performScrollToIndex(20)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("search_exit").performClick()
        waitForCard(1)
        composeRule.onNodeWithTag("gallery_card_1").assertExists()
        composeRule.onNodeWithTag("search_grid").assertDoesNotExist()
    }

    @Test
    fun searchResultsUseWaterfallOnExpandedLayout() {
        val galleryRepo = FakeGalleryRepository()
        val searchViewModel = SearchViewModel(FakeSearchRepository())
        composeRule.setContent {
            EmakiTheme(themeMode = FolioThemeMode.Paper) {
                GalleryRoute(
                    viewModel = GalleryViewModel(galleryRepo),
                    searchViewModel = searchViewModel,
                    compact = false,
                    expanded = true,
                    onOpenGallery = {},
                )
            }
        }

        composeRule.onNodeWithTag("gallery_search_input").performTextInput("artist:foo")
        composeRule.onNodeWithTag("search_submit").performClick()
        composeRule.waitUntil(TIMEOUT) {
            composeRule.onAllNodesWithText("搜索结果 01").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("search_grid").assertExists()
        composeRule.onNodeWithTag("search_list").assertDoesNotExist()
    }

    private fun setRoute(
        viewModel: GalleryViewModel,
        searchViewModel: SearchViewModel = SearchViewModel(FakeSearchRepository()),
    ) {
        composeRule.setContent {
            EmakiTheme(themeMode = FolioThemeMode.Paper) {
                GalleryRoute(
                    viewModel = viewModel,
                    searchViewModel = searchViewModel,
                    compact = true,
                    expanded = false,
                    onOpenGallery = {},
                )
            }
        }
    }

    private fun waitForCard(gid: Long) {
        composeRule.waitUntil(TIMEOUT) {
            composeRule.onAllNodesWithTag("gallery_card_$gid").fetchSemanticsNodes().isNotEmpty()
        }
    }

    private companion object {
        const val TIMEOUT = 5_000L
    }
}
