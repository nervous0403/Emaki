package com.emaki.feature.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.emaki.core.common.result.AppError
import com.emaki.core.common.result.AppResult
import com.emaki.domain.account.AccountInfo
import com.emaki.domain.account.AccountRepository
import com.emaki.domain.account.AccountStatus
import com.emaki.domain.library.FavoriteFolderRules
import com.emaki.domain.library.FavoriteOrder
import com.emaki.domain.library.FavoritesPage
import com.emaki.domain.library.FavoritesRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class FavoritesViewModel @Inject constructor(
    private val favoritesRepository: FavoritesRepository,
    private val accountRepository: AccountRepository,
) : ViewModel() {
    private val _uiState = MutableStateFlow(FavoritesUiState())
    val uiState: StateFlow<FavoritesUiState> = _uiState.asStateFlow()

    private var started = false
    private var requestSeq = 0L
    private var contentLoaded = false
    private var loadingFirst = false
    private var mirrorFolder = -1

    init {
        viewModelScope.launch {
            accountRepository.accountInfo.collect(::applyAccountInfo)
        }
        viewModelScope.launch {
            favoritesRepository.observeFolders().collect { folders ->
                _uiState.update { it.copy(folders = folders) }
            }
        }
        viewModelScope.launch {
            _uiState
                .map { it.selectedFolder }
                .distinctUntilChanged()
                .flatMapLatest { folder ->
                    val limit = if (FavoriteFolderRules.isLocalKey(folder)) LOCAL_FOLDER_LIMIT else MIRROR_LIMIT
                    favoritesRepository.observeFavorites(folder, limit).map { folder to it }
                }
                .collect { (folder, mirror) ->
                    mirrorFolder = folder
                    _uiState.update { state ->
                        if (state.selectedFolder != folder) return@update state
                        if (FavoriteFolderRules.isLocalKey(folder)) {
                            state.copy(
                                items = mirror,
                                mirrorItems = mirror,
                                initialLoading = false,
                                isRefreshing = false,
                                refreshError = null,
                                appendLoading = false,
                                appendError = null,
                            )
                        } else {
                            state.copy(mirrorItems = mirror)
                        }
                    }
                }
        }
    }

    /** Called once when the destination becomes active; loads the first page for signed-in users. */
    fun start() {
        if (started) return
        started = true
        loadIfNeeded()
    }

    private fun applyAccountInfo(info: AccountInfo) {
        val signedIn = info.status == AccountStatus.SIGNED_IN ||
            info.status == AccountStatus.EXHENTAI_FORBIDDEN ||
            (info.status == AccountStatus.UNKNOWN && info.hasStoredCookies)
        val state = _uiState.value
        val wasSignedIn = state.signedIn
        if (state.accountResolved && wasSignedIn == signedIn) return
        if (!signedIn) {
            requestSeq += 1
            contentLoaded = false
            loadingFirst = false
            _uiState.update { it.clearForSignedOut() }
            return
        }
        _uiState.update { it.copy(accountResolved = true, signedIn = true, refreshError = null) }
        if (!wasSignedIn) {
            contentLoaded = false
            loadIfNeeded()
        }
    }

    private fun loadIfNeeded() {
        val state = _uiState.value
        if (!started || !state.signedIn) return
        if (contentLoaded || loadingFirst) return
        loadFirstPage(clearContent = false)
    }

    fun refresh() {
        val state = _uiState.value
        _uiState.update { it.copy(moreOpen = false, dateJumpOpen = false, folderCreateMenuOpen = false) }
        if (!state.signedIn || state.selectedFolderIsLocal) return
        loadFirstPage(clearContent = false)
    }

    fun selectFolder(index: Int) {
        val state = _uiState.value
        if (!state.signedIn || !FavoriteFolderRules.isSelectableKey(index)) return
        if (index == state.selectedFolder) return
        contentLoaded = false
        val local = FavoriteFolderRules.isLocalKey(index)
        if (local) {
            requestSeq += 1
            loadingFirst = false
        }
        _uiState.update {
            it.copy(
                selectedFolder = index,
                keywordInput = "",
                activeKeyword = "",
                items = emptyList(),
                mirrorItems = emptyList(),
                showingSnapshot = false,
                snapshotReadOnly = false,
                refreshError = null,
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
                initialLoading = true,
                isRefreshing = false,
            )
        }
        if (local) return
        loadFirstPage(clearContent = true)
    }

    fun onKeywordChange(value: String) {
        _uiState.update { it.copy(keywordInput = value.take(MAX_KEYWORD_LENGTH)) }
    }

    fun submitSearch() {
        val state = _uiState.value
        if (!state.signedIn) return
        val keyword = state.keywordInput.trim()
        _uiState.update { it.copy(activeKeyword = keyword, moreOpen = false) }
        if (state.selectedFolderIsLocal) return
        contentLoaded = false
        loadFirstPage(clearContent = true)
    }

    fun clearSearch() {
        val state = _uiState.value
        if (!state.signedIn) return
        if (state.activeKeyword.isEmpty() && state.keywordInput.isEmpty()) return
        _uiState.update { it.copy(keywordInput = "", activeKeyword = "", moreOpen = false) }
        if (state.selectedFolderIsLocal) return
        contentLoaded = false
        loadFirstPage(clearContent = true)
    }

    fun selectOrder(order: FavoriteOrder) {
        val state = _uiState.value
        if (!state.signedIn) return
        _uiState.update { it.copy(order = order, moreOpen = false) }
        if (state.selectedFolderIsLocal || state.order == order) return
        contentLoaded = false
        loadFirstPage(clearContent = true)
    }

    fun confirmDateJump(param: String) {
        val state = _uiState.value
        _uiState.update { it.copy(dateJumpOpen = false) }
        if (!state.signedIn || state.selectedFolderIsLocal) return
        loadFirstPage(clearContent = false, dateJump = param)
    }

    fun dismissDateJump() {
        _uiState.update { it.copy(dateJumpOpen = false) }
    }

    private fun loadFirstPage(clearContent: Boolean, dateJump: String? = null) {
        val state = _uiState.value
        if (!state.signedIn || state.selectedFolderIsLocal) return
        val seq = ++requestSeq
        loadingFirst = true
        val hasContent = !clearContent && state.items.isNotEmpty() && !state.showingSnapshot
        _uiState.update { current ->
            current.copy(
                initialLoading = !hasContent,
                isRefreshing = hasContent,
                refreshError = null,
                appendLoading = false,
                appendError = null,
                moreOpen = false,
                dateJumpOpen = false,
                selectionMode = false,
                selectedGids = emptySet(),
                moveDialogOpen = false,
                deleteConfirmOpen = false,
                folderDialog = null,
                items = if (clearContent) emptyList() else current.items,
                mirrorItems = if (clearContent) emptyList() else current.mirrorItems,
                showingSnapshot = if (clearContent) false else current.showingSnapshot,
                snapshotReadOnly = if (clearContent) false else current.snapshotReadOnly,
                hasMore = if (clearContent) false else current.hasMore,
                nextCursor = if (clearContent) null else current.nextCursor,
            )
        }
        val folder = _uiState.value.selectedFolder
        val order = _uiState.value.order
        val keyword = _uiState.value.activeKeyword.trim().takeIf { it.isNotEmpty() }
        viewModelScope.launch {
            val result = favoritesRepository.refreshFavorites(
                folderIndex = folder,
                order = order,
                keyword = keyword,
                nextCursor = null,
                dateJump = dateJump,
            )
            if (seq != requestSeq) return@launch
            loadingFirst = false
            when (result) {
                is AppResult.Success -> applyFirstPage(result.value, folder, order)
                is AppResult.Failure -> applyFirstPageFailure(result.error)
            }
        }
    }

    private fun applyFirstPage(page: FavoritesPage, requestedFolder: Int, requestedOrder: FavoriteOrder) {
        contentLoaded = true
        _uiState.update { state ->
            state.copy(
                selectedFolder = page.selectedFolder ?: requestedFolder,
                order = page.order ?: requestedOrder,
                items = page.galleries,
                initialLoading = false,
                isRefreshing = false,
                refreshError = null,
                showingSnapshot = false,
                snapshotReadOnly = false,
                hasMore = page.nextCursor != null,
                nextCursor = page.nextCursor,
                appendLoading = false,
                appendError = null,
            )
        }
    }

    private fun applyFirstPageFailure(error: AppError) {
        if (error is AppError.AuthRequired) {
            requestSeq += 1
            contentLoaded = false
            loadingFirst = false
            _uiState.update { it.clearForSignedOut() }
            return
        }
        _uiState.update { state ->
            val hasExisting = state.items.isNotEmpty()
            val fallbackMirror = mirrorFolder == state.selectedFolder && state.mirrorItems.isNotEmpty()
            when {
                hasExisting -> state.copy(
                    initialLoading = false,
                    isRefreshing = false,
                    refreshError = error,
                    showingSnapshot = false,
                    snapshotReadOnly = false,
                )
                fallbackMirror -> state.copy(
                    initialLoading = false,
                    isRefreshing = false,
                    refreshError = error,
                    showingSnapshot = true,
                    snapshotReadOnly = true,
                    selectionMode = false,
                    selectedGids = emptySet(),
                    hasMore = false,
                    nextCursor = null,
                )
                else -> state.copy(
                    initialLoading = false,
                    isRefreshing = false,
                    refreshError = error,
                    showingSnapshot = false,
                    snapshotReadOnly = false,
                )
            }
        }
    }

    fun loadMore() {
        val state = _uiState.value
        if (!state.signedIn || state.readOnly || state.selectedFolderIsLocal) return
        if (state.appendLoading || state.isRefreshing || state.initialLoading) return
        val cursor = state.nextCursor ?: return
        if (!state.hasMore) return
        val seq = requestSeq
        val folder = state.selectedFolder
        val order = state.order
        val keyword = state.activeKeyword.trim().takeIf { it.isNotEmpty() }
        _uiState.update { it.copy(appendLoading = true, appendError = null) }
        viewModelScope.launch {
            val result = favoritesRepository.refreshFavorites(
                folderIndex = folder,
                order = order,
                keyword = keyword,
                nextCursor = cursor,
            )
            if (seq != requestSeq) return@launch
            when (result) {
                is AppResult.Success -> {
                    val page = result.value
                    _uiState.update { current ->
                        val seen = current.items.map { it.gid to it.token }.toHashSet()
                        val appended = page.galleries.filter { seen.add(it.gid to it.token) }
                        current.copy(
                            items = current.items + appended,
                            nextCursor = page.nextCursor,
                            hasMore = page.nextCursor != null,
                            appendLoading = false,
                            appendError = null,
                        )
                    }
                }
                is AppResult.Failure -> {
                    if (result.error is AppError.AuthRequired) {
                        requestSeq += 1
                        contentLoaded = false
                        loadingFirst = false
                        _uiState.update { it.copy(appendLoading = false, appendError = null).clearForSignedOut() }
                    } else {
                        _uiState.update { it.copy(appendLoading = false, appendError = result.error) }
                    }
                }
            }
        }
    }

    fun toggleSelectionMode() {
        val state = _uiState.value
        if (!state.signedIn) return
        if (state.readOnly) {
            _uiState.update { it.copy(notice = FavoritesNotice.OfflineReadOnly) }
            return
        }
        if (state.selectionMode) {
            _uiState.update { it.copy(selectionMode = false, selectedGids = emptySet()) }
        } else {
            if (state.displayItems.isEmpty()) return
            _uiState.update { it.copy(selectionMode = true, selectedGids = emptySet(), moreOpen = false) }
        }
    }

    fun exitSelectionMode() {
        _uiState.update { it.copy(selectionMode = false, selectedGids = emptySet()) }
    }

    fun onCardLongPress(gid: Long) {
        val state = _uiState.value
        if (!state.signedIn || state.readOnly || state.mutating) return
        if (state.displayItems.none { it.gid == gid }) return
        _uiState.update {
            it.copy(
                selectionMode = true,
                selectedGids = it.selectedGids + gid,
                moreOpen = false,
            )
        }
    }

    fun toggleSelect(gid: Long) {
        val state = _uiState.value
        if (!state.selectionMode || state.readOnly || state.mutating) return
        if (state.displayItems.none { it.gid == gid }) return
        _uiState.update { current ->
            val next = if (gid in current.selectedGids) {
                current.selectedGids - gid
            } else {
                current.selectedGids + gid
            }
            current.copy(selectedGids = next)
        }
    }

    fun selectAll() {
        val state = _uiState.value
        if (!state.selectionMode || state.readOnly) return
        _uiState.update { it.copy(selectedGids = it.displayItems.map { item -> item.gid }.toSet()) }
    }

    fun clearSelection() {
        if (!_uiState.value.selectionMode) return
        _uiState.update { it.copy(selectedGids = emptySet()) }
    }

    fun openMoveDialog() {
        val state = _uiState.value
        if (!state.selectionMode || state.selectedGids.isEmpty() || state.mutating) return
        if (state.readOnly) {
            _uiState.update { it.copy(notice = FavoritesNotice.OfflineReadOnly) }
            return
        }
        _uiState.update { it.copy(moveDialogOpen = true) }
    }

    fun dismissMoveDialog() {
        if (_uiState.value.mutating) return
        _uiState.update { it.copy(moveDialogOpen = false) }
    }

    fun openDeleteConfirm() {
        val state = _uiState.value
        if (!state.selectionMode || state.selectedGids.isEmpty() || state.mutating) return
        if (state.readOnly) {
            _uiState.update { it.copy(notice = FavoritesNotice.OfflineReadOnly) }
            return
        }
        _uiState.update { it.copy(deleteConfirmOpen = true) }
    }

    fun dismissDeleteConfirm() {
        if (_uiState.value.mutating) return
        _uiState.update { it.copy(deleteConfirmOpen = false) }
    }

    fun moveToFolder(targetFolder: Int) {
        val state = _uiState.value
        if (state.mutating) return
        if (state.selectedFolderIsLocal) {
            if (!FavoriteFolderRules.isLocalKey(targetFolder)) return
        } else if (targetFolder !in 0 until FavoriteFolderRules.SLOT_COUNT) {
            return
        }
        val gids = state.selectedGids.toList()
        if (!state.signedIn || gids.isEmpty()) return
        if (state.readOnly) {
            _uiState.update { it.copy(notice = FavoritesNotice.OfflineReadOnly) }
            return
        }
        val seq = requestSeq
        val folder = state.selectedFolder
        val localSelected = state.selectedFolderIsLocal
        _uiState.update { it.copy(mutating = true, moveDialogOpen = false, deleteConfirmOpen = false) }
        viewModelScope.launch {
            val result = if (localSelected) {
                favoritesRepository.modifyLocalFavorites(gids = gids, targetFolder = targetFolder)
            } else {
                favoritesRepository.modifyFavorites(
                    folderIndex = folder,
                    gids = gids,
                    targetFolder = targetFolder,
                )
            }
            if (seq != requestSeq) {
                _uiState.update { it.copy(mutating = false) }
                return@launch
            }
            when (result) {
                is AppResult.Success -> _uiState.update { current ->
                    current.copy(
                        mutating = false,
                        items = if (targetFolder == folder) {
                            current.items
                        } else {
                            current.items.filterNot { it.gid in gids }
                        },
                        selectionMode = false,
                        selectedGids = emptySet(),
                        notice = FavoritesNotice.Moved(gids.size, targetFolder),
                    )
                }
                is AppResult.Failure -> handleMutationFailure(result.error)
            }
        }
    }

    fun deleteSelected() {
        val state = _uiState.value
        if (state.mutating || !state.signedIn) return
        val gids = state.selectedGids.toList()
        if (gids.isEmpty()) return
        if (state.readOnly) {
            _uiState.update { it.copy(notice = FavoritesNotice.OfflineReadOnly) }
            return
        }
        val seq = requestSeq
        val folder = state.selectedFolder
        val localSelected = state.selectedFolderIsLocal
        _uiState.update { it.copy(mutating = true, deleteConfirmOpen = false, moveDialogOpen = false) }
        viewModelScope.launch {
            val result = if (localSelected) {
                favoritesRepository.modifyLocalFavorites(gids = gids, targetFolder = null)
            } else {
                favoritesRepository.modifyFavorites(
                    folderIndex = folder,
                    gids = gids,
                    targetFolder = null,
                )
            }
            if (seq != requestSeq) {
                _uiState.update { it.copy(mutating = false) }
                return@launch
            }
            when (result) {
                is AppResult.Success -> _uiState.update { current ->
                    current.copy(
                        mutating = false,
                        items = current.items.filterNot { it.gid in gids },
                        selectionMode = false,
                        selectedGids = emptySet(),
                        notice = FavoritesNotice.Removed(gids.size),
                    )
                }
                is AppResult.Failure -> handleMutationFailure(result.error)
            }
        }
    }

    private fun handleMutationFailure(error: AppError) {
        if (error is AppError.AuthRequired) {
            requestSeq += 1
            contentLoaded = false
            loadingFirst = false
            _uiState.update { it.copy(mutating = false).clearForSignedOut() }
            return
        }
        _uiState.update { it.copy(mutating = false, notice = FavoritesNotice.ActionFailed(error)) }
    }

    fun openMore() {
        if (!_uiState.value.signedIn) return
        _uiState.update { it.copy(moreOpen = true) }
    }

    fun dismissMore() {
        _uiState.update { it.copy(moreOpen = false) }
    }

    fun openDateJump() {
        if (!_uiState.value.signedIn) return
        _uiState.update { it.copy(moreOpen = false, dateJumpOpen = true) }
    }

    fun openRenameFolder() {
        val state = _uiState.value
        if (!state.signedIn) return
        if (state.readOnly && !state.selectedFolderIsLocal) {
            _uiState.update { it.copy(moreOpen = false, notice = FavoritesNotice.OfflineReadOnly) }
            return
        }
        val currentName = state.folders.firstOrNull { it.index == state.selectedFolder }?.name.orEmpty()
        _uiState.update {
            it.copy(
                moreOpen = false,
                folderDialog = FolderNameDialogState(
                    mode = FolderDialogMode.RENAME,
                    folderIndex = state.selectedFolder,
                    name = currentName,
                    local = state.selectedFolderIsLocal,
                ),
            )
        }
    }

    fun openCreateFolder() {
        val state = _uiState.value
        if (!state.signedIn) return
        if (state.readOnly) {
            _uiState.update {
                it.copy(
                    moreOpen = false,
                    folderCreateMenuOpen = false,
                    notice = FavoritesNotice.OfflineReadOnly,
                )
            }
            return
        }
        val folders = state.folders.filterNot { it.isLocal }
        val candidateIndex = if (folders.isNotEmpty()) {
            (
                folders.filter { it.count == 0 && it.index != 0 }.minByOrNull { it.index }
                    ?: folders.firstOrNull { it.count == 0 }
                )?.index
        } else {
            (1 until FavoriteFolderRules.SLOT_COUNT).firstOrNull { it != state.selectedFolder }
        }
        if (candidateIndex == null) {
            _uiState.update {
                it.copy(moreOpen = false, folderCreateMenuOpen = false, notice = FavoritesNotice.FolderSlotsFull)
            }
            return
        }
        _uiState.update {
            it.copy(
                moreOpen = false,
                folderCreateMenuOpen = false,
                folderDialog = FolderNameDialogState(
                    mode = FolderDialogMode.CREATE,
                    folderIndex = candidateIndex,
                    name = "",
                ),
            )
        }
    }

    fun openCreateLocalFolder() {
        val state = _uiState.value
        if (!state.signedIn) return
        _uiState.update {
            it.copy(
                moreOpen = false,
                folderCreateMenuOpen = false,
                dateJumpOpen = false,
                folderDialog = FolderNameDialogState(
                    mode = FolderDialogMode.CREATE,
                    folderIndex = 0,
                    name = "",
                    local = true,
                ),
            )
        }
    }

    fun openFolderCreateMenu() {
        val state = _uiState.value
        if (!state.signedIn || state.mutating) return
        _uiState.update { it.copy(folderCreateMenuOpen = true) }
    }

    fun dismissFolderCreateMenu() {
        _uiState.update { it.copy(folderCreateMenuOpen = false) }
    }

    fun onFolderNameChange(value: String) {
        val dialog = _uiState.value.folderDialog ?: return
        if (dialog.submitting) return
        _uiState.update {
            it.copy(folderDialog = dialog.copy(name = value, error = null, serverError = null))
        }
    }

    fun dismissFolderDialog() {
        if (_uiState.value.folderDialog?.submitting == true) return
        _uiState.update { it.copy(folderDialog = null) }
    }

    fun submitFolderName() {
        val state = _uiState.value
        val dialog = state.folderDialog ?: return
        if (dialog.submitting || !state.signedIn) return
        if (state.readOnly && !dialog.local) {
            _uiState.update { it.copy(folderDialog = null, notice = FavoritesNotice.OfflineReadOnly) }
            return
        }
        val name = FavoriteFolderRules.normalizeName(dialog.name)
        val error = when {
            name.isEmpty() -> FolderNameError.EMPTY
            name.length > FavoriteFolderRules.MAX_NAME_LENGTH -> FolderNameError.TOO_LONG
            state.folders.any {
                it.isLocal == dialog.local &&
                    it.index != dialog.folderIndex &&
                    it.name.equals(name, ignoreCase = true)
            } -> FolderNameError.DUPLICATE
            else -> null
        }
        if (error != null) {
            _uiState.update { it.copy(folderDialog = dialog.copy(error = error)) }
            return
        }
        _uiState.update {
            it.copy(folderDialog = dialog.copy(submitting = true, error = null, serverError = null))
        }
        viewModelScope.launch {
            val result = if (dialog.local && dialog.mode == FolderDialogMode.CREATE) {
                favoritesRepository.createLocalFolder(name).let { created ->
                    when (created) {
                        is AppResult.Success -> AppResult.Success(Unit)
                        is AppResult.Failure -> created
                    }
                }
            } else {
                favoritesRepository.renameFolder(dialog.folderIndex, name)
            }
            val current = _uiState.value.folderDialog
            if (current == null || current.mode != dialog.mode || current.folderIndex != dialog.folderIndex) {
                return@launch
            }
            when (result) {
                is AppResult.Success -> _uiState.update {
                    it.copy(
                        folderDialog = null,
                        notice = FavoritesNotice.Renamed(dialog.mode, name),
                    )
                }
                is AppResult.Failure -> {
                    if (result.error is AppError.AuthRequired) {
                        _uiState.update { it.clearForSignedOut() }
                    } else {
                        _uiState.update {
                            it.copy(
                                folderDialog = current.copy(
                                    submitting = false,
                                    serverError = result.error,
                                ),
                            )
                        }
                    }
                }
            }
        }
    }

    fun dismissNotice() {
        _uiState.update { it.copy(notice = null) }
    }

    private companion object {
        const val MIRROR_LIMIT = 200
        const val LOCAL_FOLDER_LIMIT = Int.MAX_VALUE
        const val MAX_KEYWORD_LENGTH = 200
    }
}
