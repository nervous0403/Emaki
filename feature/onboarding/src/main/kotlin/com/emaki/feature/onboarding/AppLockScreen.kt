package com.emaki.feature.onboarding

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.emaki.core.designsystem.components.FolioButton
import com.emaki.core.designsystem.components.FolioKicker
import com.emaki.core.designsystem.icons.FolioIcons
import com.emaki.core.designsystem.theme.FolioLayout
import com.emaki.core.designsystem.theme.FolioShapes
import com.emaki.core.designsystem.theme.FolioTheme
import com.emaki.core.designsystem.theme.FolioTypography

data class AppLockUiState(
    val authenticating: Boolean = false,
    val error: LockFailure? = null,
    val lockoutRemainingSeconds: Int = 0,
)

/**
 * Lock overlay shown whenever the app lock is engaged. It replaces the main UI entirely
 * (never drawn on top of it), consumes back presses, and asks for authentication once per
 * lock epoch. The host must stop composing it after a successful unlock.
 */
@Composable
fun AppLockRoute(
    state: AppLockUiState,
    lockEpoch: Int,
    onUnlock: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LaunchedEffect(lockEpoch) {
        onUnlock()
    }
    BackHandler(enabled = true) {}
    AppLockScreen(
        state = state,
        onUnlock = onUnlock,
        modifier = modifier,
    )
}

@Composable
fun AppLockScreen(
    state: AppLockUiState,
    onUnlock: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = FolioTheme.colors
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .systemBarsPadding()
            .testTag("app_lock_screen"),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = FolioLayout.Tablet.FormContentMaxWidth)
                .padding(horizontal = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(FolioShapes.Dialog)
                    .background(colors.primarySoft),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = FolioIcons.Lock,
                    contentDescription = null,
                    tint = colors.primary,
                    modifier = Modifier.size(28.dp),
                )
            }
            Spacer(Modifier.height(18.dp))
            FolioKicker(text = stringResource(R.string.app_lock_kicker))
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.app_lock_title),
                style = FolioTypography.Title,
                color = colors.text,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.app_lock_subtitle),
                style = FolioTypography.Body,
                color = colors.textSecondary,
                textAlign = TextAlign.Center,
            )
            when {
                state.lockoutRemainingSeconds > 0 -> {
                    Spacer(Modifier.height(18.dp))
                    Text(
                        text = stringResource(
                            R.string.app_lock_lockout,
                            state.lockoutRemainingSeconds,
                        ),
                        style = FolioTypography.Label,
                        color = colors.error,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.testTag("app_lock_lockout"),
                    )
                }
                state.error != null -> {
                    Spacer(Modifier.height(18.dp))
                    Text(
                        text = stringResource(state.error.lockGateMessageRes()),
                        style = FolioTypography.Label,
                        color = colors.error,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.testTag("app_lock_error"),
                    )
                }
            }
            Spacer(Modifier.height(22.dp))
            FolioButton(
                text = stringResource(
                    if (state.authenticating) {
                        R.string.app_lock_verifying
                    } else {
                        R.string.app_lock_unlock
                    },
                ),
                onClick = onUnlock,
                enabled = !state.authenticating && state.lockoutRemainingSeconds == 0,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("app_lock_unlock"),
            )
        }
    }
}

internal fun LockFailure.lockGateMessageRes(): Int = when (this) {
    LockFailure.FAILED -> R.string.app_lock_failure_failed
    LockFailure.CANCELED -> R.string.app_lock_failure_canceled
    LockFailure.UNAVAILABLE -> R.string.app_lock_failure_unavailable
    LockFailure.ERROR -> R.string.app_lock_failure_error
}
