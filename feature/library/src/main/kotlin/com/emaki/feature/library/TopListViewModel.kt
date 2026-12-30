package com.emaki.feature.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.emaki.core.common.result.AppResult
import com.emaki.domain.toplist.TopListCategory
import com.emaki.domain.toplist.TopListPeriod
import com.emaki.domain.toplist.TopListRepository
import com.emaki.domain.toplist.topListBoardId
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@HiltViewModel
class TopListViewModel @Inject constructor(
    private val topListRepository: TopListRepository,
) : ViewModel() {
    private val _uiState = MutableStateFlow(TopListUiState())
    val uiState: StateFlow<TopListUiState> = _uiState.asStateFlow()

    private var started = false
    private var requestSeq = 0L

    fun start() {
        if (started) return
        started = true
        loadOverview()
    }

    fun refresh() {
        val state = _uiState.value
        if (state.overviewLoading || state.loading || state.isRefreshing) return
        if (state.boards.isEmpty() || !state.isGalleryBoard) {
            loadOverview()
            return
        }
        loadRanked(reset = false)
    }

    fun selectCategory(category: TopListCategory) {
        val state = _uiState.value
        if (category == state.selectedCategory) return
        if (state.boards.none { it.category == category }) return
        val periods = TopListPeriod.entries.filter { period ->
            state.boards.any { it.category == category && it.period == period }
        }
        val period = state.selectedPeriod.takeIf { it in periods } ?: periods.firstOrNull() ?: state.selectedPeriod
        _uiState.update {
            it.copy(
                selectedCategory = category,
                selectedPeriod = period,
                loading = false,
                isRefreshing = false,
                error = null,
                rankings = emptyList(),
                overviewEntries = emptyList(),
                currentPage = 0,
                totalPages = null,
                hasMore = false,
                loadingMore = false,
                loadMoreError = null,
            )
        }
        loadSelectedBoard()
    }

    fun selectPeriod(period: TopListPeriod) {
        val state = _uiState.value
        if (period == state.selectedPeriod) return
        if (state.boards.none { it.category == state.selectedCategory && it.period == period }) return
        _uiState.update {
            it.copy(
                selectedPeriod = period,
                loading = false,
                isRefreshing = false,
                error = null,
                rankings = emptyList(),
                overviewEntries = emptyList(),
                currentPage = 0,
                totalPages = null,
                hasMore = false,
                loadingMore = false,
                loadMoreError = null,
            )
        }
        loadSelectedBoard()
    }

    fun loadMore() {
        val state = _uiState.value
        if (!state.isGalleryBoard || state.loading || state.isRefreshing || state.loadingMore || !state.hasMore) {
            return
        }
        val boardId = state.selectedBoard?.topListId
            ?: topListBoardId(state.selectedCategory, state.selectedPeriod)
        val nextPage = state.currentPage + 1
        val seq = requestSeq
        _uiState.update { it.copy(loadingMore = true, loadMoreError = null) }
        viewModelScope.launch {
            when (val result = topListRepository.getRankedGalleries(boardId, nextPage)) {
                is AppResult.Success -> {
                    if (seq != requestSeq) return@launch
                    val page = result.value
                    _uiState.update { current ->
                        val seen = current.rankings.map { it.gallery.gid }.toMutableSet()
                        val appended = page.rankings.filter { seen.add(it.gallery.gid) }
                        current.copy(
                            rankings = current.rankings + appended,
                            currentPage = nextPage,
                            totalPages = page.pagination.totalPages ?: current.totalPages,
                            hasMore = page.pagination.hasNext,
                            loadingMore = false,
                            loadMoreError = null,
                        )
                    }
                }
                is AppResult.Failure -> {
                    if (seq != requestSeq) return@launch
                    _uiState.update { it.copy(loadingMore = false, loadMoreError = result.error) }
                }
            }
        }
    }

    private fun loadOverview() {
        val seq = ++requestSeq
        _uiState.update { it.copy(overviewLoading = true, overviewError = null) }
        viewModelScope.launch {
            when (val result = topListRepository.getOverview()) {
                is AppResult.Success -> {
                    if (seq != requestSeq) return@launch
                    val boards = result.value.boards
                    if (boards.isEmpty()) {
                        _uiState.update {
                            it.copy(
                                overviewLoading = false,
                                overviewError = null,
                                boards = emptyList(),
                                rankings = emptyList(),
                                overviewEntries = emptyList(),
                                loading = false,
                                isRefreshing = false,
                                hasMore = false,
                            )
                        }
                        return@launch
                    }
                    val current = _uiState.value
                    val categories = TopListCategory.entries.filter { category ->
                        boards.any { it.category == category }
                    }
                    val category = current.selectedCategory.takeIf { it in categories }
                        ?: categories.firstOrNull()
                        ?: TopListCategory.GALLERIES
                    val periods = TopListPeriod.entries.filter { period ->
                        boards.any { it.category == category && it.period == period }
                    }
                    val period = current.selectedPeriod.takeIf { it in periods }
                        ?: TopListPeriod.YESTERDAY.takeIf { it in periods }
                        ?: periods.firstOrNull()
                        ?: current.selectedPeriod
                    _uiState.update {
                        it.copy(
                            overviewLoading = false,
                            overviewError = null,
                            boards = boards,
                            selectedCategory = category,
                            selectedPeriod = period,
                            loading = false,
                            isRefreshing = false,
                            error = null,
                            rankings = emptyList(),
                            overviewEntries = emptyList(),
                            currentPage = 0,
                            totalPages = null,
                            hasMore = false,
                            loadingMore = false,
                            loadMoreError = null,
                        )
                    }
                    loadSelectedBoard()
                }
                is AppResult.Failure -> {
                    if (seq != requestSeq) return@launch
                    _uiState.update { it.copy(overviewLoading = false, overviewError = result.error) }
                }
            }
        }
    }

    private fun loadSelectedBoard() {
        val state = _uiState.value
        if (!state.isGalleryBoard) {
            _uiState.update {
                it.copy(
                    loading = false,
                    isRefreshing = false,
                    error = null,
                    rankings = emptyList(),
                    overviewEntries = state.selectedBoard?.entries.orEmpty(),
                    currentPage = 0,
                    totalPages = null,
                    hasMore = false,
                    loadingMore = false,
                    loadMoreError = null,
                    title = state.selectedBoard?.title,
                )
            }
            return
        }
        loadRanked(reset = true)
    }

    private fun loadRanked(reset: Boolean) {
        val state = _uiState.value
        val boardId = state.selectedBoard?.topListId
            ?: topListBoardId(state.selectedCategory, state.selectedPeriod)
        val keepContent = !reset && state.rankings.isNotEmpty()
        val seq = ++requestSeq
        _uiState.update {
            it.copy(
                loading = !keepContent,
                isRefreshing = keepContent,
                error = null,
                overviewEntries = emptyList(),
                currentPage = if (keepContent) it.currentPage else 0,
                totalPages = if (keepContent) it.totalPages else null,
                hasMore = if (keepContent) it.hasMore else false,
                loadingMore = false,
                loadMoreError = null,
                rankings = if (keepContent) it.rankings else emptyList(),
                title = it.selectedBoard?.title,
            )
        }
        viewModelScope.launch {
            when (val result = topListRepository.getRankedGalleries(boardId, 0)) {
                is AppResult.Success -> {
                    if (seq != requestSeq) return@launch
                    val page = result.value
                    _uiState.update {
                        it.copy(
                            loading = false,
                            isRefreshing = false,
                            error = null,
                            title = page.title ?: it.selectedBoard?.title,
                            rankings = page.rankings,
                            currentPage = 0,
                            totalPages = page.pagination.totalPages,
                            hasMore = page.pagination.hasNext,
                        )
                    }
                }
                is AppResult.Failure -> {
                    if (seq != requestSeq) return@launch
                    _uiState.update { it.copy(loading = false, isRefreshing = false, error = result.error) }
                }
            }
        }
    }
}
