package com.emaki.feature.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.emaki.core.common.result.AppResult
import com.emaki.core.common.time.Clock
import com.emaki.domain.library.HistoryEntry
import com.emaki.domain.library.HistoryFilter
import com.emaki.domain.library.HistoryGrouping
import com.emaki.domain.library.HistoryRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.ZoneId
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@HiltViewModel
class HistoryViewModel @Inject constructor(
    private val historyRepository: HistoryRepository,
    private val clock: Clock,
    private val zone: ZoneId,
) : ViewModel() {
    private val _uiState = MutableStateFlow(HistoryUiState())
    val uiState: StateFlow<HistoryUiState> = _uiState.asStateFlow()

    private var rawEntries: List<HistoryEntry> = emptyList()

    init {
        viewModelScope.launch {
            historyRepository.observeAll().collect { entries ->
                rawEntries = entries
                rebuild()
            }
        }
    }

    private fun rebuild() {
        val state = _uiState.value
        val filtered = HistoryFilter.filter(
            entries = rawEntries,
            keyword = state.activeKeyword,
            fromDate = state.dateFilterStart,
            zone = zone,
        )
        val groups = HistoryGrouping.group(filtered, clock.nowEpochMillis(), zone)
        _uiState.update { current ->
            current.copy(
                groups = groups,
                allCount = rawEntries.size,
            )
        }
    }

    fun onKeywordChange(value: String) {
        _uiState.update { it.copy(keywordInput = value.take(MAX_KEYWORD_LENGTH)) }
    }

    fun submitSearch() {
        val state = _uiState.value
        val keyword = state.keywordInput.trim()
        _uiState.update { it.copy(activeKeyword = keyword, moreOpen = false) }
        rebuild()
    }

    fun clearSearch() {
        val state = _uiState.value
        if (state.keywordInput.isEmpty() && state.activeKeyword.isEmpty()) return
        _uiState.update { it.copy(keywordInput = "", activeKeyword = "", moreOpen = false) }
        rebuild()
    }

    fun openMore() {
        _uiState.update { it.copy(moreOpen = true) }
    }

    fun dismissMore() {
        _uiState.update { it.copy(moreOpen = false) }
    }

    fun openDateJump() {
        if (_uiState.value.clearing) return
        _uiState.update { it.copy(moreOpen = false, dateJumpOpen = true) }
    }

    fun dismissDateJump() {
        _uiState.update { it.copy(dateJumpOpen = false) }
    }

    fun confirmDateJump(param: String) {
        val start = HistoryFilter.parseDateJump(param, clock.nowEpochMillis(), zone)
        _uiState.update { current ->
            if (start == null) {
                current.copy(dateJumpOpen = false, moreOpen = false)
            } else {
                current.copy(
                    dateFilterStart = start,
                    dateJumpOpen = false,
                    moreOpen = false,
                )
            }
        }
        if (start != null) rebuild()
    }

    fun clearDateFilter() {
        if (_uiState.value.dateFilterStart == null) return
        _uiState.update { it.copy(dateFilterStart = null, moreOpen = false) }
        rebuild()
    }

    fun openClearConfirm() {
        val state = _uiState.value
        if (state.allCount <= 0 || state.clearing) return
        _uiState.update { it.copy(moreOpen = false, clearConfirmOpen = true) }
    }

    fun dismissClearConfirm() {
        if (_uiState.value.clearing) return
        _uiState.update { it.copy(clearConfirmOpen = false) }
    }

    fun confirmClear() {
        val state = _uiState.value
        if (state.clearing || state.allCount <= 0) return
        _uiState.update { it.copy(clearConfirmOpen = false, clearing = true) }
        viewModelScope.launch {
            when (val result = historyRepository.clear()) {
                is AppResult.Success -> {
                    rawEntries = emptyList()
                    _uiState.update {
                        it.copy(
                            clearing = false,
                            groups = emptyList(),
                            allCount = 0,
                            keywordInput = "",
                            activeKeyword = "",
                            dateFilterStart = null,
                            moreOpen = false,
                            dateJumpOpen = false,
                            notice = HistoryNotice.Cleared,
                        )
                    }
                }
                is AppResult.Failure -> _uiState.update {
                    it.copy(
                        clearing = false,
                        notice = HistoryNotice.ActionFailed(result.error),
                    )
                }
            }
        }
    }

    fun dismissNotice() {
        _uiState.update { it.copy(notice = null) }
    }

    private companion object {
        const val MAX_KEYWORD_LENGTH = 200
    }
}
