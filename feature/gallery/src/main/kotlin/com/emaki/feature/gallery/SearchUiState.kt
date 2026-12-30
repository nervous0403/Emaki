package com.emaki.feature.gallery

import com.emaki.core.common.result.AppError
import com.emaki.domain.gallery.GallerySummary
import com.emaki.domain.search.QuickSearch
import com.emaki.domain.search.SearchHistoryEntry
import com.emaki.domain.search.SearchQuery
import com.emaki.domain.search.TagSuggestion

enum class SearchPhase {
    INPUT,
    RESULTS,
}

sealed interface SuggestionsUiState {
    data object Idle : SuggestionsUiState
    data object Loading : SuggestionsUiState
    data class Content(val suggestions: List<TagSuggestion>) : SuggestionsUiState
}

sealed interface QuickImportMessage {
    data class Success(val count: Int) : QuickImportMessage
    data class Error(val error: AppError) : QuickImportMessage
}

data class SearchUiState(
    val queryInput: String = "",
    val filters: SearchFilters = SearchFilters(),
    val phase: SearchPhase = SearchPhase.INPUT,
    val activeQuery: SearchQuery? = null,
    val isRefreshing: Boolean = false,
    val totalPages: Int? = null,
    val resultCount: String? = null,
    val initialLoadCompleted: Boolean = false,
    val quickImportMessage: QuickImportMessage? = null,
) {
    val activeFilterCount: Int
        get() = filters.activeCount + if (activeQuery?.dateJump.isNullOrBlank()) 0 else 1
}

data class SearchScreenState(
    val queryInput: String = "",
    val filters: SearchFilters = SearchFilters(),
    val phase: SearchPhase = SearchPhase.INPUT,
    val activeQuery: SearchQuery? = null,
    val items: List<GallerySummary> = emptyList(),
    val listStatus: GalleryListStatus = GalleryListStatus.Loading,
    val appendStatus: GalleryAppendStatus = GalleryAppendStatus.Idle,
    val isRefreshing: Boolean = false,
    val refreshError: AppError? = null,
    val headerCount: String? = null,
    val totalPages: Int? = null,
    val suggestions: SuggestionsUiState = SuggestionsUiState.Idle,
    val history: List<SearchHistoryEntry> = emptyList(),
    val quickSearches: List<QuickSearch> = emptyList(),
    val quickImportMessage: QuickImportMessage? = null,
) {
    val activeFilterCount: Int
        get() = filters.activeCount + if (activeQuery?.dateJump.isNullOrBlank()) 0 else 1
}
