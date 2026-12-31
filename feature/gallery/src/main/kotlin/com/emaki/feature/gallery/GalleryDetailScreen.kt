package com.emaki.feature.gallery

import androidx.annotation.StringRes
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.emaki.core.common.result.AppError
import com.emaki.core.designsystem.components.FolioButton
import com.emaki.core.designsystem.components.FolioButtonVariant
import com.emaki.core.designsystem.components.FolioCategoryStamp
import com.emaki.core.designsystem.components.FolioErrorState
import com.emaki.core.designsystem.components.FolioIconButton
import com.emaki.core.designsystem.components.FolioIconButtonStyle
import com.emaki.core.designsystem.components.FolioMetaDot
import com.emaki.core.designsystem.components.FolioRatingStars
import com.emaki.core.designsystem.components.FolioSkeletonBlock
import com.emaki.core.designsystem.components.FolioTiltCover
import com.emaki.core.designsystem.components.FolioToastHost
import com.emaki.core.designsystem.components.FolioToastMessage
import com.emaki.core.designsystem.components.FolioToastPlacement
import com.emaki.core.designsystem.components.FolioTopBar
import com.emaki.core.designsystem.icons.FolioIcons
import com.emaki.core.designsystem.theme.FolioLayout
import com.emaki.core.designsystem.theme.FolioMetaTone
import com.emaki.core.designsystem.theme.FolioShapes
import com.emaki.core.designsystem.theme.FolioTheme
import com.emaki.core.designsystem.theme.FolioTypography
import com.emaki.core.designsystem.theme.hairlineBorder
import com.emaki.domain.gallery.GalleryComment
import com.emaki.domain.gallery.GalleryDetail
import com.emaki.domain.gallery.GalleryPreviewItem
import com.emaki.domain.settings.TagDisplayMode
import com.emaki.domain.tag.EmptyTagTranslations
import com.emaki.domain.tag.TagTranslations
import java.util.Locale

data class GalleryDetailActions(
    val onBack: () -> Unit = {},
    val onRefresh: () -> Unit = {},
    val onRetry: () -> Unit = {},
    val onRead: () -> Unit = {},
    val onDownload: () -> Unit = {},
    val onFavorite: () -> Unit = {},
    val onFavoriteLongPress: () -> Unit = {},
    val onRate: () -> Unit = {},
    val onMore: () -> Unit = {},
    val onOpenPreview: () -> Unit = {},
    val onOpenReaderAtPage: (Int) -> Unit = {},
    val onOpenComments: () -> Unit = {},
    val onOpenTorrents: () -> Unit = {},
    val onOpenArchive: () -> Unit = {},
    val onBookmark: () -> Unit = {},
    val onBlockUploader: () -> Unit = {},
    val onOpenDownloads: () -> Unit = {},
    val onDismissMessage: () -> Unit = {},
    val onCardMenuAction: (GalleryCardMenuAction) -> Unit = {},
    val onOpenUploaderSearch: () -> Unit = {},
    val onOpenTagSearch: (String) -> Unit = {},
    val onTagLongPress: (String, String) -> Unit = { _, _ -> },
    val onOpenGalleryLink: (Long, String) -> Unit = { _, _ -> },
)

@Composable
fun GalleryDetailScreen(
    state: GalleryDetailUiState,
    fallbackTitle: String,
    wide: Boolean,
    actions: GalleryDetailActions,
    modifier: Modifier = Modifier,
    compact: Boolean = !wide,
    tagTranslations: TagTranslations = EmptyTagTranslations,
    tagDisplayMode: TagDisplayMode = TagDisplayMode.ENGLISH,
) {
    val colors = FolioTheme.colors
    val pageMargin = if (compact) 20.dp else 28.dp
    val detail = (state.status as? GalleryDetailStatus.Content)?.detail
    val topBarTitle: String? = when {
        detail != null -> detail.title.ifBlank {
            fallbackTitle.ifBlank { stringResource(R.string.gallery_detail_title) }
        }
        state.status is GalleryDetailStatus.Loading -> fallbackTitle.ifBlank {
            stringResource(R.string.gallery_detail_title)
        }
        else -> null
    }
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background),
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
                    title = topBarTitle,
                    kicker = stringResource(R.string.gallery_detail_kicker),
                    titleStyle = if (compact) FolioTypography.Display else FolioTypography.DisplayTablet,
                    startPadding = pageMargin,
                    titleMarquee = true,
                    navigation = {
                        FolioIconButton(
                            icon = FolioIcons.Back,
                            contentDescription = stringResource(R.string.gallery_detail_back),
                            onClick = actions.onBack,
                            modifier = Modifier.testTag("detail_back"),
                        )
                    },
                    actions = {
                        FolioIconButton(
                            icon = FolioIcons.More,
                            contentDescription = stringResource(R.string.gallery_detail_more),
                            onClick = actions.onMore,
                            modifier = Modifier.testTag("detail_more"),
                        )
                    },
                )
                when (val status = state.status) {
                    GalleryDetailStatus.Loading -> DetailSkeleton(
                        compact = compact,
                        pageMargin = pageMargin,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("detail_skeleton"),
                    )
                    is GalleryDetailStatus.Error -> Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentAlignment = Alignment.Center,
                    ) {
                        FolioErrorState(
                            title = stringResource(status.error.errorTitleRes()),
                            message = stringResource(detailErrorMessageRes(status.error)),
                            retryLabel = stringResource(R.string.gallery_retry),
                            onRetry = actions.onRetry,
                            modifier = Modifier.testTag("detail_error"),
                        )
                    }
                    is GalleryDetailStatus.Content -> Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                    ) {
                        if (status.isCached) {
                            Text(
                                text = stringResource(R.string.gallery_detail_cached_hint),
                                style = FolioTypography.Meta,
                                color = colors.textTertiary,
                                modifier = Modifier
                                    .padding(horizontal = pageMargin)
                                    .padding(top = 4.dp, bottom = 2.dp)
                                    .testTag("detail_cached_hint"),
                            )
                        }
                        if (state.refreshError != null) {
                            RefreshErrorBanner(
                                error = state.refreshError,
                                onRetry = actions.onRefresh,
                                modifier = Modifier.padding(horizontal = pageMargin, vertical = 4.dp),
                            )
                        }
                        DetailContent(
                            detail = status.detail,
                            bookmarked = state.bookmarked,
                            favorited = status.detail.isFavorited || state.localFavoriteName != null,
                            wide = wide,
                            compact = compact,
                            pageMargin = pageMargin,
                            actions = actions,
                            tagTranslations = tagTranslations,
                            tagDisplayMode = tagDisplayMode,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                        )
                    }
                }
            }
        }
        val toast = state.actionMessage?.let { detailActionToastMessage(it, actions.onOpenDownloads) }
        FolioToastHost(
            message = toast,
            placement = if (compact) FolioToastPlacement.TopCenter else FolioToastPlacement.TopEnd,
            onDismiss = actions.onDismissMessage,
        )
    }
}

@StringRes
private fun detailErrorMessageRes(error: AppError): Int =
    if (error is AppError.Parse && error.missingFields.contains("gallery_unavailable")) {
        R.string.gallery_detail_unavailable_message
    } else {
        error.messageRes()
    }

@Composable
private fun detailActionToastMessage(
    message: DetailActionMessage,
    onOpenDownloads: () -> Unit,
): FolioToastMessage {
    val isError = message is DetailActionMessage.Error ||
        message is DetailActionMessage.ArchiveFailed ||
        message is DetailActionMessage.TorrentLinkRejected ||
        message is DetailActionMessage.TorrentOpenFailed
    val text = when (message) {
        is DetailActionMessage.Enqueued -> stringResource(R.string.detail_download_enqueued)
        is DetailActionMessage.AlreadyQueued -> stringResource(R.string.detail_download_already_queued)
        is DetailActionMessage.Favorited ->
            stringResource(R.string.detail_favorited_to, message.folderName)
        DetailActionMessage.Unfavorited -> stringResource(R.string.detail_unfavorited)
        DetailActionMessage.Rated -> stringResource(R.string.detail_rate_submitted)
        DetailActionMessage.Bookmarked -> stringResource(R.string.detail_bookmarked)
        DetailActionMessage.BookmarkRemoved -> stringResource(R.string.detail_bookmark_removed)
        is DetailActionMessage.Blocked ->
            stringResource(R.string.detail_blocked_uploader_done, message.uploader.removePrefix("@"))
        DetailActionMessage.LinkCopied -> stringResource(R.string.detail_link_copied)
        DetailActionMessage.EnglishTitleCopied -> stringResource(R.string.detail_title_copied_english)
        DetailActionMessage.JapaneseTitleCopied -> stringResource(R.string.detail_title_copied_japanese)
        DetailActionMessage.TagCopied -> stringResource(R.string.detail_tag_copied)
        DetailActionMessage.TagWatched -> stringResource(R.string.detail_tag_watched)
        is DetailActionMessage.ArchiveStarted ->
            stringResource(R.string.detail_archive_started, message.optionLabel, message.labelName ?: "-")
        is DetailActionMessage.ArchiveAlreadyActive ->
            stringResource(R.string.detail_archive_already_active)
        DetailActionMessage.ArchiveAlreadyImported ->
            stringResource(R.string.detail_archive_already_imported)
        is DetailActionMessage.ArchiveCompleted ->
            stringResource(R.string.detail_archive_completed, message.title)
        is DetailActionMessage.ArchiveFailed ->
            stringResource(R.string.detail_archive_failed, stringResource(archiveErrorRes(message.errorCode)))
        is DetailActionMessage.ArchiveTaskCanceled ->
            stringResource(R.string.detail_archive_task_canceled, message.optionLabel)
        DetailActionMessage.ArchiveTaskRetried ->
            stringResource(R.string.detail_archive_task_retried)
        DetailActionMessage.TorrentLinkRejected ->
            stringResource(R.string.detail_torrent_link_rejected)
        DetailActionMessage.TorrentOpenFailed ->
            stringResource(R.string.detail_torrent_open_failed)
        is DetailActionMessage.Error ->
            stringResource(R.string.detail_action_failed, stringResource(message.error.messageRes()))
    }
    val showDownloadsAction = message is DetailActionMessage.AlreadyQueued ||
        message is DetailActionMessage.ArchiveCompleted ||
        message is DetailActionMessage.ArchiveAlreadyImported
    return FolioToastMessage(
        text = text,
        isError = isError,
        actionLabel = if (showDownloadsAction) stringResource(R.string.detail_view_downloads) else null,
        onAction = if (showDownloadsAction) onOpenDownloads else null,
        testTag = "detail_action_message",
        textTag = "detail_action_message_text",
        actionTag = "detail_message_action",
        dismissTag = "detail_message_dismiss",
        dismissContentDescription = stringResource(R.string.detail_dismiss_message),
    )
}

@Composable
private fun DetailContent(
    detail: GalleryDetail,
    bookmarked: Boolean,
    favorited: Boolean,
    wide: Boolean,
    compact: Boolean,
    pageMargin: Dp,
    actions: GalleryDetailActions,
    tagTranslations: TagTranslations,
    tagDisplayMode: TagDisplayMode,
    modifier: Modifier = Modifier,
) {
    val colors = FolioTheme.colors
    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(top = DETAIL_COVER_TILT_HEADROOM, bottom = 32.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = pageMargin),
        ) {
            DetailHero(
                detail = detail,
                favorited = favorited,
                compact = compact,
                actions = actions,
            )
            if (compact) {
                Spacer(Modifier.height(14.dp))
                DetailActionBar(detail = detail, favorited = favorited, actions = actions)
            }
            Spacer(Modifier.height(if (compact) 14.dp else 20.dp))
            HorizontalDivider(thickness = 1.dp, color = colors.border)
            Spacer(Modifier.height(16.dp))
            if (wide) {
                Row(horizontalArrangement = Arrangement.spacedBy(28.dp)) {
                    Column(
                        modifier = Modifier.weight(1.45f),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        DetailTagsSection(detail = detail, actions = actions, tagTranslations = tagTranslations, tagDisplayMode = tagDisplayMode)
                        DetailCommentsSection(detail = detail, actions = actions)
                        DetailPreviewsSection(
                            detail = detail,
                            actions = actions,
                            tagTranslations = tagTranslations,
                            tagDisplayMode = tagDisplayMode,
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        InfoCard(detail = detail)
                        UploaderCard(detail = detail, actions = actions)
                        MoreActionsCard(
                            showBlockUploader = !detail.uploader.isNullOrBlank(),
                            bookmarked = bookmarked,
                            actions = actions,
                        )
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    DetailTagsSection(detail = detail, actions = actions, tagTranslations = tagTranslations, tagDisplayMode = tagDisplayMode)
                    DetailCommentsSection(detail = detail, actions = actions)
                    DetailPreviewsSection(
                        detail = detail,
                        actions = actions,
                        tagTranslations = tagTranslations,
                        tagDisplayMode = tagDisplayMode,
                    )
                    InfoCard(detail = detail)
                    UploaderCard(detail = detail, actions = actions)
                    MoreActionsCard(
                        showBlockUploader = !detail.uploader.isNullOrBlank(),
                        bookmarked = bookmarked,
                        actions = actions,
                    )
                }
            }
        }
    }
}

@Composable
private fun DetailHero(
    detail: GalleryDetail,
    favorited: Boolean,
    compact: Boolean,
    actions: GalleryDetailActions,
) {
    val colors = FolioTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .zIndex(1f),
        horizontalArrangement = Arrangement.spacedBy(if (compact) 16.dp else 22.dp),
    ) {
        DetailCover(
            thumbUrl = detail.thumbUrl,
            compact = compact,
            modifier = Modifier
                .testTag("detail_cover")
                .zIndex(1f),
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(top = 2.dp),
            verticalArrangement = Arrangement.spacedBy(if (compact) 6.dp else 8.dp),
        ) {
            detail.titleJpn?.takeIf { it.isNotBlank() }?.let { jpn ->
                Text(
                    text = jpn,
                    style = FolioTypography.Meta,
                    color = colors.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            DetailUploaderAndMetaLine(detail = detail, favorited = favorited, compact = compact, actions = actions)
            detail.postedAt?.trim()?.takeIf { it.isNotBlank() }?.let { posted ->
                Text(
                    text = posted,
                    style = FolioTypography.Mono.copy(
                        fontSize = if (compact) 9.5.sp else 10.sp,
                        lineHeight = FolioTypography.Meta.lineHeight,
                    ),
                    color = colors.textTertiary,
                    maxLines = 1,
                    modifier = Modifier.testTag("detail_posted_at"),
                )
            }
            DetailRatingLine(detail = detail, compact = compact)
            if (!compact) {
                DetailActionBar(detail = detail, favorited = favorited, actions = actions)
            }
        }
    }
}

private const val DETAIL_COVER_FALLBACK_RATIO = 3f / 4f
private val DETAIL_COVER_TILT_HEADROOM = 16.dp

@Composable
private fun DetailCover(
    thumbUrl: String?,
    compact: Boolean,
    modifier: Modifier = Modifier,
) {
    FolioTiltCover(
        model = thumbUrl,
        shape = if (compact) FolioShapes.CoverSm else FolioShapes.Md,
        placeholderIconSize = 30.dp,
        modifier = modifier.width(if (compact) 152.dp else 208.dp),
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DetailUploaderLine(
    detail: GalleryDetail,
    compact: Boolean,
    actions: GalleryDetailActions,
) {
    val colors = FolioTheme.colors
    val category = detail.category.toFolioCategory()
    val uploader = detail.uploader?.trim()?.takeIf { it.isNotEmpty() }
    if (category == null && uploader == null) return
    val lineHeight = FolioTypography.Meta.lineHeight
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        if (category != null) {
            FolioCategoryStamp(
                category = category,
                modifier = Modifier.testTag("detail_category_stamp"),
            )
        }
        if (uploader != null) {
            Row(
                modifier = Modifier.testTag("detail_uploader_link"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                InitialAvatar(text = uploader, size = if (compact) 19.dp else 20.dp)
                Text(
                    text = if (uploader.startsWith("@")) uploader else "@$uploader",
                    style = FolioTypography.Meta.copy(lineHeight = lineHeight),
                    color = colors.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .clip(FolioShapes.Sm)
                        .clickable(role = Role.Button, onClick = actions.onOpenUploaderSearch)
                        .testTag("detail_uploader_name"),
                )
            }
        }
    }
}

@Composable
private fun DetailUploaderAndMetaLine(
    detail: GalleryDetail,
    favorited: Boolean,
    compact: Boolean,
    actions: GalleryDetailActions,
) {
    val semanticTags = buildList {
        if (favorited) {
            add(stringResource(R.string.gallery_detail_favorited_tag) to FolioMetaTone.Plum)
        }
        languageDisplay(detail.language)?.let { add(it to FolioMetaTone.Slate) }
    }
    val hasUploaderLine = detail.category.toFolioCategory() != null || !detail.uploader.isNullOrBlank()
    if (!hasUploaderLine && semanticTags.isEmpty()) return
    val horizontalGap = 10.dp
    val verticalGap = if (compact) 6.dp else 8.dp
    Layout(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("detail_uploader_meta_line"),
        content = {
            Box {
                DetailUploaderLine(detail = detail, compact = compact, actions = actions)
            }
            if (semanticTags.isNotEmpty()) {
                DetailMetaDots(tags = semanticTags)
            }
        },
    ) { measurables, constraints ->
        val left = measurables.first().measure(Constraints(maxWidth = constraints.maxWidth))
        val gapH = horizontalGap.roundToPx()
        val gapV = verticalGap.roundToPx()
        if (measurables.size < 2) {
            return@Layout layout(constraints.maxWidth, left.height) {
                left.placeRelative(0, 0)
            }
        }
        val tags = measurables[1].measure(Constraints(maxWidth = constraints.maxWidth))
        val inline = left.width == 0 ||
            (tags.width > 0 && left.width + gapH + tags.width <= constraints.maxWidth)
        if (inline) {
            val height = maxOf(left.height, tags.height)
            val tagsX = if (left.width > 0 && tags.width > 0) left.width + gapH else 0
            layout(constraints.maxWidth, height) {
                left.placeRelative(0, 0)
                tags.placeRelative(tagsX, (height - tags.height) / 2)
            }
        } else {
            val height = left.height + gapV + tags.height
            layout(constraints.maxWidth, height) {
                left.placeRelative(0, 0)
                tags.placeRelative(0, left.height + gapV)
            }
        }
    }
}

@Composable
private fun DetailRatingLine(
    detail: GalleryDetail,
    compact: Boolean,
) {
    if (detail.rating == null && detail.ratingCount == null) return
    val colors = FolioTheme.colors
    val locale = LocalConfiguration.current.locales[0]
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        detail.rating?.let { rating ->
            val formatted = String.format(locale, "%.2f", rating)
            val description = stringResource(R.string.gallery_detail_rating_description, formatted)
            FolioRatingStars(
                rating = rating,
                starSize = if (compact) 13.dp else 14.dp,
                contentDescription = description,
            )
            Spacer(Modifier.width(2.dp))
            Text(
                text = formatted,
                style = FolioTypography.Mono.copy(
                    fontSize = 14.sp,
                    fontWeight = FontWeight.W700,
                ),
                color = colors.text,
            )
        }
        detail.ratingCount?.let { count ->
            Text(
                text = "($count)",
                style = FolioTypography.Mono.copy(fontSize = if (compact) 10.sp else 11.sp),
                color = colors.textTertiary,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DetailMetaDots(
    tags: List<Pair<String, FolioMetaTone>>,
    modifier: Modifier = Modifier,
) {
    if (tags.isEmpty()) return
    val tagGap = 12.dp
    FlowRow(
        modifier = modifier.testTag("detail_meta_dots"),
        horizontalArrangement = Arrangement.spacedBy(tagGap),
        verticalArrangement = Arrangement.spacedBy(tagGap),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        tags.forEach { (label, tone) ->
            Box(
                modifier = Modifier.heightIn(min = 18.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                FolioMetaDot(text = label, tone = tone)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DetailActionBar(
    detail: GalleryDetail,
    favorited: Boolean,
    actions: GalleryDetailActions,
) {
    val haptic = LocalHapticFeedback.current
    val favoriteLongPress: (() -> Unit)? = if (favorited) {
        {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            actions.onFavoriteLongPress()
        }
    } else {
        null
    }
    val readText = stringResource(R.string.gallery_detail_action_read)
    val downloadText = stringResource(R.string.gallery_detail_action_download)
    val favoriteText = stringResource(
        if (favorited) R.string.gallery_detail_action_favorited else R.string.gallery_detail_action_favorite,
    )
    val largeFont = LocalDensity.current.fontScale >= 1.5f
    if (largeFont) {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            DetailActionButton(
                text = readText,
                icon = FolioIcons.Book,
                onClick = actions.onRead,
                modifier = Modifier.testTag("detail_read"),
            )
            DetailActionButton(
                text = downloadText,
                icon = FolioIcons.Download,
                onClick = actions.onDownload,
                variant = FolioButtonVariant.Tonal,
                modifier = Modifier.testTag("detail_download"),
            )
            DetailActionButton(
                text = favoriteText,
                icon = if (favorited) FolioIcons.Heart else FolioIcons.HeartLine,
                onClick = actions.onFavorite,
                onLongClick = favoriteLongPress,
                variant = FolioButtonVariant.Tonal,
                modifier = Modifier.testTag("detail_favorite"),
            )
            FolioIconButton(
                icon = FolioIcons.Star,
                contentDescription = stringResource(R.string.gallery_detail_action_rate),
                onClick = actions.onRate,
                style = FolioIconButtonStyle.Surface,
                modifier = Modifier.testTag("detail_rate"),
            )
        }
        return
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        DetailActionButton(
            text = readText,
            icon = FolioIcons.Book,
            onClick = actions.onRead,
            modifier = Modifier
                .weight(1f)
                .testTag("detail_read"),
        )
        DetailActionButton(
            text = downloadText,
            icon = FolioIcons.Download,
            onClick = actions.onDownload,
            variant = FolioButtonVariant.Tonal,
            modifier = Modifier
                .weight(1f)
                .testTag("detail_download"),
        )
        DetailActionButton(
            text = favoriteText,
            icon = if (favorited) FolioIcons.Heart else FolioIcons.HeartLine,
            onClick = actions.onFavorite,
            onLongClick = favoriteLongPress,
            variant = FolioButtonVariant.Tonal,
            modifier = Modifier
                .weight(1.15f)
                .testTag("detail_favorite"),
        )
        FolioIconButton(
            icon = FolioIcons.Star,
            contentDescription = stringResource(R.string.gallery_detail_action_rate),
            onClick = actions.onRate,
            style = FolioIconButtonStyle.Surface,
            modifier = Modifier.testTag("detail_rate"),
        )
    }
}

@Composable
private fun DetailActionButton(
    text: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    variant: FolioButtonVariant = FolioButtonVariant.Primary,
) {
    FolioButton(
        text = text,
        onClick = onClick,
        variant = variant,
        icon = icon,
        modifier = modifier,
        onLongClick = onLongClick,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DetailTagsSection(
    detail: GalleryDetail,
    actions: GalleryDetailActions,
    tagTranslations: TagTranslations,
    tagDisplayMode: TagDisplayMode,
    modifier: Modifier = Modifier,
) {
    val colors = FolioTheme.colors
    val tagGroups = detail.tags.filter { it.tags.isNotEmpty() }
    if (tagGroups.isEmpty()) return
    val tagCount = tagGroups.sumOf { it.tags.size }
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        DetailSectionHeader(
            title = stringResource(R.string.gallery_detail_section_tags, tagCount),
            modifier = Modifier.testTag("detail_tags_header"),
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("detail_tag_cloud"),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            tagGroups.forEach { group ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Text(
                        text = tagNamespaceDisplay(group.namespace),
                        style = FolioTypography.Label.copy(fontSize = 11.sp, lineHeight = 15.sp),
                        color = colors.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .clip(FolioShapes.Sm)
                            .background(colors.primarySoft)
                            .padding(horizontal = 8.dp, vertical = 5.dp),
                    )
                    FlowRow(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        group.tags.forEach { tag ->
                            val query = tagSearchQuery(group.namespace, tag)
                            TagChip(
                                tag = tag,
                                displayText = tagDisplayLabel(group.namespace, tag, tagTranslations, tagDisplayMode),
                                onClick = { if (query.isNotEmpty()) actions.onOpenTagSearch(query) },
                                onLongClick = { actions.onTagLongPress(group.namespace, tag) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun tagNamespaceDisplay(namespace: String): String {
    val raw = namespace.trim().lowercase(Locale.ROOT)
    return when (raw) {
        "", "misc" -> stringResource(R.string.gallery_tag_namespace_misc)
        "artist" -> stringResource(R.string.gallery_tag_namespace_artist)
        "character" -> stringResource(R.string.gallery_tag_namespace_character)
        "cosplayer" -> stringResource(R.string.gallery_tag_namespace_cosplayer)
        "female" -> stringResource(R.string.gallery_tag_namespace_female)
        "group" -> stringResource(R.string.gallery_tag_namespace_group)
        "language" -> stringResource(R.string.gallery_tag_namespace_language)
        "location" -> stringResource(R.string.gallery_tag_namespace_location)
        "male" -> stringResource(R.string.gallery_tag_namespace_male)
        "mixed" -> stringResource(R.string.gallery_tag_namespace_mixed)
        "other" -> stringResource(R.string.gallery_tag_namespace_other)
        "parody" -> stringResource(R.string.gallery_tag_namespace_parody)
        "reclass" -> stringResource(R.string.gallery_tag_namespace_reclass)
        "rows" -> stringResource(R.string.gallery_tag_namespace_rows)
        else -> namespace.trim()
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TagChip(
    tag: String,
    displayText: String,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val colors = FolioTheme.colors
    val haptic = LocalHapticFeedback.current
    Text(
        text = displayText,
        style = FolioTypography.Meta.copy(fontSize = 12.sp),
        color = colors.text,
        maxLines = 1,
        modifier = Modifier
            .clip(FolioShapes.Sm)
            .background(colors.card)
            .hairlineBorder(colors.border, FolioShapes.Sm)
            .combinedClickable(
                role = Role.Button,
                onClick = onClick,
                onLongClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onLongClick()
                },
            )
            .padding(horizontal = 8.dp, vertical = 5.dp)
            .testTag("detail_tag_$tag"),
    )
}

private const val PREVIEW_COLUMNS = 5
private const val PREVIEW_ROWS = 4
private const val PREVIEW_VISIBLE = PREVIEW_COLUMNS * PREVIEW_ROWS
private val PREVIEW_TILE_SHAPE = RoundedCornerShape(5.dp)

private fun previewColumns(): Int = PREVIEW_COLUMNS

private fun previewVisible(): Int = PREVIEW_VISIBLE

@Composable
private fun DetailPreviewsSection(
    detail: GalleryDetail,
    actions: GalleryDetailActions,
    tagTranslations: TagTranslations,
    tagDisplayMode: TagDisplayMode,
    modifier: Modifier = Modifier,
) {
    val previewItems = detail.preview?.items.orEmpty()
    if (previewItems.isEmpty()) return
    val totalPreviewPages = detail.preview?.pagination?.totalPages
        ?: detail.previewPages
        ?: previewItems.size
    val columns = previewColumns()
    val visibleItems = previewItems.take(previewVisible())
    val sharedUrlCounts = remember(previewItems) { previewItems.groupingBy { it.imageUrl }.eachCount() }
    val menuTarget = remember(detail.gid, detail.token, detail.title) {
        GalleryCardMenuTarget(
            gid = detail.gid,
            token = detail.token,
            title = detail.title,
        )
    }
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        DetailSectionHeader(
            title = stringResource(R.string.gallery_detail_section_preview),
            actionLabel = stringResource(R.string.gallery_detail_all_preview, totalPreviewPages),
            onAction = actions.onOpenPreview,
            actionTag = "detail_all_preview",
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("detail_preview_grid"),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            visibleItems.chunked(columns).forEach { rowItems ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    rowItems.forEach { item ->
                        PreviewTile(
                            item = item,
                            isSprite = item.isSpriteTile(sharedUrlCounts[item.imageUrl] ?: 1),
                            target = menuTarget,
                            tagTranslations = tagTranslations,
                            tagDisplayMode = tagDisplayMode,
                            onClick = { actions.onOpenReaderAtPage(item.pageNumber) },
                            onMenuAction = actions.onCardMenuAction,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    repeat(columns - rowItems.size) {
                        Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun DetailCommentsSection(
    detail: GalleryDetail,
    actions: GalleryDetailActions,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        DetailSectionHeader(
            title = stringResource(R.string.gallery_detail_section_comments, detail.comments.size),
            actionLabel = stringResource(R.string.gallery_detail_all_comments),
            onAction = actions.onOpenComments,
            actionTag = "detail_all_comments",
            modifier = Modifier.testTag("detail_comments_header"),
        )
        if (detail.comments.isEmpty()) {
            Text(
                text = stringResource(R.string.gallery_detail_no_comments),
                style = FolioTypography.Meta,
                color = FolioTheme.colors.textTertiary,
            )
        } else {
            detail.comments.take(2).forEach { comment ->
                CommentSummaryItem(comment = comment, onOpenGallery = actions.onOpenGalleryLink)
            }
        }
    }
}

@Composable
private fun DetailSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    actionTag: String? = null,
) {
    val colors = FolioTheme.colors
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = FolioTypography.Section.copy(fontSize = 16.sp, lineHeight = 22.sp),
            color = colors.text,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .semantics { heading() },
        )
        if (actionLabel != null && onAction != null) {
            Row(
                modifier = Modifier
                    .clip(FolioShapes.Pill)
                    .clickable(role = Role.Button, onClick = onAction)
                    .padding(horizontal = 4.dp, vertical = 4.dp)
                    .then(if (actionTag != null) Modifier.testTag(actionTag) else Modifier),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    text = actionLabel,
                    style = FolioTypography.Mono.copy(fontSize = 10.sp, letterSpacing = 0.6.sp),
                    color = colors.textTertiary,
                    maxLines = 1,
                )
                Icon(
                    imageVector = FolioIcons.ChevR,
                    contentDescription = null,
                    tint = colors.textTertiary,
                    modifier = Modifier.size(12.dp),
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PreviewTile(
    item: GalleryPreviewItem,
    isSprite: Boolean,
    target: GalleryCardMenuTarget,
    tagTranslations: TagTranslations,
    tagDisplayMode: TagDisplayMode,
    onClick: () -> Unit,
    onMenuAction: (GalleryCardMenuAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = FolioTheme.colors
    val haptic = LocalHapticFeedback.current
    var menuOpen by remember { mutableStateOf(false) }
    Box(modifier = modifier) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(item.previewAspectRatio())
                .clip(PREVIEW_TILE_SHAPE)
                .background(colors.card2)
                .hairlineBorder(colors.border, PREVIEW_TILE_SHAPE)
                .combinedClickable(
                    role = Role.Button,
                    onClick = onClick,
                    onLongClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        menuOpen = true
                    },
                )
                .testTag("detail_preview_${item.pageNumber}"),
            contentAlignment = Alignment.Center,
        ) {
            GalleryPreviewThumbnail(
                item = item,
                isSprite = isSprite,
                modifier = Modifier.matchParentSize(),
            )
        }
        GalleryCardContextMenu(
            expanded = menuOpen,
            target = target,
            tagTranslations = tagTranslations,
            tagDisplayMode = tagDisplayMode,
            onDismissRequest = { menuOpen = false },
            onAction = onMenuAction,
        )
    }
}

@Composable
private fun CommentSummaryItem(
    comment: GalleryComment,
    onOpenGallery: (Long, String) -> Unit,
) {
    val colors = FolioTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .testTag("detail_comment_${comment.id}"),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        InitialAvatar(text = comment.user.ifBlank { comment.user }, size = 22.dp)
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = comment.user.ifBlank { "-" },
                    style = FolioTypography.Label.copy(fontSize = 12.sp, lineHeight = 16.sp),
                    color = colors.text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (comment.postedAt.isNotBlank()) {
                    Text(
                        text = comment.postedAt,
                        style = FolioTypography.Mono.copy(fontSize = 9.sp),
                        color = colors.textTertiary,
                        maxLines = 1,
                    )
                }
            }
            CommentRichContent(
                comment = comment,
                style = FolioTypography.Body.copy(fontSize = 13.sp, lineHeight = 19.sp),
                color = colors.textSecondary,
                maxLines = 3,
                imageMaxHeight = 140.dp,
                onOpenGallery = onOpenGallery,
                modifier = Modifier.fillMaxWidth(),
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(
                    imageVector = FolioIcons.Like,
                    contentDescription = null,
                    tint = colors.textTertiary,
                    modifier = Modifier.size(12.dp),
                )
                Text(
                    text = comment.score.toString(),
                    style = FolioTypography.Mono.copy(fontSize = 9.5.sp),
                    color = colors.textTertiary,
                )
            }
        }
    }
}

private data class DetailInfoRow(
    val label: String,
    val value: String,
    val mono: Boolean,
)

@Composable
private fun SideCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = FolioTheme.colors
    Column(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (colors.hasElevation) {
                    Modifier.shadow(elevation = 1.dp, shape = FolioShapes.Card, clip = false)
                } else {
                    Modifier
                },
            )
            .clip(FolioShapes.Card)
            .background(colors.card)
            .hairlineBorder(colors.border, FolioShapes.Card)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        content = content,
    )
}

@Composable
private fun SideCardTitle(text: String) {
    Text(
        text = text,
        style = FolioTypography.Section.copy(fontSize = 14.sp, lineHeight = 20.sp),
        color = FolioTheme.colors.text,
    )
}

@Composable
private fun InfoCard(detail: GalleryDetail) {
    val colors = FolioTheme.colors
    val locale = LocalConfiguration.current.locales[0]
    val rows = buildList {
        detail.pageCount?.let {
            add(
                DetailInfoRow(
                    label = stringResource(R.string.gallery_detail_info_pages),
                    value = stringResource(R.string.gallery_detail_pages_unit, it),
                    mono = true,
                ),
            )
        }
        detail.fileSize?.takeIf { it.isNotBlank() }?.let {
            add(DetailInfoRow(stringResource(R.string.gallery_detail_info_size), it, mono = true))
        }
        languageDisplay(detail.language)?.let {
            add(DetailInfoRow(stringResource(R.string.gallery_detail_info_language), it, mono = false))
        }
        add(
            DetailInfoRow(
                label = stringResource(R.string.gallery_detail_info_category),
                value = stringResource(detail.category.detailLabelRes()),
                mono = false,
            ),
        )
        detail.postedAt?.takeIf { it.isNotBlank() }?.let {
            add(DetailInfoRow(stringResource(R.string.gallery_detail_info_posted), it, mono = true))
        }
        detail.favoriteCount?.let {
            add(
                DetailInfoRow(
                    label = stringResource(R.string.gallery_detail_info_favorites),
                    value = String.format(locale, "%,d", it),
                    mono = true,
                ),
            )
        }
    }
    SideCard(modifier = Modifier.testTag("detail_info_card")) {
        SideCardTitle(stringResource(R.string.gallery_detail_section_info))
        Spacer(Modifier.height(4.dp))
        rows.forEachIndexed { index, row ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 34.dp)
                    .padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = row.label,
                    style = FolioTypography.Meta.copy(fontSize = 12.5.sp),
                    color = colors.textTertiary,
                    maxLines = 1,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = row.value,
                    style = if (row.mono) {
                        FolioTypography.Mono.copy(fontSize = 11.5.sp, fontWeight = FontWeight.W600)
                    } else {
                        FolioTypography.Meta.copy(fontSize = 12.5.sp, fontWeight = FontWeight.W500)
                    },
                    color = colors.text,
                    textAlign = TextAlign.End,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (index < rows.lastIndex) {
                HorizontalDivider(thickness = 1.dp, color = colors.border)
            }
        }
    }
}

@Composable
private fun UploaderCard(detail: GalleryDetail, actions: GalleryDetailActions) {
    val uploader = detail.uploader?.trim()?.takeIf { it.isNotEmpty() } ?: return
    val colors = FolioTheme.colors
    SideCard(modifier = Modifier.testTag("detail_uploader_card")) {
        SideCardTitle(stringResource(R.string.gallery_detail_section_uploader))
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier
                .clip(FolioShapes.Sm)
                .clickable(role = Role.Button, onClick = actions.onOpenUploaderSearch)
                .testTag("detail_uploader_card_link"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            InitialAvatar(text = uploader, size = 30.dp)
            Text(
                text = if (uploader.startsWith("@")) uploader else "@$uploader",
                style = FolioTypography.Label,
                color = colors.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun MoreActionsCard(
    showBlockUploader: Boolean,
    bookmarked: Boolean,
    actions: GalleryDetailActions,
) {
    val colors = FolioTheme.colors
    SideCard(modifier = Modifier.testTag("detail_more_actions")) {
        SideCardTitle(stringResource(R.string.gallery_detail_section_more_actions))
        Spacer(Modifier.height(4.dp))
        DetailActionRow(
            label = stringResource(R.string.gallery_detail_torrents),
            onClick = actions.onOpenTorrents,
            testTag = "detail_torrents",
        )
        HorizontalDivider(thickness = 1.dp, color = colors.border)
        DetailActionRow(
            label = stringResource(R.string.gallery_detail_archive),
            onClick = actions.onOpenArchive,
            testTag = "detail_archive",
        )
        HorizontalDivider(thickness = 1.dp, color = colors.border)
        DetailActionRow(
            label = stringResource(
                if (bookmarked) R.string.gallery_detail_bookmark_remove else R.string.gallery_detail_bookmark,
            ),
            onClick = actions.onBookmark,
            testTag = "detail_bookmark",
        )
        if (showBlockUploader) {
            HorizontalDivider(thickness = 1.dp, color = colors.border)
            DetailActionRow(
                label = stringResource(R.string.gallery_detail_block_uploader),
                onClick = actions.onBlockUploader,
                testTag = "detail_block_uploader",
            )
        }
    }
}

@Composable
private fun DetailActionRow(
    label: String,
    onClick: () -> Unit,
    testTag: String,
) {
    val colors = FolioTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 40.dp)
            .clip(FolioShapes.Sm)
            .clickable(role = Role.Button, onClick = onClick)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = label,
            style = FolioTypography.Body.copy(
                fontSize = 12.5.sp,
                lineHeight = 18.sp,
                fontWeight = FontWeight.W500,
            ),
            color = colors.text,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Icon(
            imageVector = FolioIcons.ChevR,
            contentDescription = null,
            tint = colors.textTertiary,
            modifier = Modifier.size(14.dp),
        )
    }
}

@Composable
internal fun InitialAvatar(text: String?, size: Dp) {
    val colors = FolioTheme.colors
    val initial = text?.trim()?.removePrefix("@")?.firstOrNull()?.uppercaseChar()?.toString() ?: "?"
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(colors.primarySoft),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = initial,
            style = FolioTypography.Micro.copy(fontSize = 9.sp, letterSpacing = 0.sp),
            color = colors.primary,
            maxLines = 1,
        )
    }
}

@Composable
private fun DetailSkeleton(
    compact: Boolean,
    pageMargin: Dp,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = pageMargin)
            .padding(top = 12.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(if (compact) 16.dp else 22.dp)) {
            FolioSkeletonBlock(
                modifier = Modifier
                    .width(if (compact) 152.dp else 208.dp)
                    .aspectRatio(DETAIL_COVER_FALLBACK_RATIO),
                shape = if (compact) FolioShapes.CoverSm else FolioShapes.Md,
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FolioSkeletonBlock(modifier = Modifier.size(72.dp, 16.dp), shape = FolioShapes.Xs)
                FolioSkeletonBlock(modifier = Modifier.fillMaxWidth().height(22.dp), shape = FolioShapes.Xs)
                FolioSkeletonBlock(modifier = Modifier.fillMaxWidth(0.75f).height(22.dp), shape = FolioShapes.Xs)
                FolioSkeletonBlock(modifier = Modifier.size(140.dp, 14.dp), shape = FolioShapes.Xs)
                FolioSkeletonBlock(modifier = Modifier.size(110.dp, 14.dp), shape = FolioShapes.Xs)
            }
        }
        FolioSkeletonBlock(modifier = Modifier.fillMaxWidth().height(42.dp), shape = FolioShapes.Pill)
        Spacer(Modifier.height(4.dp))
        repeat(3) { section ->
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FolioSkeletonBlock(modifier = Modifier.size(96.dp, 18.dp), shape = FolioShapes.Xs)
                if (section == 2) {
                    val skeletonColumns = previewColumns()
                    val skeletonRows = PREVIEW_ROWS
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        repeat(skeletonRows) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                repeat(skeletonColumns) {
                                    FolioSkeletonBlock(
                                        modifier = Modifier
                                            .weight(1f)
                                            .aspectRatio(2f / 3f),
                                        shape = PREVIEW_TILE_SHAPE,
                                    )
                                }
                            }
                        }
                    }
                } else {
                    FolioSkeletonBlock(modifier = Modifier.fillMaxWidth().height(14.dp), shape = FolioShapes.Xs)
                    FolioSkeletonBlock(modifier = Modifier.fillMaxWidth(0.7f).height(14.dp), shape = FolioShapes.Xs)
                }
            }
        }
    }
}
