package com.emaki.feature.gallery

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.emaki.core.common.result.AppError
import com.emaki.core.designsystem.components.FolioButton
import com.emaki.core.designsystem.components.FolioButtonVariant
import com.emaki.core.designsystem.components.FolioDialog
import com.emaki.core.designsystem.components.FolioPill
import com.emaki.core.designsystem.components.FolioSettingRow
import com.emaki.core.designsystem.components.FolioSheet
import com.emaki.core.designsystem.icons.FolioIcons
import com.emaki.core.designsystem.theme.FolioShapes
import com.emaki.core.designsystem.theme.FolioTheme
import com.emaki.core.designsystem.theme.FolioTypography
import com.emaki.core.designsystem.theme.hairlineBorder
import com.emaki.domain.download.ArchiveDownloadRules
import com.emaki.domain.download.ArchiveDownloadStatus
import com.emaki.domain.download.ArchiveDownloadTask
import com.emaki.domain.download.DownloadErrors
import com.emaki.domain.download.DownloadLabel
import com.emaki.domain.gallery.ArchiveOption
import com.emaki.domain.gallery.ArchiveOptionKind
import com.emaki.domain.gallery.GalleryDetail
import com.emaki.domain.library.FavoriteFolder
import com.emaki.domain.library.FavoriteFolderRules
import com.emaki.domain.settings.TagDisplayMode
import com.emaki.domain.tag.EmptyTagTranslations
import com.emaki.domain.tag.TagTranslations

data class GalleryDetailOverlayActions(
    val onDismiss: () -> Unit = {},
    val onLogin: () -> Unit = {},
    val onFavorite: (Int, String) -> Unit = { _, _ -> },
    val onUnfavorite: () -> Unit = {},
    val onRate: (Int) -> Unit = {},
    val onBlock: () -> Unit = {},
    val onRetryTorrents: () -> Unit = {},
    val onRetryArchive: () -> Unit = {},
    val onArchiveConfirm: (ArchiveOption, DownloadLabel) -> Unit = { _, _ -> },
    val onArchiveCancel: (String) -> Unit = {},
    val onArchiveRetry: (String) -> Unit = {},
    val onArchiveDismiss: (String) -> Unit = {},
    val onOpenDownloads: () -> Unit = {},
    val onShareSystem: () -> Unit = {},
    val onCopyLink: () -> Unit = {},
    val onOpenInBrowser: () -> Unit = {},
    val onOpenNewVersion: () -> Unit = {},
    val onOpenCover: () -> Unit = {},
    val onCopyEnglishTitle: () -> Unit = {},
    val onCopyJapaneseTitle: () -> Unit = {},
    val onOpenTorrents: () -> Unit = {},
    val onOpenArchive: () -> Unit = {},
    val onBookmark: () -> Unit = {},
    val onBlockUploader: () -> Unit = {},
    val onCopyTorrent: (String) -> Unit = {},
    val onCopyTorrentUrl: (String) -> Unit = {},
    val onOpenTorrent: (String) -> Unit = {},
    val onOpenTagSearch: (String) -> Unit = {},
    val onOpenTagDefinition: (String) -> Unit = {},
    val onCopyTag: (String) -> Unit = {},
    val onWatchTag: (String) -> Unit = {},
)

@Composable
internal fun GalleryDetailOverlays(
    overlay: DetailOverlay?,
    state: GalleryDetailUiState,
    detail: GalleryDetail?,
    folders: List<FavoriteFolder>,
    labels: List<DownloadLabel>,
    actions: GalleryDetailOverlayActions,
    expanded: Boolean,
    tagTranslations: TagTranslations = EmptyTagTranslations,
    tagDisplayMode: TagDisplayMode = TagDisplayMode.ENGLISH,
) {
    when (overlay) {
        null -> Unit
        DetailOverlay.COVER -> GalleryImageViewerDialog(
            imageUrl = detail?.thumbUrl,
            contentDescription = detail?.title,
            onDismiss = actions.onDismiss,
            rootTag = "cover_viewer",
            closeTag = "cover_viewer_close",
            imageTag = "cover_viewer_image",
        )
        DetailOverlay.LOGIN_REQUIRED -> OverlayContainer(expanded, actions.onDismiss) {
            LoginContent(actions)
        }
        DetailOverlay.FAVORITE_FOLDERS -> OverlayContainer(expanded, actions.onDismiss) {
            FavoriteFoldersContent(state, folders, actions)
        }
        DetailOverlay.UNFAVORITE_CONFIRM -> OverlayContainer(expanded, actions.onDismiss) {
            UnfavoriteContent(state, actions)
        }
        DetailOverlay.RATING -> OverlayContainer(expanded, actions.onDismiss) {
            RatingContent(state, actions)
        }
        DetailOverlay.MORE -> OverlayContainer(expanded, actions.onDismiss) {
            MoreContent(state, detail, actions)
        }
        DetailOverlay.TORRENTS -> OverlayContainer(expanded, actions.onDismiss) {
            TorrentsContent(state, actions)
        }
        DetailOverlay.ARCHIVE -> OverlayContainer(expanded, actions.onDismiss) {
            ArchiveContent(state, labels, actions)
        }
        DetailOverlay.BLOCK_CONFIRM -> OverlayContainer(expanded, actions.onDismiss) {
            BlockContent(state, detail, actions)
        }
        DetailOverlay.TAG -> OverlayContainer(expanded, actions.onDismiss) {
            TagContent(state, tagTranslations, tagDisplayMode, actions)
        }
    }
}

@Composable
private fun TagContent(
    state: GalleryDetailUiState,
    tagTranslations: TagTranslations,
    tagDisplayMode: TagDisplayMode,
    actions: GalleryDetailOverlayActions,
) {
    val target = state.tagTarget ?: return
    val colors = FolioTheme.colors
    val fullTag = target.fullTag
    val title = tagDisplayTitle(target.namespace, target.tag, tagTranslations, tagDisplayMode)
    Text(
        text = title,
        style = FolioTypography.Section,
        color = colors.text,
        modifier = Modifier.testTag("tag_dialog_title"),
    )
    Spacer(Modifier.height(10.dp))
    FolioSettingRow(
        title = stringResource(R.string.detail_tag_dialog_definition),
        icon = FolioIcons.External,
        onClick = { actions.onOpenTagDefinition(fullTag) },
        modifier = Modifier.testTag("tag_dialog_definition"),
    )
    FolioSettingRow(
        title = stringResource(R.string.detail_tag_dialog_search),
        icon = FolioIcons.Search,
        onClick = {
            val query = tagSearchQuery(target.namespace, target.tag)
            if (query.isNotEmpty()) actions.onOpenTagSearch(query)
        },
        modifier = Modifier.testTag("tag_dialog_search"),
    )
    FolioSettingRow(
        title = stringResource(R.string.detail_tag_dialog_copy),
        icon = FolioIcons.Edit,
        onClick = { actions.onCopyTag(fullTag) },
        showDivider = state.signedIn,
        modifier = Modifier.testTag("tag_dialog_copy"),
    )
    if (state.signedIn) {
        FolioSettingRow(
            title = stringResource(R.string.detail_tag_dialog_watch),
            icon = FolioIcons.Heart,
            onClick = { actions.onWatchTag(fullTag) },
            showDivider = false,
            modifier = Modifier.testTag("tag_dialog_watch"),
        )
    }
    OverlayError(state.overlayError, actions)
    Spacer(Modifier.height(12.dp))
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
    ) {
        FolioButton(
            text = stringResource(R.string.detail_cancel),
            onClick = actions.onDismiss,
            variant = FolioButtonVariant.Tonal,
            modifier = Modifier.testTag("overlay_cancel"),
        )
    }
}

@Composable
private fun OverlayContainer(
    expanded: Boolean,
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    if (expanded) {
        FolioDialog(onDismissRequest = onDismiss, content = content)
    } else {
        FolioSheet(onDismissRequest = onDismiss, content = content)
    }
}

@Composable
private fun LoginContent(actions: GalleryDetailOverlayActions) {
    val colors = FolioTheme.colors
    Text(
        text = stringResource(R.string.detail_login_required_title),
        style = FolioTypography.Section,
        color = colors.text,
    )
    Spacer(Modifier.height(8.dp))
    Text(
        text = stringResource(R.string.detail_login_required_message),
        style = FolioTypography.Meta,
        color = colors.textSecondary,
    )
    Spacer(Modifier.height(16.dp))
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
    ) {
        FolioButton(
            text = stringResource(R.string.detail_cancel),
            onClick = actions.onDismiss,
            variant = FolioButtonVariant.Tonal,
            modifier = Modifier.testTag("overlay_cancel"),
        )
        FolioButton(
            text = stringResource(R.string.detail_go_login),
            onClick = actions.onLogin,
            modifier = Modifier.testTag("login_go"),
        )
    }
}

@Composable
private fun ColumnScope.FavoriteFoldersContent(
    state: GalleryDetailUiState,
    folders: List<FavoriteFolder>,
    actions: GalleryDetailOverlayActions,
) {
    val colors = FolioTheme.colors
    val rows: List<FavoriteFolder> = if (folders.isNotEmpty()) {
        FavoriteFolderRules.sortForDisplay(folders)
    } else {
        listOf(
            FavoriteFolder(
                index = FavoriteFolderRules.localKey(1L),
                name = stringResource(R.string.detail_favorite_local_folder),
                count = -1,
                isLocal = true,
            ),
        ) + (0..9).map { index ->
            FavoriteFolder(
                index = index,
                name = stringResource(R.string.detail_favorite_folder_default, index),
                count = -1,
            )
        }
    }
    val defaultFolder = rows.firstOrNull { !it.isLocal && it.index == 0 } ?: rows.first()
    Text(
        text = stringResource(R.string.detail_favorite_title),
        style = FolioTypography.Section,
        color = colors.text,
    )
    Spacer(Modifier.height(10.dp))
    FolioButton(
        text = stringResource(R.string.detail_favorite_quick),
        onClick = { actions.onFavorite(defaultFolder.index, defaultFolder.name) },
        variant = FolioButtonVariant.Tonal,
        enabled = !state.isSubmitting,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("favorite_quick_default"),
    )
    Spacer(Modifier.height(6.dp))
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .weight(1f, fill = false)
            .heightIn(max = 300.dp)
            .verticalScroll(rememberScrollState()),
    ) {
        rows.forEachIndexed { position, folder ->
            FolioSettingRow(
                title = folder.name,
                icon = if (folder.isLocal) FolioIcons.Folder else null,
                accentIcon = folder.isLocal,
                value = folder.count.takeIf { it >= 0 }?.let {
                    stringResource(R.string.detail_favorite_counts, it)
                },
                onClick = if (state.isSubmitting) {
                    null
                } else {
                    { actions.onFavorite(folder.index, folder.name) }
                },
                showDivider = position != rows.lastIndex,
                modifier = Modifier.testTag("favorite_folder_${folder.index}"),
            )
        }
    }
    OverlayError(state.overlayError, actions)
    OverlayButtons(
        onDismiss = actions.onDismiss,
    )
}

@Composable
private fun UnfavoriteContent(
    state: GalleryDetailUiState,
    actions: GalleryDetailOverlayActions,
) {
    val colors = FolioTheme.colors
    Column(modifier = Modifier.testTag("unfavorite_dialog")) {
        Text(
            text = stringResource(R.string.detail_unfavorite_title),
            style = FolioTypography.Section,
            color = colors.text,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.detail_unfavorite_message),
            style = FolioTypography.Meta,
            color = colors.textSecondary,
        )
        OverlayError(state.overlayError, actions)
        OverlayButtons(
            onDismiss = actions.onDismiss,
            confirmText = stringResource(R.string.detail_unfavorite_confirm),
            confirmTag = "unfavorite_confirm",
            onConfirm = actions.onUnfavorite,
            confirmEnabled = !state.isSubmitting,
        )
    }
}

@Composable
private fun RatingContent(
    state: GalleryDetailUiState,
    actions: GalleryDetailOverlayActions,
) {
    val colors = FolioTheme.colors
    var stars by remember { mutableIntStateOf(5) }
    Text(
        text = stringResource(R.string.detail_rating_title),
        style = FolioTypography.Section,
        color = colors.text,
    )
    Spacer(Modifier.height(6.dp))
    Text(
        text = stringResource(R.string.detail_rating_instruction),
        style = FolioTypography.Meta,
        color = colors.textTertiary,
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        (1..5).forEach { index ->
            val active = index <= stars
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .clickable(enabled = !state.isSubmitting, role = Role.Button) { stars = index }
                    .testTag("rating_star_$index"),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = FolioIcons.Star,
                    contentDescription = null,
                    tint = if (active) colors.star else colors.track,
                    modifier = Modifier.size(30.dp),
                )
            }
        }
    }
    Text(
        text = stringResource(R.string.detail_rating_selected, stars),
        style = FolioTypography.Meta,
        color = colors.textSecondary,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth(),
    )
    OverlayError(state.overlayError, actions)
    OverlayButtons(
        onDismiss = actions.onDismiss,
        confirmText = stringResource(R.string.detail_rating_submit),
        confirmTag = "rating_submit",
        onConfirm = { actions.onRate(stars) },
        confirmEnabled = !state.isSubmitting,
    )
}

@Composable
private fun MoreContent(
    state: GalleryDetailUiState,
    detail: GalleryDetail?,
    actions: GalleryDetailOverlayActions,
) {
    val colors = FolioTheme.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .testTag("more_content_list"),
    ) {
        Text(
            text = stringResource(R.string.detail_more_title),
            style = FolioTypography.Section,
            color = colors.text,
        )
        Spacer(Modifier.height(6.dp))
        FolioSettingRow(
            title = stringResource(R.string.detail_more_cover),
            icon = FolioIcons.Eye,
            onClick = actions.onOpenCover,
            modifier = Modifier.testTag("more_cover"),
        )
        FolioSettingRow(
            title = stringResource(R.string.detail_share_system),
            icon = FolioIcons.Share,
            onClick = actions.onShareSystem,
            modifier = Modifier.testTag("more_share_system"),
        )
        FolioSettingRow(
            title = stringResource(R.string.detail_share_copy),
            icon = FolioIcons.Edit,
            onClick = actions.onCopyLink,
            modifier = Modifier.testTag("more_share_copy"),
        )
        if (!detail?.title.isNullOrBlank()) {
            FolioSettingRow(
                title = stringResource(R.string.detail_more_copy_english_title),
                icon = FolioIcons.Edit,
                onClick = actions.onCopyEnglishTitle,
                modifier = Modifier.testTag("more_copy_english_title"),
            )
        }
        if (!detail?.titleJpn.isNullOrBlank()) {
            FolioSettingRow(
                title = stringResource(R.string.detail_more_copy_japanese_title),
                icon = FolioIcons.Edit,
                onClick = actions.onCopyJapaneseTitle,
                modifier = Modifier.testTag("more_copy_japanese_title"),
            )
        }
        FolioSettingRow(
            title = stringResource(R.string.detail_more_open_browser),
            icon = FolioIcons.External,
            onClick = actions.onOpenInBrowser,
            modifier = Modifier.testTag("more_open_browser"),
        )
        FolioSettingRow(
            title = stringResource(R.string.gallery_detail_torrents),
            icon = FolioIcons.Download,
            onClick = actions.onOpenTorrents,
        )
        FolioSettingRow(
            title = stringResource(R.string.gallery_detail_archive),
            icon = FolioIcons.Folder,
            onClick = actions.onOpenArchive,
        )
        val hasUploader = !detail?.uploader.isNullOrBlank()
        val hasNewVersion = !detail?.parentUrl.isNullOrBlank()
        FolioSettingRow(
            title = stringResource(
                if (state.bookmarked) R.string.gallery_detail_bookmark_remove else R.string.gallery_detail_bookmark,
            ),
            icon = FolioIcons.Bookmark,
            onClick = actions.onBookmark,
            showDivider = hasUploader || hasNewVersion,
        )
        if (hasUploader) {
            FolioSettingRow(
                title = stringResource(R.string.gallery_detail_block_uploader),
                icon = FolioIcons.Lock,
                onClick = actions.onBlockUploader,
                showDivider = hasNewVersion,
            )
        }
        if (hasNewVersion) {
            FolioSettingRow(
                title = stringResource(R.string.detail_more_new_version),
                icon = FolioIcons.External,
                onClick = actions.onOpenNewVersion,
                showDivider = false,
                modifier = Modifier.testTag("more_new_version"),
            )
        }
    }
}

@Composable
private fun TorrentsContent(
    state: GalleryDetailUiState,
    actions: GalleryDetailOverlayActions,
) {
    val colors = FolioTheme.colors
    Text(
        text = stringResource(R.string.detail_torrents_title),
        style = FolioTypography.Section,
        color = colors.text,
    )
    Spacer(Modifier.height(10.dp))
    when (val torrents = state.torrentsState) {
        DetailRemoteState.Idle, DetailRemoteState.Loading -> Text(
            text = stringResource(R.string.detail_torrents_loading),
            style = FolioTypography.Meta,
            color = colors.textTertiary,
            modifier = Modifier.testTag("torrents_loading"),
        )
        is DetailRemoteState.Error -> {
            OverlayError(torrents.error, actions)
            Spacer(Modifier.height(8.dp))
            FolioButton(
                text = stringResource(R.string.gallery_retry),
                onClick = actions.onRetryTorrents,
                variant = FolioButtonVariant.Tonal,
                modifier = Modifier.testTag("torrents_retry"),
            )
        }
        is DetailRemoteState.Content -> {
            if (torrents.value.isEmpty()) {
                Text(
                    text = stringResource(R.string.detail_torrents_empty),
                    style = FolioTypography.Meta,
                    color = colors.textTertiary,
                    modifier = Modifier.testTag("torrents_empty"),
                )
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    torrents.value.forEachIndexed { index, torrent ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(FolioShapes.Sm)
                                .background(colors.card)
                                .hairlineBorder(colors.border, FolioShapes.Sm)
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = torrent.title,
                                style = FolioTypography.CardTitle.copy(fontSize = 13.sp, lineHeight = 18.sp),
                                color = colors.text,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = stringResource(
                                    R.string.detail_torrents_meta,
                                    torrent.size ?: "-",
                                    torrent.seeds ?: 0,
                                    torrent.downloads ?: 0,
                                ),
                                style = FolioTypography.Mono.copy(fontSize = 9.5.sp),
                                color = colors.textTertiary,
                            )
                            if (torrent.postedAt != null || torrent.uploader != null) {
                                Text(
                                    text = stringResource(
                                        R.string.detail_torrents_extra,
                                        torrent.postedAt ?: "-",
                                        torrent.peers ?: 0,
                                        torrent.uploader ?: "-",
                                    ),
                                    style = FolioTypography.Mono.copy(fontSize = 9.5.sp),
                                    color = colors.textTertiary,
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                val magnet = torrent.magnetUrl
                                OverlayTextAction(
                                    text = stringResource(
                                        if (magnet != null) {
                                            R.string.detail_torrents_copy_magnet
                                        } else {
                                            R.string.detail_torrents_copy
                                        },
                                    ),
                                    tag = "torrent_copy_$index",
                                    onClick = { actions.onCopyTorrent(magnet ?: torrent.torrentUrl) },
                                )
                                if (magnet != null) {
                                    OverlayTextAction(
                                        text = stringResource(R.string.detail_torrents_copy_url),
                                        tag = "torrent_copy_url_$index",
                                        onClick = { actions.onCopyTorrentUrl(torrent.torrentUrl) },
                                    )
                                }
                                OverlayTextAction(
                                    text = stringResource(R.string.detail_torrents_open),
                                    tag = "torrent_open_$index",
                                    onClick = { actions.onOpenTorrent(magnet ?: torrent.torrentUrl) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
    OverlayButtons(onDismiss = actions.onDismiss)
}

@Composable
private fun OverlayTextAction(
    text: String,
    tag: String,
    onClick: () -> Unit,
) {
    val colors = FolioTheme.colors
    Text(
        text = text,
        style = FolioTypography.Label.copy(fontSize = 12.sp),
        color = colors.primary,
        modifier = Modifier
            .clip(FolioShapes.Pill)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 4.dp)
            .testTag(tag),
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ArchiveContent(
    state: GalleryDetailUiState,
    labels: List<DownloadLabel>,
    actions: GalleryDetailOverlayActions,
) {
    val colors = FolioTheme.colors
    val locale = LocalConfiguration.current.locales[0]
    Text(
        text = stringResource(R.string.detail_archive_title),
        style = FolioTypography.Section,
        color = colors.text,
    )
    Spacer(Modifier.height(10.dp))
    val latestTask = state.archiveTasks.maxByOrNull { it.updatedAt }
    if (latestTask != null) {
        ArchiveTaskCard(task = latestTask, actions = actions)
        Spacer(Modifier.height(12.dp))
    }
    when (val archive = state.archiveState) {
        DetailRemoteState.Idle, DetailRemoteState.Loading -> Text(
            text = stringResource(R.string.detail_archive_loading),
            style = FolioTypography.Meta,
            color = colors.textTertiary,
            modifier = Modifier.testTag("archive_loading"),
        )
        is DetailRemoteState.Error -> {
            OverlayError(archive.error, actions)
            Spacer(Modifier.height(8.dp))
            FolioButton(
                text = stringResource(R.string.gallery_retry),
                onClick = actions.onRetryArchive,
                variant = FolioButtonVariant.Tonal,
                modifier = Modifier.testTag("archive_retry"),
            )
        }
        is DetailRemoteState.Content -> {
            val info = archive.value
            if (info.options.isEmpty()) {
                Text(
                    text = stringResource(R.string.detail_archive_empty),
                    style = FolioTypography.Meta,
                    color = colors.textTertiary,
                    modifier = Modifier.testTag("archive_empty"),
                )
            } else {
                val effectiveLabels = if (labels.isNotEmpty()) {
                    labels
                } else {
                    listOf(
                        DownloadLabel(
                            id = 1L,
                            name = stringResource(R.string.detail_archive_label_default),
                            isDefault = true,
                        ),
                    )
                }
                var selectedIdentity by rememberSaveable(info) {
                    mutableStateOf(
                        info.options.firstOrNull { it.enabled && it.kind == ArchiveOptionKind.DIRECT }
                            ?.let(::archiveOptionIdentity)
                            ?: info.options.firstOrNull { it.enabled }?.let(::archiveOptionIdentity),
                    )
                }
                var selectedLabelId by remember(effectiveLabels) {
                    mutableLongStateOf(effectiveLabels.first().id)
                }
                var pendingCostIdentity by rememberSaveable(info) { mutableStateOf<String?>(null) }
                val selectedOption = info.options.firstOrNull {
                    it.enabled && archiveOptionIdentity(it) == selectedIdentity
                }
                val activeTask = state.archiveTasks.lastOrNull { it.status.isActive }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp)
                        .verticalScroll(rememberScrollState()),
                ) {
                    if (info.gp != null || info.credits != null) {
                        Text(
                            text = stringResource(
                                R.string.detail_archive_funds,
                                info.gp?.let { String.format(locale, "%,d", it) } ?: "-",
                                info.credits?.let { String.format(locale, "%,d", it) } ?: "-",
                            ),
                            style = FolioTypography.Mono.copy(fontSize = 10.sp),
                            color = colors.textTertiary,
                        )
                        Spacer(Modifier.height(6.dp))
                    }
                    info.options.forEach { option ->
                        val identity = archiveOptionIdentity(option)
                        val selected = identity == selectedIdentity
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .alpha(if (option.enabled) 1f else 0.4f)
                                .clip(FolioShapes.Sm)
                                .clickable(
                                    enabled = option.enabled && !state.isSubmitting,
                                    role = Role.RadioButton,
                                ) {
                                    selectedIdentity = identity
                                    pendingCostIdentity = null
                                }
                                .padding(horizontal = 4.dp, vertical = 8.dp)
                                .testTag(archiveOptionTag(option)),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(20.dp)
                                    .clip(CircleShape)
                                    .border(
                                        width = if (selected) 2.dp else 1.5.dp,
                                        color = if (selected) colors.primary else colors.borderStrong,
                                        shape = CircleShape,
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (selected) {
                                    Box(
                                        modifier = Modifier
                                            .size(9.dp)
                                            .clip(CircleShape)
                                            .background(colors.primary),
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = option.label,
                                    style = FolioTypography.Label.copy(fontWeight = FontWeight.W500),
                                    color = colors.text,
                                )
                                val meta = listOfNotNull(option.size, option.cost).joinToString(" · ")
                                if (meta.isNotBlank()) {
                                    Text(
                                        text = meta,
                                        style = FolioTypography.Meta.copy(fontSize = 11.sp),
                                        color = colors.textTertiary,
                                    )
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = stringResource(R.string.detail_archive_labels),
                        style = FolioTypography.Label,
                        color = colors.textSecondary,
                    )
                    Spacer(Modifier.height(6.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        effectiveLabels.forEach { label ->
                            FolioPill(
                                text = label.name,
                                selected = label.id == selectedLabelId,
                                onClick = { selectedLabelId = label.id },
                                modifier = Modifier.testTag("archive_label_${label.id}"),
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = stringResource(R.string.detail_archive_note),
                        style = FolioTypography.Meta,
                        color = colors.textTertiary,
                    )
                }
                if (pendingCostIdentity != null && pendingCostIdentity == selectedIdentity && selectedOption != null) {
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = stringResource(
                                R.string.detail_archive_cost_warning,
                                selectedOption.cost ?: "-",
                            ),
                            style = FolioTypography.Meta.copy(fontSize = 11.sp),
                            color = colors.rose,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("archive_cost_warning"),
                        )
                        OverlayTextAction(
                            text = stringResource(R.string.detail_archive_cost_cancel),
                            tag = "archive_cost_cancel",
                            onClick = { pendingCostIdentity = null },
                        )
                    }
                }
                OverlayError(state.overlayError, actions)
                OverlayButtons(
                    onDismiss = actions.onDismiss,
                    confirmText = stringResource(
                        if (pendingCostIdentity != null && pendingCostIdentity == selectedIdentity) {
                            R.string.detail_archive_cost_confirm
                        } else {
                            R.string.detail_archive_confirm
                        },
                    ),
                    confirmTag = "archive_confirm",
                    confirmEnabled = !state.isSubmitting && selectedOption != null && activeTask == null,
                    onConfirm = {
                        val option = selectedOption
                        val label = effectiveLabels.firstOrNull { it.id == selectedLabelId }
                            ?: effectiveLabels.first()
                        if (option != null) {
                            val identity = archiveOptionIdentity(option)
                            if (ArchiveDownloadRules.requiresCostConfirmation(option) &&
                                pendingCostIdentity != identity
                            ) {
                                pendingCostIdentity = identity
                            } else {
                                actions.onArchiveConfirm(option, label)
                            }
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun ArchiveTaskCard(
    task: ArchiveDownloadTask,
    actions: GalleryDetailOverlayActions,
) {
    val colors = FolioTheme.colors
    val active = task.status.isActive
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(FolioShapes.Sm)
            .background(colors.card)
            .hairlineBorder(colors.border, FolioShapes.Sm)
            .padding(10.dp)
            .testTag("archive_task_card"),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = stringResource(R.string.detail_archive_task_title, task.optionLabel),
                style = FolioTypography.Label.copy(fontWeight = FontWeight.W500),
                color = colors.text,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = stringResource(archiveTaskStatusRes(task.status)),
                style = FolioTypography.Meta.copy(fontSize = 11.sp),
                color = when {
                    active -> colors.primary
                    task.status == ArchiveDownloadStatus.FAILED -> colors.rose
                    else -> colors.textSecondary
                },
                modifier = Modifier.testTag("archive_task_status"),
            )
        }
        if (task.status == ArchiveDownloadStatus.DOWNLOADING) {
            val fraction = task.progress
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(FolioShapes.Pill)
                    .background(colors.border),
            ) {
                if (fraction != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(fraction)
                            .height(4.dp)
                            .background(colors.primary),
                    )
                }
            }
            if (fraction != null) {
                Text(
                    text = stringResource(
                        R.string.detail_archive_task_downloading_progress,
                        (fraction * 100).toInt().coerceIn(0, 100),
                    ),
                    style = FolioTypography.Mono.copy(fontSize = 9.5.sp),
                    color = colors.textTertiary,
                )
            }
        }
        if (task.status == ArchiveDownloadStatus.FAILED) {
            Text(
                text = stringResource(archiveErrorRes(task.errorCode)),
                style = FolioTypography.Meta.copy(fontSize = 11.sp),
                color = colors.rose,
                modifier = Modifier.testTag("archive_task_error"),
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            when {
                active -> OverlayTextAction(
                    text = stringResource(R.string.detail_archive_task_cancel),
                    tag = "archive_task_cancel",
                    onClick = { actions.onArchiveCancel(task.id) },
                )
                task.status == ArchiveDownloadStatus.COMPLETED -> {
                    OverlayTextAction(
                        text = stringResource(R.string.detail_archive_task_open_downloads),
                        tag = "archive_task_open_downloads",
                        onClick = {
                            actions.onArchiveDismiss(task.id)
                            actions.onOpenDownloads()
                        },
                    )
                    OverlayTextAction(
                        text = stringResource(R.string.detail_archive_task_dismiss),
                        tag = "archive_task_dismiss",
                        onClick = { actions.onArchiveDismiss(task.id) },
                    )
                }
                else -> {
                    OverlayTextAction(
                        text = stringResource(R.string.detail_archive_task_retry),
                        tag = "archive_task_retry",
                        onClick = { actions.onArchiveRetry(task.id) },
                    )
                    OverlayTextAction(
                        text = stringResource(R.string.detail_archive_task_dismiss),
                        tag = "archive_task_dismiss",
                        onClick = { actions.onArchiveDismiss(task.id) },
                    )
                }
            }
        }
    }
}

private fun archiveOptionIdentity(option: ArchiveOption): String =
    "${option.kind.name}:${option.key}"

private fun archiveOptionTag(option: ArchiveOption): String =
    if (option.kind == ArchiveOptionKind.HATH) {
        "archive_option_hath_${option.key}"
    } else {
        "archive_option_${option.key}"
    }

private fun archiveTaskStatusRes(status: ArchiveDownloadStatus): Int = when (status) {
    ArchiveDownloadStatus.QUEUED -> R.string.detail_archive_status_queued
    ArchiveDownloadStatus.REQUESTING -> R.string.detail_archive_status_requesting
    ArchiveDownloadStatus.WAITING -> R.string.detail_archive_status_waiting
    ArchiveDownloadStatus.DOWNLOADING -> R.string.detail_archive_status_downloading
    ArchiveDownloadStatus.EXTRACTING -> R.string.detail_archive_status_extracting
    ArchiveDownloadStatus.COMPLETED -> R.string.detail_archive_status_completed
    ArchiveDownloadStatus.FAILED -> R.string.detail_archive_status_failed
    ArchiveDownloadStatus.CANCELED -> R.string.detail_archive_status_canceled
}

internal fun archiveErrorRes(code: String?): Int = when (code) {
    DownloadErrors.ARCHIVE_INSUFFICIENT_FUNDS -> R.string.detail_archive_error_insufficient_funds
    DownloadErrors.ARCHIVE_LINK_EXPIRED -> R.string.detail_archive_error_link_expired
    DownloadErrors.ARCHIVE_HATH_UNAVAILABLE -> R.string.detail_archive_error_hath_unavailable
    DownloadErrors.ARCHIVE_NOT_READY -> R.string.detail_archive_error_not_ready
    DownloadErrors.ARCHIVE_INSUFFICIENT_SPACE -> R.string.detail_archive_error_insufficient_space
    DownloadErrors.ARCHIVE_ALREADY_IMPORTED -> R.string.detail_archive_error_already_imported
    DownloadErrors.ARCHIVE_CORRUPT,
    DownloadErrors.ARCHIVE_UNSUPPORTED_FORMAT,
    DownloadErrors.ARCHIVE_PATH_TRAVERSAL,
    DownloadErrors.ARCHIVE_TOO_MANY_ENTRIES,
    DownloadErrors.ARCHIVE_TOO_LARGE,
    DownloadErrors.ARCHIVE_INVALID_IMAGE,
    DownloadErrors.ARCHIVE_EMPTY,
    -> R.string.detail_archive_error_corrupt
    DownloadErrors.ARCHIVE_DOWNLOAD_FAILED -> R.string.detail_archive_error_download_failed
    DownloadErrors.ARCHIVE_REQUEST_FAILED -> R.string.detail_archive_error_request_failed
    "error_offline" -> R.string.error_offline
    "error_network" -> R.string.error_network
    "error_timeout" -> R.string.error_timeout
    "error_http" -> R.string.error_http
    "error_rate_limited" -> R.string.error_rate_limited
    "error_auth_required" -> R.string.error_auth_required
    "error_site_challenge" -> R.string.error_site_challenge
    "error_parse" -> R.string.error_parse
    else -> R.string.detail_archive_error_failed
}

@Composable
private fun BlockContent(
    state: GalleryDetailUiState,
    detail: GalleryDetail?,
    actions: GalleryDetailOverlayActions,
) {
    val colors = FolioTheme.colors
    val uploader = detail?.uploader?.trim()?.removePrefix("@").orEmpty()
    Text(
        text = stringResource(R.string.detail_block_title),
        style = FolioTypography.Section,
        color = colors.text,
    )
    Spacer(Modifier.height(8.dp))
    Text(
        text = stringResource(R.string.detail_block_message, uploader),
        style = FolioTypography.Meta,
        color = colors.textSecondary,
    )
    OverlayError(state.overlayError, actions)
    OverlayButtons(
        onDismiss = actions.onDismiss,
        confirmText = stringResource(R.string.detail_block_confirm),
        confirmTag = "block_confirm",
        onConfirm = actions.onBlock,
        confirmEnabled = !state.isSubmitting,
    )
}

@Composable
private fun OverlayError(
    error: AppError?,
    actions: GalleryDetailOverlayActions,
) {
    if (error == null) return
    val colors = FolioTheme.colors
    Spacer(Modifier.height(10.dp))
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(FolioShapes.Md)
            .background(colors.roseSoft)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = stringResource(error.messageRes()),
            style = FolioTypography.Meta,
            color = colors.text,
            modifier = Modifier
                .weight(1f)
                .testTag("overlay_error"),
        )
        if (error is AppError.AuthRequired) {
            Text(
                text = stringResource(R.string.detail_go_login),
                style = FolioTypography.Label.copy(fontSize = 12.sp),
                color = colors.primary,
                modifier = Modifier
                    .clip(FolioShapes.Pill)
                    .clickable(role = Role.Button, onClick = actions.onLogin)
                    .padding(horizontal = 8.dp, vertical = 4.dp)
                    .testTag("overlay_login"),
            )
        }
    }
}

@Composable
private fun OverlayButtons(
    onDismiss: () -> Unit,
    confirmText: String? = null,
    confirmTag: String? = null,
    onConfirm: (() -> Unit)? = null,
    confirmEnabled: Boolean = true,
) {
    Spacer(Modifier.height(16.dp))
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
    ) {
        FolioButton(
            text = stringResource(R.string.detail_cancel),
            onClick = onDismiss,
            variant = FolioButtonVariant.Tonal,
            modifier = Modifier.testTag("overlay_cancel"),
        )
        if (confirmText != null && onConfirm != null) {
            FolioButton(
                text = confirmText,
                onClick = onConfirm,
                enabled = confirmEnabled,
                modifier = Modifier.then(
                    if (confirmTag != null) Modifier.testTag(confirmTag) else Modifier,
                ),
            )
        }
    }
}
