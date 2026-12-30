package com.emaki.feature.onboarding

import com.emaki.domain.security.LockAuthResult
import com.emaki.domain.settings.SiteChoice
import com.emaki.domain.settings.ThemeMode

enum class OnboardingStep {
    CONSENT,
    SITE,
    APPEARANCE,
    PREFERENCES,
    ;

    val index: Int get() = ordinal

    val isLast: Boolean get() = this == PREFERENCES

    val progress: Float get() = (ordinal + 1).toFloat() / entries.size

    fun next(): OnboardingStep = entries.getOrElse(ordinal + 1) { this }

    fun previous(): OnboardingStep = entries.getOrElse(ordinal - 1) { this }

    companion object {
        val total: Int get() = entries.size
    }
}

enum class LockChange {
    ENABLE,
    DISABLE,
}

enum class LockFailure {
    FAILED,
    CANCELED,
    UNAVAILABLE,
    ERROR,
}

sealed interface SecurityLockState {
    data object Idle : SecurityLockState

    data class Verifying(
        val change: LockChange,
        val round: Int,
        val totalRounds: Int,
    ) : SecurityLockState

    data class Failed(
        val change: LockChange,
        val reason: LockFailure,
    ) : SecurityLockState
}

enum class OnboardingNotice {
    SAVE_FAILED,
}

data class OnboardingUiState(
    val loaded: Boolean = false,
    val step: OnboardingStep = OnboardingStep.CONSENT,
    val consentAccepted: Boolean = false,
    val site: SiteChoice = SiteChoice.EHENTAI,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val telemetryEnabled: Boolean = false,
    val securityLockEnabled: Boolean = false,
    val securityLockState: SecurityLockState = SecurityLockState.Idle,
    val notice: OnboardingNotice? = null,
    val finishing: Boolean = false,
) {
    val canGoBack: Boolean get() = step != OnboardingStep.CONSENT

    val lockBusy: Boolean get() = securityLockState is SecurityLockState.Verifying

    val canContinue: Boolean
        get() = loaded && !finishing && !lockBusy && (step == OnboardingStep.CONSENT || consentAccepted)
}

data class OnboardingActions(
    val onNext: () -> Unit = {},
    val onBack: () -> Unit = {},
    val onSelectSite: (SiteChoice) -> Unit = {},
    val onSelectTheme: (ThemeMode) -> Unit = {},
    val onTelemetryChange: (Boolean) -> Unit = {},
    val onSecurityLockChange: (Boolean) -> Unit = {},
    val onRetrySecurityLock: () -> Unit = {},
    val onFinish: () -> Unit = {},
    val onExitApp: () -> Unit = {},
    val onDismissNotice: () -> Unit = {},
)

internal fun LockAuthResult.toLockFailure(): LockFailure? = when (this) {
    LockAuthResult.Succeeded -> null
    LockAuthResult.Failed -> LockFailure.FAILED
    LockAuthResult.Canceled -> LockFailure.CANCELED
    LockAuthResult.Unavailable -> LockFailure.UNAVAILABLE
    is LockAuthResult.Error -> LockFailure.ERROR
}
