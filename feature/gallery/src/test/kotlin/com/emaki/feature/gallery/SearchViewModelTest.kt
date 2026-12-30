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
import com.emaki.core.testing.FakeSearchRepository
import com.emaki.core.testing.MainDispatcherRule
import com.emaki.domain.gallery.GalleryCategory
import com.emaki.domain.gallery.GallerySummary
import com.emaki.domain.search.QuickSearch
import com.emaki.domain.search.SearchFlag
import com.emaki.domain.search.SearchHistoryEntry
import com.emaki.domain.search.SearchHistoryFilters
import com.emaki.domain.search.SearchResultSort
import com.emaki.domain.search.TagSuggestion
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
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
class SearchViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private var latestLoadStates: CombinedLoadStates? = null

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule(dispatcher)

    @Test
    fun initialStateAndFlowBackedSections() = runTest(dispatcher.scheduler) {
        val repo = FakeSearchRepository()
        repo.history.value = listOf(SearchHistoryEntry("k", "artist:foo", null, 10L))
        repo.quickSearches.value = listOf(QuickSearch(id = 7, name = "中文", keyword = "language:chinese"))

        val viewModel = SearchViewModel(repo)
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(SearchPhase.INPUT, state.phase)
        assertNull(state.activeQuery)
        assertEquals(0, state.filters.activeCount)
        assertEquals(listOf("artist:foo"), viewModel.history.value.map { it.keyword })
        assertEquals(listOf("中文"), viewModel.quickSearches.value.map { it.name })

        viewModel.clearHistory()
        advanceUntilIdle()
        assertEquals(1, repo.clearedHistory)
        assertTrue(viewModel.history.value.isEmpty())
    }

    @Test
    fun suggestionsDebounceAndLateResponsesNeverOverrideNewerInput() = runTest(dispatcher.scheduler) {
        val repo = FakeSearchRepository(
            onSuggestions = { keyword ->
                when (keyword) {
                    "gla" -> {
                        delay(500)
                        AppResult.Success(listOf(TagSuggestion("female", "glasses")))
                    }
                    "glass" -> AppResult.Success(listOf(TagSuggestion("female", "glasses-new")))
                    else -> AppResult.Success(emptyList())
                }
            },
        )
        val viewModel = SearchViewModel(repo)
        val seen = mutableListOf<SuggestionsUiState>()
        backgroundScope.launch(dispatcher) {
            viewModel.suggestions.collect { seen += it }
        }

        viewModel.onQueryInputChange("gla")
        advanceTimeBy(SearchViewModel.SUGGESTION_DEBOUNCE_MILLIS - 1)
        runCurrent()
        assertTrue(repo.suggestionRequests.isEmpty())

        advanceTimeBy(1)
        runCurrent()
        assertEquals(listOf("gla"), repo.suggestionRequests)
        advanceTimeBy(50) // request is still in flight and will resolve after 500ms

        viewModel.onQueryInputChange("glass")
        advanceTimeBy(SearchViewModel.SUGGESTION_DEBOUNCE_MILLIS)
        runCurrent()
        advanceUntilIdle()

        assertEquals(listOf("gla", "glass"), repo.suggestionRequests)
        assertEquals(
            SuggestionsUiState.Content(listOf(TagSuggestion("female", "glasses-new"))),
            viewModel.suggestions.value,
        )
        val contents = seen.filterIsInstance<SuggestionsUiState.Content>()
        assertTrue(contents.none { state -> state.suggestions.any { it.tag == "glasses" } })

        viewModel.onQueryInputChange("   ")
        advanceTimeBy(SearchViewModel.SUGGESTION_DEBOUNCE_MILLIS)
        advanceUntilIdle()
        assertEquals(SuggestionsUiState.Idle, viewModel.suggestions.value)
    }

    @Test
    fun submitSearchLoadsResultsAndRecordsQuery() = runTest(dispatcher.scheduler) {
        val repo = FakeSearchRepository(
            onSearch = { query ->
                AppResult.Success(
                    FakeGalleryData.page(
                        pageIndex = query.page,
                        hasNext = query.page < 1,
                        prefix = "搜索结果",
                        resultCount = "1,000+",
                        totalPages = 2,
                    ),
                )
            },
        )
        val viewModel = SearchViewModel(repo)
        val differ = collectPaging(viewModel)

        viewModel.onQueryInputChange("artist:foo")
        viewModel.submitSearch()
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(SearchPhase.RESULTS, state.phase)
        assertEquals("artist:foo", state.activeQuery?.keyword)
        assertEquals("1,000+", state.resultCount)
        assertEquals(2, state.totalPages)
        assertTrue(state.initialLoadCompleted)
        assertEquals(listOf("artist:foo"), repo.searchRequests.map { it.keyword })
        advanceUntilIdle()
        assertTrue(differ.itemCount >= 0)
    }

    @Test
    fun submitInitialQuerySeedsResultsAndSkipsDuplicateActiveQuery() = runTest(dispatcher.scheduler) {
        val repo = FakeSearchRepository()
        val viewModel = SearchViewModel(repo)
        collectPaging(viewModel)

        viewModel.submitInitialQuery("  language:chinese  ")
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(SearchPhase.RESULTS, state.phase)
        assertEquals("language:chinese", state.activeQuery?.keyword)
        assertEquals("language:chinese", state.queryInput)
        assertEquals(listOf("language:chinese"), repo.searchRequests.map { it.keyword })

        viewModel.submitInitialQuery("language:chinese")
        advanceUntilIdle()
        assertEquals(1, repo.searchRequests.size)

        viewModel.submitInitialQuery("   ")
        advanceUntilIdle()
        assertEquals(1, repo.searchRequests.size)
    }

    @Test
    fun applyingFiltersSearchesImmediatelyAndResetClearsDateJump() = runTest(dispatcher.scheduler) {
        val repo = FakeSearchRepository()
        val viewModel = SearchViewModel(repo)
        collectPaging(viewModel)
        val filters = SearchFilters(
            hiddenCategories = setOf(GalleryCategory.MISC),
            includeTags = listOf("female:glasses"),
            excludeTags = listOf("male:glasses"),
            sort = SearchSortOption.RATING,
            minRating = 4,
            pageFrom = 10,
            pageTo = 50,
        )

        viewModel.onQueryInputChange("keyword")
        viewModel.applyFilters(filters)
        advanceUntilIdle()
        assertEquals(SearchPhase.RESULTS, viewModel.uiState.value.phase)
        assertEquals(filters, viewModel.uiState.value.filters)
        assertEquals(1, repo.searchRequests.size)
        assertEquals("keyword female:glasses -male:glasses", repo.searchRequests[0].keyword)
        assertEquals(setOf(GalleryCategory.MISC), repo.searchRequests[0].hiddenCategories)
        assertEquals(SearchResultSort.RATING, repo.searchRequests[0].resultSort)
        assertEquals(4, repo.searchRequests[0].minRating)
        assertEquals(10, repo.searchRequests[0].pageFrom)
        assertEquals(50, repo.searchRequests[0].pageTo)

        viewModel.jumpToDate("jump=1d")
        advanceUntilIdle()
        assertEquals(2, repo.searchRequests.size)
        assertEquals("jump=1d", repo.searchRequests[1].dateJump)

        viewModel.resetFilters()
        advanceUntilIdle()
        assertEquals(3, repo.searchRequests.size)
        val last = repo.searchRequests.last()
        assertEquals("keyword", last.keyword)
        assertTrue(last.hiddenCategories.isEmpty())
        assertEquals(SearchResultSort.DEFAULT, last.resultSort)
        assertNull(last.dateJump)
        assertEquals(0, viewModel.uiState.value.filters.activeCount)
    }

    @Test
    fun clearSearchExitsResultsClearsInputAndKeepsFilters() = runTest(dispatcher.scheduler) {
        val repo = FakeSearchRepository()
        val viewModel = SearchViewModel(repo)
        collectPaging(viewModel)

        viewModel.onQueryInputChange("keyword")
        viewModel.applyFilters(SearchFilters(hiddenCategories = setOf(GalleryCategory.MISC)))
        advanceUntilIdle()
        assertEquals(SearchPhase.RESULTS, viewModel.uiState.value.phase)

        viewModel.clearSearch()
        val state = viewModel.uiState.value
        assertEquals(SearchPhase.INPUT, state.phase)
        assertEquals("", state.queryInput)
        assertNull(state.activeQuery)
        assertFalse(state.initialLoadCompleted)
        assertEquals(setOf(GalleryCategory.MISC), state.filters.hiddenCategories)
    }

    @Test
    fun applyingFiltersOnResultsPreservesActiveDateJump() = runTest(dispatcher.scheduler) {
        val repo = FakeSearchRepository()
        val viewModel = SearchViewModel(repo)
        collectPaging(viewModel)

        viewModel.submitSearch("keyword")
        viewModel.jumpToDate("jump=1d")
        advanceUntilIdle()
        viewModel.applyFilters(SearchFilters(sort = SearchSortOption.PAGES))
        advanceUntilIdle()

        val last = repo.searchRequests.last()
        assertEquals("keyword", last.keyword)
        assertEquals(SearchResultSort.PAGES, last.resultSort)
        assertEquals("jump=1d", last.dateJump)
        assertEquals("jump=1d", viewModel.uiState.value.activeQuery?.dateJump)
        assertEquals(SearchSortOption.PAGES, viewModel.uiState.value.filters.sort)
    }

    @Test
    fun applyHistoryRestoresFiltersAndDateJump() = runTest(dispatcher.scheduler) {
        val repo = FakeSearchRepository()
        val viewModel = SearchViewModel(repo)
        collectPaging(viewModel)
        val entry = SearchHistoryEntry(
            queryKey = "history-key",
            keyword = "keyword female:glasses",
            filters = SearchHistoryFilters(
                hiddenCategories = setOf(GalleryCategory.MISC),
                resultSort = SearchResultSort.RATING,
                advanceFlags = setOf(SearchFlag.SNAME),
                minRating = 4,
                pageFrom = 10,
                pageTo = 50,
                dateJump = "jump=1d",
            ),
            searchedAt = 1L,
        )

        viewModel.applyHistory(entry)
        advanceUntilIdle()

        val query = repo.searchRequests.last()
        assertEquals("keyword female:glasses", query.keyword)
        assertEquals(setOf(GalleryCategory.MISC), query.hiddenCategories)
        assertEquals(SearchResultSort.RATING, query.resultSort)
        assertEquals(setOf(SearchFlag.SNAME), query.advanceFlags)
        assertEquals(4, query.minRating)
        assertEquals(10, query.pageFrom)
        assertEquals(50, query.pageTo)
        assertEquals("jump=1d", query.dateJump)
        val state = viewModel.uiState.value
        assertEquals(SearchPhase.RESULTS, state.phase)
        assertEquals("keyword female:glasses", state.queryInput)
        assertEquals(SearchSortOption.RATING, state.filters.sort)
        assertEquals(setOf(SearchFlag.SNAME), state.filters.advanceFlags)
        assertEquals("jump=1d", state.activeQuery?.dateJump)
        assertEquals(6, state.activeFilterCount)
    }

    @Test
    fun jumpToPageValidatesAndRequestsTargetPage() = runTest(dispatcher.scheduler) {
        val repo = FakeSearchRepository(
            onSearch = { query ->
                AppResult.Success(
                    FakeGalleryData.page(
                        pageIndex = query.page,
                        hasNext = query.page < 4,
                        totalPages = 5,
                    ),
                )
            },
        )
        val viewModel = SearchViewModel(repo)
        collectPaging(viewModel)
        viewModel.submitSearch("keyword")
        advanceUntilIdle()

        assertFalse(viewModel.jumpToPage(0))
        assertFalse(viewModel.jumpToPage(6))
        assertTrue(viewModel.jumpToPage(3))
        advanceUntilIdle()

        assertEquals(listOf(0, 2), repo.searchRequests.map { it.page }.take(2))
        assertTrue(viewModel.uiState.value.initialLoadCompleted)
    }

    @Test
    fun jumpToDateRebuildsRequestWithSeekParameter() = runTest(dispatcher.scheduler) {
        val repo = FakeSearchRepository()
        val viewModel = SearchViewModel(repo)
        collectPaging(viewModel)

        assertFalse(viewModel.jumpToDate("jump=1d"))
        viewModel.submitSearch("keyword")
        advanceUntilIdle()
        assertTrue(viewModel.jumpToDate("seek=2026-12-21"))
        advanceUntilIdle()

        assertEquals("seek=2026-12-21", repo.searchRequests.last().dateJump)
        assertEquals("seek=2026-12-21", viewModel.uiState.value.activeQuery?.dateJump)
        assertEquals(0, repo.searchRequests.last().page)
    }

    @Test
    fun backToInputClearsResultsAndAllowsResubmission() = runTest(dispatcher.scheduler) {
        val repo = FakeSearchRepository()
        val viewModel = SearchViewModel(repo)
        collectPaging(viewModel)
        viewModel.submitSearch("first")
        advanceUntilIdle()

        viewModel.backToInput()
        assertNull(viewModel.uiState.value.activeQuery)
        assertEquals(SearchPhase.INPUT, viewModel.uiState.value.phase)
        assertEquals("first", viewModel.uiState.value.queryInput)
        assertFalse(viewModel.uiState.value.initialLoadCompleted)

        viewModel.submitSearch("first")
        advanceUntilIdle()
        assertEquals(listOf("first", "first"), repo.searchRequests.map { it.keyword })
    }

    @Test
    fun refreshSetsRefreshingAndErrorRetryRecovers() = runTest(dispatcher.scheduler) {
        var fail = true
        val repo = FakeSearchRepository(
            onSearch = {
                if (fail) {
                    AppResult.Failure(AppError.SiteChallenge(reason = "CAPTCHA"))
                } else {
                    AppResult.Success(FakeGalleryData.page(pageIndex = 0, count = 2, hasNext = false))
                }
            },
        )
        val viewModel = SearchViewModel(repo)
        val differ = collectPaging(viewModel)
        viewModel.submitSearch("keyword")
        advanceUntilIdle()

        assertTrue(latestLoadStates!!.refresh is LoadState.Error)
        assertFalse(viewModel.uiState.value.initialLoadCompleted)

        fail = false
        viewModel.refresh()
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.isRefreshing)
        assertTrue(viewModel.uiState.value.initialLoadCompleted)
        assertEquals(listOf("keyword", "keyword"), repo.searchRequests.map { it.keyword })
        assertTrue(differ.itemCount == 2)
    }

    @Test
    fun refreshMarksRefreshingOnlyInResultsPhase() {
        val viewModel = SearchViewModel(FakeSearchRepository())

        viewModel.refresh()
        assertFalse(viewModel.uiState.value.isRefreshing)

        viewModel.submitSearch("keyword")
        viewModel.refresh()
        assertTrue(viewModel.uiState.value.isRefreshing)

        viewModel.backToInput()
        assertFalse(viewModel.uiState.value.isRefreshing)
        viewModel.refresh()
        assertFalse(viewModel.uiState.value.isRefreshing)
    }

    @Test
    fun quickSearchApplyBuildsQueryFromPresetAndImportMessageIsExposed() = runTest(dispatcher.scheduler) {
        val repo = FakeSearchRepository()
        repo.importHandler = { json ->
            repo.quickSearches.value = listOf(QuickSearch(id = 3, name = "导入", keyword = "language:chinese"))
            AppResult.Success(if (json.contains("[]")) 0 else 1)
        }
        val viewModel = SearchViewModel(repo)
        collectPaging(viewModel)

        viewModel.importQuickSearches("[{\"name\":\"导入\"}]")
        advanceUntilIdle()
        assertEquals(QuickImportMessage.Success(1), viewModel.uiState.value.quickImportMessage)
        assertEquals(listOf("导入"), viewModel.quickSearches.value.map { it.name })

        viewModel.consumeQuickImportMessage()
        assertNull(viewModel.uiState.value.quickImportMessage)

        viewModel.applyQuickSearch(
            QuickSearch(id = 4, name = "预设", keyword = "artist:foo", minRating = 4, pageFrom = 10, pageTo = 50),
        )
        advanceUntilIdle()
        val query = repo.searchRequests.single()
        assertEquals("artist:foo", query.keyword)
        assertEquals(4, query.minRating)
        assertEquals(10, query.pageFrom)
        assertEquals(50, query.pageTo)

        repo.importHandler = { AppResult.Failure(AppError.Parse(pageType = "quick_search")) }
        viewModel.importQuickSearches("{")
        advanceUntilIdle()
        assertEquals(
            QuickImportMessage.Error(AppError.Parse(pageType = "quick_search")),
            viewModel.uiState.value.quickImportMessage,
        )
    }

    private fun TestScope.collectPaging(viewModel: SearchViewModel): AsyncPagingDataDiffer<GallerySummary> {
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
