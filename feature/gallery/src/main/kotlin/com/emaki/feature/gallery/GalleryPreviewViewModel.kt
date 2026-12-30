package com.emaki.feature.gallery

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.emaki.core.common.result.AppResult
import com.emaki.domain.gallery.GalleryPreview
import com.emaki.domain.gallery.GalleryRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class GalleryPreviewViewModel @Inject constructor(
    private val galleryRepository: GalleryRepository,
) : ViewModel() {
    private val _uiState = MutableStateFlow(GalleryPreviewUiState())
    val uiState: StateFlow<GalleryPreviewUiState> = _uiState.asStateFlow()

    private var loadJob: Job? = null

    fun load(gid: Long, token: String, title: String) {
        val current = _uiState.value
        if (current.gid == gid && current.token == token &&
            (current.status is PreviewStatus.Content || current.status is PreviewStatus.Empty)
        ) {
            return
        }
        loadJob?.cancel()
        _uiState.value = GalleryPreviewUiState(gid = gid, token = token, title = title)
        loadJob = viewModelScope.launch { fetchInitial(gid, token) }
    }

    fun retry() {
        val state = _uiState.value
        if (state.gid <= 0 || state.token.isEmpty()) return
        loadJob?.cancel()
        _uiState.update {
            it.copy(
                status = PreviewStatus.Loading,
                currentPage = 0,
                totalPages = null,
                hasNext = false,
                isLoadingMore = false,
                appendError = null,
                isJumping = false,
                pageError = null,
                failedJumpPage = null,
            )
        }
        loadJob = viewModelScope.launch { fetchInitial(state.gid, state.token) }
    }

    private suspend fun fetchInitial(gid: Long, token: String) {
        when (val result = galleryRepository.getPreview(gid, token, 0)) {
            is AppResult.Success -> if (isCurrent(gid, token)) {
                val preview = result.value
                _uiState.update { state ->
                    if (state.gid != gid || state.token != token) return@update state
                    state.copy(
                        status = preview.toStatus(),
                        currentPage = 0,
                        totalPages = preview.pagination.totalPages,
                        hasNext = preview.pagination.hasNext && preview.items.isNotEmpty(),
                    )
                }
            }
            is AppResult.Failure -> if (isCurrent(gid, token)) {
                _uiState.update { state ->
                    if (state.gid == gid && state.token == token) {
                        state.copy(status = PreviewStatus.Error(result.error))
                    } else {
                        state
                    }
                }
            }
        }
    }

    fun loadMore() {
        val state = _uiState.value
        if (state.status !is PreviewStatus.Content) return
        if (!state.hasNext || state.isLoadingMore || state.isJumping) return
        val nextPage = state.currentPage + 1
        _uiState.update { it.copy(isLoadingMore = true, appendError = null) }
        viewModelScope.launch {
            when (val result = galleryRepository.getPreview(state.gid, state.token, nextPage)) {
                is AppResult.Success -> if (isCurrent(state.gid, state.token)) {
                    val preview = result.value
                    _uiState.update { current ->
                        if (current.gid != state.gid || current.token != state.token) return@update current
                        val content = current.status as? PreviewStatus.Content ?: return@update current
                        val merged = (content.items + preview.items)
                            .distinctBy { it.pageNumber }
                            .sortedBy { it.pageNumber }
                        current.copy(
                            status = PreviewStatus.Content(merged),
                            currentPage = nextPage,
                            totalPages = preview.pagination.totalPages ?: current.totalPages,
                            hasNext = preview.pagination.hasNext && preview.items.isNotEmpty(),
                            isLoadingMore = false,
                            appendError = null,
                        )
                    }
                }
                is AppResult.Failure -> if (isCurrent(state.gid, state.token)) {
                    _uiState.update { current ->
                        if (current.gid == state.gid && current.token == state.token) {
                            current.copy(isLoadingMore = false, appendError = result.error)
                        } else {
                            current
                        }
                    }
                }
            }
        }
    }

    fun retryAppend() {
        loadMore()
    }

    fun jumpToPage(pageOneBased: Int) {
        val state = _uiState.value
        if (state.status !is PreviewStatus.Content) return
        if (pageOneBased < 1) return
        val total = state.totalPages
        if (total != null && total > 0 && pageOneBased > total) return
        if (state.isLoadingMore || state.isJumping) return
        val targetPage = pageOneBased - 1
        _uiState.update {
            it.copy(isJumping = true, pageError = null, failedJumpPage = null)
        }
        viewModelScope.launch {
            when (val result = galleryRepository.getPreview(state.gid, state.token, targetPage)) {
                is AppResult.Success -> if (isCurrent(state.gid, state.token)) {
                    val preview = result.value
                    _uiState.update { current ->
                        if (current.gid != state.gid || current.token != state.token) return@update current
                        current.copy(
                            status = preview.toStatus(),
                            currentPage = targetPage,
                            totalPages = preview.pagination.totalPages ?: current.totalPages,
                            hasNext = preview.pagination.hasNext && preview.items.isNotEmpty(),
                            isJumping = false,
                            pageError = null,
                            failedJumpPage = null,
                        )
                    }
                }
                is AppResult.Failure -> if (isCurrent(state.gid, state.token)) {
                    _uiState.update { current ->
                        if (current.gid == state.gid && current.token == state.token) {
                            current.copy(
                                isJumping = false,
                                pageError = result.error,
                                failedJumpPage = pageOneBased,
                            )
                        } else {
                            current
                        }
                    }
                }
            }
        }
    }

    fun retryJump() {
        val page = _uiState.value.failedJumpPage ?: return
        jumpToPage(page)
    }

    fun dismissPageError() {
        _uiState.update { it.copy(pageError = null, failedJumpPage = null) }
    }

    private fun GalleryPreview.toStatus(): PreviewStatus =
        if (items.isEmpty()) {
            PreviewStatus.Empty
        } else {
            PreviewStatus.Content(items.sortedBy { it.pageNumber })
        }

    private fun isCurrent(gid: Long, token: String): Boolean {
        val state = _uiState.value
        return state.gid == gid && state.token == token
    }
}
