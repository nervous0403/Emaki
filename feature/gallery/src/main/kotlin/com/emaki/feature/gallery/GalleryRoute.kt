package com.emaki.feature.gallery

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.paging.LoadState
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.collectAsLazyPagingItems
import com.emaki.domain.gallery.GallerySummary
import com.emaki.domain.settings.TagDisplayMode
import com.emaki.domain.tag.EmptyTagTranslations
import kotlinx.coroutines.launch

@Composable
fun GalleryRoute(
    viewModel: GalleryViewModel,
    searchViewModel: SearchViewModel,
    compact: Boolean,
    expanded: Boolean,
    onOpenGallery: (GallerySummary) -> Unit,
    modifier: Modifier = Modifier,
    onCardMenuAction: (GallerySummary, GalleryCardMenuAction) -> Unit = { _, _ -> },
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val pagingItems = viewModel.pagingData.collectAsLazyPagingItems()
    val searchUiState by searchViewModel.uiState.collectAsStateWithLifecycle()
    val searchSuggestions by searchViewModel.suggestions.collectAsStateWithLifecycle()
    val searchHistory by searchViewModel.history.collectAsStateWithLifecycle()
    val searchQuickSearches by searchViewModel.quickSearches.collectAsStateWithLifecycle()
    val searchPagingItems = searchViewModel.pagingData.collectAsLazyPagingItems()
    val tagTranslations by searchViewModel.tagTranslations.collectAsStateWithLifecycle(
        initialValue = EmptyTagTranslations,
    )
    val tagDisplayMode by searchViewModel.tagDisplayMode.collectAsStateWithLifecycle(
        initialValue = TagDisplayMode.ENGLISH,
    )
    val cardMarkers by viewModel.cardMarkers.collectAsStateWithLifecycle()
    val gridState = rememberLazyStaggeredGridState()
    val searchGridState = rememberLazyStaggeredGridState()
    val scope = rememberCoroutineScope()
    val scrollSearchToTop: () -> Unit = {
        scope.launch { searchGridState.animateScrollToItem(0) }
    }
    val scrollFeedToTop: () -> Unit = {
        scope.launch { gridState.animateScrollToItem(0) }
    }
    val state = galleryScreenState(uiState, pagingItems)
    val searchState = searchScreenState(
        uiState = searchUiState,
        pagingItems = searchPagingItems,
        suggestions = searchSuggestions,
        history = searchHistory,
        quickSearches = searchQuickSearches,
    )
    val searchActive = searchUiState.phase == SearchPhase.RESULTS
    BackHandler(enabled = searchActive) {
        searchViewModel.clearSearch()
    }
    GalleryScreen(
        state = state,
        onRefresh = viewModel::refresh,
        onRetry = { pagingItems.retry() },
        onRetryAppend = { pagingItems.retry() },
        onOpenGallery = onOpenGallery,
        onJumpToPage = { page ->
            if (viewModel.jumpToPage(page)) scope.launch { gridState.scrollToItem(0) }
        },
        modifier = modifier,
        onCardMenuAction = onCardMenuAction,
        onItemAccess = { index ->
            if (index in 0 until pagingItems.itemCount) {
                pagingItems[index]
            }
        },
        compact = compact,
        expanded = expanded,
        gridState = gridState,
        searchState = searchState,
        searchActions = GallerySearchActions(
            onQueryChange = searchViewModel::onQueryInputChange,
            onSubmitSearch = { keyword ->
                searchViewModel.submitSearch(keyword)
                scrollSearchToTop()
            },
            onApplyFilters = { filters ->
                searchViewModel.applyFilters(filters)
                scrollSearchToTop()
            },
            onResetFilters = {
                searchViewModel.resetFilters()
                scrollSearchToTop()
            },
            onExitSearch = {
                searchViewModel.clearSearch()
                scrollFeedToTop()
            },
            onRefresh = searchViewModel::refresh,
            onRetry = { searchPagingItems.retry() },
            onRetryAppend = { searchPagingItems.retry() },
            onJumpToPage = { page ->
                if (searchViewModel.jumpToPage(page)) scrollSearchToTop()
            },
            onJumpToDate = { jump ->
                if (searchViewModel.jumpToDate(jump.param)) scrollSearchToTop()
            },
            onApplyHistory = { entry ->
                searchViewModel.applyHistory(entry)
                scrollSearchToTop()
            },
            onClearHistory = searchViewModel::clearHistory,
            onApplyQuickSearch = { preset ->
                searchViewModel.applyQuickSearch(preset)
                scrollSearchToTop()
            },
            onImportQuickSearches = searchViewModel::importQuickSearches,
        ),
        searchGridState = searchGridState,
        onSearchItemAccess = searchItemAccessor(searchState, searchPagingItems),
        tagTranslations = tagTranslations,
        tagDisplayMode = tagDisplayMode,
        cardMarkers = cardMarkers,
    )
}

internal fun galleryScreenState(
    uiState: GalleryUiState,
    pagingItems: LazyPagingItems<GallerySummary>,
): GalleryScreenState {
    val items = pagingItems.itemSnapshotList.items
    val refresh = pagingItems.loadState.refresh
    val append = pagingItems.loadState.append
    val listStatus = when {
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
    return GalleryScreenState(
        items = items,
        listStatus = listStatus,
        appendStatus = appendStatus,
        isRefreshing = uiState.isRefreshing,
        refreshError = refreshError,
        totalPages = uiState.totalPages,
    )
}
