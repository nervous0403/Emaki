package com.emaki.feature.library

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.lazy.staggeredgrid.itemsIndexed
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.paging.LoadState
import androidx.paging.compose.collectAsLazyPagingItems
import com.emaki.core.designsystem.components.FolioButton
import com.emaki.core.designsystem.components.FolioButtonVariant
import com.emaki.core.designsystem.components.FolioEmptyState
import com.emaki.core.designsystem.components.FolioErrorState
import com.emaki.core.designsystem.components.FolioGalleryWaterfall
import com.emaki.core.designsystem.components.FolioIconButton
import com.emaki.core.designsystem.components.FolioSectionHeader
import com.emaki.core.designsystem.components.FolioSkeletonBlock
import com.emaki.core.designsystem.components.FolioTopBar
import com.emaki.core.designsystem.icons.FolioIcons
import com.emaki.core.designsystem.theme.FolioLayout
import com.emaki.core.designsystem.theme.FolioTheme
import com.emaki.core.designsystem.theme.FolioTypography
import com.emaki.domain.gallery.GallerySummary

@Composable
fun PopularRoute(
    viewModel: PopularViewModel,
    compact: Boolean,
    expanded: Boolean,
    onOpenGallery: (GallerySummary) -> Unit,
    modifier: Modifier = Modifier,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val pagingItems = viewModel.pagingData.collectAsLazyPagingItems()
    val gridState = rememberLazyStaggeredGridState()
    val state = popularScreenState(uiState, pagingItems)
    PopularScreen(
        state = state,
        actions = PopularActions(
            onRefresh = viewModel::refresh,
            onRetry = { pagingItems.retry() },
            onRetryAppend = { pagingItems.retry() },
            onOpenGallery = onOpenGallery,
        ),
        compact = compact,
        expanded = expanded,
        gridState = gridState,
        onItemAccess = { index ->
            if (index in 0 until pagingItems.itemCount) {
                pagingItems[index]
            }
        },
        modifier = modifier,
    )
}

@Composable
fun PopularScreen(
    state: PopularScreenState,
    actions: PopularActions,
    compact: Boolean,
    expanded: Boolean,
    modifier: Modifier = Modifier,
    gridState: LazyStaggeredGridState = rememberLazyStaggeredGridState(),
    onItemAccess: (Int) -> Unit = {},
) {
    val colors = FolioTheme.colors
    val pageMargin = if (compact) FolioLayout.Phone.PageMargin else FolioLayout.Tablet.PageMargin
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .testTag("popular_screen"),
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxHeight()
                    .then(if (compact) Modifier else Modifier.widthIn(max = DiscoverContentMaxWidth))
                    .fillMaxWidth()
                    .statusBarsPadding(),
            ) {
                val titleStyle = if (compact) FolioTypography.Display else FolioTypography.DisplayTablet
                FolioTopBar(
                    title = stringResource(R.string.popular_title),
                    kicker = stringResource(R.string.popular_kicker),
                    titleStyle = titleStyle,
                    startPadding = pageMargin,
                    actions = {
                        FolioIconButton(
                            icon = FolioIcons.Refresh,
                            contentDescription = stringResource(R.string.popular_refresh_desc),
                            onClick = actions.onRefresh,
                            enabled = !state.isRefreshing,
                            modifier = Modifier.testTag("popular_refresh"),
                        )
                    },
                )
                state.refreshError?.let { error ->
                    if (state.items.isNotEmpty()) {
                        LibraryErrorBanner(
                            message = stringResource(
                                R.string.popular_refresh_failed,
                                stringResource(error.messageRes()),
                            ),
                            retryLabel = stringResource(R.string.popular_retry),
                            onRetry = actions.onRetry,
                            modifier = Modifier
                                .padding(horizontal = pageMargin)
                                .padding(bottom = 8.dp)
                                .testTag("popular_refresh_error"),
                            retryTag = "popular_refresh_retry",
                        )
                    }
                }
                FolioSectionHeader(
                    title = stringResource(R.string.popular_section),
                    trailing = (state.headerCount?.let {
                        stringResource(R.string.popular_section_count, it)
                    } ?: state.totalPages?.let { stringResource(R.string.toplist_total_pages, it) })
                        ?.takeIf { state.listStatus == PopularListStatus.Content },
                    modifier = Modifier
                        .padding(start = pageMargin, end = pageMargin, top = 6.dp, bottom = 10.dp)
                        .testTag("popular_section_header"),
                )
                PullToRefreshBox(
                    isRefreshing = state.isRefreshing,
                    onRefresh = actions.onRefresh,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                ) {
                    PopularContent(
                        state = state,
                        actions = actions,
                        compact = compact,
                        pageMargin = pageMargin,
                        gridState = gridState,
                        onItemAccess = onItemAccess,
                    )
                }
            }
        }
    }
}

@Composable
private fun PopularContent(
    state: PopularScreenState,
    actions: PopularActions,
    compact: Boolean,
    pageMargin: Dp,
    gridState: LazyStaggeredGridState,
    onItemAccess: (Int) -> Unit,
) {
    when (val status = state.listStatus) {
        PopularListStatus.Loading -> PopularSkeleton(compact = compact, pageMargin = pageMargin)
        is PopularListStatus.Error -> Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
        ) {
            FolioErrorState(
                title = stringResource(R.string.popular_error_title),
                message = stringResource(status.error.messageRes()),
                retryLabel = stringResource(R.string.popular_retry),
                onRetry = actions.onRetry,
                modifier = Modifier.testTag("popular_error"),
            )
        }
        PopularListStatus.Empty -> Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
        ) {
            FolioEmptyState(
                icon = FolioIcons.Trending,
                title = stringResource(R.string.popular_empty_title),
                message = stringResource(R.string.popular_empty_message),
                actionLabel = stringResource(R.string.popular_retry),
                onAction = actions.onRefresh,
                modifier = Modifier.testTag("popular_empty"),
            )
        }
        PopularListStatus.Content -> FolioGalleryWaterfall(
            compact = compact,
            state = gridState,
            modifier = Modifier
                .fillMaxSize()
                .testTag("popular_grid"),
            contentPadding = PaddingValues(
                start = pageMargin,
                end = pageMargin,
                top = 0.dp,
                bottom = 24.dp,
            ),
        ) {
            itemsIndexed(state.items, key = { _, summary -> summary.gid }) { index, summary ->
                onItemAccess(index)
                DiscoverGalleryCard(
                    summary = summary,
                    onClick = { actions.onOpenGallery(summary) },
                    modifier = Modifier.testTag("popular_card_${summary.gid}"),
                )
            }
            if (state.appendStatus != PopularAppendStatus.Idle) {
                item(key = "popular_append_footer", span = StaggeredGridItemSpan.FullLine) {
                    PopularAppendFooter(
                        status = state.appendStatus,
                        onRetry = actions.onRetryAppend,
                    )
                }
            }
        }
    }
}

@Composable
private fun PopularSkeleton(
    compact: Boolean,
    pageMargin: Dp,
) {
    FolioGalleryWaterfall(
        compact = compact,
        modifier = Modifier
            .fillMaxSize()
            .testTag("popular_loading"),
        contentPadding = PaddingValues(horizontal = pageMargin, vertical = 4.dp),
        userScrollEnabled = false,
    ) {
        items(4) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FolioSkeletonBlock(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(3f / 4f),
                )
                FolioSkeletonBlock(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(14.dp),
                )
                FolioSkeletonBlock(
                    modifier = Modifier
                        .fillMaxWidth(0.6f)
                        .height(12.dp),
                )
            }
        }
    }
}

@Composable
private fun PopularAppendFooter(
    status: PopularAppendStatus,
    onRetry: () -> Unit,
) {
    val colors = FolioTheme.colors
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        when (status) {
            PopularAppendStatus.Idle -> Unit
            PopularAppendStatus.Loading -> Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.testTag("popular_load_more_loading"),
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp,
                    color = colors.primary,
                )
                Text(
                    text = stringResource(R.string.popular_append_loading),
                    style = FolioTypography.Meta,
                    color = colors.textTertiary,
                )
            }
            is PopularAppendStatus.Error -> Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.testTag("popular_load_more_error"),
            ) {
                Text(
                    text = stringResource(R.string.popular_append_error),
                    style = FolioTypography.Meta,
                    color = colors.rose,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = stringResource(status.error.messageRes()),
                    style = FolioTypography.Meta,
                    color = colors.textTertiary,
                    textAlign = TextAlign.Center,
                )
                FolioButton(
                    text = stringResource(R.string.popular_retry),
                    onClick = onRetry,
                    variant = FolioButtonVariant.Tonal,
                    modifier = Modifier.testTag("popular_load_more_retry"),
                )
            }
        }
    }
}

internal fun popularScreenState(
    uiState: PopularUiState,
    pagingItems: androidx.paging.compose.LazyPagingItems<GallerySummary>,
): PopularScreenState {
    val items = pagingItems.itemSnapshotList.items
    val refresh = pagingItems.loadState.refresh
    val append = pagingItems.loadState.append
    val listStatus = when {
        items.isEmpty() && refresh is LoadState.Error ->
            PopularListStatus.Error(refresh.error.toPopularError())
        items.isEmpty() && (refresh is LoadState.Loading || !uiState.initialLoadCompleted) ->
            PopularListStatus.Loading
        items.isEmpty() -> PopularListStatus.Empty
        else -> PopularListStatus.Content
    }
    val refreshError = (refresh as? LoadState.Error)
        ?.error
        ?.toPopularError()
        ?.takeIf { items.isNotEmpty() }
    val appendStatus = when (append) {
        is LoadState.Loading -> PopularAppendStatus.Loading
        is LoadState.Error -> PopularAppendStatus.Error(append.error.toPopularError())
        else -> PopularAppendStatus.Idle
    }
    return PopularScreenState(
        items = items,
        listStatus = listStatus,
        appendStatus = appendStatus,
        isRefreshing = uiState.isRefreshing,
        refreshError = refreshError,
        headerCount = uiState.headerCount,
        totalPages = uiState.totalPages,
    )
}
