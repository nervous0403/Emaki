package com.emaki.feature.gallery

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.lazy.staggeredgrid.itemsIndexed
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.emaki.core.common.result.AppError
import com.emaki.core.designsystem.components.FolioButton
import com.emaki.core.designsystem.components.FolioButtonVariant
import com.emaki.core.designsystem.components.FolioDateJumpDialog
import com.emaki.core.designsystem.components.FolioDrawerMenuButton
import com.emaki.core.designsystem.components.FolioEmptyState
import com.emaki.core.designsystem.components.FolioErrorState
import com.emaki.core.designsystem.components.FolioFab
import com.emaki.core.designsystem.components.FolioGalleryCoverCard
import com.emaki.core.designsystem.components.FolioGalleryWaterfall
import com.emaki.core.designsystem.components.FolioIconButton
import com.emaki.core.designsystem.components.FolioIconButtonStyle
import com.emaki.core.designsystem.components.FolioJumpPageDialog
import com.emaki.core.designsystem.components.FolioPill
import com.emaki.core.designsystem.components.FolioSearchField
import com.emaki.core.designsystem.components.FolioSectionHeader
import com.emaki.core.designsystem.components.FolioTopBar
import com.emaki.core.designsystem.components.LocalDrawerMenuAction
import com.emaki.core.designsystem.components.FolioSkeletonBlock
import com.emaki.core.designsystem.icons.FolioIcons
import com.emaki.core.designsystem.theme.FolioShapes
import com.emaki.core.designsystem.theme.FolioTheme
import com.emaki.core.designsystem.theme.FolioTypography
import com.emaki.core.designsystem.theme.hairlineBorder
import com.emaki.domain.gallery.GalleryMarkers
import com.emaki.domain.gallery.GallerySummary
import com.emaki.domain.settings.TagDisplayMode
import com.emaki.domain.search.QuickSearch
import com.emaki.domain.search.SearchHistoryEntry
import com.emaki.domain.tag.EmptyTagTranslations
import com.emaki.domain.tag.TagTranslations
import kotlinx.coroutines.launch

@Composable
fun GalleryScreen(
    state: GalleryScreenState,
    onRefresh: () -> Unit,
    onRetry: () -> Unit,
    onRetryAppend: () -> Unit,
    onOpenGallery: (GallerySummary) -> Unit,
    onJumpToPage: (Int) -> Unit,
    modifier: Modifier = Modifier,
    onCardMenuAction: (GallerySummary, GalleryCardMenuAction) -> Unit = { _, _ -> },
    onItemAccess: (Int) -> Unit = {},
    compact: Boolean = true,
    expanded: Boolean = false,
    gridState: LazyStaggeredGridState = rememberLazyStaggeredGridState(),
    searchState: SearchScreenState = SearchScreenState(),
    searchActions: GallerySearchActions = GallerySearchActions(),
    searchGridState: LazyStaggeredGridState = rememberLazyStaggeredGridState(),
    onSearchItemAccess: (Int) -> Unit = {},
    tagTranslations: TagTranslations = EmptyTagTranslations,
    tagDisplayMode: TagDisplayMode = TagDisplayMode.ENGLISH,
    cardMarkers: GalleryMarkers = GalleryMarkers(),
) {
    val colors = FolioTheme.colors
    val scope = rememberCoroutineScope()
    var showJumpDialog by rememberSaveable { mutableStateOf(false) }
    var showFilterPanel by rememberSaveable { mutableStateOf(false) }
    var showQuickImport by rememberSaveable { mutableStateOf(false) }
    var showSearchJumpActions by rememberSaveable { mutableStateOf(false) }
    var showSearchJumpPage by rememberSaveable { mutableStateOf(false) }
    var showSearchJumpDate by rememberSaveable { mutableStateOf(false) }
    var quickActionsExpanded by rememberSaveable { mutableStateOf(false) }
    var searchFocused by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    val searchActive = searchState.phase == SearchPhase.RESULTS
    val searchHorizontalPadding = if (compact) 20.dp else 28.dp
    // Compact drawer shells carry the gallery masthead (kicker + title with fused menu); the
    // wide-short fallback keeps the menu glyph in the search row to save vertical space.
    val drawerMasthead = compact && LocalDrawerMenuAction.current != null
    val submitSearch: (String?) -> Unit = { keyword ->
        focusManager.clearFocus()
        searchFocused = false
        searchActions.onSubmitSearch(keyword)
    }
    val exitSearch: () -> Unit = {
        focusManager.clearFocus()
        searchFocused = false
        searchActions.onExitSearch()
    }
    val gridScrolling = if (searchActive) searchGridState.isScrollInProgress else gridState.isScrollInProgress
    LaunchedEffect(gridScrolling) {
        if (gridScrolling) quickActionsExpanded = false
    }
    LaunchedEffect(searchActive) {
        quickActionsExpanded = false
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding(),
        ) {
            if (drawerMasthead) {
                FolioTopBar(
                    title = stringResource(R.string.gallery_title),
                    kicker = stringResource(R.string.gallery_kicker),
                )
            }
            GallerySearchBar(
                query = searchState.queryInput,
                onQueryChange = searchActions.onQueryChange,
                onSubmit = { submitSearch(null) },
                onClear = exitSearch,
                showClear = searchActive || searchState.queryInput.isNotEmpty(),
                activeFilterCount = searchState.activeFilterCount,
                onOpenFilters = {
                    focusManager.clearFocus()
                    searchFocused = false
                    showFilterPanel = true
                },
                onFocusChanged = { searchFocused = it },
                horizontalPadding = searchHorizontalPadding,
                showDrawerMenu = !compact,
                topPadding = if (drawerMasthead) 2.dp else 10.dp,
            )
            if (searchActive) {
                GallerySearchResultsHeader(
                    state = searchState,
                    horizontalPadding = searchHorizontalPadding,
                    onResetFilters = searchActions.onResetFilters,
                    onExitSearch = exitSearch,
                    onOpenJump = { showSearchJumpActions = true },
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                ) {
                    GallerySearchResultsContent(
                        state = searchState,
                        compact = compact,
                        onRefresh = searchActions.onRefresh,
                        onRetry = searchActions.onRetry,
                        onRetryAppend = searchActions.onRetryAppend,
                        onResetFilters = searchActions.onResetFilters,
                        onExitSearch = exitSearch,
                        onOpenGallery = onOpenGallery,
                        onCardMenuAction = onCardMenuAction,
                        onItemAccess = onSearchItemAccess,
                        gridState = searchGridState,
                        tagTranslations = tagTranslations,
                        tagDisplayMode = tagDisplayMode,
                        onTagSearch = { query -> submitSearch(query) },
                        cardMarkers = cardMarkers,
                    )
                }
            } else {
                val helperVisible = searchFocused && hasSearchHelperContent(searchState)
                if (helperVisible) {
                    GallerySearchHelper(
                        state = searchState,
                        horizontalPadding = searchHorizontalPadding,
                        onSubmitSearch = submitSearch,
                        onApplyHistory = searchActions.onApplyHistory,
                        onClearHistory = searchActions.onClearHistory,
                        onApplyQuickSearch = searchActions.onApplyQuickSearch,
                        onOpenImport = { showQuickImport = true },
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .then(if (helperVisible) Modifier.clearFocusOnPress(focusManager) else Modifier),
                ) {
                    GalleryFeedContent(
                        state = state,
                        compact = compact,
                        onRefresh = onRefresh,
                        onRetry = onRetry,
                        onRetryAppend = onRetryAppend,
                        onOpenGallery = onOpenGallery,
                        onItemAccess = onItemAccess,
                        onCardMenuAction = onCardMenuAction,
                        gridState = gridState,
                        tagTranslations = tagTranslations,
                        tagDisplayMode = tagDisplayMode,
                        onTagSearch = { query -> submitSearch(query) },
                        cardMarkers = cardMarkers,
                    )
                }
            }
        }
        val activeHasContent = if (searchActive) {
            searchState.listStatus == GalleryListStatus.Content
        } else {
            state.listStatus == GalleryListStatus.Content
        }
        GalleryQuickActionsFab(
            expanded = quickActionsExpanded,
            onToggle = { quickActionsExpanded = !quickActionsExpanded },
            actions = buildList {
                if (activeHasContent) {
                    add(
                        QuickAction(
                            icon = FolioIcons.ArrowUp,
                            label = stringResource(R.string.gallery_action_top),
                            testTag = "gallery_quick_top",
                            onClick = {
                                quickActionsExpanded = false
                                scope.launch {
                                    if (searchActive) {
                                        searchGridState.animateScrollToItem(0)
                                    } else {
                                        gridState.animateScrollToItem(0)
                                    }
                                }
                            },
                        ),
                    )
                }
                add(
                    QuickAction(
                        icon = FolioIcons.Refresh,
                        label = stringResource(R.string.gallery_action_refresh),
                        testTag = "gallery_quick_refresh",
                        onClick = {
                            quickActionsExpanded = false
                            if (searchActive) searchActions.onRefresh() else onRefresh()
                        },
                    ),
                )
                add(
                    QuickAction(
                        icon = FolioIcons.Jump,
                        label = stringResource(
                            if (searchActive) R.string.search_action_jump else R.string.gallery_action_jump,
                        ),
                        testTag = "gallery_quick_jump",
                        onClick = {
                            quickActionsExpanded = false
                            if (searchActive) showSearchJumpActions = true else showJumpDialog = true
                        },
                    ),
                )
            },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(20.dp),
        )
    }

    if (showJumpDialog) {
        FolioJumpPageDialog(
            onConfirm = { page ->
                showJumpDialog = false
                onJumpToPage(page)
            },
            onDismissRequest = { showJumpDialog = false },
            maxPage = state.totalPages,
            expanded = expanded,
        )
    }
    if (showFilterPanel) {
        SearchPanel(
            initial = searchState.filters,
            expanded = expanded,
            onApply = { filters ->
                showFilterPanel = false
                searchActions.onApplyFilters(filters)
            },
            onDismissRequest = { showFilterPanel = false },
        )
    }
    if (showQuickImport) {
        QuickImportDialog(
            expanded = expanded,
            onConfirm = { json ->
                showQuickImport = false
                searchActions.onImportQuickSearches(json)
            },
            onDismissRequest = { showQuickImport = false },
        )
    }
    if (showSearchJumpActions) {
        JumpActionsOverlay(
            expanded = expanded,
            onDismissRequest = { showSearchJumpActions = false },
            onJumpPage = {
                showSearchJumpActions = false
                showSearchJumpPage = true
            },
            onJumpDate = {
                showSearchJumpActions = false
                showSearchJumpDate = true
            },
        )
    }
    if (showSearchJumpPage) {
        FolioJumpPageDialog(
            onConfirm = { page ->
                showSearchJumpPage = false
                searchActions.onJumpToPage(page)
            },
            onDismissRequest = { showSearchJumpPage = false },
            maxPage = searchState.totalPages,
            expanded = expanded,
        )
    }
    if (showSearchJumpDate) {
        FolioDateJumpDialog(
            onConfirm = { jump ->
                showSearchJumpDate = false
                searchActions.onJumpToDate(jump)
            },
            onDismissRequest = { showSearchJumpDate = false },
            expanded = expanded,
        )
    }
}

private data class QuickAction(
    val icon: ImageVector,
    val label: String,
    val testTag: String,
    val onClick: () -> Unit,
)

@Composable
private fun GalleryQuickActionsFab(
    expanded: Boolean,
    onToggle: () -> Unit,
    actions: List<QuickAction>,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (expanded) {
            actions.forEach { action ->
                FolioButton(
                    text = action.label,
                    onClick = action.onClick,
                    variant = FolioButtonVariant.Tonal,
                    icon = action.icon,
                    modifier = Modifier.testTag(action.testTag),
                )
            }
        }
        FolioFab(
            contentDescription = stringResource(
                if (expanded) R.string.gallery_fab_collapse else R.string.gallery_fab_menu,
            ),
            icon = if (expanded) FolioIcons.Close else FolioIcons.Sliders,
            onClick = onToggle,
            modifier = Modifier.testTag("gallery_fab"),
        )
    }
}

@Composable
private fun GallerySearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onClear: () -> Unit,
    showClear: Boolean,
    activeFilterCount: Int,
    onOpenFilters: () -> Unit,
    onFocusChanged: (Boolean) -> Unit,
    horizontalPadding: Dp,
    showDrawerMenu: Boolean,
    topPadding: Dp,
) {
    val drawerMenu = if (showDrawerMenu) LocalDrawerMenuAction.current else null
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalPadding)
            .padding(top = topPadding)
            .testTag("gallery_search"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (drawerMenu != null) {
            FolioDrawerMenuButton(
                onClick = drawerMenu,
                modifier = Modifier.testTag("nav_drawer_open"),
            )
        }
        FolioSearchField(
            value = query,
            onValueChange = onQueryChange,
            placeholder = stringResource(R.string.gallery_search_placeholder),
            onSubmit = onSubmit,
            modifier = Modifier.weight(1f),
            inputModifier = Modifier
                .onFocusChanged { onFocusChanged(it.isFocused) }
                .testTag("gallery_search_input"),
            onClear = if (showClear) onClear else null,
            clearContentDescription = stringResource(R.string.gallery_search_clear),
        )
        FilterButton(
            activeCount = activeFilterCount,
            onClick = onOpenFilters,
            showBadge = false,
        )
        FolioIconButton(
            icon = FolioIcons.Search,
            contentDescription = stringResource(R.string.search_action),
            onClick = onSubmit,
            style = FolioIconButtonStyle.Accent,
            modifier = Modifier.testTag("search_submit"),
        )
    }
}

private fun hasSearchHelperContent(state: SearchScreenState): Boolean =
    state.suggestions is SuggestionsUiState.Content ||
        state.suggestions == SuggestionsUiState.Loading ||
        state.history.isNotEmpty() ||
        state.quickSearches.isNotEmpty() ||
        state.quickImportMessage != null

private fun Modifier.clearFocusOnPress(focusManager: FocusManager): Modifier =
    pointerInput(focusManager) {
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent()
                if (event.type == PointerEventType.Press) {
                    focusManager.clearFocus()
                }
            }
        }
    }

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GallerySearchHelper(
    state: SearchScreenState,
    horizontalPadding: Dp,
    onSubmitSearch: (String?) -> Unit,
    onApplyHistory: (SearchHistoryEntry) -> Unit,
    onClearHistory: () -> Unit,
    onApplyQuickSearch: (QuickSearch) -> Unit,
    onOpenImport: () -> Unit,
) {
    val colors = FolioTheme.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalPadding)
            .padding(top = 10.dp)
            .clip(FolioShapes.Md)
            .background(colors.card)
            .hairlineBorder(colors.border, FolioShapes.Md)
            .heightIn(max = 300.dp)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .testTag("gallery_search_helper"),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        state.quickImportMessage?.let { message -> QuickImportMessageRow(message) }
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GallerySearchResultsHeader(
    state: SearchScreenState,
    horizontalPadding: Dp,
    onResetFilters: () -> Unit,
    onExitSearch: () -> Unit,
    onOpenJump: () -> Unit,
) {
    val colors = FolioTheme.colors
    val summaryLabels = searchSummaryLabels(state.filters, state.activeQuery?.dateJump)
    val hasActiveSummary = summaryLabels.isNotEmpty()
    val queryTitle = state.activeQuery?.keyword?.takeIf { it.isNotBlank() }
        ?: stringResource(R.string.search_results_summary_all)
    if (hasActiveSummary) {
        FlowRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = horizontalPadding)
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
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = horizontalPadding, end = horizontalPadding, top = 12.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        FolioSectionHeader(
            title = queryTitle,
            trailing = state.headerCount?.let { stringResource(R.string.gallery_count_format, it) },
            modifier = Modifier
                .weight(1f)
                .testTag("search_section_header"),
        )
        Text(
            text = stringResource(R.string.gallery_search_exit),
            style = FolioTypography.Label.copy(fontSize = 12.sp),
            color = colors.primary,
            modifier = Modifier
                .clip(FolioShapes.Pill)
                .clickable(role = Role.Button, onClick = onExitSearch)
                .padding(horizontal = 8.dp, vertical = 8.dp)
                .testTag("search_exit"),
        )
        FolioIconButton(
            icon = FolioIcons.Jump,
            contentDescription = stringResource(R.string.search_action_jump),
            onClick = onOpenJump,
            modifier = Modifier.testTag("search_jump"),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GallerySearchResultsContent(
    state: SearchScreenState,
    compact: Boolean,
    onRefresh: () -> Unit,
    onRetry: () -> Unit,
    onRetryAppend: () -> Unit,
    onResetFilters: () -> Unit,
    onExitSearch: () -> Unit,
    onOpenGallery: (GallerySummary) -> Unit,
    onCardMenuAction: (GallerySummary, GalleryCardMenuAction) -> Unit,
    onItemAccess: (Int) -> Unit,
    gridState: LazyStaggeredGridState,
    tagTranslations: TagTranslations,
    tagDisplayMode: TagDisplayMode,
    onTagSearch: (String) -> Unit,
    cardMarkers: GalleryMarkers,
) {
    val pageMargin = if (compact) 20.dp else 28.dp
    val hasActiveSummary = searchSummaryLabels(state.filters, state.activeQuery?.dateJump).isNotEmpty()
    val resultsState = GalleryScreenState(
        items = state.items,
        listStatus = state.listStatus,
        appendStatus = state.appendStatus,
    )
    Column(modifier = Modifier.fillMaxSize()) {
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
                            onAction = if (hasActiveSummary) onResetFilters else onExitSearch,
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
                        state = resultsState,
                        compact = compact,
                        onOpenGallery = onOpenGallery,
                        onItemAccess = onItemAccess,
                        onCardMenuAction = onCardMenuAction,
                        gridState = gridState,
                        testTag = "search_grid",
                        tagTranslations = tagTranslations,
                        tagDisplayMode = tagDisplayMode,
                        onTagSearch = onTagSearch,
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GalleryFeedContent(
    state: GalleryScreenState,
    compact: Boolean,
    onRefresh: () -> Unit,
    onRetry: () -> Unit,
    onRetryAppend: () -> Unit,
    onOpenGallery: (GallerySummary) -> Unit,
    onItemAccess: (Int) -> Unit,
    onCardMenuAction: (GallerySummary, GalleryCardMenuAction) -> Unit,
    gridState: LazyStaggeredGridState,
    tagTranslations: TagTranslations,
    tagDisplayMode: TagDisplayMode,
    onTagSearch: (String) -> Unit,
    cardMarkers: GalleryMarkers,
) {
    val pageMargin = if (compact) 20.dp else 28.dp
    Column(modifier = Modifier.fillMaxSize()) {
        if (state.refreshError != null) {
            RefreshErrorBanner(
                error = state.refreshError,
                onRetry = onRefresh,
                modifier = Modifier.padding(start = pageMargin, end = pageMargin, top = 8.dp, bottom = 8.dp),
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
                            icon = FolioIcons.Image,
                            title = stringResource(R.string.gallery_empty_title),
                            message = stringResource(R.string.gallery_empty_message),
                            actionLabel = stringResource(R.string.gallery_refresh),
                            onAction = onRefresh,
                            modifier = Modifier.testTag("gallery_empty"),
                        )
                    }
                    is GalleryListStatus.Error -> Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        FolioErrorState(
                            title = stringResource(R.string.gallery_error_title),
                            message = stringResource(status.error.messageRes()),
                            retryLabel = stringResource(R.string.gallery_retry),
                            onRetry = onRetry,
                            modifier = Modifier.testTag("gallery_error"),
                        )
                    }
                    GalleryListStatus.Content -> GalleryWaterfallGrid(
                        state = state,
                        compact = compact,
                        onOpenGallery = onOpenGallery,
                        onItemAccess = onItemAccess,
                        onCardMenuAction = onCardMenuAction,
                        gridState = gridState,
                        testTag = "gallery_grid",
                        tagTranslations = tagTranslations,
                        tagDisplayMode = tagDisplayMode,
                        onTagSearch = onTagSearch,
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

@Composable
internal fun GalleryWaterfallGrid(
    state: GalleryScreenState,
    compact: Boolean,
    onOpenGallery: (GallerySummary) -> Unit,
    onItemAccess: (Int) -> Unit,
    onCardMenuAction: (GallerySummary, GalleryCardMenuAction) -> Unit,
    gridState: LazyStaggeredGridState,
    testTag: String,
    tagTranslations: TagTranslations = EmptyTagTranslations,
    tagDisplayMode: TagDisplayMode = TagDisplayMode.ENGLISH,
    onTagSearch: (String) -> Unit = {},
    cardMarkers: GalleryMarkers = GalleryMarkers(),
) {
    val pageMargin = if (compact) 20.dp else 28.dp
    FolioGalleryWaterfall(
        compact = compact,
        state = gridState,
        modifier = Modifier
            .fillMaxSize()
            .testTag(testTag),
        contentPadding = PaddingValues(
            start = pageMargin,
            end = pageMargin,
            top = 4.dp,
            bottom = 96.dp,
        ),
    ) {
        itemsIndexed(
            items = state.items,
            key = { _, item -> item.gid },
            contentType = { _, _ -> "gallery_card" },
        ) { index, summary ->
            onItemAccess(index)
            GalleryCardItem(
                summary = summary,
                selected = false,
                onClick = { onOpenGallery(summary) },
                onMenuAction = onCardMenuAction,
                tagTranslations = tagTranslations,
                tagDisplayMode = tagDisplayMode,
                onTagSearch = onTagSearch,
                cardMarkers = cardMarkers,
            )
        }
    }
}

@Composable
internal fun GalleryCardItem(
    summary: GallerySummary,
    selected: Boolean,
    onClick: () -> Unit,
    onMenuAction: ((GallerySummary, GalleryCardMenuAction) -> Unit)? = null,
    tagTranslations: TagTranslations = EmptyTagTranslations,
    tagDisplayMode: TagDisplayMode = TagDisplayMode.ENGLISH,
    onTagSearch: (String) -> Unit = {},
    cardMarkers: GalleryMarkers = GalleryMarkers(),
) {
    val data = summary.toCardData(cardMarkers)
    val haptic = LocalHapticFeedback.current
    var menuOpen by remember { mutableStateOf(false) }
    Box {
        FolioGalleryCoverCard(
            data = data,
            thumbUrl = summary.thumbUrl,
            thumbWidth = summary.thumbWidth,
            thumbHeight = summary.thumbHeight,
            onClick = onClick,
            cardModifier = Modifier.testTag("gallery_card_${summary.gid}"),
            selected = selected,
            onLongClick = onMenuAction?.let {
                {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    menuOpen = true
                }
            },
            coverModifier = Modifier.testTag("gallery_cover_${summary.gid}"),
        )
        if (onMenuAction != null) {
            GalleryCardContextMenu(
                expanded = menuOpen,
                target = GalleryCardMenuTarget(
                    gid = summary.gid,
                    token = summary.token,
                    title = summary.title,
                ),
                tagTranslations = tagTranslations,
                tagDisplayMode = tagDisplayMode,
                previewTags = summary.tags,
                onTagClick = { rawTag ->
                    val query = searchQueryFromPreviewTag(rawTag)
                    if (query.isNotEmpty()) onTagSearch(query)
                },
                onDismissRequest = { menuOpen = false },
                onAction = { action -> onMenuAction(summary, action) },
            )
        }
    }
}

@Composable
internal fun GalleryContentSkeleton(
    compact: Boolean,
) {
    val pageMargin = if (compact) 20.dp else 28.dp
    FolioGalleryWaterfall(
        compact = compact,
        modifier = Modifier
            .fillMaxSize()
            .testTag("gallery_skeleton"),
        contentPadding = PaddingValues(start = pageMargin, end = pageMargin, top = 4.dp, bottom = 24.dp),
        userScrollEnabled = false,
    ) {
        items(count = if (compact) 6 else 8) { index ->
            GalleryCardSkeleton(coverAspectRatio = SKELETON_ASPECT_RATIOS[index % SKELETON_ASPECT_RATIOS.size])
        }
    }
}

private val SKELETON_ASPECT_RATIOS = listOf(3f / 4f, 1f, 4f / 3f, 2f / 3f, 6f / 5f)

@Composable
internal fun GalleryCardSkeleton(coverAspectRatio: Float = DEFAULT_THUMB_ASPECT_RATIO) {
    Column(modifier = Modifier.fillMaxWidth()) {
        FolioSkeletonBlock(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(coverAspectRatio),
            shape = FolioShapes.Md,
        )
        Spacer(Modifier.height(9.dp))
        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            FolioSkeletonBlock(modifier = Modifier.fillMaxWidth().height(14.dp), shape = FolioShapes.Xs)
            FolioSkeletonBlock(modifier = Modifier.fillMaxWidth(0.62f).height(14.dp), shape = FolioShapes.Xs)
            FolioSkeletonBlock(modifier = Modifier.size(96.dp, 12.dp), shape = FolioShapes.Xs)
            FolioSkeletonBlock(modifier = Modifier.size(72.dp, 16.dp), shape = FolioShapes.Xs)
        }
    }
}

@Composable
internal fun GalleryAppendFooter(
    status: GalleryAppendStatus,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (status == GalleryAppendStatus.Idle) return
    val colors = FolioTheme.colors
    Box(
        modifier = modifier
            .clip(FolioShapes.Md)
            .background(colors.surface)
            .hairlineBorder(colors.border, FolioShapes.Md)
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .testTag("gallery_append_footer"),
        contentAlignment = Alignment.Center,
    ) {
        when (status) {
            GalleryAppendStatus.Loading -> Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(14.dp),
                    strokeWidth = 2.dp,
                    color = colors.primary,
                )
                Text(
                    text = stringResource(R.string.gallery_load_more_loading),
                    style = FolioTypography.Meta,
                    color = colors.textTertiary,
                )
            }
            is GalleryAppendStatus.Error -> Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = stringResource(R.string.gallery_load_more_error),
                    style = FolioTypography.Meta,
                    color = colors.rose,
                )
                Text(
                    text = stringResource(status.error.messageRes()),
                    style = FolioTypography.Meta,
                    color = colors.textTertiary,
                )
                Spacer(Modifier.height(4.dp))
                FolioButton(
                    text = stringResource(R.string.gallery_retry),
                    onClick = onRetry,
                    variant = FolioButtonVariant.Tonal,
                    modifier = Modifier.testTag("gallery_append_retry"),
                )
            }
            GalleryAppendStatus.Idle -> Unit
        }
    }
}

@Composable
internal fun RefreshErrorBanner(
    error: AppError,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = FolioTheme.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(FolioShapes.Md)
            .background(colors.roseSoft)
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .testTag("gallery_refresh_error"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            imageVector = FolioIcons.Info,
            contentDescription = null,
            tint = colors.rose,
            modifier = Modifier.size(16.dp),
        )
        Text(
            text = stringResource(R.string.gallery_refresh_failed, stringResource(error.messageRes())),
            style = FolioTypography.Meta,
            color = colors.text,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = stringResource(R.string.gallery_retry),
            style = FolioTypography.Label,
            color = colors.primary,
            modifier = Modifier
                .clip(FolioShapes.Pill)
                .clickable(role = Role.Button, onClick = onRetry)
                .padding(horizontal = 8.dp, vertical = 4.dp)
                .testTag("gallery_refresh_retry"),
        )
    }
}
