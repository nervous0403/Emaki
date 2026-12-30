package com.emaki.feature.library

import android.app.Application
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToNode
import com.emaki.core.common.result.AppError
import com.emaki.core.common.result.AppResult
import com.emaki.core.designsystem.theme.EmakiTheme
import com.emaki.core.designsystem.theme.FolioThemeMode
import com.emaki.core.testing.FakeGalleryData
import com.emaki.core.testing.FakeGalleryRepository
import com.emaki.core.testing.MainDispatcherRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [36], qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
class PopularRouteTest {
    private val dispatcher = UnconfinedTestDispatcher()

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule(dispatcher)

    @get:Rule
    val composeRule = createComposeRule()

    private fun setRoute(
        repo: FakeGalleryRepository,
        onOpenGallery: (com.emaki.domain.gallery.GallerySummary) -> Unit = {},
    ) {
        val vm = PopularViewModel(repo)
        composeRule.setContent {
            EmakiTheme(themeMode = FolioThemeMode.Paper) {
                PopularRoute(
                    viewModel = vm,
                    compact = true,
                    expanded = false,
                    onOpenGallery = onOpenGallery,
                )
            }
        }
        composeRule.waitForIdle()
    }

    private fun waitForCard(gid: Long) {
        composeRule.waitUntil(TIMEOUT) {
            composeRule.onAllNodesWithTag("popular_card_$gid").fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test
    fun popularGridShowsHottestGalleriesAndOpensDetailCallback() {
        val opened = mutableListOf<Long>()
        val repo = FakeGalleryRepository(
            popularHandler = { pageIndex ->
                AppResult.Success(
                    FakeGalleryData.page(
                        pageIndex = pageIndex,
                        count = 4,
                        hasNext = false,
                        resultCount = "520",
                        totalPages = 21,
                        prefix = "热门",
                    ),
                )
            },
        )
        setRoute(repo, onOpenGallery = { opened += it.gid })

        waitForCard(1)
        composeRule.onNodeWithText("热门画廊").assertExists()
        composeRule.onNodeWithText("520 条").assertExists()
        composeRule.onNodeWithText("热门 01").assertExists()
        composeRule.onNodeWithTag("popular_card_1").performClick()
        composeRule.waitForIdle()

        assertEquals(listOf(1L), opened)
        assertEquals(listOf(0), repo.popularRequests)
    }

    @Test
    fun initialErrorShowsRetryAndRecovers() {
        var fail = true
        val repo = FakeGalleryRepository(
            popularHandler = { pageIndex ->
                if (fail) {
                    AppResult.Failure(AppError.Http(500))
                } else {
                    AppResult.Success(
                        FakeGalleryData.page(
                            pageIndex = pageIndex,
                            count = 2,
                            hasNext = false,
                            prefix = "热门",
                        ),
                    )
                }
            },
        )
        setRoute(repo)

        composeRule.waitUntil(TIMEOUT) {
            composeRule.onAllNodesWithTag("popular_error").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("无法加载热门").assertExists()
        composeRule.onNodeWithText("服务器返回异常状态，请稍后重试。").assertExists()

        fail = false
        composeRule.onNodeWithText("重试").performClick()
        waitForCard(1)
        composeRule.onNodeWithText("热门 01").assertExists()
        assertEquals(listOf(0, 0), repo.popularRequests)
    }

    @Test
    fun emptyPopularListShowsEmptyStateAndRefreshReloads() {
        var first = true
        val repo = FakeGalleryRepository(
            popularHandler = { pageIndex ->
                if (first) {
                    first = false
                    AppResult.Success(
                        FakeGalleryData.page(pageIndex = pageIndex, count = 0, hasNext = false, prefix = "热门"),
                    )
                } else {
                    AppResult.Success(
                        FakeGalleryData.page(pageIndex = pageIndex, count = 2, hasNext = false, prefix = "热门"),
                    )
                }
            },
        )
        setRoute(repo)

        composeRule.waitUntil(TIMEOUT) {
            composeRule.onAllNodesWithTag("popular_empty").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("暂无热门画廊").assertExists()

        composeRule.onNodeWithText("重试").performClick()
        waitForCard(1)
        composeRule.onNodeWithText("热门 01").assertExists()
        assertEquals(listOf(0, 0), repo.popularRequests)
    }

    @Test
    fun appendFailureShowsRetryFooterAndRetryLoadsNextPage() {
        var pageOneAttempts = 0
        val repo = FakeGalleryRepository(
            popularHandler = { pageIndex ->
                if (pageIndex == 0) {
                    AppResult.Success(
                        FakeGalleryData.page(
                            pageIndex = 0,
                            count = 25,
                            hasNext = true,
                            resultCount = "520",
                            totalPages = 21,
                            prefix = "热门",
                        ),
                    )
                } else {
                    pageOneAttempts += 1
                    if (pageOneAttempts == 1) {
                        AppResult.Failure(AppError.Timeout)
                    } else {
                        AppResult.Success(
                            FakeGalleryData.page(
                                pageIndex = 1,
                                count = 3,
                                hasNext = false,
                                resultCount = "520",
                                totalPages = 21,
                                prefix = "热门",
                            ),
                        )
                    }
                }
            },
        )
        setRoute(repo)
        waitForCard(1)

        composeRule.onNodeWithTag("popular_grid").performScrollToIndex(24)
        composeRule.waitUntil(TIMEOUT) {
            composeRule.onAllNodesWithTag("popular_load_more_error").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("popular_grid")
            .performScrollToNode(hasTestTag("popular_load_more_retry"))
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("popular_load_more_retry").performClick()
        composeRule.waitUntil(TIMEOUT) { pageOneAttempts == 2 }
        composeRule.onNodeWithTag("popular_grid")
            .performScrollToNode(hasTestTag("popular_card_26"))
        composeRule.waitForIdle()
        composeRule.onNodeWithText("热门 26").assertExists()
        assertEquals(listOf(0, 1, 1), repo.popularRequests)
    }

    @Test
    fun refreshFailureKeepsItemsAndShowsErrorBanner() {
        var fail = false
        val repo = FakeGalleryRepository(
            popularHandler = { pageIndex ->
                if (fail) {
                    AppResult.Failure(AppError.Timeout)
                } else {
                    AppResult.Success(
                        FakeGalleryData.page(
                            pageIndex = pageIndex,
                            count = 2,
                            hasNext = false,
                            resultCount = "2",
                            prefix = "热门",
                        ),
                    )
                }
            },
        )
        setRoute(repo)
        waitForCard(1)

        fail = true
        composeRule.onNodeWithTag("popular_refresh").performClick()
        composeRule.waitUntil(TIMEOUT) {
            composeRule.onAllNodesWithTag("popular_refresh_error").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("popular_card_1").assertExists()
        composeRule.onNodeWithText("刷新失败：请求超时，请稍后重试。").assertExists()

        fail = false
        composeRule.onNodeWithTag("popular_refresh_retry").performClick()
        composeRule.waitUntil(TIMEOUT) {
            composeRule.onAllNodesWithTag("popular_refresh_error").fetchSemanticsNodes().isEmpty()
        }
        composeRule.onNodeWithTag("popular_card_1").assertExists()
    }

    private companion object {
        const val TIMEOUT = 5_000L
    }
}
