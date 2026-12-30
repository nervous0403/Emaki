package com.emaki.feature.onboarding

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@Composable
fun OnboardingRoute(
    viewModel: OnboardingViewModel,
    onExitApp: () -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = true,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    BackHandler(enabled = state.canGoBack && !state.lockBusy && !state.finishing) {
        viewModel.onBack()
    }
    val actions = OnboardingActions(
        onNext = viewModel::onNext,
        onBack = viewModel::onBack,
        onSelectSite = viewModel::onSelectSite,
        onSelectTheme = viewModel::onSelectTheme,
        onTelemetryChange = viewModel::onTelemetryChange,
        onSecurityLockChange = viewModel::onSecurityLockChange,
        onRetrySecurityLock = viewModel::onRetrySecurityLock,
        onFinish = viewModel::onFinish,
        onExitApp = onExitApp,
        onDismissNotice = viewModel::onDismissNotice,
    )
    OnboardingScreen(
        state = state,
        actions = actions,
        modifier = modifier,
        compact = compact,
    )
}
