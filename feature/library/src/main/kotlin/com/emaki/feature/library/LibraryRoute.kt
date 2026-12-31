package com.emaki.feature.library

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.emaki.domain.gallery.GallerySummary

@Composable
fun LibraryRoute(
    favoritesViewModel: FavoritesViewModel,
    historyViewModel: HistoryViewModel,
    bookmarksViewModel: BookmarksViewModel,
    onOpenGallery: (GallerySummary) -> Unit,
    onOpenDetail: (Long, String, String) -> Unit,
    onOpenReader: (Long, String, String, Int?) -> Unit,
    onOpenLogin: () -> Unit,
    modifier: Modifier = Modifier,
    initialTab: LibraryTab = LibraryTab.FAVORITES,
    compact: Boolean = true,
    expanded: Boolean = false,
) {
    val favoritesState by favoritesViewModel.uiState.collectAsStateWithLifecycle()
    val historyState by historyViewModel.uiState.collectAsStateWithLifecycle()
    val bookmarksState by bookmarksViewModel.uiState.collectAsStateWithLifecycle()
    var selectedTab by rememberSaveable(initialTab) { mutableStateOf(initialTab) }
    LaunchedEffect(Unit) {
        favoritesViewModel.start()
    }
    val favoritesActions = FavoritesActions(
        onSelectionToggle = favoritesViewModel::toggleSelectionMode,
        onExitSelection = favoritesViewModel::exitSelectionMode,
        onSelectFolder = favoritesViewModel::selectFolder,
        onKeywordChange = favoritesViewModel::onKeywordChange,
        onSearchSubmit = favoritesViewModel::submitSearch,
        onSearchClear = favoritesViewModel::clearSearch,
        onRefresh = favoritesViewModel::refresh,
        onLoadMore = favoritesViewModel::loadMore,
        onOpenGallery = onOpenGallery,
        onCardLongPress = favoritesViewModel::onCardLongPress,
        onToggleSelect = favoritesViewModel::toggleSelect,
        onSelectAll = favoritesViewModel::selectAll,
        onClearSelection = favoritesViewModel::clearSelection,
        onOpenMoveDialog = favoritesViewModel::openMoveDialog,
        onDismissMoveDialog = favoritesViewModel::dismissMoveDialog,
        onMoveToFolder = favoritesViewModel::moveToFolder,
        onOpenDeleteConfirm = favoritesViewModel::openDeleteConfirm,
        onDismissDeleteConfirm = favoritesViewModel::dismissDeleteConfirm,
        onConfirmDelete = favoritesViewModel::deleteSelected,
        onOpenMore = favoritesViewModel::openMore,
        onDismissMore = favoritesViewModel::dismissMore,
        onSelectOrder = favoritesViewModel::selectOrder,
        onOpenDateJump = favoritesViewModel::openDateJump,
        onConfirmDateJump = favoritesViewModel::confirmDateJump,
        onDismissDateJump = favoritesViewModel::dismissDateJump,
        onOpenCreateFolder = favoritesViewModel::openCreateFolder,
        onOpenCreateLocalFolder = favoritesViewModel::openCreateLocalFolder,
        onOpenFolderCreateMenu = favoritesViewModel::openFolderCreateMenu,
        onDismissFolderCreateMenu = favoritesViewModel::dismissFolderCreateMenu,
        onOpenRenameFolder = favoritesViewModel::openRenameFolder,
        onFolderNameChange = favoritesViewModel::onFolderNameChange,
        onSubmitFolderName = favoritesViewModel::submitFolderName,
        onDismissFolderDialog = favoritesViewModel::dismissFolderDialog,
        onDismissNotice = favoritesViewModel::dismissNotice,
        onOpenLogin = onOpenLogin,
    )
    val historyActions = HistoryActions(
        onKeywordChange = historyViewModel::onKeywordChange,
        onSearchSubmit = historyViewModel::submitSearch,
        onSearchClear = historyViewModel::clearSearch,
        onOpenMore = historyViewModel::openMore,
        onDismissMore = historyViewModel::dismissMore,
        onOpenDateJump = historyViewModel::openDateJump,
        onConfirmDateJump = historyViewModel::confirmDateJump,
        onDismissDateJump = historyViewModel::dismissDateJump,
        onClearDateFilter = historyViewModel::clearDateFilter,
        onOpenClearConfirm = historyViewModel::openClearConfirm,
        onDismissClearConfirm = historyViewModel::dismissClearConfirm,
        onConfirmClear = historyViewModel::confirmClear,
        onDismissNotice = historyViewModel::dismissNotice,
        onOpenDetail = { gid, token, title -> onOpenDetail(gid, token, title) },
        onContinueReading = { gid, token, title, readPage ->
            onOpenReader(gid, token, title, readPage.takeIf { it > 0 })
        },
    )
    val bookmarksActions = BookmarksActions(
        onOpenReader = { gid, token, title, page -> onOpenReader(gid, token, title, page) },
        onRemove = bookmarksViewModel::remove,
        onOpenClearConfirm = bookmarksViewModel::openClearConfirm,
        onDismissClearConfirm = bookmarksViewModel::dismissClearConfirm,
        onConfirmClear = bookmarksViewModel::confirmClear,
        onDismissNotice = bookmarksViewModel::dismissNotice,
    )
    LibraryScreen(
        selectedTab = selectedTab,
        counts = LibraryTabCounts(
            favorites = favoritesState.folders.sumOf { it.count },
            history = historyState.allCount,
            bookmarks = bookmarksState.items.size,
        ),
        favoritesState = favoritesState,
        favoritesActions = favoritesActions,
        historyState = historyState,
        historyActions = historyActions,
        bookmarksState = bookmarksState,
        bookmarksActions = bookmarksActions,
        onSelectTab = { tab ->
            if (tab != selectedTab) {
                if (selectedTab == LibraryTab.FAVORITES) {
                    favoritesViewModel.exitSelectionMode()
                }
                selectedTab = tab
            }
        },
        modifier = modifier,
        compact = compact,
        expanded = expanded,
    )
}
