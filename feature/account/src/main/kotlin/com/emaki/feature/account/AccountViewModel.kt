package com.emaki.feature.account

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.emaki.core.common.result.AppResult
import com.emaki.domain.account.AccountCookieRules
import com.emaki.domain.account.AccountRepository
import com.emaki.domain.settings.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class AccountViewModel @Inject constructor(
    private val accountRepository: AccountRepository,
    settingsRepository: SettingsRepository,
) : ViewModel() {
    private val _uiState = MutableStateFlow(AccountUiState())
    val uiState: StateFlow<AccountUiState> = _uiState.asStateFlow()

    private var sessionEpoch = 0L
    private var manualDraft: ManualCookieState? = null

    init {
        viewModelScope.launch {
            accountRepository.accountInfo.collect { info ->
                _uiState.update { it.copy(info = info) }
            }
        }
        viewModelScope.launch {
            settingsRepository.network
                .map { it.site }
                .distinctUntilChanged()
                .collect { site ->
                    _uiState.update { it.copy(site = site) }
                }
        }
    }

    fun refresh() {
        if (_uiState.value.refreshing) return
        _uiState.update { it.copy(refreshing = true) }
        val epoch = sessionEpoch
        viewModelScope.launch {
            val result = accountRepository.refreshSession()
            if (epoch != sessionEpoch) {
                _uiState.update { it.copy(refreshing = false) }
                return@launch
            }
            _uiState.update { state ->
                val nextNotice = when (result) {
                    is AppResult.Failure -> AccountNotice.RefreshFailed(result.error)
                    is AppResult.Success -> state.notice.takeUnless { it is AccountNotice.RefreshFailed }
                }
                state.copy(
                    refreshing = false,
                    notice = nextNotice,
                )
            }
        }
    }

    fun openManualImport() {
        val draft = manualDraft
        val initial = if (draft != null) {
            draft.copy(memberIdError = null, passHashError = null, submitting = false)
        } else {
            val stored = accountRepository.storedIdentityCookies()
            ManualCookieState(
                memberId = stored.memberId.orEmpty(),
                passHash = stored.passHash.orEmpty(),
                igneous = stored.igneous.orEmpty(),
                username = _uiState.value.info.username.orEmpty(),
            )
        }
        _uiState.update { it.copy(manual = initial, notice = null) }
    }

    fun dismissManualImport() {
        val manual = _uiState.value.manual ?: return
        if (manual.submitting) return
        manualDraft = manual.copy(
            memberIdError = null,
            passHashError = null,
            submitting = false,
        )
        _uiState.update { it.copy(manual = null) }
    }

    fun onManualMemberIdChange(value: String) {
        _uiState.update {
            it.copy(manual = it.manual?.copy(memberId = value, memberIdError = null))
        }
    }

    fun onManualPassHashChange(value: String) {
        _uiState.update {
            it.copy(manual = it.manual?.copy(passHash = value, passHashError = null))
        }
    }

    fun onManualIgneousChange(value: String) {
        _uiState.update {
            it.copy(manual = it.manual?.copy(igneous = value))
        }
    }

    fun onManualUsernameChange(value: String) {
        _uiState.update {
            it.copy(manual = it.manual?.copy(username = value))
        }
    }

    fun onManualPaste(raw: String) {
        val manual = _uiState.value.manual ?: return
        if (manual.submitting) return
        val parsed = accountRepository.parseCookiePaste(raw)
        if (parsed.memberId == null && parsed.passHash == null && parsed.igneous == null) {
            _uiState.update { it.copy(notice = AccountNotice.ClipboardEmpty) }
            return
        }
        _uiState.update {
            it.copy(
                manual = manual.copy(
                    memberId = parsed.memberId ?: manual.memberId,
                    passHash = parsed.passHash ?: manual.passHash,
                    igneous = parsed.igneous ?: manual.igneous,
                    memberIdError = null,
                    passHashError = null,
                ),
                notice = null,
            )
        }
    }

    fun submitManualCookies() {
        val manual = _uiState.value.manual ?: return
        if (manual.submitting) return
        val memberId = manual.memberId.trim()
        val passHash = manual.passHash.trim()
        val igneous = manual.igneous.trim().takeIf { it.isNotEmpty() }
        val username = manual.username.trim().takeIf { it.isNotEmpty() }

        val memberIdError = when {
            memberId.isEmpty() -> ManualFieldError.EMPTY
            !AccountCookieRules.isValidMemberId(memberId) -> ManualFieldError.INVALID_MEMBER_ID
            else -> null
        }
        val passHashError = when {
            passHash.isEmpty() -> ManualFieldError.EMPTY
            !AccountCookieRules.isValidPassHash(passHash) -> ManualFieldError.INVALID_PASS_HASH
            else -> null
        }
        if (memberIdError != null || passHashError != null) {
            _uiState.update {
                it.copy(
                    manual = manual.copy(
                        memberIdError = memberIdError,
                        passHashError = passHashError,
                    ),
                )
            }
            return
        }

        sessionEpoch += 1
        _uiState.update {
            it.copy(
                manual = manual.copy(
                    submitting = true,
                    memberIdError = null,
                    passHashError = null,
                ),
                notice = null,
                refreshing = false,
            )
        }
        viewModelScope.launch {
            val importResult = accountRepository.importManualCookies(memberId, passHash, igneous)
            if (importResult is AppResult.Failure) {
                _uiState.update { state ->
                    state.copy(
                        manual = state.manual?.copy(submitting = false) ?: manual.copy(submitting = false),
                        notice = AccountNotice.ManualImportFailed(importResult.error),
                    )
                }
                return@launch
            }
            manualDraft = null
            _uiState.update { state ->
                state.copy(
                    manual = null,
                    notice = AccountNotice.CookiesImported,
                )
            }
            val refreshResult = accountRepository.refreshSession()
            if (username != null) {
                accountRepository.updateUsername(username)
            }
            _uiState.update { state ->
                state.copy(
                    notice = when (refreshResult) {
                        is AppResult.Success -> AccountNotice.SessionVerified
                        is AppResult.Failure -> AccountNotice.RefreshFailed(refreshResult.error)
                    },
                )
            }
        }
    }

    fun requestSignOut() {
        _uiState.update { it.copy(showSignOutConfirm = true) }
    }

    fun dismissSignOutConfirm() {
        if (_uiState.value.signingOut) return
        _uiState.update { it.copy(showSignOutConfirm = false) }
    }

    fun confirmSignOut() {
        if (_uiState.value.signingOut) return
        sessionEpoch += 1
        manualDraft = null
        _uiState.update { it.copy(signingOut = true, refreshing = false) }
        viewModelScope.launch {
            val result = accountRepository.signOut()
            _uiState.update { state ->
                state.copy(
                    signingOut = false,
                    showSignOutConfirm = false,
                    notice = when (result) {
                        is AppResult.Success -> AccountNotice.SignedOut
                        is AppResult.Failure -> AccountNotice.SignOutFailed(result.error)
                    },
                )
            }
        }
    }

    fun dismissNotice() {
        _uiState.update { it.copy(notice = null) }
    }
}
