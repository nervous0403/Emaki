package com.emaki.domain.download

import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DownloadRulesTest {
    private fun task(
        id: Long,
        status: DownloadTaskStatus = DownloadTaskStatus.QUEUED,
    ) = DownloadTask(
        id = id,
        gid = id,
        token = "tok-$id",
        title = "Gallery $id",
        status = status,
    )

    private fun page(
        index: Int,
        status: DownloadPageStatus,
        sizeBytes: Long? = null,
        filePath: String? = null,
    ) = DownloadPage(
        id = index.toLong() + 1,
        taskId = 1L,
        pageIndex = index,
        status = status,
        sizeBytes = sizeBytes,
        filePath = filePath,
    )

    @Test
    fun progressAggregatesPageStatesAndBytes() {
        val pages = listOf(
            page(0, DownloadPageStatus.DONE, sizeBytes = 100L),
            page(1, DownloadPageStatus.DONE, sizeBytes = 250L),
            page(2, DownloadPageStatus.FAILED),
            page(3, DownloadPageStatus.DOWNLOADING),
            page(4, DownloadPageStatus.PENDING),
        )
        val progress = DownloadProgress.from(pageCount = 8, pages = pages)

        assertEquals(8, progress.totalPages)
        assertEquals(2, progress.donePages)
        assertEquals(1, progress.failedPages)
        assertEquals(1, progress.downloadingPages)
        assertEquals(1, progress.pendingPages)
        assertEquals(350L, progress.doneBytes)
        assertEquals(0.25f, progress.fraction, 0.0001f)
        assertFalse(progress.isComplete)
    }

    @Test
    fun progressIsCompleteOnlyWhenEveryExpectedPageIsDone() {
        val done = listOf(
            page(0, DownloadPageStatus.DONE, sizeBytes = 10L),
            page(1, DownloadPageStatus.DONE, sizeBytes = 20L),
        )
        val complete = DownloadProgress.from(pageCount = 2, pages = done)
        assertTrue(complete.isComplete)
        assertEquals(1f, complete.fraction, 0.0001f)
        assertEquals(30L, complete.doneBytes)

        assertFalse(DownloadProgress.from(pageCount = 3, pages = done).isComplete)
        assertFalse(
            DownloadProgress.from(
                pageCount = 2,
                pages = listOf(page(0, DownloadPageStatus.DONE), page(1, DownloadPageStatus.PENDING)),
            ).isComplete,
        )
        val inferredCount = DownloadProgress.from(pageCount = 0, pages = done)
        assertEquals(2, inferredCount.totalPages)
        assertTrue(inferredCount.isComplete)

        val empty = DownloadProgress.from(pageCount = 0, pages = emptyList())
        assertEquals(0, empty.totalPages)
        assertEquals(0f, empty.fraction, 0.0001f)
        assertFalse(empty.isComplete)
    }

    @Test
    fun labelRulesTrimValidateLengthAndProtectDefault() {
        assertEquals("待读", DownloadLabelRules.normalizeName("  待读  "))
        assertTrue(DownloadLabelRules.isValidName("  待读  "))
        assertTrue(DownloadLabelRules.isValidName("a".repeat(DownloadLabelRules.MAX_NAME_LENGTH)))
        assertFalse(DownloadLabelRules.isValidName("a".repeat(DownloadLabelRules.MAX_NAME_LENGTH + 1)))
        assertFalse(DownloadLabelRules.isValidName("   "))
        assertFalse(DownloadLabelRules.isValidName(""))

        val default = DownloadLabel(id = 1L, name = "默认", isDefault = true)
        val custom = DownloadLabel(id = 2L, name = "待读", isDefault = false)
        assertFalse(DownloadLabelRules.canDelete(default))
        assertFalse(DownloadLabelRules.canRename(default))
        assertTrue(DownloadLabelRules.canDelete(custom))
        assertTrue(DownloadLabelRules.canRename(custom))
    }

    @Test
    fun cleanupPolicyDeletesReferencedFilesForCancelAndDeleteOnly() {
        val pages = listOf(
            page(0, DownloadPageStatus.DONE, filePath = "/tmp/0.jpg"),
            page(1, DownloadPageStatus.DONE, filePath = "/tmp/0.jpg"),
            page(2, DownloadPageStatus.DONE, filePath = "/tmp/2.jpg"),
            page(3, DownloadPageStatus.PENDING, filePath = "  "),
            page(4, DownloadPageStatus.PENDING, filePath = null),
        )

        val cancel = DownloadCleanupPolicy.plan(DownloadCleanupScope.CANCEL, pages)
        assertEquals(listOf("/tmp/0.jpg", "/tmp/2.jpg"), cancel.deleteFiles)
        assertTrue(cancel.resetPages)
        assertFalse(cancel.deleteTaskRow)

        val delete = DownloadCleanupPolicy.plan(DownloadCleanupScope.DELETE, pages)
        assertEquals(listOf("/tmp/0.jpg", "/tmp/2.jpg"), delete.deleteFiles)
        assertFalse(delete.resetPages)
        assertTrue(delete.deleteTaskRow)
    }

    @Test
    fun reorderQueuedOnlyMovesQueuedTasksInsideTheirOwnSlots() {
        val current = listOf(
            task(1, DownloadTaskStatus.QUEUED),
            task(2, DownloadTaskStatus.COMPLETED),
            task(3, DownloadTaskStatus.QUEUED),
            task(4, DownloadTaskStatus.PAUSED),
            task(5, DownloadTaskStatus.QUEUED),
        )

        assertEquals(
            listOf(5L, 2L, 1L, 4L, 3L),
            DownloadQueueRules.reorderQueued(current, listOf(5L, 1L, 3L)),
        )
        // Unknown/duplicate ids and non-queued ids are ignored; missing queued tasks keep order.
        assertEquals(
            listOf(5L, 2L, 1L, 4L, 3L),
            DownloadQueueRules.reorderQueued(current, listOf(5L, 5L, 999L, 2L)),
        )
        assertEquals(
            listOf(1L, 2L, 3L, 4L, 5L),
            DownloadQueueRules.reorderQueued(current, emptyList()),
        )
        assertEquals(
            listOf(1L, 2L, 3L, 4L, 5L),
            DownloadQueueRules.reorderQueued(current, listOf(1L, 3L, 5L)),
        )
        assertEquals(
            listOf(1L, 2L, 3L, 4L, 5L),
            DownloadQueueRules.reorderQueued(current, listOf(2L, 4L)),
        )
    }

    @Test
    fun labelRulesReorderCustomLabelsAndKeepDefaultFirst() {
        val labels = listOf(
            DownloadLabel(id = 1L, name = "默认", isDefault = true),
            DownloadLabel(id = 2L, name = "画集", isDefault = false),
            DownloadLabel(id = 3L, name = "fav", isDefault = false),
            DownloadLabel(id = 4L, name = "待读", isDefault = false),
        )

        assertEquals(
            listOf(1L, 4L, 2L, 3L),
            DownloadLabelRules.reorderLabels(labels, listOf(4L, 2L, 3L)),
        )
        // The default label cannot be moved; unknown/duplicate ids are ignored and missing ones keep order.
        assertEquals(
            listOf(1L, 3L, 2L, 4L),
            DownloadLabelRules.reorderLabels(labels, listOf(1L, 3L, 3L, 99L)),
        )
        assertEquals(
            listOf(1L, 2L, 3L, 4L),
            DownloadLabelRules.reorderLabels(labels, emptyList()),
        )
        assertEquals(emptyList<Long>(), DownloadLabelRules.reorderLabels(emptyList(), listOf(1L)))
    }

    @Test
    fun taskTitleRulesTrimValidateAndBoundLength() {
        assertEquals("新的标题", DownloadTaskRules.normalizeTitle("  新的标题  "))
        assertTrue(DownloadTaskRules.isValidTitle("新的标题"))
        assertTrue(DownloadTaskRules.isValidTitle("a".repeat(DownloadTaskRules.MAX_TITLE_LENGTH)))
        assertFalse(DownloadTaskRules.isValidTitle("a".repeat(DownloadTaskRules.MAX_TITLE_LENGTH + 1)))
        assertFalse(DownloadTaskRules.isValidTitle("   "))
        assertFalse(DownloadTaskRules.isValidTitle(""))
    }

    @Test
    fun shuffledQueuedKeepsNonQueuedPositionsAndTaskSetDeterministic() {
        val current = listOf(
            task(10, DownloadTaskStatus.QUEUED),
            task(11, DownloadTaskStatus.FAILED),
            task(12, DownloadTaskStatus.QUEUED),
            task(13, DownloadTaskStatus.QUEUED),
        )
        val first = DownloadQueueRules.shuffledQueued(current, Random(7))
        val second = DownloadQueueRules.shuffledQueued(current, Random(7))

        assertEquals(first, second)
        assertEquals(setOf(10L, 11L, 12L, 13L), first.toSet())
        assertEquals(11L, first[1])
        assertEquals(emptyList<Long>(), DownloadQueueRules.reorderQueued(emptyList(), listOf(1L, 2L)))
    }
}
