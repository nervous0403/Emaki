package com.emaki.feature.library

import android.app.Application
import androidx.paging.AsyncPagingDataDiffer
import androidx.paging.CombinedLoadStates
import androidx.paging.LoadState
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListUpdateCallback
import com.emaki.core.common.result.AppError
import com.emaki.core.common.result.AppResult
import com.emaki.core.testing.FakeGalleryData
import com.emaki.core.testing.FakeGalleryRepository
import com.emaki.core.testing.MainDispatcherRule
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
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [36])
class PopularViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private var latestLoadStates: CombinedLoadStates? = null

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule(dispatcher)

    @Test
    fun pagingLoadsPopularPagesUpdatesMetadataAndStopsAtLastPage() = runTest(dispatcher.scheduler) {
        val repo = FakeGalleryRepository(
            popularHandler = { page ->
                AppResult.Success(
                    if (page == 0) {
                        FakeGalleryData.page(
                            pageIndex = 0,
                            count = 25,
                            hasNext = true,
                            resultCount = "520",
                            totalPages = 21,
                            prefix = "热门",
                        )
                    } else {
                        FakeGalleryData.page(
                            pageIndex = 1,
                            count = 3,
                            hasNext = false,
                            resultCount = "520",
                            totalPages = 21,
                            prefix = "热门",
                        )
                    },
                )
            },
        )
        val viewModel = PopularViewModel(repo)
        val differ = collectPaging(viewModel)
        advanceUntilIdle()

        assertEquals(25, differ.itemCount)
        assertEquals("520", viewModel.uiState.value.headerCount)
        assertEquals(21, viewModel.uiState.value.totalPages)
        assertTrue(viewModel.uiState.value.initialLoadCompleted)
        assertFalse(viewModel.uiState.value.isRefreshing)
        assertEquals("热门 01", differ.getItem(0)!!.title)

        differ.getItem(24)
        advanceUntilIdle()

        assertEquals(28, differ.itemCount)
        assertEquals("热门 26", differ.getItem(25)!!.title)
        assertEquals(listOf(0, 1), repo.popularRequests)

        differ.getItem(27)
        advanceUntilIdle()
        assertEquals(listOf(0, 1), repo.popularRequests)
    }

    @Test
    fun initialErrorIsRetriedByRefreshAndKeepsTopPageReset() = runTest(dispatcher.scheduler) {
        var attempts = 0
        val repo = FakeGalleryRepository(
            popularHandler = {
                attempts += 1
                if (attempts == 1) {
                    AppResult.Failure(AppError.Http(500))
                } else {
                    AppResult.Success(FakeGalleryData.page(pageIndex = 0, count = 2, hasNext = false))
                }
            },
        )
        val viewModel = PopularViewModel(repo)
        val differ = collectPaging(viewModel)
        advanceUntilIdle()

        assertEquals(0, differ.itemCount)
        assertTrue(latestLoadStates!!.refresh is LoadState.Error)
        assertFalse(viewModel.uiState.value.initialLoadCompleted)

        viewModel.refresh()
        advanceUntilIdle()

        assertEquals(2, differ.itemCount)
        assertEquals(listOf(0, 0), repo.popularRequests)
        assertFalse(viewModel.uiState.value.isRefreshing)
        assertTrue(viewModel.uiState.value.initialLoadCompleted)
    }

    @Test
    fun refreshFailureKeepsLoadedItems() = runTest(dispatcher.scheduler) {
        var attempts = 0
        val repo = FakeGalleryRepository(
            popularHandler = {
                attempts += 1
                if (attempts == 1) {
                    AppResult.Success(FakeGalleryData.page(pageIndex = 0, count = 2, hasNext = false))
                } else {
                    AppResult.Failure(AppError.Timeout)
                }
            },
        )
        val viewModel = PopularViewModel(repo)
        val differ = collectPaging(viewModel)
        advanceUntilIdle()
        assertEquals(2, differ.itemCount)

        viewModel.refresh()
        advanceUntilIdle()

        assertEquals(2, differ.itemCount)
        assertEquals(listOf(0, 0), repo.popularRequests)
        assertFalse(viewModel.uiState.value.isRefreshing)
        assertTrue(latestLoadStates!!.refresh is LoadState.Error)
    }

    @Test
    fun refreshAfterAppendingReloadsFirstPage() = runTest(dispatcher.scheduler) {
        val repo = FakeGalleryRepository(
            popularHandler = { page ->
                AppResult.Success(
                    FakeGalleryData.page(
                        pageIndex = page,
                        count = 25,
                        hasNext = page == 0,
                        totalPages = 2,
                    ),
                )
            },
        )
        val viewModel = PopularViewModel(repo)
        val differ = collectPaging(viewModel)
        advanceUntilIdle()
        differ.getItem(24)
        advanceUntilIdle()
        assertEquals(listOf(0, 1), repo.popularRequests)

        viewModel.refresh()
        advanceUntilIdle()

        assertEquals(listOf(0, 1, 0), repo.popularRequests.take(3))
        assertEquals("画廊 01", differ.getItem(0)!!.title)
        assertTrue(differ.itemCount >= 25)
        assertFalse(viewModel.uiState.value.isRefreshing)
        assertEquals(2, viewModel.uiState.value.totalPages)
    }

    private fun TestScope.collectPaging(viewModel: PopularViewModel): AsyncPagingDataDiffer<GallerySummary> {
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
