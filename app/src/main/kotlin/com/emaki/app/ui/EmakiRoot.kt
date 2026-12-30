package com.emaki.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.emaki.app.startup.AppGate
import com.emaki.app.startup.AppRootUiState
import com.emaki.core.designsystem.theme.FolioTheme
import com.emaki.feature.onboarding.AppLockRoute

/**
 * Root gate rendered above the navigation shell: loading, mandatory consent onboarding,
 * the security lock overlay, or the main app content. Only one branch is composed at a time
 * so onboarding/locked states never render (or leave a recents snapshot of) the main UI.
 */
@Composable
fun EmakiRoot(
    state: AppRootUiState,
    onUnlock: () -> Unit,
    modifier: Modifier = Modifier,
    onboardingContent: @Composable () -> Unit,
    content: @Composable () -> Unit,
) {
    when (state.gate) {
        AppGate.LOADING -> Box(
            modifier = modifier
                .fillMaxSize()
                .background(FolioTheme.colors.background)
                .testTag("app_root_loading"),
        )
        AppGate.ONBOARDING -> Box(modifier = modifier.fillMaxSize()) {
            onboardingContent()
        }
        AppGate.LOCKED -> AppLockRoute(
            state = state.lock,
            lockEpoch = state.lockEpoch,
            onUnlock = onUnlock,
            modifier = modifier,
        )
        AppGate.READY -> content()
    }
}
