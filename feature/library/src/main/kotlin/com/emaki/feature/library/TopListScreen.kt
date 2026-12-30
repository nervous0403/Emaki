package com.emaki.feature.library

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.lazy.staggeredgrid.itemsIndexed
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.emaki.core.designsystem.components.FolioEmptyState
import com.emaki.core.designsystem.components.FolioErrorState
import com.emaki.core.designsystem.components.FolioGalleryWaterfall
import com.emaki.core.designsystem.components.FolioIconButton
import com.emaki.core.designsystem.components.FolioPill
import com.emaki.core.designsystem.components.FolioSectionHeader
import com.emaki.core.designsystem.components.FolioSkeletonBlock
import com.emaki.core.designsystem.components.FolioTabItem
import com.emaki.core.designsystem.components.FolioTabs
import com.emaki.core.designsystem.components.FolioTopBar
import com.emaki.core.designsystem.icons.FolioIcons
import com.emaki.core.designsystem.theme.FolioLayout
import com.emaki.core.designsystem.theme.FolioShapes
import com.emaki.core.designsystem.theme.FolioTheme
import com.emaki.core.designsystem.theme.FolioTypography
import com.emaki.core.designsystem.theme.hairlineBorder
import com.emaki.domain.gallery.GallerySummary
import com.emaki.domain.toplist.TopListCategory
import com.emaki.domain.toplist.TopListEntry
import com.emaki.domain.toplist.TopListPeriod
import com.emaki.domain.toplist.TopListRankedGallery
import java.util.Locale

@Composable
fun TopListRoute(
    viewModel: TopListViewModel,
    compact: Boolean,
    expanded: Boolean,
    onOpenGallery: (GallerySummary) -> Unit,
    onOpenDetail: (Long, String, String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) {
        viewModel.start()
    }
    TopListScreen(
        state = state,
        actions = TopListActions(
            onRefresh = viewModel::refresh,
            onRetry = viewModel::refresh,
            onSelectCategory = viewModel::selectCategory,
            onSelectPeriod = viewModel::selectPeriod,
            onLoadMore = viewModel::loadMore,
            onOpenGallery = onOpenGallery,
            onOpenDetail = onOpenDetail,
        ),
        compact = compact,
        expanded = expanded,
        modifier = modifier,
    )
}

@Composable
fun TopListScreen(
    state: TopListUiState,
    actions: TopListActions,
    compact: Boolean,
    expanded: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = FolioTheme.colors
    val pageMargin = if (compact) FolioLayout.Phone.PageMargin else FolioLayout.Tablet.PageMargin
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .testTag("toplist_screen"),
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
                    title = stringResource(R.string.toplist_title),
                    kicker = stringResource(R.string.toplist_kicker),
                    titleStyle = titleStyle,
                    startPadding = pageMargin,
                    actions = {
                        FolioIconButton(
                            icon = FolioIcons.Refresh,
                            contentDescription = stringResource(R.string.toplist_refresh_desc),
                            onClick = actions.onRefresh,
                            enabled = !state.loading && !state.isRefreshing && !state.overviewLoading,
                            modifier = Modifier.testTag("toplist_refresh"),
                        )
                    },
                )
                when {
                    state.overviewLoading && state.boards.isEmpty() -> TopListSkeleton(
                        compact = compact,
                        pageMargin = pageMargin,
                    )
                    state.overviewError != null && state.boards.isEmpty() -> Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        FolioErrorState(
                            title = stringResource(R.string.toplist_overview_error_title),
                            message = stringResource(state.overviewError.messageRes()),
                            retryLabel = stringResource(R.string.toplist_retry),
                            onRetry = actions.onRetry,
                            modifier = Modifier.testTag("toplist_overview_error"),
                        )
                    }
                    state.boards.isEmpty() -> Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        FolioEmptyState(
                            icon = FolioIcons.Trophy,
                            title = stringResource(R.string.toplist_empty_title),
                            message = stringResource(R.string.toplist_empty_message),
                            actionLabel = stringResource(R.string.toplist_retry),
                            onAction = actions.onRefresh,
                            modifier = Modifier.testTag("toplist_empty"),
                        )
                    }
                    else -> TopListBoards(
                        state = state,
                        actions = actions,
                        compact = compact,
                        pageMargin = pageMargin,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TopListBoards(
    state: TopListUiState,
    actions: TopListActions,
    compact: Boolean,
    pageMargin: Dp,
) {
    val colors = FolioTheme.colors
    val categories = state.availableCategories
    val periods = state.availablePeriods
    Column(modifier = Modifier.fillMaxSize()) {
        FolioTabs(
            tabs = categories.map { category ->
                FolioTabItem(
                    label = stringResource(category.labelRes()),
                    testTag = "toplist_category_${category.name}",
                )
            },
            selectedIndex = categories.indexOf(state.selectedCategory).coerceAtLeast(0),
            onSelect = { index -> categories.getOrNull(index)?.let(actions.onSelectCategory) },
            horizontalPadding = pageMargin,
            modifier = Modifier.testTag("toplist_categories"),
        )
        FlowRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = pageMargin, end = pageMargin, top = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            periods.forEach { period ->
                FolioPill(
                    text = stringResource(period.labelRes()),
                    selected = period == state.selectedPeriod,
                    onClick = { actions.onSelectPeriod(period) },
                    modifier = Modifier.testTag("toplist_period_${period.name}"),
                )
            }
        }
        if (state.overviewError != null) {
            LibraryErrorBanner(
                message = stringResource(
                    R.string.toplist_refresh_failed,
                    stringResource(state.overviewError.messageRes()),
                ),
                retryLabel = stringResource(R.string.toplist_retry),
                onRetry = actions.onRetry,
                modifier = Modifier
                    .padding(start = pageMargin, end = pageMargin, top = 10.dp)
                    .testTag("toplist_overview_refresh_error"),
                retryTag = "toplist_overview_refresh_retry",
            )
        }
        val sectionTitle = stringResource(
            R.string.toplist_section_title_format,
            stringResource(state.selectedCategory.labelRes()),
            stringResource(state.selectedPeriod.labelRes()),
        )
        val sectionTrailing = when {
            state.isGalleryBoard && state.totalPages != null ->
                stringResource(R.string.toplist_total_pages, state.totalPages)
            !state.isGalleryBoard && state.overviewEntries.isNotEmpty() ->
                stringResource(R.string.toplist_overview_count, state.overviewEntries.size)
            else -> null
        }
        FolioSectionHeader(
            title = sectionTitle,
            trailing = sectionTrailing,
            modifier = Modifier
                .padding(start = pageMargin, end = pageMargin, top = 14.dp, bottom = 8.dp)
                .testTag("toplist_section_header"),
        )
        if (!state.isGalleryBoard) {
            Text(
                text = stringResource(R.string.toplist_overview_note),
                style = FolioTypography.Meta,
                color = colors.textTertiary,
                modifier = Modifier
                    .padding(start = pageMargin, end = pageMargin, bottom = 8.dp)
                    .testTag("toplist_overview_note"),
            )
        }
        if (state.isGalleryBoard && state.error != null && state.rankings.isNotEmpty()) {
            LibraryErrorBanner(
                message = stringResource(
                    R.string.toplist_refresh_failed,
                    stringResource(state.error.messageRes()),
                ),
                retryLabel = stringResource(R.string.toplist_retry),
                onRetry = actions.onRetry,
                modifier = Modifier
                    .padding(start = pageMargin, end = pageMargin, bottom = 8.dp)
                    .testTag("toplist_refresh_error"),
                retryTag = "toplist_refresh_retry",
            )
        }
        PullToRefreshBox(
            isRefreshing = state.isRefreshing,
            onRefresh = actions.onRefresh,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        ) {
            if (state.isGalleryBoard) {
                GalleryRankingsContent(
                    state = state,
                    actions = actions,
                    compact = compact,
                    pageMargin = pageMargin,
                )
            } else {
                OverviewEntriesContent(
                    entries = state.overviewEntries,
                    actions = actions,
                    pageMargin = pageMargin,
                )
            }
        }
    }
}

@Composable
private fun GalleryRankingsContent(
    state: TopListUiState,
    actions: TopListActions,
    compact: Boolean,
    pageMargin: Dp,
) {
    when {
        state.loading && state.rankings.isEmpty() -> TopListSkeleton(
            compact = compact,
            pageMargin = pageMargin,
        )
        state.error != null && state.rankings.isEmpty() -> Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
        ) {
            FolioErrorState(
                title = stringResource(R.string.toplist_error_title),
                message = stringResource(state.error.messageRes()),
                retryLabel = stringResource(R.string.toplist_retry),
                onRetry = actions.onRetry,
                modifier = Modifier.testTag("toplist_error"),
            )
        }
        state.rankings.isEmpty() -> Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
        ) {
            FolioEmptyState(
                icon = FolioIcons.Trophy,
                title = stringResource(R.string.toplist_empty_title),
                message = stringResource(R.string.toplist_empty_message),
                actionLabel = stringResource(R.string.toplist_retry),
                onAction = actions.onRefresh,
                modifier = Modifier.testTag("toplist_empty"),
            )
        }
        else -> FolioGalleryWaterfall(
            compact = compact,
            state = rememberLazyStaggeredGridState(),
            modifier = Modifier
                .fillMaxSize()
                .testTag("toplist_grid"),
            contentPadding = PaddingValues(
                start = pageMargin,
                end = pageMargin,
                top = 0.dp,
                bottom = 24.dp,
            ),
        ) {
            itemsIndexed(state.rankings, key = { _, item -> item.gallery.gid }) { _, item ->
                TopListCard(
                    item = item,
                    onClick = { actions.onOpenGallery(item.gallery) },
                    modifier = Modifier.testTag("toplist_card_${item.gallery.gid}"),
                )
            }
            if (state.loadingMore || state.loadMoreError != null || state.hasMore) {
                item(key = "toplist_append_footer", span = StaggeredGridItemSpan.FullLine) {
                    LibraryLoadMoreFooter(
                        loading = state.loadingMore,
                        error = state.loadMoreError,
                        loadMoreLabel = stringResource(R.string.toplist_load_more),
                        loadingLabel = stringResource(R.string.toplist_load_more_loading),
                        errorLabel = stringResource(R.string.toplist_load_more_error),
                        retryLabel = stringResource(R.string.toplist_retry),
                        onLoadMore = actions.onLoadMore,
                        tagPrefix = "toplist",
                        modifier = Modifier.testTag("toplist_append_footer"),
                    )
                }
            }
        }
    }
}

@Composable
private fun TopListCard(
    item: TopListRankedGallery,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = FolioTheme.colors
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        val rank = item.rank
        val score = item.score
        val rankText = when {
            rank != null && score != null -> stringResource(
                R.string.toplist_rank_score_format,
                rank,
                formatScore(score),
            )
            rank != null -> stringResource(R.string.toplist_rank_format, rank)
            score != null -> formatScore(score)
            else -> null
        }
        if (rankText != null) {
            Text(
                text = rankText,
                style = FolioTypography.Mono.copy(fontWeight = FontWeight.Bold),
                color = colors.primary,
                maxLines = 1,
                modifier = Modifier.testTag("toplist_rank_${item.gallery.gid}"),
            )
        }
        DiscoverGalleryCard(
            summary = item.gallery,
            onClick = onClick,
        )
    }
}

@Composable
private fun OverviewEntriesContent(
    entries: List<TopListEntry>,
    actions: TopListActions,
    pageMargin: Dp,
) {
    val colors = FolioTheme.colors
    if (entries.isEmpty()) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
        ) {
            FolioEmptyState(
                icon = FolioIcons.Trophy,
                title = stringResource(R.string.toplist_empty_title),
                message = stringResource(R.string.toplist_empty_message),
                modifier = Modifier.testTag("toplist_empty"),
            )
        }
        return
    }
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("toplist_overview_list"),
        contentPadding = PaddingValues(
            start = pageMargin,
            end = pageMargin,
            top = 0.dp,
            bottom = 24.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(entries, key = { entry -> "${entry.rank}_${entry.url}" }) { entry ->
            val gid = entry.gid
            val token = entry.token
            val clickable = gid != null && token != null
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(FolioShapes.Md)
                    .background(colors.card)
                    .hairlineBorder(colors.border, FolioShapes.Md)
                    .then(
                        if (clickable) {
                            Modifier.clickable(role = Role.Button) {
                                actions.onOpenDetail(gid, token, entry.title)
                            }
                        } else {
                            Modifier
                        },
                    )
                    .padding(horizontal = 12.dp, vertical = 10.dp)
                    .testTag("toplist_overview_${entry.rank}"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = stringResource(R.string.toplist_rank_format, entry.rank),
                    style = FolioTypography.Mono.copy(fontWeight = FontWeight.Bold),
                    color = colors.primary,
                    maxLines = 1,
                )
                Text(
                    text = entry.title,
                    style = FolioTypography.Body,
                    color = colors.text,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (clickable) {
                    Icon(
                        imageVector = FolioIcons.ChevR,
                        contentDescription = null,
                        tint = colors.textTertiary,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun TopListSkeleton(
    compact: Boolean,
    pageMargin: Dp,
) {
    FolioGalleryWaterfall(
        compact = compact,
        modifier = Modifier.fillMaxSize().testTag("toplist_loading"),
        contentPadding = PaddingValues(start = pageMargin, end = pageMargin, top = 4.dp, bottom = 24.dp),
        userScrollEnabled = false,
    ) {
        items(4) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FolioSkeletonBlock(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(12.dp),
                )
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
            }
        }
    }
}

private fun formatScore(score: Long): String = String.format(Locale.getDefault(), "%,d", score)
