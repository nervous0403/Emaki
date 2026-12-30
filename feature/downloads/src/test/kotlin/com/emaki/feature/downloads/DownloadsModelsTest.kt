package com.emaki.feature.downloads

import com.emaki.domain.download.DownloadLabel
import com.emaki.domain.download.DownloadPage
import com.emaki.domain.download.DownloadPageStatus
import com.emaki.domain.download.DownloadProgress
import com.emaki.domain.download.DownloadTask
import com.emaki.domain.download.DownloadTaskStatus
import com.emaki.domain.gallery.GalleryCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DownloadsModelsTest {
    private fun task(
        id: Long,
        status: DownloadTaskStatus,
        title: String = "Gallery $id",
        labelId: Long = 1L,
        tags: List<String> = emptyList(),
        uploader: String? = null,
        createdAt: Long = id,
    ) = DownloadTask(
        id = id,
        gid = id,
        token = "tok-$id",
        title = title,
        titleJpn = "ギャラリー $id",
        category = GalleryCategory.MANGA,
        uploader = uploader,
        tags = tags,
        pageCount = 4,
        labelId = labelId,
        status = status,
        createdAt = createdAt,
    )

    private fun entry(
        task: DownloadTask,
        donePages: Int = 0,
        doneBytes: Long = 0L,
        label: DownloadLabel? = DownloadLabel(1L, "默认", isDefault = true),
    ) = DownloadListEntry(
        task = task,
        progress = DownloadProgress(
            totalPages = task.pageCount,
            donePages = donePages,
            failedPages = 0,
            pendingPages = task.pageCount - donePages,
            downloadingPages = 0,
            doneBytes = doneBytes,
        ),
        label = label,
    )

    @Test
    fun statusTabsPartitionEveryTaskStatus() {
        assertEquals(DownloadStatusTab.ACTIVE, DownloadListFilter.tabOf(DownloadTaskStatus.QUEUED))
        assertEquals(DownloadStatusTab.ACTIVE, DownloadListFilter.tabOf(DownloadTaskStatus.RESOLVING))
        assertEquals(DownloadStatusTab.ACTIVE, DownloadListFilter.tabOf(DownloadTaskStatus.DOWNLOADING))
        assertEquals(DownloadStatusTab.ACTIVE, DownloadListFilter.tabOf(DownloadTaskStatus.PAUSED))
        assertEquals(DownloadStatusTab.COMPLETED, DownloadListFilter.tabOf(DownloadTaskStatus.COMPLETED))
        assertEquals(DownloadStatusTab.FAILED, DownloadListFilter.tabOf(DownloadTaskStatus.FAILED))
        assertEquals(DownloadStatusTab.FAILED, DownloadListFilter.tabOf(DownloadTaskStatus.CANCELED))
        assertTrue(DownloadListFilter.isActive(DownloadTaskStatus.QUEUED))
        assertFalse(DownloadListFilter.isActive(DownloadTaskStatus.FAILED))

        val entries = listOf(
            entry(task(1, DownloadTaskStatus.QUEUED)),
            entry(task(2, DownloadTaskStatus.DOWNLOADING)),
            entry(task(3, DownloadTaskStatus.COMPLETED)),
            entry(task(4, DownloadTaskStatus.FAILED)),
            entry(task(5, DownloadTaskStatus.CANCELED)),
        )
        val counts = DownloadListFilter.tabCounts(entries)
        assertEquals(5, counts[DownloadStatusTab.ALL])
        assertEquals(2, counts[DownloadStatusTab.ACTIVE])
        assertEquals(1, counts[DownloadStatusTab.COMPLETED])
        assertEquals(2, counts[DownloadStatusTab.FAILED])
        assertEquals(
            listOf(1L, 2L),
            DownloadListFilter.visible(entries, DownloadStatusTab.ACTIVE, DownloadSort.QUEUE).map { it.task.id },
        )
        assertEquals(
            listOf(3L),
            DownloadListFilter.visible(entries, DownloadStatusTab.COMPLETED, DownloadSort.QUEUE).map { it.task.id },
        )
    }

    @Test
    fun filteringMatchesLabelKeywordAcrossTitleUploaderTagsAndLabelName() {
        val labels = listOf(
            DownloadLabel(1L, "默认", isDefault = true),
            DownloadLabel(2L, "画集", isDefault = false),
        )
        val entries = listOf(
            entry(task(1, DownloadTaskStatus.QUEUED, title = "月下的图书馆", labelId = 1L, uploader = "aoi"), label = labels[0]),
            entry(
                task(2, DownloadTaskStatus.QUEUED, title = "雨后的城市与猫", labelId = 2L, tags = listOf("artist:kaze")),
                label = labels[1],
            ),
            entry(task(3, DownloadTaskStatus.COMPLETED, title = "MOONLIGHT", labelId = 1L), label = labels[0]),
        )

        assertEquals(listOf(2L), DownloadListFilter.filter(entries, labelId = 2L, keyword = "").map { it.task.id })
        assertEquals(listOf(3L), DownloadListFilter.filter(entries, labelId = null, keyword = "moon").map { it.task.id })
        assertEquals(listOf(1L), DownloadListFilter.filter(entries, labelId = null, keyword = "AOI").map { it.task.id })
        assertEquals(listOf(2L), DownloadListFilter.filter(entries, labelId = null, keyword = "kaze").map { it.task.id })
        assertEquals(listOf(2L), DownloadListFilter.filter(entries, labelId = null, keyword = "画集").map { it.task.id })
        assertEquals(listOf(2L), DownloadListFilter.filter(entries, labelId = null, keyword = "ギャラリー 2").map { it.task.id })
        assertEquals(entries, DownloadListFilter.filter(entries, labelId = null, keyword = "  "))
    }

    @Test
    fun sortingOrdersByQueueNewestTitleAndSize() {
        val entries = listOf(
            entry(task(1, DownloadTaskStatus.QUEUED, title = "beta", createdAt = 10L), doneBytes = 300L),
            entry(task(2, DownloadTaskStatus.QUEUED, title = "Alpha", createdAt = 30L), doneBytes = 100L),
            entry(task(3, DownloadTaskStatus.QUEUED, title = "gamma", createdAt = 20L), doneBytes = 500L),
        )

        assertEquals(listOf(1L, 2L, 3L), DownloadListFilter.applySort(entries, DownloadSort.QUEUE).map { it.task.id })
        assertEquals(listOf(2L, 3L, 1L), DownloadListFilter.applySort(entries, DownloadSort.NEWEST).map { it.task.id })
        assertEquals(listOf(2L, 1L, 3L), DownloadListFilter.applySort(entries, DownloadSort.TITLE).map { it.task.id })
        assertEquals(listOf(3L, 1L, 2L), DownloadListFilter.applySort(entries, DownloadSort.SIZE).map { it.task.id })
    }

    @Test
    fun reorderMoveHandlesEdgesAndInvalidIndices() {
        val ids = listOf(10L, 20L, 30L, 40L)
        assertEquals(listOf(20L, 10L, 30L, 40L), DownloadReorder.move(ids, 0, 1))
        assertEquals(listOf(20L, 30L, 40L, 10L), DownloadReorder.move(ids, 0, 3))
        assertEquals(listOf(40L, 10L, 20L, 30L), DownloadReorder.move(ids, 3, 0))
        assertEquals(ids, DownloadReorder.move(ids, 2, 2))
        assertEquals(ids, DownloadReorder.move(ids, -1, 2))
        assertEquals(ids, DownloadReorder.move(ids, 0, 9))
    }

    private fun page(
        taskId: Long = 1L,
        index: Int,
        status: DownloadPageStatus,
        path: String? = null,
        sizeBytes: Long? = null,
        error: String? = null,
    ) = DownloadPage(
        id = taskId * 100 + index,
        taskId = taskId,
        pageIndex = index,
        filePath = path,
        status = status,
        sizeBytes = sizeBytes,
        errorMessage = error,
    )

    @Test
    fun detailPresenterBuildsGridFromPageRowsOrPendingPlaceholders() {
        val task = task(1, DownloadTaskStatus.QUEUED).copy(pageCount = 3)
        val placeholders = DownloadDetailPresenter.pageItems(task, emptyList())
        assertEquals(listOf(0, 1, 2), placeholders.map { it.pageIndex })
        assertEquals(listOf(1, 2, 3), placeholders.map { it.pageNumber })
        assertTrue(placeholders.all { it.status == DownloadPageStatus.PENDING && !it.retryable })

        val rows = listOf(
            page(index = 2, status = DownloadPageStatus.FAILED, error = "error_http"),
            page(index = 0, status = DownloadPageStatus.DONE, path = "/tmp/0.jpg", sizeBytes = 100L),
            page(index = 1, status = DownloadPageStatus.DOWNLOADING),
        )
        val items = DownloadDetailPresenter.pageItems(task, rows)
        assertEquals(listOf(0, 1, 2), items.map { it.pageIndex })
        assertEquals(
            listOf(DownloadPageStatus.DONE, DownloadPageStatus.DOWNLOADING, DownloadPageStatus.FAILED),
            items.map { it.status },
        )
        assertEquals("/tmp/0.jpg", items[0].filePath)
        assertTrue(items[2].retryable)
        assertFalse(items[0].retryable)
        assertFalse(items[1].retryable)
        assertEquals("error_http", items[2].errorMessage)
    }

    @Test
    fun detailPresenterDecidesReadabilitySharedFilesAndSaveLocation() {
        val completed = task(1, DownloadTaskStatus.COMPLETED)
        val downloading = task(2, DownloadTaskStatus.DOWNLOADING)
        val progressDone = DownloadProgress(4, 1, 0, 3, 0, 100L)
        val progressEmpty = DownloadProgress(4, 0, 0, 4, 0, 0L)

        assertTrue(DownloadDetailPresenter.canRead(completed, progressEmpty))
        assertTrue(DownloadDetailPresenter.canRead(downloading, progressDone))
        assertFalse(DownloadDetailPresenter.canRead(downloading, progressEmpty))
        assertFalse(DownloadDetailPresenter.canRead(task(3, DownloadTaskStatus.FAILED), progressEmpty))

        val pages = listOf(
            page(index = 2, status = DownloadPageStatus.DONE, path = "/files/task_1/page_0003.jpg"),
            page(index = 0, status = DownloadPageStatus.DONE, path = "/files/task_1/page_0001.jpg"),
            page(index = 1, status = DownloadPageStatus.DONE, path = "  "),
            page(index = 3, status = DownloadPageStatus.FAILED, path = "/files/task_1/page_0004.jpg"),
            page(index = 4, status = DownloadPageStatus.PENDING),
        )
        assertEquals(
            listOf("/files/task_1/page_0001.jpg", "/files/task_1/page_0003.jpg"),
            DownloadDetailPresenter.shareableFiles(pages),
        )
        assertEquals(
            "/files/task_1",
            DownloadDetailPresenter.saveLocation(completed.copy(saveDir = null), pages),
        )
        assertEquals(
            "/saved/dir",
            DownloadDetailPresenter.saveLocation(completed.copy(saveDir = "/saved/dir"), pages),
        )
        assertNull(DownloadDetailPresenter.saveLocation(completed.copy(saveDir = null), emptyList()))
        assertEquals(
            "C:\\downloads\\task_1",
            DownloadDetailPresenter.saveLocation(
                completed.copy(saveDir = null),
                listOf(page(index = 0, status = DownloadPageStatus.DONE, path = "C:\\downloads\\task_1\\page_0001.jpg")),
            ),
        )
    }

    @Test
    fun detailPresenterComputesElapsedAndAverageSpeedFromPersistedFields() {
        val completed = task(1, DownloadTaskStatus.COMPLETED).copy(
            createdAt = 1_000L,
            updatedAt = 4_500L,
            completedAt = 5_000L,
        )
        val completedProgress = DownloadProgress(4, 4, 0, 0, 0, 2_000L)
        assertEquals(4_000L, DownloadDetailPresenter.elapsedMillis(completed, now = 9_999L))
        assertEquals(500L, DownloadDetailPresenter.averageBytesPerSecond(completed, completedProgress, now = 9_999L))

        val downloading = task(2, DownloadTaskStatus.DOWNLOADING).copy(
            createdAt = 1_000L,
            updatedAt = 1_000L,
        )
        val downloadingProgress = DownloadProgress(4, 1, 0, 3, 0, 1_000L)
        assertEquals(2_000L, DownloadDetailPresenter.elapsedMillis(downloading, now = 3_000L))
        assertEquals(500L, DownloadDetailPresenter.averageBytesPerSecond(downloading, downloadingProgress, now = 3_000L))

        val paused = task(3, DownloadTaskStatus.PAUSED).copy(createdAt = 1_000L, updatedAt = 2_500L)
        assertEquals(1_500L, DownloadDetailPresenter.elapsedMillis(paused, now = 50_000L))

        val failed = task(4, DownloadTaskStatus.FAILED).copy(createdAt = 1_000L, updatedAt = 2_000L)
        assertEquals(1_000L, DownloadDetailPresenter.elapsedMillis(failed, now = 50_000L))

        val zeroBytes = DownloadProgress(4, 0, 0, 4, 0, 0L)
        assertNull(DownloadDetailPresenter.averageBytesPerSecond(completed, zeroBytes, now = 9_999L))
        assertNull(
            DownloadDetailPresenter.averageBytesPerSecond(
                completed.copy(completedAt = 1_000L, updatedAt = 1_000L),
                completedProgress,
                now = 5_000L,
            ),
        )

        val noStart = completed.copy(createdAt = 0L)
        assertNull(DownloadDetailPresenter.elapsedMillis(noStart, now = 9_999L))
        val backwards = downloading.copy(createdAt = 5_000L)
        assertNull(DownloadDetailPresenter.elapsedMillis(backwards, now = 3_000L))
    }
}
