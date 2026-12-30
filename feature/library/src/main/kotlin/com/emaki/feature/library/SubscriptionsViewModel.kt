package com.emaki.feature.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.emaki.core.common.result.AppError
import com.emaki.core.common.result.AppResult
import com.emaki.domain.account.AccountInfo
import com.emaki.domain.account.AccountRepository
import com.emaki.domain.account.AccountStatus
import com.emaki.domain.library.SubscriptionTag
import com.emaki.domain.library.SubscriptionTagRules
import com.emaki.domain.library.SubscriptionsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@HiltViewModel
class SubscriptionsViewModel @Inject constructor(
    private val subscriptionsRepository: SubscriptionsRepository,
    private val accountRepository: AccountRepository,
) : ViewModel() {
    private val _uiState = MutableStateFlow(SubscriptionsUiState())
    val uiState: StateFlow<SubscriptionsUiState> = _uiState.asStateFlow()

    private var started = false
    private var loaded = false
    private var loadingFirst = false
    private var requestSeq = 0L
    private var mirrorTags: List<SubscriptionTag> = emptyList()

    init {
        viewModelScope.launch {
            accountRepository.accountInfo.collect(::applyAccountInfo)
        }
        viewModelScope.launch {
            subscriptionsRepository.observeTags().collect { tags ->
                mirrorTags = tags
                if (_uiState.value.signedIn) {
                    _uiState.update { it.copy(tags = tags) }
                }
            }
        }
    }

    /** Called when the destination becomes active; loads tags and the watched feed once. */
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
            loaded = false
            loadingFirst = false
            _uiState.value = SubscriptionsUiState(accountResolved = true, signedIn = false)
            return
        }
        _uiState.update {
            it.copy(
                accountResolved = true,
                signedIn = true,
                tags = mirrorTags,
                refreshError = null,
            )
        }
        if (!wasSignedIn) {
            loaded = false
            loadIfNeeded()
        }
    }

    private fun loadIfNeeded() {
        val state = _uiState.value
        if (!started || !state.signedIn) return
        if (loaded || loadingFirst) return
        loadFirstPage()
    }

    fun refresh() {
        if (!_uiState.value.signedIn) return
        loadFirstPage()
    }

    private fun loadFirstPage() {
        val state = _uiState.value
        if (!state.signedIn) return
        val seq = ++requestSeq
        loadingFirst = true
        val hasContent = state.galleries.isNotEmpty()
        _uiState.update { current ->
            current.copy(
                initialLoading = !hasContent,
                isRefreshing = hasContent,
                refreshError = null,
                appendLoading = false,
                appendError = null,
                notice = null,
            )
        }
        viewModelScope.launch {
            val tagsResult = subscriptionsRepository.refreshTags()
            val watchedResult = subscriptionsRepository.refreshWatched(0)
            if (seq != requestSeq) return@launch
            loadingFirst = false
            loaded = true
            val authError = (tagsResult as? AppResult.Failure)?.error as? AppError.AuthRequired
                ?: (watchedResult as? AppResult.Failure)?.error as? AppError.AuthRequired
            if (authError != null) {
                handleAuthRequired()
                return@launch
            }
            val error = (watchedResult as? AppResult.Failure)?.error
                ?: (tagsResult as? AppResult.Failure)?.error
            if (watchedResult is AppResult.Success) {
                val page = watchedResult.value
                _uiState.update { current ->
                    current.copy(
                        galleries = page.galleries,
                        hasWatchedTags = page.hasWatchedTags,
                        currentPage = 0,
                        hasMore = page.pagination.hasNext,
                        headerCount = page.resultCount,
                        totalPages = page.pagination.totalPages,
                        initialLoading = false,
                        isRefreshing = false,
                        refreshError = error,
                        appendLoading = false,
                        appendError = null,
                    )
                }
            } else {
                _uiState.update { current ->
                    current.copy(
                        initialLoading = false,
                        isRefreshing = false,
                        refreshError = error,
                        appendLoading = false,
                        appendError = null,
                    )
                }
            }
        }
    }

    fun loadMore() {
        val state = _uiState.value
        if (!state.signedIn || state.appendLoading || state.initialLoading || state.isRefreshing || !state.hasMore) {
            return
        }
        val nextPage = state.currentPage + 1
        val seq = requestSeq
        _uiState.update { it.copy(appendLoading = true, appendError = null) }
        viewModelScope.launch {
            when (val result = subscriptionsRepository.refreshWatched(nextPage)) {
                is AppResult.Success -> {
                    if (seq != requestSeq) return@launch
                    val page = result.value
                    _uiState.update { current ->
                        val seen = current.galleries.map { it.gid }.toMutableSet()
                        val appended = page.galleries.filter { seen.add(it.gid) }
                        current.copy(
                            galleries = current.galleries + appended,
                            hasWatchedTags = page.hasWatchedTags || current.tags.isNotEmpty(),
                            currentPage = nextPage,
                            hasMore = page.pagination.hasNext,
                            headerCount = page.resultCount ?: current.headerCount,
                            totalPages = page.pagination.totalPages ?: current.totalPages,
                            appendLoading = false,
                            appendError = null,
                        )
                    }
                }
                is AppResult.Failure -> {
                    if (seq != requestSeq) return@launch
                    if (result.error is AppError.AuthRequired) {
                        handleAuthRequired()
                        return@launch
                    }
                    _uiState.update { it.copy(appendLoading = false, appendError = result.error) }
                }
            }
        }
    }

    fun openAddDialog() {
        val state = _uiState.value
        if (!state.signedIn || state.mutating) return
        _uiState.update { it.copy(addDialog = AddTagDialogState(), notice = null) }
    }

    fun dismissAddDialog() {
        val dialog = _uiState.value.addDialog ?: return
        if (dialog.submitting) return
        _uiState.update { it.copy(addDialog = null) }
    }

    fun onTagNameChange(value: String) {
        _uiState.update { state ->
            val dialog = state.addDialog ?: return@update state
            state.copy(
                addDialog = dialog.copy(
                    name = value.take(MAX_TAG_INPUT_LENGTH),
                    error = null,
                    serverError = null,
                ),
            )
        }
    }

    fun submitAddTag() {
        val state = _uiState.value
        val dialog = state.addDialog ?: return
        if (dialog.submitting || state.mutating) return
        val clean = SubscriptionTagRules.normalizeName(dialog.name)
        val error = when {
            clean.isEmpty() -> TagNameError.EMPTY
            clean.length > SubscriptionTagRules.MAX_NAME_LENGTH -> TagNameError.TOO_LONG
            else -> null
        }
        if (error != null) {
            _uiState.update {
                it.copy(addDialog = dialog.copy(error = error, serverError = null))
            }
            return
        }
        _uiState.update {
            it.copy(
                mutating = true,
                addDialog = dialog.copy(submitting = true, error = null, serverError = null),
            )
        }
        viewModelScope.launch {
            when (val result = subscriptionsRepository.addWatchedTag(clean)) {
                is AppResult.Success -> _uiState.update {
                    it.copy(
                        mutating = false,
                        tags = result.value,
                        addDialog = null,
                        notice = SubscriptionsNotice.Subscribed(clean),
                    )
                }
                is AppResult.Failure -> {
                    if (result.error is AppError.AuthRequired) {
                        handleAuthRequired()
                        return@launch
                    }
                    _uiState.update { current ->
                        current.copy(
                            mutating = false,
                            addDialog = current.addDialog?.copy(
                                submitting = false,
                                serverError = result.error,
                            ),
                        )
                    }
                }
            }
        }
    }

    fun removeTag(tag: SubscriptionTag) {
        val state = _uiState.value
        if (!state.signedIn || state.mutating) return
        _uiState.update { it.copy(mutating = true, notice = null) }
        viewModelScope.launch {
            when (val result = subscriptionsRepository.removeWatchedTag(tag)) {
                is AppResult.Success -> _uiState.update {
                    it.copy(
                        mutating = false,
                        tags = result.value,
                        notice = SubscriptionsNotice.Unsubscribed(tag.name),
                    )
                }
                is AppResult.Failure -> {
                    if (result.error is AppError.AuthRequired) {
                        handleAuthRequired()
                        return@launch
                    }
                    _uiState.update {
                        it.copy(
                            mutating = false,
                            notice = SubscriptionsNotice.ActionFailed(result.error),
                        )
                    }
                }
            }
        }
    }

    fun dismissNotice() {
        _uiState.update { it.copy(notice = null) }
    }

    private fun handleAuthRequired() {
        requestSeq += 1
        loadingFirst = false
        loaded = false
        _uiState.value = SubscriptionsUiState(accountResolved = true, signedIn = false)
    }

    private companion object {
        const val MAX_TAG_INPUT_LENGTH = 120
    }
}
