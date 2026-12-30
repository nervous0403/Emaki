package com.emaki.feature.library

import android.app.Application
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import com.emaki.core.common.result.AppError
import com.emaki.core.common.result.AppResult
import com.emaki.core.designsystem.theme.EmakiTheme
import com.emaki.core.designsystem.theme.FolioThemeMode
import com.emaki.core.testing.FakeGalleryData
import com.emaki.core.testing.FakeTopListData
import com.emaki.core.testing.FakeTopListRepository
import com.emaki.core.testing.MainDispatcherRule
import com.emaki.domain.gallery.GallerySummary
import com.emaki.domain.toplist.TopListCategory
import com.emaki.domain.toplist.TopListGalleryPage
import com.emaki.domain.toplist.TopListOverview
import com.emaki.domain.toplist.TopListPeriod
import com.emaki.domain.toplist.TopListRankedGallery
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [36], qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
class TopListRouteTest {
    private val dispatcher = UnconfinedTestDispatcher()

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule(dispatcher)

    @get:Rule
    val composeRule = createComposeRule()

    private fun setRoute(
        repo: FakeTopListRepository,
        onOpenGallery: (GallerySummary) -> Unit = {},
        onOpenDetail: (Long, String, String) -> Unit = { _, _, _ -> },
    ) {
        val vm = TopListViewModel(repo)
        composeRule.setContent {
            EmakiTheme(themeMode = FolioThemeMode.Paper) {
                TopListRoute(
                    viewModel = vm,
                    compact = true,
                    expanded = false,
                    onOpenGallery = onOpenGallery,
                    onOpenDetail = onOpenDetail,
                )
            }
        }
        composeRule.waitForIdle()
    }

    private fun waitForTag(tag: String) {
        composeRule.waitUntil(TIMEOUT) {
            composeRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test
    fun routeShowsRankingsWithRankScoreAndOpensGallery() {
        val opened = mutableListOf<Long>()
        val repo = FakeTopListRepository(
            onRanked = { topListId, page ->
                AppResult.Success(FakeTopListData.ranked(topListId, page, count = 4, hasMore = true, totalPages = 200))
            },
        )
        setRoute(repo, onOpenGallery = { opened += it.gid })

        waitForTag("toplist_card_1")
        composeRule.onNodeWithText("画廊 · 昨日").assertExists()
        composeRule.onNodeWithText("共 200 页").assertExists()
        composeRule.onNodeWithTag("toplist_rank_1").assertExists()
        composeRule.onNodeWithText("#1 · 1,999,999").assertExists()
        composeRule.onNodeWithText("榜单 01").assertExists()

        composeRule.onNodeWithTag("toplist_card_1").performClick()
        composeRule.waitForIdle()
        assertEquals(listOf(1L), opened)
        assertEquals(listOf(15 to 0), repo.rankedRequests)
    }

    @Test
    fun periodAndCategorySwitchQueryCorrectBoardsAndOverviewEntriesOpenDetail() {
        val openedGalleries = mutableListOf<Long>()
        val openedDetails = mutableListOf<Triple<Long, String, String>>()
        val baseOverview = FakeTopListData.overview()
        val overview = TopListOverview(
            title = baseOverview.title,
            boards = baseOverview.boards.map { board ->
                if (board.category == TopListCategory.UPLOADERS && board.period == TopListPeriod.ALL_TIME) {
                    board.copy(
                        entries = board.entries.map { entry ->
                            entry.copy(gid = 9L, token = "tok9")
                        },
                    )
                } else {
                    board
                }
            },
        )
        val repo = FakeTopListRepository(
            onOverview = { AppResult.Success(overview) },
            onRanked = { topListId, page ->
                AppResult.Success(FakeTopListData.ranked(topListId, page, count = 3, hasMore = false, totalPages = 1))
            },
        )
        setRoute(
            repo = repo,
            onOpenGallery = { openedGalleries += it.gid },
            onOpenDetail = { gid, token, title -> openedDetails += Triple(gid, token, title) },
        )
        waitForTag("toplist_card_1")

        composeRule.onNodeWithTag("toplist_period_ALL_TIME").performClick()
        composeRule.waitUntil(TIMEOUT) { repo.rankedRequests.size == 2 }
        composeRule.onNodeWithText("画廊 · 全部").assertExists()
        assertEquals(11 to 0, repo.rankedRequests.last())

        composeRule.onNodeWithTag("toplist_category_UPLOADERS").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("上传者 · 全部").assertExists()
        composeRule.onNodeWithTag("toplist_overview_note").assertExists()
        composeRule.onNodeWithText("前 3 名").assertExists()
        composeRule.onNodeWithTag("toplist_overview_1").performClick()
        composeRule.waitForIdle()

        assertEquals(2, repo.rankedRequests.size)
        assertEquals(listOf(Triple(9L, "tok9", "UPLOADERS 条目 1")), openedDetails)
        assertTrue(openedGalleries.isEmpty())

        composeRule.onNodeWithTag("toplist_category_GALLERIES").performClick()
        composeRule.waitUntil(TIMEOUT) { repo.rankedRequests.size == 3 }
        assertEquals(11 to 0, repo.rankedRequests.last())
        waitForTag("toplist_card_1")
    }

    @Test
    fun loadMoreRequestsNextPageAndAppendsRankedItems() {
        val repo = FakeTopListRepository(
            onRanked = { topListId, page ->
                AppResult.Success(
                    if (page == 0) {
                        FakeTopListData.ranked(topListId, 0, count = 2, hasMore = true, totalPages = 2)
                    } else {
                        TopListGalleryPage(
                            title = "Toplist $topListId",
                            rankings = listOf(
                                TopListRankedGallery(
                                    rank = 3,
                                    score = 1_000L,
                                    gallery = FakeGalleryData.summary(3, prefix = "榜单"),
                                ),
                            ),
                            pagination = com.emaki.domain.gallery.PageInfo(currentPage = 2, totalPages = 2),
                        )
                    },
                )
            },
        )
        setRoute(repo)
        waitForTag("toplist_card_1")

        composeRule.onNodeWithTag("toplist_grid").performScrollToNode(hasTestTag("toplist_load_more"))
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("toplist_load_more").performClick()
        composeRule.waitUntil(TIMEOUT) { repo.rankedRequests.size == 2 }
        composeRule.onNodeWithTag("toplist_grid").performScrollToNode(hasTestTag("toplist_card_3"))
        composeRule.waitForIdle()

        composeRule.onNodeWithText("榜单 03").assertExists()
        assertEquals(listOf(15 to 0, 15 to 1), repo.rankedRequests)
    }

    @Test
    fun overviewErrorShowsRetryAndRecovers() {
        var fail = true
        val repo = FakeTopListRepository(
            onOverview = {
                if (fail) {
                    AppResult.Failure(AppError.Http(500))
                } else {
                    AppResult.Success(FakeTopListData.overview())
                }
            },
        )
        setRoute(repo)

        waitForTag("toplist_overview_error")
        composeRule.onNodeWithText("无法加载榜单分类").assertExists()

        fail = false
        composeRule.onNodeWithText("重试").performClick()
        waitForTag("toplist_card_1")
        composeRule.onNodeWithText("画廊 · 昨日").assertExists()
        assertEquals(2, repo.overviewCalls)
    }

    @Test
    fun rankedErrorShowsRetryAndRecovers() {
        var fail = true
        val repo = FakeTopListRepository(
            onRanked = { topListId, page ->
                if (fail) {
                    AppResult.Failure(AppError.Timeout)
                } else {
                    AppResult.Success(FakeTopListData.ranked(topListId, page, count = 2, hasMore = false, totalPages = 1))
                }
            },
        )
        setRoute(repo)

        waitForTag("toplist_error")
        composeRule.onNodeWithText("无法加载排行榜").assertExists()
        composeRule.onNodeWithText("请求超时，请稍后重试。").assertExists()

        fail = false
        composeRule.onNodeWithText("重试").performClick()
        waitForTag("toplist_card_1")
        assertEquals(listOf(15 to 0, 15 to 0), repo.rankedRequests)
    }

    @Test
    fun emptyRankedPageShowsEmptyState() {
        val repo = FakeTopListRepository(
            onRanked = { topListId, page ->
                AppResult.Success(
                    TopListGalleryPage(
                        title = "empty",
                        rankings = emptyList(),
                        pagination = com.emaki.domain.gallery.PageInfo(),
                    ),
                )
            },
        )
        setRoute(repo)

        waitForTag("toplist_empty")
        composeRule.onNodeWithText("暂无排行数据").assertExists()
    }

    private companion object {
        const val TIMEOUT = 5_000L
    }
}
