package com.emaki.feature.onboarding

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.emaki.domain.security.AppLockAuthenticator
import com.emaki.domain.security.LockAuthResult
import com.emaki.domain.settings.OnboardingSettings
import com.emaki.domain.settings.SettingsRepository
import com.emaki.domain.settings.SiteChoice
import com.emaki.domain.settings.ThemeMode
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class OnboardingViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository,
    private val authenticator: AppLockAuthenticator,
) : ViewModel() {
    private data class Prefill(
        val themeMode: ThemeMode,
        val site: SiteChoice,
        val telemetryEnabled: Boolean,
        val securityLockEnabled: Boolean,
    )

    private val _uiState = MutableStateFlow(OnboardingUiState())
    val uiState: StateFlow<OnboardingUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            combine(
                settingsRepository.appearance,
                settingsRepository.network,
                settingsRepository.onboarding,
            ) { appearance, network, onboarding ->
                Prefill(
                    themeMode = appearance.themeMode,
                    site = network.site,
                    telemetryEnabled = onboarding.telemetryEnabled,
                    securityLockEnabled = onboarding.securityLockEnabled,
                )
            }.collect { prefill ->
                _uiState.update {
                    it.copy(
                        loaded = true,
                        themeMode = prefill.themeMode,
                        site = prefill.site,
                        telemetryEnabled = prefill.telemetryEnabled,
                        securityLockEnabled = prefill.securityLockEnabled,
                    )
                }
            }
        }
    }

    fun onNext() {
        val state = _uiState.value
        if (!state.canContinue || state.step.isLast) return
        _uiState.update {
            it.copy(
                consentAccepted = it.consentAccepted || it.step == OnboardingStep.CONSENT,
                step = it.step.next(),
                notice = null,
            )
        }
    }

    fun onBack() {
        val state = _uiState.value
        if (!state.canGoBack || state.finishing || state.lockBusy) return
        _uiState.update { it.copy(step = it.step.previous(), notice = null) }
    }

    fun onSelectSite(site: SiteChoice) {
        val state = _uiState.value
        if (!state.loaded || state.finishing || state.site == site) return
        _uiState.update { it.copy(site = site, notice = null) }
        persist { settingsRepository.updateNetwork { settings -> settings.copy(site = site) } }
    }

    fun onSelectTheme(themeMode: ThemeMode) {
        val state = _uiState.value
        if (!state.loaded || state.finishing || state.themeMode == themeMode) return
        _uiState.update { it.copy(themeMode = themeMode, notice = null) }
        persist { settingsRepository.updateAppearance { settings -> settings.copy(themeMode = themeMode) } }
    }

    fun onTelemetryChange(enabled: Boolean) {
        val state = _uiState.value
        if (!state.loaded || state.finishing || state.telemetryEnabled == enabled) return
        _uiState.update { it.copy(telemetryEnabled = enabled, notice = null) }
        persist { settingsRepository.updateOnboarding { settings -> settings.copy(telemetryEnabled = enabled) } }
    }

    fun onSecurityLockChange(enabled: Boolean) {
        val state = _uiState.value
        if (!state.loaded || state.lockBusy || state.finishing) return
        if (enabled == state.securityLockEnabled) return
        startLockVerification(
            change = if (enabled) LockChange.ENABLE else LockChange.DISABLE,
            round = 1,
        )
    }

    fun onRetrySecurityLock() {
        val state = _uiState.value
        val failed = state.securityLockState as? SecurityLockState.Failed ?: return
        if (!state.loaded || state.lockBusy || state.finishing) return
        val alreadyAtTarget = when (failed.change) {
            LockChange.ENABLE -> state.securityLockEnabled
            LockChange.DISABLE -> !state.securityLockEnabled
        }
        if (alreadyAtTarget) {
            _uiState.update { it.copy(securityLockState = SecurityLockState.Idle) }
            return
        }
        startLockVerification(change = failed.change, round = 1)
    }

    fun onFinish() {
        val state = _uiState.value
        if (!state.loaded || state.finishing || state.lockBusy) return
        if (state.step != OnboardingStep.PREFERENCES || !state.consentAccepted) return
        _uiState.update { it.copy(finishing = true, notice = null) }
        viewModelScope.launch {
            try {
                settingsRepository.updateOnboarding {
                    it.copy(
                        consentVersion = OnboardingSettings.CURRENT_CONSENT_VERSION,
                        telemetryEnabled = state.telemetryEnabled,
                    )
                }
                _uiState.update { it.copy(finishing = false) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(finishing = false, notice = OnboardingNotice.SAVE_FAILED) }
            }
        }
    }

    fun onDismissNotice() {
        _uiState.update { it.copy(notice = null) }
    }

    private fun persist(block: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(notice = OnboardingNotice.SAVE_FAILED) }
            }
        }
    }

    private fun startLockVerification(change: LockChange, round: Int) {
        val totalRounds = if (change == LockChange.ENABLE) ENABLE_ROUNDS else DISABLE_ROUNDS
        _uiState.update {
            it.copy(
                securityLockState = SecurityLockState.Verifying(change, round, totalRounds),
                notice = null,
            )
        }
        viewModelScope.launch {
            var currentRound = round
            while (true) {
                val result = try {
                    authenticator.authenticate()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    LockAuthResult.Error(e::class.simpleName)
                }
                val verifying = _uiState.value.securityLockState as? SecurityLockState.Verifying
                if (verifying == null || verifying.change != change) return@launch
                if (result != LockAuthResult.Succeeded) {
                    val reason = result.toLockFailure() ?: LockFailure.ERROR
                    _uiState.update {
                        it.copy(securityLockState = SecurityLockState.Failed(change, reason))
                    }
                    return@launch
                }
                if (currentRound < totalRounds) {
                    currentRound += 1
                    _uiState.update {
                        it.copy(
                            securityLockState = SecurityLockState.Verifying(change, currentRound, totalRounds),
                        )
                    }
                    continue
                }
                persistSecurityLock(change)
                return@launch
            }
        }
    }

    private suspend fun persistSecurityLock(change: LockChange) {
        val enabled = change == LockChange.ENABLE
        try {
            settingsRepository.updateOnboarding { it.copy(securityLockEnabled = enabled) }
            _uiState.update {
                it.copy(
                    securityLockEnabled = enabled,
                    securityLockState = SecurityLockState.Idle,
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _uiState.update {
                it.copy(securityLockState = SecurityLockState.Failed(change, LockFailure.ERROR))
            }
        }
    }

    private companion object {
        const val ENABLE_ROUNDS = 2
        const val DISABLE_ROUNDS = 1
    }
}
