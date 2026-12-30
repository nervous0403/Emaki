package com.emaki.feature.gallery

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.paging.LoadState
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.collectAsLazyPagingItems
import com.emaki.domain.gallery.GallerySummary
import com.emaki.domain.search.QuickSearch
import com.emaki.domain.search.SearchHistoryEntry
import com.emaki.domain.settings.TagDisplayMode
import com.emaki.domain.tag.EmptyTagTranslations
import kotlinx.coroutines.launch

@Composable
fun SearchRoute(
    viewModel: SearchViewModel,
    compact: Boolean,
    expanded: Boolean,
    onOpenGallery: (GallerySummary) -> Unit,
    onExit: () -> Unit,
    modifier: Modifier = Modifier,
    initialQuery: String? = null,
    onCardMenuAction: (GallerySummary, GalleryCardMenuAction) -> Unit = { _, _ -> },
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(initialQuery) {
        if (!initialQuery.isNullOrBlank()) viewModel.submitInitialQuery(initialQuery)
    }
    val suggestions by viewModel.suggestions.collectAsStateWithLifecycle()
    val history by viewModel.history.collectAsStateWithLifecycle()
    val quickSearches by viewModel.quickSearches.collectAsStateWithLifecycle()
    val pagingItems = viewModel.pagingData.collectAsLazyPagingItems()
    val tagTranslations by viewModel.tagTranslations.collectAsStateWithLifecycle(
        initialValue = EmptyTagTranslations,
    )
    val tagDisplayMode by viewModel.tagDisplayMode.collectAsStateWithLifecycle(
        initialValue = TagDisplayMode.ENGLISH,
    )
    val cardMarkers by viewModel.cardMarkers.collectAsStateWithLifecycle()
    val gridState = rememberLazyStaggeredGridState()
    val scope = rememberCoroutineScope()
    val scrollToTop: () -> Unit = {
        scope.launch { gridState.animateScrollToItem(0) }
    }
    val state = searchScreenState(uiState, pagingItems, suggestions, history, quickSearches)

    BackHandler(enabled = uiState.phase == SearchPhase.RESULTS) {
        viewModel.backToInput()
    }

    SearchScreen(
        state = state,
        compact = compact,
        expanded = expanded,
        onQueryChange = viewModel::onQueryInputChange,
        onSubmitSearch = { keyword ->
            viewModel.submitSearch(keyword)
            scrollToTop()
        },
        onApplyFilters = { filters ->
            viewModel.applyFilters(filters)
            scrollToTop()
        },
        onResetFilters = {
            viewModel.resetFilters()
            scrollToTop()
        },
        onApplyHistory = { entry ->
            viewModel.applyHistory(entry)
            scrollToTop()
        },
        onRefresh = viewModel::refresh,
        onRetry = { pagingItems.retry() },
        onRetryAppend = { pagingItems.retry() },
        onOpenGallery = onOpenGallery,
        onJumpToPage = { page ->
            if (viewModel.jumpToPage(page)) scope.launch { gridState.scrollToItem(0) }
        },
        onJumpToDate = { jump ->
            if (viewModel.jumpToDate(jump.param)) scope.launch { gridState.scrollToItem(0) }
        },
        onBack = {
            if (uiState.phase == SearchPhase.RESULTS) viewModel.backToInput() else onExit()
        },
        onEditQuery = viewModel::backToInput,
        onClearHistory = viewModel::clearHistory,
        onApplyQuickSearch = { preset ->
            viewModel.applyQuickSearch(preset)
            scrollToTop()
        },
        onImportQuickSearches = viewModel::importQuickSearches,
        onItemAccess = searchItemAccessor(state, pagingItems),
        onCardMenuAction = onCardMenuAction,
        gridState = gridState,
        modifier = modifier,
        tagTranslations = tagTranslations,
        tagDisplayMode = tagDisplayMode,
        cardMarkers = cardMarkers,
    )
}

internal fun searchScreenState(
    uiState: SearchUiState,
    pagingItems: LazyPagingItems<GallerySummary>,
    suggestions: SuggestionsUiState,
    history: List<SearchHistoryEntry>,
    quickSearches: List<QuickSearch>,
): SearchScreenState {
    val items = applySearchResultSort(
        items = pagingItems.itemSnapshotList.items,
        sort = uiState.filters.sort.resultSort,
    )
    val refresh = pagingItems.loadState.refresh
    val append = pagingItems.loadState.append
    val listStatus = when {
        uiState.phase != SearchPhase.RESULTS -> GalleryListStatus.Loading
        items.isEmpty() && refresh is LoadState.Error ->
            GalleryListStatus.Error(refresh.error.toGalleryError())
        items.isEmpty() && (refresh is LoadState.Loading || !uiState.initialLoadCompleted) ->
            GalleryListStatus.Loading
        items.isEmpty() -> GalleryListStatus.Empty
        else -> GalleryListStatus.Content
    }
    val refreshError = (refresh as? LoadState.Error)
        ?.error
        ?.toGalleryError()
        ?.takeIf { items.isNotEmpty() }
    val appendStatus = when (append) {
        is LoadState.Loading -> GalleryAppendStatus.Loading
        is LoadState.Error -> GalleryAppendStatus.Error(append.error.toGalleryError())
        else -> GalleryAppendStatus.Idle
    }
    return SearchScreenState(
        queryInput = uiState.queryInput,
        filters = uiState.filters,
        phase = uiState.phase,
        activeQuery = uiState.activeQuery,
        items = items,
        listStatus = listStatus,
        appendStatus = appendStatus,
        isRefreshing = uiState.isRefreshing,
        refreshError = refreshError,
        headerCount = uiState.resultCount,
        totalPages = uiState.totalPages,
        suggestions = suggestions,
        history = history,
        quickSearches = quickSearches,
        quickImportMessage = uiState.quickImportMessage,
    )
}

/**
 * Maps a visible (possibly locally sorted) index back to its paging snapshot position, and pokes
 * the paging tail when the visual end is reached so local sorting never stalls append loading.
 */
internal fun searchItemAccessor(
    state: SearchScreenState,
    pagingItems: LazyPagingItems<GallerySummary>,
): (Int) -> Unit = { index ->
    val gid = state.items.getOrNull(index)?.gid
    if (gid != null) {
        val sourceIndex = pagingItems.itemSnapshotList.items.indexOfFirst { it.gid == gid }
        if (sourceIndex in 0 until pagingItems.itemCount) pagingItems[sourceIndex]
    }
    if (index >= state.items.lastIndex - SEARCH_TAIL_PREFETCH_WINDOW && pagingItems.itemCount > 0) {
        pagingItems[pagingItems.itemCount - 1]
    }
}

private const val SEARCH_TAIL_PREFETCH_WINDOW = 3
