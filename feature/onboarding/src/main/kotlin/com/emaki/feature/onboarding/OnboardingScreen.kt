package com.emaki.feature.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.emaki.core.designsystem.components.FolioButton
import com.emaki.core.designsystem.components.FolioButtonVariant
import com.emaki.core.designsystem.components.FolioKicker
import com.emaki.core.designsystem.components.FolioProgressBar
import com.emaki.core.designsystem.components.FolioSettingRow
import com.emaki.core.designsystem.components.FolioToastHost
import com.emaki.core.designsystem.components.FolioToastMessage
import com.emaki.core.designsystem.components.FolioToastPlacement
import com.emaki.core.designsystem.icons.FolioIcons
import com.emaki.core.designsystem.theme.FolioLayout
import com.emaki.core.designsystem.theme.FolioShapes
import com.emaki.core.designsystem.theme.FolioTheme
import com.emaki.core.designsystem.theme.FolioTokens
import com.emaki.core.designsystem.theme.FolioTypography
import com.emaki.core.designsystem.theme.hairlineBorder
import com.emaki.domain.settings.SiteChoice
import com.emaki.domain.settings.ThemeMode

private data class ThemeOption(
    val mode: ThemeMode,
    val labelRes: Int,
    val descriptionRes: Int,
    val testTag: String,
)

private val themeOptions = listOf(
    ThemeOption(
        mode = ThemeMode.SYSTEM,
        labelRes = R.string.onboarding_theme_system,
        descriptionRes = R.string.onboarding_theme_system_desc,
        testTag = "onboarding_theme_system",
    ),
    ThemeOption(
        mode = ThemeMode.PAPER,
        labelRes = R.string.onboarding_theme_paper,
        descriptionRes = R.string.onboarding_theme_paper_desc,
        testTag = "onboarding_theme_paper",
    ),
    ThemeOption(
        mode = ThemeMode.INK,
        labelRes = R.string.onboarding_theme_ink,
        descriptionRes = R.string.onboarding_theme_ink_desc,
        testTag = "onboarding_theme_ink",
    ),
    ThemeOption(
        mode = ThemeMode.BLACK,
        labelRes = R.string.onboarding_theme_black,
        descriptionRes = R.string.onboarding_theme_black_desc,
        testTag = "onboarding_theme_black",
    ),
)

@Composable
fun OnboardingScreen(
    state: OnboardingUiState,
    actions: OnboardingActions,
    modifier: Modifier = Modifier,
    compact: Boolean = true,
) {
    val colors = FolioTheme.colors
    val pageMargin = if (compact) FolioLayout.Phone.PageMargin else FolioLayout.Tablet.PageMargin
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .testTag("onboarding_screen"),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .then(
                    if (compact) {
                        Modifier
                    } else {
                        Modifier.widthIn(max = FolioLayout.Tablet.FormContentMaxWidth)
                    },
                )
                .fillMaxSize()
                .systemBarsPadding()
                .padding(horizontal = pageMargin),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FolioKicker(
                    text = stringResource(R.string.onboarding_kicker),
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = stringResource(
                        R.string.onboarding_step_format,
                        state.step.index + 1,
                        OnboardingStep.total,
                    ),
                    style = FolioTypography.Mono,
                    color = colors.textTertiary,
                    modifier = Modifier.testTag("onboarding_step"),
                )
            }
            Spacer(Modifier.height(10.dp))
            FolioProgressBar(
                progress = state.step.progress,
                contentDescription = stringResource(R.string.onboarding_progress),
                modifier = Modifier.testTag("onboarding_progress"),
            )
            Spacer(Modifier.height(22.dp))
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(bottom = 12.dp),
                ) {
                    when (state.step) {
                        OnboardingStep.CONSENT -> ConsentStep(state, actions, compact)
                        OnboardingStep.SITE -> SiteStep(state, actions, compact)
                        OnboardingStep.APPEARANCE -> AppearanceStep(state, actions, compact)
                        OnboardingStep.PREFERENCES -> PreferencesStep(state, actions, compact)
                    }
                }
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (state.step.isLast) {
                    FolioButton(
                        text = stringResource(R.string.onboarding_finish),
                        onClick = actions.onFinish,
                        enabled = state.canContinue,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("onboarding_finish"),
                    )
                } else {
                    FolioButton(
                        text = stringResource(
                            if (state.step == OnboardingStep.CONSENT) {
                                R.string.onboarding_consent_continue
                            } else {
                                R.string.onboarding_next
                            },
                        ),
                        onClick = actions.onNext,
                        enabled = state.canContinue,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("onboarding_next"),
                    )
                }
                if (state.step == OnboardingStep.CONSENT) {
                    FolioButton(
                        text = stringResource(R.string.onboarding_decline),
                        onClick = actions.onExitApp,
                        variant = FolioButtonVariant.Tonal,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("onboarding_decline"),
                    )
                } else if (state.canGoBack) {
                    FolioButton(
                        text = stringResource(R.string.onboarding_back),
                        onClick = actions.onBack,
                        variant = FolioButtonVariant.Tonal,
                        enabled = !state.lockBusy && !state.finishing,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("onboarding_back"),
                    )
                }
            }
        }
        val toast = state.notice?.let { onboardingNoticeToastMessage(it) }
        FolioToastHost(
            message = toast,
            placement = if (compact) FolioToastPlacement.TopCenter else FolioToastPlacement.TopEnd,
            onDismiss = actions.onDismissNotice,
        )
    }
}

@Composable
private fun OnboardingHeading(
    title: String,
    subtitle: String,
    compact: Boolean,
) {
    val colors = FolioTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title,
            style = if (compact) FolioTypography.Display else FolioTypography.DisplayTablet,
            color = colors.text,
        )
        Text(
            text = subtitle,
            style = FolioTypography.Body,
            color = colors.textSecondary,
        )
        Spacer(Modifier.height(4.dp))
    }
}

@Composable
private fun InfoCard(
    kicker: String,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = FolioTheme.colors
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(FolioShapes.Card)
            .background(colors.surface)
            .hairlineBorder(colors.border, FolioShapes.Card)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        FolioKicker(text = kicker)
        content()
    }
}

@Composable
private fun ConsentStep(
    state: OnboardingUiState,
    actions: OnboardingActions,
    compact: Boolean,
) {
    val colors = FolioTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        OnboardingHeading(
            title = stringResource(R.string.onboarding_consent_title),
            subtitle = stringResource(R.string.onboarding_consent_subtitle),
            compact = compact,
        )
        InfoCard(kicker = stringResource(R.string.onboarding_age_kicker)) {
            Text(
                text = stringResource(R.string.onboarding_age_body),
                style = FolioTypography.Body,
                color = colors.textSecondary,
            )
        }
        InfoCard(kicker = stringResource(R.string.onboarding_terms_kicker)) {
            TermsItem(stringResource(R.string.onboarding_terms_item_1))
            TermsItem(stringResource(R.string.onboarding_terms_item_2))
            TermsItem(stringResource(R.string.onboarding_terms_item_3))
        }
    }
}

@Composable
private fun TermsItem(text: String) {
    val colors = FolioTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Box(
            modifier = Modifier
                .padding(top = 7.dp)
                .size(4.dp)
                .clip(CircleShape)
                .background(colors.primary),
        )
        Text(
            text = text,
            style = FolioTypography.Meta,
            color = colors.textSecondary,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun SiteStep(
    state: OnboardingUiState,
    actions: OnboardingActions,
    compact: Boolean,
) {
    val colors = FolioTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        OnboardingHeading(
            title = stringResource(R.string.onboarding_site_title),
            subtitle = stringResource(R.string.onboarding_site_subtitle),
            compact = compact,
        )
        SelectionCard(
            title = stringResource(R.string.onboarding_site_ehentai_title),
            subtitle = stringResource(R.string.onboarding_site_ehentai_subtitle),
            selected = state.site == SiteChoice.EHENTAI,
            onClick = { actions.onSelectSite(SiteChoice.EHENTAI) },
            leading = {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(FolioShapes.CoverSm)
                        .background(colors.card2),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = FolioIcons.Glob,
                        contentDescription = null,
                        tint = colors.textSecondary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            },
            modifier = Modifier.testTag("onboarding_site_ehentai"),
        )
        SelectionCard(
            title = stringResource(R.string.onboarding_site_exhentai_title),
            subtitle = stringResource(R.string.onboarding_site_exhentai_subtitle),
            selected = state.site == SiteChoice.EXHENTAI,
            onClick = { actions.onSelectSite(SiteChoice.EXHENTAI) },
            leading = {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(FolioShapes.CoverSm)
                        .background(colors.card2),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = FolioIcons.Lock,
                        contentDescription = null,
                        tint = colors.textSecondary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            },
            modifier = Modifier.testTag("onboarding_site_exhentai"),
        )
        Text(
            text = stringResource(R.string.onboarding_site_note),
            style = FolioTypography.Meta,
            color = colors.textTertiary,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
    }
}

@Composable
private fun AppearanceStep(
    state: OnboardingUiState,
    actions: OnboardingActions,
    compact: Boolean,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OnboardingHeading(
            title = stringResource(R.string.onboarding_appearance_title),
            subtitle = stringResource(R.string.onboarding_appearance_subtitle),
            compact = compact,
        )
        Spacer(Modifier.height(2.dp))
        themeOptions.forEach { option ->
            SelectionCard(
                title = stringResource(option.labelRes),
                subtitle = stringResource(option.descriptionRes),
                selected = state.themeMode == option.mode,
                onClick = { actions.onSelectTheme(option.mode) },
                leading = { ThemeSwatch(option.mode) },
                modifier = Modifier.testTag(option.testTag),
            )
        }
    }
}

@Composable
private fun ThemeSwatch(
    mode: ThemeMode,
    modifier: Modifier = Modifier,
) {
    val colors = FolioTheme.colors
    val shape = FolioShapes.Md
    val brush: Brush = when (mode) {
        ThemeMode.SYSTEM -> Brush.horizontalGradient(
            colors = listOf(FolioTokens.Paper.background, FolioTokens.Ink.background),
        )
        ThemeMode.PAPER -> SolidColor(FolioTokens.Paper.background)
        ThemeMode.INK -> SolidColor(FolioTokens.Ink.background)
        ThemeMode.BLACK -> SolidColor(FolioTokens.Black.background)
    }
    val letterColor = when (mode) {
        ThemeMode.SYSTEM -> colors.textSecondary
        ThemeMode.PAPER -> FolioTokens.Paper.text
        ThemeMode.INK -> FolioTokens.Ink.text
        ThemeMode.BLACK -> FolioTokens.Black.text
    }
    Box(
        modifier = modifier
            .size(44.dp)
            .clip(shape)
            .background(brush)
            .hairlineBorder(colors.borderStrong, shape),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "Aa",
            style = FolioTypography.Kicker.copy(letterSpacing = 0.6.sp),
            color = letterColor,
        )
    }
}

@Composable
private fun SelectionCard(
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit,
    leading: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = FolioTheme.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(FolioShapes.Card)
            .background(if (selected) colors.primarySoft else colors.surface)
            .hairlineBorder(if (selected) colors.primary else colors.border, FolioShapes.Card)
            .selectable(
                selected = selected,
                role = Role.RadioButton,
                onClick = onClick,
            )
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        leading()
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                style = FolioTypography.CardTitle,
                color = colors.text,
            )
            Text(
                text = subtitle,
                style = FolioTypography.Meta,
                color = if (selected) colors.textSecondary else colors.textTertiary,
            )
        }
        if (selected) {
            Icon(
                imageVector = FolioIcons.Check,
                contentDescription = stringResource(R.string.onboarding_selected),
                tint = colors.primary,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun PreferencesStep(
    state: OnboardingUiState,
    actions: OnboardingActions,
    compact: Boolean,
) {
    val colors = FolioTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OnboardingHeading(
            title = stringResource(R.string.onboarding_preferences_title),
            subtitle = stringResource(R.string.onboarding_preferences_subtitle),
            compact = compact,
        )
        Spacer(Modifier.height(2.dp))
        FolioSettingRow(
            title = stringResource(R.string.onboarding_telemetry_title),
            subtitle = stringResource(R.string.onboarding_telemetry_subtitle),
            icon = FolioIcons.Info,
            trailing = {
                FolioSwitch(
                    checked = state.telemetryEnabled,
                    onCheckedChange = actions.onTelemetryChange,
                    modifier = Modifier.testTag("onboarding_telemetry_switch"),
                )
            },
        )
        Text(
            text = stringResource(R.string.onboarding_telemetry_body),
            style = FolioTypography.Meta,
            color = colors.textTertiary,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
        Spacer(Modifier.height(6.dp))
        FolioSettingRow(
            title = stringResource(R.string.onboarding_security_lock_title),
            subtitle = stringResource(R.string.onboarding_security_lock_subtitle),
            icon = FolioIcons.Lock,
            accentIcon = state.securityLockEnabled,
            trailing = {
                FolioSwitch(
                    checked = state.securityLockEnabled,
                    onCheckedChange = actions.onSecurityLockChange,
                    enabled = state.loaded && !state.lockBusy && !state.finishing,
                    modifier = Modifier.testTag("onboarding_lock_switch"),
                )
            },
            showDivider = false,
        )
        Text(
            text = stringResource(R.string.onboarding_security_lock_body),
            style = FolioTypography.Meta,
            color = colors.textTertiary,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
        when (val lockState = state.securityLockState) {
            SecurityLockState.Idle -> Unit
            is SecurityLockState.Verifying -> Text(
                text = stringResource(
                    R.string.onboarding_lock_verifying,
                    lockState.round,
                    lockState.totalRounds,
                ),
                style = FolioTypography.Label,
                color = colors.primary,
                modifier = Modifier
                    .padding(horizontal = 4.dp)
                    .testTag("onboarding_lock_status"),
            )
            is SecurityLockState.Failed -> Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = stringResource(lockState.reason.onboardingMessageRes()),
                    style = FolioTypography.Label,
                    color = colors.error,
                    modifier = Modifier.testTag("onboarding_lock_error"),
                )
                FolioButton(
                    text = stringResource(R.string.onboarding_lock_retry),
                    onClick = actions.onRetrySecurityLock,
                    variant = FolioButtonVariant.Tonal,
                    modifier = Modifier.testTag("onboarding_lock_retry"),
                )
            }
        }
    }
}

@Composable
private fun FolioSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val colors = FolioTheme.colors
    Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        enabled = enabled,
        modifier = modifier,
        colors = SwitchDefaults.colors(
            checkedThumbColor = colors.onPrimary,
            checkedTrackColor = colors.primary,
            checkedBorderColor = colors.primary,
            uncheckedThumbColor = colors.textTertiary,
            uncheckedTrackColor = colors.card2,
            uncheckedBorderColor = colors.borderStrong,
            disabledCheckedThumbColor = colors.onPrimary.copy(alpha = 0.6f),
            disabledCheckedTrackColor = colors.primary.copy(alpha = 0.4f),
            disabledUncheckedThumbColor = colors.textTertiary.copy(alpha = 0.5f),
            disabledUncheckedTrackColor = colors.card2.copy(alpha = 0.5f),
            disabledUncheckedBorderColor = colors.border,
        ),
    )
}

@Composable
private fun onboardingNoticeToastMessage(notice: OnboardingNotice): FolioToastMessage = FolioToastMessage(
    text = stringResource(notice.messageRes()),
    isError = true,
    testTag = "onboarding_notice",
    dismissTag = "onboarding_notice_dismiss",
    dismissContentDescription = stringResource(R.string.onboarding_notice_dismiss),
)

internal fun OnboardingNotice.messageRes(): Int = when (this) {
    OnboardingNotice.SAVE_FAILED -> R.string.onboarding_notice_save_failed
}

internal fun LockFailure.onboardingMessageRes(): Int = when (this) {
    LockFailure.FAILED -> R.string.onboarding_lock_failure_failed
    LockFailure.CANCELED -> R.string.onboarding_lock_failure_canceled
    LockFailure.UNAVAILABLE -> R.string.onboarding_lock_failure_unavailable
    LockFailure.ERROR -> R.string.onboarding_lock_failure_error
}

