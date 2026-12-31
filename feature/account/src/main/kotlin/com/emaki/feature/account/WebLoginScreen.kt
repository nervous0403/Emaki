package com.emaki.feature.account

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.emaki.core.designsystem.components.FolioButton
import com.emaki.core.designsystem.components.FolioButtonVariant
import com.emaki.core.designsystem.components.FolioIconButton
import com.emaki.core.designsystem.components.FolioTopBar
import com.emaki.core.designsystem.icons.FolioIcons
import com.emaki.core.designsystem.theme.FolioLayout
import com.emaki.core.designsystem.theme.FolioShapes
import com.emaki.core.designsystem.theme.FolioTheme
import com.emaki.core.designsystem.theme.FolioTypography

@Composable
fun WebLoginScreen(
    state: WebLoginUiState,
    actions: WebLoginActions,
    modifier: Modifier = Modifier,
    compact: Boolean = true,
    webViewContent: @Composable () -> Unit = {},
) {
    val colors = FolioTheme.colors
    var topBarHeightPx by remember { mutableIntStateOf(0) }
    val topBarHeight = with(LocalDensity.current) { topBarHeightPx.toDp() }
    val pageMargin = if (compact) FolioLayout.Phone.PageMargin else FolioLayout.Tablet.PageMargin
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .testTag("web_login_screen"),
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.TopCenter,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .then(
                        if (!compact) {
                            Modifier.widthIn(max = FolioLayout.Tablet.ContentMaxWidth)
                        } else {
                            Modifier
                        },
                    )
                    .fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding(),
                ) {
                    Spacer(Modifier.fillMaxWidth().height(topBarHeight))
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                    ) {
                        when (state.phase) {
                            WebLoginPhase.ERROR,
                            WebLoginPhase.OFFLINE,
                            WebLoginPhase.UNAVAILABLE,
                            -> WebLoginErrorContent(phase = state.phase, actions = actions)
                            WebLoginPhase.LOADING,
                            WebLoginPhase.READY,
                            -> {
                                webViewContent()
                                if (state.phase == WebLoginPhase.LOADING) {
                                    LinearProgressIndicator(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .align(Alignment.TopCenter),
                                        color = colors.primary,
                                        trackColor = colors.track,
                                    )
                                }
                            }
                        }
                        if (state.refreshing || state.completed) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(colors.background.copy(alpha = 0.94f))
                                    .testTag("web_login_syncing"),
                                contentAlignment = Alignment.Center,
                            ) {
                                Column(
                                    modifier = Modifier
                                        .widthIn(max = FolioLayout.Tablet.DialogMaxWidth)
                                        .padding(horizontal = 28.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(14.dp),
                                ) {
                                    Text(
                                        text = stringResource(R.string.web_login_syncing),
                                        style = FolioTypography.TitlePhone,
                                        color = colors.text,
                                        textAlign = TextAlign.Center,
                                    )
                                    LinearProgressIndicator(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(4.dp)
                                            .testTag("web_login_syncing_progress"),
                                        color = colors.primary,
                                        trackColor = colors.track,
                                    )
                                }
                            }
                        }
                    }
                }
                // Drawn after the native WebView so the top bar stays visible even when the WebView
                // hardware layer ignores its parent offset on some emulators.
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(colors.background)
                        .statusBarsPadding(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .onSizeChanged { topBarHeightPx = it.height },
                    ) {
                        FolioTopBar(
                            title = stringResource(R.string.web_login_title),
                            kicker = stringResource(R.string.web_login_kicker),
                            titleStyle = if (compact) FolioTypography.Display else FolioTypography.DisplayTablet,
                            startPadding = pageMargin,
                            navigation = {
                                FolioIconButton(
                                    icon = FolioIcons.Back,
                                    contentDescription = stringResource(R.string.web_login_back),
                                    onClick = actions.onBack,
                                    modifier = Modifier.testTag("web_login_back"),
                                )
                            },
                            actions = {
                                FolioIconButton(
                                    icon = FolioIcons.External,
                                    contentDescription = stringResource(R.string.web_login_open_browser_desc),
                                    onClick = actions.onOpenInBrowser,
                                    modifier = Modifier.testTag("web_login_open_browser"),
                                )
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WebLoginErrorContent(
    phase: WebLoginPhase,
    actions: WebLoginActions,
) {
    val colors = FolioTheme.colors
    val icon: ImageVector
    val titleRes: Int
    val messageRes: Int
    val canRetry: Boolean
    when (phase) {
        WebLoginPhase.OFFLINE -> {
            icon = FolioIcons.Wifi
            titleRes = R.string.web_login_offline_title
            messageRes = R.string.web_login_offline_message
            canRetry = true
        }
        WebLoginPhase.UNAVAILABLE -> {
            icon = FolioIcons.Info
            titleRes = R.string.web_login_unavailable_title
            messageRes = R.string.web_login_unavailable_message
            canRetry = false
        }
        else -> {
            icon = FolioIcons.Info
            titleRes = R.string.web_login_error_title
            messageRes = R.string.web_login_error_message
            canRetry = true
        }
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 28.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .widthIn(max = FolioLayout.Tablet.DialogMaxWidth)
                .testTag("web_login_error_content"),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(FolioShapes.Dialog)
                    .background(colors.primarySoft),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = colors.primary,
                    modifier = Modifier.size(28.dp),
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = stringResource(titleRes),
                style = FolioTypography.TitlePhone,
                color = colors.text,
                textAlign = TextAlign.Center,
                modifier = Modifier.testTag("web_login_error_title"),
            )
            Text(
                text = stringResource(messageRes),
                style = FolioTypography.Body,
                color = colors.textSecondary,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(8.dp))
            if (canRetry) {
                FolioButton(
                    text = stringResource(R.string.web_login_retry),
                    onClick = actions.onRetry,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("web_login_retry"),
                )
                Spacer(Modifier.height(2.dp))
            }
            FolioButton(
                text = stringResource(R.string.web_login_open_browser),
                onClick = actions.onOpenInBrowser,
                variant = FolioButtonVariant.Tonal,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("web_login_browser_fallback"),
            )
            Spacer(Modifier.height(2.dp))
            FolioButton(
                text = stringResource(R.string.web_login_close),
                onClick = actions.onClose,
                variant = FolioButtonVariant.Tonal,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("web_login_close"),
            )
        }
    }
}
