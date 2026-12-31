package com.emaki.feature.reader

import androidx.annotation.StringRes
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.emaki.core.designsystem.components.FolioButton
import com.emaki.core.designsystem.components.FolioButtonVariant
import com.emaki.core.designsystem.components.FolioSettingSegmentedRow
import com.emaki.core.designsystem.components.FolioSettingSliderRow
import com.emaki.core.designsystem.components.FolioSettingSwitchRow
import com.emaki.core.designsystem.components.FolioSheet
import com.emaki.core.designsystem.icons.FolioIcons
import com.emaki.core.designsystem.theme.FolioLayout
import com.emaki.core.designsystem.theme.FolioShapes
import com.emaki.core.designsystem.theme.FolioTheme
import com.emaki.core.designsystem.theme.FolioTypography
import com.emaki.core.designsystem.theme.hairlineBorder
import com.emaki.domain.library.BookmarkColor
import com.emaki.domain.library.BookmarkRules
import com.emaki.domain.settings.PageScaleMode
import com.emaki.domain.settings.PageTurnAnimation
import com.emaki.domain.settings.PageTurningMode
import com.emaki.domain.settings.ReadingDirection
import com.emaki.domain.settings.ReadingSettings
import kotlin.math.roundToInt

@Composable
internal fun ReaderSheetHeader(
    title: String,
    onClose: () -> Unit,
    closeTag: String,
    closeDescription: String,
) {
    val colors = FolioTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = FolioTypography.Section,
            color = colors.text,
            modifier = Modifier.weight(1f),
        )
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .clickable(role = Role.Button, onClick = onClose)
                .testTag(closeTag),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = FolioIcons.Close,
                contentDescription = closeDescription,
                tint = colors.textSecondary,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@StringRes
private fun PageTurningMode.pageModeLabelRes(): Int = when (this) {
    PageTurningMode.HORIZONTAL -> R.string.reader_setting_page_horizontal
    PageTurningMode.VERTICAL -> R.string.reader_setting_page_vertical
    PageTurningMode.DOUBLE_PAGE -> R.string.reader_setting_page_double
}

@StringRes
private fun PageTurnAnimation.labelRes(): Int = when (this) {
    PageTurnAnimation.DEFAULT -> R.string.reader_setting_animation_default
    PageTurnAnimation.COVER -> R.string.reader_setting_animation_cover
    PageTurnAnimation.PUSH -> R.string.reader_setting_animation_push
}

@Composable
internal fun ReaderSettingsSheet(
    state: ReaderUiState,
    actions: ReaderActions,
) {
    val reading = state.reading
    val sheetScroll = rememberScrollState()
    val compact = LocalConfiguration.current.screenWidthDp.toFloat() <
        FolioLayout.Breakpoints.MediumMinWidth.value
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
    FolioSheet(
        onDismissRequest = actions.onDismissOverlay,
        skipPartiallyExpanded = true,
    ) {
        Column(
            modifier = Modifier
                .verticalScroll(sheetScroll)
                .testTag("reader_settings_sheet"),
        ) {
            ReaderSheetHeader(
                title = stringResource(R.string.reader_settings_title),
                onClose = actions.onDismissOverlay,
                closeTag = "reader_settings_close",
                closeDescription = stringResource(R.string.reader_settings_close),
            )
            Spacer(Modifier.height(4.dp))
            FolioSettingSegmentedRow(
                label = stringResource(R.string.reader_setting_page_mode),
                options = pageModes.map { stringResource(it.pageModeLabelRes()) },
                selectedIndex = pageModes.indexOf(selectedPageMode).coerceAtLeast(0),
                onSelect = { index -> actions.onSetPageTurningMode(pageModes[index]) },
                modifier = Modifier.testTag("reader_setting_page_mode"),
            )
            if (!compact && reading.pageTurningMode == PageTurningMode.DOUBLE_PAGE) {
                Text(
                    text = stringResource(
                        if (state.spreadEnabled) {
                            R.string.reader_setting_spread_active_hint
                        } else {
                            R.string.reader_setting_page_double_hint
                        },
                    ),
                    style = FolioTypography.Meta.copy(fontSize = 11.sp, lineHeight = 15.sp),
                    color = FolioTheme.colors.textTertiary,
                    modifier = Modifier
                        .padding(start = 2.dp, bottom = 6.dp)
                        .testTag("reader_setting_double_hint"),
                )
                FolioSettingSwitchRow(
                    title = stringResource(R.string.reader_setting_spread_fallback),
                    subtitle = stringResource(R.string.reader_setting_spread_fallback_desc),
                    checked = state.spreadFallback,
                    onCheckedChange = actions.onSetSpreadFallback,
                    switchModifier = Modifier.testTag("reader_setting_spread_fallback"),
                    showDivider = false,
                )
            }
            FolioSettingSegmentedRow(
                label = stringResource(R.string.reader_setting_page_animation),
                subtitle = stringResource(R.string.reader_setting_page_animation_desc),
                options = PageTurnAnimation.entries.map { animation ->
                    stringResource(animation.labelRes())
                },
                selectedIndex = reading.pageTurnAnimation.ordinal,
                onSelect = { index -> actions.onSetPageTurnAnimation(PageTurnAnimation.entries[index]) },
                segmentedWidth = 200.dp,
                showDivider = true,
                modifier = Modifier.testTag("reader_setting_page_animation"),
            )
            FolioSettingSegmentedRow(
                label = stringResource(R.string.reader_setting_scale),
                options = listOf(
                    stringResource(R.string.reader_setting_scale_fit_width),
                    stringResource(R.string.reader_setting_scale_fit_height),
                    stringResource(R.string.reader_setting_scale_original),
                ),
                selectedIndex = reading.scaleMode.ordinal,
                onSelect = { index -> actions.onSetScaleMode(PageScaleMode.entries[index]) },
                modifier = Modifier.testTag("reader_setting_scale"),
            )
            FolioSettingSegmentedRow(
                label = stringResource(R.string.reader_setting_direction),
                options = listOf(
                    stringResource(R.string.reader_setting_direction_ltr),
                    stringResource(R.string.reader_setting_direction_rtl),
                ),
                selectedIndex = reading.direction.ordinal,
                onSelect = { index -> actions.onSetDirection(ReadingDirection.entries[index]) },
                modifier = Modifier.testTag("reader_setting_direction"),
            )
            FolioSettingSliderRow(
                label = stringResource(R.string.reader_setting_brightness),
                valueText = stringResource(R.string.reader_setting_brightness_value, reading.brightnessPercent),
                fraction = reading.brightnessPercent / 100f,
                onScrub = { fraction -> actions.onSetBrightness((fraction * 100f).roundToInt()) },
                onCommit = { fraction -> actions.onSetBrightness((fraction * 100f).roundToInt()) },
                contentDescription = stringResource(R.string.reader_setting_brightness),
                sliderModifier = Modifier.testTag("reader_setting_brightness_slider"),
                showDivider = false,
            )
            HorizontalDivider(thickness = 1.dp, color = FolioTheme.colors.border)
            FolioSettingSwitchRow(
                title = stringResource(R.string.reader_setting_keep_screen_on),
                subtitle = stringResource(R.string.reader_setting_keep_screen_on_desc),
                checked = reading.keepScreenOn,
                onCheckedChange = actions.onSetKeepScreenOn,
                switchModifier = Modifier.testTag("reader_setting_keep_screen_on"),
                showDivider = true,
            )
            FolioSettingSwitchRow(
                title = stringResource(R.string.reader_setting_show_status_bar),
                checked = reading.showStatusBar,
                onCheckedChange = actions.onSetShowStatusBar,
                switchModifier = Modifier.testTag("reader_setting_status_bar"),
                showDivider = true,
            )
            FolioSettingSwitchRow(
                title = stringResource(R.string.reader_setting_volume_keys),
                subtitle = stringResource(R.string.reader_setting_volume_keys_desc),
                checked = reading.volumeKeysTurnPage,
                onCheckedChange = actions.onSetVolumeKeysTurnPage,
                switchModifier = Modifier.testTag("reader_setting_volume_keys"),
                showDivider = true,
            )
            FolioSettingSegmentedRow(
                label = stringResource(R.string.reader_setting_cache_limit),
                options = ReadingSettings.CACHE_LIMIT_OPTIONS.map { mb ->
                    stringResource(R.string.reader_setting_cache_limit_option, mb)
                },
                selectedIndex = ReadingSettings.CACHE_LIMIT_OPTIONS.indexOf(reading.cacheLimitMb)
                    .takeIf { it >= 0 }
                    ?: ReadingSettings.CACHE_LIMIT_OPTIONS.indexOf(ReadingSettings.DEFAULT_CACHE_LIMIT_MB),
                onSelect = { index -> actions.onSetCacheLimitMb(ReadingSettings.CACHE_LIMIT_OPTIONS[index]) },
                modifier = Modifier.testTag("reader_setting_cache_limit"),
            )
            FolioSettingSwitchRow(
                title = stringResource(R.string.reader_setting_preload),
                subtitle = stringResource(R.string.reader_setting_preload_desc),
                checked = reading.preloadNextPage,
                onCheckedChange = actions.onSetPreloadNextPage,
                switchModifier = Modifier.testTag("reader_setting_preload"),
                showDivider = true,
            )
            FolioSettingSwitchRow(
                title = stringResource(R.string.reader_setting_auto_turn),
                subtitle = stringResource(R.string.reader_setting_auto_turn_desc),
                checked = reading.autoTurnEnabled,
                onCheckedChange = actions.onSetAutoTurnEnabled,
                switchModifier = Modifier.testTag("reader_setting_auto_turn"),
                showDivider = true,
            )
            FolioSettingSliderRow(
                label = stringResource(R.string.reader_setting_auto_turn_interval),
                valueText = stringResource(
                    R.string.reader_setting_auto_turn_interval_value,
                    reading.autoTurnIntervalSeconds,
                ),
                fraction = ReadingSettings.autoTurnIntervalFraction(reading.autoTurnIntervalSeconds),
                onScrub = { fraction ->
                    actions.onSetAutoTurnIntervalSeconds(ReadingSettings.autoTurnSecondsForFraction(fraction))
                },
                onCommit = { fraction ->
                    actions.onSetAutoTurnIntervalSeconds(ReadingSettings.autoTurnSecondsForFraction(fraction))
                },
                contentDescription = stringResource(R.string.reader_setting_auto_turn_interval),
                sliderModifier = Modifier.testTag("reader_setting_auto_turn_interval_slider"),
                enabled = reading.autoTurnEnabled,
                showDivider = true,
                modifier = Modifier.testTag("reader_setting_auto_turn_interval"),
            )
            ReaderMenuRow(
                title = stringResource(R.string.reader_setting_show_guide),
                icon = FolioIcons.Book,
                onClick = actions.onShowGuide,
                modifier = Modifier.testTag("reader_setting_show_guide"),
            )
            Spacer(Modifier.height(4.dp))
        }
    }
}

@Composable
internal fun ReaderTocSheet(
    state: ReaderUiState,
    actions: ReaderActions,
) {
    val pages = state.readyPages ?: return
    val colors = FolioTheme.colors
    FolioSheet(
        onDismissRequest = actions.onDismissOverlay,
        skipPartiallyExpanded = true,
    ) {
        ReaderSheetHeader(
            title = stringResource(R.string.reader_toc_title),
            onClose = actions.onDismissOverlay,
            closeTag = "reader_toc_close",
            closeDescription = stringResource(R.string.reader_toc_close),
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = stringResource(R.string.reader_toc_subtitle, pages.size, state.currentPageNumber),
            style = FolioTypography.Meta,
            color = colors.textTertiary,
        )
        Spacer(Modifier.height(12.dp))
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 44.dp),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 360.dp)
                .testTag("reader_toc_grid"),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(count = pages.size, key = { index -> pages[index].index }) { index ->
                val selected = index == state.currentIndex
                val description = stringResource(R.string.reader_toc_page_desc, index + 1)
                Box(
                    modifier = Modifier
                        .height(44.dp)
                        .clip(FolioShapes.Md)
                        .background(if (selected) colors.primarySoft else colors.card)
                        .hairlineBorder(
                            if (selected) colors.primary else colors.border,
                            FolioShapes.Md,
                        )
                        .clickable(role = Role.Button) { actions.onConfirmJump(index + 1) }
                        .semantics { contentDescription = description }
                        .testTag("reader_toc_page_${index + 1}"),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = (index + 1).toString(),
                        style = FolioTypography.Mono.copy(fontSize = 12.sp),
                        color = if (selected) colors.primary else colors.textSecondary,
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
internal fun ReaderPageMenuSheet(
    state: ReaderUiState,
    actions: ReaderActions,
) {
    FolioSheet(
        onDismissRequest = actions.onDismissOverlay,
        skipPartiallyExpanded = true,
    ) {
        ReaderSheetHeader(
            title = stringResource(R.string.reader_menu_title),
            onClose = actions.onDismissOverlay,
            closeTag = "reader_menu_close",
            closeDescription = stringResource(R.string.reader_menu_close),
        )
        Spacer(Modifier.height(6.dp))
        ReaderMenuRow(
            title = stringResource(R.string.reader_menu_save_original),
            icon = FolioIcons.Download,
            onClick = actions.onSaveOriginal,
            enabled = !state.exportBusy,
            modifier = Modifier.testTag("reader_menu_save_original"),
        )
        ReaderMenuRow(
            title = stringResource(R.string.reader_menu_share_original),
            icon = FolioIcons.Share,
            onClick = actions.onShareOriginal,
            enabled = !state.exportBusy,
            modifier = Modifier.testTag("reader_menu_share_original"),
        )
        ReaderMenuRow(
            title = stringResource(R.string.reader_menu_jump),
            icon = FolioIcons.Jump,
            onClick = actions.onOpenJump,
            modifier = Modifier.testTag("reader_menu_jump"),
        )
        ReaderMenuRow(
            title = stringResource(
                if (state.bookmarked) R.string.reader_bookmark_remove else R.string.reader_bookmark_add,
            ),
            icon = FolioIcons.Bookmark,
            onClick = {
                actions.onToggleBookmark()
                actions.onDismissOverlay()
            },
            onLongClick = actions.onEditBookmark,
            modifier = Modifier.testTag("reader_menu_bookmark"),
        )
        Spacer(Modifier.height(6.dp))
    }
}

@StringRes
private fun BookmarkColor.labelRes(): Int = when (this) {
    BookmarkColor.PRIMARY -> R.string.reader_bookmark_color_primary
    BookmarkColor.AMBER -> R.string.reader_bookmark_color_amber
    BookmarkColor.PINE -> R.string.reader_bookmark_color_pine
    BookmarkColor.SLATE -> R.string.reader_bookmark_color_slate
    BookmarkColor.PLUM -> R.string.reader_bookmark_color_plum
}

@Composable
internal fun ReaderBookmarkEditorSheet(
    state: ReaderUiState,
    actions: ReaderActions,
) {
    val draft = state.bookmarkDraft ?: return
    val colors = FolioTheme.colors
    FolioSheet(
        onDismissRequest = actions.onDismissOverlay,
        skipPartiallyExpanded = true,
    ) {
        Column(modifier = Modifier.testTag("reader_bookmark_editor")) {
            ReaderSheetHeader(
                title = stringResource(R.string.reader_bookmark_editor_title, draft.page),
                onClose = actions.onDismissOverlay,
                closeTag = "reader_bookmark_editor_close",
                closeDescription = stringResource(R.string.reader_settings_close),
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.reader_bookmark_color_label),
                style = FolioTypography.Label,
                color = colors.textSecondary,
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                BookmarkColor.entries.forEach { color ->
                    val selected = draft.color == color
                    val tint = bookmarkColor(color, colors)
                    val label = stringResource(color.labelRes())
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(if (selected) colors.primarySoft else colors.card)
                            .hairlineBorder(if (selected) tint else colors.border, CircleShape)
                            .selectable(
                                selected = selected,
                                role = Role.RadioButton,
                                onClick = { actions.onBookmarkColorSelect(color) },
                            )
                            .semantics { contentDescription = label }
                            .testTag("reader_bookmark_color_${color.name}"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(tint),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (selected) {
                                Icon(
                                    imageVector = FolioIcons.Check,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(14.dp),
                                )
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            Text(
                text = stringResource(R.string.reader_bookmark_note_label),
                style = FolioTypography.Label,
                color = colors.textSecondary,
            )
            Spacer(Modifier.height(8.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 84.dp)
                    .clip(FolioShapes.Md)
                    .background(colors.card)
                    .hairlineBorder(
                        if (draft.error != null) colors.rose else colors.border,
                        FolioShapes.Md,
                    )
                    .padding(horizontal = 13.dp, vertical = 10.dp),
            ) {
                if (draft.note.isEmpty()) {
                    Text(
                        text = stringResource(R.string.reader_bookmark_note_placeholder),
                        style = FolioTypography.Body,
                        color = colors.textTertiary,
                    )
                }
                BasicTextField(
                    value = draft.note,
                    onValueChange = actions.onBookmarkNoteChange,
                    enabled = !draft.saving,
                    textStyle = FolioTypography.Body.copy(color = colors.text),
                    cursorBrush = SolidColor(colors.primary),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("reader_bookmark_note_input"),
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                horizontalArrangement = Arrangement.End,
            ) {
                Text(
                    text = stringResource(
                        R.string.reader_bookmark_note_count,
                        draft.note.length,
                        BookmarkRules.MAX_NOTE_LENGTH,
                    ),
                    style = FolioTypography.Mono.copy(fontSize = 9.5.sp),
                    color = colors.textTertiary,
                    modifier = Modifier.testTag("reader_bookmark_note_count"),
                )
            }
            draft.error?.let { error ->
                Spacer(Modifier.height(6.dp))
                Text(
                    text = stringResource(
                        R.string.reader_action_failed,
                        stringResource(error.readerMessageRes()),
                    ),
                    style = FolioTypography.Meta,
                    color = colors.rose,
                    modifier = Modifier.testTag("reader_bookmark_error"),
                )
            }
            Spacer(Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FolioButton(
                    text = stringResource(R.string.reader_bookmark_editor_cancel),
                    onClick = actions.onDismissOverlay,
                    variant = FolioButtonVariant.Tonal,
                    enabled = !draft.saving,
                    modifier = Modifier.testTag("reader_bookmark_cancel"),
                )
                FolioButton(
                    text = stringResource(R.string.reader_bookmark_editor_save),
                    onClick = actions.onSaveBookmark,
                    variant = FolioButtonVariant.Primary,
                    enabled = !draft.saving,
                    modifier = Modifier.testTag("reader_bookmark_save"),
                )
            }
            Spacer(Modifier.height(4.dp))
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ReaderMenuRow(
    title: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    enabled: Boolean = true,
) {
    val colors = FolioTheme.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .combinedClickable(
                enabled = enabled,
                role = Role.Button,
                onLongClick = onLongClick,
                onClick = onClick,
            )
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(FolioShapes.Sm)
                .background(colors.card2),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (enabled) colors.textSecondary else colors.textSecondary.copy(alpha = 0.4f),
                modifier = Modifier.size(17.dp),
            )
        }
        Text(
            text = title,
            style = FolioTypography.Label.copy(fontWeight = FontWeight.W500),
            color = if (enabled) colors.text else colors.textTertiary,
            modifier = Modifier.weight(1f),
        )
        Icon(
            imageVector = FolioIcons.ChevR,
            contentDescription = null,
            tint = colors.textTertiary,
            modifier = Modifier.size(15.dp),
        )
    }
}
