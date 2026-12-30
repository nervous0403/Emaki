package com.emaki.feature.library

import android.app.Application
import com.emaki.core.common.result.AppError
import com.emaki.core.common.result.AppResult
import com.emaki.core.testing.FakeGalleryData
import com.emaki.core.testing.FakeTopListData
import com.emaki.core.testing.FakeTopListRepository
import com.emaki.core.testing.MainDispatcherRule
import com.emaki.domain.gallery.PageInfo
import com.emaki.domain.toplist.TopListCategory
import com.emaki.domain.toplist.TopListGalleryPage
import com.emaki.domain.toplist.TopListOverview
import com.emaki.domain.toplist.TopListPeriod
import com.emaki.domain.toplist.TopListRankedGallery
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
class TopListViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule(dispatcher)

    @Test
    fun startLoadsOverviewAndDefaultsToGalleryYesterdayBoard() = runTest(dispatcher.scheduler) {
        val repo = FakeTopListRepository(
            onRanked = { topListId, page ->
                AppResult.Success(FakeTopListData.ranked(topListId, page, count = 4, hasMore = true, totalPages = 200))
            },
        )
        val vm = TopListViewModel(repo)
        vm.start()
        advanceUntilIdle()

        val state = vm.uiState.value
        assertFalse(state.overviewLoading)
        assertNull(state.overviewError)
        assertEquals(TopListCategory.GALLERIES, state.selectedCategory)
        assertEquals(TopListPeriod.YESTERDAY, state.selectedPeriod)
        assertEquals(listOf(1, 2, 3, 5), state.availablePeriods.map { it.suffix })
        assertEquals(listOf(15 to 0), repo.rankedRequests)
        assertFalse(state.loading)
        assertEquals(4, state.rankings.size)
        assertEquals(1, state.rankings.first().rank)
        assertEquals(1_999_999L, state.rankings.first().score)
        assertEquals(200, state.totalPages)
        assertTrue(state.hasMore)
        assertEquals(1, repo.overviewCalls)
    }

    @Test
    fun selectingPeriodAndCategoryResetsPaginationAndQueriesCorrectBoard() = runTest(dispatcher.scheduler) {
        val repo = FakeTopListRepository(
            onRanked = { topListId, page ->
                AppResult.Success(
                    FakeTopListData.ranked(
                        topListId,
                        page,
                        count = 2,
                        hasMore = true,
                        totalPages = 200,
                        prefix = "tl$topListId",
                    ),
                )
            },
        )
        val vm = TopListViewModel(repo)
        vm.start()
        advanceUntilIdle()
        assertEquals(listOf(15 to 0), repo.rankedRequests)

        vm.loadMore()
        advanceUntilIdle()
        assertEquals(listOf(15 to 0, 15 to 1), repo.rankedRequests)
        assertEquals(1, vm.uiState.value.currentPage)
        assertEquals(4, vm.uiState.value.rankings.size)

        vm.selectPeriod(TopListPeriod.PAST_MONTH)
        advanceUntilIdle()
        val afterPeriod = vm.uiState.value
        assertEquals(TopListPeriod.PAST_MONTH, afterPeriod.selectedPeriod)
        assertEquals(0, afterPeriod.currentPage)
        assertEquals(2, afterPeriod.rankings.size)
        assertEquals("tl13 01", afterPeriod.rankings.first().gallery.title)
        assertEquals(listOf(15 to 0, 15 to 1, 13 to 0), repo.rankedRequests)

        vm.selectCategory(TopListCategory.UPLOADERS)
        advanceUntilIdle()
        val nonGallery = vm.uiState.value
        assertEquals(TopListCategory.UPLOADERS, nonGallery.selectedCategory)
        assertEquals(TopListPeriod.PAST_MONTH, nonGallery.selectedPeriod)
        assertFalse(nonGallery.isGalleryBoard)
        assertTrue(nonGallery.rankings.isEmpty())
        assertEquals(3, nonGallery.overviewEntries.size)
        assertEquals(3, repo.rankedRequests.size)

        vm.selectCategory(TopListCategory.GALLERIES)
        advanceUntilIdle()
        assertEquals(TopListCategory.GALLERIES, vm.uiState.value.selectedCategory)
        assertEquals(TopListPeriod.PAST_MONTH, vm.uiState.value.selectedPeriod)
        assertEquals(13, repo.rankedRequests.last().first)
        assertEquals(0, repo.rankedRequests.last().second)
        assertEquals(listOf(15 to 0, 15 to 1, 13 to 0, 13 to 0), repo.rankedRequests)
    }

    @Test
    fun loadMoreAppendsDedupedItemsAndMapsFailure() = runTest(dispatcher.scheduler) {
        val pageZero = TopListGalleryPage(
            title = "Galleries Yesterday",
            rankings = listOf(
                TopListRankedGallery(rank = 1, score = 100L, gallery = FakeGalleryData.summary(1, "榜单")),
                TopListRankedGallery(rank = 2, score = 90L, gallery = FakeGalleryData.summary(2, "榜单")),
            ),
            pagination = PageInfo(currentPage = 1, totalPages = 2, nextUrl = "https://example.invalid/p=1"),
        )
        val pageOne = TopListGalleryPage(
            title = "Galleries Yesterday",
            rankings = listOf(
                TopListRankedGallery(rank = 3, score = 80L, gallery = FakeGalleryData.summary(2, "榜单")),
                TopListRankedGallery(rank = 4, score = 70L, gallery = FakeGalleryData.summary(3, "榜单")),
            ),
            pagination = PageInfo(currentPage = 2, totalPages = 2),
        )
        var pageOneResult: AppResult<TopListGalleryPage> = AppResult.Failure(AppError.Timeout)
        val repo = FakeTopListRepository(
            onRanked = { _, page ->
                if (page == 0) AppResult.Success(pageZero) else pageOneResult
            },
        )
        val vm = TopListViewModel(repo)
        vm.start()
        advanceUntilIdle()
        assertEquals(listOf(1L, 2L), vm.uiState.value.rankings.map { it.gallery.gid })

        vm.loadMore()
        advanceUntilIdle()
        assertEquals(listOf(1L, 2L), vm.uiState.value.rankings.map { it.gallery.gid })
        assertTrue(vm.uiState.value.loadMoreError is AppError.Timeout)
        assertFalse(vm.uiState.value.loadingMore)

        pageOneResult = AppResult.Success(pageOne)
        vm.loadMore()
        advanceUntilIdle()
        val state = vm.uiState.value
        assertEquals(listOf(1L, 2L, 3L), state.rankings.map { it.gallery.gid })
        assertEquals(1, state.currentPage)
        assertFalse(state.hasMore)
        assertNull(state.loadMoreError)
        assertEquals(listOf(15 to 0, 15 to 1, 15 to 1), repo.rankedRequests)
    }

    @Test
    fun overviewFailureShowsErrorAndRefreshRecovers() = runTest(dispatcher.scheduler) {
        var fail = true
        var calls = 0
        val repo = FakeTopListRepository(
            onOverview = {
                calls += 1
                if (fail) AppResult.Failure(AppError.Http(500)) else AppResult.Success(FakeTopListData.overview())
            },
        )
        val vm = TopListViewModel(repo)
        vm.start()
        advanceUntilIdle()

        assertTrue(vm.uiState.value.overviewError is AppError.Http)
        assertTrue(vm.uiState.value.boards.isEmpty())
        assertEquals(1, calls)

        fail = false
        vm.refresh()
        advanceUntilIdle()
        assertEquals(2, calls)
        assertNull(vm.uiState.value.overviewError)
        assertEquals(4, vm.uiState.value.rankings.size)
        assertEquals(listOf(15 to 0), repo.rankedRequests)
    }

    @Test
    fun rankedFailureRetainsItemsAndRefreshReplacesThem() = runTest(dispatcher.scheduler) {
        var rankedResult: AppResult<TopListGalleryPage> = AppResult.Success(
            FakeTopListData.ranked(15, 0, count = 3, hasMore = false, totalPages = 1, prefix = "首次"),
        )
        val repo = FakeTopListRepository(onRanked = { _, _ -> rankedResult })
        val vm = TopListViewModel(repo)
        vm.start()
        advanceUntilIdle()
        assertEquals(listOf("首次 01", "首次 02", "首次 03"), vm.uiState.value.rankings.map { it.gallery.title })

        rankedResult = AppResult.Failure(AppError.Timeout)
        vm.refresh()
        advanceUntilIdle()
        assertEquals(3, vm.uiState.value.rankings.size)
        assertTrue(vm.uiState.value.error is AppError.Timeout)
        assertFalse(vm.uiState.value.loading)
        assertFalse(vm.uiState.value.isRefreshing)

        rankedResult = AppResult.Success(
            FakeTopListData.ranked(15, 0, count = 2, hasMore = false, totalPages = 1, prefix = "刷新"),
        )
        vm.refresh()
        advanceUntilIdle()
        val state = vm.uiState.value
        assertNull(state.error)
        assertEquals(listOf("刷新 01", "刷新 02"), state.rankings.map { it.gallery.title })
        assertEquals(listOf(15 to 0, 15 to 0, 15 to 0), repo.rankedRequests)
    }

    @Test
    fun emptyOverviewBoardsProducesEmptyStateWithoutBoardQuery() = runTest(dispatcher.scheduler) {
        val repo = FakeTopListRepository(
            onOverview = { AppResult.Success(TopListOverview(title = "EHG Toplists", boards = emptyList())) },
        )
        val vm = TopListViewModel(repo)
        vm.start()
        advanceUntilIdle()

        assertFalse(vm.uiState.value.overviewLoading)
        assertTrue(vm.uiState.value.boards.isEmpty())
        assertTrue(vm.uiState.value.rankings.isEmpty())
        assertTrue(repo.rankedRequests.isEmpty())
    }
}
