package com.emaki.feature.gallery

import com.emaki.core.common.result.AppError
import com.emaki.domain.download.ArchiveDownloadTask
import com.emaki.domain.gallery.ArchiveInfo
import com.emaki.domain.gallery.GalleryDetail
import com.emaki.domain.gallery.GalleryTorrent

sealed interface GalleryDetailStatus {
    data object Loading : GalleryDetailStatus
    data class Content(
        val detail: GalleryDetail,
        val isCached: Boolean = false,
    ) : GalleryDetailStatus
    data class Error(val error: AppError) : GalleryDetailStatus
}

sealed interface DetailRemoteState<out T> {
    data object Idle : DetailRemoteState<Nothing>
    data object Loading : DetailRemoteState<Nothing>
    data class Content<T>(val value: T) : DetailRemoteState<T>
    data class Error(val error: AppError) : DetailRemoteState<Nothing>
}

enum class DetailOverlay {
    LOGIN_REQUIRED,
    FAVORITE_FOLDERS,
    UNFAVORITE_CONFIRM,
    RATING,
    MORE,
    COVER,
    TORRENTS,
    ARCHIVE,
    BLOCK_CONFIRM,
    TAG,
}

data class TagDialogTarget(
    val namespace: String,
    val tag: String,
) {
    val fullTag: String
        get() = if (namespace.isBlank()) tag else "$namespace:$tag"
}

sealed interface DetailActionMessage {
    data class Enqueued(val taskId: Long) : DetailActionMessage
    data class AlreadyQueued(val taskId: Long) : DetailActionMessage
    data class Favorited(val folderName: String) : DetailActionMessage
    data object Unfavorited : DetailActionMessage
    data object Rated : DetailActionMessage
    data object Bookmarked : DetailActionMessage
    data object BookmarkRemoved : DetailActionMessage
    data class Blocked(val uploader: String) : DetailActionMessage
    data object LinkCopied : DetailActionMessage
    data object EnglishTitleCopied : DetailActionMessage
    data object JapaneseTitleCopied : DetailActionMessage
    data object TagCopied : DetailActionMessage
    data object TagWatched : DetailActionMessage
    data class ArchiveStarted(val optionLabel: String, val labelName: String?) : DetailActionMessage
    data class ArchiveAlreadyActive(val optionLabel: String) : DetailActionMessage
    data object ArchiveAlreadyImported : DetailActionMessage
    data class ArchiveCompleted(val title: String) : DetailActionMessage
    data class ArchiveFailed(val errorCode: String) : DetailActionMessage
    data class ArchiveTaskCanceled(val optionLabel: String) : DetailActionMessage
    data object ArchiveTaskRetried : DetailActionMessage
    data object TorrentLinkRejected : DetailActionMessage
    data object TorrentOpenFailed : DetailActionMessage
    data class Error(val error: AppError) : DetailActionMessage
}

data class GalleryDetailUiState(
    val gid: Long = 0L,
    val token: String = "",
    val status: GalleryDetailStatus = GalleryDetailStatus.Loading,
    val isRefreshing: Boolean = false,
    val refreshError: AppError? = null,
    val signedIn: Boolean = false,
    val bookmarked: Boolean = false,
    /** Local folder name when this gallery is saved in a device-local favorite folder. */
    val localFavoriteName: String? = null,
    val overlay: DetailOverlay? = null,
    val tagTarget: TagDialogTarget? = null,
    val isSubmitting: Boolean = false,
    val overlayError: AppError? = null,
    val actionMessage: DetailActionMessage? = null,
    val torrentsState: DetailRemoteState<List<GalleryTorrent>> = DetailRemoteState.Idle,
    val archiveState: DetailRemoteState<ArchiveInfo> = DetailRemoteState.Idle,
    val archiveTasks: List<ArchiveDownloadTask> = emptyList(),
    val blockedUploaderEvent: String? = null,
)
