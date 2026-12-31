package com.emaki.feature.gallery

import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.AnnotatedString
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.emaki.domain.gallery.GalleryDetail
import com.emaki.domain.gallery.TorrentLinkPolicy
import com.emaki.domain.settings.TagDisplayMode
import com.emaki.domain.tag.EmptyTagTranslations

data class GalleryDetailCallbacks(
    val onBack: () -> Unit = {},
    val onOpenReader: (GalleryDetail) -> Unit = {},
    val onOpenComments: (GalleryDetail) -> Unit = {},
    val onOpenPreview: (GalleryDetail) -> Unit = {},
    val onOpenReaderAtPage: (Int) -> Unit = {},
    val onLoginRequired: () -> Unit = {},
    val onUploaderBlocked: () -> Unit = {},
    val onOpenDownloads: () -> Unit = {},
    val onOpenSearch: (String) -> Unit = {},
    val onOpenGalleryLink: (Long, String) -> Unit = { _, _ -> },
)

@Composable
fun GalleryDetailRoute(
    viewModel: GalleryDetailViewModel,
    gid: Long,
    token: String,
    callbacks: GalleryDetailCallbacks,
    modifier: Modifier = Modifier,
    fallbackTitle: String = "",
    compact: Boolean = true,
    wide: Boolean = false,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val folders by viewModel.favoriteFolders.collectAsStateWithLifecycle()
    val labels by viewModel.downloadLabels.collectAsStateWithLifecycle()
    val tagTranslations by viewModel.tagTranslations.collectAsStateWithLifecycle(initialValue = EmptyTagTranslations)
    val tagDisplayMode by viewModel.tagDisplayMode.collectAsStateWithLifecycle(initialValue = TagDisplayMode.ENGLISH)
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val clipboard = LocalClipboardManager.current
    LaunchedEffect(gid, token) {
        viewModel.load(gid, token)
    }
    LaunchedEffect(state.blockedUploaderEvent) {
        if (state.blockedUploaderEvent != null) {
            callbacks.onUploaderBlocked()
            viewModel.consumeBlockedUploaderEvent()
        }
    }
    val detail = (state.status as? GalleryDetailStatus.Content)?.detail
    val galleryLink = detail?.let { "https://e-hentai.org/g/${it.gid}/${it.token}/" }
    val dismissOverlay = viewModel::dismissOverlay
    val overlayActions = GalleryDetailOverlayActions(
        onDismiss = dismissOverlay,
        onLogin = {
            viewModel.dismissOverlay()
            callbacks.onLoginRequired()
        },
        onFavorite = viewModel::addFavorite,
        onUnfavorite = viewModel::removeFavorite,
        onRate = viewModel::submitRating,
        onBlock = viewModel::confirmBlockUploader,
        onRetryTorrents = viewModel::retryTorrents,
        onRetryArchive = viewModel::retryArchive,
        onArchiveConfirm = viewModel::confirmArchive,
        onShareSystem = {
            val url = galleryLink
            if (url != null) {
                val send = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, url)
                }
                runCatching {
                    context.startActivity(Intent.createChooser(send, null))
                }
            }
            dismissOverlay()
        },
        onCopyLink = {
            val url = galleryLink
            if (url != null) {
                clipboard.setText(AnnotatedString(url))
                viewModel.notifyLinkCopied()
            } else {
                dismissOverlay()
            }
        },
        onOpenInBrowser = {
            galleryLink?.let { runCatching { uriHandler.openUri(it) } }
            dismissOverlay()
        },
        onOpenNewVersion = {
            detail?.parentUrl?.takeIf { it.isNotBlank() }?.let { url ->
                runCatching { uriHandler.openUri(url) }
            }
            dismissOverlay()
        },
        onOpenCover = viewModel::openCover,
        onCopyEnglishTitle = {
            val title = detail?.title?.takeIf { it.isNotBlank() }
            if (title != null) {
                clipboard.setText(AnnotatedString(title))
                viewModel.notifyTitleCopied(japanese = false)
            } else {
                dismissOverlay()
            }
        },
        onCopyJapaneseTitle = {
            val titleJpn = detail?.titleJpn?.takeIf { it.isNotBlank() }
            if (titleJpn != null) {
                clipboard.setText(AnnotatedString(titleJpn))
                viewModel.notifyTitleCopied(japanese = true)
            } else {
                dismissOverlay()
            }
        },
        onOpenTorrents = viewModel::requestTorrents,
        onOpenArchive = viewModel::requestArchive,
        onBookmark = viewModel::toggleBookmark,
        onBlockUploader = viewModel::requestBlockConfirm,
        onCopyTorrent = { url ->
            clipboard.setText(AnnotatedString(url))
            viewModel.notifyTorrentLinkCopied()
        },
        onCopyTorrentUrl = { url ->
            clipboard.setText(AnnotatedString(url))
            viewModel.notifyTorrentLinkCopied()
        },
        onOpenTorrent = { url ->
            when (TorrentLinkPolicy.classify(url)) {
                null -> viewModel.notifyTorrentLinkRejected()
                else -> runCatching {
                    context.startActivity(Intent(Intent.ACTION_VIEW, url.trim().toUri()))
                }.onFailure { viewModel.notifyTorrentOpenFailed() }
            }
        },
        onArchiveCancel = viewModel::cancelArchiveTask,
        onArchiveRetry = viewModel::retryArchiveTask,
        onArchiveDismiss = viewModel::dismissArchiveTask,
        onOpenDownloads = {
            viewModel.dismissOverlay()
            callbacks.onOpenDownloads()
        },
        onOpenTagSearch = { query ->
            viewModel.dismissOverlay()
            if (query.isNotEmpty()) callbacks.onOpenSearch(query)
        },
        onOpenTagDefinition = { fullTag ->
            val url = tagDefinitionUrl(fullTag)
            runCatching { uriHandler.openUri(url) }
            viewModel.dismissOverlay()
        },
        onCopyTag = { fullTag ->
            clipboard.setText(AnnotatedString(fullTag))
            viewModel.notifyTagCopied()
        },
        onWatchTag = viewModel::watchTag,
    )
    val actions = GalleryDetailActions(
        onBack = callbacks.onBack,
        onRefresh = viewModel::refresh,
        onRetry = viewModel::refresh,
        onRead = { detail?.let(callbacks.onOpenReader) },
        onDownload = viewModel::enqueueDownload,
        onFavorite = viewModel::requestFavorite,
        onFavoriteLongPress = viewModel::requestUnfavorite,
        onRate = viewModel::requestRating,
        onMore = viewModel::openMore,
        onOpenPreview = { detail?.let(callbacks.onOpenPreview) },
        onOpenReaderAtPage = callbacks.onOpenReaderAtPage,
        onOpenComments = { detail?.let(callbacks.onOpenComments) },
        onOpenTorrents = viewModel::requestTorrents,
        onOpenArchive = viewModel::requestArchive,
        onBookmark = viewModel::toggleBookmark,
        onBlockUploader = viewModel::requestBlockConfirm,
        onOpenDownloads = callbacks.onOpenDownloads,
        onDismissMessage = viewModel::dismissActionMessage,
        onCardMenuAction = { action ->
            when (action) {
                GalleryCardMenuAction.READ -> detail?.let(callbacks.onOpenReader)
                GalleryCardMenuAction.DOWNLOAD -> viewModel.enqueueDownload()
                GalleryCardMenuAction.FAVORITE -> viewModel.requestFavorite()
            }
        },
        onOpenUploaderSearch = {
            val query = detail?.uploader?.let(::uploaderSearchQuery).orEmpty()
            if (query.isNotEmpty()) callbacks.onOpenSearch(query)
        },
        onOpenTagSearch = { query ->
            if (query.isNotEmpty()) callbacks.onOpenSearch(query)
        },
        onTagLongPress = viewModel::requestTagDialog,
        onOpenGalleryLink = callbacks.onOpenGalleryLink,
    )
    key(gid) {
        GalleryDetailScreen(
            state = state,
            fallbackTitle = fallbackTitle,
            wide = wide,
            compact = compact,
            actions = actions,
            modifier = modifier,
            tagTranslations = tagTranslations,
            tagDisplayMode = tagDisplayMode,
        )
    }
    GalleryDetailOverlays(
        overlay = state.overlay,
        state = state,
        detail = detail,
        folders = folders,
        labels = labels,
        actions = overlayActions,
        expanded = wide,
        tagTranslations = tagTranslations,
        tagDisplayMode = tagDisplayMode,
    )
}
