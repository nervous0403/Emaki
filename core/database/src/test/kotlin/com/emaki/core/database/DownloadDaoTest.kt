package com.emaki.core.database

import android.app.Application
import android.database.sqlite.SQLiteConstraintException
import app.cash.turbine.test
import com.emaki.core.database.dao.DownloadPageUrlUpdate
import com.emaki.core.database.dao.DownloadTaskWrite
import com.emaki.core.database.dao.TaskProgress
import com.emaki.core.database.dao.TaskSortOrder
import com.emaki.core.database.dao.TaskStatusCount
import com.emaki.core.database.entity.DownloadLabelEntity
import com.emaki.core.database.entity.DownloadPageEntity
import com.emaki.core.database.entity.DownloadPageStatus
import com.emaki.core.database.entity.DownloadTaskEntity
import com.emaki.core.database.entity.DownloadTaskStatus
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [36])
class DownloadDaoTest {
    private lateinit var db: EmakiDatabase

    private val dao get() = db.downloadDao()

    @Before
    fun setUp() {
        db = DatabaseTestSupport.inMemory()
    }

    @After
    fun tearDown() {
        db.close()
    }

    private fun task(
        gid: Long = 100L,
        token: String = "tok",
        labelId: Long = DownloadLabelEntity.DEFAULT_ID,
        status: String = DownloadTaskStatus.QUEUED,
        sortOrder: Int = 0,
        createdAt: Long = 1_000L,
    ) = DownloadTaskEntity(
        gid = gid,
        token = token,
        title = "Gallery $gid",
        labelId = labelId,
        status = status,
        sortOrder = sortOrder,
        createdAt = createdAt,
        updatedAt = createdAt,
    )

    private fun pages(count: Int) = (0 until count).map {
        DownloadPageEntity(pageIndex = it, updatedAt = 10L)
    }

    @Test
    fun defaultLabelIsSeededOnCreate() = runBlocking {
        val labels = dao.getLabels()
        assertEquals(1, labels.size)
        val label = labels.single()
        assertEquals(DownloadLabelEntity.DEFAULT_ID, label.id)
        assertEquals(DownloadLabelEntity.DEFAULT_NAME, label.name)
        assertTrue(label.isDefault)
        assertEquals(0, label.sortOrder)
        assertEquals(labels, dao.observeLabels().first())
        val taskId = dao.enqueueTask(task(gid = 100L), pages(0))
        assertEquals(DownloadLabelEntity.DEFAULT_ID, dao.getTask(taskId)?.labelId)
    }

    @Test
    fun enqueueTaskIsTransactionalAndRejectsDuplicateGidToken() = runBlocking {
        val taskId = dao.enqueueTask(task(gid = 200L, token = "tok-a"), pages(3))
        assertTrue(taskId > 0)
        assertEquals(3, dao.countPages(taskId))
        assertEquals(listOf(0, 1, 2), dao.observePages(taskId).first().map { it.pageIndex })
        assertEquals(taskId, dao.findTask(200L, "tok-a")?.id)

        val duplicateId = dao.enqueueTask(task(gid = 200L, token = "tok-a"), pages(2))
        assertEquals(-1L, duplicateId)
        assertEquals(1, dao.observeTasks().first().size)
        assertEquals(3, dao.countPages(taskId))

        val otherTokenId = dao.enqueueTask(task(gid = 200L, token = "tok-b"), emptyList())
        assertTrue(otherTokenId > 0)
        assertEquals(2, dao.observeTasks().first().size)
    }

    @Test
    fun deletingTaskCascadesToItsPages() = runBlocking {
        val firstId = dao.enqueueTask(task(gid = 301L), pages(2))
        val secondId = dao.enqueueTask(task(gid = 302L), pages(3))

        assertEquals(1, dao.deleteTask(firstId))
        assertNull(dao.getTask(firstId))
        assertEquals(0, dao.countPages(firstId))
        assertEquals(3, dao.countPages(secondId))

        assertEquals(1, dao.deleteTasks(listOf(secondId)))
        assertEquals(0, dao.countPages(secondId))
        assertTrue(dao.observeTasks().first().isEmpty())
    }

    @Test
    fun deletingCustomLabelReassignsTasksToDefaultAndDefaultIsProtected() = runBlocking {
        val customId = dao.insertLabel(
            DownloadLabelEntity(name = "待读", sortOrder = 1, createdAt = 50L),
        )
        val taskId = dao.enqueueTask(task(gid = 401L, labelId = customId), pages(1))
        assertEquals(listOf(taskId), dao.observeTasksByLabel(customId).first().map { it.id })
        assertEquals(listOf(taskId), dao.observeTasksByStatus(DownloadTaskStatus.QUEUED).first().map { it.id })
        assertEquals(1, dao.renameLabel(customId, "待读（改名）"))
        assertEquals("待读（改名）", dao.getLabel(customId)?.name)

        assertTrue(dao.deleteLabel(customId))
        assertNull(dao.getLabel(customId))
        assertEquals(DownloadLabelEntity.DEFAULT_ID, dao.getTask(taskId)?.labelId)
        assertTrue(dao.observeTasksByLabel(customId).first().isEmpty())
        assertEquals(listOf(taskId), dao.observeTasksByLabel(DownloadLabelEntity.DEFAULT_ID).first().map { it.id })

        assertFalse(dao.deleteLabel(DownloadLabelEntity.DEFAULT_ID))
        assertNotNull(dao.getLabel(DownloadLabelEntity.DEFAULT_ID))
        assertEquals(1, dao.getLabels().size)
    }

    @Test
    fun foreignKeyRestrictsDeletingLabelStillReferencedByTasks() = runBlocking {
        val customId = dao.insertLabel(
            DownloadLabelEntity(name = "In use", sortOrder = 1, createdAt = 50L),
        )
        val taskId = dao.enqueueTask(task(gid = 402L, labelId = customId), pages(1))

        val blocked = runCatching {
            db.openHelper.writableDatabase.execSQL(
                "DELETE FROM download_labels WHERE id = $customId",
            )
        }.exceptionOrNull()
        assertTrue(
            "expected SQLiteConstraintException but was $blocked",
            blocked is SQLiteConstraintException,
        )
        assertNotNull(dao.getLabel(customId))

        assertEquals(1, dao.moveTasksToLabel(customId, DownloadLabelEntity.DEFAULT_ID))
        assertEquals(DownloadLabelEntity.DEFAULT_ID, dao.getTask(taskId)?.labelId)
        assertEquals(1, dao.deleteLabelRow(customId))
        assertNull(dao.getLabel(customId))
    }

    @Test
    fun duplicatePageIndexViolatesUniqueConstraint() = runBlocking {
        val taskId = dao.enqueueTask(task(gid = 403L), pages(1))
        val error = runCatching {
            dao.insertPages(listOf(DownloadPageEntity(taskId = taskId, pageIndex = 0, updatedAt = 99L)))
        }.exceptionOrNull()
        assertTrue(
            "expected SQLiteConstraintException but was $error",
            error is SQLiteConstraintException,
        )
        assertEquals(1, dao.countPages(taskId))
    }

    @Test
    fun progressIsAggregatedFromPageStates() = runBlocking {
        val taskId = dao.enqueueTask(task(gid = 404L), pages(4))
        dao.observeProgress(taskId).test {
            assertEquals(TaskProgress(totalPages = 4, donePages = 0, failedPages = 0, doneBytes = 0L), awaitItem())

            dao.updatePage(taskId, 0, DownloadPageStatus.DONE, "/tmp/0.jpg", 100L, null, 20L)
            assertEquals(TaskProgress(4, 1, 0, 100L), awaitItem())

            dao.updatePage(taskId, 1, DownloadPageStatus.DONE, "/tmp/1.jpg", 250L, null, 21L)
            assertEquals(TaskProgress(4, 2, 0, 350L), awaitItem())

            dao.updatePage(taskId, 2, DownloadPageStatus.FAILED, null, null, "timeout", 22L)
            assertEquals(TaskProgress(4, 2, 1, 350L), awaitItem())

            dao.updatePage(taskId, 2, DownloadPageStatus.DONE, "/tmp/2.jpg", 50L, null, 23L)
            assertEquals(TaskProgress(4, 3, 0, 400L), awaitItem())

            cancelAndIgnoreRemainingEvents()
        }
        val pages = dao.getPages(taskId)
        assertEquals(
            listOf(DownloadPageStatus.DONE, DownloadPageStatus.DONE, DownloadPageStatus.DONE, DownloadPageStatus.PENDING),
            pages.map { it.status },
        )
        assertEquals("/tmp/2.jpg", pages[2].filePath)
        assertNull(pages[2].errorMessage)
    }

    @Test
    fun nextTaskUsesQueueOrderAndSortOrderStaysDense() = runBlocking {
        assertNull(dao.maxSortOrder())
        assertNull(dao.nextTaskByStatus(DownloadTaskStatus.QUEUED))

        val lateId = dao.enqueueTask(task(gid = 501L, sortOrder = 2), pages(0))
        val earlyId = dao.enqueueTask(task(gid = 502L, sortOrder = 0), pages(0))
        val middleId = dao.enqueueTask(task(gid = 503L, sortOrder = 1, status = DownloadTaskStatus.PAUSED), pages(0))

        assertEquals(earlyId, dao.nextTaskByStatus(DownloadTaskStatus.QUEUED)?.id)
        assertEquals(middleId, dao.nextTaskByStatus(DownloadTaskStatus.PAUSED)?.id)
        assertEquals(2, dao.maxSortOrder())
        assertEquals(listOf(earlyId, middleId, lateId), dao.observeTasks().first().map { it.id })
    }

    @Test
    fun nextTaskBreaksSortOrderTiesByCreatedAtThenId() = runBlocking {
        val later = dao.enqueueTask(
            task(gid = 511L, token = "later", sortOrder = 0, createdAt = 200L),
            emptyList(),
        )
        val earliest = dao.enqueueTask(
            task(gid = 512L, token = "earliest", sortOrder = 0, createdAt = 100L),
            emptyList(),
        )
        val tie = dao.enqueueTask(
            task(gid = 513L, token = "tie", sortOrder = 0, createdAt = 100L),
            emptyList(),
        )

        assertEquals(earliest, dao.nextTaskByStatus(DownloadTaskStatus.QUEUED)?.id)
        assertEquals(listOf(earliest, tie, later), dao.observeTasks().first().map { it.id })
    }

    @Test
    fun nextTaskByStatusExcludingSkipsHeldTasksInQueueOrder() = runBlocking {
        val first = dao.enqueueTask(
            task(gid = 521L, token = "first", status = DownloadTaskStatus.QUEUED, sortOrder = 0, createdAt = 100L),
            emptyList(),
        )
        val held = dao.enqueueTask(
            task(gid = 522L, token = "held", status = DownloadTaskStatus.QUEUED, sortOrder = 1, createdAt = 100L),
            emptyList(),
        )
        val last = dao.enqueueTask(
            task(gid = 523L, token = "last", status = DownloadTaskStatus.QUEUED, sortOrder = 2, createdAt = 100L),
            emptyList(),
        )

        assertEquals(first, dao.nextTaskByStatusExcluding(DownloadTaskStatus.QUEUED, listOf(held))?.id)
        assertEquals(last, dao.nextTaskByStatusExcluding(DownloadTaskStatus.QUEUED, listOf(held, first))?.id)
        assertNull(dao.nextTaskByStatusExcluding(DownloadTaskStatus.QUEUED, listOf(first, held, last)))
        assertNull(dao.nextTaskByStatusExcluding(DownloadTaskStatus.DOWNLOADING, listOf(held)))
    }

    @Test
    fun observingTaskAndStatusCountsReflectsWrites() = runBlocking {
        dao.observeStatusCounts().test {
            assertEquals(emptyList<TaskStatusCount>(), awaitItem())

            val firstId = dao.enqueueTask(task(gid = 601L), pages(0))
            assertEquals(listOf(TaskStatusCount(DownloadTaskStatus.QUEUED, 1)), awaitItem())

            dao.enqueueTask(task(gid = 602L), pages(0))
            assertEquals(listOf(TaskStatusCount(DownloadTaskStatus.QUEUED, 2)), awaitItem())

            val first = dao.getTask(firstId)!!
            dao.updateTask(first.copy(status = DownloadTaskStatus.DOWNLOADING))
            assertEquals(
                setOf(
                    TaskStatusCount(DownloadTaskStatus.QUEUED, 1),
                    TaskStatusCount(DownloadTaskStatus.DOWNLOADING, 1),
                ),
                awaitItem().toSet(),
            )
            cancelAndIgnoreRemainingEvents()
        }

        val observedTaskId = dao.insertTask(task(gid = 603L))
        dao.observeTask(observedTaskId).test {
            val inserted = awaitItem()
            assertEquals(observedTaskId, inserted?.id)
            assertEquals(DownloadTaskStatus.QUEUED, inserted?.status)
            dao.updateTask(inserted!!.copy(status = DownloadTaskStatus.COMPLETED, completedAt = 9_000L))
            val updated = awaitItem()
            assertEquals(DownloadTaskStatus.COMPLETED, updated?.status)
            assertEquals(9_000L, updated?.completedAt)
            cancelAndIgnoreRemainingEvents()
        }
        assertEquals(DownloadLabelEntity.DEFAULT_ID, dao.getTask(observedTaskId)?.labelId)
    }

    @Test
    fun applyTaskWritesResetsPagesAccordingToFlags() = runBlocking {
        val taskId = dao.enqueueTask(
            task(gid = 701L, status = DownloadTaskStatus.DOWNLOADING),
            listOf(
                DownloadPageEntity(
                    pageIndex = 0,
                    filePath = "/0.jpg",
                    status = DownloadPageStatus.DONE,
                    sizeBytes = 10L,
                    updatedAt = 1L,
                ),
                DownloadPageEntity(
                    pageIndex = 1,
                    status = DownloadPageStatus.DOWNLOADING,
                    attemptCount = 2,
                    updatedAt = 1L,
                ),
                DownloadPageEntity(
                    pageIndex = 2,
                    status = DownloadPageStatus.FAILED,
                    errorMessage = "timeout",
                    attemptCount = 3,
                    updatedAt = 1L,
                ),
                DownloadPageEntity(pageIndex = 3, status = DownloadPageStatus.PENDING, updatedAt = 1L),
            ),
        )
        val downloading = dao.getTask(taskId)!!
        dao.applyTaskWrites(
            listOf(
                DownloadTaskWrite(
                    task = downloading.copy(status = DownloadTaskStatus.PAUSED, updatedAt = 200L),
                    resetInFlightPages = true,
                    pageUpdatedAt = 200L,
                ),
            ),
        )
        val pausedPages = dao.getPages(taskId)
        assertEquals(DownloadTaskStatus.PAUSED, dao.getTask(taskId)?.status)
        assertEquals(DownloadPageStatus.DONE, pausedPages[0].status)
        assertEquals("/0.jpg", pausedPages[0].filePath)
        assertEquals(DownloadPageStatus.PENDING, pausedPages[1].status)
        assertEquals(0, pausedPages[1].attemptCount)
        assertEquals(DownloadPageStatus.FAILED, pausedPages[2].status)
        assertEquals(3, pausedPages[2].attemptCount)

        val paused = dao.getTask(taskId)!!
        dao.applyTaskWrites(
            listOf(
                DownloadTaskWrite(
                    task = paused.copy(
                        status = DownloadTaskStatus.QUEUED,
                        retryCount = 1,
                        errorMessage = null,
                        updatedAt = 300L,
                    ),
                    resetFailedPages = true,
                    resetFailedPageAttempts = false,
                    pageUpdatedAt = 300L,
                ),
            ),
        )
        val autoRetried = dao.getPages(taskId)
        assertEquals(DownloadPageStatus.PENDING, autoRetried[2].status)
        assertEquals(3, autoRetried[2].attemptCount)
        assertNull(autoRetried[2].errorMessage)
        assertEquals(1, dao.getTask(taskId)?.retryCount)

        dao.applyTaskWrites(
            listOf(
                DownloadTaskWrite(
                    task = paused.copy(status = DownloadTaskStatus.CANCELED, updatedAt = 400L),
                    resetAllPages = true,
                    pageUpdatedAt = 400L,
                ),
            ),
        )
        val canceledPages = dao.getPages(taskId)
        assertEquals(listOf(DownloadPageStatus.PENDING, DownloadPageStatus.PENDING, DownloadPageStatus.PENDING, DownloadPageStatus.PENDING), canceledPages.map { it.status })
        assertTrue(canceledPages.all { it.filePath == null && it.sizeBytes == null && it.attemptCount == 0 })
    }

    @Test
    fun applyResolvedTaskUpdatesUrlsInsertsNewPagesAndDeletesOutOfRange() = runBlocking {
        val taskId = dao.enqueueTask(
            task(gid = 702L, status = DownloadTaskStatus.RESOLVING),
            listOf(
                DownloadPageEntity(pageIndex = 0, pageUrl = "old-0", updatedAt = 10L),
                DownloadPageEntity(pageIndex = 3, updatedAt = 10L),
            ),
        )
        val existing = dao.getPages(taskId)
        val resolving = dao.getTask(taskId)!!

        dao.applyResolvedTask(
            task = resolving.copy(
                status = DownloadTaskStatus.DOWNLOADING,
                pageCount = 3,
                updatedAt = 200L,
            ),
            newPages = listOf(
                DownloadPageEntity(taskId = taskId, pageIndex = 1, pageUrl = "page-1", imageUrl = "img-1", updatedAt = 200L),
                DownloadPageEntity(taskId = taskId, pageIndex = 2, pageUrl = "page-2", imageUrl = "img-2", updatedAt = 200L),
            ),
            pageUrlUpdates = listOf(
                DownloadPageUrlUpdate(taskId, pageIndex = 0, pageUrl = "new-0", imageUrl = "img-0", updatedAt = 200L),
            ),
            deletePageIds = listOf(existing[1].id),
        )

        val pages = dao.getPages(taskId)
        assertEquals(listOf(0, 1, 2), pages.map { it.pageIndex })
        assertEquals("new-0", pages[0].pageUrl)
        assertEquals("img-0", pages[0].imageUrl)
        assertEquals("page-1", pages[1].pageUrl)
        assertEquals("img-1", pages[1].imageUrl)
        assertEquals("page-2", pages[2].pageUrl)
        assertEquals(DownloadTaskStatus.DOWNLOADING, dao.getTask(taskId)?.status)
        assertEquals(3, dao.getTask(taskId)?.pageCount)
    }

    @Test
    fun applySortOrdersAndBatchMoveTasksToLabelPersist() = runBlocking {
        val first = dao.enqueueTask(task(gid = 801L, sortOrder = 0), emptyList())
        val second = dao.enqueueTask(
            task(gid = 802L, sortOrder = 1, status = DownloadTaskStatus.COMPLETED),
            emptyList(),
        )
        val third = dao.enqueueTask(task(gid = 803L, sortOrder = 2), emptyList())
        val customId = dao.insertLabel(
            DownloadLabelEntity(name = "待读", sortOrder = 1, createdAt = 50L),
        )

        dao.applySortOrders(
            listOf(
                TaskSortOrder(third, 0),
                TaskSortOrder(second, 1),
                TaskSortOrder(first, 2),
            ),
            updatedAt = 60L,
        )
        assertEquals(listOf(third, second, first), dao.getTasksInQueueOrder().map { it.id })

        assertEquals(2, dao.moveTasksToLabelByIds(listOf(first, third), customId, updatedAt = 70L))
        assertEquals(customId, dao.getTask(first)?.labelId)
        assertEquals(DownloadLabelEntity.DEFAULT_ID, dao.getTask(second)?.labelId)
        assertEquals(customId, dao.getTask(third)?.labelId)
        assertEquals(listOf(first, third), dao.observeTasksByLabel(customId).first().map { it.id }.sorted())
    }
}
