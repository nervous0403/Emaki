package com.emaki.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.emaki.core.designsystem.components.FolioButton
import com.emaki.core.designsystem.components.FolioButtonVariant
import com.emaki.core.designsystem.theme.FolioShapes
import com.emaki.core.designsystem.theme.FolioTheme
import com.emaki.core.designsystem.theme.FolioTypography
import com.emaki.core.designsystem.theme.hairlineBorder

@Composable
internal fun SettingsTextField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    testTag: String,
    modifier: Modifier = Modifier,
    errorText: String? = null,
    errorTag: String? = null,
    singleLine: Boolean = true,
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
                .then(if (singleLine) Modifier.heightIn(min = 44.dp) else Modifier.heightIn(min = 96.dp))
                .clip(FolioShapes.Md)
                .background(colors.card)
                .hairlineBorder(if (errorText != null) colors.error else colors.border, FolioShapes.Md)
                .padding(horizontal = 13.dp, vertical = 10.dp),
            contentAlignment = if (singleLine) Alignment.CenterStart else Alignment.TopStart,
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
                singleLine = singleLine,
                maxLines = if (singleLine) 1 else 6,
                keyboardOptions = keyboardOptions,
                textStyle = FolioTypography.Meta.copy(
                    fontSize = 13.sp,
                    color = colors.text,
                    lineHeight = if (singleLine) 18.sp else 19.sp,
                ),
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
                modifier = if (errorTag != null) Modifier.testTag(errorTag) else Modifier,
            )
        }
    }
}

@Composable
internal fun DohEditorContent(
    state: DohEditorState,
    actions: SettingsActions,
    modifier: Modifier = Modifier,
) {
    val colors = FolioTheme.colors
    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .testTag("settings_doh_editor"),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = stringResource(R.string.settings_doh_editor_title),
            style = FolioTypography.TitlePhone,
            color = colors.text,
        )
        Text(
            text = stringResource(R.string.settings_doh_editor_desc),
            style = FolioTypography.Meta,
            color = colors.textSecondary,
        )
        SettingsTextField(
            label = stringResource(R.string.settings_network_doh_endpoint),
            value = state.endpoint,
            onValueChange = actions.onDohDraftChange,
            placeholder = stringResource(R.string.settings_doh_input_hint),
            testTag = "settings_doh_input",
            errorText = state.problem?.let { stringResource(it.messageRes()) },
            errorTag = "settings_doh_error",
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            FolioButton(
                text = stringResource(R.string.settings_dialog_cancel),
                onClick = actions.onDismissDohEditor,
                variant = FolioButtonVariant.Tonal,
                modifier = Modifier
                    .weight(1f)
                    .testTag("settings_doh_cancel"),
            )
            FolioButton(
                text = stringResource(R.string.settings_dialog_save),
                onClick = actions.onSubmitDohEditor,
                modifier = Modifier
                    .weight(1f)
                    .testTag("settings_doh_save"),
            )
        }
    }
}

@Composable
internal fun ProxyEditorContent(
    state: ProxyEditorState,
    actions: SettingsActions,
    modifier: Modifier = Modifier,
) {
    val colors = FolioTheme.colors
    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .testTag("settings_proxy_editor"),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = stringResource(R.string.settings_proxy_editor_title),
            style = FolioTypography.TitlePhone,
            color = colors.text,
        )
        Text(
            text = stringResource(R.string.settings_proxy_editor_desc),
            style = FolioTypography.Meta,
            color = colors.textSecondary,
        )
        SettingsTextField(
            label = stringResource(R.string.settings_proxy_host_label),
            value = state.host,
            onValueChange = actions.onProxyHostChange,
            placeholder = stringResource(R.string.settings_proxy_host_hint),
            testTag = "settings_proxy_host_input",
            errorText = if (state.hostBlank) {
                stringResource(R.string.settings_proxy_error_host_blank)
            } else {
                null
            },
            errorTag = "settings_proxy_host_error",
        )
        SettingsTextField(
            label = stringResource(R.string.settings_proxy_port_label),
            value = state.port,
            onValueChange = actions.onProxyPortChange,
            placeholder = stringResource(R.string.settings_proxy_port_hint),
            testTag = "settings_proxy_port_input",
            errorText = when {
                state.portBlank -> stringResource(R.string.settings_proxy_error_port_blank)
                state.portInvalid -> stringResource(R.string.settings_proxy_error_port_invalid)
                else -> null
            },
            errorTag = "settings_proxy_port_error",
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            FolioButton(
                text = stringResource(R.string.settings_dialog_cancel),
                onClick = actions.onDismissProxyEditor,
                variant = FolioButtonVariant.Tonal,
                modifier = Modifier
                    .weight(1f)
                    .testTag("settings_proxy_cancel"),
            )
            FolioButton(
                text = stringResource(R.string.settings_dialog_save),
                onClick = actions.onSubmitProxyEditor,
                modifier = Modifier
                    .weight(1f)
                    .testTag("settings_proxy_save"),
            )
        }
    }
}

@Composable
internal fun HostsEditorContent(
    state: HostsEditorState,
    actions: SettingsActions,
    modifier: Modifier = Modifier,
) {
    val colors = FolioTheme.colors
    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .testTag("settings_hosts_editor"),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = stringResource(R.string.settings_hosts_editor_title),
            style = FolioTypography.TitlePhone,
            color = colors.text,
        )
        Text(
            text = stringResource(R.string.settings_hosts_editor_desc),
            style = FolioTypography.Meta,
            color = colors.textSecondary,
        )
        SettingsTextField(
            label = stringResource(R.string.settings_network_hosts_entries),
            value = state.text,
            onValueChange = actions.onHostsDraftChange,
            placeholder = stringResource(R.string.settings_hosts_input_hint),
            testTag = "settings_hosts_input",
            singleLine = false,
            errorText = if (state.invalidLines.isNotEmpty()) {
                stringResource(
                    R.string.settings_hosts_error_lines,
                    state.invalidLines.joinToString("、"),
                )
            } else {
                null
            },
            errorTag = "settings_hosts_error",
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            FolioButton(
                text = stringResource(R.string.settings_dialog_cancel),
                onClick = actions.onDismissHostsEditor,
                variant = FolioButtonVariant.Tonal,
                modifier = Modifier
                    .weight(1f)
                    .testTag("settings_hosts_cancel"),
            )
            FolioButton(
                text = stringResource(R.string.settings_dialog_save),
                onClick = actions.onSubmitHostsEditor,
                modifier = Modifier
                    .weight(1f)
                    .testTag("settings_hosts_save"),
            )
        }
    }
}

@Composable
internal fun SettingsConfirmContent(
    state: SettingsUiState,
    actions: SettingsActions,
    modifier: Modifier = Modifier,
) {
    val colors = FolioTheme.colors
    val action = state.confirmAction ?: return
    val title = when (action) {
        SettingsConfirmAction.CLEAR_CACHE -> stringResource(R.string.settings_confirm_clear_cache_title)
        SettingsConfirmAction.CLEAR_HISTORY -> stringResource(R.string.settings_confirm_clear_history_title)
        SettingsConfirmAction.CLEAN_ORPHANS -> stringResource(R.string.settings_confirm_clean_orphans_title)
        SettingsConfirmAction.UNBLOCK_ALL_UPLOADERS ->
            stringResource(R.string.settings_confirm_unblock_all_uploaders_title)
    }
    val message = when (action) {
        SettingsConfirmAction.CLEAR_CACHE -> stringResource(R.string.settings_confirm_clear_cache_message)
        SettingsConfirmAction.CLEAR_HISTORY -> stringResource(R.string.settings_confirm_clear_history_message)
        SettingsConfirmAction.CLEAN_ORPHANS -> stringResource(R.string.settings_confirm_clean_orphans_message)
        SettingsConfirmAction.UNBLOCK_ALL_UPLOADERS ->
            stringResource(R.string.settings_confirm_unblock_all_uploaders_message)
    }
    val actionLabel = when (action) {
        SettingsConfirmAction.CLEAR_CACHE -> stringResource(R.string.settings_confirm_clear_cache_action)
        SettingsConfirmAction.CLEAR_HISTORY -> stringResource(R.string.settings_confirm_clear_history_action)
        SettingsConfirmAction.CLEAN_ORPHANS -> stringResource(R.string.settings_confirm_clean_orphans_action)
        SettingsConfirmAction.UNBLOCK_ALL_UPLOADERS ->
            stringResource(R.string.settings_confirm_unblock_all_uploaders_action)
    }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("settings_confirm_dialog"),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = title,
            style = FolioTypography.TitlePhone,
            color = colors.text,
        )
        Text(
            text = message,
            style = FolioTypography.Body,
            color = colors.textSecondary,
            modifier = Modifier.testTag("settings_confirm_message"),
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            FolioButton(
                text = stringResource(R.string.settings_dialog_cancel),
                onClick = actions.onDismissConfirm,
                variant = FolioButtonVariant.Tonal,
                enabled = !state.confirmBusy,
                modifier = Modifier
                    .weight(1f)
                    .testTag("settings_confirm_cancel"),
            )
            FolioButton(
                text = if (state.confirmBusy) {
                    stringResource(R.string.settings_confirm_busy)
                } else {
                    actionLabel
                },
                onClick = actions.onConfirmAction,
                enabled = !state.confirmBusy,
                modifier = Modifier
                    .weight(1f)
                    .testTag("settings_confirm_action"),
            )
        }
    }
}

@Composable
internal fun SettingsExportContent(
    payload: String,
    actions: SettingsActions,
    modifier: Modifier = Modifier,
) {
    val colors = FolioTheme.colors
    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("settings_export_dialog"),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = stringResource(R.string.settings_export_dialog_title),
            style = FolioTypography.TitlePhone,
            color = colors.text,
        )
        Text(
            text = stringResource(R.string.settings_export_dialog_desc),
            style = FolioTypography.Meta,
            color = colors.textSecondary,
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 220.dp)
                .clip(FolioShapes.Md)
                .background(colors.card)
                .hairlineBorder(colors.border, FolioShapes.Md)
                .verticalScroll(rememberScrollState())
                .padding(12.dp),
        ) {
            Text(
                text = payload,
                style = FolioTypography.Mono.copy(fontSize = 10.sp, lineHeight = 14.sp),
                color = colors.textSecondary,
                modifier = Modifier.testTag("settings_export_payload"),
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            FolioButton(
                text = stringResource(R.string.settings_dialog_close),
                onClick = actions.onDismissExport,
                variant = FolioButtonVariant.Tonal,
                modifier = Modifier
                    .weight(1f)
                    .testTag("settings_export_close"),
            )
            FolioButton(
                text = stringResource(R.string.settings_export_copy),
                onClick = actions.onCopyExport,
                modifier = Modifier
                    .weight(1f)
                    .testTag("settings_export_copy"),
            )
        }
    }
}

@Composable
internal fun SettingsDiagnosticsExportContent(
    payload: String,
    actions: SettingsActions,
    modifier: Modifier = Modifier,
) {
    val colors = FolioTheme.colors
    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("settings_diagnostics_export_dialog"),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = stringResource(R.string.settings_diagnostics_export_dialog_title),
            style = FolioTypography.TitlePhone,
            color = colors.text,
        )
        Text(
            text = stringResource(R.string.settings_diagnostics_export_dialog_desc),
            style = FolioTypography.Meta,
            color = colors.textSecondary,
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 220.dp)
                .clip(FolioShapes.Md)
                .background(colors.card)
                .hairlineBorder(colors.border, FolioShapes.Md)
                .verticalScroll(rememberScrollState())
                .padding(12.dp),
        ) {
            Text(
                text = payload,
                style = FolioTypography.Mono.copy(fontSize = 10.sp, lineHeight = 14.sp),
                color = colors.textSecondary,
                modifier = Modifier.testTag("settings_diagnostics_export_payload"),
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            FolioButton(
                text = stringResource(R.string.settings_dialog_close),
                onClick = actions.onDismissDiagnosticsExport,
                variant = FolioButtonVariant.Tonal,
                modifier = Modifier
                    .weight(1f)
                    .testTag("settings_diagnostics_export_close"),
            )
            FolioButton(
                text = stringResource(R.string.settings_export_copy),
                onClick = actions.onCopyDiagnosticsExport,
                modifier = Modifier
                    .weight(1f)
                    .testTag("settings_diagnostics_export_copy"),
            )
        }
    }
}

@Composable
internal fun ImportDialogContent(
    state: ImportDialogState,
    actions: SettingsActions,
    modifier: Modifier = Modifier,
) {
    val colors = FolioTheme.colors
    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .testTag("settings_import_dialog"),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = stringResource(R.string.settings_import_dialog_title),
            style = FolioTypography.TitlePhone,
            color = colors.text,
        )
        Text(
            text = stringResource(R.string.settings_import_dialog_desc),
            style = FolioTypography.Meta,
            color = colors.textSecondary,
        )
        SettingsTextField(
            label = stringResource(R.string.settings_import_dialog_title),
            value = state.text,
            onValueChange = actions.onImportDraftChange,
            placeholder = stringResource(R.string.settings_import_input_hint),
            testTag = "settings_import_input",
            singleLine = false,
            errorText = state.error?.let { stringResource(it.messageRes()) },
            errorTag = "settings_import_error",
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            FolioButton(
                text = stringResource(R.string.settings_dialog_cancel),
                onClick = actions.onDismissImport,
                variant = FolioButtonVariant.Tonal,
                enabled = !state.importing,
                modifier = Modifier
                    .weight(1f)
                    .testTag("settings_import_cancel"),
            )
            FolioButton(
                text = stringResource(
                    if (state.importing) R.string.settings_confirm_busy else R.string.settings_import_submit,
                ),
                onClick = actions.onSubmitImport,
                enabled = !state.importing,
                modifier = Modifier
                    .weight(1f)
                    .testTag("settings_import_submit"),
            )
        }
    }
}

@androidx.annotation.StringRes
internal fun SettingsImportError.messageRes(): Int = when (this) {
    SettingsImportError.EMPTY -> R.string.settings_import_error_empty
    SettingsImportError.MALFORMED -> R.string.settings_import_error_malformed
    SettingsImportError.UNSUPPORTED_VERSION -> R.string.settings_import_error_version
    SettingsImportError.NO_SETTINGS -> R.string.settings_import_error_no_settings
    SettingsImportError.INVALID_VALUES -> R.string.settings_import_error_invalid_values
    SettingsImportError.FAILED -> R.string.settings_import_error_failed
}

@Composable
internal fun BackupImportDialogContent(
    state: BackupImportDialogState,
    actions: SettingsActions,
    modifier: Modifier = Modifier,
) {
    val colors = FolioTheme.colors
    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .testTag("settings_backup_import_dialog"),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = stringResource(R.string.settings_backup_import_dialog_title),
            style = FolioTypography.TitlePhone,
            color = colors.text,
        )
        Text(
            text = stringResource(R.string.settings_backup_import_dialog_desc),
            style = FolioTypography.Meta,
            color = colors.textSecondary,
        )
        state.fileName?.takeIf { it.isNotBlank() }?.let { name ->
            Text(
                text = stringResource(R.string.settings_backup_import_file, name),
                style = FolioTypography.Mono.copy(fontSize = 11.sp),
                color = colors.textTertiary,
                modifier = Modifier.testTag("settings_backup_import_file"),
            )
        }
        if (state.error != null) {
            Text(
                text = stringResource(state.error.messageRes()),
                style = FolioTypography.Meta,
                color = colors.error,
                modifier = Modifier.testTag("settings_backup_import_error"),
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            FolioButton(
                text = stringResource(R.string.settings_dialog_cancel),
                onClick = actions.onDismissBackupImport,
                variant = FolioButtonVariant.Tonal,
                enabled = !state.busy,
                modifier = Modifier
                    .weight(1f)
                    .testTag("settings_backup_import_cancel"),
            )
            FolioButton(
                text = stringResource(
                    if (state.busy) R.string.settings_confirm_busy else R.string.settings_backup_import_confirm,
                ),
                onClick = actions.onSubmitBackupImport,
                enabled = !state.busy,
                modifier = Modifier
                    .weight(1f)
                    .testTag("settings_backup_import_submit"),
            )
        }
    }
}

@Composable
internal fun BlockedUploadersDialogContent(
    state: SettingsUiState,
    actions: SettingsActions,
    modifier: Modifier = Modifier,
) {
    val colors = FolioTheme.colors
    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("settings_blocked_uploaders_dialog"),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = stringResource(R.string.settings_blocked_uploaders_title),
            style = FolioTypography.TitlePhone,
            color = colors.text,
        )
        Text(
            text = stringResource(R.string.settings_blocked_uploaders_desc),
            style = FolioTypography.Meta,
            color = colors.textSecondary,
        )
        if (state.blockedUploaders.isEmpty()) {
            Text(
                text = stringResource(R.string.settings_blocked_uploaders_empty),
                style = FolioTypography.Meta,
                color = colors.textTertiary,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 12.dp)
                    .testTag("settings_blocked_uploaders_empty"),
            )
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 280.dp)
                    .verticalScroll(rememberScrollState())
                    .testTag("settings_blocked_uploaders_list"),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                state.blockedUploaders.forEach { uploader ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_blocked_uploader_$uploader"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = uploader,
                            style = FolioTypography.Label,
                            color = colors.text,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        FolioButton(
                            text = stringResource(R.string.settings_blocked_uploaders_unblock),
                            onClick = { actions.onUnblockUploader(uploader) },
                            variant = FolioButtonVariant.Tonal,
                            modifier = Modifier.testTag("settings_blocked_uploader_unblock_$uploader"),
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            FolioButton(
                text = stringResource(R.string.settings_blocked_uploaders_unblock_all),
                onClick = actions.onRequestUnblockAllUploaders,
                variant = FolioButtonVariant.Tonal,
                enabled = state.blockedUploaders.isNotEmpty() && !state.confirmBusy,
                modifier = Modifier
                    .weight(1f)
                    .testTag("settings_blocked_uploaders_unblock_all"),
            )
            FolioButton(
                text = stringResource(R.string.settings_blocked_uploaders_close),
                onClick = actions.onDismissBlockedUploaders,
                modifier = Modifier
                    .weight(1f)
                    .testTag("settings_blocked_uploaders_close"),
            )
        }
    }
}

@Composable
internal fun StorageMigrationDialogContent(
    state: StorageMigrationDialogState,
    actions: SettingsActions,
    modifier: Modifier = Modifier,
) {
    val colors = FolioTheme.colors
    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .testTag("settings_storage_migration_dialog"),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = stringResource(R.string.settings_storage_migration_title),
            style = FolioTypography.TitlePhone,
            color = colors.text,
        )
        Text(
            text = stringResource(R.string.settings_storage_migration_desc),
            style = FolioTypography.Meta,
            color = colors.textSecondary,
        )
        Text(
            text = "content://…/${customStorageLabel(state.treeUri)}",
            style = FolioTypography.Mono.copy(fontSize = 11.sp),
            color = colors.textTertiary,
            modifier = Modifier.testTag("settings_storage_migration_target"),
        )
        if (state.error != null) {
            Text(
                text = stringResource(state.error.messageRes()),
                style = FolioTypography.Meta,
                color = colors.error,
                modifier = Modifier.testTag("settings_storage_migration_error"),
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            FolioButton(
                text = stringResource(R.string.settings_dialog_cancel),
                onClick = actions.onDismissStorageMigration,
                variant = FolioButtonVariant.Tonal,
                enabled = !state.busy,
                modifier = Modifier
                    .weight(1f)
                    .testTag("settings_storage_migration_cancel"),
            )
            FolioButton(
                text = stringResource(
                    if (state.busy) R.string.settings_confirm_busy else R.string.settings_storage_migration_confirm,
                ),
                onClick = actions.onConfirmStorageMigration,
                enabled = !state.busy,
                modifier = Modifier
                    .weight(1f)
                    .testTag("settings_storage_migration_confirm"),
            )
        }
    }
}

@androidx.annotation.StringRes
internal fun BackupImportError.messageRes(): Int = when (this) {
    BackupImportError.EMPTY -> R.string.settings_backup_import_error_empty
    BackupImportError.MALFORMED -> R.string.settings_backup_import_error_malformed
    BackupImportError.UNSUPPORTED_VERSION -> R.string.settings_backup_import_error_version
    BackupImportError.CHECKSUM_MISMATCH -> R.string.settings_backup_import_error_checksum
    BackupImportError.NO_DATA -> R.string.settings_backup_import_error_no_data
    BackupImportError.INVALID_VALUES -> R.string.settings_backup_import_error_invalid_values
    BackupImportError.FAILED -> R.string.settings_backup_import_error_failed
}

@androidx.annotation.StringRes
internal fun StorageMigrationError.messageRes(): Int = when (this) {
    StorageMigrationError.INVALID_TREE_URI -> R.string.settings_storage_migration_error_invalid_uri
    StorageMigrationError.NO_COMPLETED_DOWNLOADS -> R.string.settings_storage_migration_error_no_downloads
    StorageMigrationError.SAF_UNAVAILABLE -> R.string.settings_storage_migration_error_saf_unavailable
    StorageMigrationError.SOURCE_MISSING -> R.string.settings_storage_migration_error_source_missing
    StorageMigrationError.WRITE_FAILED -> R.string.settings_storage_migration_error_write_failed
    StorageMigrationError.VERIFY_FAILED -> R.string.settings_storage_migration_error_verify_failed
    StorageMigrationError.RECORD_FAILED -> R.string.settings_storage_migration_error_record_failed
    StorageMigrationError.FAILED -> R.string.settings_storage_migration_error_failed
}
