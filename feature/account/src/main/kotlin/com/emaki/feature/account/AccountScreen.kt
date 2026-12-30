package com.emaki.feature.account

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.emaki.core.common.result.AppError
import com.emaki.core.designsystem.components.FolioButton
import com.emaki.core.designsystem.components.FolioButtonVariant
import com.emaki.core.designsystem.components.FolioDialog
import com.emaki.core.designsystem.components.FolioIconButton
import com.emaki.core.designsystem.components.FolioKicker
import com.emaki.core.designsystem.components.FolioSettingRow
import com.emaki.core.designsystem.components.FolioSheet
import com.emaki.core.designsystem.components.FolioToastHost
import com.emaki.core.designsystem.components.FolioToastMessage
import com.emaki.core.designsystem.components.FolioToastPlacement
import com.emaki.core.designsystem.components.FolioTopBar
import com.emaki.core.designsystem.icons.FolioIcons
import com.emaki.core.designsystem.theme.FolioLayout
import com.emaki.core.designsystem.theme.FolioShapes
import com.emaki.core.designsystem.theme.FolioTheme
import com.emaki.core.designsystem.theme.FolioTypography
import com.emaki.core.designsystem.theme.hairlineBorder
import com.emaki.domain.account.AccountStatus
import com.emaki.domain.account.SiteConfigSummary
import com.emaki.domain.settings.SiteChoice

@Composable
fun AccountScreen(
    state: AccountUiState,
    actions: AccountActions,
    modifier: Modifier = Modifier,
    compact: Boolean = true,
    expanded: Boolean = false,
    showBack: Boolean = false,
) {
    val colors = FolioTheme.colors
    val pageMargin = if (compact) FolioLayout.Phone.PageMargin else FolioLayout.Tablet.PageMargin
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .testTag("account_screen"),
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxHeight()
                    .then(
                        if (!compact) {
                            Modifier.widthIn(max = FolioLayout.Tablet.ContentMaxWidth)
                        } else {
                            Modifier
                        },
                    )
                    .fillMaxWidth()
                    .statusBarsPadding(),
            ) {
                FolioTopBar(
                    title = stringResource(R.string.account_title),
                    kicker = stringResource(R.string.account_kicker),
                    titleStyle = if (compact) FolioTypography.Display else FolioTypography.DisplayTablet,
                    startPadding = pageMargin,
                    navigation = if (showBack) {
                        {
                            FolioIconButton(
                                icon = FolioIcons.Back,
                                contentDescription = stringResource(R.string.account_back),
                                onClick = actions.onBack,
                                modifier = Modifier.testTag("account_back"),
                            )
                        }
                    } else {
                        null
                    },
                )
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = pageMargin)
                        .testTag("account_content"),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    AccountBar(state = state, onClick = actions.onWebLogin)
                    when (state.info.status) {
                        AccountStatus.EXPIRED -> StatusHintCard(
                            text = stringResource(R.string.account_expired_hint),
                            actionLabel = stringResource(R.string.account_relogin),
                            onAction = actions.onWebLogin,
                            modifier = Modifier.testTag("account_expired_hint"),
                        )
                        else -> Unit
                    }
                    SectionKicker(text = stringResource(R.string.account_section_session))
                    Column {
                        FolioSettingRow(
                            title = stringResource(R.string.account_web_login_title),
                            subtitle = stringResource(R.string.account_web_login_subtitle),
                            icon = FolioIcons.Glob,
                            accentIcon = !state.hasStoredSession,
                            onClick = actions.onWebLogin,
                            modifier = Modifier.testTag("account_web_login"),
                        )
                        FolioSettingRow(
                            title = stringResource(R.string.account_manual_title),
                            subtitle = stringResource(R.string.account_manual_subtitle),
                            icon = FolioIcons.Edit,
                            onClick = actions.onOpenManualImport,
                            modifier = Modifier.testTag("account_manual_import"),
                        )
                        FolioSettingRow(
                            title = stringResource(R.string.account_refresh_title),
                            subtitle = stringResource(R.string.account_refresh_subtitle),
                            icon = FolioIcons.Refresh,
                            trailing = if (state.refreshing) {
                                {
                                    CircularProgressIndicator(
                                        modifier = Modifier
                                            .size(16.dp)
                                            .testTag("account_refresh_loading"),
                                        strokeWidth = 2.dp,
                                        color = colors.primary,
                                    )
                                }
                            } else {
                                null
                            },
                            onClick = if (state.refreshing) null else actions.onRefresh,
                            showDivider = state.hasStoredSession,
                            modifier = Modifier.testTag("account_refresh"),
                        )
                        if (state.hasStoredSession) {
                            FolioSettingRow(
                                title = stringResource(R.string.account_sign_out_title),
                                subtitle = stringResource(R.string.account_sign_out_subtitle),
                                icon = FolioIcons.Close,
                                onClick = actions.onRequestSignOut,
                                showDivider = false,
                                modifier = Modifier.testTag("account_sign_out"),
                            )
                        }
                    }
                    SectionKicker(text = stringResource(R.string.account_section_site))
                    Column {
                        FolioSettingRow(
                            title = stringResource(R.string.account_site_row),
                            icon = FolioIcons.Glob,
                            value = stringResource(state.site.labelRes()),
                            modifier = Modifier.testTag("account_site_row"),
                        )
                        FolioSettingRow(
                            title = stringResource(R.string.account_uconfig_row),
                            subtitle = if (state.info.siteConfig.hasValues) {
                                uconfigSummary(state.info.siteConfig)
                            } else {
                                stringResource(R.string.account_uconfig_subtitle)
                            },
                            icon = FolioIcons.Sliders,
                            value = if (state.info.siteConfig.hasValues) {
                                stringResource(R.string.account_status_loaded)
                            } else {
                                stringResource(R.string.account_uconfig_default)
                            },
                            showDivider = false,
                            modifier = Modifier.testTag("account_uconfig_row"),
                        )
                    }
                    Text(
                        text = stringResource(R.string.account_privacy_note),
                        style = FolioTypography.Meta,
                        color = colors.textTertiary,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
                    )
                    Spacer(Modifier.height(12.dp))
                }
            }
        }
        state.manual?.let { manual ->
            if (expanded) {
                FolioDialog(onDismissRequest = actions.onManualDismiss) {
                    ManualCookieContent(state = manual, actions = actions)
                }
            } else {
                FolioSheet(
                    onDismissRequest = actions.onManualDismiss,
                    skipPartiallyExpanded = true,
                ) {
                    ManualCookieContent(state = manual, actions = actions)
                }
            }
        }
        if (state.showSignOutConfirm) {
            if (expanded) {
                FolioDialog(onDismissRequest = actions.onDismissSignOutConfirm) {
                    SignOutConfirmContent(signingOut = state.signingOut, actions = actions)
                }
            } else {
                FolioSheet(onDismissRequest = actions.onDismissSignOutConfirm) {
                    SignOutConfirmContent(signingOut = state.signingOut, actions = actions)
                }
            }
        }
        val toast = state.notice?.let { accountNoticeToastMessage(it) }
        FolioToastHost(
            message = toast,
            placement = if (compact) FolioToastPlacement.TopCenter else FolioToastPlacement.TopEnd,
            onDismiss = actions.onDismissNotice,
        )
    }
}

@Composable
private fun AccountBar(
    state: AccountUiState,
    onClick: () -> Unit,
) {
    val colors = FolioTheme.colors
    val info = state.info
    val username = info.username?.takeIf { it.isNotBlank() }
    val title = when (info.status) {
        AccountStatus.UNKNOWN -> stringResource(
            if (state.refreshing) R.string.account_status_unknown else R.string.account_status_unknown_idle,
        )
        AccountStatus.SIGNED_OUT -> stringResource(R.string.account_status_signed_out)
        AccountStatus.SIGNED_IN -> username?.let {
            stringResource(R.string.account_status_signed_in_format, it)
        } ?: stringResource(R.string.account_status_signed_in)
        AccountStatus.EXPIRED -> username?.let {
            stringResource(R.string.account_status_expired_format, it)
        } ?: stringResource(R.string.account_status_expired)
        AccountStatus.EXHENTAI_FORBIDDEN -> username?.let {
            stringResource(R.string.account_status_signed_in_format, it)
        } ?: stringResource(R.string.account_status_signed_in)
    }
    val siteName = stringResource(state.site.labelRes())
    val subtitle = when (info.status) {
        AccountStatus.SIGNED_IN,
        AccountStatus.EXHENTAI_FORBIDDEN,
        -> stringResource(R.string.account_subtitle_normal, siteName)
        AccountStatus.EXPIRED -> stringResource(R.string.account_subtitle_expired, siteName)
        AccountStatus.SIGNED_OUT -> stringResource(R.string.account_subtitle_signed_out, siteName)
        AccountStatus.UNKNOWN -> stringResource(
            if (state.refreshing) {
                R.string.account_subtitle_unknown_loading
            } else {
                R.string.account_subtitle_unknown_idle
            },
            siteName,
        )
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(FolioShapes.Card)
            .background(colors.surface)
            .hairlineBorder(colors.border, FolioShapes.Card)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(14.dp)
            .testTag("account_bar"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(if (state.hasStoredSession) colors.primarySoft else colors.card2),
            contentAlignment = Alignment.Center,
        ) {
            val initial = username?.firstOrNull()?.uppercaseChar()?.toString()
            if (initial != null) {
                Text(
                    text = initial,
                    style = FolioTypography.TitlePhone,
                    color = colors.primary,
                )
            } else {
                Icon(
                    imageVector = FolioIcons.User,
                    contentDescription = null,
                    tint = if (state.hasStoredSession) colors.primary else colors.textSecondary,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                style = FolioTypography.CardTitle.copy(fontSize = 16.sp),
                color = colors.text,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.testTag("account_status_title"),
            )
            Text(
                text = subtitle,
                style = FolioTypography.Meta,
                color = colors.textSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.testTag("account_status_subtitle"),
            )
        }
        Icon(
            imageVector = FolioIcons.ChevR,
            contentDescription = null,
            tint = colors.textTertiary,
            modifier = Modifier.size(16.dp),
        )
    }
}

@Composable
private fun StatusHintCard(
    text: String,
    actionLabel: String,
    onAction: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = FolioTheme.colors
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(FolioShapes.Card)
            .background(colors.roseSoft)
            .hairlineBorder(colors.rose.copy(alpha = 0.35f), FolioShapes.Card)
            .padding(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = text,
            style = FolioTypography.Meta.copy(fontSize = 12.5.sp, lineHeight = 18.sp),
            color = colors.error,
        )
        FolioButton(
            text = actionLabel,
            onClick = onAction,
            variant = FolioButtonVariant.Tonal,
            modifier = Modifier.testTag("account_hint_action"),
        )
    }
}

@Composable
private fun SectionKicker(text: String) {
    FolioKicker(
        text = text,
        modifier = Modifier.padding(top = 4.dp),
    )
}

@Composable
private fun accountNoticeToastMessage(notice: AccountNotice): FolioToastMessage = FolioToastMessage(
    text = accountNoticeText(notice),
    isError = notice.isError,
    testTag = "account_notice",
    textTag = "account_notice_text",
    dismissTag = "account_notice_dismiss",
    dismissContentDescription = stringResource(R.string.account_notice_dismiss),
)

@Composable
private fun accountNoticeText(notice: AccountNotice): String = when (notice) {
    is AccountNotice.RefreshFailed -> stringResource(
        R.string.account_notice_refresh_failed,
        stringResource(notice.error.messageRes()),
    )
    AccountNotice.SignedOut -> stringResource(R.string.account_notice_signed_out)
    is AccountNotice.SignOutFailed -> stringResource(
        R.string.account_notice_sign_out_failed,
        stringResource(notice.error.messageRes()),
    )
    AccountNotice.CookiesImported -> stringResource(R.string.account_notice_cookies_importing)
    AccountNotice.SessionVerified -> stringResource(R.string.account_notice_cookies_imported)
    is AccountNotice.ManualImportFailed -> stringResource(
        R.string.account_notice_manual_import_failed,
        stringResource(notice.error.messageRes()),
    )
    AccountNotice.ClipboardEmpty -> stringResource(R.string.account_notice_clipboard_empty)
}

@Composable
private fun ManualCookieContent(
    state: ManualCookieState,
    actions: AccountActions,
    modifier: Modifier = Modifier,
) {
    val colors = FolioTheme.colors
    val clipboard = LocalClipboardManager.current
    var plainText by rememberSaveable { mutableStateOf(false) }
    val secretTransformation = if (plainText) {
        VisualTransformation.None
    } else {
        PasswordVisualTransformation()
    }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .testTag("account_manual_content"),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = stringResource(R.string.account_manual_sheet_title),
            style = FolioTypography.TitlePhone,
            color = colors.text,
        )
        Text(
            text = stringResource(R.string.account_manual_explain),
            style = FolioTypography.Meta,
            color = colors.textSecondary,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            FolioButton(
                text = stringResource(R.string.account_manual_paste),
                onClick = { actions.onManualPaste(clipboard.getText()?.text.orEmpty()) },
                variant = FolioButtonVariant.Tonal,
                enabled = !state.submitting,
                modifier = Modifier
                    .weight(1f)
                    .testTag("manual_paste"),
            )
            FolioButton(
                text = stringResource(
                    if (plainText) {
                        R.string.account_manual_plaintext_hide
                    } else {
                        R.string.account_manual_plaintext_show
                    },
                ),
                onClick = { plainText = !plainText },
                variant = FolioButtonVariant.Tonal,
                enabled = !state.submitting,
                modifier = Modifier
                    .weight(1f)
                    .testTag("manual_plaintext_toggle"),
            )
        }
        AccountFormField(
            label = stringResource(R.string.account_manual_member_id_label),
            value = state.memberId,
            onValueChange = actions.onManualMemberIdChange,
            placeholder = stringResource(R.string.account_manual_member_id_hint),
            errorText = state.memberIdError?.let { stringResource(it.messageRes()) },
            testTag = "manual_member_id_input",
            errorTag = "manual_member_id_error",
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        )
        AccountFormField(
            label = stringResource(R.string.account_manual_pass_hash_label),
            value = state.passHash,
            onValueChange = actions.onManualPassHashChange,
            placeholder = stringResource(R.string.account_manual_pass_hash_hint),
            errorText = state.passHashError?.let { stringResource(it.messageRes()) },
            testTag = "manual_pass_hash_input",
            errorTag = "manual_pass_hash_error",
            visualTransformation = secretTransformation,
        )
        AccountFormField(
            label = stringResource(R.string.account_manual_igneous_label),
            value = state.igneous,
            onValueChange = actions.onManualIgneousChange,
            placeholder = stringResource(R.string.account_manual_igneous_hint),
            errorText = null,
            testTag = "manual_igneous_input",
            errorTag = "manual_igneous_error",
            visualTransformation = secretTransformation,
        )
        AccountFormField(
            label = stringResource(R.string.account_manual_username_label),
            value = state.username,
            onValueChange = actions.onManualUsernameChange,
            placeholder = stringResource(R.string.account_manual_username_hint),
            errorText = null,
            testTag = "manual_username_input",
            errorTag = "manual_username_error",
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            FolioButton(
                text = stringResource(R.string.account_manual_cancel),
                onClick = actions.onManualDismiss,
                variant = FolioButtonVariant.Tonal,
                enabled = !state.submitting,
                modifier = Modifier
                    .weight(1f)
                    .testTag("manual_cancel"),
            )
            FolioButton(
                text = stringResource(
                    if (state.submitting) {
                        R.string.account_manual_submitting
                    } else {
                        R.string.account_manual_submit
                    },
                ),
                onClick = actions.onManualSubmit,
                enabled = !state.submitting,
                modifier = Modifier
                    .weight(1f)
                    .testTag("manual_submit"),
            )
        }
    }
}

@Composable
private fun AccountFormField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    errorText: String?,
    testTag: String,
    errorTag: String,
    modifier: Modifier = Modifier,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
) {
    val colors = FolioTheme.colors
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Text(
            text = label,
            style = FolioTypography.Label.copy(fontWeight = FontWeight.W600),
            color = colors.textSecondary,
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 44.dp)
                .clip(FolioShapes.Md)
                .background(colors.card)
                .hairlineBorder(if (errorText != null) colors.error else colors.border, FolioShapes.Md)
                .padding(horizontal = 13.dp, vertical = 10.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            if (value.isEmpty()) {
                Text(
                    text = placeholder,
                    style = FolioTypography.Meta,
                    color = colors.textTertiary,
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                visualTransformation = visualTransformation,
                keyboardOptions = keyboardOptions,
                textStyle = FolioTypography.Meta.copy(fontSize = 13.sp, color = colors.text),
                cursorBrush = SolidColor(colors.primary),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(testTag),
            )
        }
        if (errorText != null) {
            Text(
                text = errorText,
                style = FolioTypography.Meta,
                color = colors.error,
                modifier = Modifier.testTag(errorTag),
            )
        }
    }
}

@Composable
private fun SignOutConfirmContent(
    signingOut: Boolean,
    actions: AccountActions,
    modifier: Modifier = Modifier,
) {
    val colors = FolioTheme.colors
    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("account_sign_out_dialog"),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = stringResource(R.string.account_sign_out_dialog_title),
            style = FolioTypography.TitlePhone,
            color = colors.text,
        )
        Text(
            text = stringResource(R.string.account_sign_out_dialog_message),
            style = FolioTypography.Body,
            color = colors.textSecondary,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            FolioButton(
                text = stringResource(R.string.account_sign_out_cancel),
                onClick = actions.onDismissSignOutConfirm,
                variant = FolioButtonVariant.Tonal,
                enabled = !signingOut,
                modifier = Modifier
                    .weight(1f)
                    .testTag("sign_out_cancel"),
            )
            FolioButton(
                text = stringResource(R.string.account_sign_out_confirm),
                onClick = actions.onConfirmSignOut,
                enabled = !signingOut,
                modifier = Modifier
                    .weight(1f)
                    .testTag("sign_out_confirm"),
            )
        }
    }
}

@Composable
private fun uconfigSummary(config: SiteConfigSummary): String {
    val parts = ArrayList<String>()
    config.imageSize?.takeIf { it.isNotBlank() }?.let {
        parts += stringResource(R.string.account_uconfig_image_size, it)
    }
    config.resultCount?.takeIf { it.isNotBlank() }?.let {
        parts += stringResource(R.string.account_uconfig_result_count, it)
    }
    config.layoutMode?.takeIf { it.isNotBlank() }?.let {
        parts += stringResource(R.string.account_uconfig_layout, it)
    }
    config.excludedLanguages?.takeIf { it.isNotBlank() }?.let {
        parts += stringResource(R.string.account_uconfig_excluded, it)
    }
    return if (parts.isEmpty()) {
        stringResource(R.string.account_uconfig_default)
    } else {
        parts.joinToString(stringResource(R.string.account_uconfig_sep))
    }
}

internal fun SiteChoice.labelRes(): Int = when (this) {
    SiteChoice.EHENTAI -> R.string.account_site_ehentai
    SiteChoice.EXHENTAI -> R.string.account_site_exhentai
}

internal fun ManualFieldError.messageRes(): Int = when (this) {
    ManualFieldError.EMPTY -> R.string.account_manual_error_empty
    ManualFieldError.INVALID_MEMBER_ID -> R.string.account_manual_error_member_id
    ManualFieldError.INVALID_PASS_HASH -> R.string.account_manual_error_pass_hash
}

internal fun AppError.messageRes(): Int = when (this) {
    is AppError.Network -> R.string.account_error_network
    AppError.Timeout -> R.string.account_error_timeout
    is AppError.Http -> R.string.account_error_http
    is AppError.RateLimited -> R.string.account_error_rate_limited
    is AppError.AuthRequired -> R.string.account_error_auth_required
    is AppError.SiteChallenge -> R.string.account_error_site_challenge
    is AppError.Parse -> R.string.account_error_parse
    is AppError.Decode -> R.string.account_error_decode
    is AppError.Storage -> R.string.account_error_storage
    AppError.Offline -> R.string.account_error_offline
    AppError.Cancelled -> R.string.account_error_cancelled
}
