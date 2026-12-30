package com.emaki.feature.library

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.emaki.core.designsystem.components.FolioIconButton
import com.emaki.core.designsystem.components.FolioSelectionBar
import com.emaki.core.designsystem.components.FolioTabItem
import com.emaki.core.designsystem.components.FolioTabs
import com.emaki.core.designsystem.components.FolioToastHost
import com.emaki.core.designsystem.components.FolioToastMessage
import com.emaki.core.designsystem.components.FolioToastPlacement
import com.emaki.core.designsystem.components.FolioTopBar
import com.emaki.core.designsystem.icons.FolioIcons
import com.emaki.core.designsystem.theme.FolioLayout
import com.emaki.core.designsystem.theme.FolioTheme
import com.emaki.core.designsystem.theme.FolioTypography

private val LibraryContentMaxWidth: Dp = 1200.dp

@Composable
fun LibraryScreen(
    selectedTab: LibraryTab,
    counts: LibraryTabCounts,
    favoritesState: FavoritesUiState,
    favoritesActions: FavoritesActions,
    historyState: HistoryUiState,
    historyActions: HistoryActions,
    bookmarksState: BookmarksUiState,
    bookmarksActions: BookmarksActions,
    onSelectTab: (LibraryTab) -> Unit,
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
            .testTag("library_screen"),
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxHeight()
                    .then(if (compact) Modifier else Modifier.widthIn(max = LibraryContentMaxWidth))
                    .fillMaxWidth()
                    .statusBarsPadding(),
            ) {
                when (selectedTab) {
                    LibraryTab.FAVORITES -> FavoritesHeader(
                        state = favoritesState,
                        actions = favoritesActions,
                        compact = compact,
                        pageMargin = pageMargin,
                    )
                    LibraryTab.HISTORY -> HistoryHeader(
                        state = historyState,
                        actions = historyActions,
                        compact = compact,
                        pageMargin = pageMargin,
                    )
                    LibraryTab.BOOKMARKS -> BookmarksHeader(
                        state = bookmarksState,
                        actions = bookmarksActions,
                        compact = compact,
                        pageMargin = pageMargin,
                    )
                }
                FolioTabs(
                    tabs = listOf(
                        FolioTabItem(
                            label = stringResource(R.string.favorites_title),
                            count = counts.favorites.toString(),
                            testTag = "library_tab_favorites",
                        ),
                        FolioTabItem(
                            label = stringResource(R.string.library_history_title),
                            count = counts.history.toString(),
                            testTag = "library_tab_history",
                        ),
                        FolioTabItem(
                            label = stringResource(R.string.library_bookmarks_title),
                            count = counts.bookmarks.toString(),
                            testTag = "library_tab_bookmarks",
                        ),
                    ),
                    selectedIndex = selectedTab.ordinal,
                    onSelect = { index -> onSelectTab(LibraryTab.entries[index]) },
                    horizontalPadding = pageMargin,
                    modifier = Modifier.testTag("library_tabs"),
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                ) {
                    when (selectedTab) {
                        LibraryTab.FAVORITES -> FavoritesTab(
                            state = favoritesState,
                            actions = favoritesActions,
                            compact = compact,
                            expanded = expanded,
                        )
                        LibraryTab.HISTORY -> HistoryTab(
                            state = historyState,
                            actions = historyActions,
                            compact = compact,
                            expanded = expanded,
                        )
                        LibraryTab.BOOKMARKS -> BookmarksTab(
                            state = bookmarksState,
                            actions = bookmarksActions,
                            compact = compact,
                            expanded = expanded,
                        )
                    }
                }
            }
        }
        val toast: FolioToastMessage?
        val onDismissToast: () -> Unit
        when (selectedTab) {
            LibraryTab.FAVORITES -> {
                toast = favoritesState.notice?.let { favoritesNoticeToastMessage(favoritesState, it) }
                onDismissToast = favoritesActions.onDismissNotice
            }
            LibraryTab.HISTORY -> {
                toast = historyState.notice?.let { historyNoticeToastMessage(it) }
                onDismissToast = historyActions.onDismissNotice
            }
            LibraryTab.BOOKMARKS -> {
                toast = bookmarksState.notice?.let { bookmarksNoticeToastMessage(it) }
                onDismissToast = bookmarksActions.onDismissNotice
            }
        }
        FolioToastHost(
            message = toast,
            placement = if (compact) FolioToastPlacement.TopCenter else FolioToastPlacement.TopEnd,
            onDismiss = onDismissToast,
        )
    }
}

@Composable
private fun FavoritesHeader(
    state: FavoritesUiState,
    actions: FavoritesActions,
    compact: Boolean,
    pageMargin: Dp,
) {
    val titleStyle = if (compact) FolioTypography.Display else FolioTypography.DisplayTablet
    if (state.signedIn && state.selectionMode && !compact) {
        FolioSelectionBar(
            selectedCount = state.selectedGids.size,
            actions = favoritesSelectionActions(state, actions),
            onSelectAll = actions.onSelectAll,
            onClearSelection = actions.onClearSelection,
            onExitSelection = actions.onExitSelection,
            allSelected = state.allSelected,
            modifier = Modifier.testTag("favorites_selection_bar"),
        )
    } else {
        FolioTopBar(
            title = stringResource(R.string.favorites_title),
            kicker = stringResource(R.string.favorites_kicker),
            titleStyle = titleStyle,
            startPadding = pageMargin,
            actions = {
                if (state.signedIn) {
                    FolioIconButton(
                        icon = FolioIcons.CheckSq,
                        contentDescription = stringResource(R.string.favorites_selection_toggle),
                        onClick = actions.onSelectionToggle,
                        enabled = !state.readOnly && state.displayItems.isNotEmpty() && !state.mutating,
                        modifier = Modifier.testTag("favorites_select"),
                    )
                    FolioIconButton(
                        icon = FolioIcons.More,
                        contentDescription = stringResource(R.string.favorites_more),
                        onClick = actions.onOpenMore,
                        enabled = !state.mutating,
                        modifier = Modifier.testTag("favorites_more"),
                    )
                }
            },
        )
    }
}

@Composable
private fun HistoryHeader(
    state: HistoryUiState,
    actions: HistoryActions,
    compact: Boolean,
    pageMargin: Dp,
) {
    val titleStyle = if (compact) FolioTypography.Display else FolioTypography.DisplayTablet
    FolioTopBar(
        title = stringResource(R.string.library_history_title),
        kicker = stringResource(R.string.library_history_kicker),
        titleStyle = titleStyle,
        startPadding = pageMargin,
        actions = {
            FolioIconButton(
                icon = FolioIcons.Trash,
                contentDescription = stringResource(R.string.library_history_clear_desc),
                onClick = actions.onOpenClearConfirm,
                enabled = state.allCount > 0 && !state.clearing,
                modifier = Modifier.testTag("history_clear"),
            )
            FolioIconButton(
                icon = FolioIcons.More,
                contentDescription = stringResource(R.string.library_history_more),
                onClick = actions.onOpenMore,
                enabled = !state.clearing,
                modifier = Modifier.testTag("history_more"),
            )
        },
    )
}

@Composable
private fun BookmarksHeader(
    state: BookmarksUiState,
    actions: BookmarksActions,
    compact: Boolean,
    pageMargin: Dp,
) {
    val titleStyle = if (compact) FolioTypography.Display else FolioTypography.DisplayTablet
    FolioTopBar(
        title = stringResource(R.string.library_bookmarks_title),
        kicker = stringResource(R.string.library_bookmarks_kicker),
        titleStyle = titleStyle,
        startPadding = pageMargin,
        actions = {
            FolioIconButton(
                icon = FolioIcons.Trash,
                contentDescription = stringResource(R.string.library_bookmarks_clear_desc),
                onClick = actions.onOpenClearConfirm,
                enabled = state.items.isNotEmpty() && !state.mutating,
                modifier = Modifier.testTag("bookmarks_clear"),
            )
        },
    )
}
