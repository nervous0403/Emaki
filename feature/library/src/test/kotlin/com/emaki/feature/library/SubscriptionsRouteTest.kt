package com.emaki.feature.library

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.hasTestTag
import com.emaki.core.common.result.AppError
import com.emaki.core.common.result.AppResult
import com.emaki.core.designsystem.theme.EmakiTheme
import com.emaki.core.designsystem.theme.FolioThemeMode
import com.emaki.core.testing.FakeAccountRepository
import com.emaki.core.testing.FakeGalleryData
import com.emaki.core.testing.FakeSubscriptionsRepository
import com.emaki.core.testing.MainDispatcherRule
import com.emaki.domain.gallery.GallerySummary
import com.emaki.domain.gallery.PageInfo
import com.emaki.domain.library.SubscriptionTag
import com.emaki.domain.library.SubscriptionsPage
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
class SubscriptionsRouteTest {
    private val dispatcher = UnconfinedTestDispatcher()

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule(dispatcher)

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private fun tag(namespace: String, name: String, weight: Int = 10, id: Long = 100L) = SubscriptionTag(
        namespace = namespace,
        tag = name.substringAfter(':', name),
        siteTagId = id,
        name = name,
        weight = weight,
    )

    private fun page(
        galleries: List<GallerySummary>,
        page: Int = 0,
        hasNext: Boolean = false,
        hasWatchedTags: Boolean = true,
        resultCount: String? = null,
    ) = SubscriptionsPage(
        galleries = galleries,
        pagination = PageInfo(
            currentPage = page + 1,
            totalPages = if (hasNext) page + 2 else page + 1,
            nextUrl = if (hasNext) "https://example.invalid/watched?page=${page + 1}" else null,
        ),
        hasWatchedTags = hasWatchedTags,
        resultCount = resultCount,
    )

    private fun setRoute(
        repo: FakeSubscriptionsRepository,
        account: FakeAccountRepository = FakeAccountRepository(signedIn = true),
        onOpenGallery: (GallerySummary) -> Unit = {},
        onOpenTag: (String) -> Unit = {},
        onOpenLogin: () -> Unit = {},
    ): SubscriptionsViewModel {
        val vm = SubscriptionsViewModel(repo, account)
        composeRule.setContent {
            EmakiTheme(themeMode = FolioThemeMode.Paper) {
                SubscriptionsRoute(
                    viewModel = vm,
                    compact = true,
                    expanded = false,
                    onOpenGallery = onOpenGallery,
                    onOpenTag = onOpenTag,
                    onOpenLogin = onOpenLogin,
                )
            }
        }
        composeRule.waitForIdle()
        return vm
    }

    private fun waitForTag(tag: String) {
        composeRule.waitUntil(TIMEOUT) {
            composeRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test
    fun signedInRouteShowsGroupedTagsWatchedGridAndOpensCallbacks() {
        val opened = mutableListOf<Long>()
        val openedTags = mutableListOf<String>()
        val repo = FakeSubscriptionsRepository(
            refreshTagsHandler = {
                AppResult.Success(
                    listOf(
                        tag("language", "language:chinese", 10, 3437L),
                        tag("artist", "artist:aoi", 8, 1001L),
                    ),
                )
            },
            watchedHandler = { pageIndex ->
                AppResult.Success(
                    page(
                        galleries = listOf(
                            FakeGalleryData.summary(1, "订阅"),
                            FakeGalleryData.summary(2, "订阅"),
                        ),
                        page = pageIndex,
                        hasNext = true,
                        resultCount = "36",
                    ),
                )
            },
        )
        setRoute(
            repo = repo,
            onOpenGallery = { opened += it.gid },
            onOpenTag = { openedTags += it },
        )

        waitForTag("subscriptions_card_1")
        composeRule.onNodeWithTag("subscriptions_tags_header").assertExists()
        composeRule.onNodeWithTag("subscription_tag_language:chinese").assertExists()
        composeRule.onNodeWithTag("subscription_tag_artist:aoi").assertExists()
        composeRule.onNodeWithText("语言").assertExists()
        composeRule.onNodeWithText("画师").assertExists()
        composeRule.onNodeWithText("已关注标签").assertExists()
        composeRule.onNodeWithText("2 个").assertExists()
        composeRule.onNodeWithText("订阅更新").assertExists()
        composeRule.onNodeWithText("36 条").assertExists()
        composeRule.onNodeWithText("订阅 01").assertExists()

        composeRule.onNodeWithTag("subscription_tag_open_language:chinese").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("subscriptions_card_1").performClick()
        composeRule.waitForIdle()
        assertEquals(listOf("language:chinese"), openedTags)
        assertEquals(listOf(1L), opened)
    }

    @Test
    fun addTagDialogValidatesSubmitsAndRemoveUpdatesWatchedTags() {
        val existing = tag("language", "language:chinese", 10, 3437L)
        val repo = FakeSubscriptionsRepository(
            refreshTagsHandler = { AppResult.Success(listOf(existing)) },
            addWatchedTagHandler = { name ->
                AppResult.Success(listOf(existing, tag("artist", name, 10, 2002L)))
            },
            removeWatchedTagHandler = { target ->
                AppResult.Success(listOf(existing).filterNot { it.name == target.name })
            },
            watchedHandler = { pageIndex ->
                AppResult.Success(
                    page(
                        galleries = listOf(FakeGalleryData.summary(1, "订阅")),
                        page = pageIndex,
                        resultCount = "1",
                    ),
                )
            },
        )
        setRoute(repo)
        waitForTag("subscriptions_card_1")

        composeRule.onNodeWithTag("subscriptions_add_tag").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("subscriptions_add_dialog").assertExists()
        composeRule.onNodeWithTag("subscriptions_add_submit").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("subscriptions_add_tag_error").assertTextEquals("标签不能为空")

        composeRule.onNodeWithTag("subscriptions_add_tag_input").performTextInput("  artist:aoi  ")
        composeRule.onNodeWithTag("subscriptions_add_submit").performClick()
        composeRule.waitUntil(TIMEOUT) {
            composeRule.onAllNodesWithTag("subscriptions_notice").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("已关注「artist:aoi」").assertExists()
        composeRule.onNodeWithTag("subscriptions_add_dialog").assertDoesNotExist()
        composeRule.onNodeWithTag("subscription_tag_artist:aoi").assertExists()
        assertEquals(listOf("artist:aoi"), repo.addRequests)

        composeRule.onNodeWithTag("subscription_tag_remove_artist:aoi").performClick()
        composeRule.waitUntil(TIMEOUT) {
            composeRule.onAllNodesWithTag("subscription_tag_artist:aoi").fetchSemanticsNodes().isEmpty()
        }
        composeRule.onNodeWithText("已取消关注「artist:aoi」").assertExists()
        assertEquals(listOf("artist:aoi"), repo.removeRequests.map { it.name })
    }

    @Test
    fun signedOutShowsGuidanceAndLoginCallback() {
        var loginClicks = 0
        val repo = FakeSubscriptionsRepository()
        setRoute(
            repo = repo,
            account = FakeAccountRepository(signedIn = false),
            onOpenLogin = { loginClicks += 1 },
        )

        composeRule.onNodeWithTag("subscriptions_signed_out").assertExists()
        composeRule.onNodeWithText("登录后管理订阅").assertExists()
        composeRule.onNodeWithText("去登录").performClick()
        composeRule.waitForIdle()
        assertEquals(1, loginClicks)
        assertEquals(0, repo.refreshTagCalls)
        assertEquals(emptyList<Int>(), repo.watchedRequests)
    }

    @Test
    fun emptyTagsAndEmptyWatchedFeedShowEmptyStates() {
        val repo = FakeSubscriptionsRepository(
            refreshTagsHandler = { AppResult.Success(emptyList()) },
            watchedHandler = { pageIndex ->
                AppResult.Success(page(galleries = emptyList(), page = pageIndex, hasWatchedTags = false))
            },
        )
        setRoute(repo)

        waitForTag("subscriptions_tags_empty")
        composeRule.onNodeWithText("尚未关注任何标签").assertExists()
        composeRule.onNodeWithTag("subscriptions_watched_empty").assertExists()
        composeRule.onNodeWithText("还没有关注的标签").assertExists()
        composeRule.onNodeWithTag("subscriptions_add_tag_empty").assertExists()
    }

    @Test
    fun errorWithNoContentShowsRetryAndRecovers() {
        var fail = true
        val repo = FakeSubscriptionsRepository(
            refreshTagsHandler = { AppResult.Success(emptyList()) },
            watchedHandler = { pageIndex ->
                if (fail) {
                    AppResult.Failure(AppError.Timeout)
                } else {
                    AppResult.Success(
                        page(
                            galleries = listOf(FakeGalleryData.summary(1, "订阅")),
                            page = pageIndex,
                            resultCount = "1",
                        ),
                    )
                }
            },
        )
        setRoute(repo)

        waitForTag("subscriptions_error")
        composeRule.onNodeWithText("无法加载订阅").assertExists()
        composeRule.onNodeWithText("请求超时，请稍后重试。").assertExists()

        fail = false
        composeRule.onNodeWithText("重试").performClick()
        waitForTag("subscriptions_card_1")
        composeRule.onNodeWithText("订阅 01").assertExists()
        assertEquals(listOf(0, 0), repo.watchedRequests)
    }

    @Test
    fun loadMoreRequestsNextPageAndAppendsDedupedGallery() {
        val repo = FakeSubscriptionsRepository(
            refreshTagsHandler = { AppResult.Success(listOf(tag("language", "language:chinese"))) },
            watchedHandler = { pageIndex ->
                AppResult.Success(
                    if (pageIndex == 0) {
                        page(
                            galleries = listOf(
                                FakeGalleryData.summary(1, "订阅"),
                                FakeGalleryData.summary(2, "订阅"),
                            ),
                            page = 0,
                            hasNext = true,
                        )
                    } else {
                        page(
                            galleries = listOf(
                                FakeGalleryData.summary(2, "订阅"),
                                FakeGalleryData.summary(3, "订阅"),
                            ),
                            page = 1,
                            hasNext = false,
                        )
                    },
                )
            },
        )
        setRoute(repo)
        waitForTag("subscriptions_card_1")

        composeRule.onNodeWithTag("subscriptions_grid")
            .performScrollToNode(hasTestTag("subscriptions_load_more"))
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("subscriptions_load_more").performClick()
        waitForTag("subscriptions_card_3")

        composeRule.onNodeWithText("订阅 03").assertExists()
        assertEquals(listOf(0, 1), repo.watchedRequests)
    }

    @Test
    fun refreshFailureWithContentShowsBannerAndKeepsCards() {
        var fail = false
        val repo = FakeSubscriptionsRepository(
            refreshTagsHandler = { AppResult.Success(listOf(tag("language", "language:chinese"))) },
            watchedHandler = { pageIndex ->
                if (fail) {
                    AppResult.Failure(AppError.Timeout)
                } else {
                    AppResult.Success(
                        page(
                            galleries = listOf(FakeGalleryData.summary(1, "订阅")),
                            page = pageIndex,
                            resultCount = "1",
                        ),
                    )
                }
            },
        )
        setRoute(repo)
        waitForTag("subscriptions_card_1")

        fail = true
        composeRule.onNodeWithTag("subscriptions_refresh").performClick()
        composeRule.waitUntil(TIMEOUT) {
            composeRule.onAllNodesWithTag("subscriptions_refresh_error").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("subscriptions_card_1").assertExists()
        composeRule.onAllNodesWithText("刷新失败：请求超时，请稍后重试。").fetchSemanticsNodes().isNotEmpty()

        fail = false
        composeRule.onNodeWithTag("subscriptions_refresh_retry").performClick()
        composeRule.waitUntil(TIMEOUT) {
            composeRule.onAllNodesWithTag("subscriptions_refresh_error").fetchSemanticsNodes().isEmpty()
        }
        composeRule.onNodeWithTag("subscriptions_card_1").assertExists()
    }

    private companion object {
        const val TIMEOUT = 5_000L
    }
}
