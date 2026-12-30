package com.emaki.feature.account

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.emaki.core.common.connectivity.ConnectivityChecker
import com.emaki.core.common.result.AppResult
import com.emaki.domain.account.AccountLogin
import com.emaki.domain.account.AccountProfileParser
import com.emaki.domain.account.AccountRepository
import com.emaki.domain.settings.ProxyMode
import com.emaki.domain.settings.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class WebLoginPhase {
    LOADING,
    READY,
    OFFLINE,
    ERROR,
    UNAVAILABLE,
}

/** Proxy override applied to the login WebView so it shares the app's manual proxy setting. */
data class WebLoginProxy(
    val mode: ProxyMode = ProxyMode.SYSTEM,
    val host: String? = null,
    val port: Int? = null,
) {
    val manual: Boolean
        get() = mode == ProxyMode.MANUAL && !host.isNullOrBlank() && port != null
}

data class WebLoginUiState(
    val phase: WebLoginPhase = WebLoginPhase.LOADING,
    val reloadToken: Int = 0,
    val refreshing: Boolean = false,
    val completed: Boolean = false,
    val usernameProbeUrl: String? = null,
)

data class WebLoginActions(
    val onBack: () -> Unit = {},
    val onRetry: () -> Unit = {},
    val onClose: () -> Unit = {},
    val onOpenInBrowser: () -> Unit = {},
)

@HiltViewModel
class WebLoginViewModel @Inject constructor(
    private val accountRepository: AccountRepository,
    private val connectivity: ConnectivityChecker,
    settingsRepository: SettingsRepository,
) : ViewModel() {
    private val _uiState = MutableStateFlow(WebLoginUiState())
    val uiState: StateFlow<WebLoginUiState> = _uiState.asStateFlow()

    private val _proxy = MutableStateFlow(WebLoginProxy())
    val proxy: StateFlow<WebLoginProxy> = _proxy.asStateFlow()

    private var importing = false
    private var probePending = false

    init {
        viewModelScope.launch {
            settingsRepository.network
                .map { WebLoginProxy(mode = it.proxyMode, host = it.proxyHost, port = it.proxyPort) }
                .distinctUntilChanged()
                .collect { _proxy.value = it }
        }
    }

    /** Prepares a fresh login session each time the route enters composition. */
    fun onEnter() {
        importing = false
        probePending = false
        val online = connectivity.isOnline()
        _uiState.value = if (online) {
            WebLoginUiState(phase = WebLoginPhase.LOADING, reloadToken = 1)
        } else {
            WebLoginUiState(phase = WebLoginPhase.OFFLINE)
        }
    }

    fun onExit() {
        importing = false
        probePending = false
        _uiState.value = WebLoginUiState()
    }

    fun onPageStarted() {
        val current = _uiState.value
        if (current.completed || current.phase == WebLoginPhase.OFFLINE || current.phase == WebLoginPhase.ERROR) {
            return
        }
        if (current.phase != WebLoginPhase.LOADING) {
            _uiState.value = current.copy(phase = WebLoginPhase.LOADING)
        }
    }

    fun onPageFinished(cookieHeader: String?, pageHtml: String? = null) {
        val current = _uiState.value
        if (current.completed) return
        if (probePending) {
            probePending = false
            importing = true
            viewModelScope.launch {
                try {
                    applyDisplayName(pageHtml)
                } finally {
                    importing = false
                }
                completeLogin()
            }
            return
        }
        if (
            importing ||
            current.refreshing ||
            current.phase == WebLoginPhase.OFFLINE ||
            current.phase == WebLoginPhase.ERROR ||
            current.phase == WebLoginPhase.UNAVAILABLE
        ) {
            return
        }
        importing = true
        viewModelScope.launch {
            val result = try {
                accountRepository.importWebViewCookies(cookieHeader)
            } catch (e: CancellationException) {
                importing = false
                throw e
            } catch (e: Exception) {
                AppResult.Failure(
                    com.emaki.core.common.result.AppError.Storage(detail = e::class.simpleName),
                )
            }
            importing = false
            if (_uiState.value.completed) return@launch
            when (result) {
                is AppResult.Success -> {
                    if (result.value.identityComplete) {
                        _uiState.value = _uiState.value.copy(
                            phase = WebLoginPhase.READY,
                            refreshing = true,
                        )
                        try {
                            accountRepository.refreshSession()
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            // The account page re-probes on entry; cookie import already succeeded.
                        }
                        if (_uiState.value.completed) return@launch
                        if (applyDisplayName(pageHtml)) {
                            completeLogin()
                        } else {
                            // The login-result page may not carry the name; let the WebView (which
                            // holds the Cloudflare clearance) load the forums index to read it.
                            probePending = true
                            _uiState.value = _uiState.value.copy(
                                phase = WebLoginPhase.READY,
                                usernameProbeUrl = AccountLogin.FORUMS_URL,
                            )
                        }
                    } else {
                        _uiState.value = _uiState.value.copy(phase = WebLoginPhase.READY)
                    }
                }
                is AppResult.Failure -> {
                    _uiState.value = _uiState.value.copy(phase = WebLoginPhase.ERROR)
                }
            }
        }
    }

    private suspend fun applyDisplayName(pageHtml: String?): Boolean {
        val displayName = AccountProfileParser.parseDisplayName(pageHtml) ?: return false
        try {
            accountRepository.updateUsername(displayName)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Display name capture is best-effort; login already succeeded.
        }
        return true
    }

    private fun completeLogin() {
        _uiState.value = _uiState.value.copy(
            refreshing = false,
            completed = true,
            usernameProbeUrl = null,
        )
    }

    fun onPageError() {
        if (_uiState.value.completed) return
        if (probePending) {
            probePending = false
            completeLogin()
            return
        }
        val offline = !connectivity.isOnline()
        _uiState.value = _uiState.value.copy(
            phase = if (offline) WebLoginPhase.OFFLINE else WebLoginPhase.ERROR,
        )
    }

    fun retry() {
        if (_uiState.value.completed) return
        if (!connectivity.isOnline()) {
            _uiState.value = _uiState.value.copy(phase = WebLoginPhase.OFFLINE)
            return
        }
        val current = _uiState.value
        _uiState.value = current.copy(
            phase = WebLoginPhase.LOADING,
            reloadToken = current.reloadToken + 1,
        )
    }

    fun onWebViewUnavailable() {
        if (_uiState.value.completed) return
        _uiState.value = _uiState.value.copy(phase = WebLoginPhase.UNAVAILABLE)
    }
}
