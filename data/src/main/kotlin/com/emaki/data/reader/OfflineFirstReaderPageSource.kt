package com.emaki.data.reader

import com.emaki.core.common.result.AppError
import com.emaki.core.common.result.AppResult
import com.emaki.domain.download.DownloadPageStatus
import com.emaki.domain.download.DownloadRepository
import com.emaki.domain.download.DownloadTask
import com.emaki.domain.download.DownloadTaskStatus
import com.emaki.domain.reader.ReaderGalleryRef
import com.emaki.domain.reader.ReaderOfflineInfo
import com.emaki.domain.reader.ReaderPage
import com.emaki.domain.reader.ReaderPageAddress
import com.emaki.domain.reader.ReaderPageList
import com.emaki.domain.reader.ReaderPageSource
import kotlinx.coroutines.flow.first

/**
 * Reader page source that serves downloaded local page files before touching the network:
 * - a COMPLETED download task is read straight from disk (works offline, never issues requests);
 * - otherwise the remote source is tried, and when the device is offline a partially downloaded
 *   task falls back to its DONE pages with a [ReaderOfflineInfo] describing the readable range.
 *
 * Offline pages carry their local path in [ReaderPage.imageUrl]; [resolvePage] maps non-HTTP
 * image addresses back to [ReaderPageAddress.LocalFile].
 */
class OfflineFirstReaderPageSource(
    private val remoteSource: ReaderPageSource,
    private val downloadRepository: DownloadRepository,
) : ReaderPageSource {
    override suspend fun getPageList(gallery: ReaderGalleryRef): AppResult<ReaderPageList> {
        val cleanRef = gallery.copy(token = gallery.token.trim())
        val task = findTask(cleanRef)
        if (task != null && task.status == DownloadTaskStatus.COMPLETED) {
            localListing(cleanRef, task)?.let { return it }
        }
        return when (val remote = remoteSource.getPageList(cleanRef)) {
            is AppResult.Success -> remote
            is AppResult.Failure -> {
                if (remote.error == AppError.Offline && task != null) {
                    localListing(cleanRef, task) ?: remote
                } else {
                    remote
                }
            }
        }
    }

    override suspend fun resolvePage(
        gallery: ReaderGalleryRef,
        page: ReaderPage,
    ): AppResult<ReaderPageAddress> {
        val localPath = page.imageUrl?.takeIf { it.isNotBlank() && !isHttpUrl(it) }
        if (localPath != null) {
            return AppResult.Success(ReaderPageAddress.LocalFile(localPath))
        }
        return remoteSource.resolvePage(gallery, page)
    }

    private suspend fun findTask(gallery: ReaderGalleryRef): DownloadTask? {
        val tasks = downloadRepository.observeTasks().first()
        return tasks.firstOrNull { task ->
            task.gid == gallery.gid && task.token == gallery.token
        }
    }

    private suspend fun localListing(
        gallery: ReaderGalleryRef,
        task: DownloadTask,
    ): AppResult<ReaderPageList>? {
        val pages = when (val result = downloadRepository.getPages(task.id)) {
            is AppResult.Failure -> return null
            is AppResult.Success -> result.value
        }
        val donePages = pages
            .filter { it.status == DownloadPageStatus.DONE && !it.filePath.isNullOrBlank() }
            .sortedBy { it.pageIndex }
        if (donePages.isEmpty()) return null
        val mapped = donePages.mapIndexed { position, page ->
            ReaderPage(index = position, imageUrl = page.filePath)
        }
        val totalPages = maxOf(
            task.pageCount,
            donePages.maxOf { it.pageIndex + 1 },
        )
        return AppResult.Success(
            ReaderPageList(
                gallery = gallery,
                pages = mapped,
                offline = ReaderOfflineInfo(
                    availablePages = mapped.size,
                    totalPages = totalPages,
                ),
            ),
        )
    }

    private fun isHttpUrl(value: String): Boolean =
        value.startsWith("http://", ignoreCase = true) || value.startsWith("https://", ignoreCase = true)
}
