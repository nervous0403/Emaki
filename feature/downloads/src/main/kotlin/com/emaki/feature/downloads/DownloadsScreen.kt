package com.emaki.feature.downloads

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.emaki.core.designsystem.components.FolioEmptyState
import com.emaki.core.designsystem.components.FolioIconButton
import com.emaki.core.designsystem.components.FolioPill
import com.emaki.core.designsystem.components.FolioSearchField
import com.emaki.core.designsystem.components.FolioSelectionBar
import com.emaki.core.designsystem.components.FolioSelectionDock
import com.emaki.core.designsystem.components.FolioTabItem
import com.emaki.core.designsystem.components.FolioTabs
import com.emaki.core.designsystem.components.FolioToastHost
import com.emaki.core.designsystem.components.FolioToastPlacement
import com.emaki.core.designsystem.components.FolioTopBar
import com.emaki.core.designsystem.icons.FolioIcons
import com.emaki.core.designsystem.theme.FolioLayout
import com.emaki.core.designsystem.theme.FolioTheme
import com.emaki.core.designsystem.theme.FolioTypography
import com.emaki.core.designsystem.theme.HairlineBorder

@Composable
fun DownloadsScreen(
    state: DownloadsUiState,
    actions: DownloadsActions,
    modifier: Modifier = Modifier,
    compact: Boolean = true,
    expanded: Boolean = false,
) {
    val colors = FolioTheme.colors
    val pageMargin = if (compact) FolioLayout.Phone.PageMargin else FolioLayout.Tablet.PageMargin
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .testTag("downloads_screen"),
    ) {
        if (expanded) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding(),
            ) {
                if (state.selectionMode) {
                    FolioSelectionBar(
                        selectedCount = state.selectedTaskIds.size,
                        actions = downloadSelectionActions(state, actions),
                        onSelectAll = actions.onSelectAll,
                        onClearSelection = actions.onClearSelection,
                        onExitSelection = actions.onExitSelection,
                        allSelected = state.allSelected,
                        modifier = Modifier.testTag("downloads_selection_bar"),
                    )
                }
                BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    val listPaneWidth = minOf(FolioLayout.Tablet.ListPaneWidth, maxWidth * 0.42f)
                    Row(modifier = Modifier.fillMaxSize()) {
                        QueuePane(
                            state = state,
                            actions = actions,
                            compact = false,
                            expanded = true,
                            pageMargin = pageMargin,
                            modifier = Modifier
                                .width(listPaneWidth)
                                .fillMaxHeight(),
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .width(HairlineBorder.Width)
                                .background(colors.border),
                        )
                        DownloadDetailPane(
                            state = state,
                            actions = actions,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                        )
                    }
                }
            }
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding(),
                contentAlignment = Alignment.TopCenter,
            ) {
                val holder = rememberSaveableStateHolder()
                val openedDetail = state.openedDetailEntry()
                if (openedDetail != null) {
                    holder.SaveableStateProvider("download_detail_${openedDetail.task.id}") {
                        DownloadDetailPane(
                            state = state,
                            actions = actions,
                            entry = openedDetail,
                            compact = compact,
                            modifier = Modifier
                                .fillMaxHeight()
                                .then(if (compact) Modifier else Modifier.widthIn(max = 840.dp))
                                .fillMaxWidth(),
                        )
                    }
                } else {
                    holder.SaveableStateProvider("download_queue") {
                        Column(
                            modifier = Modifier
                                .fillMaxHeight()
                                .then(if (compact) Modifier else Modifier.widthIn(max = 840.dp))
                                .fillMaxWidth(),
                        ) {
                            QueuePane(
                                state = state,
                                actions = actions,
                                compact = compact,
                                expanded = false,
                                pageMargin = pageMargin,
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth(),
                            )
                        }
                    }
                }
            }
        }
        if (state.selectionMode && !expanded) {
            FolioSelectionDock(
                selectedCount = state.selectedTaskIds.size,
                actions = downloadSelectionActions(state, actions),
                onSelectAll = actions.onSelectAll,
                onClearSelection = actions.onClearSelection,
                allSelected = state.allSelected,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(start = 14.dp, end = 14.dp, bottom = 20.dp)
                    .testTag("downloads_selection_dock"),
            )
        }
        val toast = state.notice?.let { downloadsNoticeToastMessage(it) }
        FolioToastHost(
            message = toast,
            placement = if (compact) FolioToastPlacement.TopCenter else FolioToastPlacement.TopEnd,
            onDismiss = actions.onDismissNotice,
        )
    }
    DownloadsOverlays(state = state, actions = actions, expanded = expanded)
}

@Composable
private fun QueuePane(
    state: DownloadsUiState,
    actions: DownloadsActions,
    compact: Boolean,
    expanded: Boolean,
    pageMargin: Dp,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        if (state.selectionMode && expanded) {
            // The expanded selection context bar replaces the header above this pane.
        } else if (state.selectionMode) {
            DownloadsSelectionHeader(state, actions, pageMargin)
        } else {
            DownloadsTopBar(state, actions, compact, pageMargin)
        }
        if (!state.selectionMode) {
            DownloadStatsRow(state = state, pageMargin = pageMargin)
            FolioTabs(
                tabs = listOf(
                    FolioTabItem(
                        label = stringResource(R.string.downloads_tab_all),
                        count = (state.tabCounts[DownloadStatusTab.ALL] ?: 0).toString(),
                        testTag = "downloads_tab_all",
                    ),
                    FolioTabItem(
                        label = stringResource(R.string.downloads_tab_active),
                        count = (state.tabCounts[DownloadStatusTab.ACTIVE] ?: 0).toString(),
                        testTag = "downloads_tab_active",
                    ),
                    FolioTabItem(
                        label = stringResource(R.string.downloads_tab_completed),
                        count = (state.tabCounts[DownloadStatusTab.COMPLETED] ?: 0).toString(),
                        testTag = "downloads_tab_completed",
                    ),
                    FolioTabItem(
                        label = stringResource(R.string.downloads_tab_failed),
                        count = (state.tabCounts[DownloadStatusTab.FAILED] ?: 0).toString(),
                        testTag = "downloads_tab_failed",
                    ),
                ),
                selectedIndex = state.selectedTab.ordinal,
                onSelect = { index -> actions.onSelectTab(DownloadStatusTab.entries[index]) },
                horizontalPadding = pageMargin,
                modifier = Modifier.testTag("downloads_tabs"),
            )
            DownloadLabelChipBar(
                state = state,
                actions = actions,
                pageMargin = pageMargin,
            )
            FolioSearchField(
                value = state.keywordInput,
                onValueChange = actions.onKeywordChange,
                placeholder = stringResource(R.string.downloads_search_placeholder),
                onSubmit = actions.onSearchSubmit,
                trailing = if (state.keywordInput.isNotEmpty() || state.activeKeyword.isNotEmpty()) {
                    {
                        FolioIconButton(
                            icon = FolioIcons.Close,
                            contentDescription = stringResource(R.string.downloads_search_clear),
                            onClick = actions.onSearchClear,
                            modifier = Modifier.testTag("downloads_search_clear"),
                        )
                    }
                } else {
                    null
                },
                modifier = Modifier
                    .padding(start = pageMargin, end = pageMargin, top = 8.dp)
                    .testTag("downloads_search_field"),
                inputModifier = Modifier.testTag("downloads_search_input"),
            )
        }
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            DownloadsBody(
                state = state,
                actions = actions,
                pageMargin = pageMargin,
                expanded = expanded,
            )
        }
    }
}

@Composable
private fun DownloadsTopBar(
    state: DownloadsUiState,
    actions: DownloadsActions,
    compact: Boolean,
    pageMargin: Dp,
) {
    FolioTopBar(
        title = stringResource(R.string.downloads_title),
        kicker = stringResource(R.string.downloads_kicker),
        titleStyle = if (compact) FolioTypography.Display else FolioTypography.DisplayTablet,
        startPadding = pageMargin,
        actions = {
            FolioIconButton(
                icon = FolioIcons.Sort,
                contentDescription = stringResource(R.string.downloads_sort),
                onClick = actions.onOpenSort,
                enabled = !state.mutating,
                modifier = Modifier.testTag("downloads_sort"),
            )
            FolioIconButton(
                icon = FolioIcons.More,
                contentDescription = stringResource(R.string.downloads_more),
                onClick = actions.onOpenMore,
                enabled = !state.mutating,
                modifier = Modifier.testTag("downloads_more"),
            )
        },
    )
}

@Composable
private fun DownloadsSelectionHeader(
    state: DownloadsUiState,
    actions: DownloadsActions,
    pageMargin: Dp,
) {
    FolioTopBar(
        title = stringResource(R.string.downloads_selected_count, state.selectedTaskIds.size),
        kicker = stringResource(R.string.downloads_selection_kicker),
        titleStyle = FolioTypography.Title,
        startPadding = pageMargin,
        showDrawerMenu = false,
        actions = {
            FolioPill(
                text = stringResource(R.string.downloads_select_all),
                selected = state.allSelected,
                onClick = if (state.allSelected) actions.onClearSelection else actions.onSelectAll,
                modifier = Modifier.testTag("downloads_selection_select_all"),
            )
            FolioIconButton(
                icon = FolioIcons.Close,
                contentDescription = stringResource(R.string.downloads_selection_exit),
                onClick = actions.onExitSelection,
                modifier = Modifier.testTag("downloads_selection_close"),
            )
        },
    )
}

@Composable
private fun DownloadsBody(
    state: DownloadsUiState,
    actions: DownloadsActions,
    pageMargin: Dp,
    expanded: Boolean,
) {
    when {
        !state.hasTasks -> Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
        ) {
            FolioEmptyState(
                icon = FolioIcons.Download,
                title = stringResource(R.string.downloads_empty_title),
                message = stringResource(R.string.downloads_empty_message),
                modifier = Modifier.testTag("downloads_empty"),
            )
        }
        state.entries.isEmpty() -> Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
        ) {
            DownloadsFilterEmpty(state = state, actions = actions)
        }
        else -> LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .testTag("downloads_list"),
            contentPadding = PaddingValues(
                start = pageMargin,
                end = pageMargin,
                top = 12.dp,
                bottom = if (state.selectionMode && !expanded) 128.dp else 20.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(9.dp),
        ) {
            items(
                items = state.entries,
                key = { it.task.id },
            ) { entry ->
                DownloadTaskCard(
                    entry = entry,
                    selectionMode = state.selectionMode,
                    selected = entry.task.id in state.selectedTaskIds,
                    onClick = actions.onTaskClick,
                    onLongPress = actions.onTaskLongPress,
                    onActionClick = actions.onTaskActionClick,
                )
            }
        }
    }
}

@Composable
private fun DownloadsFilterEmpty(
    state: DownloadsUiState,
    actions: DownloadsActions,
) {
    val keywordActive = state.activeKeyword.isNotBlank()
    val titleRes = when {
        keywordActive -> R.string.downloads_search_empty_title
        state.selectedTab == DownloadStatusTab.ACTIVE -> R.string.downloads_tab_empty_active
        state.selectedTab == DownloadStatusTab.COMPLETED -> R.string.downloads_tab_empty_completed
        state.selectedTab == DownloadStatusTab.FAILED -> R.string.downloads_tab_empty_failed
        else -> R.string.downloads_filter_empty_title
    }
    val messageRes = if (keywordActive) {
        R.string.downloads_search_empty_message
    } else {
        R.string.downloads_filter_empty_message
    }
    val actionLabel: String?
    val onAction: (() -> Unit)?
    val tag: String
    when {
        keywordActive -> {
            actionLabel = stringResource(R.string.downloads_search_clear)
            onAction = actions.onSearchClear
            tag = "downloads_search_empty"
        }
        state.selectedLabelId != null || state.selectedTab != DownloadStatusTab.ALL -> {
            actionLabel = stringResource(R.string.downloads_reset_filter)
            onAction = {
                actions.onSelectLabel(null)
                actions.onSelectTab(DownloadStatusTab.ALL)
            }
            tag = "downloads_filter_empty"
        }
        else -> {
            actionLabel = null
            onAction = null
            tag = "downloads_filter_empty"
        }
    }
    FolioEmptyState(
        icon = if (keywordActive) FolioIcons.Search else FolioIcons.Download,
        title = stringResource(titleRes),
        message = stringResource(messageRes),
        actionLabel = actionLabel,
        onAction = onAction,
        modifier = Modifier.testTag(tag),
    )
}
