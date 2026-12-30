package com.emaki.app.startup

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.emaki.domain.security.AppLockAuthenticator
import com.emaki.domain.security.LockAuthResult
import com.emaki.domain.settings.AppLanguage
import com.emaki.domain.settings.AppearanceSettings
import com.emaki.domain.settings.OnboardingSettings
import com.emaki.domain.settings.SettingsRepository
import com.emaki.domain.settings.ThemeMode
import com.emaki.feature.onboarding.AppLockUiState
import com.emaki.feature.onboarding.LockFailure
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class AppGate {
    LOADING,
    ONBOARDING,
    LOCKED,
    READY,
}

data class AppRootUiState(
    val gate: AppGate = AppGate.LOADING,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val language: AppLanguage = AppLanguage.SYSTEM,
    val galleryTitleLines: Int = AppearanceSettings.DEFAULT_GALLERY_TITLE_LINES,
    val galleryColumns: Int = AppearanceSettings.DEFAULT_GALLERY_COLUMNS,
    val securityLockEnabled: Boolean = false,
    val lock: AppLockUiState = AppLockUiState(),
    val lockEpoch: Int = 0,
)

/**
 * Owns the app-level startup gate: versioned consent onboarding, the optional security lock
 * (cold start + return-to-foreground) and the live appearance theme.
 */
@HiltViewModel
class AppRootViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository,
    private val authenticator: AppLockAuthenticator,
) : ViewModel() {
    private val _uiState = MutableStateFlow(AppRootUiState())
    val uiState: StateFlow<AppRootUiState> = _uiState.asStateFlow()

    private var loaded = false
    private var requiresConsent = true
    private var lockEnabled = false
    private var locked = false
    private var lockEpoch = 0
    private var authenticating = false
    private var failedAttempts = 0
    private var lockError: LockFailure? = null
    private var lockoutRemainingSeconds = 0
    private var lockoutJob: Job? = null

    init {
        viewModelScope.launch {
            combine(
                settingsRepository.onboarding,
                settingsRepository.appearance,
            ) { onboarding, appearance ->
                onboarding to appearance
            }.collect { (onboarding, appearance) ->
                applySettings(onboarding, appearance)
            }
        }
    }

    private fun applySettings(
        onboarding: OnboardingSettings,
        appearance: AppearanceSettings,
    ) {
        val firstLoad = !loaded
        loaded = true
        requiresConsent = onboarding.requiresConsent
        lockEnabled = onboarding.securityLockEnabled
        if (firstLoad) {
            // Cold start with the lock enabled always starts locked; enabling it during
            // onboarding does not lock the session the user is already in.
            locked = lockEnabled
            if (locked) lockEpoch = 1
        }
        if (!lockEnabled) {
            locked = false
            clearLockFeedback()
        }
        publish(
            themeMode = appearance.themeMode,
            language = appearance.language,
            galleryTitleLines = appearance.galleryTitleLines,
            galleryColumns = appearance.galleryColumns,
        )
    }

    /** Called from the Activity's onStop (non-config-change) to re-engage the lock. */
    fun onAppBackgrounded() {
        if (!loaded || requiresConsent || !lockEnabled || locked) return
        locked = true
        lockError = null
        lockEpoch += 1
        publish()
    }

    fun authenticate() {
        if (!locked || authenticating || lockoutRemainingSeconds > 0 || requiresConsent) return
        authenticating = true
        lockError = null
        publish()
        viewModelScope.launch {
            val result = try {
                authenticator.authenticate()
            } catch (e: CancellationException) {
                authenticating = false
                publish()
                throw e
            } catch (e: Exception) {
                LockAuthResult.Error(e::class.simpleName)
            }
            authenticating = false
            val failure = result.toLockFailureOrNull()
            if (failure == null) {
                locked = false
                clearLockFeedback()
                publish()
            } else if (failure == LockFailure.FAILED) {
                failedAttempts += 1
                lockError = LockFailure.FAILED
                if (failedAttempts >= MAX_FAILED_ATTEMPTS) {
                    startLockout()
                }
                publish()
            } else {
                lockError = failure
                publish()
            }
        }
    }

    private fun startLockout() {
        lockoutJob?.cancel()
        lockoutRemainingSeconds = LOCKOUT_SECONDS
        lockoutJob = viewModelScope.launch {
            var remaining = LOCKOUT_SECONDS
            while (remaining > 0) {
                lockoutRemainingSeconds = remaining
                publish()
                delay(LOCKOUT_TICK_MILLIS)
                remaining -= 1
            }
            lockoutRemainingSeconds = 0
            failedAttempts = 0
            lockError = null
            publish()
        }
    }

    private fun clearLockFeedback() {
        lockoutJob?.cancel()
        lockoutJob = null
        failedAttempts = 0
        lockError = null
        lockoutRemainingSeconds = 0
    }

    private fun publish(
        themeMode: ThemeMode = _uiState.value.themeMode,
        language: AppLanguage = _uiState.value.language,
        galleryTitleLines: Int = _uiState.value.galleryTitleLines,
        galleryColumns: Int = _uiState.value.galleryColumns,
    ) {
        val gate = when {
            !loaded -> AppGate.LOADING
            requiresConsent -> AppGate.ONBOARDING
            locked -> AppGate.LOCKED
            else -> AppGate.READY
        }
        _uiState.update {
            it.copy(
                gate = gate,
                themeMode = themeMode,
                language = language,
                galleryTitleLines = galleryTitleLines,
                galleryColumns = galleryColumns,
                securityLockEnabled = lockEnabled,
                lock = AppLockUiState(
                    authenticating = authenticating,
                    error = lockError,
                    lockoutRemainingSeconds = lockoutRemainingSeconds,
                ),
                lockEpoch = lockEpoch,
            )
        }
    }

    private fun LockAuthResult.toLockFailureOrNull(): LockFailure? = when (this) {
        LockAuthResult.Succeeded -> null
        LockAuthResult.Failed -> LockFailure.FAILED
        LockAuthResult.Canceled -> LockFailure.CANCELED
        LockAuthResult.Unavailable -> LockFailure.UNAVAILABLE
        is LockAuthResult.Error -> LockFailure.ERROR
    }

    private companion object {
        const val MAX_FAILED_ATTEMPTS = 5
        const val LOCKOUT_SECONDS = 30
        const val LOCKOUT_TICK_MILLIS = 1_000L
    }
}
