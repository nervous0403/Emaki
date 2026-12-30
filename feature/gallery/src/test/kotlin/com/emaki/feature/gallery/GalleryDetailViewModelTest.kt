package com.emaki.feature.gallery

import android.app.Application
import com.emaki.core.common.result.AppError
import com.emaki.core.common.result.AppResult
import com.emaki.core.testing.FakeGalleryData
import com.emaki.core.testing.FakeGalleryRepository
import com.emaki.core.testing.MainDispatcherRule
import kotlinx.coroutines.CompletableDeferred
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
class GalleryDetailViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule(dispatcher)

    @Test
    fun showsCachedDetailFirstThenRefreshesFromNetwork() = runTest(dispatcher.scheduler) {
        val cached = FakeGalleryData.detail(gid = 5, token = "tok5", title = "缓存标题")
        val fresh = FakeGalleryData.detail(gid = 5, token = "tok5", title = "最新标题", rating = 4.9, ratingCount = 200)
        val gate = CompletableDeferred<Unit>()
        val repo = FakeGalleryRepository().apply {
            onCachedDetail = { cached }
            onDetail = { _, _, _ ->
                gate.await()
                AppResult.Success(fresh)
            }
        }
        val viewModel = createDetailViewModel(galleryRepository = repo)

        viewModel.load(5, "tok5")
        advanceUntilIdle()

        val cachedState = viewModel.uiState.value
        assertEquals(5L, cachedState.gid)
        val cachedStatus = cachedState.status as GalleryDetailStatus.Content
        assertEquals("缓存标题", cachedStatus.detail.title)
        assertTrue(cachedStatus.isCached)
        assertEquals(listOf(Triple(5L, "tok5", true)), repo.detailRequests)

        gate.complete(Unit)
        advanceUntilIdle()

        val freshStatus = viewModel.uiState.value.status as GalleryDetailStatus.Content
        assertEquals("最新标题", freshStatus.detail.title)
        assertEquals(4.9, freshStatus.detail.rating!!, 0.0001)
        assertFalse(freshStatus.isCached)
        assertNull(viewModel.uiState.value.refreshError)
    }

    @Test
    fun errorWithoutCacheShowsErrorAndRetryRecovers() = runTest(dispatcher.scheduler) {
        var fail = true
        val repo = FakeGalleryRepository().apply {
            onDetail = { gid, token, _ ->
                if (fail) {
                    AppResult.Failure(AppError.Parse(pageType = "gallery", missingFields = listOf("gallery_unavailable")))
                } else {
                    AppResult.Success(FakeGalleryData.detail(gid = gid, token = token, title = "恢复后的标题"))
                }
            }
        }
        val viewModel = createDetailViewModel(galleryRepository = repo)

        viewModel.load(7, "tok7")
        advanceUntilIdle()

        val error = (viewModel.uiState.value.status as GalleryDetailStatus.Error).error
        assertTrue(error is AppError.Parse)
        assertEquals(R.string.error_title_unavailable, error.errorTitleRes())

        fail = false
        viewModel.refresh()
        advanceUntilIdle()

        val status = viewModel.uiState.value.status as GalleryDetailStatus.Content
        assertEquals("恢复后的标题", status.detail.title)
        assertFalse(viewModel.uiState.value.isRefreshing)
        assertEquals(2, repo.detailRequests.size)
    }

    @Test
    fun refreshFailureKeepsCachedContentAndRetryReplacesIt() = runTest(dispatcher.scheduler) {
        var fail = true
        val cached = FakeGalleryData.detail(gid = 8, token = "tok8", title = "缓存内容")
        val repo = FakeGalleryRepository().apply {
            onCachedDetail = { cached }
            onDetail = { _, _, _ ->
                if (fail) {
                    AppResult.Failure(AppError.Timeout)
                } else {
                    AppResult.Success(FakeGalleryData.detail(gid = 8, token = "tok8", title = "刷新内容", isFavorited = true))
                }
            }
        }
        val viewModel = createDetailViewModel(galleryRepository = repo)

        viewModel.load(8, "tok8")
        advanceUntilIdle()

        val kept = viewModel.uiState.value.status as GalleryDetailStatus.Content
        assertEquals("缓存内容", kept.detail.title)
        assertEquals(AppError.Timeout, viewModel.uiState.value.refreshError)

        fail = false
        viewModel.refresh()
        advanceUntilIdle()

        val refreshed = viewModel.uiState.value.status as GalleryDetailStatus.Content
        assertEquals("刷新内容", refreshed.detail.title)
        assertTrue(refreshed.detail.isFavorited)
        assertNull(viewModel.uiState.value.refreshError)
        assertFalse(viewModel.uiState.value.isRefreshing)
    }

    @Test
    fun sameGalleryDoesNotReloadWhileContentLoadedAndSwitchLoadsNewGallery() = runTest(dispatcher.scheduler) {
        val repo = FakeGalleryRepository().apply {
            onDetail = { gid, token, _ ->
                AppResult.Success(FakeGalleryData.detail(gid = gid, token = token, title = "画廊 $gid"))
            }
        }
        val viewModel = createDetailViewModel(galleryRepository = repo)

        viewModel.load(1, "tok1")
        advanceUntilIdle()
        viewModel.load(1, "tok1")
        advanceUntilIdle()
        assertEquals(1, repo.detailRequests.size)

        viewModel.load(2, "tok2")
        advanceUntilIdle()
        assertEquals(2, repo.detailRequests.size)
        assertEquals(2L, viewModel.uiState.value.gid)
        assertEquals("画廊 2", (viewModel.uiState.value.status as GalleryDetailStatus.Content).detail.title)
    }

    @Test
    fun updateDetailReplacesContentOnlyForCurrentGallery() = runTest(dispatcher.scheduler) {
        val repo = FakeGalleryRepository().apply {
            onDetail = { gid, token, _ ->
                AppResult.Success(FakeGalleryData.detail(gid = gid, token = token))
            }
        }
        val viewModel = createDetailViewModel(galleryRepository = repo)
        viewModel.load(3, "tok3")
        advanceUntilIdle()

        val updated = FakeGalleryData.detail(gid = 3, token = "tok3", rating = 5.0, ratingCount = 999)
        viewModel.updateDetail(updated)
        val status = viewModel.uiState.value.status as GalleryDetailStatus.Content
        assertEquals(5.0, status.detail.rating!!, 0.0001)
        assertEquals(999, status.detail.ratingCount)

        viewModel.updateDetail(FakeGalleryData.detail(gid = 99, token = "tok99"))
        assertEquals(3L, viewModel.uiState.value.gid)
        assertEquals(999, (viewModel.uiState.value.status as GalleryDetailStatus.Content).detail.ratingCount)
    }

    @Test
    fun refreshBeforeLoadIsNoOp() = runTest(dispatcher.scheduler) {
        val repo = FakeGalleryRepository()
        val viewModel = createDetailViewModel(galleryRepository = repo)

        viewModel.refresh()
        advanceUntilIdle()

        assertTrue(repo.detailRequests.isEmpty())
        assertFalse(viewModel.uiState.value.isRefreshing)
        assertTrue(viewModel.uiState.value.status is GalleryDetailStatus.Loading)
    }
}
