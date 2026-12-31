package com.emaki.feature.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.emaki.core.designsystem.components.FolioEmptyState
import com.emaki.core.designsystem.components.FolioIconButton
import com.emaki.core.designsystem.components.FolioKicker
import com.emaki.core.designsystem.components.FolioSettingRow
import com.emaki.core.designsystem.components.FolioSettingSegmentedRow
import com.emaki.core.designsystem.components.FolioSettingSliderRow
import com.emaki.core.designsystem.components.FolioSettingSwitchRow
import com.emaki.core.designsystem.components.FolioToastMessage
import com.emaki.core.designsystem.icons.FolioIcons
import com.emaki.core.designsystem.theme.FolioShapes
import com.emaki.core.designsystem.theme.FolioTheme
import com.emaki.core.designsystem.theme.FolioTouchTarget
import com.emaki.core.designsystem.theme.FolioTypography
import com.emaki.core.designsystem.theme.HairlineBorder
import com.emaki.core.designsystem.theme.hairlineBorder
import com.emaki.domain.download.DownloadLabel
import com.emaki.domain.settings.AppLanguage
import com.emaki.domain.settings.AppearanceSettings
import com.emaki.domain.settings.DownloadNamingRule
import com.emaki.domain.settings.DownloadSettings
import com.emaki.domain.settings.PageScaleMode
import com.emaki.domain.settings.TagDisplayMode
import com.emaki.domain.settings.PageTurnAnimation
import com.emaki.domain.settings.PageTurningMode
import com.emaki.domain.settings.ReadingDirection
import com.emaki.domain.settings.ReadingSettings
import com.emaki.domain.settings.ThemeMode
import kotlin.math.roundToInt

internal fun SettingsCategory.icon(): ImageVector = when (this) {
    SettingsCategory.GENERAL -> FolioIcons.Sun
    SettingsCategory.READING -> FolioIcons.Book
    SettingsCategory.DOWNLOAD -> FolioIcons.Download
    SettingsCategory.SITE_NETWORK -> FolioIcons.Glob
    SettingsCategory.ADVANCED -> FolioIcons.Sliders
    SettingsCategory.ABOUT -> FolioIcons.Info
}

private fun SettingsHomeEntry.icon(): ImageVector = when (this) {
    SettingsHomeEntry.APPEARANCE -> FolioIcons.Moon
    SettingsHomeEntry.READING -> FolioIcons.Book
    SettingsHomeEntry.DOWNLOAD -> FolioIcons.Download
    SettingsHomeEntry.SITE -> FolioIcons.Glob
    SettingsHomeEntry.NETWORK -> FolioIcons.Wifi
    SettingsHomeEntry.ADVANCED -> FolioIcons.Sliders
    SettingsHomeEntry.ABOUT -> FolioIcons.Info
}

@StringRes
internal fun settingsCategoryPageSubtitleRes(category: SettingsCategory): Int = when (category) {
    SettingsCategory.GENERAL -> R.string.settings_general_subtitle
    SettingsCategory.READING -> R.string.settings_reading_subtitle
    SettingsCategory.DOWNLOAD -> R.string.settings_download_subtitle
    SettingsCategory.SITE_NETWORK -> R.string.settings_site_network_subtitle
    SettingsCategory.ADVANCED -> R.string.settings_advanced_subtitle
    SettingsCategory.ABOUT -> R.string.settings_about_subtitle
}

@Composable
internal fun SettingsHomeGroups(
    state: SettingsUiState,
    actions: SettingsActions,
    appVersionName: String,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        SettingsHomeLayout.groups.forEach { group ->
            Spacer(Modifier.height(16.dp))
            FolioKicker(text = stringResource(group.titleRes))
            Spacer(Modifier.height(4.dp))
            group.entries.forEachIndexed { index, entry ->
                val value = when (entry) {
                    SettingsHomeEntry.APPEARANCE -> stringResource(state.appearance.themeMode.summaryLabelRes)
                    SettingsHomeEntry.SITE -> stringResource(state.site.labelRes)
                    SettingsHomeEntry.NETWORK -> stringResource(
                        R.string.settings_entry_network_value,
                        stringResource(state.network.imageSource.labelRes),
                        stringResource(
                            if (state.network.dohEnabled) R.string.settings_value_on else R.string.settings_value_off,
                        ),
                    )
                    SettingsHomeEntry.ABOUT -> appVersionName.takeIf { it.isNotBlank() }
                    else -> null
                }
                FolioSettingRow(
                    title = stringResource(entry.titleRes),
                    subtitle = stringResource(entry.subtitleRes),
                    value = value,
                    icon = entry.icon(),
                    onClick = { actions.onOpenCategory(entry.category) },
                    showDivider = index != group.entries.lastIndex,
                    modifier = Modifier.testTag("settings_home_${entry.id}"),
                )
            }
        }
    }
}

@Composable
internal fun SettingsCategoryItem(
    category: SettingsCategory,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = FolioTheme.colors
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(FolioShapes.Md)
            .background(if (selected) colors.card else Color.Transparent)
            .then(if (selected) Modifier.hairlineBorder(colors.border, FolioShapes.Md) else Modifier)
            .selectable(selected = selected, role = Role.Tab, onClick = onClick)
            .testTag("settings_category_${category.id}"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 11.dp, horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(if (selected) colors.primarySoft else colors.card2),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = category.icon(),
                    contentDescription = null,
                    tint = if (selected) colors.primary else colors.textSecondary,
                    modifier = Modifier.size(17.dp),
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(1.dp),
            ) {
                Text(
                    text = stringResource(category.titleRes),
                    style = FolioTypography.Label.copy(
                        fontWeight = if (selected) FontWeight.W600 else FontWeight.W500,
                    ),
                    color = colors.text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = stringResource(category.subtitleRes),
                    style = FolioTypography.Meta.copy(fontSize = 11.sp, lineHeight = 15.sp),
                    color = colors.textTertiary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (selected) {
                Icon(
                    imageVector = FolioIcons.ChevR,
                    contentDescription = null,
                    tint = colors.textTertiary,
                    modifier = Modifier.size(15.dp),
                )
            }
        }
        if (selected) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .width(3.dp)
                    .height(28.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(colors.primary),
            )
        }
    }
}

@Composable
internal fun SettingsGroupHeader(
    title: String,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth().semantics { heading() }) {
        Spacer(Modifier.height(18.dp))
        FolioKicker(text = title)
        Spacer(Modifier.height(4.dp))
    }
}

@Composable
internal fun SettingsCategoryHeader(
    category: SettingsCategory,
    compact: Boolean,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    backTag: String = "settings_back",
    onReset: (() -> Unit)? = null,
    resetTag: String = "settings_reset",
) {
    val colors = FolioTheme.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 8.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            FolioKicker(text = stringResource(category.kickerRes))
            Spacer(Modifier.height(4.dp))
            // Back arrow fuses into the title line like the drawer menu on top-level pages;
            // the -8dp shift centers its glyph on the 32dp row icon column and starts the
            // title on the row text column (page margin + 44dp).
            Row(
                modifier = if (onBack != null) {
                    Modifier
                        .heightIn(min = FolioTouchTarget.Recommended)
                        .offset(x = (-8).dp)
                } else {
                    Modifier.heightIn(min = FolioTouchTarget.Recommended)
                },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (onBack != null) {
                    FolioIconButton(
                        icon = FolioIcons.Back,
                        contentDescription = stringResource(R.string.settings_back),
                        onClick = onBack,
                        modifier = Modifier.testTag(backTag),
                    )
                    Spacer(Modifier.width(4.dp))
                }
                Text(
                    text = stringResource(category.titleRes),
                    style = if (compact) FolioTypography.Display else FolioTypography.DisplayTablet,
                    color = colors.text,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .semantics { heading() },
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = stringResource(settingsCategoryPageSubtitleRes(category)),
                style = FolioTypography.Meta,
                color = colors.textSecondary,
            )
        }
        if (onReset != null) {
            FolioIconButton(
                icon = FolioIcons.Refresh,
                contentDescription = stringResource(R.string.settings_reset_desc),
                onClick = onReset,
                modifier = Modifier.testTag(resetTag),
            )
        }
    }
}

@Composable
internal fun settingsNoticeToastMessage(notice: SettingsNotice): FolioToastMessage {
    val text = when (notice) {
        is SettingsNotice.Reset -> stringResource(
            R.string.settings_notice_reset,
            stringResource(notice.category.titleRes),
        )
        SettingsNotice.UpdateFailed -> stringResource(R.string.settings_notice_update_failed)
        SettingsNotice.NetworkUpdated -> stringResource(R.string.settings_notice_network_updated)
        SettingsNotice.CacheCleared -> stringResource(R.string.settings_notice_cache_cleared)
        SettingsNotice.HistoryCleared -> stringResource(R.string.settings_notice_history_cleared)
        SettingsNotice.MaintenanceFailed -> stringResource(R.string.settings_notice_maintenance_failed)
        SettingsNotice.SettingsCopied -> stringResource(R.string.settings_notice_settings_copied)
        SettingsNotice.SettingsExportFailed -> stringResource(R.string.settings_notice_settings_export_failed)
        SettingsNotice.SettingsImported -> stringResource(R.string.settings_notice_settings_imported)
        is SettingsNotice.OrphansCleaned -> stringResource(
            R.string.settings_notice_orphans_cleaned,
            notice.result.removedFiles,
            formatStorageBytes(notice.result.freedBytes),
        )
        SettingsNotice.BackupExported -> stringResource(R.string.settings_notice_backup_exported)
        SettingsNotice.BackupExportFailed -> stringResource(R.string.settings_notice_backup_export_failed)
        is SettingsNotice.BackupImported -> stringResource(
            R.string.settings_notice_backup_imported,
            notice.summary.historyRestored,
            notice.summary.bookmarksRestored,
            notice.summary.favoriteFoldersRestored,
            notice.summary.favoriteGalleriesRestored,
            notice.summary.subscriptionsRestored,
            notice.summary.uploaderBlocksRestored,
            notice.summary.labelsRestored,
            notice.summary.tasksRestored,
            stringResource(
                if (notice.summary.settingsRestored) {
                    R.string.settings_notice_backup_settings_yes
                } else {
                    R.string.settings_notice_backup_settings_no
                },
            ),
        )
        is SettingsNotice.StorageMigrated -> stringResource(
            R.string.settings_notice_storage_migrated,
            notice.exportedTasks,
            notice.exportedFiles,
            formatStorageBytes(notice.exportedBytes),
        )
        is SettingsNotice.UploaderUnblocked -> stringResource(
            R.string.settings_notice_uploader_unblocked,
            notice.uploader,
        )
        is SettingsNotice.UploadersUnblocked -> stringResource(
            R.string.settings_notice_uploaders_unblocked,
            notice.count,
        )
        SettingsNotice.UnblockFailed -> stringResource(R.string.settings_notice_unblock_failed)
        SettingsNotice.DiagnosticsCopied -> stringResource(R.string.settings_notice_diagnostics_copied)
        SettingsNotice.DiagnosticsExportFailed -> stringResource(R.string.settings_notice_diagnostics_export_failed)
        SettingsNotice.UpdateUpToDate -> stringResource(R.string.settings_notice_update_up_to_date)
        SettingsNotice.UpdateCheckFailed -> stringResource(R.string.settings_notice_update_check_failed)
    }
    return FolioToastMessage(
        text = text,
        isError = notice.isError,
        testTag = "settings_notice",
        dismissTag = "settings_notice_dismiss",
        dismissContentDescription = stringResource(R.string.settings_notice_dismiss),
    )
}

/** Scrolls a search-target row into view once, then lets the ViewModel clear the pending target. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun Modifier.searchTarget(
    id: String,
    pendingTarget: String?,
    onConsumed: () -> Unit,
): Modifier {
    val requester = remember { BringIntoViewRequester() }
    val consumed by rememberUpdatedState(onConsumed)
    LaunchedEffect(pendingTarget, id) {
        if (pendingTarget == id) {
            requester.bringIntoView()
            consumed()
        }
    }
    return this.bringIntoViewRequester(requester)
}

@Composable
internal fun SettingsCategoryBody(
    category: SettingsCategory,
    state: SettingsUiState,
    actions: SettingsActions,
    expanded: Boolean,
    compact: Boolean,
    appVersionName: String,
    appVersionCode: Int,
    isDebugBuild: Boolean,
    modifier: Modifier = Modifier,
) {
    when (category) {
        SettingsCategory.GENERAL -> SettingsGeneralContent(state, actions, expanded, compact, modifier)
        SettingsCategory.READING -> SettingsReadingContent(state, actions, expanded, compact, modifier)
        SettingsCategory.DOWNLOAD -> SettingsDownloadContent(state, actions, expanded, modifier)
        SettingsCategory.SITE_NETWORK -> SettingsSiteNetworkContent(state, actions, expanded, modifier)
        SettingsCategory.ADVANCED -> SettingsAdvancedContent(state, actions, isDebugBuild, modifier)
        SettingsCategory.ABOUT -> SettingsAboutContent(
            state = state,
            actions = actions,
            appVersionName = appVersionName,
            appVersionCode = appVersionCode,
            isDebugBuild = isDebugBuild,
            modifier = modifier,
        )
    }
}

@Composable
private fun SettingsGeneralContent(
    state: SettingsUiState,
    actions: SettingsActions,
    expanded: Boolean,
    compact: Boolean,
    modifier: Modifier = Modifier,
) {
    val themes = ThemeMode.entries
    val languages = AppLanguage.entries
    val pending = state.pendingScrollTarget
    val consume = actions.onScrollTargetConsumed
    Column(modifier = modifier.fillMaxWidth()) {
        SettingsGroupHeader(stringResource(R.string.settings_general_section_appearance))
        FolioSettingSegmentedRow(
            label = stringResource(R.string.settings_general_theme),
            options = themes.map { stringResource(it.segmentLabelRes) },
            selectedIndex = themes.indexOf(state.appearance.themeMode),
            onSelect = { index -> actions.onSelectTheme(themes[index]) },
            segmentedWidth = if (expanded) 250.dp else 240.dp,
            showDivider = true,
            modifier = Modifier
                .testTag("settings_row_general_theme")
                .searchTarget("general_theme", pending, consume),
        )
        Spacer(Modifier.height(12.dp))
        ThemePreviewCard(themeMode = state.appearance.themeMode)
        SettingsGroupHeader(stringResource(R.string.settings_general_section_language))
        FolioSettingSegmentedRow(
            label = stringResource(R.string.settings_general_language),
            subtitle = stringResource(R.string.settings_general_language_subtitle),
            options = languages.map { stringResource(it.segmentLabelRes) },
            selectedIndex = languages.indexOf(state.appearance.language),
            onSelect = { index -> actions.onSelectLanguage(languages[index]) },
            segmentedWidth = if (expanded) 250.dp else 240.dp,
            showDivider = true,
            modifier = Modifier
                .testTag("settings_row_general_language")
                .searchTarget("general_language", pending, consume),
        )
        SettingsGroupHeader(stringResource(R.string.settings_general_section_gallery))
        val titleLineOptions = AppearanceSettings.GALLERY_TITLE_LINES_RANGE.toList()
        FolioSettingSegmentedRow(
            label = stringResource(R.string.settings_general_gallery_title_lines),
            subtitle = stringResource(R.string.settings_general_gallery_title_lines_sub),
            options = titleLineOptions.map { stringResource(R.string.settings_general_gallery_title_lines_option, it) },
            selectedIndex = titleLineOptions.indexOf(state.appearance.galleryTitleLines).coerceAtLeast(0),
            onSelect = { index -> actions.onSetGalleryTitleLines(titleLineOptions[index]) },
            segmentedWidth = if (expanded) 250.dp else 200.dp,
            showDivider = true,
            modifier = Modifier
                .testTag("settings_row_general_gallery_title_lines")
                .searchTarget("general_gallery_title_lines", pending, consume),
        )
        val columnOptions = if (compact) {
            AppearanceSettings.GALLERY_COLUMNS_PHONE_OPTIONS
        } else {
            AppearanceSettings.GALLERY_COLUMNS_WIDE_OPTIONS
        }
        val selectedColumnIndex = columnOptions.indexOf(state.appearance.galleryColumns)
            .takeIf { it >= 0 } ?: 0
        FolioSettingSegmentedRow(
            label = stringResource(R.string.settings_general_gallery_columns),
            subtitle = stringResource(R.string.settings_general_gallery_columns_sub),
            options = columnOptions.map { columns ->
                if (columns == AppearanceSettings.GALLERY_COLUMNS_AUTO) {
                    stringResource(R.string.settings_general_gallery_columns_auto)
                } else {
                    stringResource(R.string.settings_general_gallery_columns_option, columns)
                }
            },
            selectedIndex = selectedColumnIndex,
            onSelect = { index -> actions.onSetGalleryColumns(columnOptions[index]) },
            segmentedWidth = if (expanded) 250.dp else 220.dp,
            showDivider = true,
            modifier = Modifier
                .testTag("settings_row_general_gallery_columns")
                .searchTarget("general_gallery_columns", pending, consume),
        )
        SettingsGroupHeader(stringResource(R.string.settings_general_section_tags))
        val tagDisplayModes = TagDisplayMode.entries
        FolioSettingSegmentedRow(
            label = stringResource(R.string.settings_general_tag_display),
            subtitle = stringResource(R.string.settings_general_tag_display_sub),
            options = tagDisplayModes.map { stringResource(it.segmentLabelRes) },
            selectedIndex = tagDisplayModes.indexOf(state.appearance.tagDisplayMode).coerceAtLeast(0),
            onSelect = { index -> actions.onSelectTagDisplayMode(tagDisplayModes[index]) },
            segmentedWidth = if (expanded) 250.dp else 220.dp,
            showDivider = false,
            modifier = Modifier
                .testTag("settings_row_general_tag_display")
                .searchTarget("general_tag_display", pending, consume),
        )
        Spacer(Modifier.height(4.dp))
    }
}

@Composable
private fun ThemePreviewCard(
    themeMode: ThemeMode,
    modifier: Modifier = Modifier,
) {
    val colors = FolioTheme.colors
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(FolioShapes.Card)
            .background(colors.surface)
            .hairlineBorder(colors.border, FolioShapes.Card)
            .padding(14.dp)
            .testTag("settings_theme_preview"),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        FolioKicker(text = stringResource(R.string.settings_general_preview_kicker))
        Text(
            text = stringResource(
                R.string.settings_general_preview_title,
                stringResource(themeMode.summaryLabelRes),
            ),
            style = FolioTypography.Section,
            color = colors.text,
        )
        Text(
            text = stringResource(R.string.settings_general_preview_body),
            style = FolioTypography.Meta,
            color = colors.textSecondary,
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .clip(FolioShapes.Pill)
                    .background(colors.primary)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            ) {
                Text(
                    text = stringResource(R.string.settings_general_preview_button),
                    style = FolioTypography.Tag,
                    color = colors.onPrimary,
                )
            }
            Box(
                modifier = Modifier
                    .clip(FolioShapes.Sm)
                    .background(colors.card2)
                    .hairlineBorder(colors.border, FolioShapes.Sm)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
            ) {
                Text(
                    text = stringResource(R.string.settings_general_preview_chip),
                    style = FolioTypography.Tag,
                    color = colors.textSecondary,
                )
            }
        }
    }
}

@StringRes
private fun PageTurningMode.settingsLabelRes(): Int = when (this) {
    PageTurningMode.HORIZONTAL -> R.string.settings_reading_page_horizontal
    PageTurningMode.VERTICAL -> R.string.settings_reading_page_vertical
    PageTurningMode.DOUBLE_PAGE -> R.string.settings_reading_page_double
}

@Composable
private fun SettingsReadingContent(
    state: SettingsUiState,
    actions: SettingsActions,
    expanded: Boolean,
    compact: Boolean,
    modifier: Modifier = Modifier,
) {
    val reading = state.reading
    val pending = state.pendingScrollTarget
    val consume = actions.onScrollTargetConsumed
    val pageModes = if (compact) {
        listOf(PageTurningMode.HORIZONTAL, PageTurningMode.VERTICAL)
    } else {
        PageTurningMode.entries
    }
    val selectedPageMode = if (compact && reading.pageTurningMode == PageTurningMode.DOUBLE_PAGE) {
        PageTurningMode.HORIZONTAL
    } else {
        reading.pageTurningMode
    }
    val pageAnimations = PageTurnAnimation.entries
    val scaleModes = PageScaleMode.entries
    val directions = ReadingDirection.entries
    Column(modifier = modifier.fillMaxWidth()) {
        SettingsGroupHeader(stringResource(R.string.settings_reading_section_page))
        FolioSettingSegmentedRow(
            label = stringResource(R.string.settings_reading_page_mode),
            options = pageModes.map { stringResource(it.settingsLabelRes()) },
            selectedIndex = pageModes.indexOf(selectedPageMode).coerceAtLeast(0),
            onSelect = { index -> actions.onSetPageTurningMode(pageModes[index]) },
            segmentedWidth = if (expanded) 230.dp else 190.dp,
            showDivider = true,
            modifier = Modifier
                .testTag("settings_row_reading_page_mode")
                .searchTarget("reading_page_mode", pending, consume),
        )
        FolioSettingSegmentedRow(
            label = stringResource(R.string.settings_reading_page_animation),
            subtitle = stringResource(R.string.settings_reading_page_animation_sub),
            options = pageAnimations.map { stringResource(it.segmentLabelRes) },
            selectedIndex = pageAnimations.indexOf(reading.pageTurnAnimation).coerceAtLeast(0),
            onSelect = { index -> actions.onSetPageTurnAnimation(pageAnimations[index]) },
            segmentedWidth = if (expanded) 230.dp else 200.dp,
            showDivider = true,
            modifier = Modifier
                .testTag("settings_row_reading_page_animation")
                .searchTarget("reading_page_animation", pending, consume),
        )
        FolioSettingSegmentedRow(
            label = stringResource(R.string.settings_reading_scale),
            options = listOf(
                stringResource(R.string.settings_reading_scale_fit_width),
                stringResource(R.string.settings_reading_scale_fit_height),
                stringResource(R.string.settings_reading_scale_original),
            ),
            selectedIndex = scaleModes.indexOf(reading.scaleMode),
            onSelect = { index -> actions.onSetScaleMode(scaleModes[index]) },
            segmentedWidth = if (expanded) 230.dp else 190.dp,
            showDivider = true,
            modifier = Modifier
                .testTag("settings_row_reading_scale")
                .searchTarget("reading_scale", pending, consume),
        )
        FolioSettingSegmentedRow(
            label = stringResource(R.string.settings_reading_direction),
            subtitle = stringResource(R.string.settings_reading_direction_sub),
            options = listOf(
                stringResource(R.string.settings_reading_direction_ltr),
                stringResource(R.string.settings_reading_direction_rtl),
            ),
            selectedIndex = directions.indexOf(reading.direction),
            onSelect = { index -> actions.onSetDirection(directions[index]) },
            segmentedWidth = if (expanded) 170.dp else 150.dp,
            showDivider = true,
            modifier = Modifier
                .testTag("settings_row_reading_direction")
                .searchTarget("reading_direction", pending, consume),
        )
        SettingsGroupHeader(stringResource(R.string.settings_reading_section_screen))
        FolioSettingSliderRow(
            label = stringResource(R.string.settings_reading_brightness),
            valueText = stringResource(
                R.string.settings_reading_brightness_value,
                reading.brightnessPercent,
            ),
            fraction = reading.brightnessPercent / 100f,
            onScrub = { fraction -> actions.onScrubBrightness((fraction * 100f).roundToInt()) },
            onCommit = { fraction -> actions.onSetBrightness((fraction * 100f).roundToInt()) },
            contentDescription = stringResource(R.string.settings_reading_brightness),
            sliderModifier = Modifier.testTag("settings_reading_brightness_slider"),
            showDivider = true,
            modifier = Modifier
                .testTag("settings_row_reading_brightness")
                .searchTarget("reading_brightness", pending, consume),
        )
        FolioSettingSwitchRow(
            title = stringResource(R.string.settings_reading_keep_screen_on),
            checked = reading.keepScreenOn,
            onCheckedChange = actions.onSetKeepScreenOn,
            switchModifier = Modifier.testTag("settings_reading_keep_screen_on"),
            showDivider = true,
            modifier = Modifier
                .testTag("settings_row_reading_keep_screen_on")
                .searchTarget("reading_keep_screen_on", pending, consume),
        )
        FolioSettingSwitchRow(
            title = stringResource(R.string.settings_reading_status_bar),
            checked = reading.showStatusBar,
            onCheckedChange = actions.onSetShowStatusBar,
            switchModifier = Modifier.testTag("settings_reading_status_bar"),
            showDivider = true,
            modifier = Modifier
                .testTag("settings_row_reading_status_bar")
                .searchTarget("reading_status_bar", pending, consume),
        )
        SettingsGroupHeader(stringResource(R.string.settings_reading_section_interaction))
        FolioSettingSwitchRow(
            title = stringResource(R.string.settings_reading_volume_keys),
            checked = reading.volumeKeysTurnPage,
            onCheckedChange = actions.onSetVolumeKeysTurnPage,
            switchModifier = Modifier.testTag("settings_reading_volume_keys"),
            showDivider = true,
            modifier = Modifier
                .testTag("settings_row_reading_volume_keys")
                .searchTarget("reading_volume_keys", pending, consume),
        )
        FolioSettingSwitchRow(
            title = stringResource(R.string.settings_reading_preload),
            subtitle = stringResource(R.string.settings_reading_preload_sub),
            checked = reading.preloadNextPage,
            onCheckedChange = actions.onSetPreloadNextPage,
            switchModifier = Modifier.testTag("settings_reading_preload"),
            showDivider = true,
            modifier = Modifier
                .testTag("settings_row_reading_preload")
                .searchTarget("reading_preload", pending, consume),
        )
        FolioSettingSwitchRow(
            title = stringResource(R.string.settings_reading_auto_turn),
            subtitle = stringResource(R.string.settings_reading_auto_turn_sub),
            checked = reading.autoTurnEnabled,
            onCheckedChange = actions.onSetAutoTurnEnabled,
            switchModifier = Modifier.testTag("settings_reading_auto_turn"),
            showDivider = true,
            modifier = Modifier
                .testTag("settings_row_reading_auto_turn")
                .searchTarget("reading_auto_turn", pending, consume),
        )
        FolioSettingSliderRow(
            label = stringResource(R.string.settings_reading_auto_turn_interval),
            valueText = stringResource(
                R.string.settings_reading_auto_turn_interval_value,
                reading.autoTurnIntervalSeconds,
            ),
            fraction = ReadingSettings.autoTurnIntervalFraction(reading.autoTurnIntervalSeconds),
            onScrub = { fraction ->
                actions.onSetAutoTurnIntervalSeconds(ReadingSettings.autoTurnSecondsForFraction(fraction))
            },
            onCommit = { fraction ->
                actions.onSetAutoTurnIntervalSeconds(ReadingSettings.autoTurnSecondsForFraction(fraction))
            },
            contentDescription = stringResource(R.string.settings_reading_auto_turn_interval),
            enabled = reading.autoTurnEnabled,
            sliderModifier = Modifier.testTag("settings_reading_auto_turn_interval_slider"),
            showDivider = true,
            modifier = Modifier
                .testTag("settings_row_reading_auto_turn_interval")
                .searchTarget("reading_auto_turn", pending, consume),
        )
        SettingsGroupHeader(stringResource(R.string.settings_reading_section_cache))
        FolioSettingSegmentedRow(
            label = stringResource(R.string.settings_reading_cache_limit),
            options = ReadingSettings.CACHE_LIMIT_OPTIONS.map { mb ->
                stringResource(R.string.settings_reading_cache_limit_option, mb)
            },
            selectedIndex = ReadingSettings.CACHE_LIMIT_OPTIONS.indexOf(reading.cacheLimitMb)
                .takeIf { it >= 0 }
                ?: ReadingSettings.CACHE_LIMIT_OPTIONS.indexOf(ReadingSettings.DEFAULT_CACHE_LIMIT_MB),
            onSelect = { index -> actions.onSetCacheLimitMb(ReadingSettings.CACHE_LIMIT_OPTIONS[index]) },
            segmentedWidth = if (expanded) 230.dp else 190.dp,
            showDivider = false,
            modifier = Modifier
                .testTag("settings_row_reading_cache_limit")
                .searchTarget("reading_cache_limit", pending, consume),
        )
    }
}

@Composable
private fun SettingsDownloadContent(
    state: SettingsUiState,
    actions: SettingsActions,
    expanded: Boolean,
    modifier: Modifier = Modifier,
) {
    val download = state.download
    val pending = state.pendingScrollTarget
    val consume = actions.onScrollTargetConsumed
    val defaultLabelName = effectiveDefaultLabel(download, state.labels)?.name
        ?: stringResource(R.string.settings_download_label_fallback)
    Column(modifier = modifier.fillMaxWidth()) {
        SettingsGroupHeader(stringResource(R.string.settings_download_section_download))
        SettingsConcurrencyRow(
            value = download.concurrentTasks,
            onDecrement = actions.onDecrementConcurrency,
            onIncrement = actions.onIncrementConcurrency,
            modifier = Modifier
                .testTag("settings_row_download_concurrency")
                .searchTarget("download_concurrency", pending, consume),
        )
        FolioSettingRow(
            title = stringResource(R.string.settings_download_default_label),
            subtitle = stringResource(R.string.settings_download_default_label_sub),
            value = defaultLabelName,
            onClick = actions.onOpenLabelPicker,
            showDivider = true,
            modifier = Modifier
                .testTag("settings_row_download_default_label")
                .searchTarget("download_default_label", pending, consume),
        )
        SettingsGroupHeader(stringResource(R.string.settings_download_section_storage))
        val storageLocation = download.storageLocation
        FolioSettingRow(
            title = stringResource(R.string.settings_download_storage_location),
            subtitle = stringResource(R.string.settings_download_storage_location_sub),
            value = if (storageLocation == null) {
                stringResource(R.string.settings_download_storage_location_value)
            } else {
                stringResource(
                    R.string.settings_download_storage_custom_value,
                    customStorageLabel(storageLocation),
                )
            },
            icon = FolioIcons.Folder,
            onClick = actions.onRequestStorageMigration,
            showDivider = true,
            modifier = Modifier
                .testTag("settings_row_download_storage_location")
                .searchTarget("download_storage_location", pending, consume),
        )
        FolioSettingRow(
            title = stringResource(R.string.settings_download_naming_rule),
            subtitle = stringResource(R.string.settings_download_naming_rule_sub),
            value = download.namingRule.template,
            onClick = actions.onOpenNamingRulePicker,
            showDivider = false,
            modifier = Modifier
                .testTag("settings_row_download_naming_rule")
                .searchTarget("download_naming_rule", pending, consume),
        )
    }
}

@Composable
private fun SettingsConcurrencyRow(
    value: Int,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = FolioTheme.colors
    val range = DownloadSettings.CONCURRENT_TASK_RANGE
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 10.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(R.string.settings_download_concurrency),
                style = FolioTypography.Label.copy(fontWeight = FontWeight.W500),
                color = colors.text,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                StepperButton(
                    plus = false,
                    contentDescription = stringResource(R.string.settings_download_concurrency_decrease),
                    enabled = value > range.first,
                    onClick = onDecrement,
                    modifier = Modifier.testTag("settings_download_concurrency_minus"),
                )
                Text(
                    text = value.toString(),
                    style = FolioTypography.Mono.copy(fontSize = 14.sp),
                    color = colors.text,
                    modifier = Modifier.testTag("settings_download_concurrency_value"),
                )
                StepperButton(
                    plus = true,
                    contentDescription = stringResource(R.string.settings_download_concurrency_increase),
                    enabled = value < range.last,
                    onClick = onIncrement,
                    modifier = Modifier.testTag("settings_download_concurrency_plus"),
                )
            }
        }
        Text(
            text = stringResource(R.string.settings_download_concurrency_sub),
            style = FolioTypography.Meta.copy(fontSize = 11.sp, lineHeight = 15.sp),
            color = colors.textTertiary,
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 10.dp),
        )
        HorizontalDivider(thickness = HairlineBorder.Width, color = colors.border)
    }
}

@Composable
private fun StepperButton(
    plus: Boolean,
    contentDescription: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = FolioTheme.colors
    val tint = if (enabled) colors.textSecondary else colors.textTertiary.copy(alpha = 0.45f)
    Box(
        modifier = modifier
            .size(32.dp)
            .clip(CircleShape)
            .background(colors.card)
            .hairlineBorder(colors.borderStrong, CircleShape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center,
    ) {
        if (plus) {
            Icon(
                imageVector = FolioIcons.Plus,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(15.dp),
            )
        } else {
            Box(
                modifier = Modifier
                    .width(12.dp)
                    .height(2.dp)
                    .clip(RoundedCornerShape(1.dp))
                    .background(tint),
            )
        }
    }
}

@Composable
internal fun SettingsSearchResultRow(
    entry: SettingsSearchEntry,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = FolioTheme.colors
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = modifier
                .fillMaxWidth()
                .clickable(role = Role.Button, onClick = onClick)
                .padding(vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(colors.card2),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = entry.category.icon(),
                    contentDescription = null,
                    tint = colors.textSecondary,
                    modifier = Modifier.size(17.dp),
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(1.dp),
            ) {
                Text(
                    text = stringResource(entry.titleRes),
                    style = FolioTypography.Label.copy(fontWeight = FontWeight.W500),
                    color = colors.text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = stringResource(
                        R.string.settings_search_in_category,
                        stringResource(entry.category.titleRes),
                    ),
                    style = FolioTypography.Meta.copy(fontSize = 11.sp, lineHeight = 15.sp),
                    color = colors.textTertiary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Icon(
                imageVector = FolioIcons.ChevR,
                contentDescription = null,
                tint = colors.textTertiary,
                modifier = Modifier.size(15.dp),
            )
        }
        HorizontalDivider(thickness = HairlineBorder.Width, color = colors.border)
    }
}

@Composable
internal fun SettingsSearchEmptyState(modifier: Modifier = Modifier) {
    FolioEmptyState(
        icon = FolioIcons.Search,
        title = stringResource(R.string.settings_search_empty_title),
        message = stringResource(R.string.settings_search_empty_message),
        modifier = modifier.testTag("settings_search_empty"),
    )
}

@Composable
internal fun SettingsLabelPickerContent(
    state: SettingsUiState,
    actions: SettingsActions,
    modifier: Modifier = Modifier,
) {
    val colors = FolioTheme.colors
    val effectiveId = effectiveDefaultLabelId(state.download, state.labels)
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.settings_download_label_picker_title),
                    style = FolioTypography.Section,
                    color = colors.text,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = stringResource(R.string.settings_download_label_picker_sub),
                    style = FolioTypography.Meta.copy(fontSize = 11.sp, lineHeight = 15.sp),
                    color = colors.textTertiary,
                )
            }
            FolioIconButton(
                icon = FolioIcons.Close,
                contentDescription = stringResource(R.string.settings_download_label_picker_close),
                onClick = actions.onDismissLabelPicker,
                modifier = Modifier.testTag("settings_label_picker_close"),
            )
        }
        Spacer(Modifier.height(10.dp))
        state.labels.forEach { label ->
            SettingsLabelOption(
                label = label,
                selected = label.id == effectiveId,
                onClick = { actions.onSelectDefaultLabel(label.id) },
            )
        }
        if (state.labels.isEmpty()) {
            Text(
                text = stringResource(R.string.settings_download_label_fallback),
                style = FolioTypography.Label,
                color = colors.textSecondary,
                modifier = Modifier.padding(vertical = 12.dp),
            )
        }
        Spacer(Modifier.height(4.dp))
    }
}

@Composable
internal fun SettingsNamingRulePickerContent(
    state: SettingsUiState,
    actions: SettingsActions,
    modifier: Modifier = Modifier,
) {
    val colors = FolioTheme.colors
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.settings_download_naming_rule_picker_title),
                    style = FolioTypography.Section,
                    color = colors.text,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = stringResource(R.string.settings_download_naming_rule_picker_sub),
                    style = FolioTypography.Meta.copy(fontSize = 11.sp, lineHeight = 15.sp),
                    color = colors.textTertiary,
                )
            }
            FolioIconButton(
                icon = FolioIcons.Close,
                contentDescription = stringResource(R.string.settings_download_naming_rule_picker_close),
                onClick = actions.onDismissNamingRulePicker,
                modifier = Modifier.testTag("settings_naming_rule_picker_close"),
            )
        }
        Spacer(Modifier.height(10.dp))
        DownloadNamingRule.entries.forEach { rule ->
            val selected = state.download.namingRule == rule
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 2.dp)
                    .clip(FolioShapes.Md)
                    .background(if (selected) colors.primarySoft else Color.Transparent)
                    .clickable(role = Role.Button, onClick = { actions.onSelectNamingRule(rule) })
                    .padding(horizontal = 10.dp, vertical = 11.dp)
                    .testTag("settings_naming_rule_option_${rule.name}"),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(1.dp),
                ) {
                    Text(
                        text = stringResource(rule.optionLabelRes),
                        style = FolioTypography.Label.copy(fontWeight = FontWeight.W500),
                        color = colors.text,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = rule.template,
                        style = FolioTypography.Mono.copy(fontSize = 11.sp),
                        color = colors.textTertiary,
                    )
                }
                if (selected) {
                    Icon(
                        imageVector = FolioIcons.Check,
                        contentDescription = null,
                        tint = colors.primary,
                        modifier = Modifier.size(17.dp),
                    )
                }
            }
        }
        Spacer(Modifier.height(4.dp))
    }
}

@Composable
private fun SettingsLabelOption(
    label: DownloadLabel,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val colors = FolioTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp)
            .clip(FolioShapes.Md)
            .background(if (selected) colors.primarySoft else Color.Transparent)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 11.dp)
            .testTag("settings_label_option_${label.id}"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label.name,
            style = FolioTypography.Label.copy(fontWeight = FontWeight.W500),
            color = colors.text,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (selected) {
            Icon(
                imageVector = FolioIcons.Check,
                contentDescription = null,
                tint = colors.primary,
                modifier = Modifier.size(17.dp),
            )
        }
    }
}
