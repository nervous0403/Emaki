package com.emaki.feature.gallery

import android.app.Application
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import com.emaki.core.common.result.AppError
import com.emaki.core.common.result.AppResult
import com.emaki.core.designsystem.theme.EmakiTheme
import com.emaki.core.designsystem.theme.FolioThemeMode
import com.emaki.core.testing.FakeGalleryRepository
import com.emaki.domain.gallery.GalleryPreview
import com.emaki.domain.gallery.GalleryPreviewItem
import com.emaki.domain.gallery.PageInfo
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [36], qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
class GalleryPreviewRouteTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun loadsFirstPageAndLoadMoreAppendsUntilEnd() {
        val repo = pageRepository()
        setRoute(repo)

        waitForText("第 1 页")
        composeRule.onNodeWithTag("preview_subtitle").assertTextContains("画廊 01 · 第 1 / 8 页")
        composeRule.onNodeWithTag("preview_tile_4").assertExists()
        composeRule.onNodeWithTag("preview_tile_5").assertDoesNotExist()

        composeRule.onNodeWithTag("preview_grid").performScrollToNode(hasTestTag("preview_load_more"))
        composeRule.onNodeWithTag("preview_load_more").performClick()
        composeRule.waitUntil(TIMEOUT) { repo.previewRequests.size == 2 }

        composeRule.waitForIdle()
        assertEquals(Triple(1L, "tok1", 1), repo.previewRequests.last())
        composeRule.onNodeWithTag("preview_grid").performScrollToNode(hasTestTag("preview_tile_8"))
        composeRule.onNodeWithTag("preview_tile_8").assertExists()
        composeRule.onNodeWithTag("preview_grid").performScrollToNode(hasTestTag("preview_no_more"))
        composeRule.onNodeWithTag("preview_no_more").assertExists()
        composeRule.onNodeWithTag("preview_original_hint").assertExists()
    }

    @Test
    fun tileClickOpensReaderAtThatPage() {
        val openedPages = mutableListOf<Int>()
        setRoute(pageRepository(), onOpenReader = { openedPages += it })
        waitForText("第 1 页")

        composeRule.onNodeWithTag("preview_tile_2").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("preview_tile_4").performClick()
        composeRule.waitForIdle()
        assertEquals(listOf(2, 4), openedPages)
    }

    @Test
    fun jumpPageLoadsTargetAndFailureBannerRetries() {
        var failJump = true
        val base = pageRepository()
        val repo = FakeGalleryRepository().apply {
            onPreview = { gid, token, page ->
                if (page == 4 && failJump) {
                    AppResult.Failure(AppError.Network())
                } else {
                    base.onPreview(gid, token, page)
                }
            }
        }
        setRoute(repo)
        waitForText("第 1 页")

        composeRule.onNodeWithTag("preview_jump").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("jump_page_input").performTextInput("5")
        composeRule.onNodeWithTag("jump_page_confirm").performClick()
        composeRule.waitForIdle()

        waitForTag("preview_page_error")
        composeRule.onNodeWithText("跳转到第 5 页失败").assertExists()
        composeRule.onNodeWithTag("preview_tile_1").assertExists()

        failJump = false
        composeRule.onNodeWithTag("preview_page_retry").performClick()
        composeRule.waitUntil(TIMEOUT) { repo.previewRequests.size == 3 }
        waitForText("第 17 页")
        composeRule.onNodeWithTag("preview_page_error").assertDoesNotExist()
        composeRule.onNodeWithTag("preview_subtitle").assertTextContains("画廊 01 · 第 5 / 8 页")
        assertEquals(Triple(1L, "tok1", 4), repo.previewRequests.last())
    }

    @Test
    fun loadMoreFailureShowsRetryAndRecovers() {
        var failAppend = true
        val repo = FakeGalleryRepository().apply {
            onPreview = { _, _, page ->
                when {
                    page == 0 -> AppResult.Success(pagePreview(0, 1, 4, 8, hasNext = true))
                    failAppend -> AppResult.Failure(AppError.Timeout)
                    else -> AppResult.Success(pagePreview(1, 5, 4, 8, hasNext = false))
                }
            }
        }
        setRoute(repo)
        waitForText("第 1 页")

        composeRule.onNodeWithTag("preview_grid").performScrollToNode(hasTestTag("preview_load_more"))
        composeRule.onNodeWithTag("preview_load_more").performClick()
        composeRule.waitUntil(TIMEOUT) {
            composeRule.onAllNodesWithTag("preview_load_more_error").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("加载更多预览失败").assertExists()

        failAppend = false
        composeRule.onNodeWithTag("preview_grid").performScrollToNode(hasTestTag("preview_load_more_retry"))
        composeRule.onNodeWithTag("preview_load_more_retry").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("preview_grid").performScrollToNode(hasTestTag("preview_tile_8"))
        composeRule.onNodeWithTag("preview_tile_8").assertExists()
    }

    @Test
    fun initialErrorRetriesAndEmptyShowsState() {
        var fail = true
        val repo = FakeGalleryRepository().apply {
            onPreview = { _, _, _ ->
                if (fail) {
                    AppResult.Failure(AppError.Network())
                } else {
                    AppResult.Success(GalleryPreview(items = emptyList(), pagination = PageInfo(totalPages = 0)))
                }
            }
        }
        setRoute(repo)

        waitForTag("preview_error")
        fail = false
        composeRule.onNodeWithText("重试").performClick()
        waitForTag("preview_empty")
        composeRule.onNodeWithText("暂无预览").assertExists()
        composeRule.onNodeWithTag("preview_jump").assertDoesNotExist()
        assertEquals(2, repo.previewRequests.size)
    }

    private fun pageRepository(): FakeGalleryRepository = FakeGalleryRepository().apply {
        onPreview = { _, _, page ->
            AppResult.Success(
                pagePreview(
                    page = page,
                    start = page * 4 + 1,
                    count = 4,
                    totalPages = 8,
                    hasNext = page < 1,
                ),
            )
        }
    }

    private fun pagePreview(
        page: Int,
        start: Int,
        count: Int,
        totalPages: Int,
        hasNext: Boolean,
    ) = GalleryPreview(
        items = (start until start + count).map { number ->
            GalleryPreviewItem(
                pageNumber = number,
                pageUrl = "https://example.invalid/g/$number",
                imageUrl = "https://example.invalid/img/$number.jpg",
            )
        },
        pagination = PageInfo(
            currentPage = page + 1,
            totalPages = totalPages,
            nextUrl = if (hasNext) "https://example.invalid/next/${page + 2}" else null,
        ),
    )

    private fun setRoute(
        repo: FakeGalleryRepository,
        onOpenReader: (Int) -> Unit = {},
    ) {
        val viewModel = GalleryPreviewViewModel(repo)
        composeRule.setContent {
            EmakiTheme(themeMode = FolioThemeMode.Paper) {
                GalleryPreviewRoute(
                    viewModel = viewModel,
                    gid = 1L,
                    token = "tok1",
                    title = "画廊 01",
                    onBack = {},
                    onOpenReader = onOpenReader,
                )
            }
        }
    }

    private fun waitForText(text: String) {
        composeRule.waitUntil(TIMEOUT) {
            composeRule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun waitForTag(tag: String) {
        composeRule.waitUntil(TIMEOUT) {
            composeRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
        }
    }

    companion object {
        private const val TIMEOUT = 5_000L
    }

    @Test
    fun previewGridUsesFiveColumnsOnAllWidths() {
        assertEquals(GridCells.Fixed(5), previewGridColumns(compact = true))
        assertEquals(GridCells.Fixed(5), previewGridColumns(compact = false))
    }
}
