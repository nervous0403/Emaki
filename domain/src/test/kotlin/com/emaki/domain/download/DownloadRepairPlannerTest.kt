package com.emaki.domain.download

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DownloadRepairPlannerTest {
    private val now = 5_000L

    private fun task(
        id: Long = 1L,
        status: DownloadTaskStatus = DownloadTaskStatus.QUEUED,
        pageCount: Int = 3,
        retryCount: Int = 0,
        errorMessage: String? = null,
        completedAt: Long? = null,
    ) = DownloadTask(
        id = id,
        gid = 100L + id,
        token = "tok-$id",
        title = "Gallery $id",
        status = status,
        pageCount = pageCount,
        retryCount = retryCount,
        errorMessage = errorMessage,
        createdAt = 100L,
        updatedAt = 100L,
        completedAt = completedAt,
    )

    private fun page(
        id: Long,
        taskId: Long = 1L,
        index: Int,
        status: DownloadPageStatus,
        filePath: String? = null,
        sizeBytes: Long? = null,
        errorMessage: String? = null,
        attemptCount: Int = 0,
    ) = DownloadPage(
        id = id,
        taskId = taskId,
        pageIndex = index,
        filePath = filePath,
        status = status,
        sizeBytes = sizeBytes,
        errorMessage = errorMessage,
        attemptCount = attemptCount,
        updatedAt = 100L,
    )

    private fun existing(vararg files: Pair<String, Long?>) : Map<String, DownloadFileFacts> =
        files.associate { (path, size) -> path to DownloadFileFacts(exists = true, sizeBytes = size) }

    @Test
    fun completedTaskWithMissingFileBecomesRetryableFailure() {
        val tasks = listOf(
            task(
                status = DownloadTaskStatus.COMPLETED,
                pageCount = 2,
                retryCount = 2,
                completedAt = 4_000L,
            ),
        )
        val pages = listOf(
            page(1, index = 0, status = DownloadPageStatus.DONE, filePath = "/files/0.jpg", sizeBytes = 100L),
            page(2, index = 1, status = DownloadPageStatus.DONE, filePath = "/files/1.jpg", sizeBytes = 200L),
        )

        val plan = DownloadRepairPlanner.plan(
            tasks = tasks,
            pages = pages,
            fileFacts = existing("/files/0.jpg" to 100L),
            now = now,
        )

        val taskRepair = plan.taskRepairs.single()
        assertEquals(1L, taskRepair.taskId)
        assertEquals(DownloadTaskStatus.FAILED, taskRepair.status)
        assertEquals(DownloadErrors.MISSING_FILES, taskRepair.errorMessage)
        assertEquals(0, taskRepair.retryCount)
        assertNull(taskRepair.completedAt)
        assertEquals(now, taskRepair.updatedAt)

        val pageRepair = plan.pageRepairs.single()
        assertEquals(2L, pageRepair.pageId)
        assertEquals(DownloadPageStatus.PENDING, pageRepair.status)
        assertNull(pageRepair.filePath)
        assertNull(pageRepair.sizeBytes)
        assertNull(pageRepair.errorMessage)
        assertEquals(0, pageRepair.attemptCount)
        assertEquals(now, pageRepair.updatedAt)

        assertEquals(1, plan.report.tasksCompletedToFailed)
        assertEquals(1, plan.report.pagesResetPending)
        assertEquals(0, plan.report.pagesCorrectedDone)
        assertTrue(plan.report.changed)
        assertTrue(plan.orphanPageIds.isEmpty())
    }

    @Test
    fun filesPresentWhilePagesIncompleteAreCorrectedAndCompleteTheTask() {
        val tasks = listOf(task(status = DownloadTaskStatus.DOWNLOADING, pageCount = 3, errorMessage = "stale"))
        val pages = listOf(
            page(1, index = 0, status = DownloadPageStatus.PENDING, filePath = "/files/0.jpg"),
            page(2, index = 1, status = DownloadPageStatus.FAILED, filePath = "/files/1.jpg", sizeBytes = 50L, errorMessage = "timeout"),
            page(3, index = 2, status = DownloadPageStatus.DOWNLOADING, filePath = "/files/2.jpg"),
        )

        val plan = DownloadRepairPlanner.plan(
            tasks = tasks,
            pages = pages,
            fileFacts = existing(
                "/files/0.jpg" to 111L,
                "/files/1.jpg" to 222L,
                "/files/2.jpg" to 333L,
            ),
            now = now,
        )

        assertEquals(3, plan.report.pagesCorrectedDone)
        assertEquals(1, plan.report.tasksCompleted)
        assertEquals(0, plan.report.tasksRequeued)
        assertTrue(plan.pageRepairs.all { it.status == DownloadPageStatus.DONE && it.errorMessage == null })
        assertEquals(
            listOf(111L, 222L, 333L),
            plan.pageRepairs.sortedBy { it.pageIndex }.map { it.sizeBytes },
        )

        val taskRepair = plan.taskRepairs.single()
        assertEquals(DownloadTaskStatus.COMPLETED, taskRepair.status)
        assertNull(taskRepair.errorMessage)
        assertEquals(0, taskRepair.retryCount)
        assertEquals(now, taskRepair.completedAt)
    }

    @Test
    fun missingDoneFilesAndInterruptedPagesResetAndRequeueTask() {
        val tasks = listOf(
            task(status = DownloadTaskStatus.DOWNLOADING, pageCount = 3, retryCount = 1),
        )
        val pages = listOf(
            page(1, index = 0, status = DownloadPageStatus.DONE, filePath = "/missing/0.jpg", sizeBytes = 40L),
            page(2, index = 1, status = DownloadPageStatus.DOWNLOADING, attemptCount = 2),
            page(3, index = 2, status = DownloadPageStatus.PENDING),
        )

        val plan = DownloadRepairPlanner.plan(
            tasks = tasks,
            pages = pages,
            fileFacts = emptyMap(),
            now = now,
        )

        assertEquals(2, plan.report.pagesResetPending)
        val repaired = plan.pageRepairs.associateBy { it.pageId }
        assertEquals(DownloadPageStatus.PENDING, repaired.getValue(1L).status)
        assertNull(repaired.getValue(1L).filePath)
        assertEquals(0, repaired.getValue(1L).attemptCount)
        assertEquals(DownloadPageStatus.PENDING, repaired.getValue(2L).status)
        assertEquals(0, repaired.getValue(2L).attemptCount)
        assertFalse(repaired.containsKey(3L))

        val taskRepair = plan.taskRepairs.single()
        assertEquals(DownloadTaskStatus.QUEUED, taskRepair.status)
        assertEquals(1, taskRepair.retryCount)
        assertNull(taskRepair.errorMessage)
        assertEquals(1, plan.report.tasksRequeued)
    }

    @Test
    fun orphanPagesAreExcludedAndReported() {
        val tasks = listOf(task(status = DownloadTaskStatus.QUEUED, pageCount = 2))
        val pages = listOf(
            page(1, index = 0, status = DownloadPageStatus.PENDING),
            page(2, index = 1, status = DownloadPageStatus.PENDING),
            page(3, taskId = 99L, index = 0, status = DownloadPageStatus.DONE, filePath = "/files/orphan.jpg"),
            page(4, taskId = 1L, index = 2, status = DownloadPageStatus.DONE, filePath = "/files/out-of-range.jpg"),
        )

        val plan = DownloadRepairPlanner.plan(
            tasks = tasks,
            pages = pages,
            fileFacts = existing("/files/orphan.jpg" to 10L, "/files/out-of-range.jpg" to 20L),
            now = now,
        )

        assertEquals(listOf(3L, 4L), plan.orphanPageIds)
        assertEquals(2, plan.report.orphanPagesDeleted)
        assertTrue(plan.taskRepairs.isEmpty())
        assertTrue(plan.pageRepairs.isEmpty())
        assertEquals(0, plan.report.pagesCorrectedDone)
    }

    @Test
    fun activeTaskWithAllPagesDoneIsPromotedToCompleted() {
        val tasks = listOf(
            task(id = 1L, status = DownloadTaskStatus.PAUSED, pageCount = 1, retryCount = 2),
            task(id = 2L, status = DownloadTaskStatus.FAILED, pageCount = 1, retryCount = 1, errorMessage = "boom"),
            task(id = 3L, status = DownloadTaskStatus.CANCELED, pageCount = 1),
        )
        val pages = listOf(
            page(1, taskId = 1L, index = 0, status = DownloadPageStatus.DONE, filePath = "/files/a.jpg", sizeBytes = 10L),
            page(2, taskId = 2L, index = 0, status = DownloadPageStatus.DONE, filePath = "/files/b.jpg", sizeBytes = 20L),
            page(3, taskId = 3L, index = 0, status = DownloadPageStatus.DONE, filePath = "/files/c-missing.jpg"),
        )

        val plan = DownloadRepairPlanner.plan(
            tasks = tasks,
            pages = pages,
            fileFacts = existing("/files/a.jpg" to 10L, "/files/b.jpg" to 20L),
            now = now,
        )

        assertEquals(2, plan.report.tasksCompleted)
        val repairs = plan.taskRepairs.associateBy { it.taskId }
        assertEquals(DownloadTaskStatus.COMPLETED, repairs.getValue(1L).status)
        assertNull(repairs.getValue(1L).errorMessage)
        assertEquals(0, repairs.getValue(1L).retryCount)
        assertEquals(now, repairs.getValue(1L).completedAt)
        assertEquals(DownloadTaskStatus.COMPLETED, repairs.getValue(2L).status)
        assertNull(repairs.getValue(2L).errorMessage)
        assertEquals(now, repairs.getValue(2L).completedAt)
        assertFalse(repairs.containsKey(3L))
        assertTrue(plan.pageRepairs.isEmpty())
    }

    @Test
    fun consistentStateProducesNoChangesAndInterruptedResolvingIsRequeued() {
        val completed = task(
            id = 1L,
            status = DownloadTaskStatus.COMPLETED,
            pageCount = 1,
            completedAt = 1_000L,
        )
        val queued = task(id = 2L, status = DownloadTaskStatus.QUEUED, pageCount = 2)
        val resolving = task(id = 3L, status = DownloadTaskStatus.RESOLVING, pageCount = 1, retryCount = 1)
        val pages = listOf(
            page(1, taskId = 1L, index = 0, status = DownloadPageStatus.DONE, filePath = "/files/1.jpg", sizeBytes = 10L),
            page(2, taskId = 2L, index = 0, status = DownloadPageStatus.DONE, filePath = "/files/2a.jpg", sizeBytes = 20L),
            page(3, taskId = 2L, index = 1, status = DownloadPageStatus.PENDING),
            page(4, taskId = 3L, index = 0, status = DownloadPageStatus.PENDING),
        )

        val consistentPlan = DownloadRepairPlanner.plan(
            tasks = listOf(completed, queued),
            pages = pages.take(3),
            fileFacts = existing("/files/1.jpg" to 10L, "/files/2a.jpg" to 20L),
            now = now,
        )
        assertFalse(consistentPlan.report.changed)
        assertTrue(consistentPlan.taskRepairs.isEmpty())
        assertTrue(consistentPlan.pageRepairs.isEmpty())
        assertTrue(consistentPlan.orphanPageIds.isEmpty())

        val resolvingPlan = DownloadRepairPlanner.plan(
            tasks = listOf(resolving),
            pages = listOf(pages.last()),
            fileFacts = emptyMap(),
            now = now,
        )
        val repair = resolvingPlan.taskRepairs.single()
        assertEquals(DownloadTaskStatus.QUEUED, repair.status)
        assertEquals(1, repair.retryCount)
        assertEquals(1, resolvingPlan.report.tasksRequeued)
        assertTrue(resolvingPlan.pageRepairs.isEmpty())
    }
}
