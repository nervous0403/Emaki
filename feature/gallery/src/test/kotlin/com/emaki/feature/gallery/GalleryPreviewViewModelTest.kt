package com.emaki.feature.gallery

import android.app.Application
import com.emaki.core.common.result.AppError
import com.emaki.core.common.result.AppResult
import com.emaki.core.testing.FakeGalleryRepository
import com.emaki.core.testing.MainDispatcherRule
import com.emaki.domain.gallery.GalleryPreview
import com.emaki.domain.gallery.GalleryPreviewItem
import com.emaki.domain.gallery.PageInfo
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [36])
class GalleryPreviewViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule(dispatcher)

    @Test
    fun loadAndLoadMoreAppendsPagesUntilEnd() = runTest(dispatcher.scheduler) {
        val repo = FakeGalleryRepository().apply {
            onPreview = { _, _, page ->
                AppResult.Success(
                    when (page) {
                        0 -> previewPage(0, start = 1, count = 4, totalPages = 8, hasNext = true)
                        1 -> previewPage(1, start = 5, count = 4, totalPages = 8, hasNext = false)
                        else -> error("unexpected page $page")
                    },
                )
            }
        }
        val viewModel = GalleryPreviewViewModel(repo)

        viewModel.load(9L, "tok9", "标题")
        advanceUntilIdle()

        val loaded = viewModel.uiState.value
        assertEquals(9L, loaded.gid)
        assertEquals("标题", loaded.title)
        val first = loaded.status as PreviewStatus.Content
        assertEquals(listOf(1, 2, 3, 4), first.items.map { it.pageNumber })
        assertEquals(0, loaded.currentPage)
        assertEquals(8, loaded.totalPages)
        assertTrue(loaded.hasNext)

        viewModel.loadMore()
        advanceUntilIdle()

        val afterAppend = viewModel.uiState.value
        val merged = (afterAppend.status as PreviewStatus.Content).items
        assertEquals((1..8).toList(), merged.map { it.pageNumber })
        assertEquals(1, afterAppend.currentPage)
        assertFalse(afterAppend.hasNext)
        assertEquals(2, repo.previewRequests.size)
        assertEquals(Triple(9L, "tok9", 1), repo.previewRequests.last())

        viewModel.loadMore()
        advanceUntilIdle()
        assertEquals(2, repo.previewRequests.size)

        viewModel.load(9L, "tok9", "标题")
        advanceUntilIdle()
        assertEquals(2, repo.previewRequests.size)
    }

    @Test
    fun initialFailureShowsErrorAndRetryReloadsFirstPage() = runTest(dispatcher.scheduler) {
        var attempts = 0
        val repo = FakeGalleryRepository().apply {
            onPreview = { _, _, _ ->
                attempts += 1
                if (attempts == 1) {
                    AppResult.Failure(AppError.Network())
                } else {
                    AppResult.Success(previewPage(0, start = 1, count = 2, totalPages = 2, hasNext = false))
                }
            }
        }
        val viewModel = GalleryPreviewViewModel(repo)

        viewModel.load(2L, "tok2", "标题")
        advanceUntilIdle()
        assertTrue((viewModel.uiState.value.status as PreviewStatus.Error).error is AppError.Network)

        viewModel.retry()
        advanceUntilIdle()
        val state = viewModel.uiState.value
        assertEquals(2, (state.status as PreviewStatus.Content).items.size)
        assertEquals(2, state.totalPages)
        assertFalse(state.hasNext)
    }

    @Test
    fun emptyPreviewShowsEmptyStateWithoutLoadMore() = runTest(dispatcher.scheduler) {
        val repo = FakeGalleryRepository().apply {
            onPreview = { _, _, _ ->
                AppResult.Success(GalleryPreview(items = emptyList(), pagination = PageInfo(totalPages = 0)))
            }
        }
        val viewModel = GalleryPreviewViewModel(repo)

        viewModel.load(4L, "tok4", "标题")
        advanceUntilIdle()

        assertEquals(PreviewStatus.Empty, viewModel.uiState.value.status)
        assertFalse(viewModel.uiState.value.hasNext)
        viewModel.loadMore()
        advanceUntilIdle()
        assertEquals(1, repo.previewRequests.size)
    }

    @Test
    fun loadMoreFailureShowsAppendErrorAndRetrySucceeds() = runTest(dispatcher.scheduler) {
        var secondAttempts = 0
        val repo = FakeGalleryRepository().apply {
            onPreview = { _, _, page ->
                if (page == 0) {
                    AppResult.Success(previewPage(0, start = 1, count = 3, totalPages = 6, hasNext = true))
                } else {
                    secondAttempts += 1
                    if (secondAttempts == 1) {
                        AppResult.Failure(AppError.Timeout)
                    } else {
                        AppResult.Success(previewPage(1, start = 4, count = 3, totalPages = 6, hasNext = false))
                    }
                }
            }
        }
        val viewModel = GalleryPreviewViewModel(repo)
        viewModel.load(1L, "tok1", "标题")
        advanceUntilIdle()

        viewModel.loadMore()
        advanceUntilIdle()
        val failed = viewModel.uiState.value
        assertTrue(failed.appendError is AppError.Timeout)
        assertEquals(3, (failed.status as PreviewStatus.Content).items.size)
        assertTrue(failed.hasNext)
        assertFalse(failed.isLoadingMore)

        viewModel.retryAppend()
        advanceUntilIdle()
        val recovered = viewModel.uiState.value
        assertNull(recovered.appendError)
        assertEquals((1..6).toList(), (recovered.status as PreviewStatus.Content).items.map { it.pageNumber })
        assertFalse(recovered.hasNext)
    }

    @Test
    fun jumpToPageValidatesRangeAndReplacesContent() = runTest(dispatcher.scheduler) {
        val repo = FakeGalleryRepository().apply {
            onPreview = { _, _, page ->
                AppResult.Success(
                    previewPage(
                        page = page,
                        start = page * 4 + 1,
                        count = 4,
                        totalPages = 8,
                        hasNext = page < 7,
                    ),
                )
            }
        }
        val viewModel = GalleryPreviewViewModel(repo)
        viewModel.load(1L, "tok1", "标题")
        advanceUntilIdle()

        viewModel.jumpToPage(0)
        viewModel.jumpToPage(9)
        advanceUntilIdle()
        assertEquals(1, repo.previewRequests.size)

        viewModel.jumpToPage(5)
        advanceUntilIdle()
        val state = viewModel.uiState.value
        assertEquals(4, state.currentPage)
        assertEquals(listOf(17, 18, 19, 20), (state.status as PreviewStatus.Content).items.map { it.pageNumber })
        assertTrue(state.hasNext)
        assertEquals(8, state.totalPages)
        assertEquals(Triple(1L, "tok1", 4), repo.previewRequests.last())
    }

    @Test
    fun jumpFailureKeepsContentAndAllowsRetry() = runTest(dispatcher.scheduler) {
        var jumpAttempts = 0
        val repo = FakeGalleryRepository().apply {
            onPreview = { _, _, page ->
                if (page == 0) {
                    AppResult.Success(previewPage(0, start = 1, count = 2, totalPages = 6, hasNext = true))
                } else {
                    jumpAttempts += 1
                    if (jumpAttempts == 1) {
                        AppResult.Failure(AppError.Parse(detail = "jump"))
                    } else {
                        AppResult.Success(previewPage(page, start = page * 2 + 1, count = 2, totalPages = 6, hasNext = true))
                    }
                }
            }
        }
        val viewModel = GalleryPreviewViewModel(repo)
        viewModel.load(1L, "tok1", "标题")
        advanceUntilIdle()

        viewModel.jumpToPage(3)
        advanceUntilIdle()
        val failed = viewModel.uiState.value
        assertTrue(failed.pageError is AppError.Parse)
        assertEquals(3, failed.failedJumpPage)
        assertFalse(failed.isJumping)
        assertEquals(listOf(1, 2), (failed.status as PreviewStatus.Content).items.map { it.pageNumber })
        assertEquals(0, failed.currentPage)

        viewModel.retryJump()
        advanceUntilIdle()
        val recovered = viewModel.uiState.value
        assertNull(recovered.pageError)
        assertNull(recovered.failedJumpPage)
        assertEquals(2, recovered.currentPage)
        assertEquals(listOf(5, 6), (recovered.status as PreviewStatus.Content).items.map { it.pageNumber })
    }

    @Test
    fun dismissPageErrorClearsBanner() = runTest(dispatcher.scheduler) {
        val repo = FakeGalleryRepository().apply {
            onPreview = { _, _, page ->
                if (page == 0) {
                    AppResult.Success(previewPage(0, start = 1, count = 2, totalPages = 4, hasNext = true))
                } else {
                    AppResult.Failure(AppError.Network())
                }
            }
        }
        val viewModel = GalleryPreviewViewModel(repo)
        viewModel.load(1L, "tok1", "标题")
        advanceUntilIdle()

        viewModel.jumpToPage(2)
        advanceUntilIdle()
        assertEquals(2, viewModel.uiState.value.failedJumpPage)

        viewModel.dismissPageError()
        assertNull(viewModel.uiState.value.pageError)
        assertNull(viewModel.uiState.value.failedJumpPage)
    }

    private fun previewPage(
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
}
