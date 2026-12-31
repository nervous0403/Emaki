package com.emaki.feature.downloads

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.emaki.core.designsystem.components.FolioButton
import com.emaki.core.designsystem.components.FolioButtonVariant
import com.emaki.core.designsystem.components.FolioCategoryStamp
import com.emaki.core.designsystem.components.FolioDialog
import com.emaki.core.designsystem.components.FolioEmptyState
import com.emaki.core.designsystem.components.FolioIconButton
import com.emaki.core.designsystem.components.FolioPill
import com.emaki.core.designsystem.components.FolioTiltCover
import com.emaki.core.designsystem.components.FolioTopBar
import com.emaki.core.designsystem.icons.FolioIcons
import com.emaki.core.designsystem.theme.FolioLayout
import com.emaki.core.designsystem.theme.FolioShapes
import com.emaki.core.designsystem.theme.FolioTheme
import com.emaki.core.designsystem.theme.FolioTypography
import com.emaki.core.designsystem.theme.HairlineBorder
import com.emaki.core.designsystem.theme.hairlineBorder
import com.emaki.domain.download.DownloadPage
import com.emaki.domain.download.DownloadPageStatus
import com.emaki.domain.download.DownloadProgress
import com.emaki.domain.download.DownloadStorageNaming
import com.emaki.domain.download.DownloadTask
import com.emaki.domain.download.DownloadTaskStatus
import java.io.File

private const val DETAIL_PAGE_COLUMNS = 6
private const val TWO_COLUMN_MIN_WIDTH_DP = 560

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun DownloadDetailPane(
    state: DownloadsUiState,
    actions: DownloadsActions,
    modifier: Modifier = Modifier,
    entry: DownloadListEntry? = state.focusedEntry(),
    compact: Boolean = false,
) {
    if (entry == null) {
        Box(
            modifier = modifier,
            contentAlignment = Alignment.Center,
        ) {
            FolioEmptyState(
                icon = FolioIcons.Download,
                title = stringResource(R.string.downloads_detail_empty_title),
                message = stringResource(R.string.downloads_detail_empty_message),
                modifier = Modifier.testTag("downloads_detail_empty"),
            )
        }
        return
    }
    val colors = FolioTheme.colors
    val task = entry.task
    val progress = entry.progress
    val detailPages = state.detailPages
    val pageItems = remember(task.id, task.pageCount, detailPages) {
        DownloadDetailPresenter.pageItems(task, detailPages)
    }
    val coverLocalPath = remember(pageItems) {
        pageItems.firstOrNull { it.status == DownloadPageStatus.DONE && !it.filePath.isNullOrBlank() }?.filePath
    }
    val shareable = remember(detailPages) {
        DownloadDetailPresenter.shareableFiles(detailPages)
    }
    val pageMargin = if (compact) FolioLayout.Phone.PageMargin else FolioLayout.Tablet.PageMargin
    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .testTag("downloads_detail_pane"),
    ) {
        FolioTopBar(
            title = task.title,
            kicker = stringResource(R.string.downloads_detail_kicker),
            titleStyle = if (compact) FolioTypography.Display else FolioTypography.DisplayTablet,
            startPadding = pageMargin,
            titleMarquee = true,
            titleModifier = Modifier.testTag("downloads_detail_title"),
            navigation = {
                FolioIconButton(
                    icon = FolioIcons.Back,
                    contentDescription = stringResource(R.string.downloads_detail_back),
                    onClick = actions.onDetailBack,
                    modifier = Modifier.testTag("downloads_detail_back"),
                )
            },
            actions = {
                if (state.importing) {
                    Text(
                        text = stringResource(R.string.downloads_detail_importing),
                        style = FolioTypography.Meta,
                        color = colors.textSecondary,
                        modifier = Modifier.testTag("detail_importing"),
                    )
                }
            },
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = pageMargin,
                    end = pageMargin,
                    top = 2.dp,
                    bottom = if (compact) 12.dp else 20.dp,
                ),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(if (compact) 16.dp else 20.dp)) {
                FolioTiltCover(
                    model = task.thumbUrl ?: coverLocalPath,
                    shape = RoundedCornerShape(11.dp),
                    placeholderIconSize = 22.dp,
                    modifier = Modifier
                        .width(if (compact) 92.dp else 112.dp)
                        .testTag("downloads_detail_cover"),
                )
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(top = 2.dp),
                ) {
                    task.titleJpn?.takeIf { it.isNotBlank() }?.let { jpn ->
                        Text(
                            text = jpn,
                            style = FolioTypography.Meta,
                            color = colors.textSecondary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("downloads_detail_title_jpn"),
                        )
                        Spacer(Modifier.height(6.dp))
                    }
                    DownloadMetaLine(
                        task = task,
                        progress = progress,
                    )
                    Spacer(Modifier.height(10.dp))
                    val percentText = stringResource(
                        R.string.downloads_detail_percent_format,
                        percentOf(progress.fraction),
                    )
                    val summaryText = stringResource(
                        R.string.downloads_detail_pages_format,
                        progress.donePages,
                        progress.totalPages,
                        formatDownloadBytes(progress.doneBytes),
                    ) + " · " + stringResource(task.status.labelRes())
                    val percentStyle = FolioTypography.Display.copy(
                        fontSize = if (compact) 32.sp else 34.sp,
                        lineHeight = if (compact) 36.sp else 38.sp,
                    )
                    val summaryStyle = FolioTypography.Mono.copy(fontSize = 10.sp, lineHeight = 14.sp)
                    if (compact) {
                        Column {
                            Text(
                                text = percentText,
                                style = percentStyle,
                                color = colors.text,
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = summaryText,
                                style = summaryStyle,
                                color = colors.textTertiary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    } else {
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(
                                text = percentText,
                                style = percentStyle,
                                color = colors.text,
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = summaryText,
                                style = summaryStyle,
                                color = colors.textTertiary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    DownloadProgressLine(
                        progress = if (task.status == DownloadTaskStatus.COMPLETED) 1f else progress.fraction,
                        done = task.status == DownloadTaskStatus.COMPLETED,
                        failed = task.status == DownloadTaskStatus.FAILED,
                        height = 4.dp,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(12.dp))
                    DetailPrimaryActions(
                        task = task,
                        progress = progress,
                        actions = actions,
                    )
                    if (!compact) {
                        Spacer(Modifier.height(8.dp))
                        DetailIconActions(
                            task = task,
                            pageItems = pageItems,
                            shareEnabled = shareable.isNotEmpty(),
                            actions = actions,
                        )
                    }
                    if (task.status != DownloadTaskStatus.COMPLETED) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = if (progress.donePages > 0) {
                                stringResource(
                                    R.string.downloads_detail_offline_partial,
                                    progress.donePages,
                                    progress.totalPages,
                                )
                            } else {
                                stringResource(R.string.downloads_detail_offline_none)
                            },
                            style = FolioTypography.Meta,
                            color = colors.textTertiary,
                            modifier = Modifier.testTag("detail_offline_hint"),
                        )
                    }
                }
            }
            if (compact) {
                Spacer(Modifier.height(10.dp))
                DetailIconActions(
                    task = task,
                    pageItems = pageItems,
                    shareEnabled = shareable.isNotEmpty(),
                    actions = actions,
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                )
            }
            Spacer(Modifier.height(18.dp))
            HorizontalDivider(thickness = HairlineBorder.Width, color = colors.border)
            Spacer(Modifier.height(16.dp))
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                if (maxWidth >= TWO_COLUMN_MIN_WIDTH_DP.dp) {
                    Row(horizontalArrangement = Arrangement.spacedBy(22.dp)) {
                        Column(modifier = Modifier.weight(1.35f)) {
                            DetailLabelsSection(entry = entry, actions = actions)
                            Spacer(Modifier.height(16.dp))
                            DetailPagesSection(
                                task = task,
                                progress = progress,
                                pageItems = pageItems,
                                actions = actions,
                            )
                        }
                        TaskInfoCard(
                            task = task,
                            progress = progress,
                            pages = detailPages,
                            nowMillis = state.nowMillis,
                            modifier = Modifier.weight(1f),
                        )
                    }
                } else {
                    Column {
                        DetailLabelsSection(entry = entry, actions = actions)
                        Spacer(Modifier.height(16.dp))
                        TaskInfoCard(
                            task = task,
                            progress = progress,
                            pages = detailPages,
                            nowMillis = state.nowMillis,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(16.dp))
                        DetailPagesSection(
                            task = task,
                            progress = progress,
                            pageItems = pageItems,
                            actions = actions,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DetailIconActions(
    task: DownloadTask,
    pageItems: List<DownloadPageItem>,
    shareEnabled: Boolean,
    actions: DownloadsActions,
    modifier: Modifier = Modifier,
    horizontalArrangement: Arrangement.Horizontal = Arrangement.spacedBy(6.dp),
) {
    Row(
        modifier = modifier,
        horizontalArrangement = horizontalArrangement,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FolioIconButton(
            icon = FolioIcons.Folder,
            contentDescription = stringResource(R.string.downloads_detail_open_directory),
            onClick = { actions.onDetailOpenDirectory(task) },
            enabled = task.status != DownloadTaskStatus.QUEUED || pageItems.any { it.status == DownloadPageStatus.DONE },
            modifier = Modifier.testTag("detail_action_directory"),
        )
        FolioIconButton(
            icon = FolioIcons.Share,
            contentDescription = stringResource(R.string.downloads_detail_share),
            onClick = { actions.onDetailShare(task) },
            enabled = shareEnabled,
            modifier = Modifier.testTag("detail_action_share"),
        )
        FolioIconButton(
            icon = FolioIcons.Edit,
            contentDescription = stringResource(R.string.downloads_detail_rename),
            onClick = { actions.onOpenRenameTask(task.id) },
            modifier = Modifier.testTag("detail_action_rename"),
        )
        FolioIconButton(
            icon = FolioIcons.External,
            contentDescription = stringResource(R.string.downloads_detail_open_gallery),
            onClick = { actions.onOpenGallery(task) },
            modifier = Modifier.testTag("detail_action_open_gallery"),
        )
        FolioIconButton(
            icon = FolioIcons.Trash,
            contentDescription = stringResource(R.string.downloads_detail_delete),
            onClick = { actions.onDetailDelete(task) },
            modifier = Modifier.testTag("detail_action_delete"),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DetailPrimaryActions(
    task: DownloadTask,
    progress: DownloadProgress,
    actions: DownloadsActions,
) {
    val active = task.status == DownloadTaskStatus.RESOLVING ||
        task.status == DownloadTaskStatus.DOWNLOADING ||
        task.status == DownloadTaskStatus.QUEUED
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        when (task.status) {
            DownloadTaskStatus.DOWNLOADING,
            DownloadTaskStatus.RESOLVING,
            -> DetailToggleButton(
                labelRes = R.string.downloads_action_pause,
                icon = FolioIcons.Pause,
                onClick = { actions.onTaskActionClick(task) },
            )
            DownloadTaskStatus.PAUSED -> DetailToggleButton(
                labelRes = R.string.downloads_card_action_resume,
                icon = FolioIcons.Play,
                onClick = { actions.onTaskActionClick(task) },
            )
            DownloadTaskStatus.QUEUED -> DetailToggleButton(
                labelRes = R.string.downloads_card_action_start,
                icon = FolioIcons.Play,
                onClick = { actions.onTaskActionClick(task) },
            )
            DownloadTaskStatus.FAILED -> DetailToggleButton(
                labelRes = R.string.downloads_card_action_retry,
                icon = FolioIcons.Refresh,
                onClick = { actions.onTaskActionClick(task) },
            )
            DownloadTaskStatus.COMPLETED,
            DownloadTaskStatus.CANCELED,
            -> Unit
        }
        if (active) {
            FolioButton(
                text = stringResource(R.string.downloads_detail_action_stop),
                icon = FolioIcons.Stop,
                onClick = { actions.onDetailStop(task) },
                variant = FolioButtonVariant.Tonal,
                modifier = Modifier.testTag("detail_action_stop"),
            )
        }
        FolioButton(
            text = stringResource(R.string.downloads_detail_read),
            icon = FolioIcons.Book,
            onClick = { actions.onDetailOpenReader(task) },
            variant = FolioButtonVariant.Tonal,
            enabled = DownloadDetailPresenter.canRead(task, progress),
            modifier = Modifier.testTag("detail_action_read"),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DownloadMetaLine(
    task: DownloadTask,
    progress: DownloadProgress,
) {
    val colors = FolioTheme.colors
    val folioCategory = task.category.toFolioCategory()
    val uploader = task.uploader?.trim()?.takeIf { it.isNotEmpty() }
    val pageCount = progress.totalPages.takeIf { it > 0 } ?: task.pageCount
    val postedAt = task.postedAt?.trim()?.takeIf { it.isNotEmpty() }
    val lineHeight = FolioTypography.Meta.lineHeight
    Column(modifier = Modifier.fillMaxWidth()) {
        FlowRow(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("downloads_detail_meta_line"),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            FolioCategoryStamp(
                label = stringResource(task.category.labelRes()),
                color = folioCategory?.color ?: colors.textTertiary,
                modifier = Modifier.testTag("downloads_detail_category_stamp"),
            )
            var hasMeta = false
            if (uploader != null) {
                Text(
                    text = if (uploader.startsWith("@")) uploader else "@$uploader",
                    style = FolioTypography.Meta.copy(fontSize = 12.sp, lineHeight = lineHeight),
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("downloads_detail_uploader"),
                )
                hasMeta = true
            }
            if (pageCount > 0) {
                if (hasMeta) MetaSlash(lineHeight)
                Text(
                    text = stringResource(R.string.downloads_detail_meta_pages, pageCount),
                    style = FolioTypography.Meta.copy(fontSize = 12.sp, lineHeight = lineHeight),
                    color = colors.textSecondary,
                    maxLines = 1,
                    modifier = Modifier.testTag("downloads_detail_pages"),
                )
                hasMeta = true
            }
        }
        if (postedAt != null) {
            Spacer(Modifier.height(3.dp))
            Text(
                text = postedAt,
                style = FolioTypography.Mono.copy(fontSize = 9.5.sp, lineHeight = lineHeight),
                color = colors.textTertiary,
                maxLines = 1,
                modifier = Modifier.testTag("downloads_detail_posted_at"),
            )
        }
    }
}

@Composable
private fun MetaSlash(lineHeight: androidx.compose.ui.unit.TextUnit) {
    Text(
        text = "/",
        style = FolioTypography.Meta.copy(lineHeight = lineHeight),
        color = FolioTheme.colors.textTertiary,
    )
}

@Composable
private fun DetailToggleButton(
    labelRes: Int,
    icon: ImageVector,
    onClick: () -> Unit,
) {
    FolioButton(
        text = stringResource(labelRes),
        icon = icon,
        onClick = onClick,
        variant = FolioButtonVariant.Primary,
        modifier = Modifier.testTag("detail_action_toggle"),
    )
}

@Composable
private fun DetailPagesSection(
    task: DownloadTask,
    progress: DownloadProgress,
    pageItems: List<DownloadPageItem>,
    actions: DownloadsActions,
) {
    val colors = FolioTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.downloads_detail_pages_title),
            style = FolioTypography.Section,
            color = colors.text,
            modifier = Modifier.weight(1f),
        )
        if (progress.totalPages > 0) {
            Text(
                text = stringResource(
                    R.string.downloads_detail_pages_count,
                    progress.donePages.coerceAtMost(progress.totalPages),
                    progress.totalPages,
                ),
                style = FolioTypography.Mono.copy(fontSize = 10.sp, lineHeight = 14.sp),
                color = colors.textTertiary,
                modifier = Modifier.testTag("detail_pages_count"),
            )
        }
    }
    Spacer(Modifier.height(8.dp))
    if (pageItems.isEmpty()) {
        Text(
            text = stringResource(R.string.downloads_detail_pages_pending_hint),
            style = FolioTypography.Meta,
            color = colors.textTertiary,
            modifier = Modifier.testTag("detail_pages_empty"),
        )
        return
    }
    Column(
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("detail_pages_grid"),
    ) {
        pageItems.chunked(DETAIL_PAGE_COLUMNS).forEach { rowItems ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                rowItems.forEach { item ->
                    DetailPageCell(
                        item = item,
                        onRetry = { actions.onDetailRetryPage(task.id, item.pageIndex) },
                        onOpen = { actions.onDetailOpenReaderAtPage(task, item.pageNumber) },
                        modifier = Modifier.weight(1f),
                    )
                }
                repeat(DETAIL_PAGE_COLUMNS - rowItems.size) {
                    Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun DetailPageCell(
    item: DownloadPageItem,
    onRetry: () -> Unit,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = FolioTheme.colors
    val shape = RoundedCornerShape(5.dp)
    val failed = item.status == DownloadPageStatus.FAILED
    val openable = item.status == DownloadPageStatus.DONE
    val borderColor = when (item.status) {
        DownloadPageStatus.FAILED -> colors.rose
        DownloadPageStatus.DOWNLOADING -> colors.primary
        DownloadPageStatus.DONE,
        DownloadPageStatus.PENDING,
        -> colors.border
    }
    val background = when (item.status) {
        DownloadPageStatus.DONE -> colors.card2
        DownloadPageStatus.DOWNLOADING -> colors.primarySoft
        DownloadPageStatus.FAILED -> colors.roseSoft
        DownloadPageStatus.PENDING -> colors.card
    }
    val description = when (item.status) {
        DownloadPageStatus.DONE -> stringResource(R.string.downloads_detail_page_done, item.pageNumber)
        DownloadPageStatus.DOWNLOADING -> stringResource(R.string.downloads_detail_page_downloading, item.pageNumber)
        DownloadPageStatus.PENDING -> stringResource(R.string.downloads_detail_page_pending, item.pageNumber)
        DownloadPageStatus.FAILED -> stringResource(R.string.downloads_detail_page_failed_retry, item.pageNumber)
    }
    Box(
        modifier = modifier
            .aspectRatio(2f / 3f)
            .clip(shape)
            .background(background)
            .hairlineBorder(borderColor, shape)
            .then(
                when {
                    failed -> Modifier.clickable(role = Role.Button, onClick = onRetry)
                    openable -> Modifier.clickable(role = Role.Button, onClick = onOpen)
                    else -> Modifier
                },
            )
            .semantics { contentDescription = description }
            .testTag("detail_page_${item.pageIndex}"),
        contentAlignment = Alignment.Center,
    ) {
        if (item.status == DownloadPageStatus.DONE && !item.filePath.isNullOrBlank()) {
            AsyncImage(
                model = File(item.filePath),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize(),
            )
        }
        when (item.status) {
            DownloadPageStatus.DONE -> Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(3.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(Color.Black.copy(alpha = 0.45f))
                    .padding(horizontal = 3.dp, vertical = 1.dp),
            ) {
                Text(
                    text = item.pageNumber.toString(),
                    style = FolioTypography.Mono.copy(fontSize = 8.sp, lineHeight = 10.sp),
                    color = Color.White,
                )
            }
            DownloadPageStatus.DOWNLOADING -> Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                CircularProgressIndicator(
                    color = colors.primary,
                    strokeWidth = 1.5.dp,
                    modifier = Modifier.size(14.dp),
                )
                Text(
                    text = item.pageNumber.toString(),
                    style = FolioTypography.Mono.copy(fontSize = 8.sp, lineHeight = 10.sp),
                    color = colors.primary,
                )
            }
            DownloadPageStatus.PENDING -> Text(
                text = item.pageNumber.toString(),
                style = FolioTypography.Mono.copy(fontSize = 9.sp, lineHeight = 12.sp),
                color = colors.textTertiary.copy(alpha = 0.7f),
            )
            DownloadPageStatus.FAILED -> Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Icon(
                    imageVector = FolioIcons.Refresh,
                    contentDescription = null,
                    tint = colors.rose,
                    modifier = Modifier.size(14.dp),
                )
                Text(
                    text = item.pageNumber.toString(),
                    style = FolioTypography.Mono.copy(fontSize = 8.sp, lineHeight = 10.sp),
                    color = colors.rose,
                )
            }
        }
    }
}

@Composable
private fun DetailLabelsSection(
    entry: DownloadListEntry,
    actions: DownloadsActions,
) {
    val colors = FolioTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.downloads_detail_label),
            style = FolioTypography.Section,
            color = colors.text,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = stringResource(R.string.downloads_detail_labels_manage),
            style = FolioTypography.Meta,
            color = colors.primary,
            modifier = Modifier
                .clip(FolioShapes.Pill)
                .clickable(role = Role.Button, onClick = actions.onOpenLabelManager)
                .padding(horizontal = 6.dp, vertical = 3.dp)
                .testTag("detail_labels_manage"),
        )
    }
    Spacer(Modifier.height(8.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        entry.label?.let { label ->
            DownloadTagChip(
                name = label.name,
                modifier = Modifier.testTag("detail_label_chip"),
            )
        }
    }
}

@Composable
private fun TaskInfoCard(
    task: DownloadTask,
    progress: DownloadProgress,
    pages: List<DownloadPage>,
    nowMillis: Long,
    modifier: Modifier = Modifier,
) {
    val colors = FolioTheme.colors
    val context = LocalContext.current
    var fullPathDialog by remember { mutableStateOf(false) }
    val elapsed = DownloadDetailPresenter.elapsedMillis(task, nowMillis)
    val speed = DownloadDetailPresenter.averageBytesPerSecond(task, progress, nowMillis)
    val savedLocation = DownloadDetailPresenter.saveLocation(task, pages)
    val fullPath = savedLocation ?: remember(task.id, context) {
        File(context.applicationContext.filesDir, "downloads/${DownloadStorageNaming.folderName(task.id)}")
            .absolutePath
    }
    val statusColor = when (task.status) {
        DownloadTaskStatus.DOWNLOADING,
        DownloadTaskStatus.RESOLVING,
        -> colors.primary
        DownloadTaskStatus.COMPLETED -> colors.pine
        DownloadTaskStatus.FAILED -> colors.rose
        else -> colors.text
    }
    Column(
        modifier = modifier
            .clip(FolioShapes.Card)
            .background(colors.card)
            .hairlineBorder(colors.border, FolioShapes.Card)
            .padding(14.dp)
            .testTag("detail_task_info"),
    ) {
        Text(
            text = stringResource(R.string.downloads_detail_task_info),
            style = FolioTypography.Label,
            color = colors.textSecondary,
        )
        Spacer(Modifier.height(8.dp))
        DetailInfoRow(
            label = stringResource(R.string.downloads_detail_info_status),
            value = stringResource(task.status.labelRes()),
            valueColor = statusColor,
            testTag = "detail_info_status",
        )
        DetailInfoRow(
            label = stringResource(R.string.downloads_detail_info_pages),
            value = stringResource(
                R.string.downloads_detail_info_value_pages,
                progress.donePages,
                progress.totalPages,
            ),
            testTag = "detail_info_pages",
        )
        DetailInfoRow(
            label = stringResource(R.string.downloads_detail_info_speed),
            value = formatDownloadSpeed(speed) ?: stringResource(R.string.downloads_detail_info_empty),
            testTag = "detail_info_speed",
        )
        DetailInfoRow(
            label = stringResource(R.string.downloads_detail_info_elapsed),
            value = formatDownloadDuration(elapsed) ?: stringResource(R.string.downloads_detail_info_empty),
            testTag = "detail_info_elapsed",
        )
        DetailActionInfoRow(
            label = stringResource(R.string.downloads_detail_info_storage),
            actionLabel = stringResource(R.string.downloads_detail_storage_action),
            testTag = "detail_info_storage",
            onClick = { fullPathDialog = true },
        )
        DetailInfoRow(
            label = stringResource(R.string.downloads_detail_info_posted),
            value = task.postedAt?.takeIf { it.isNotBlank() }
                ?: stringResource(R.string.downloads_detail_info_empty),
            mono = true,
            testTag = "detail_info_posted",
        )
        DetailInfoRow(
            label = stringResource(R.string.downloads_detail_info_added),
            value = formatDownloadTimestamp(task.createdAt) ?: stringResource(R.string.downloads_detail_info_empty),
            mono = true,
            testTag = "detail_info_added",
        )
    }
    if (fullPathDialog) {
        val clipboard = LocalClipboardManager.current
        FolioDialog(onDismissRequest = { fullPathDialog = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("detail_full_path_dialog"),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = stringResource(R.string.downloads_detail_storage_full_path_title),
                    style = FolioTypography.TitlePhone,
                    color = colors.text,
                )
                Text(
                    text = stringResource(R.string.downloads_detail_storage_full_path_hint),
                    style = FolioTypography.Meta,
                    color = colors.textSecondary,
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(FolioShapes.Md)
                        .background(colors.card)
                        .hairlineBorder(colors.border, FolioShapes.Md)
                        .padding(12.dp),
                ) {
                    SelectionContainer {
                        Text(
                            text = fullPath,
                            style = FolioTypography.Mono.copy(fontSize = 11.sp, lineHeight = 16.sp),
                            color = colors.text,
                            modifier = Modifier.testTag("detail_full_path_value"),
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FolioButton(
                        text = stringResource(R.string.downloads_detail_storage_full_path_close),
                        onClick = { fullPathDialog = false },
                        variant = FolioButtonVariant.Tonal,
                        modifier = Modifier.testTag("detail_full_path_close"),
                    )
                    FolioButton(
                        text = stringResource(R.string.downloads_detail_storage_full_path_copy),
                        onClick = { clipboard.setText(AnnotatedString(fullPath)) },
                        variant = FolioButtonVariant.Primary,
                        modifier = Modifier.testTag("detail_full_path_copy"),
                    )
                }
            }
        }
    }
}

@Composable
private fun DetailActionInfoRow(
    label: String,
    actionLabel: String,
    testTag: String,
    onClick: () -> Unit,
) {
    val colors = FolioTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = FolioTypography.Meta,
            color = colors.textTertiary,
            modifier = Modifier.weight(1f),
        )
        FolioPill(
            text = actionLabel,
            selected = false,
            onClick = onClick,
            modifier = Modifier.testTag(testTag),
        )
    }
}

@Composable
private fun DetailInfoRow(
    label: String,
    value: String,
    testTag: String,
    valueColor: Color = androidx.compose.ui.graphics.Color.Unspecified,
    mono: Boolean = false,
) {
    val colors = FolioTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = FolioTypography.Meta,
            color = colors.textTertiary,
        )
        Text(
            text = value,
            style = if (mono) {
                FolioTypography.Mono.copy(fontSize = 10.sp, lineHeight = 14.sp)
            } else {
                FolioTypography.Meta
            },
            color = if (valueColor == Color.Unspecified) colors.text else valueColor,
            textAlign = androidx.compose.ui.text.style.TextAlign.End,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .testTag(testTag),
        )
    }
}

@Composable
private fun DownloadTagChip(
    name: String,
    modifier: Modifier = Modifier,
) {
    val colors = FolioTheme.colors
    Box(
        modifier = modifier
            .clip(FolioShapes.Pill)
            .background(colors.card)
            .hairlineBorder(colors.border, FolioShapes.Pill)
            .padding(horizontal = 10.dp, vertical = 4.dp),
    ) {
        Text(
            text = name,
            style = FolioTypography.Tag,
            color = colors.textSecondary,
            maxLines = 1,
        )
    }
}
