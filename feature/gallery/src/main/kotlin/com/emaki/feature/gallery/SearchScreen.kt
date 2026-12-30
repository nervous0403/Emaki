package com.emaki.feature.gallery

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.emaki.core.designsystem.components.FolioButton
import com.emaki.core.designsystem.components.FolioButtonVariant
import com.emaki.core.designsystem.components.FolioDateJump
import com.emaki.core.designsystem.components.FolioDateJumpDialog
import com.emaki.core.designsystem.components.FolioDateJumpNode
import com.emaki.core.designsystem.components.FolioDialog
import com.emaki.core.designsystem.components.FolioEmptyState
import com.emaki.core.designsystem.components.FolioErrorState
import com.emaki.core.designsystem.components.FolioIconButton
import com.emaki.core.designsystem.components.FolioIconButtonStyle
import com.emaki.core.designsystem.components.FolioJumpPageDialog
import com.emaki.core.designsystem.components.FolioPill
import com.emaki.core.designsystem.components.FolioSearchField
import com.emaki.core.designsystem.components.FolioSettingRow
import com.emaki.core.designsystem.components.FolioSheet
import com.emaki.core.designsystem.components.FolioSectionHeader
import com.emaki.core.designsystem.components.FolioTopBar
import com.emaki.core.designsystem.icons.FolioIcons
import com.emaki.core.designsystem.theme.FolioLayout
import com.emaki.core.designsystem.theme.FolioShapes
import com.emaki.core.designsystem.theme.FolioTheme
import com.emaki.core.designsystem.theme.FolioTypography
import com.emaki.core.designsystem.theme.hairlineBorder
import com.emaki.domain.gallery.GalleryMarkers
import com.emaki.domain.gallery.GallerySummary
import com.emaki.domain.search.QuickSearch
import com.emaki.domain.search.SearchHistoryEntry
import com.emaki.domain.search.TagSuggestion
import com.emaki.domain.settings.TagDisplayMode
import com.emaki.domain.tag.EmptyTagTranslations
import com.emaki.domain.tag.TagTranslations

@Composable
fun SearchScreen(
    state: SearchScreenState,
    onQueryChange: (String) -> Unit,
    onSubmitSearch: (String?) -> Unit,
    onApplyFilters: (SearchFilters) -> Unit,
    onResetFilters: () -> Unit,
    onApplyHistory: (SearchHistoryEntry) -> Unit = {},
    onRefresh: () -> Unit,
    onRetry: () -> Unit,
    onRetryAppend: () -> Unit,
    onOpenGallery: (GallerySummary) -> Unit,
    onJumpToPage: (Int) -> Unit,
    onJumpToDate: (FolioDateJump) -> Unit,
    onBack: () -> Unit,
    onEditQuery: () -> Unit,
    onClearHistory: () -> Unit,
    onApplyQuickSearch: (QuickSearch) -> Unit,
    onImportQuickSearches: (String) -> Unit,
    onItemAccess: (Int) -> Unit,
    modifier: Modifier = Modifier,
    onCardMenuAction: (GallerySummary, GalleryCardMenuAction) -> Unit = { _, _ -> },
    compact: Boolean = true,
    expanded: Boolean = false,
    gridState: LazyStaggeredGridState = rememberLazyStaggeredGridState(),
    tagTranslations: TagTranslations = EmptyTagTranslations,
    tagDisplayMode: TagDisplayMode = TagDisplayMode.ENGLISH,
    cardMarkers: GalleryMarkers = GalleryMarkers(),
) {
    val colors = FolioTheme.colors
    var showPanel by rememberSaveable { mutableStateOf(false) }
    var showImportDialog by rememberSaveable { mutableStateOf(false) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background),
    ) {
        when (state.phase) {
            SearchPhase.INPUT -> SearchInputContent(
                state = state,
                compact = compact,
                expanded = expanded,
                onQueryChange = onQueryChange,
                onSubmitSearch = onSubmitSearch,
                onOpenPanel = { showPanel = true },
                onApplyHistory = onApplyHistory,
                onBack = onBack,
                onClearHistory = onClearHistory,
                onApplyQuickSearch = onApplyQuickSearch,
                onOpenImport = { showImportDialog = true },
            )
            SearchPhase.RESULTS -> SearchResultsContent(
                state = state,
                compact = compact,
                expanded = expanded,
                onBack = onBack,
                onEditQuery = onEditQuery,
                onOpenPanel = { showPanel = true },
                onResetFilters = onResetFilters,
                onRefresh = onRefresh,
                onRetry = onRetry,
                onRetryAppend = onRetryAppend,
                onOpenGallery = onOpenGallery,
                onJumpToPage = onJumpToPage,
                onJumpToDate = onJumpToDate,
                onItemAccess = onItemAccess,
                onCardMenuAction = onCardMenuAction,
                gridState = gridState,
                tagTranslations = tagTranslations,
                tagDisplayMode = tagDisplayMode,
                cardMarkers = cardMarkers,
            )
        }
    }

    if (showPanel) {
        SearchPanel(
            initial = state.filters,
            expanded = expanded,
            onApply = { filters ->
                showPanel = false
                onApplyFilters(filters)
            },
            onDismissRequest = { showPanel = false },
        )
    }
    if (showImportDialog) {
        QuickImportDialog(
            expanded = expanded,
            onConfirm = { json ->
                showImportDialog = false
                onImportQuickSearches(json)
            },
            onDismissRequest = { showImportDialog = false },
        )
    }
}

@Composable
private fun SearchFrame(
    expanded: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .then(if (expanded) Modifier.widthIn(max = FolioLayout.Tablet.ContentMaxWidth) else Modifier)
                .fillMaxWidth()
                .statusBarsPadding(),
            content = content,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SearchInputContent(
    state: SearchScreenState,
    compact: Boolean,
    expanded: Boolean,
    onQueryChange: (String) -> Unit,
    onSubmitSearch: (String?) -> Unit,
    onOpenPanel: () -> Unit,
    onApplyHistory: (SearchHistoryEntry) -> Unit,
    onBack: () -> Unit,
    onClearHistory: () -> Unit,
    onApplyQuickSearch: (QuickSearch) -> Unit,
    onOpenImport: () -> Unit,
) {
    val colors = FolioTheme.colors
    val pageMargin = if (compact) 20.dp else 28.dp
    SearchFrame(expanded = expanded) {
        FolioTopBar(
            title = stringResource(R.string.search_title),
            kicker = stringResource(R.string.search_kicker),
            titleStyle = if (expanded) FolioTypography.DisplayTablet else FolioTypography.Display,
            startPadding = pageMargin,
            navigation = {
                FolioIconButton(
                    icon = FolioIcons.Back,
                    contentDescription = stringResource(R.string.search_back),
                    onClick = onBack,
                    modifier = Modifier.testTag("search_back"),
                )
            },
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = pageMargin)
                .padding(top = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FolioSearchField(
                value = state.queryInput,
                onValueChange = onQueryChange,
                placeholder = stringResource(R.string.search_placeholder),
                onSubmit = { onSubmitSearch(null) },
                modifier = Modifier.weight(1f),
            )
            FilterButton(
                activeCount = state.activeFilterCount,
                onClick = onOpenPanel,
            )
            FolioIconButton(
                icon = FolioIcons.Search,
                contentDescription = stringResource(R.string.search_action),
                onClick = { onSubmitSearch(null) },
                style = FolioIconButtonStyle.Accent,
                modifier = Modifier.testTag("search_submit"),
            )
        }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = pageMargin)
                .padding(top = 12.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (state.quickImportMessage != null) {
                QuickImportMessageRow(message = state.quickImportMessage)
            }
            if (state.history.isNotEmpty()) {
                SearchSectionHeader(
                    title = stringResource(R.string.search_history_title),
                    actionLabel = stringResource(R.string.search_history_clear),
                    onAction = onClearHistory,
                    actionTag = "search_history_clear",
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    state.history.forEach { entry ->
                        FolioPill(
                            text = entry.keyword,
                            selected = false,
                            onClick = { onApplyHistory(entry) },
                            modifier = Modifier.testTag("search_history_${entry.queryKey.hashCode()}"),
                        )
                    }
                }
            }
            when (val suggestions = state.suggestions) {
                SuggestionsUiState.Idle -> Unit
                SuggestionsUiState.Loading -> {
                    SearchSectionHeader(title = stringResource(R.string.search_suggestions_title))
                    Text(
                        text = stringResource(R.string.gallery_load_more_loading),
                        style = FolioTypography.Meta,
                        color = colors.textTertiary,
                    )
                }
                is SuggestionsUiState.Content -> {
                    SearchSectionHeader(title = stringResource(R.string.search_suggestions_title))
                    Column(modifier = Modifier.fillMaxWidth()) {
                        suggestions.suggestions.forEach { suggestion ->
                            SuggestionRow(
                                suggestion = suggestion,
                                onClick = { onSubmitSearch(suggestion.fullTag) },
                            )
                        }
                    }
                }
            }
            SearchSectionHeader(
                title = stringResource(R.string.search_quick_title),
                actionLabel = stringResource(R.string.search_quick_import),
                onAction = onOpenImport,
                actionTag = "search_quick_import",
            )
            if (state.quickSearches.isEmpty()) {
                Text(
                    text = stringResource(R.string.search_quick_empty),
                    style = FolioTypography.Meta,
                    color = colors.textTertiary,
                )
            } else {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    state.quickSearches.forEach { preset ->
                        FolioPill(
                            text = preset.name,
                            selected = false,
                            onClick = { onApplyQuickSearch(preset) },
                            modifier = Modifier.testTag("quick_search_${preset.id}"),
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun SearchSectionHeader(
    title: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    actionTag: String? = null,
) {
    val colors = FolioTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = FolioTypography.Label,
            color = colors.textSecondary,
            modifier = Modifier.weight(1f),
        )
        if (actionLabel != null && onAction != null) {
            Text(
                text = actionLabel,
                style = FolioTypography.Label.copy(fontSize = 12.sp),
                color = colors.primary,
                modifier = Modifier
                    .clip(FolioShapes.Pill)
                    .clickable(role = Role.Button, onClick = onAction)
                    .padding(horizontal = 8.dp, vertical = 4.dp)
                    .then(if (actionTag != null) Modifier.testTag(actionTag) else Modifier),
            )
        }
    }
}

@Composable
internal fun SuggestionRow(
    suggestion: TagSuggestion,
    onClick: () -> Unit,
) {
    val colors = FolioTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(FolioShapes.Sm)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 10.dp)
            .testTag("search_suggestion_${suggestion.fullTag}"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (suggestion.namespace.isNotBlank()) {
            Text(
                text = "${suggestion.namespace}:",
                style = FolioTypography.Mono,
                color = colors.textTertiary,
            )
            Spacer(Modifier.size(2.dp))
        }
        Text(
            text = suggestion.tag,
            style = FolioTypography.Body,
            color = colors.text,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
internal fun FilterButton(
    activeCount: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    showBadge: Boolean = true,
) {
    val colors = FolioTheme.colors
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        FolioIconButton(
            icon = FolioIcons.Filter,
            contentDescription = stringResource(R.string.search_filter_button),
            onClick = onClick,
            style = FolioIconButtonStyle.Surface,
            modifier = Modifier.testTag("search_filter_button"),
        )
        if (showBadge && activeCount > 0) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = 4.dp, y = (-4).dp)
                    .defaultMinSize(minWidth = 17.dp)
                    .height(17.dp)
                    .clip(FolioShapes.Pill)
                    .background(colors.primary)
                    .padding(horizontal = 4.dp)
                    .semantics(mergeDescendants = true) {}
                    .testTag("search_filter_badge"),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = activeCount.coerceAtMost(99).toString(),
                    style = FolioTypography.Mono.copy(fontSize = 9.5.sp, lineHeight = 12.sp),
                    color = colors.onPrimary,
                    maxLines = 1,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SearchResultsContent(
    state: SearchScreenState,
    compact: Boolean,
    expanded: Boolean,
    onBack: () -> Unit,
    onEditQuery: () -> Unit,
    onOpenPanel: () -> Unit,
    onResetFilters: () -> Unit,
    onRefresh: () -> Unit,
    onRetry: () -> Unit,
    onRetryAppend: () -> Unit,
    onOpenGallery: (GallerySummary) -> Unit,
    onJumpToPage: (Int) -> Unit,
    onJumpToDate: (FolioDateJump) -> Unit,
    onItemAccess: (Int) -> Unit,
    onCardMenuAction: (GallerySummary, GalleryCardMenuAction) -> Unit,
    gridState: LazyStaggeredGridState,
    tagTranslations: TagTranslations = EmptyTagTranslations,
    tagDisplayMode: TagDisplayMode = TagDisplayMode.ENGLISH,
    cardMarkers: GalleryMarkers = GalleryMarkers(),
) {
    val colors = FolioTheme.colors
    val pageMargin = if (compact) 20.dp else 28.dp
    var showJumpActions by rememberSaveable { mutableStateOf(false) }
    var showJumpPage by rememberSaveable { mutableStateOf(false) }
    var showJumpDate by rememberSaveable { mutableStateOf(false) }
    val summaryLabels = searchSummaryLabels(state.filters, state.activeQuery?.dateJump)
    val hasActiveSummary = summaryLabels.isNotEmpty()
    val queryTitle = state.activeQuery?.keyword?.takeIf { it.isNotBlank() }
        ?: stringResource(R.string.search_results_summary_all)

    SearchFrame(expanded = expanded) {
        FolioTopBar(
            title = stringResource(R.string.search_results_title),
            kicker = stringResource(R.string.search_results_kicker),
            titleStyle = if (expanded) FolioTypography.DisplayTablet else FolioTypography.Display,
            startPadding = pageMargin,
            navigation = {
                FolioIconButton(
                    icon = FolioIcons.Back,
                    contentDescription = stringResource(R.string.search_back),
                    onClick = onBack,
                    modifier = Modifier.testTag("search_back"),
                )
            },
            actions = {
                FolioIconButton(
                    icon = FolioIcons.Jump,
                    contentDescription = stringResource(R.string.search_action_jump),
                    onClick = { showJumpActions = true },
                    modifier = Modifier.testTag("search_jump"),
                )
                FolioIconButton(
                    icon = FolioIcons.Refresh,
                    contentDescription = stringResource(R.string.gallery_refresh),
                    onClick = onRefresh,
                    modifier = Modifier.testTag("search_refresh"),
                )
            },
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = pageMargin)
                .padding(top = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(42.dp)
                    .clip(FolioShapes.Md)
                    .background(colors.card)
                    .hairlineBorder(colors.border, FolioShapes.Md)
                    .clickable(role = Role.Button, onClick = onEditQuery)
                    .padding(horizontal = 13.dp)
                    .testTag("search_query_bar"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(9.dp),
            ) {
                Icon(
                    imageVector = FolioIcons.Search,
                    contentDescription = null,
                    tint = colors.textTertiary,
                    modifier = Modifier.size(17.dp),
                )
                Text(
                    text = queryTitle,
                    style = FolioTypography.Body.copy(fontSize = 13.sp, lineHeight = 18.sp),
                    color = if (state.activeQuery?.keyword.isNullOrBlank()) colors.textTertiary else colors.text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            FilterButton(activeCount = state.activeFilterCount, onClick = onOpenPanel)
        }
        if (hasActiveSummary) {
            FlowRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = pageMargin)
                    .padding(top = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                summaryLabels.forEach { label -> SummaryChip(label) }
                Text(
                    text = stringResource(R.string.search_results_reset_filters),
                    style = FolioTypography.Label.copy(fontSize = 12.sp),
                    color = colors.primary,
                    modifier = Modifier
                        .clip(FolioShapes.Pill)
                        .clickable(role = Role.Button, onClick = onResetFilters)
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                        .testTag("search_reset_filters"),
                )
            }
        }
        FolioSectionHeader(
            title = queryTitle,
            trailing = state.headerCount?.let { stringResource(R.string.gallery_count_format, it) },
            modifier = Modifier
                .padding(start = pageMargin, end = pageMargin, top = 14.dp, bottom = 10.dp)
                .testTag("search_section_header"),
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        ) {
            if (state.refreshError != null) {
                RefreshErrorBanner(
                    error = state.refreshError,
                    onRetry = onRefresh,
                    modifier = Modifier.padding(start = pageMargin, end = pageMargin, bottom = 8.dp),
                )
            }
            PullToRefreshBox(
                isRefreshing = state.isRefreshing,
                onRefresh = onRefresh,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    when (val status = state.listStatus) {
                        GalleryListStatus.Loading -> GalleryContentSkeleton(compact = compact)
                    GalleryListStatus.Empty -> Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        FolioEmptyState(
                            icon = FolioIcons.Search,
                            title = stringResource(R.string.search_results_empty_title),
                            message = stringResource(R.string.search_results_empty_message),
                            actionLabel = stringResource(
                                if (hasActiveSummary) {
                                    R.string.search_results_reset_filters
                                } else {
                                    R.string.search_results_edit_query
                                },
                            ),
                            onAction = if (hasActiveSummary) onResetFilters else onEditQuery,
                            modifier = Modifier.testTag("search_empty"),
                        )
                    }
                    is GalleryListStatus.Error -> Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        FolioErrorState(
                            title = stringResource(status.error.errorTitleRes()),
                            message = stringResource(status.error.messageRes()),
                            retryLabel = stringResource(R.string.gallery_retry),
                            onRetry = onRetry,
                            modifier = Modifier.testTag("search_error"),
                        )
                    }
                    GalleryListStatus.Content -> GalleryWaterfallGrid(
                        state = GalleryScreenState(
                            items = state.items,
                            listStatus = state.listStatus,
                            appendStatus = state.appendStatus,
                        ),
                        compact = compact,
                        onOpenGallery = onOpenGallery,
                        onItemAccess = onItemAccess,
                        onCardMenuAction = onCardMenuAction,
                        gridState = gridState,
                        testTag = "search_grid",
                        tagTranslations = tagTranslations,
                        tagDisplayMode = tagDisplayMode,
                        cardMarkers = cardMarkers,
                    )
                }
                    if (state.listStatus == GalleryListStatus.Content &&
                        state.appendStatus != GalleryAppendStatus.Idle
                    ) {
                        GalleryAppendFooter(
                            status = state.appendStatus,
                            onRetry = onRetryAppend,
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = 12.dp),
                        )
                    }
                }
            }
        }
    }

    if (showJumpActions) {
        JumpActionsOverlay(
            expanded = expanded,
            onDismissRequest = { showJumpActions = false },
            onJumpPage = {
                showJumpActions = false
                showJumpPage = true
            },
            onJumpDate = {
                showJumpActions = false
                showJumpDate = true
            },
        )
    }
    if (showJumpPage) {
        FolioJumpPageDialog(
            onConfirm = { page ->
                showJumpPage = false
                onJumpToPage(page)
            },
            onDismissRequest = { showJumpPage = false },
            maxPage = state.totalPages,
            expanded = expanded,
        )
    }
    if (showJumpDate) {
        FolioDateJumpDialog(
            onConfirm = { jump ->
                showJumpDate = false
                onJumpToDate(jump)
            },
            onDismissRequest = { showJumpDate = false },
            expanded = expanded,
        )
    }
}

@Composable
internal fun SummaryChip(label: String) {
    val colors = FolioTheme.colors
    Box(
        modifier = Modifier
            .clip(FolioShapes.Sm)
            .background(colors.card2)
            .padding(horizontal = 8.dp, vertical = 5.dp),
    ) {
        Text(
            text = label,
            style = FolioTypography.Meta.copy(fontSize = 11.sp, lineHeight = 14.sp),
            color = colors.textSecondary,
            maxLines = 1,
        )
    }
}

@Composable
internal fun QuickImportMessageRow(message: QuickImportMessage) {
    val colors = FolioTheme.colors
    when (message) {
        is QuickImportMessage.Success -> Text(
            text = if (message.count > 0) {
                stringResource(R.string.search_quick_import_success, message.count)
            } else {
                stringResource(R.string.search_quick_import_empty)
            },
            style = FolioTypography.Meta,
            color = colors.pine,
            modifier = Modifier.testTag("search_import_message"),
        )
        is QuickImportMessage.Error -> Text(
            text = stringResource(message.error.messageRes()),
            style = FolioTypography.Meta,
            color = colors.rose,
            modifier = Modifier.testTag("search_import_message"),
        )
    }
}

@Composable
internal fun JumpActionsOverlay(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    onJumpPage: () -> Unit,
    onJumpDate: () -> Unit,
) {
    val colors = FolioTheme.colors
    val content: @Composable ColumnScope.() -> Unit = {
        Text(
            text = stringResource(R.string.search_jump_title),
            style = FolioTypography.Section,
            color = colors.text,
        )
        Spacer(Modifier.height(6.dp))
        FolioSettingRow(
            title = stringResource(R.string.search_jump_page),
            icon = FolioIcons.Jump,
            onClick = onJumpPage,
        )
        FolioSettingRow(
            title = stringResource(R.string.search_jump_date),
            icon = FolioIcons.Clock,
            onClick = onJumpDate,
            showDivider = false,
        )
    }
    if (expanded) {
        FolioDialog(onDismissRequest = onDismissRequest, content = content)
    } else {
        FolioSheet(onDismissRequest = onDismissRequest, content = content)
    }
}

@Composable
internal fun QuickImportDialog(
    expanded: Boolean,
    onConfirm: (String) -> Unit,
    onDismissRequest: () -> Unit,
) {
    val colors = FolioTheme.colors
    var json by rememberSaveable { mutableStateOf("") }
    var errorText by rememberSaveable { mutableStateOf<String?>(null) }
    val emptyMessage = stringResource(R.string.search_quick_import_error_empty)
    val content: @Composable ColumnScope.() -> Unit = {
        Text(
            text = stringResource(R.string.search_quick_import_title),
            style = FolioTypography.Section,
            color = colors.text,
        )
        Spacer(Modifier.height(12.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(140.dp)
                .clip(FolioShapes.Md)
                .background(colors.card)
                .hairlineBorder(
                    if (errorText != null) colors.rose else colors.border,
                    FolioShapes.Md,
                )
                .padding(horizontal = 13.dp, vertical = 10.dp),
            contentAlignment = Alignment.TopStart,
        ) {
            if (json.isEmpty()) {
                Text(
                    text = stringResource(R.string.search_quick_import_hint),
                    style = FolioTypography.Meta,
                    color = colors.textTertiary,
                )
            }
            BasicTextField(
                value = json,
                onValueChange = {
                    json = it
                    errorText = null
                },
                textStyle = FolioTypography.Meta.copy(color = colors.text),
                cursorBrush = SolidColor(colors.primary),
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("quick_import_input"),
            )
        }
        if (errorText != null) {
            Spacer(Modifier.height(6.dp))
            Text(
                text = errorText.orEmpty(),
                style = FolioTypography.Meta,
                color = colors.rose,
                modifier = Modifier.testTag("quick_import_error"),
            )
        }
        Spacer(Modifier.height(16.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
        ) {
            FolioButton(
                text = stringResource(R.string.search_cancel),
                onClick = onDismissRequest,
                variant = FolioButtonVariant.Tonal,
                modifier = Modifier.testTag("quick_import_cancel"),
            )
            FolioButton(
                text = stringResource(R.string.search_quick_import),
                onClick = {
                    if (json.isBlank()) {
                        errorText = emptyMessage
                    } else {
                        errorText = null
                        onConfirm(json)
                    }
                },
                modifier = Modifier.testTag("quick_import_confirm"),
            )
        }
    }
    if (expanded) {
        FolioDialog(onDismissRequest = onDismissRequest, content = content)
    } else {
        FolioSheet(onDismissRequest = onDismissRequest, content = content)
    }
}

@Composable
internal fun searchSummaryLabels(
    filters: SearchFilters,
    dateJump: String?,
): List<String> = buildList {
    if (filters.hiddenCategories.isNotEmpty()) {
        add(stringResource(R.string.search_filter_summary_hidden, filters.hiddenCategories.size))
    }
    if (filters.includeTags.isNotEmpty()) {
        add(stringResource(R.string.search_filter_summary_include, filters.includeTags.joinToString("、")))
    }
    if (filters.excludeTags.isNotEmpty()) {
        add(stringResource(R.string.search_filter_summary_exclude, filters.excludeTags.joinToString("、")))
    }
    if (filters.sort != SearchSortOption.DEFAULT) {
        add(stringResource(R.string.search_filter_summary_sort, stringResource(filters.sort.labelRes)))
    }
    if (filters.advanceFlags.isNotEmpty()) {
        add(stringResource(R.string.search_filter_summary_flags, filters.advanceFlags.size))
    }
    filters.minRating?.let { add(stringResource(R.string.search_filter_summary_rating, it)) }
    val from = filters.pageFrom
    val to = filters.pageTo
    if (from != null && to != null) {
        add(stringResource(R.string.search_filter_summary_pages_range, from, to))
    } else if (from != null) {
        add(stringResource(R.string.search_filter_summary_pages_from, from))
    } else if (to != null) {
        add(stringResource(R.string.search_filter_summary_pages_to, to))
    }
    if (!dateJump.isNullOrBlank()) {
        add(stringResource(R.string.search_filter_summary_date, dateJumpLabel(dateJump)))
    }
}

@Composable
private fun dateJumpLabel(param: String): String {
    val node = FolioDateJumpNode.entries.firstOrNull { it.param == param }
    if (node != null) return stringResource(node.labelRes)
    if (param.startsWith("seek=")) return param.removePrefix("seek=")
    return param
}
