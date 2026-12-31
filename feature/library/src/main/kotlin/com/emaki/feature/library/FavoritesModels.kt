package com.emaki.feature.library

import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import com.emaki.core.common.result.AppError
import com.emaki.domain.gallery.GallerySummary
import com.emaki.domain.library.Bookmark
import com.emaki.domain.library.FavoriteFolder
import com.emaki.domain.library.FavoriteFolderRules
import com.emaki.domain.library.FavoriteOrder
import com.emaki.domain.library.HistoryDateGroup
import java.time.LocalDate

enum class FolderDialogMode {
    CREATE,
    RENAME,
}

enum class FolderNameError {
    EMPTY,
    TOO_LONG,
    DUPLICATE,
}

data class FolderNameDialogState(
    val mode: FolderDialogMode,
    val folderIndex: Int,
    val name: String = "",
    val local: Boolean = false,
    val error: FolderNameError? = null,
    val serverError: AppError? = null,
    val submitting: Boolean = false,
)

sealed interface FavoritesNotice {
    data class Moved(val count: Int, val folderIndex: Int) : FavoritesNotice
    data class Removed(val count: Int) : FavoritesNotice
    data class Renamed(val mode: FolderDialogMode, val name: String) : FavoritesNotice
    data class ActionFailed(val error: AppError) : FavoritesNotice
    data object FolderSlotsFull : FavoritesNotice
    data object OfflineReadOnly : FavoritesNotice

    val isError: Boolean
        get() = this is ActionFailed || this is FolderSlotsFull || this is OfflineReadOnly
}

@Immutable
data class FavoritesUiState(
    val accountResolved: Boolean = false,
    val signedIn: Boolean = false,
    val folders: List<FavoriteFolder> = emptyList(),
    val selectedFolder: Int = 0,
    val order: FavoriteOrder = FavoriteOrder.FAVORITED,
    val keywordInput: String = "",
    val activeKeyword: String = "",
    val items: List<GallerySummary> = emptyList(),
    val mirrorItems: List<GallerySummary> = emptyList(),
    val initialLoading: Boolean = false,
    val isRefreshing: Boolean = false,
    val refreshError: AppError? = null,
    val showingSnapshot: Boolean = false,
    val snapshotReadOnly: Boolean = false,
    val hasMore: Boolean = false,
    val nextCursor: String? = null,
    val appendLoading: Boolean = false,
    val appendError: AppError? = null,
    val selectionMode: Boolean = false,
    val selectedGids: Set<Long> = emptySet(),
    val mutating: Boolean = false,
    val moreOpen: Boolean = false,
    val moveDialogOpen: Boolean = false,
    val deleteConfirmOpen: Boolean = false,
    val dateJumpOpen: Boolean = false,
    val folderDialog: FolderNameDialogState? = null,
    val folderCreateMenuOpen: Boolean = false,
    val notice: FavoritesNotice? = null,
) {
    /** Snapshot items are shown read-only after a failed refresh instead of stale or empty content. */
    val displayItems: List<GallerySummary>
        get() = when {
            showingSnapshot -> mirrorItems
            selectedFolderIsLocal && activeKeyword.isNotBlank() ->
                items.filter { it.matchesKeyword(activeKeyword) }
            else -> items
        }

    val selectedFolderIsLocal: Boolean
        get() = FavoriteFolderRules.isLocalKey(selectedFolder)

    val currentFolder: FavoriteFolder?
        get() = folders.firstOrNull { it.index == selectedFolder }

    val readOnly: Boolean
        get() = snapshotReadOnly

    val allSelected: Boolean
        get() = displayItems.isNotEmpty() && selectedGids.size >= displayItems.size
}

internal fun FavoritesUiState.clearForSignedOut(): FavoritesUiState = copy(
    accountResolved = true,
    signedIn = false,
    selectedFolder = 0,
    items = emptyList(),
    mirrorItems = emptyList(),
    initialLoading = false,
    isRefreshing = false,
    refreshError = null,
    showingSnapshot = false,
    snapshotReadOnly = false,
    hasMore = false,
    nextCursor = null,
    appendLoading = false,
    appendError = null,
    selectionMode = false,
    selectedGids = emptySet(),
    mutating = false,
    moreOpen = false,
    moveDialogOpen = false,
    deleteConfirmOpen = false,
    dateJumpOpen = false,
    folderDialog = null,
    folderCreateMenuOpen = false,
    notice = null,
    keywordInput = "",
    activeKeyword = "",
)

private fun GallerySummary.matchesKeyword(raw: String): Boolean {
    val keyword = raw.trim()
    if (keyword.isEmpty()) return true
    return title.contains(keyword, ignoreCase = true) ||
        uploader?.contains(keyword, ignoreCase = true) == true ||
        tags.any { it.contains(keyword, ignoreCase = true) }
}

data class FavoritesActions(
    val onSelectionToggle: () -> Unit = {},
    val onExitSelection: () -> Unit = {},
    val onSelectFolder: (Int) -> Unit = {},
    val onKeywordChange: (String) -> Unit = {},
    val onSearchSubmit: () -> Unit = {},
    val onSearchClear: () -> Unit = {},
    val onRefresh: () -> Unit = {},
    val onLoadMore: () -> Unit = {},
    val onOpenGallery: (GallerySummary) -> Unit = {},
    val onCardLongPress: (Long) -> Unit = {},
    val onToggleSelect: (Long) -> Unit = {},
    val onSelectAll: () -> Unit = {},
    val onClearSelection: () -> Unit = {},
    val onOpenMoveDialog: () -> Unit = {},
    val onDismissMoveDialog: () -> Unit = {},
    val onMoveToFolder: (Int) -> Unit = {},
    val onOpenDeleteConfirm: () -> Unit = {},
    val onDismissDeleteConfirm: () -> Unit = {},
    val onConfirmDelete: () -> Unit = {},
    val onOpenMore: () -> Unit = {},
    val onDismissMore: () -> Unit = {},
    val onSelectOrder: (FavoriteOrder) -> Unit = {},
    val onOpenDateJump: () -> Unit = {},
    val onConfirmDateJump: (String) -> Unit = {},
    val onDismissDateJump: () -> Unit = {},
    val onOpenCreateFolder: () -> Unit = {},
    val onOpenCreateLocalFolder: () -> Unit = {},
    val onOpenFolderCreateMenu: () -> Unit = {},
    val onDismissFolderCreateMenu: () -> Unit = {},
    val onOpenRenameFolder: () -> Unit = {},
    val onFolderNameChange: (String) -> Unit = {},
    val onSubmitFolderName: () -> Unit = {},
    val onDismissFolderDialog: () -> Unit = {},
    val onDismissNotice: () -> Unit = {},
    val onOpenLogin: () -> Unit = {},
)

@StringRes
internal fun AppError.messageRes(): Int = when (this) {
    is AppError.Network -> R.string.library_error_network
    AppError.Timeout -> R.string.library_error_timeout
    is AppError.Http -> R.string.library_error_http
    is AppError.RateLimited -> R.string.library_error_rate_limited
    is AppError.AuthRequired -> R.string.library_error_auth_required
    is AppError.SiteChallenge -> R.string.library_error_site_challenge
    is AppError.Parse -> R.string.library_error_parse
    is AppError.Decode -> R.string.library_error_decode
    is AppError.Storage -> R.string.library_error_storage
    AppError.Offline -> R.string.library_error_offline
    AppError.Cancelled -> R.string.library_error_cancelled
}

enum class LibraryTab {
    FAVORITES,
    HISTORY,
    BOOKMARKS,
}

data class LibraryTabCounts(
    val favorites: Int = 0,
    val history: Int = 0,
    val bookmarks: Int = 0,
)

sealed interface HistoryNotice {
    data object Cleared : HistoryNotice
    data class ActionFailed(val error: AppError) : HistoryNotice

    val isError: Boolean
        get() = this is ActionFailed
}

@Immutable
data class HistoryUiState(
    val groups: List<HistoryDateGroup> = emptyList(),
    val allCount: Int = 0,
    val keywordInput: String = "",
    val activeKeyword: String = "",
    val dateFilterStart: LocalDate? = null,
    val moreOpen: Boolean = false,
    val dateJumpOpen: Boolean = false,
    val clearConfirmOpen: Boolean = false,
    val clearing: Boolean = false,
    val notice: HistoryNotice? = null,
) {
    val activeFilter: Boolean
        get() = activeKeyword.isNotBlank() || dateFilterStart != null

    val hasEntries: Boolean
        get() = allCount > 0
}

data class HistoryActions(
    val onKeywordChange: (String) -> Unit = {},
    val onSearchSubmit: () -> Unit = {},
    val onSearchClear: () -> Unit = {},
    val onOpenMore: () -> Unit = {},
    val onDismissMore: () -> Unit = {},
    val onOpenDateJump: () -> Unit = {},
    val onConfirmDateJump: (String) -> Unit = {},
    val onDismissDateJump: () -> Unit = {},
    val onClearDateFilter: () -> Unit = {},
    val onOpenClearConfirm: () -> Unit = {},
    val onDismissClearConfirm: () -> Unit = {},
    val onConfirmClear: () -> Unit = {},
    val onDismissNotice: () -> Unit = {},
    val onOpenDetail: (Long, String, String) -> Unit = { _, _, _ -> },
    val onContinueReading: (Long, String, String, Int) -> Unit = { _, _, _, _ -> },
)

sealed interface BookmarksNotice {
    data object Removed : BookmarksNotice
    data object Cleared : BookmarksNotice
    data class ActionFailed(val error: AppError) : BookmarksNotice

    val isError: Boolean
        get() = this is ActionFailed
}

@Immutable
data class BookmarksUiState(
    val items: List<Bookmark> = emptyList(),
    val clearConfirmOpen: Boolean = false,
    val mutating: Boolean = false,
    val notice: BookmarksNotice? = null,
)

data class BookmarksActions(
    val onOpenReader: (Long, String, String, Int?) -> Unit = { _, _, _, _ -> },
    val onRemove: (Long, Int) -> Unit = { _, _ -> },
    val onOpenClearConfirm: () -> Unit = {},
    val onDismissClearConfirm: () -> Unit = {},
    val onConfirmClear: () -> Unit = {},
    val onDismissNotice: () -> Unit = {},
)
