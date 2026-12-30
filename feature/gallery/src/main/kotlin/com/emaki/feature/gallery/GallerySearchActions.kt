package com.emaki.feature.gallery

import com.emaki.core.designsystem.components.FolioDateJump
import com.emaki.domain.search.QuickSearch
import com.emaki.domain.search.SearchHistoryEntry

/** Callbacks for the gallery's fixed top search bar, advanced search panel and inline results. */
data class GallerySearchActions(
    val onQueryChange: (String) -> Unit = {},
    val onSubmitSearch: (String?) -> Unit = {},
    val onApplyFilters: (SearchFilters) -> Unit = {},
    val onResetFilters: () -> Unit = {},
    val onExitSearch: () -> Unit = {},
    val onRefresh: () -> Unit = {},
    val onRetry: () -> Unit = {},
    val onRetryAppend: () -> Unit = {},
    val onJumpToPage: (Int) -> Unit = {},
    val onJumpToDate: (FolioDateJump) -> Unit = {},
    val onApplyHistory: (SearchHistoryEntry) -> Unit = {},
    val onClearHistory: () -> Unit = {},
    val onApplyQuickSearch: (QuickSearch) -> Unit = {},
    val onImportQuickSearches: (String) -> Unit = {},
)
