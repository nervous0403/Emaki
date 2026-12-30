package com.emaki.feature.gallery

import android.app.Application
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import com.emaki.core.common.result.AppError
import com.emaki.core.common.result.AppResult
import com.emaki.core.designsystem.theme.EmakiTheme
import com.emaki.core.designsystem.theme.FolioThemeMode
import com.emaki.core.testing.FakeGalleryData
import com.emaki.core.testing.FakeSearchRepository
import com.emaki.domain.gallery.GalleryCategory
import com.emaki.domain.gallery.GallerySummary
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [36], qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
class SearchRouteTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun submittingShowsResultsOpensGalleryAndBackReturnsToInput() {
        val repo = FakeSearchRepository()
        var opened: GallerySummary? = null
        var exits = 0
        setRoute(repo, onOpenGallery = { opened = it }, onExit = { exits += 1 })

        composeRule.onNode(hasSetTextAction()).performTextInput("artist:foo")
        composeRule.onNodeWithTag("search_submit").performClick()
        waitForText("搜索结果 01")

        assertEquals(listOf("artist:foo"), repo.searchRequests.map { it.keyword })
        composeRule.onNodeWithText("搜索结果 01").performClick()
        assertEquals(1L, opened?.gid)

        composeRule.onNodeWithTag("search_back").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("search_submit").assertExists()
        assertEquals(0, exits)

        composeRule.onNodeWithTag("search_back").performClick()
        composeRule.waitForIdle()
        assertEquals(1, exits)
    }

    @Test
    fun filterApplyAndResetReloadWithExpectedQuery() {
        val repo = FakeSearchRepository()
        setRoute(repo)

        composeRule.onNode(hasSetTextAction()).performTextInput("keyword")
        composeRule.onNodeWithTag("search_submit").performClick()
        waitForText("搜索结果 01")

        composeRule.onNodeWithTag("search_filter_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("search_category_MISC").performScrollTo().performClick()
        composeRule.mainClock.advanceTimeBy(400)
        composeRule.onNodeWithTag("search_panel_apply").performClick()
        composeRule.waitUntil(TIMEOUT) { repo.searchRequests.size == 2 }

        val filtered = repo.searchRequests[1]
        assertEquals("keyword", filtered.keyword)
        assertEquals(setOf(GalleryCategory.MISC), filtered.hiddenCategories)
        composeRule.waitUntil(TIMEOUT) {
            composeRule.onAllNodesWithText("隐藏 1 类").fetchSemanticsNodes().isNotEmpty()
        }

        composeRule.onNodeWithTag("search_reset_filters").performClick()
        composeRule.waitUntil(TIMEOUT) { repo.searchRequests.size == 3 }
        assertEquals("keyword", repo.searchRequests[2].keyword)
        assertEquals(emptySet<GalleryCategory>(), repo.searchRequests[2].hiddenCategories)
        composeRule.waitUntil(TIMEOUT) {
            composeRule.onAllNodesWithTag("search_reset_filters").fetchSemanticsNodes().isEmpty()
        }
    }

    @Test
    fun restrictedResultShowsChallengeAndRetryRecovers() {
        var fail = true
        val repo = FakeSearchRepository(
            onSearch = {
                if (fail) {
                    AppResult.Failure(AppError.SiteChallenge(reason = "CAPTCHA"))
                } else {
                    AppResult.Success(
                        FakeGalleryData.page(pageIndex = 0, count = 2, hasNext = false, prefix = "搜索结果"),
                    )
                }
            },
        )
        setRoute(repo)

        composeRule.onNode(hasSetTextAction()).performTextInput("keyword")
        composeRule.onNodeWithTag("search_submit").performClick()
        composeRule.waitUntil(TIMEOUT) {
            composeRule.onAllNodesWithText("站点验证").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("站点要求验证，请稍后重试或切换网络。").assertExists()

        fail = false
        composeRule.onNodeWithText("重试").performClick()
        waitForText("搜索结果 01")
        assertEquals(listOf("keyword", "keyword"), repo.searchRequests.map { it.keyword })
    }

    @Test
    fun emptyResultOffersEditQueryBackToInput() {
        val repo = FakeSearchRepository(
            onSearch = { AppResult.Success(FakeGalleryData.page(pageIndex = 0, count = 0, hasNext = false)) },
        )
        setRoute(repo)

        composeRule.onNode(hasSetTextAction()).performTextInput("nothing")
        composeRule.onNodeWithTag("search_submit").performClick()
        composeRule.waitUntil(TIMEOUT) {
            composeRule.onAllNodesWithText("没有找到匹配的画廊").fetchSemanticsNodes().isNotEmpty()
        }

        composeRule.onNodeWithText("修改关键词").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("search_submit").assertExists()
        assertEquals(0, repo.searchRequests.last().page)
    }

    @Test
    fun jumpDateFromResultsReloadsWithJumpParameterAndShowsSummary() {
        val repo = FakeSearchRepository(
            onSearch = { query ->
                AppResult.Success(
                    FakeGalleryData.page(
                        pageIndex = query.page,
                        count = 2,
                        hasNext = false,
                        prefix = "搜索结果",
                        totalPages = 5,
                    ),
                )
            },
        )
        setRoute(repo)

        composeRule.onNode(hasSetTextAction()).performTextInput("keyword")
        composeRule.onNodeWithTag("search_submit").performClick()
        waitForText("搜索结果 01")

        composeRule.onNodeWithTag("search_jump").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("日期跳转").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("date_jump_confirm").performClick()
        composeRule.waitUntil(TIMEOUT) { repo.searchRequests.size == 2 }

        assertEquals("jump=1d", repo.searchRequests[1].dateJump)
        composeRule.waitUntil(TIMEOUT) {
            composeRule.onAllNodesWithText("日期：昨天").fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun setRoute(
        repo: FakeSearchRepository,
        onOpenGallery: (GallerySummary) -> Unit = {},
        onExit: () -> Unit = {},
    ) {
        val viewModel = SearchViewModel(repo)
        composeRule.setContent {
            EmakiTheme(themeMode = FolioThemeMode.Paper) {
                SearchRoute(
                    viewModel = viewModel,
                    compact = true,
                    expanded = false,
                    onOpenGallery = onOpenGallery,
                    onExit = onExit,
                )
            }
        }
    }

    private fun waitForText(text: String) {
        composeRule.waitUntil(TIMEOUT) {
            composeRule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private companion object {
        const val TIMEOUT = 5_000L
    }
}
