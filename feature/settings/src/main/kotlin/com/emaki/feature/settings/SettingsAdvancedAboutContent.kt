package com.emaki.feature.settings

import androidx.compose.foundation.background
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.emaki.core.designsystem.components.FolioButton
import com.emaki.core.designsystem.components.FolioButtonVariant
import com.emaki.core.designsystem.components.FolioIconButton
import com.emaki.core.designsystem.components.FolioSettingRow
import com.emaki.core.designsystem.components.FolioSettingSwitchRow
import com.emaki.core.designsystem.icons.FolioIcons
import com.emaki.core.designsystem.theme.FolioShapes
import com.emaki.core.designsystem.theme.FolioTheme
import com.emaki.core.designsystem.theme.FolioTypography
import com.emaki.core.designsystem.theme.HairlineBorder
import com.emaki.core.designsystem.theme.hairlineBorder
import com.emaki.domain.update.EmakiProject

@Composable
internal fun SettingsAdvancedContent(
    state: SettingsUiState,
    actions: SettingsActions,
    isDebugBuild: Boolean,
    modifier: Modifier = Modifier,
) {
    val pending = state.pendingScrollTarget
    val consume = actions.onScrollTargetConsumed
    Column(modifier = modifier.fillMaxWidth()) {
        SettingsGroupHeader(stringResource(R.string.settings_advanced_section_transfer))
        FolioSettingRow(
            title = stringResource(R.string.settings_advanced_export),
            subtitle = stringResource(R.string.settings_advanced_export_sub),
            value = stringResource(R.string.settings_advanced_export_value),
            icon = FolioIcons.Upload,
            onClick = actions.onOpenExport,
            showDivider = true,
            modifier = Modifier
                .testTag("settings_row_advanced_export")
                .searchTarget("advanced_export", pending, consume),
        )
        FolioSettingRow(
            title = stringResource(R.string.settings_advanced_import),
            subtitle = stringResource(R.string.settings_advanced_import_sub),
            icon = FolioIcons.Download,
            onClick = actions.onOpenImport,
            showDivider = false,
            modifier = Modifier
                .testTag("settings_row_advanced_import")
                .searchTarget("advanced_import", pending, consume),
        )

        SettingsGroupHeader(stringResource(R.string.settings_advanced_section_backup))
        FolioSettingRow(
            title = stringResource(R.string.settings_advanced_backup_export),
            subtitle = stringResource(R.string.settings_advanced_backup_export_sub),
            value = if (state.backupBusy) {
                stringResource(R.string.settings_advanced_backup_busy)
            } else {
                stringResource(R.string.settings_advanced_backup_export_value)
            },
            icon = FolioIcons.Upload,
            onClick = actions.onRequestBackupExport,
            showDivider = true,
            modifier = Modifier
                .testTag("settings_row_advanced_backup_export")
                .searchTarget("advanced_backup_export", pending, consume),
        )
        FolioSettingRow(
            title = stringResource(R.string.settings_advanced_backup_import),
            subtitle = stringResource(R.string.settings_advanced_backup_import_sub),
            icon = FolioIcons.Download,
            onClick = actions.onOpenBackupImport,
            showDivider = false,
            modifier = Modifier
                .testTag("settings_row_advanced_backup_import")
                .searchTarget("advanced_backup_import", pending, consume),
        )

        SettingsGroupHeader(stringResource(R.string.settings_advanced_section_storage))
        StorageUsageCard(
            state = state,
            actions = actions,
            modifier = Modifier.searchTarget("advanced_storage_usage", pending, consume),
        )

        SettingsGroupHeader(stringResource(R.string.settings_advanced_section_filter))
        FolioSettingRow(
            title = stringResource(R.string.settings_advanced_blocked_uploaders),
            subtitle = stringResource(R.string.settings_advanced_blocked_uploaders_sub),
            value = if (state.blockedUploaders.isEmpty()) {
                stringResource(R.string.settings_advanced_blocked_uploaders_value_none)
            } else {
                stringResource(R.string.settings_advanced_blocked_uploaders_value, state.blockedUploaders.size)
            },
            icon = FolioIcons.Filter,
            onClick = actions.onOpenBlockedUploaders,
            showDivider = false,
            modifier = Modifier
                .testTag("settings_row_advanced_blocked_uploaders")
                .searchTarget("advanced_blocked_uploaders", pending, consume),
        )

        SettingsGroupHeader(stringResource(R.string.settings_advanced_section_cleanup))
        FolioSettingRow(
            title = stringResource(R.string.settings_advanced_clear_cache),
            subtitle = stringResource(R.string.settings_advanced_clear_cache_sub),
            icon = FolioIcons.Trash,
            onClick = actions.onRequestClearCache,
            showDivider = true,
            modifier = Modifier
                .testTag("settings_row_advanced_clear_cache")
                .searchTarget("advanced_clear_cache", pending, consume),
        )
        FolioSettingRow(
            title = stringResource(R.string.settings_advanced_clear_history),
            subtitle = stringResource(R.string.settings_advanced_clear_history_sub),
            icon = FolioIcons.Clock,
            onClick = actions.onRequestClearHistory,
            showDivider = true,
            modifier = Modifier
                .testTag("settings_row_advanced_clear_history")
                .searchTarget("advanced_clear_history", pending, consume),
        )
        FolioSettingRow(
            title = stringResource(R.string.settings_advanced_clean_orphans),
            subtitle = stringResource(R.string.settings_advanced_clean_orphans_sub),
            value = if (state.storageUsage.orphanFiles == 0 && state.storageUsage.orphanBytes == 0L) {
                stringResource(R.string.settings_advanced_clean_orphans_value_none)
            } else {
                stringResource(
                    R.string.settings_advanced_clean_orphans_value,
                    state.storageUsage.orphanFiles,
                    formatStorageBytes(state.storageUsage.orphanBytes),
                )
            },
            icon = FolioIcons.Trash,
            onClick = actions.onRequestCleanOrphans,
            showDivider = false,
            modifier = Modifier
                .testTag("settings_row_advanced_clean_orphans")
                .searchTarget("advanced_clean_orphans", pending, consume),
        )

        SettingsGroupHeader(stringResource(R.string.settings_advanced_section_diagnostics))
        FolioSettingRow(
            title = stringResource(R.string.settings_advanced_diagnostics_export),
            subtitle = stringResource(R.string.settings_advanced_diagnostics_export_sub),
            value = stringResource(R.string.settings_advanced_diagnostics_export_value),
            icon = FolioIcons.Download,
            onClick = actions.onOpenDiagnosticsExport,
            showDivider = false,
            modifier = Modifier
                .testTag("settings_row_advanced_diagnostics_export")
                .searchTarget("advanced_diagnostics_export", pending, consume),
        )

        SettingsGroupHeader(stringResource(R.string.settings_advanced_section_experimental))
        FolioSettingSwitchRow(
            title = stringResource(R.string.settings_advanced_verbose_logging),
            subtitle = stringResource(R.string.settings_advanced_verbose_logging_sub),
            checked = state.advanced.verboseNetworkLogging,
            onCheckedChange = actions.onSetVerboseLogging,
            switchModifier = Modifier.testTag("settings_advanced_verbose_logging"),
            showDivider = true,
            modifier = Modifier
                .testTag("settings_row_advanced_verbose_logging")
                .searchTarget("advanced_verbose_logging", pending, consume),
        )
        FolioSettingRow(
            title = stringResource(R.string.settings_advanced_build_type),
            subtitle = stringResource(R.string.settings_advanced_build_type_sub),
            value = stringResource(
                if (isDebugBuild) R.string.settings_advanced_build_debug else R.string.settings_advanced_build_release,
            ),
            icon = FolioIcons.Info,
            showDivider = false,
            modifier = Modifier.testTag("settings_row_advanced_build_type"),
        )
        Spacer(Modifier.height(4.dp))
    }
}

@Composable
private fun StorageUsageCard(
    state: SettingsUiState,
    actions: SettingsActions,
    modifier: Modifier = Modifier,
) {
    val colors = FolioTheme.colors
    val usage = state.storageUsage
    val orphansEmpty = usage.orphanFiles == 0 && usage.orphanBytes == 0L
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(FolioShapes.Card)
            .background(colors.surface)
            .hairlineBorder(colors.border, FolioShapes.Card)
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .testTag("settings_storage_usage_card"),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.settings_storage_usage_title),
                    style = FolioTypography.Label.copy(fontWeight = FontWeight.W600),
                    color = colors.text,
                )
                Text(
                    text = stringResource(R.string.settings_storage_usage_sub),
                    style = FolioTypography.Meta.copy(fontSize = 11.sp, lineHeight = 15.sp),
                    color = colors.textTertiary,
                )
            }
            FolioIconButton(
                icon = FolioIcons.Refresh,
                contentDescription = stringResource(R.string.settings_storage_usage_refresh),
                onClick = actions.onRefreshStorageUsage,
                modifier = Modifier.testTag("settings_storage_usage_refresh"),
            )
        }
        HorizontalDivider(thickness = HairlineBorder.Width, color = colors.border)
        StorageUsageRow(
            rowTag = "settings_storage_usage_download",
            label = stringResource(R.string.settings_storage_usage_download),
            value = formatStorageBytes(usage.downloadBytes),
        )
        StorageUsageRow(
            rowTag = "settings_storage_usage_cache",
            label = stringResource(R.string.settings_storage_usage_cache),
            value = formatStorageBytes(usage.cacheBytes),
        )
        StorageUsageRow(
            rowTag = "settings_storage_usage_database",
            label = stringResource(R.string.settings_storage_usage_database),
            value = formatStorageBytes(usage.databaseBytes),
        )
        StorageUsageRow(
            rowTag = "settings_storage_usage_apk",
            label = stringResource(R.string.settings_storage_usage_apk),
            value = formatStorageBytes(usage.apkBytes),
        )
        HorizontalDivider(thickness = HairlineBorder.Width, color = colors.border)
        StorageUsageRow(
            rowTag = "settings_storage_usage_total",
            label = stringResource(R.string.settings_storage_usage_total),
            value = formatStorageBytes(usage.totalBytes),
            emphasize = true,
        )
        Text(
            text = if (orphansEmpty) {
                stringResource(R.string.settings_storage_usage_orphans_none)
            } else {
                stringResource(
                    R.string.settings_storage_usage_orphans,
                    usage.orphanFiles,
                    formatStorageBytes(usage.orphanBytes),
                )
            },
            style = FolioTypography.Meta.copy(fontSize = 11.sp, lineHeight = 15.sp),
            color = if (orphansEmpty) colors.textTertiary else colors.textSecondary,
            modifier = Modifier.testTag("settings_storage_usage_orphans"),
        )
    }
}

@Composable
private fun StorageUsageRow(
    rowTag: String,
    label: String,
    value: String,
    emphasize: Boolean = false,
) {
    val colors = FolioTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(rowTag),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = FolioTypography.Meta.copy(
                fontWeight = if (emphasize) FontWeight.W600 else FontWeight.Normal,
            ),
            color = if (emphasize) colors.text else colors.textSecondary,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = value,
            style = FolioTypography.Mono.copy(
                fontSize = 12.sp,
                fontWeight = if (emphasize) FontWeight.W600 else FontWeight.Normal,
            ),
            color = if (emphasize) colors.text else colors.textSecondary,
            modifier = Modifier.testTag("${rowTag}_value"),
        )
    }
}

@Composable
internal fun SettingsAboutContent(
    state: SettingsUiState,
    actions: SettingsActions,
    appVersionName: String,
    appVersionCode: Int,
    isDebugBuild: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = FolioTheme.colors
    val pending = state.pendingScrollTarget
    val consume = actions.onScrollTargetConsumed
    val buildLabel = stringResource(
        if (isDebugBuild) R.string.settings_advanced_build_debug else R.string.settings_advanced_build_release,
    )
    Column(modifier = modifier.fillMaxWidth()) {
        Spacer(Modifier.height(16.dp))
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(FolioShapes.Card)
                .background(colors.surface)
                .hairlineBorder(colors.border, FolioShapes.Card)
                .padding(16.dp)
                .testTag("settings_about_header"),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                AboutBrandMark(
                    modifier = Modifier
                        .size(38.dp)
                        .testTag("settings_about_project_icon"),
                )
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "Emaki",
                        style = FolioTypography.Section,
                        color = colors.text,
                    )
                    Text(
                        text = stringResource(R.string.settings_about_app_tagline),
                        style = FolioTypography.Meta,
                        color = colors.textSecondary,
                    )
                }
            }
            Text(
                text = stringResource(
                    R.string.settings_about_version_value,
                    appVersionName.ifBlank { "—" },
                    buildLabel,
                ),
                style = FolioTypography.Mono.copy(fontSize = 12.sp),
                color = colors.textSecondary,
                modifier = Modifier.testTag("settings_about_header_version"),
            )
        }

        SettingsGroupHeader(stringResource(R.string.settings_about_section_build))
        FolioSettingRow(
            title = stringResource(R.string.settings_about_version),
            value = appVersionName.ifBlank { "—" },
            icon = FolioIcons.Info,
            showDivider = true,
            modifier = Modifier
                .testTag("settings_about_version")
                .searchTarget("about_version", pending, consume),
        )
        FolioSettingRow(
            title = stringResource(R.string.settings_about_version_code),
            value = if (appVersionCode > 0) appVersionCode.toString() else "—",
            showDivider = true,
            modifier = Modifier.testTag("settings_about_version_code"),
        )
        FolioSettingRow(
            title = stringResource(R.string.settings_about_build),
            value = buildLabel,
            showDivider = true,
            modifier = Modifier.testTag("settings_about_build"),
        )
        FolioSettingRow(
            title = stringResource(R.string.settings_about_license_row),
            value = OpenSourceLicenses.APP_LICENSE,
            showDivider = false,
            modifier = Modifier.testTag("settings_about_license"),
        )
        FolioSettingRow(
            title = stringResource(R.string.settings_about_check_update),
            subtitle = stringResource(R.string.settings_about_check_update_sub),
            value = if (state.updateChecking) {
                stringResource(R.string.settings_about_checking_update)
            } else {
                stringResource(R.string.settings_about_check_update_value)
            },
            icon = FolioIcons.Refresh,
            onClick = { if (!state.updateChecking) actions.onCheckUpdate() },
            showDivider = false,
            modifier = Modifier
                .testTag("settings_about_check_update")
                .searchTarget("about_check_update", pending, consume),
        )

        SettingsGroupHeader(stringResource(R.string.settings_about_section_privacy))
        AboutBulletListCard(
            items = listOf(
                stringResource(R.string.settings_about_privacy_item_0),
                stringResource(R.string.settings_about_privacy_item_1),
                stringResource(R.string.settings_about_privacy_item_2),
                stringResource(R.string.settings_about_privacy_item_3),
            ),
            modifier = Modifier
                .testTag("settings_about_privacy")
                .searchTarget("about_privacy", pending, consume),
        )

        SettingsGroupHeader(stringResource(R.string.settings_about_section_project))
        FolioSettingRow(
            title = stringResource(R.string.settings_about_project),
            subtitle = stringResource(R.string.settings_about_project_sub),
            value = EmakiProject.REPO_SHORT_NAME,
            icon = FolioIcons.Glob,
            onClick = { actions.onOpenUrl(EmakiProject.REPO_URL) },
            showDivider = false,
            modifier = Modifier.testTag("settings_about_project"),
        )

        SettingsGroupHeader(stringResource(R.string.settings_about_section_licenses))
        Column(
            modifier = Modifier
                .testTag("settings_about_licenses")
                .searchTarget("about_licenses", pending, consume),
        ) {
            OpenSourceLicenses.groups.forEachIndexed { index, group ->
                AboutLicenseRow(
                    group = group,
                    showDivider = index != OpenSourceLicenses.groups.lastIndex,
                )
            }
        }
        Text(
            text = stringResource(R.string.settings_about_update_hint),
            style = FolioTypography.Meta.copy(fontSize = 11.sp, lineHeight = 15.sp),
            color = colors.textTertiary,
            modifier = Modifier.padding(top = 12.dp),
        )
        Spacer(Modifier.height(4.dp))
    }
}

@Composable
internal fun SettingsUpdateAvailableContent(
    state: SettingsUiState,
    actions: SettingsActions,
    appVersionName: String,
    modifier: Modifier = Modifier,
) {
    val release = state.updateAvailable ?: return
    val colors = FolioTheme.colors
    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("settings_update_dialog"),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = stringResource(R.string.settings_update_dialog_title),
            style = FolioTypography.TitlePhone,
            color = colors.text,
        )
        Text(
            text = stringResource(
                R.string.settings_update_dialog_version,
                appVersionName.ifBlank { "—" },
                release.version,
            ),
            style = FolioTypography.Label,
            color = colors.textSecondary,
            modifier = Modifier.testTag("settings_update_dialog_version"),
        )
        release.notes?.takeIf { it.isNotBlank() }?.let { notes ->
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 160.dp)
                    .clip(FolioShapes.Md)
                    .background(colors.card)
                    .hairlineBorder(colors.border, FolioShapes.Md)
                    .verticalScroll(rememberScrollState())
                    .padding(12.dp),
            ) {
                Text(
                    text = notes,
                    style = FolioTypography.Meta.copy(fontSize = 11.sp, lineHeight = 16.sp),
                    color = colors.textSecondary,
                    modifier = Modifier.testTag("settings_update_dialog_notes"),
                )
            }
        }
        Text(
            text = stringResource(R.string.settings_update_dialog_desc),
            style = FolioTypography.Meta,
            color = colors.textSecondary,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            FolioButton(
                text = stringResource(R.string.settings_dialog_close),
                onClick = actions.onDismissUpdateAvailable,
                variant = FolioButtonVariant.Tonal,
                modifier = Modifier
                    .weight(1f)
                    .testTag("settings_update_dialog_close"),
            )
            FolioButton(
                text = stringResource(R.string.settings_update_dialog_open),
                onClick = {
                    actions.onOpenUrl(release.downloadUrl ?: release.releaseUrl ?: EmakiProject.RELEASES_URL)
                },
                modifier = Modifier
                    .weight(1f)
                    .testTag("settings_update_dialog_open"),
            )
        }
    }
}

@Composable
private fun AboutBrandMark(modifier: Modifier = Modifier) {
    val colors = FolioTheme.colors
    Canvas(modifier = modifier) {
        val u = size.width / 108f
        drawRoundRect(color = colors.background, cornerRadius = CornerRadius(12.dp.toPx()))
        val borderWidth = HairlineBorder.Width.toPx()
        drawRoundRect(
            color = colors.border,
            topLeft = Offset(borderWidth / 2f, borderWidth / 2f),
            size = Size(size.width - borderWidth, size.height - borderWidth),
            cornerRadius = CornerRadius(12.dp.toPx() - borderWidth / 2f),
            style = Stroke(width = borderWidth),
        )
        rotate(degrees = -4f) {
            drawRoundRect(
                color = colors.primary,
                topLeft = Offset(36f * u, 36f * u),
                size = Size(36f * u, 36f * u),
                cornerRadius = CornerRadius(5f * u),
            )
            drawRoundRect(
                color = colors.onPrimary,
                topLeft = Offset(39.3f * u, 39.3f * u),
                size = Size(29.4f * u, 29.4f * u),
                cornerRadius = CornerRadius(3f * u),
                style = Stroke(width = 1.5f * u),
            )
            val barRadius = CornerRadius(1.2f * u)
            drawRoundRect(colors.onPrimary, Offset(46.5f * u, 45.5f * u), Size(5f * u, 20f * u), barRadius)
            drawRoundRect(colors.onPrimary, Offset(46.5f * u, 45.5f * u), Size(16f * u, 4.4f * u), barRadius)
            drawRoundRect(colors.onPrimary, Offset(46.5f * u, 53.3f * u), Size(12.5f * u, 4.2f * u), barRadius)
            drawRoundRect(colors.onPrimary, Offset(46.5f * u, 61.1f * u), Size(16f * u, 4.4f * u), barRadius)
        }
    }
}

@Composable
private fun AboutBulletListCard(
    items: List<String>,
    modifier: Modifier = Modifier,
) {
    val colors = FolioTheme.colors
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(FolioShapes.Card)
            .background(colors.surface)
            .hairlineBorder(colors.border, FolioShapes.Card)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items.forEachIndexed { index, item ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_about_privacy_item_$index"),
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
                    text = item,
                    style = FolioTypography.Meta.copy(fontSize = 12.5.sp, lineHeight = 18.sp),
                    color = colors.textSecondary,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun AboutLicenseRow(
    group: OpenSourceLicenseGroup,
    showDivider: Boolean,
) {
    val colors = FolioTheme.colors
    Column(modifier = Modifier.fillMaxWidth().testTag("settings_about_license_${group.id}")) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(1.dp),
            ) {
                Text(
                    text = group.name,
                    style = FolioTypography.Label.copy(fontWeight = FontWeight.W500),
                    color = colors.text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = stringResource(R.string.settings_about_license_libraries, group.libraries.joinToString(" · ")),
                    style = FolioTypography.Meta.copy(fontSize = 11.sp, lineHeight = 15.sp),
                    color = colors.textTertiary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = group.url,
                    style = FolioTypography.Mono.copy(fontSize = 10.sp, lineHeight = 14.sp),
                    color = colors.textTertiary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                text = group.license,
                style = FolioTypography.Mono.copy(fontSize = 11.sp),
                color = colors.textSecondary,
            )
        }
        if (showDivider) {
            HorizontalDivider(thickness = HairlineBorder.Width, color = colors.border)
        }
    }
}
