package com.emaki.feature.downloads

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.emaki.core.designsystem.components.FolioButton
import com.emaki.core.designsystem.components.FolioButtonVariant
import com.emaki.core.designsystem.components.FolioDialog
import com.emaki.core.designsystem.components.FolioIconButton
import com.emaki.core.designsystem.components.FolioPill
import com.emaki.core.designsystem.components.FolioSelectionAction
import com.emaki.core.designsystem.components.FolioSettingRow
import com.emaki.core.designsystem.components.FolioSheet
import com.emaki.core.designsystem.components.FolioToastMessage
import com.emaki.core.designsystem.icons.FolioIcons
import com.emaki.core.designsystem.theme.FolioShapes
import com.emaki.core.designsystem.theme.FolioTheme
import com.emaki.core.designsystem.theme.FolioTypography
import com.emaki.core.designsystem.theme.HairlineBorder
import com.emaki.core.designsystem.theme.hairlineBorder
import com.emaki.domain.download.DownloadLabel
import com.emaki.domain.download.DownloadProgress
import com.emaki.domain.download.DownloadTask
import com.emaki.domain.download.DownloadTaskStatus
import java.io.File

@Composable
internal fun DownloadCover(
    thumbUrl: String?,
    modifier: Modifier = Modifier,
) {
    val colors = FolioTheme.colors
    Box(
        modifier = modifier.background(colors.card2),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = FolioIcons.Image,
            contentDescription = null,
            tint = colors.textTertiary,
            modifier = Modifier.size(22.dp),
        )
        if (!thumbUrl.isNullOrBlank()) {
            val model: Any = if (thumbUrl.startsWith("http://") || thumbUrl.startsWith("https://")) {
                thumbUrl
            } else {
                File(thumbUrl)
            }
            AsyncImage(
                model = model,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize(),
            )
        }
    }
}

@Composable
internal fun DownloadProgressLine(
    progress: Float,
    modifier: Modifier = Modifier,
    done: Boolean = false,
    failed: Boolean = false,
    height: Dp = 3.dp,
) {
    val colors = FolioTheme.colors
    val fraction = progress.coerceIn(0f, 1f)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(FolioShapes.Pill)
            .background(colors.track),
    ) {
        if (fraction > 0f) {
            val brush = when {
                done -> SolidColor(colors.textTertiary.copy(alpha = 0.45f))
                failed -> SolidColor(colors.rose)
                else -> Brush.horizontalGradient(listOf(colors.barFillFrom, colors.barFillTo))
            }
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(fraction)
                    .clip(FolioShapes.Pill)
                    .background(brush),
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun DownloadTaskCard(
    entry: DownloadListEntry,
    selectionMode: Boolean,
    selected: Boolean,
    onClick: (DownloadTask) -> Unit,
    onLongPress: (DownloadTask) -> Unit,
    onActionClick: (DownloadTask) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = FolioTheme.colors
    val task = entry.task
    val progress = entry.progress
    val active = task.status == DownloadTaskStatus.DOWNLOADING ||
        task.status == DownloadTaskStatus.RESOLVING
    val borderColor = when {
        selectionMode && selected -> colors.primary
        active -> colors.borderStrong
        else -> colors.border
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(FolioShapes.Card)
            .background(colors.card)
            .hairlineBorder(borderColor, FolioShapes.Card)
            .combinedClickable(
                role = Role.Button,
                onClick = { onClick(task) },
                onLongClick = { onLongPress(task) },
            )
            .padding(11.dp)
            .testTag("download_card_${task.id}"),
        verticalAlignment = Alignment.Top,
    ) {
        if (active) {
            Box(
                modifier = Modifier
                    .padding(top = 18.dp)
                    .width(3.dp)
                    .height(40.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(colors.primary),
            )
            Spacer(Modifier.width(6.dp))
        }
        Box(modifier = Modifier.width(56.dp).height(75.dp)) {
            DownloadCover(
                thumbUrl = task.thumbUrl,
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(8.dp)),
            )
            if (selectionMode) {
                SelectionDot(
                    selected = selected,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .offset(x = (-4).dp, y = (-4).dp),
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f).heightIn(min = 75.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = task.title,
                        style = FolioTypography.CardTitle.copy(fontSize = 13.5.sp, lineHeight = 19.sp),
                        color = colors.text,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = cardMetaText(task, entry.label),
                        style = FolioTypography.Meta.copy(fontSize = 11.sp, lineHeight = 15.sp),
                        color = colors.textTertiary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                DownloadActionButton(
                    status = task.status,
                    onClick = { onActionClick(task) },
                    modifier = Modifier.testTag("download_action_${task.id}"),
                )
            }
            Spacer(Modifier.height(10.dp))
            val description = stringResource(R.string.downloads_card_progress_desc)
            DownloadProgressLine(
                progress = if (task.status == DownloadTaskStatus.COMPLETED) 1f else progress.fraction,
                done = task.status == DownloadTaskStatus.COMPLETED,
                failed = task.status == DownloadTaskStatus.FAILED,
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics { contentDescription = description },
            )
            Spacer(Modifier.height(7.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = cardLeftText(task, progress),
                    style = FolioTypography.Mono.copy(fontSize = 9.5.sp, lineHeight = 13.sp),
                    color = colors.textTertiary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                val trailing = cardTrailing(task, progress, colors)
                Text(
                    text = trailing.text,
                    style = FolioTypography.Mono.copy(
                        fontSize = 9.5.sp,
                        lineHeight = 13.sp,
                        fontWeight = if (trailing.accent) FontWeight.SemiBold else FontWeight.Medium,
                    ),
                    color = trailing.color,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun cardMetaText(task: DownloadTask, label: DownloadLabel?): String {
    val category = stringResource(task.category.labelRes())
    val labelName = label?.name
    return if (labelName != null) {
        stringResource(R.string.downloads_card_meta_with_label_format, category, task.pageCount, labelName)
    } else {
        stringResource(R.string.downloads_card_meta_format, category, task.pageCount)
    }
}

@Composable
private fun cardLeftText(task: DownloadTask, progress: DownloadProgress): String {
    val size = formatDownloadBytes(progress.doneBytes)
    return when (task.status) {
        DownloadTaskStatus.COMPLETED -> if (progress.doneBytes > 0L) {
            stringResource(R.string.downloads_card_completed_with_size, size)
        } else {
            stringResource(R.string.downloads_card_completed_no_size)
        }
        else -> when {
            progress.totalPages > 0 && progress.doneBytes > 0L -> stringResource(
                R.string.downloads_card_progress_format,
                progress.donePages,
                progress.totalPages,
                size,
            )
            progress.totalPages > 0 -> stringResource(
                R.string.downloads_card_progress_no_size_format,
                progress.donePages,
                progress.totalPages,
            )
            else -> stringResource(task.status.labelRes())
        }
    }
}

private data class CardTrailing(
    val text: String,
    val accent: Boolean,
    val color: Color,
)

@Composable
private fun cardTrailing(
    task: DownloadTask,
    progress: DownloadProgress,
    colors: com.emaki.core.designsystem.theme.FolioColors,
): CardTrailing = when (task.status) {
    DownloadTaskStatus.DOWNLOADING,
    DownloadTaskStatus.RESOLVING,
    -> CardTrailing(
        text = stringResource(R.string.downloads_card_percent_format, percentOf(progress.fraction)),
        accent = true,
        color = colors.primary,
    )
    DownloadTaskStatus.COMPLETED -> CardTrailing(
        text = formatDownloadTime(task.completedAt ?: task.updatedAt)
            ?: stringResource(R.string.downloads_status_completed),
        accent = false,
        color = colors.textTertiary,
    )
    DownloadTaskStatus.FAILED -> CardTrailing(
        text = stringResource(R.string.downloads_status_failed),
        accent = true,
        color = colors.rose,
    )
    else -> CardTrailing(
        text = stringResource(task.status.labelRes()),
        accent = false,
        color = colors.textTertiary,
    )
}

@Composable
private fun SelectionDot(
    selected: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = FolioTheme.colors
    val description = stringResource(
        if (selected) R.string.downloads_card_selected else R.string.downloads_card_not_selected,
    )
    Box(
        modifier = modifier
            .size(20.dp)
            .clip(CircleShape)
            .background(if (selected) colors.primary else colors.card)
            .hairlineBorder(
                if (selected) colors.primary else colors.borderStrong,
                CircleShape,
                width = 1.6.dp,
            )
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        if (selected) {
            Icon(
                imageVector = FolioIcons.Check,
                contentDescription = null,
                tint = colors.onPrimary,
                modifier = Modifier.size(12.dp),
            )
        }
    }
}

@Composable
private fun DownloadActionButton(
    status: DownloadTaskStatus,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = FolioTheme.colors
    val (icon, descriptionRes, tint, background, border) = when (status) {
        DownloadTaskStatus.DOWNLOADING,
        DownloadTaskStatus.RESOLVING,
        -> ActionStyle(
            icon = FolioIcons.Pause,
            descriptionRes = R.string.downloads_card_action_pause,
            tint = colors.text,
            background = Color.Transparent,
            border = colors.borderStrong,
        )
        DownloadTaskStatus.PAUSED -> ActionStyle(
            icon = FolioIcons.Play,
            descriptionRes = R.string.downloads_card_action_resume,
            tint = colors.text,
            background = Color.Transparent,
            border = colors.borderStrong,
        )
        DownloadTaskStatus.QUEUED -> ActionStyle(
            icon = FolioIcons.Play,
            descriptionRes = R.string.downloads_card_action_start,
            tint = colors.text,
            background = Color.Transparent,
            border = colors.borderStrong,
        )
        DownloadTaskStatus.FAILED -> ActionStyle(
            icon = FolioIcons.Refresh,
            descriptionRes = R.string.downloads_card_action_retry,
            tint = colors.rose,
            background = colors.roseSoft,
            border = Color.Transparent,
        )
        DownloadTaskStatus.COMPLETED -> ActionStyle(
            icon = FolioIcons.Check,
            descriptionRes = R.string.downloads_card_action_done,
            tint = colors.primary,
            background = colors.primarySoft,
            border = Color.Transparent,
        )
        DownloadTaskStatus.CANCELED -> ActionStyle(
            icon = FolioIcons.Stop,
            descriptionRes = R.string.downloads_status_canceled,
            tint = colors.textTertiary,
            background = Color.Transparent,
            border = colors.border,
        )
    }
    val description = stringResource(descriptionRes)
    Box(
        modifier = modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(background)
            .hairlineBorder(border, CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(15.dp),
        )
    }
}

private data class ActionStyle(
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    val descriptionRes: Int,
    val tint: Color,
    val background: Color,
    val border: Color,
)

@Composable
internal fun downloadsNoticeToastMessage(notice: DownloadNotice): FolioToastMessage = FolioToastMessage(
    text = notice.announcementText(),
    isError = notice.isError,
    testTag = "downloads_notice",
    dismissTag = "downloads_notice_dismiss",
    dismissContentDescription = stringResource(R.string.downloads_notice_dismiss),
)

@Composable
internal fun downloadSelectionActions(
    state: DownloadsUiState,
    actions: DownloadsActions,
): List<FolioSelectionAction> {
    val enabled = state.selectedTaskIds.isNotEmpty() && !state.mutating
    return listOf(
        FolioSelectionAction(
            icon = FolioIcons.Play,
            label = stringResource(R.string.downloads_action_start),
            onClick = actions.onStartSelected,
            enabled = enabled,
            testTag = "downloads_selection_start",
        ),
        FolioSelectionAction(
            icon = FolioIcons.Pause,
            label = stringResource(R.string.downloads_action_pause),
            onClick = actions.onPauseSelected,
            enabled = enabled,
            testTag = "downloads_selection_pause",
        ),
        FolioSelectionAction(
            icon = FolioIcons.Trash,
            label = stringResource(R.string.downloads_action_delete),
            onClick = actions.onRequestDeleteSelected,
            danger = true,
            enabled = enabled,
            testTag = "downloads_selection_delete",
        ),
        FolioSelectionAction(
            icon = FolioIcons.Shuffle,
            label = stringResource(R.string.downloads_action_shuffle),
            onClick = actions.onShuffleQueued,
            enabled = enabled,
            testTag = "downloads_selection_shuffle",
        ),
        FolioSelectionAction(
            icon = FolioIcons.Drag,
            label = stringResource(R.string.downloads_action_sort),
            onClick = actions.onOpenReorder,
            enabled = enabled,
            testTag = "downloads_selection_sort",
        ),
    )
}

@Composable
internal fun DownloadStatsRow(
    state: DownloadsUiState,
    pageMargin: Dp,
    modifier: Modifier = Modifier,
) {
    val colors = FolioTheme.colors
    Column(modifier = modifier.fillMaxWidth()) {
        HorizontalDivider(thickness = HairlineBorder.Width, color = colors.border)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = pageMargin),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            StatCell(
                value = state.activeCount.toString(),
                label = stringResource(R.string.downloads_stat_active),
                accent = true,
                modifier = Modifier.weight(1f).testTag("downloads_stat_active"),
            )
            StatCell(
                value = state.completedCount.toString(),
                label = stringResource(R.string.downloads_stat_completed),
                modifier = Modifier.weight(1f).testTag("downloads_stat_completed"),
            )
            StatCell(
                value = formatDownloadBytes(state.usedBytes),
                label = stringResource(R.string.downloads_stat_bytes),
                modifier = Modifier.weight(1f).testTag("downloads_stat_bytes"),
            )
        }
        HorizontalDivider(thickness = HairlineBorder.Width, color = colors.border)
    }
}

@Composable
private fun StatCell(
    value: String,
    label: String,
    modifier: Modifier = Modifier,
    accent: Boolean = false,
) {
    val colors = FolioTheme.colors
    Column(
        modifier = modifier.padding(vertical = 11.dp),
        verticalArrangement = Arrangement.spacedBy(1.dp),
    ) {
        Text(
            text = value,
            style = FolioTypography.DisplayTablet.copy(fontSize = 22.sp, lineHeight = 28.sp),
            color = if (accent) colors.primary else colors.text,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = label.uppercase(),
            style = FolioTypography.Mono.copy(fontSize = 9.sp, lineHeight = 12.sp, letterSpacing = 0.9.sp),
            color = colors.textTertiary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
internal fun DownloadLabelChipBar(
    state: DownloadsUiState,
    actions: DownloadsActions,
    pageMargin: Dp,
    modifier: Modifier = Modifier,
) {
    val colors = FolioTheme.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = pageMargin)
            .padding(top = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Text(
            text = stringResource(R.string.downloads_labels_label),
            style = FolioTypography.Kicker.copy(fontSize = 9.sp, letterSpacing = 1.sp),
            color = colors.textTertiary,
            maxLines = 1,
            modifier = Modifier.padding(end = 2.dp),
        )
        FolioPill(
            text = stringResource(R.string.downloads_label_all),
            count = state.tasks.size.toString(),
            selected = state.selectedLabelId == null,
            onClick = { actions.onSelectLabel(null) },
            modifier = Modifier.testTag("download_label_all"),
        )
        state.labels.forEach { label ->
            FolioPill(
                text = label.name,
                count = (state.labelCounts[label.id] ?: 0).toString(),
                selected = state.selectedLabelId == label.id,
                onClick = { actions.onSelectLabel(label.id) },
                modifier = Modifier.testTag("download_label_${label.id}"),
            )
        }
        FolioPill(
            text = stringResource(R.string.downloads_labels_manage),
            selected = false,
            onClick = actions.onOpenLabelManager,
            leadingIcon = FolioIcons.Plus,
            modifier = Modifier.testTag("downloads_labels_manage"),
        )
    }
}

@Composable
internal fun DownloadsTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    isError: Boolean = false,
    inputModifier: Modifier = Modifier,
) {
    val colors = FolioTheme.colors
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(42.dp)
            .clip(FolioShapes.Md)
            .background(colors.card)
            .hairlineBorder(if (isError) colors.rose else colors.border, FolioShapes.Md)
            .padding(horizontal = 13.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        if (value.isEmpty()) {
            Text(
                text = placeholder,
                style = FolioTypography.Body,
                color = colors.textTertiary,
            )
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            enabled = enabled,
            textStyle = FolioTypography.Body.copy(color = colors.text),
            cursorBrush = SolidColor(colors.primary),
            modifier = Modifier
                .fillMaxWidth()
                .then(inputModifier),
        )
    }
}

@Composable
internal fun DownloadsOverlay(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    if (expanded) {
        FolioDialog(onDismissRequest = onDismissRequest, content = content)
    } else {
        FolioSheet(
            onDismissRequest = onDismissRequest,
            skipPartiallyExpanded = true,
            content = content,
        )
    }
}

@Composable
internal fun DownloadsOverlays(
    state: DownloadsUiState,
    actions: DownloadsActions,
    expanded: Boolean,
) {
    if (state.sortMenuOpen) {
        DownloadSortOverlay(state, actions, expanded)
    }
    if (state.moreOpen) {
        DownloadMoreOverlay(state, actions, expanded)
    }
    if (state.labelManagerOpen) {
        DownloadLabelManagerOverlay(state, actions, expanded)
    }
    if (state.detailLabelTaskId != null) {
        DownloadDetailLabelEditorOverlay(state, actions, expanded)
    }
    if (state.deleteConfirmOpen) {
        DownloadDeleteConfirmOverlay(state, actions, expanded)
    }
    if (state.reorderOpen) {
        DownloadReorderOverlay(state, actions, expanded)
    }
    if (state.singleDeleteTaskId != null) {
        DownloadSingleDeleteOverlay(state, actions, expanded)
    }
    state.taskRename?.let { dialog ->
        DownloadTaskRenameOverlay(dialog, actions, expanded)
    }
}

@Composable
private fun DownloadSortOverlay(
    state: DownloadsUiState,
    actions: DownloadsActions,
    expanded: Boolean,
) {
    val colors = FolioTheme.colors
    DownloadsOverlay(expanded = expanded, onDismissRequest = actions.onDismissSort) {
        Text(
            text = stringResource(R.string.downloads_sort_title),
            style = FolioTypography.Section,
            color = colors.text,
            modifier = Modifier.testTag("downloads_sort_sheet"),
        )
        Spacer(Modifier.height(6.dp))
        DownloadSort.entries.forEach { sort ->
            val selected = state.sort == sort
            FolioSettingRow(
                title = stringResource(sort.labelRes()),
                onClick = { actions.onSelectSort(sort) },
                trailing = if (selected) {
                    {
                        Icon(
                            imageVector = FolioIcons.Check,
                            contentDescription = null,
                            tint = colors.primary,
                            modifier = Modifier.size(17.dp),
                        )
                    }
                } else {
                    null
                },
                modifier = Modifier.testTag("download_sort_${sort.name.lowercase()}"),
            )
        }
        FolioSettingRow(
            title = stringResource(R.string.downloads_sort_adjust),
            icon = FolioIcons.Drag,
            onClick = actions.onOpenReorder,
            showDivider = false,
            modifier = Modifier.testTag("download_sort_reorder"),
        )
    }
}

@Composable
private fun DownloadMoreOverlay(
    state: DownloadsUiState,
    actions: DownloadsActions,
    expanded: Boolean,
) {
    val colors = FolioTheme.colors
    val focused = state.focusedEntry()?.task
    DownloadsOverlay(expanded = expanded, onDismissRequest = actions.onDismissMore) {
        Text(
            text = stringResource(R.string.downloads_more_title),
            style = FolioTypography.Section,
            color = colors.text,
            modifier = Modifier.testTag("downloads_more_sheet"),
        )
        Spacer(Modifier.height(6.dp))
        FolioSettingRow(
            title = stringResource(R.string.downloads_more_select),
            icon = FolioIcons.CheckSq,
            onClick = if (state.hasTasks) {
                { actions.onEnterSelection() }
            } else {
                null
            },
            modifier = Modifier.testTag("download_more_select"),
        )
        FolioSettingRow(
            title = stringResource(R.string.downloads_more_labels),
            icon = FolioIcons.Tag,
            onClick = actions.onOpenLabelManager,
            modifier = Modifier.testTag("download_more_labels"),
        )
        FolioSettingRow(
            title = stringResource(R.string.downloads_more_reorder),
            icon = FolioIcons.Drag,
            onClick = actions.onOpenReorder,
            modifier = Modifier.testTag("download_more_reorder"),
        )
        FolioSettingRow(
            title = stringResource(R.string.downloads_more_import),
            subtitle = if (state.importing) {
                stringResource(R.string.downloads_detail_importing)
            } else {
                stringResource(R.string.downloads_more_import_subtitle)
            },
            icon = FolioIcons.Upload,
            onClick = if (state.importing) null else actions.onOpenImport,
            modifier = Modifier.testTag("download_more_import"),
        )
        FolioSettingRow(
            title = stringResource(R.string.downloads_more_rename),
            subtitle = focused?.title,
            icon = FolioIcons.Edit,
            onClick = focused?.let { task -> { actions.onOpenRenameTask(task.id) } },
            modifier = Modifier.testTag("download_more_rename"),
        )
        FolioSettingRow(
            title = stringResource(R.string.downloads_more_open_gallery),
            icon = FolioIcons.External,
            onClick = focused?.let { task -> { actions.onOpenGallery(task) } },
            showDivider = false,
            modifier = Modifier.testTag("download_more_open_gallery"),
        )
    }
}

@Composable
private fun DownloadLabelManagerOverlay(
    state: DownloadsUiState,
    actions: DownloadsActions,
    expanded: Boolean,
) {
    val colors = FolioTheme.colors
    val manager = state.labelManager
    DownloadsOverlay(expanded = expanded, onDismissRequest = actions.onDismissLabelManager) {
        val confirmId = manager.deleteConfirmLabelId
        if (confirmId != null) {
            val labelName = state.labels.firstOrNull { it.id == confirmId }?.name.orEmpty()
            val taskCount = state.labelCounts[confirmId] ?: 0
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("label_delete_confirm_dialog"),
            ) {
                Text(
                    text = stringResource(R.string.downloads_label_delete_title, labelName),
                    style = FolioTypography.Section,
                    color = colors.text,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.downloads_label_delete_message, taskCount),
                    style = FolioTypography.Meta,
                    color = colors.textSecondary,
                )
                manager.submitError?.let { error ->
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = stringResource(error.messageRes()),
                        style = FolioTypography.Meta,
                        color = colors.rose,
                        modifier = Modifier.testTag("label_manager_error"),
                    )
                }
                Spacer(Modifier.height(16.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FolioButton(
                        text = stringResource(R.string.downloads_label_delete_cancel),
                        onClick = actions.onDismissDeleteLabel,
                        variant = FolioButtonVariant.Tonal,
                        enabled = !manager.submitting && !state.mutating,
                        modifier = Modifier.testTag("label_delete_cancel"),
                    )
                    FolioButton(
                        text = stringResource(R.string.downloads_label_delete_confirm),
                        onClick = actions.onConfirmDeleteLabel,
                        variant = FolioButtonVariant.Primary,
                        enabled = !manager.submitting && !state.mutating,
                        modifier = Modifier.testTag("label_delete_confirm"),
                    )
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("label_manager"),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.downloads_label_manager_title),
                        style = FolioTypography.Section,
                        color = colors.text,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("label_manager_title"),
                    )
                    FolioIconButton(
                        icon = FolioIcons.Close,
                        contentDescription = stringResource(R.string.downloads_label_manager_done),
                        onClick = actions.onDismissLabelManager,
                        enabled = !manager.submitting && !state.mutating,
                        modifier = Modifier.testTag("label_manager_close"),
                    )
                }
                Text(
                    text = stringResource(R.string.downloads_label_manager_hint),
                    style = FolioTypography.Meta,
                    color = colors.textTertiary,
                )
                Spacer(Modifier.height(8.dp))
                if (manager.editorActive) {
                    val editingName = manager.editingLabelId?.let { id ->
                        state.labels.firstOrNull { it.id == id }?.name
                    }
                    LabelEditorPanel(
                        creating = manager.creating,
                        editingName = editingName,
                        draft = manager.draft,
                        error = manager.error,
                        submitError = manager.submitError,
                        submitting = manager.submitting || state.mutating,
                        actions = actions,
                    )
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 6.dp),
                    ) {
                        FolioButton(
                            text = stringResource(R.string.downloads_label_create),
                            icon = FolioIcons.Plus,
                            onClick = actions.onStartCreateLabel,
                            variant = FolioButtonVariant.Tonal,
                            enabled = !manager.submitting && !state.mutating,
                            modifier = Modifier.testTag("label_create_open"),
                        )
                    }
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 300.dp)
                        .verticalScroll(rememberScrollState()),
                ) {
                    state.labels.forEachIndexed { index, label ->
                        val canMoveUp = !label.isDefault &&
                            index > 0 &&
                            !state.labels[index - 1].isDefault
                        val canMoveDown = !label.isDefault &&
                            index < state.labels.lastIndex &&
                            !state.labels[index + 1].isDefault
                        LabelRow(
                            label = label,
                            taskCount = state.labelCounts[label.id] ?: 0,
                            canMoveUp = canMoveUp,
                            canMoveDown = canMoveDown,
                            enabled = !manager.submitting && !state.mutating,
                            actions = actions,
                        )
                        if (index != state.labels.lastIndex) {
                            HorizontalDivider(thickness = HairlineBorder.Width, color = colors.border)
                        }
                    }
                }
                if (!manager.editorActive) {
                    manager.submitError?.let { error ->
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = stringResource(error.messageRes()),
                            style = FolioTypography.Meta,
                            color = colors.rose,
                            modifier = Modifier.testTag("label_manager_error"),
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    FolioButton(
                        text = stringResource(R.string.downloads_label_manager_done),
                        onClick = actions.onDismissLabelManager,
                        variant = FolioButtonVariant.Tonal,
                        enabled = !manager.submitting && !state.mutating,
                        modifier = Modifier.testTag("label_manager_done"),
                    )
                }
            }
        }
    }
}

@Composable
private fun LabelEditorPanel(
    creating: Boolean,
    editingName: String?,
    draft: String,
    error: LabelNameError?,
    submitError: com.emaki.core.common.result.AppError?,
    submitting: Boolean,
    actions: DownloadsActions,
) {
    val colors = FolioTheme.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp)
            .testTag("label_editor"),
    ) {
        if (!creating && editingName != null) {
            Text(
                text = stringResource(R.string.downloads_label_edit_title, editingName),
                style = FolioTypography.Label,
                color = colors.textSecondary,
                modifier = Modifier.padding(bottom = 6.dp),
            )
        }
        DownloadsTextField(
            value = draft,
            onValueChange = actions.onLabelDraftChange,
            placeholder = stringResource(R.string.downloads_label_name_placeholder),
            enabled = !submitting,
            isError = error != null || submitError != null,
            modifier = Modifier.testTag("label_name_field"),
            inputModifier = Modifier.testTag("label_name_input"),
        )
        val errorText = error?.let { stringResource(it.messageRes()) }
            ?: submitError?.let { stringResource(it.messageRes()) }
        if (errorText != null) {
            Spacer(Modifier.height(6.dp))
            Text(
                text = errorText,
                style = FolioTypography.Meta,
                color = colors.rose,
                modifier = Modifier.testTag("label_name_error"),
            )
        }
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FolioButton(
                text = stringResource(R.string.downloads_label_editor_cancel),
                onClick = actions.onCancelLabelEditor,
                variant = FolioButtonVariant.Tonal,
                enabled = !submitting,
                modifier = Modifier.testTag("label_editor_cancel"),
            )
            FolioButton(
                text = stringResource(
                    if (creating) R.string.downloads_label_create_confirm else R.string.downloads_label_save,
                ),
                onClick = actions.onSubmitLabelEditor,
                variant = FolioButtonVariant.Primary,
                enabled = !submitting,
                modifier = Modifier.testTag("label_editor_confirm"),
            )
        }
    }
}

@Composable
private fun LabelRow(
    label: DownloadLabel,
    taskCount: Int,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    enabled: Boolean,
    actions: DownloadsActions,
) {
    val colors = FolioTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp)
            .testTag("label_row_${label.id}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .size(30.dp)
                .clip(RoundedCornerShape(9.dp))
                .background(if (label.isDefault) colors.primarySoft else colors.card2),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = if (label.isDefault) FolioIcons.Lock else FolioIcons.Tag,
                contentDescription = null,
                tint = if (label.isDefault) colors.primary else colors.textSecondary,
                modifier = Modifier.size(16.dp),
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Text(
                    text = label.name,
                    style = FolioTypography.Label.copy(fontWeight = FontWeight.W500),
                    color = colors.text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (label.isDefault) {
                    Box(
                        modifier = Modifier
                            .clip(FolioShapes.Xs)
                            .background(colors.primarySoft)
                            .padding(horizontal = 5.dp, vertical = 1.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.downloads_label_default_badge),
                            style = FolioTypography.Micro.copy(fontSize = 8.5.sp),
                            color = colors.primary,
                        )
                    }
                }
            }
            Text(
                text = if (label.isDefault) {
                    stringResource(R.string.downloads_label_default_hint)
                } else {
                    stringResource(R.string.downloads_label_task_count, taskCount)
                },
                style = FolioTypography.Meta.copy(fontSize = 11.sp, lineHeight = 15.sp),
                color = colors.textTertiary,
                maxLines = 1,
            )
        }
        if (!label.isDefault) {
            LabelActionButton(
                icon = FolioIcons.ChevD,
                description = stringResource(R.string.downloads_label_move_up),
                enabled = enabled && canMoveUp,
                onClick = { actions.onMoveLabelUp(label.id) },
                modifier = Modifier.testTag("label_up_${label.id}"),
                rotateDegrees = 180f,
            )
            LabelActionButton(
                icon = FolioIcons.ChevD,
                description = stringResource(R.string.downloads_label_move_down),
                enabled = enabled && canMoveDown,
                onClick = { actions.onMoveLabelDown(label.id) },
                modifier = Modifier.testTag("label_down_${label.id}"),
            )
            LabelActionButton(
                icon = FolioIcons.Edit,
                description = stringResource(R.string.downloads_label_rename),
                enabled = enabled,
                onClick = { actions.onStartRenameLabel(label.id) },
                modifier = Modifier.testTag("label_rename_${label.id}"),
            )
            LabelActionButton(
                icon = FolioIcons.Trash,
                description = stringResource(R.string.downloads_label_delete),
                enabled = enabled,
                onClick = { actions.onRequestDeleteLabel(label.id) },
                modifier = Modifier.testTag("label_delete_${label.id}"),
                tint = colors.rose,
            )
        }
    }
}

@Composable
private fun LabelActionButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color? = null,
    rotateDegrees: Float = 0f,
) {
    val colors = FolioTheme.colors
    val baseTint = tint ?: colors.textSecondary
    Box(
        modifier = modifier
            .size(40.dp)
            .clip(CircleShape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .then(if (rotateDegrees != 0f) Modifier.rotate(rotateDegrees) else Modifier)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (enabled) baseTint else baseTint.copy(alpha = 0.35f),
            modifier = Modifier.size(16.dp),
        )
    }
}

@Composable
private fun DownloadDetailLabelEditorOverlay(
    state: DownloadsUiState,
    actions: DownloadsActions,
    expanded: Boolean,
) {
    val colors = FolioTheme.colors
    val task = state.tasks.firstOrNull { it.id == state.detailLabelTaskId } ?: return
    DownloadsOverlay(expanded = expanded, onDismissRequest = actions.onDismissDetailLabels) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("detail_labels_dialog"),
        ) {
            Text(
                text = stringResource(R.string.downloads_detail_labels_editor_title),
                style = FolioTypography.Section,
                color = colors.text,
                modifier = Modifier.testTag("detail_labels_dialog_title"),
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = task.title,
                style = FolioTypography.Meta,
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.downloads_detail_labels_editor_hint),
                style = FolioTypography.Meta,
                color = colors.textTertiary,
            )
            Spacer(Modifier.height(8.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 320.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                state.labels.forEachIndexed { index, label ->
                    val selected = label.id in state.detailLabelDraft
                    FolioSettingRow(
                        title = label.name,
                        icon = if (label.isDefault) FolioIcons.Lock else FolioIcons.Tag,
                        accentIcon = selected,
                        value = if (selected) {
                            stringResource(R.string.downloads_detail_labels_selected)
                        } else {
                            null
                        },
                        onClick = { actions.onToggleDetailLabel(label.id) },
                        showDivider = index != state.labels.lastIndex,
                        modifier = Modifier.testTag("detail_label_option_${label.id}"),
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FolioButton(
                    text = stringResource(R.string.downloads_detail_labels_cancel),
                    onClick = actions.onDismissDetailLabels,
                    variant = FolioButtonVariant.Tonal,
                    enabled = !state.mutating,
                    modifier = Modifier.testTag("detail_labels_cancel"),
                )
                FolioButton(
                    text = stringResource(R.string.downloads_detail_labels_confirm),
                    onClick = actions.onConfirmDetailLabels,
                    variant = FolioButtonVariant.Primary,
                    enabled = !state.mutating,
                    modifier = Modifier.testTag("detail_labels_confirm"),
                )
            }
        }
    }
}

@Composable
private fun DownloadDeleteConfirmOverlay(
    state: DownloadsUiState,
    actions: DownloadsActions,
    expanded: Boolean,
) {
    val colors = FolioTheme.colors
    DownloadsOverlay(expanded = expanded, onDismissRequest = actions.onDismissDeleteConfirm) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("downloads_delete_dialog"),
        ) {
            Text(
                text = stringResource(R.string.downloads_delete_title, state.selectedTaskIds.size),
                style = FolioTypography.Section,
                color = colors.text,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.downloads_delete_message),
                style = FolioTypography.Meta,
                color = colors.textSecondary,
            )
            Spacer(Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FolioButton(
                    text = stringResource(R.string.downloads_delete_cancel),
                    onClick = actions.onDismissDeleteConfirm,
                    variant = FolioButtonVariant.Tonal,
                    enabled = !state.mutating,
                    modifier = Modifier.testTag("downloads_delete_cancel"),
                )
                FolioButton(
                    text = stringResource(R.string.downloads_delete_confirm),
                    onClick = actions.onConfirmDeleteSelected,
                    variant = FolioButtonVariant.Primary,
                    enabled = !state.mutating,
                    modifier = Modifier.testTag("downloads_delete_confirm"),
                )
            }
        }
    }
}

@Composable
private fun DownloadSingleDeleteOverlay(
    state: DownloadsUiState,
    actions: DownloadsActions,
    expanded: Boolean,
) {
    val taskId = state.singleDeleteTaskId ?: return
    val title = state.tasks.firstOrNull { it.id == taskId }?.title.orEmpty()
    val colors = FolioTheme.colors
    DownloadsOverlay(expanded = expanded, onDismissRequest = actions.onDismissSingleDelete) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("downloads_single_delete_dialog"),
        ) {
            Text(
                text = stringResource(R.string.downloads_single_delete_title),
                style = FolioTypography.Section,
                color = colors.text,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.downloads_single_delete_message, title),
                style = FolioTypography.Meta,
                color = colors.textSecondary,
            )
            Spacer(Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FolioButton(
                    text = stringResource(R.string.downloads_delete_cancel),
                    onClick = actions.onDismissSingleDelete,
                    variant = FolioButtonVariant.Tonal,
                    enabled = !state.mutating,
                    modifier = Modifier.testTag("downloads_single_delete_cancel"),
                )
                FolioButton(
                    text = stringResource(R.string.downloads_delete_confirm),
                    onClick = actions.onConfirmSingleDelete,
                    variant = FolioButtonVariant.Primary,
                    enabled = !state.mutating,
                    modifier = Modifier.testTag("downloads_single_delete_confirm"),
                )
            }
        }
    }
}

@Composable
private fun DownloadReorderOverlay(
    state: DownloadsUiState,
    actions: DownloadsActions,
    expanded: Boolean,
) {
    val colors = FolioTheme.colors
    val tasksById = state.tasks.associateBy { it.id }
    val ordered = state.reorderIds.mapNotNull { tasksById[it] }
    DownloadsOverlay(expanded = expanded, onDismissRequest = actions.onCancelReorder) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("downloads_reorder_dialog"),
        ) {
            Text(
                text = stringResource(R.string.downloads_reorder_title),
                style = FolioTypography.Section,
                color = colors.text,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.downloads_reorder_note),
                style = FolioTypography.Meta,
                color = colors.textSecondary,
            )
            Spacer(Modifier.height(8.dp))
            if (ordered.isEmpty()) {
                Text(
                    text = stringResource(R.string.downloads_reorder_empty),
                    style = FolioTypography.Meta,
                    color = colors.textTertiary,
                    modifier = Modifier
                        .padding(vertical = 16.dp)
                        .testTag("reorder_empty"),
                )
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 340.dp)
                        .verticalScroll(rememberScrollState()),
                ) {
                    ordered.forEachIndexed { index, task ->
                        key(task.id) {
                            ReorderRow(
                                index = index,
                                task = task,
                                ids = state.reorderIds,
                                onMove = actions.onMoveReorder,
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FolioButton(
                    text = stringResource(R.string.downloads_reorder_cancel),
                    onClick = actions.onCancelReorder,
                    variant = FolioButtonVariant.Tonal,
                    enabled = !state.mutating,
                    modifier = Modifier.testTag("reorder_cancel"),
                )
                FolioButton(
                    text = stringResource(R.string.downloads_reorder_save),
                    onClick = actions.onConfirmReorder,
                    variant = FolioButtonVariant.Primary,
                    enabled = ordered.isNotEmpty() && !state.mutating,
                    modifier = Modifier.testTag("reorder_confirm"),
                )
            }
        }
    }
}

@Composable
private fun ReorderRow(
    index: Int,
    task: DownloadTask,
    ids: List<Long>,
    onMove: (Int, Int) -> Unit,
) {
    val colors = FolioTheme.colors
    val currentIds by rememberUpdatedState(ids)
    val currentOnMove by rememberUpdatedState(onMove)
    val rowHeightPx = with(LocalDensity.current) { 56.dp.toPx() }
    var dragging by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(56.dp)
            .background(if (dragging) colors.card2 else Color.Transparent)
            .padding(horizontal = 4.dp)
            .testTag("reorder_row_${task.id}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = "${index + 1}",
            style = FolioTypography.Mono,
            color = colors.textTertiary,
            modifier = Modifier.width(22.dp),
        )
        Text(
            text = task.title,
            style = FolioTypography.Label.copy(fontWeight = FontWeight.W500),
            color = colors.text,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        val handleDescription = stringResource(R.string.downloads_reorder_handle)
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(colors.card)
                .hairlineBorder(colors.border, RoundedCornerShape(10.dp))
                .semantics { contentDescription = handleDescription }
                .pointerInput(task.id) {
                    var dragAccum = 0f
                    detectDragGestures(
                        onDragStart = {
                            dragging = true
                            dragAccum = 0f
                        },
                        onDragEnd = {
                            dragging = false
                            dragAccum = 0f
                        },
                        onDragCancel = {
                            dragging = false
                            dragAccum = 0f
                        },
                        onDrag = { change, dragAmount ->
                            change.consume()
                            dragAccum += dragAmount.y
                            val idsNow = currentIds
                            val from = idsNow.indexOf(task.id)
                            if (from < 0 || idsNow.size < 2) return@detectDragGestures
                            if (dragAccum >= rowHeightPx * 0.6f) {
                                val to = (from + 1).coerceAtMost(idsNow.lastIndex)
                                if (to != from) currentOnMove(from, to)
                                dragAccum = 0f
                            } else if (dragAccum <= -rowHeightPx * 0.6f) {
                                val to = (from - 1).coerceAtLeast(0)
                                if (to != from) currentOnMove(from, to)
                                dragAccum = 0f
                            }
                        },
                    )
                }
                .testTag("reorder_handle_${task.id}"),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = FolioIcons.Drag,
                contentDescription = null,
                tint = if (dragging) colors.primary else colors.textSecondary,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun DownloadTaskRenameOverlay(
    dialog: TaskRenameDialogState,
    actions: DownloadsActions,
    expanded: Boolean,
) {
    val colors = FolioTheme.colors
    DownloadsOverlay(expanded = expanded, onDismissRequest = actions.onDismissTaskRename) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("task_rename_dialog"),
        ) {
            Text(
                text = stringResource(R.string.downloads_rename_title),
                style = FolioTypography.Section,
                color = colors.text,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.downloads_rename_desc),
                style = FolioTypography.Meta,
                color = colors.textTertiary,
            )
            Spacer(Modifier.height(12.dp))
            DownloadsTextField(
                value = dialog.draft,
                onValueChange = actions.onTaskRenameDraftChange,
                placeholder = stringResource(R.string.downloads_rename_placeholder),
                enabled = !dialog.submitting,
                isError = dialog.error != null || dialog.serverError != null,
                modifier = Modifier.testTag("task_rename_field"),
                inputModifier = Modifier.testTag("task_rename_input"),
            )
            val errorText = dialog.error?.let { stringResource(it.messageRes()) }
                ?: dialog.serverError?.let { stringResource(it.messageRes()) }
            if (errorText != null) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = errorText,
                    style = FolioTypography.Meta,
                    color = colors.rose,
                    modifier = Modifier.testTag("task_rename_error"),
                )
            }
            Spacer(Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FolioButton(
                    text = stringResource(R.string.downloads_rename_cancel),
                    onClick = actions.onDismissTaskRename,
                    variant = FolioButtonVariant.Tonal,
                    enabled = !dialog.submitting,
                    modifier = Modifier.testTag("task_rename_cancel"),
                )
                FolioButton(
                    text = stringResource(R.string.downloads_rename_save),
                    onClick = actions.onSubmitTaskRename,
                    variant = FolioButtonVariant.Primary,
                    enabled = !dialog.submitting,
                    modifier = Modifier.testTag("task_rename_confirm"),
                )
            }
        }
    }
}
