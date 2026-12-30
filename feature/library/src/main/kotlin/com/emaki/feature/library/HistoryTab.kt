package com.emaki.feature.library

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.emaki.core.designsystem.components.FolioCategoryStamp
import com.emaki.core.designsystem.components.FolioDateJumpDialog
import com.emaki.core.designsystem.components.FolioEmptyState
import com.emaki.core.designsystem.components.FolioIconButton
import com.emaki.core.designsystem.components.FolioKicker
import com.emaki.core.designsystem.components.FolioProgressBar
import com.emaki.core.designsystem.components.FolioSearchField
import com.emaki.core.designsystem.components.FolioSettingRow
import com.emaki.core.designsystem.components.FolioToastMessage
import com.emaki.core.designsystem.icons.FolioIcons
import com.emaki.core.designsystem.theme.FolioLayout
import com.emaki.core.designsystem.theme.FolioShapes
import com.emaki.core.designsystem.theme.FolioTheme
import com.emaki.core.designsystem.theme.FolioTypography
import com.emaki.core.designsystem.theme.HairlineBorder
import com.emaki.core.designsystem.theme.hairlineBorder
import com.emaki.domain.library.HistoryDateGroup
import com.emaki.domain.library.HistoryEntry
import com.emaki.domain.library.HistoryGroupKind
import java.time.LocalDate

@Composable
internal fun historyNoticeToastMessage(notice: HistoryNotice): FolioToastMessage {
    val text = when (notice) {
        HistoryNotice.Cleared -> stringResource(R.string.library_history_notice_cleared)
        is HistoryNotice.ActionFailed -> stringResource(
            R.string.library_history_notice_failed,
            stringResource(notice.error.messageRes()),
        )
    }
    return FolioToastMessage(
        text = text,
        isError = notice.isError,
        testTag = "history_notice",
        dismissTag = "history_notice_dismiss",
        dismissContentDescription = stringResource(R.string.library_notice_dismiss),
    )
}

@Composable
internal fun HistoryTab(
    state: HistoryUiState,
    actions: HistoryActions,
    compact: Boolean,
    expanded: Boolean,
    modifier: Modifier = Modifier,
) {
    val pageMargin = if (compact) FolioLayout.Phone.PageMargin else FolioLayout.Tablet.PageMargin
    Box(
        modifier = modifier
            .fillMaxSize()
            .testTag("history_screen"),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .widthIn(max = FolioLayout.Tablet.ContentMaxWidth)
                .fillMaxWidth(),
        ) {
            FolioSearchField(
                value = state.keywordInput,
                onValueChange = actions.onKeywordChange,
                placeholder = stringResource(R.string.library_history_search_placeholder),
                onSubmit = actions.onSearchSubmit,
                trailing = if (state.keywordInput.isNotEmpty() || state.activeKeyword.isNotEmpty()) {
                    {
                        FolioIconButton(
                            icon = FolioIcons.Close,
                            contentDescription = stringResource(R.string.library_history_search_clear),
                            onClick = actions.onSearchClear,
                            modifier = Modifier.testTag("history_search_clear"),
                        )
                    }
                } else {
                    null
                },
                modifier = Modifier
                    .padding(start = pageMargin, end = pageMargin, top = 10.dp)
                    .testTag("history_search_field"),
                inputModifier = Modifier.testTag("history_search_input"),
            )
            state.dateFilterStart?.let { start ->
                HistoryDateFilterBanner(
                    start = start,
                    onClear = actions.onClearDateFilter,
                    modifier = Modifier
                        .padding(start = pageMargin, end = pageMargin, top = 8.dp)
                        .testTag("history_date_filter"),
                )
            }
            HistoryBody(
                state = state,
                actions = actions,
                pageMargin = pageMargin,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            )
        }
    }
    if (state.moreOpen) {
        HistoryMoreOverlay(state = state, actions = actions, expanded = expanded)
    }
    if (state.clearConfirmOpen) {
        LibraryConfirmOverlay(
            expanded = expanded,
            title = stringResource(R.string.library_history_clear_dialog_title),
            message = stringResource(R.string.library_history_clear_dialog_message),
            cancelLabel = stringResource(R.string.library_history_clear_cancel),
            confirmLabel = stringResource(R.string.library_history_clear_confirm),
            onDismiss = actions.onDismissClearConfirm,
            onConfirm = actions.onConfirmClear,
            dialogTag = "history_clear_dialog",
            cancelTag = "history_clear_cancel",
            confirmTag = "history_clear_confirm",
        )
    }
    if (state.dateJumpOpen) {
        FolioDateJumpDialog(
            onConfirm = { jump -> actions.onConfirmDateJump(jump.param) },
            onDismissRequest = actions.onDismissDateJump,
            expanded = expanded,
        )
    }
}

@Composable
private fun HistoryBody(
    state: HistoryUiState,
    actions: HistoryActions,
    pageMargin: Dp,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier) {
        when {
            state.groups.isNotEmpty() -> HistoryList(
                groups = state.groups,
                actions = actions,
                pageMargin = pageMargin,
            )
            state.allCount > 0 && state.activeFilter -> Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                if (state.activeKeyword.isNotBlank()) {
                    FolioEmptyState(
                        icon = FolioIcons.Search,
                        title = stringResource(R.string.library_history_search_empty_title),
                        message = stringResource(R.string.library_history_search_empty_message),
                        actionLabel = stringResource(R.string.library_history_search_clear),
                        onAction = actions.onSearchClear,
                        modifier = Modifier.testTag("history_search_empty"),
                    )
                } else {
                    FolioEmptyState(
                        icon = FolioIcons.Clock,
                        title = stringResource(R.string.library_history_filter_empty_title),
                        message = stringResource(R.string.library_history_filter_empty_message),
                        actionLabel = stringResource(R.string.library_history_filter_clear),
                        onAction = actions.onClearDateFilter,
                        modifier = Modifier.testTag("history_filter_empty"),
                    )
                }
            }
            else -> Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                FolioEmptyState(
                    icon = FolioIcons.Clock,
                    title = stringResource(R.string.library_history_empty_title),
                    message = stringResource(R.string.library_history_empty_message),
                    modifier = Modifier.testTag("history_empty"),
                )
            }
        }
    }
}

@Composable
private fun HistoryList(
    groups: List<HistoryDateGroup>,
    actions: HistoryActions,
    pageMargin: Dp,
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("history_list"),
        contentPadding = PaddingValues(
            start = pageMargin,
            end = pageMargin,
            top = 4.dp,
            bottom = 28.dp,
        ),
    ) {
        groups.forEachIndexed { groupIndex, group ->
            item(key = "history_group_${group.date}") {
                HistoryGroupHeader(
                    group = group,
                    modifier = Modifier
                        .padding(top = if (groupIndex == 0) 12.dp else 18.dp, bottom = 2.dp)
                        .testTag("history_group_${group.date}"),
                )
            }
            itemsIndexed(
                items = group.entries,
                key = { _, entry -> entry.gid },
            ) { index, entry ->
                HistoryRow(
                    entry = entry,
                    showDivider = index != group.entries.lastIndex,
                    actions = actions,
                    modifier = Modifier.testTag("history_row_${entry.gid}"),
                )
            }
        }
    }
}

@Composable
private fun HistoryGroupHeader(
    group: HistoryDateGroup,
    modifier: Modifier = Modifier,
) {
    val date = group.date.toString()
    val label = when (group.kind) {
        HistoryGroupKind.TODAY -> stringResource(R.string.library_history_group_today, date)
        HistoryGroupKind.YESTERDAY -> stringResource(R.string.library_history_group_yesterday, date)
        HistoryGroupKind.EARLIER -> date
    }
    FolioKicker(text = label, modifier = modifier)
}

@Composable
private fun HistoryRow(
    entry: HistoryEntry,
    showDivider: Boolean,
    actions: HistoryActions,
    modifier: Modifier = Modifier,
) {
    val colors = FolioTheme.colors
    val token = entry.token.orEmpty()
    val title = entry.title?.takeIf { it.isNotBlank() }
        ?: entry.titleJpn?.takeIf { it.isNotBlank() }
        ?: "#${entry.gid}"
    val author = entry.uploader?.trim()?.takeIf { it.isNotEmpty() }?.let {
        if (it.startsWith("@")) it else "@$it"
    }
    val pages = entry.totalPages.takeIf { it > 0 }?.let {
        stringResource(R.string.library_pages_format, it)
    }
    val meta = listOfNotNull(author, pages).joinToString(" · ")
    val category = entry.category.toFavoriteFolioCategory()
    val totalPages = entry.totalPages
    val progressText = if (totalPages > 0) {
        stringResource(
            R.string.library_history_progress_format,
            entry.readPage.coerceIn(0, totalPages),
            totalPages,
        )
    } else {
        stringResource(
            R.string.library_history_progress_unknown,
            entry.readPage.coerceAtLeast(0),
        )
    }
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button) { actions.onOpenDetail(entry.gid, token, title) }
                .padding(vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            LibraryThumb(
                thumbUrl = entry.thumbUrl,
                modifier = Modifier
                    .size(width = 46.dp, height = 61.dp)
                    .clip(FolioShapes.Md)
                    .hairlineBorder(colors.border, FolioShapes.Md),
                iconSize = 20.dp,
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    text = title,
                    style = FolioTypography.CardTitle.copy(
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        fontWeight = FontWeight.SemiBold,
                    ),
                    color = colors.text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (category != null) {
                        FolioCategoryStamp(category = category)
                    }
                    if (meta.isNotEmpty()) {
                        Text(
                            text = meta,
                            style = FolioTypography.Meta.copy(fontSize = 11.sp, lineHeight = 15.sp),
                            color = colors.textTertiary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            Column(
                modifier = Modifier.width(64.dp),
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = progressText,
                    style = FolioTypography.Mono.copy(fontSize = 9.5.sp),
                    color = colors.textTertiary,
                    maxLines = 1,
                )
                FolioProgressBar(
                    progress = entry.progressFraction,
                    height = 2.dp,
                    modifier = Modifier.width(58.dp),
                    contentDescription = stringResource(R.string.library_history_progress_desc),
                )
            }
            FolioIconButton(
                icon = FolioIcons.Play,
                contentDescription = stringResource(R.string.library_history_continue),
                onClick = { actions.onContinueReading(entry.gid, token, title, entry.readPage) },
                modifier = Modifier.testTag("history_continue_${entry.gid}"),
            )
        }
        if (showDivider) {
            HorizontalDivider(thickness = HairlineBorder.Width, color = colors.border)
        }
    }
}

@Composable
private fun HistoryDateFilterBanner(
    start: LocalDate,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = FolioTheme.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(FolioShapes.Md)
            .background(colors.primarySoft)
            .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            imageVector = FolioIcons.Info,
            contentDescription = null,
            tint = colors.primary,
            modifier = Modifier.size(16.dp),
        )
        Text(
            text = stringResource(R.string.library_history_filter_active, start.toString()),
            style = FolioTypography.Meta,
            color = colors.text,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = stringResource(R.string.library_history_filter_clear),
            style = FolioTypography.Label,
            color = colors.primary,
            modifier = Modifier
                .clip(FolioShapes.Pill)
                .clickable(role = Role.Button, onClick = onClear)
                .padding(horizontal = 8.dp, vertical = 4.dp)
                .testTag("history_filter_clear"),
        )
    }
}

@Composable
private fun HistoryMoreOverlay(
    state: HistoryUiState,
    actions: HistoryActions,
    expanded: Boolean,
) {
    val colors = FolioTheme.colors
    LibraryOverlay(expanded = expanded, onDismissRequest = actions.onDismissMore) {
        Text(
            text = stringResource(R.string.library_history_more_title),
            style = FolioTypography.Section,
            color = colors.text,
        )
        Spacer(Modifier.height(6.dp))
        FolioSettingRow(
            title = stringResource(R.string.library_history_action_date_jump),
            icon = FolioIcons.Jump,
            onClick = actions.onOpenDateJump,
            showDivider = state.dateFilterStart != null,
            modifier = Modifier.testTag("history_action_date_jump"),
        )
        if (state.dateFilterStart != null) {
            FolioSettingRow(
                title = stringResource(R.string.library_history_action_clear_filter),
                icon = FolioIcons.Close,
                onClick = actions.onClearDateFilter,
                showDivider = false,
                modifier = Modifier.testTag("history_action_clear_filter"),
            )
        }
    }
}
