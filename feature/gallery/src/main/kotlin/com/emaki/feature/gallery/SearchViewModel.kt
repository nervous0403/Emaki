package com.emaki.feature.gallery

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.cachedIn
import com.emaki.core.common.result.AppResult
import com.emaki.domain.gallery.EmptyGalleryMarkerRepository
import com.emaki.domain.gallery.GalleryListPage
import com.emaki.domain.gallery.GalleryMarkerRepository
import com.emaki.domain.gallery.GalleryMarkers
import com.emaki.domain.gallery.GallerySummary
import com.emaki.domain.search.QuickSearch
import com.emaki.domain.search.SearchHistoryEntry
import com.emaki.domain.search.SearchQuery
import com.emaki.domain.search.SearchRepository
import com.emaki.domain.settings.EmptySettingsRepository
import com.emaki.domain.settings.SettingsRepository
import com.emaki.domain.settings.TagDisplayMode
import com.emaki.domain.tag.EmptyTagTranslationRepository
import com.emaki.domain.tag.TagTranslationRepository
import com.emaki.domain.tag.TagTranslations
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
@HiltViewModel
class SearchViewModel @Inject constructor(
    private val searchRepository: SearchRepository,
    tagTranslationRepository: TagTranslationRepository = EmptyTagTranslationRepository,
    markerRepository: GalleryMarkerRepository = EmptyGalleryMarkerRepository,
    settingsRepository: SettingsRepository = EmptySettingsRepository,
) : ViewModel() {
    val tagTranslations: Flow<TagTranslations> = tagTranslationRepository.translations

    val tagDisplayMode: Flow<TagDisplayMode> = settingsRepository.appearance
        .map { it.tagDisplayMode }
        .distinctUntilChanged()

    val cardMarkers: StateFlow<GalleryMarkers> = markerRepository.observeMarkers()
        .stateIn(viewModelScope, SharingStarted.Eagerly, GalleryMarkers())
    private data class SearchPagingRequest(
        val query: SearchQuery,
        val initialPage: Int,
        val generation: Long,
    )

    private val _uiState = MutableStateFlow(SearchUiState())
    val uiState: StateFlow<SearchUiState> = _uiState.asStateFlow()

    val history: StateFlow<List<SearchHistoryEntry>> = searchRepository
        .observeSearchHistory(HISTORY_LIMIT)
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val quickSearches: StateFlow<List<QuickSearch>> = searchRepository
        .observeQuickSearches()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val suggestions: StateFlow<SuggestionsUiState> = _uiState
        .map { it.queryInput.trim() }
        .distinctUntilChanged()
        .debounce(SUGGESTION_DEBOUNCE_MILLIS)
        .flatMapLatest { keyword ->
            if (keyword.isEmpty()) {
                flowOf<SuggestionsUiState>(SuggestionsUiState.Idle)
            } else {
                flow<SuggestionsUiState> {
                    emit(SuggestionsUiState.Loading)
                    val next = when (val result = searchRepository.suggestions(keyword)) {
                        is AppResult.Success -> result.value.takeIf { it.isNotEmpty() }
                            ?.let { SuggestionsUiState.Content(it) }
                            ?: SuggestionsUiState.Idle
                        is AppResult.Failure -> SuggestionsUiState.Idle
                    }
                    // Ignore a late response that no longer matches the current input.
                    if (_uiState.value.queryInput.trim() == keyword) emit(next)
                }
            }
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, SuggestionsUiState.Idle)

    private val request = MutableStateFlow<SearchPagingRequest?>(null)
    private var generation = 0L
    private var activeSource: SearchPagingSource? = null

    val pagingData: Flow<PagingData<GallerySummary>> = request
        .flatMapLatest { current ->
            if (current == null) {
                activeSource = null
                flowOf(PagingData.empty())
            } else {
                activeSource = null
                Pager(
                    config = PagingConfig(
                        pageSize = PAGE_SIZE,
                        initialLoadSize = PAGE_SIZE,
                        prefetchDistance = PREFETCH_DISTANCE,
                        enablePlaceholders = false,
                    ),
                    pagingSourceFactory = {
                        SearchPagingSource(
                            query = current.query,
                            initialPage = current.initialPage,
                            repository = searchRepository,
                            onPageLoaded = { page -> onPageLoaded(current.query, page) },
                            onLoadError = { onLoadError(current.query) },
                        ).also { source -> activeSource = source }
                    },
                ).flow
            }
        }
        .cachedIn(viewModelScope)

    fun onQueryInputChange(value: String) {
        _uiState.update { it.copy(queryInput = value) }
    }

    fun submitSearch(
        keywordOverride: String? = null,
        filters: SearchFilters = _uiState.value.filters,
    ) {
        startResults(
            input = (keywordOverride ?: _uiState.value.queryInput).trim(),
            filters = filters,
            dateJump = null,
        )
    }

    /** Seeds the results page from another destination (e.g. a watched tag) without re-submitting repeats. */
    fun submitInitialQuery(keyword: String) {
        val clean = keyword.trim()
        if (clean.isEmpty()) return
        val state = _uiState.value
        if (state.phase == SearchPhase.RESULTS && state.activeQuery?.keyword == clean) return
        submitSearch(keywordOverride = clean, filters = SearchFilters())
    }

    fun applyFilters(filters: SearchFilters) {
        applyFiltersInternal(filters, preserveDateJump = true)
    }

    fun resetFilters() {
        applyFiltersInternal(SearchFilters(), preserveDateJump = false)
    }

    private fun applyFiltersInternal(filters: SearchFilters, preserveDateJump: Boolean) {
        val state = _uiState.value
        startResults(
            input = state.queryInput,
            filters = filters,
            dateJump = if (preserveDateJump) state.activeQuery?.dateJump else null,
        )
    }

    fun applyHistory(entry: SearchHistoryEntry) {
        val snapshot = entry.filters
        val sort = SearchSortOption.entries
            .firstOrNull { it.resultSort == snapshot?.resultSort }
            ?: SearchSortOption.DEFAULT
        val filters = SearchFilters(
            hiddenCategories = snapshot?.hiddenCategories ?: emptySet(),
            sort = sort,
            advanceFlags = snapshot?.advanceFlags ?: emptySet(),
            minRating = snapshot?.minRating,
            pageFrom = snapshot?.pageFrom,
            pageTo = snapshot?.pageTo,
        )
        startResults(input = entry.keyword, filters = filters, dateJump = snapshot?.dateJump)
    }

    fun refresh() {
        val state = _uiState.value
        if (state.phase != SearchPhase.RESULTS || state.activeQuery == null) return
        _uiState.update { it.copy(isRefreshing = true) }
        activeSource?.invalidate()
    }

    fun jumpToPage(page: Int): Boolean {
        val state = _uiState.value
        val query = state.activeQuery ?: return false
        if (state.phase != SearchPhase.RESULTS || page < 1) return false
        val totalPages = state.totalPages
        if (totalPages != null && totalPages > 0 && page > totalPages) return false
        _uiState.update { it.copy(isRefreshing = false, initialLoadCompleted = false) }
        request.value = SearchPagingRequest(query, initialPage = page - 1, generation = ++generation)
        return true
    }

    fun jumpToDate(param: String): Boolean {
        val state = _uiState.value
        val query = state.activeQuery ?: return false
        if (state.phase != SearchPhase.RESULTS) return false
        val updated = query.copy(dateJump = param)
        _uiState.update { it.copy(activeQuery = updated, isRefreshing = false, initialLoadCompleted = false) }
        request.value = SearchPagingRequest(updated, initialPage = 0, generation = ++generation)
        return true
    }

    fun backToInput() {
        _uiState.update {
            it.copy(
                phase = SearchPhase.INPUT,
                activeQuery = null,
                isRefreshing = false,
                totalPages = null,
                resultCount = null,
                initialLoadCompleted = false,
            )
        }
        activeSource = null
        request.value = null
    }

    /** Leaves the inline gallery search results and clears the search box back to the channel feed. */
    fun clearSearch() {
        backToInput()
        _uiState.update { it.copy(queryInput = "", quickImportMessage = null) }
    }

    fun applyQuickSearch(preset: QuickSearch) {
        submitSearch(
            keywordOverride = preset.keyword.orEmpty(),
            filters = SearchFilters(
                minRating = preset.minRating,
                pageFrom = preset.pageFrom,
                pageTo = preset.pageTo,
            ),
        )
    }

    fun clearHistory() {
        viewModelScope.launch { searchRepository.clearSearchHistory() }
    }

    fun importQuickSearches(json: String) {
        viewModelScope.launch {
            val message = when (val result = searchRepository.importQuickSearches(json)) {
                is AppResult.Success -> QuickImportMessage.Success(result.value)
                is AppResult.Failure -> QuickImportMessage.Error(result.error)
            }
            _uiState.update { it.copy(quickImportMessage = message) }
        }
    }

    fun consumeQuickImportMessage() {
        _uiState.update { it.copy(quickImportMessage = null) }
    }

    private fun startResults(input: String, filters: SearchFilters, dateJump: String?) {
        val query = filters.toQuery(keyword = input, page = 0, dateJump = dateJump)
        _uiState.update {
            it.copy(
                queryInput = input,
                filters = filters,
                phase = SearchPhase.RESULTS,
                activeQuery = query,
                isRefreshing = false,
                totalPages = null,
                resultCount = null,
                initialLoadCompleted = false,
                quickImportMessage = null,
            )
        }
        request.value = SearchPagingRequest(query, initialPage = 0, generation = ++generation)
    }

    private fun onPageLoaded(query: SearchQuery, page: GalleryListPage) {
        _uiState.update { state ->
            if (state.activeQuery != query || state.phase != SearchPhase.RESULTS) return@update state
            state.copy(
                isRefreshing = false,
                initialLoadCompleted = true,
                totalPages = page.pagination.totalPages?.takeIf { it > 0 } ?: state.totalPages,
                resultCount = page.resultCount?.takeIf { it.isNotBlank() } ?: state.resultCount,
            )
        }
    }

    private fun onLoadError(query: SearchQuery) {
        _uiState.update { state ->
            if (state.activeQuery == query) state.copy(isRefreshing = false) else state
        }
    }

    companion object {
        const val SUGGESTION_DEBOUNCE_MILLIS = 300L
        private const val HISTORY_LIMIT = 10
        private const val PAGE_SIZE = 25
        private const val PREFETCH_DISTANCE = 5
    }
}
