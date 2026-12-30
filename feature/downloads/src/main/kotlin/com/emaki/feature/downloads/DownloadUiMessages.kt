package com.emaki.feature.downloads

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.emaki.core.common.result.AppError
import com.emaki.core.designsystem.theme.FolioCategory
import com.emaki.domain.download.DownloadErrors
import com.emaki.domain.download.DownloadTaskStatus
import com.emaki.domain.gallery.GalleryCategory
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

@StringRes
internal fun AppError.messageRes(): Int = when (this) {
    is AppError.Network -> R.string.downloads_error_network
    AppError.Timeout -> R.string.downloads_error_timeout
    is AppError.Http -> R.string.downloads_error_http
    is AppError.RateLimited -> R.string.downloads_error_rate_limited
    is AppError.AuthRequired -> R.string.downloads_error_auth_required
    is AppError.SiteChallenge -> R.string.downloads_error_site_challenge
    is AppError.Parse -> R.string.downloads_error_parse
    is AppError.Decode -> R.string.downloads_error_decode
    is AppError.Storage -> R.string.downloads_error_storage
    AppError.Offline -> R.string.downloads_error_offline
    AppError.Cancelled -> R.string.downloads_error_cancelled
}

@StringRes
internal fun importErrorMessageRes(error: AppError): Int = when {
    error is AppError.Storage -> when (error.detail) {
        DownloadErrors.ARCHIVE_UNSUPPORTED_FORMAT -> R.string.downloads_import_error_unsupported
        DownloadErrors.ARCHIVE_CORRUPT -> R.string.downloads_import_error_corrupt
        DownloadErrors.ARCHIVE_PATH_TRAVERSAL -> R.string.downloads_import_error_unsafe
        DownloadErrors.ARCHIVE_TOO_MANY_ENTRIES,
        DownloadErrors.ARCHIVE_TOO_LARGE,
        -> R.string.downloads_import_error_too_large
        DownloadErrors.ARCHIVE_INVALID_IMAGE -> R.string.downloads_import_error_invalid_image
        DownloadErrors.ARCHIVE_EMPTY -> R.string.downloads_import_error_empty
        else -> R.string.downloads_error_storage
    }
    else -> error.messageRes()
}

@StringRes
internal fun DownloadTaskStatus.labelRes(): Int = when (this) {
    DownloadTaskStatus.QUEUED -> R.string.downloads_status_queued
    DownloadTaskStatus.RESOLVING -> R.string.downloads_status_resolving
    DownloadTaskStatus.DOWNLOADING -> R.string.downloads_status_downloading
    DownloadTaskStatus.PAUSED -> R.string.downloads_status_paused
    DownloadTaskStatus.COMPLETED -> R.string.downloads_status_completed
    DownloadTaskStatus.FAILED -> R.string.downloads_status_failed
    DownloadTaskStatus.CANCELED -> R.string.downloads_status_canceled
}

@StringRes
internal fun GalleryCategory.labelRes(): Int = when (this) {
    GalleryCategory.DOUJINSHI -> R.string.downloads_category_doujinshi
    GalleryCategory.MANGA -> R.string.downloads_category_manga
    GalleryCategory.ARTIST_CG -> R.string.downloads_category_artist_cg
    GalleryCategory.GAME_CG -> R.string.downloads_category_game_cg
    GalleryCategory.WESTERN -> R.string.downloads_category_western
    GalleryCategory.NON_H -> R.string.downloads_category_non_h
    GalleryCategory.IMAGE_SET -> R.string.downloads_category_image_set
    GalleryCategory.COSPLAY -> R.string.downloads_category_cosplay
    GalleryCategory.ASIAN_PORN -> R.string.downloads_category_asian_porn
    GalleryCategory.MISC -> R.string.downloads_category_misc
    GalleryCategory.UNKNOWN -> R.string.downloads_category_unknown
}

@StringRes
internal fun LabelNameError.messageRes(): Int = when (this) {
    LabelNameError.EMPTY -> R.string.downloads_label_error_empty
    LabelNameError.TOO_LONG -> R.string.downloads_label_error_too_long
    LabelNameError.DUPLICATE -> R.string.downloads_label_error_duplicate
}

@StringRes
internal fun TaskTitleError.messageRes(): Int = when (this) {
    TaskTitleError.EMPTY -> R.string.downloads_rename_error_empty
    TaskTitleError.TOO_LONG -> R.string.downloads_rename_error_too_long
}

@StringRes
internal fun DownloadSort.labelRes(): Int = when (this) {
    DownloadSort.QUEUE -> R.string.downloads_sort_queue
    DownloadSort.NEWEST -> R.string.downloads_sort_newest
    DownloadSort.TITLE -> R.string.downloads_sort_title_option
    DownloadSort.SIZE -> R.string.downloads_sort_size
}

internal fun GalleryCategory.toFolioCategory(): FolioCategory? = when (this) {
    GalleryCategory.DOUJINSHI -> FolioCategory.DOUJINSHI
    GalleryCategory.MANGA -> FolioCategory.MANGA
    GalleryCategory.ARTIST_CG -> FolioCategory.ARTIST_CG
    GalleryCategory.GAME_CG -> FolioCategory.GAME_CG
    GalleryCategory.WESTERN -> FolioCategory.WESTERN
    GalleryCategory.NON_H -> FolioCategory.NON_H
    GalleryCategory.IMAGE_SET -> FolioCategory.IMAGE_SET
    GalleryCategory.COSPLAY -> FolioCategory.COSPLAY
    GalleryCategory.ASIAN_PORN -> FolioCategory.ASIAN_PORN
    GalleryCategory.MISC -> FolioCategory.MISC
    GalleryCategory.UNKNOWN -> null
}

internal fun formatDownloadBytes(bytes: Long): String {
    val value = bytes.coerceAtLeast(0L)
    return when {
        value >= 1_000_000_000L -> String.format(Locale.getDefault(), "%.1f GB", value / 1_000_000_000.0)
        value >= 1_000_000L -> String.format(Locale.getDefault(), "%.1f MB", value / 1_000_000.0)
        value >= 1_000L -> String.format(Locale.getDefault(), "%.1f KB", value / 1_000.0)
        else -> "$value B"
    }
}

private val DOWNLOAD_TIME_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("MM-dd HH:mm")
private val DOWNLOAD_TIMESTAMP_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")

internal fun formatDownloadTime(epochMillis: Long, zoneId: ZoneId = ZoneId.systemDefault()): String? {
    if (epochMillis <= 0L) return null
    return DOWNLOAD_TIME_FORMAT.format(Instant.ofEpochMilli(epochMillis).atZone(zoneId))
}

internal fun formatDownloadTimestamp(epochMillis: Long, zoneId: ZoneId = ZoneId.systemDefault()): String? {
    if (epochMillis <= 0L) return null
    return DOWNLOAD_TIMESTAMP_FORMAT.format(Instant.ofEpochMilli(epochMillis).atZone(zoneId))
}

internal fun formatDownloadDuration(millis: Long?): String? {
    if (millis == null || millis < 0L) return null
    val totalSeconds = millis / 1000L
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) {
        String.format(Locale.getDefault(), "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.getDefault(), "%02d:%02d", minutes, seconds)
    }
}

internal fun formatDownloadSpeed(bytesPerSecond: Long?): String? {
    if (bytesPerSecond == null || bytesPerSecond <= 0L) return null
    return formatDownloadBytes(bytesPerSecond) + "/s"
}

internal fun percentOf(fraction: Float): Int = (fraction.coerceIn(0f, 1f) * 100f).roundToInt()

@Composable
internal fun DownloadNotice.announcementText(): String = when (this) {
    is DownloadNotice.Started -> stringResource(R.string.downloads_notice_started, count)
    is DownloadNotice.Paused -> stringResource(R.string.downloads_notice_paused, count)
    is DownloadNotice.Deleted -> stringResource(R.string.downloads_notice_deleted, count)
    is DownloadNotice.Moved -> stringResource(R.string.downloads_notice_moved, count, labelName)
    DownloadNotice.Shuffled -> stringResource(R.string.downloads_notice_shuffled)
    DownloadNotice.QueueReordered -> stringResource(R.string.downloads_notice_queue_reordered)
    DownloadNotice.NoEligible -> stringResource(R.string.downloads_notice_no_eligible)
    DownloadNotice.NoQueuedTasks -> stringResource(R.string.downloads_notice_no_queued)
    is DownloadNotice.LabelCreated -> stringResource(R.string.downloads_notice_label_created, name)
    is DownloadNotice.LabelRenamed -> stringResource(R.string.downloads_notice_label_renamed, name)
    is DownloadNotice.LabelDeleted -> stringResource(R.string.downloads_notice_label_deleted, name, movedTasks)
    is DownloadNotice.TaskRenamed -> stringResource(R.string.downloads_notice_task_renamed, title)
    is DownloadNotice.Imported -> stringResource(
        R.string.downloads_notice_imported,
        title,
        pageCount,
    )
    is DownloadNotice.ImportFailed -> stringResource(
        R.string.downloads_notice_import_failed,
        stringResource(importErrorMessageRes(error)),
    )
    is DownloadNotice.FilesShared -> stringResource(R.string.downloads_notice_shared, count)
    DownloadNotice.ShareUnavailable -> stringResource(R.string.downloads_notice_share_unavailable)
    is DownloadNotice.StoragePath -> stringResource(R.string.downloads_notice_storage_path, path)
    is DownloadNotice.PageRetried -> stringResource(R.string.downloads_notice_page_retried, pageNumber)
    DownloadNotice.Stopped -> stringResource(R.string.downloads_notice_stopped)
    DownloadNotice.NotificationPermissionDenied ->
        stringResource(R.string.downloads_notice_notification_permission_denied)
    is DownloadNotice.ActionFailed -> stringResource(
        R.string.downloads_notice_failed,
        stringResource(error.messageRes()),
    )
}
