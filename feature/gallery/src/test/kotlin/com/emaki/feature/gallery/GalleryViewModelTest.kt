package com.emaki.feature.gallery

import android.app.Application
import androidx.paging.AsyncPagingDataDiffer
import androidx.paging.CombinedLoadStates
import androidx.paging.LoadState
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListUpdateCallback
import com.emaki.core.common.result.AppError
import com.emaki.core.common.result.AppResult
import com.emaki.core.testing.FakeGalleryData
import com.emaki.core.testing.FakeGalleryMarkerRepository
import com.emaki.core.testing.FakeGalleryRepository
import com.emaki.core.testing.MainDispatcherRule
import com.emaki.domain.gallery.GalleryMarkers
import com.emaki.domain.gallery.GallerySummary
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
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
class GalleryViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private var latestLoadStates: CombinedLoadStates? = null

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule(dispatcher)

    @Test
    fun initialStateDefaultsToHomeWithoutMetadata() {
        val viewModel = GalleryViewModel(FakeGalleryRepository())

        val state = viewModel.uiState.value

        assertEquals(GalleryChannel.HOME, state.channel)
        assertFalse(state.isRefreshing)
        assertNull(state.headerCount)
        assertNull(state.totalPages)
        assertFalse(state.initialLoadCompleted)
    }

    @Test
    fun selectChannelResetsMetadataAndIgnoreSameChannel() {
        val viewModel = GalleryViewModel(FakeGalleryRepository())

        viewModel.selectChannel(GalleryChannel.POPULAR)
        assertEquals(GalleryChannel.POPULAR, viewModel.uiState.value.channel)
        assertNull(viewModel.uiState.value.headerCount)

        viewModel.selectChannel(GalleryChannel.POPULAR)
        assertEquals(GalleryChannel.POPULAR, viewModel.uiState.value.channel)

        viewModel.selectChannel(GalleryChannel.SUBSCRIPTIONS)
        assertEquals(GalleryChannel.SUBSCRIPTIONS, viewModel.uiState.value.channel)
        assertFalse(GalleryChannel.SUBSCRIPTIONS.supportsPaging)
        assertTrue(GalleryChannel.HOME.supportsPaging)
        assertTrue(GalleryChannel.POPULAR.supportsPaging)
        assertFalse(GalleryChannel.TOP_LIST.supportsPaging)
    }

    @Test
    fun jumpToPageValidatesBoundsAndRequestsTargetZeroBasedPage() = runTest(dispatcher.scheduler) {
        val repo = FakeGalleryRepository(
            homeHandler = { page ->
                AppResult.Success(
                    FakeGalleryData.page(
                        pageIndex = page,
                        count = 2,
                        hasNext = page < 4,
                        totalPages = 5,
                    ),
                )
            },
        )
        val viewModel = GalleryViewModel(repo)
        val differ = collectPaging(viewModel)
        advanceUntilIdle()
        assertEquals(5, viewModel.uiState.value.totalPages)

        assertFalse(viewModel.jumpToPage(0))
        assertFalse(viewModel.jumpToPage(-1))
        assertFalse(viewModel.jumpToPage(6))
        assertTrue(viewModel.jumpToPage(3))
        advanceUntilIdle()

        assertEquals(listOf(0, 2), repo.homeRequests.take(2))
        assertTrue(viewModel.uiState.value.initialLoadCompleted)
    }

    @Test
    fun refreshSetsRefreshingOnDataChannelAndIsNoOpOnPlaceholderChannel() {
        val viewModel = GalleryViewModel(FakeGalleryRepository())

        viewModel.refresh()
        assertTrue(viewModel.uiState.value.isRefreshing)

        viewModel.selectChannel(GalleryChannel.TOP_LIST)
        viewModel.refresh()
        assertFalse(viewModel.uiState.value.isRefreshing)
    }

    @Test
    fun homePagingLoadsPagesUpdatesMetadataAndStopsAtLastPage() = runTest(dispatcher.scheduler) {
        val repo = FakeGalleryRepository(
            homeHandler = { page ->
                AppResult.Success(
                    if (page == 0) {
                        FakeGalleryData.page(
                            pageIndex = 0,
                            count = 25,
                            hasNext = true,
                            resultCount = "1,284",
                            totalPages = 52,
                        )
                    } else {
                        FakeGalleryData.page(
                            pageIndex = 1,
                            count = 3,
                            hasNext = false,
                            resultCount = "1,284",
                            totalPages = 52,
                        )
                    },
                )
            },
        )
        val viewModel = GalleryViewModel(repo)
        val differ = collectPaging(viewModel)
        advanceUntilIdle()

        assertEquals(25, differ.itemCount)
        assertEquals("1,284", viewModel.uiState.value.headerCount)
        assertEquals(52, viewModel.uiState.value.totalPages)
        assertTrue(viewModel.uiState.value.initialLoadCompleted)
        assertFalse(viewModel.uiState.value.isRefreshing)

        differ.getItem(24)
        advanceUntilIdle()

        assertEquals(28, differ.itemCount)
        assertEquals("画廊 26", differ.getItem(25)!!.title)
        assertEquals(listOf(0, 1), repo.homeRequests)

        differ.getItem(27)
        advanceUntilIdle()
        assertEquals(listOf(0, 1), repo.homeRequests)
    }

    @Test
    fun initialLoadErrorIsRetriedAfterInvalidation() = runTest(dispatcher.scheduler) {
        var attempts = 0
        val repo = FakeGalleryRepository(
            homeHandler = {
                attempts += 1
                if (attempts == 1) {
                    AppResult.Failure(AppError.Http(500))
                } else {
                    AppResult.Success(FakeGalleryData.page(pageIndex = 0, count = 2, hasNext = false))
                }
            },
        )
        val viewModel = GalleryViewModel(repo)
        val differ = collectPaging(viewModel)
        advanceUntilIdle()

        assertEquals(0, differ.itemCount)
        assertTrue(latestLoadStates!!.refresh is LoadState.Error)
        assertFalse(viewModel.uiState.value.initialLoadCompleted)

        viewModel.refresh()
        advanceUntilIdle()

        assertEquals(2, differ.itemCount)
        assertEquals(listOf(0, 0), repo.homeRequests)
        assertFalse(viewModel.uiState.value.isRefreshing)
        assertTrue(viewModel.uiState.value.initialLoadCompleted)
    }

    @Test
    fun refreshFailureKeepsLoadedItems() = runTest(dispatcher.scheduler) {
        var attempts = 0
        val repo = FakeGalleryRepository(
            homeHandler = {
                attempts += 1
                if (attempts == 1) {
                    AppResult.Success(FakeGalleryData.page(pageIndex = 0, count = 2, hasNext = false))
                } else {
                    AppResult.Failure(AppError.Timeout)
                }
            },
        )
        val viewModel = GalleryViewModel(repo)
        val differ = collectPaging(viewModel)
        advanceUntilIdle()
        assertEquals(2, differ.itemCount)

        viewModel.refresh()
        advanceUntilIdle()

        assertEquals(2, differ.itemCount)
        assertEquals(listOf(0, 0), repo.homeRequests)
        assertFalse(viewModel.uiState.value.isRefreshing)
        assertTrue(latestLoadStates!!.refresh is LoadState.Error)
    }

    @Test
    fun placeholderChannelEmitsEmptyPagingWithoutRepositoryCalls() = runTest(dispatcher.scheduler) {
        val repo = FakeGalleryRepository()
        val viewModel = GalleryViewModel(repo)
        val differ = collectPaging(viewModel)
        advanceUntilIdle()

        viewModel.selectChannel(GalleryChannel.SUBSCRIPTIONS)
        advanceUntilIdle()

        assertEquals(0, differ.itemCount)
        assertTrue(repo.popularRequests.isEmpty())
        assertEquals(listOf(0), repo.homeRequests)
    }

    @Test
    fun cardMarkersFollowFavoriteAndDownloadStatus() = runTest(dispatcher.scheduler) {
        val markers = FakeGalleryMarkerRepository()
        val viewModel = GalleryViewModel(
            galleryRepository = FakeGalleryRepository(),
            markerRepository = markers,
        )
        advanceUntilIdle()
        assertTrue(viewModel.cardMarkers.value.favoritedGids.isEmpty())
        assertTrue(viewModel.cardMarkers.value.downloadedGids.isEmpty())

        markers.markers.value = GalleryMarkers(
            favoritedGids = setOf(3L, 4L),
            downloadedGids = setOf(4L),
        )
        advanceUntilIdle()
        assertEquals(setOf(3L, 4L), viewModel.cardMarkers.value.favoritedGids)
        assertEquals(setOf(4L), viewModel.cardMarkers.value.downloadedGids)
    }

    private fun TestScope.collectPaging(viewModel: GalleryViewModel): AsyncPagingDataDiffer<GallerySummary> {
        val differ = AsyncPagingDataDiffer(
            object : DiffUtil.ItemCallback<GallerySummary>() {
                override fun areItemsTheSame(oldItem: GallerySummary, newItem: GallerySummary): Boolean =
                    oldItem.gid == newItem.gid

                override fun areContentsTheSame(oldItem: GallerySummary, newItem: GallerySummary): Boolean =
                    oldItem == newItem
            },
            object : ListUpdateCallback {
                override fun onInserted(position: Int, count: Int) = Unit

                override fun onRemoved(position: Int, count: Int) = Unit

                override fun onMoved(fromPosition: Int, toPosition: Int) = Unit

                override fun onChanged(position: Int, count: Int, payload: Any?) = Unit
            },
            dispatcher,
            dispatcher,
        )
        backgroundScope.launch(dispatcher) {
            differ.loadStateFlow.collect { latestLoadStates = it }
        }
        backgroundScope.launch(dispatcher) {
            viewModel.pagingData.collectLatest { differ.submitData(it) }
        }
        return differ
    }
}
