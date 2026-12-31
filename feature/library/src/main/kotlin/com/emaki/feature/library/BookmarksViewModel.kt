package com.emaki.feature.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.emaki.core.common.result.AppResult
import com.emaki.domain.library.BookmarksRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@HiltViewModel
class BookmarksViewModel @Inject constructor(
    private val bookmarksRepository: BookmarksRepository,
) : ViewModel() {
    private val _uiState = MutableStateFlow(BookmarksUiState())
    val uiState: StateFlow<BookmarksUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            bookmarksRepository.observeAll().collect { items ->
                _uiState.update { it.copy(items = items) }
            }
        }
    }

    fun remove(gid: Long, page: Int) {
        val state = _uiState.value
        if (state.mutating) return
        if (state.items.none { it.gid == gid && it.page == page }) return
        _uiState.update { it.copy(mutating = true) }
        viewModelScope.launch {
            when (val result = bookmarksRepository.remove(gid, page)) {
                is AppResult.Success -> _uiState.update { current ->
                    current.copy(
                        mutating = false,
                        items = current.items.filterNot { it.gid == gid && it.page == page },
                        notice = BookmarksNotice.Removed,
                    )
                }
                is AppResult.Failure -> _uiState.update { current ->
                    current.copy(
                        mutating = false,
                        notice = BookmarksNotice.ActionFailed(result.error),
                    )
                }
            }
        }
    }

    fun openClearConfirm() {
        val state = _uiState.value
        if (state.items.isEmpty() || state.mutating) return
        _uiState.update { it.copy(clearConfirmOpen = true) }
    }

    fun dismissClearConfirm() {
        if (_uiState.value.mutating) return
        _uiState.update { it.copy(clearConfirmOpen = false) }
    }

    fun confirmClear() {
        val state = _uiState.value
        if (state.mutating || state.items.isEmpty()) return
        _uiState.update { it.copy(clearConfirmOpen = false, mutating = true) }
        viewModelScope.launch {
            when (val result = bookmarksRepository.clear()) {
                is AppResult.Success -> _uiState.update {
                    it.copy(
                        mutating = false,
                        items = emptyList(),
                        notice = BookmarksNotice.Cleared,
                    )
                }
                is AppResult.Failure -> _uiState.update {
                    it.copy(
                        mutating = false,
                        notice = BookmarksNotice.ActionFailed(result.error),
                    )
                }
            }
        }
    }

    fun dismissNotice() {
        _uiState.update { it.copy(notice = null) }
    }
}
