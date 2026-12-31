package com.emaki.data.repository

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.emaki.core.common.result.AppError
import com.emaki.core.common.result.AppResult
import com.emaki.core.database.EmakiDatabase
import com.emaki.core.database.entity.DownloadLabelEntity
import com.emaki.data.FakeClock
import com.emaki.data.failureOrThrow
import com.emaki.data.inMemoryDatabase
import com.emaki.data.successOrThrow
import com.emaki.domain.download.DownloadErrors
import com.emaki.domain.download.DownloadPageEvent
import com.emaki.domain.download.DownloadPageSpec
import com.emaki.domain.download.DownloadPageStatus
import com.emaki.domain.download.DownloadPageUpdate
import com.emaki.domain.download.DownloadRejectionReason
import com.emaki.domain.download.DownloadRejectionRecord
import com.emaki.domain.download.DownloadRejectionScope
import com.emaki.domain.download.DownloadRequest
import com.emaki.domain.download.DownloadTaskEvent
import com.emaki.domain.download.DownloadTaskStatus
import com.emaki.domain.download.DownloadTaskUpdate
import com.emaki.domain.gallery.GalleryCategory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@org.robolectric.annotation.ConscryptMode(org.robolectric.annotation.ConscryptMode.Mode.OFF)
@Config(application = Application::class, sdk = [36])
class DownloadRepositoryStateTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var db: EmakiDatabase
    private lateinit var clock: FakeClock
    private val rejections = mutableListOf<DownloadRejectionRecord>()
    private val cleanedFiles = mutableListOf<List<String>>()
    private lateinit var repository: DownloadRepositoryImpl

    @Before
    fun setUp() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        db = inMemoryDatabase(app)
        clock = FakeClock()
        db.downloadDao().insertLabel(
            DownloadLabelEntity(
                id = DownloadLabelEntity.DEFAULT_ID,
                name = DownloadLabelEntity.DEFAULT_NAME,
                isDefault = true,
                sortOrder = 0,
                createdAt = 0L,
            ),
        )
        repository = DownloadRepositoryImpl(
            downloadDao = db.downloadDao(),
            clock = clock,
            fileCleaner = com.emaki.domain.download.DownloadFileCleaner { paths ->
                cleanedFiles += paths
                paths.forEach { File(it).delete() }
            },
            rejectionRecorder = { rejections += it },
            ioDispatcher = Dispatchers.Unconfined,
        )
    }

    @After
    fun tearDown() {
        db.close()
    }

    private suspend fun enqueue(
        gid: Long,
        pageCount: Int = 2,
        labelId: Long = DownloadLabelEntity.DEFAULT_ID,
    ): Long = repository.enqueue(
        DownloadRequest(
            gid = gid,
            token = "tok-$gid",
            title = "Gallery $gid",
            category = GalleryCategory.MANGA,
            pageCount = pageCount,
            labelId = labelId,
        ),
    ).successOrThrow().taskId

    private suspend fun resolve(gid: Long, pageCount: Int = 2): Long {
        val id = enqueue(gid, pageCount)
        val start = repository.transitionTask(id, DownloadTaskEvent.Start).successOrThrow()
        assertTrue(start is DownloadTaskUpdate.Applied)
        val specs = (0 until pageCount).map { index ->
            DownloadPageSpec(
                pageIndex = index,
                pageUrl = "https://e-hentai.org/s/$gid/$index",
                imageUrl = "https://img.example/$gid/$index.jpg",
            )
        }
        val resolved = repository.resolveTaskPages(id, specs).successOrThrow()
        assertTrue(resolved is DownloadTaskUpdate.Applied)
        return id
    }

    private fun AppResult<DownloadTaskUpdate>.applied(): DownloadTaskUpdate.Applied =
        successOrThrow() as DownloadTaskUpdate.Applied

    private fun AppResult<DownloadTaskUpdate>.rejected(): DownloadTaskUpdate.Rejected =
        successOrThrow() as DownloadTaskUpdate.Rejected

    private fun AppResult<DownloadPageUpdate>.applied(): DownloadPageUpdate.Applied =
        successOrThrow() as DownloadPageUpdate.Applied

    private fun AppResult<DownloadPageUpdate>.rejected(): DownloadPageUpdate.Rejected =
        successOrThrow() as DownloadPageUpdate.Rejected

    @Test
    fun taskLifecyclePersistsAndIllegalTransitionsAreRejectedAndRecorded() = runBlocking {
        val id = enqueue(gid = 101L, pageCount = 2)
        val queued = repository.getTask(id).successOrThrow()!!
        assertEquals(DownloadTaskStatus.QUEUED, queued.status)
        assertEquals(0, queued.retryCount)
        assertEquals(id, repository.nextTask().successOrThrow()?.id)

        val resolving = repository.transitionTask(id, DownloadTaskEvent.Start).applied()
        assertEquals(DownloadTaskStatus.RESOLVING, resolving.task.status)
        assertNull(resolving.task.errorMessage)

        val resolved = repository.resolveTaskPages(
            id,
            listOf(
                DownloadPageSpec(0, "https://e-hentai.org/s/101/0", "https://img.example/101/0.jpg"),
                DownloadPageSpec(1, "https://e-hentai.org/s/101/1", "https://img.example/101/1.jpg"),
            ),
        ).applied()
        assertEquals(DownloadTaskStatus.DOWNLOADING, resolved.task.status)
        val pages = repository.getPages(id).successOrThrow()
        assertEquals(2, pages.size)
        assertEquals(DownloadPageStatus.PENDING, pages[0].status)
        assertEquals("https://img.example/101/0.jpg", pages[0].imageUrl)
        assertNull(repository.nextTask().successOrThrow())

        val illegal = repository.transitionTask(id, DownloadTaskEvent.Start).rejected()
        assertEquals(DownloadRejectionReason.ILLEGAL_TRANSITION, illegal.rejection.reason)
        assertEquals(DownloadTaskStatus.DOWNLOADING, illegal.rejection.from)
        assertEquals(DownloadTaskStatus.DOWNLOADING, repository.getTask(id).successOrThrow()!!.status)
        val record = rejections.single()
        assertEquals(DownloadRejectionScope.TASK, record.scope)
        assertEquals(id, record.taskId)
        assertEquals("Start", record.event)
        assertEquals(DownloadRejectionReason.ILLEGAL_TRANSITION, record.reason)

        val paused = repository.transitionTask(id, DownloadTaskEvent.Pause).applied()
        assertEquals(DownloadTaskStatus.PAUSED, paused.task.status)
        val resumed = repository.transitionTask(id, DownloadTaskEvent.Resume).applied()
        assertEquals(DownloadTaskStatus.DOWNLOADING, resumed.task.status)
        assertEquals(DownloadTaskStatus.DOWNLOADING, repository.getTask(id).successOrThrow()!!.status)
    }

    @Test
    fun nextRunnableTaskPrefersInFlightTaskExcludesHeldIdsAndKeepsQueueOrder() = runBlocking {
        val firstQueued = enqueue(gid = 301L, pageCount = 1)
        val inFlight = resolve(gid = 302L, pageCount = 1)
        val secondQueued = enqueue(gid = 303L, pageCount = 1)

        assertEquals(inFlight, repository.nextRunnableTask().successOrThrow()?.id)
        assertEquals(inFlight, repository.nextRunnableTask(setOf(secondQueued)).successOrThrow()?.id)
        assertEquals(firstQueued, repository.nextRunnableTask(setOf(inFlight)).successOrThrow()?.id)
        assertEquals(
            secondQueued,
            repository.nextRunnableTask(setOf(firstQueued, inFlight)).successOrThrow()?.id,
        )
        assertNull(repository.nextRunnableTask(setOf(firstQueued, inFlight, secondQueued)).successOrThrow())
    }

    @Test
    fun pauseAndResumeResetInFlightPagesAndKeepCompletedPages() = runBlocking {
        val id = resolve(gid = 102L, pageCount = 3)
        val started0 = repository.startPage(id, 0).applied()
        assertEquals(1, started0.page.attemptCount)
        val done0 = repository.completePage(id, 0, "/tmp/0.jpg", 100L).applied()
        assertEquals(DownloadPageStatus.DONE, done0.page.status)
        assertFalse(done0.taskCompleted)
        repository.startPage(id, 1).applied()

        val paused = repository.transitionTask(id, DownloadTaskEvent.Pause).applied()
        assertEquals(DownloadTaskStatus.PAUSED, paused.task.status)
        val pages = repository.getPages(id).successOrThrow()
        assertEquals(DownloadPageStatus.DONE, pages[0].status)
        assertEquals("/tmp/0.jpg", pages[0].filePath)
        assertEquals(DownloadPageStatus.PENDING, pages[1].status)
        assertEquals(0, pages[1].attemptCount)
        assertNull(pages[1].errorMessage)
        assertTrue(cleanedFiles.isEmpty())

        val blocked = repository.startPage(id, 1).rejected()
        assertEquals(DownloadRejectionReason.ILLEGAL_TRANSITION, blocked.rejection.reason)
        assertEquals(DownloadPageEvent.Start, blocked.rejection.event)
        assertTrue(blocked.rejection.detail.contains("task_not_downloading"))
        assertEquals(DownloadRejectionScope.PAGE, rejections.last().scope)
        assertEquals(1, rejections.last().pageIndex)
        assertEquals(DownloadPageStatus.PENDING, repository.getPages(id).successOrThrow()[1].status)

        val resumed = repository.transitionTask(id, DownloadTaskEvent.Resume).applied()
        assertEquals(DownloadTaskStatus.DOWNLOADING, resumed.task.status)
        val restarted = repository.startPage(id, 1).applied()
        assertEquals(DownloadPageStatus.DOWNLOADING, restarted.page.status)
        assertEquals(1, restarted.page.attemptCount)
    }

    @Test
    fun completingLastPageAutoCompletesTaskAndSurfacesProgress() = runBlocking {
        val id = resolve(gid = 103L, pageCount = 2)
        repository.startPage(id, 0).applied()
        val first = repository.completePage(id, 0, "/tmp/a.jpg", 40L).applied()
        assertFalse(first.taskCompleted)
        assertEquals(DownloadTaskStatus.DOWNLOADING, first.task.status)

        val partial = repository.observeProgress(id).first()
        assertEquals(2, partial.totalPages)
        assertEquals(1, partial.donePages)
        assertEquals(40L, partial.doneBytes)
        assertFalse(partial.isComplete)

        val rejectedStart = repository.startPage(id, 0).rejected()
        assertEquals(DownloadRejectionReason.ILLEGAL_TRANSITION, rejectedStart.rejection.reason)

        clock.advanceBy(500L)
        repository.startPage(id, 1).applied()
        val completed = repository.completePage(id, 1, "/tmp/b.jpg", 60L).applied()
        assertTrue(completed.taskCompleted)
        assertEquals(DownloadTaskStatus.COMPLETED, completed.task.status)
        assertEquals(clock.nowMillis, completed.task.completedAt)
        assertNull(completed.task.errorMessage)

        val progress = repository.observeProgress(id).first()
        assertTrue(progress.isComplete)
        assertEquals(2, progress.donePages)
        assertEquals(100L, progress.doneBytes)
        assertEquals(mapOf(DownloadTaskStatus.COMPLETED to 1), repository.observeStatusCounts().first())
    }

    @Test
    fun autoRetryStopsAtLimitAndManualRetryResetsCountersAndAttempts() = runBlocking {
        val id = resolve(gid = 104L, pageCount = 1)
        repository.startPage(id, 0).applied()
        repository.failPage(id, 0, "timeout").applied()
        val failed = repository.transitionTask(id, DownloadTaskEvent.Fail("network down")).applied()
        assertEquals(DownloadTaskStatus.FAILED, failed.task.status)
        assertEquals("network down", failed.task.errorMessage)

        val spec = listOf(DownloadPageSpec(0, "https://e-hentai.org/s/104/0", "https://img.example/104/0.jpg"))
        for (round in 1..3) {
            val retried = repository.transitionTask(id, DownloadTaskEvent.AutoRetry).applied()
            assertEquals(DownloadTaskStatus.QUEUED, retried.task.status)
            assertEquals(round, retried.task.retryCount)
            assertNull(retried.task.errorMessage)
            val pageAfterRetry = repository.getPages(id).successOrThrow().single()
            assertEquals(DownloadPageStatus.PENDING, pageAfterRetry.status)
            assertEquals(round, pageAfterRetry.attemptCount)

            repository.transitionTask(id, DownloadTaskEvent.Start).applied()
            repository.resolveTaskPages(id, spec).applied()
            if (round < 3) {
                val started = repository.startPage(id, 0).applied()
                assertEquals(round + 1, started.page.attemptCount)
                repository.failPage(id, 0, "timeout").applied()
            } else {
                val limit = repository.startPage(id, 0).rejected()
                assertEquals(DownloadRejectionReason.RETRY_LIMIT_REACHED, limit.rejection.reason)
            }
            repository.transitionTask(id, DownloadTaskEvent.Fail("network down")).applied()
        }

        val limit = repository.transitionTask(id, DownloadTaskEvent.AutoRetry).rejected()
        assertEquals(DownloadRejectionReason.RETRY_LIMIT_REACHED, limit.rejection.reason)
        val stuck = repository.getTask(id).successOrThrow()!!
        assertEquals(DownloadTaskStatus.FAILED, stuck.status)
        assertEquals(3, stuck.retryCount)
        assertTrue(rejections.any { it.scope == DownloadRejectionScope.PAGE && it.reason == DownloadRejectionReason.RETRY_LIMIT_REACHED })
        assertTrue(rejections.any { it.scope == DownloadRejectionScope.TASK && it.event == "AutoRetry" && it.reason == DownloadRejectionReason.RETRY_LIMIT_REACHED })

        val manual = repository.transitionTask(id, DownloadTaskEvent.Retry).applied()
        assertEquals(DownloadTaskStatus.QUEUED, manual.task.status)
        assertEquals(0, manual.task.retryCount)
        assertNull(manual.task.errorMessage)
        val resetPage = repository.getPages(id).successOrThrow().single()
        assertEquals(DownloadPageStatus.PENDING, resetPage.status)
        assertEquals(0, resetPage.attemptCount)

        repository.transitionTask(id, DownloadTaskEvent.Start).applied()
        repository.resolveTaskPages(id, spec).applied()
        val restarted = repository.startPage(id, 0).applied()
        assertEquals(1, restarted.page.attemptCount)
    }

    @Test
    fun cancelAndDeleteCleanReferencedFilesAndRows() = runBlocking {
        val id = resolve(gid = 105L, pageCount = 2)
        val file0 = tempFolder.newFile("page0.jpg").apply { writeBytes(ByteArray(64)) }
        repository.startPage(id, 0).applied()
        repository.completePage(id, 0, file0.absolutePath, 64L).applied()
        assertTrue(file0.exists())

        val canceled = repository.transitionTask(id, DownloadTaskEvent.Cancel).applied()
        assertEquals(DownloadTaskStatus.CANCELED, canceled.task.status)
        assertNull(canceled.task.errorMessage)
        assertFalse(file0.exists())
        assertTrue(cleanedFiles.flatten().contains(file0.absolutePath))
        val pages = repository.getPages(id).successOrThrow()
        assertTrue(pages.all { it.status == DownloadPageStatus.PENDING })
        assertTrue(pages.all { it.filePath == null && it.sizeBytes == null && it.attemptCount == 0 })
        assertNotNull(repository.getTask(id).successOrThrow())

        val second = resolve(gid = 106L, pageCount = 1)
        val file1 = tempFolder.newFile("page1.jpg").apply { writeBytes(ByteArray(32)) }
        repository.startPage(second, 0).applied()
        repository.completePage(second, 0, file1.absolutePath, 32L).applied()
        val deleted = repository.deleteTasks(listOf(second, 9_999L)).successOrThrow()
        assertEquals(listOf(second), deleted.deletedTaskIds)
        assertEquals(listOf(file1.absolutePath), deleted.deletedFiles)
        assertFalse(file1.exists())
        assertNull(repository.getTask(second).successOrThrow())
        assertEquals(0, db.downloadDao().countPages(second))

        val deletedCanceled = repository.deleteTasks(listOf(id)).successOrThrow()
        assertEquals(listOf(id), deletedCanceled.deletedTaskIds)
        assertNull(repository.getTask(id).successOrThrow())
    }


    @Test
    fun setTaskLabelsPersistsMultipleLabelsAndDeleteLabelCleansAssignments() = runBlocking {
        val customId = db.downloadDao().insertLabel(
            DownloadLabelEntity(name = "待读", sortOrder = 1, createdAt = 1L),
        )
        val secondId = db.downloadDao().insertLabel(
            DownloadLabelEntity(name = "画集", sortOrder = 2, createdAt = 2L),
        )
        val id = enqueue(gid = 301L, pageCount = 1)
        val updated = repository.setTaskLabels(
            id,
            setOf(DownloadLabelEntity.DEFAULT_ID, customId, secondId),
        ).successOrThrow()
        assertEquals(setOf(DownloadLabelEntity.DEFAULT_ID, customId, secondId), updated.labelIds)
        assertEquals(
            setOf(DownloadLabelEntity.DEFAULT_ID, customId, secondId),
            repository.getTask(id).successOrThrow()!!.labelIds,
        )

        assertTrue(repository.deleteLabel(customId).successOrThrow())
        val afterDelete = repository.getTask(id).successOrThrow()!!
        assertEquals(setOf(DownloadLabelEntity.DEFAULT_ID, secondId), afterDelete.labelIds)
        assertEquals(DownloadLabelEntity.DEFAULT_ID, afterDelete.labelId)
    }

    @Test
    fun batchTransitionsReorderLabelMoveAndLabelDeletionWork() = runBlocking {
        val customId = db.downloadDao().insertLabel(
            DownloadLabelEntity(name = "待读", sortOrder = 1, createdAt = 1L),
        )
        val a = enqueue(gid = 201L, pageCount = 1)
        val b = enqueue(gid = 202L, pageCount = 1)
        val c = enqueue(gid = 203L, pageCount = 1)
        val d = enqueue(gid = 204L, pageCount = 1)

        val newOrder = repository.reorderQueuedTasks(listOf(d, b)).successOrThrow()
        assertEquals(listOf(d, b, a, c), newOrder)
        assertEquals(listOf(d, b, a, c), db.downloadDao().observeTasks().first().map { it.id })
        assertEquals(d, repository.nextTask().successOrThrow()?.id)

        assertEquals(2, repository.moveTasksToLabel(listOf(a, c), customId).successOrThrow())
        assertEquals(customId, repository.getTask(a).successOrThrow()!!.labelId)
        assertEquals(customId, repository.getTask(c).successOrThrow()!!.labelId)
        assertEquals(DownloadLabelEntity.DEFAULT_ID, repository.getTask(b).successOrThrow()!!.labelId)
        assertTrue(repository.moveTasksToLabel(listOf(b), 9_999L).failureOrThrow() is AppError.Storage)

        assertTrue(repository.deleteLabel(customId).successOrThrow())
        assertEquals(DownloadLabelEntity.DEFAULT_ID, repository.getTask(a).successOrThrow()!!.labelId)
        assertEquals(DownloadLabelEntity.DEFAULT_ID, repository.getTask(c).successOrThrow()!!.labelId)
        assertFalse(repository.deleteLabel(DownloadLabelEntity.DEFAULT_ID).successOrThrow())
        assertNotNull(db.downloadDao().getLabel(DownloadLabelEntity.DEFAULT_ID))

        repository.transitionTask(a, DownloadTaskEvent.Start).applied()
        repository.resolveTaskPages(
            a,
            listOf(DownloadPageSpec(0, "https://e-hentai.org/s/201/0", "https://img.example/201/0.jpg")),
        ).applied()
        val batch = repository.transitionTasks(listOf(a, b, c), DownloadTaskEvent.Pause).successOrThrow()
        assertEquals(3, batch.size)
        assertTrue(batch[0] is DownloadTaskUpdate.Applied)
        assertEquals(DownloadTaskStatus.PAUSED, (batch[0] as DownloadTaskUpdate.Applied).task.status)
        assertTrue(batch[1] is DownloadTaskUpdate.Rejected)
        assertTrue(batch[2] is DownloadTaskUpdate.Rejected)
        assertEquals(DownloadTaskStatus.PAUSED, repository.getTask(a).successOrThrow()!!.status)
        assertEquals(DownloadTaskStatus.QUEUED, repository.getTask(b).successOrThrow()!!.status)
        assertEquals(DownloadTaskStatus.QUEUED, repository.getTask(c).successOrThrow()!!.status)
        assertEquals(2, rejections.count { it.scope == DownloadRejectionScope.TASK && it.event == "Pause" })

        val canceled = repository.transitionTasks(listOf(a, b), DownloadTaskEvent.Cancel).successOrThrow()
        assertTrue(canceled.all { it is DownloadTaskUpdate.Applied && it.task.status == DownloadTaskStatus.CANCELED })
        assertEquals(DownloadTaskStatus.CANCELED, repository.getTask(a).successOrThrow()!!.status)
        assertEquals(DownloadTaskStatus.CANCELED, repository.getTask(b).successOrThrow()!!.status)

        val deleted = repository.deleteTasks(listOf(a, b)).successOrThrow()
        assertEquals(listOf(a, b), deleted.deletedTaskIds)
        assertNull(repository.getTask(a).successOrThrow())
        assertNull(repository.getTask(b).successOrThrow())
        assertEquals(listOf(d, c), repository.observeTasks().first().map { it.id })
        assertTrue(repository.deleteTasks(emptyList()).successOrThrow().deletedTaskIds.isEmpty())
    }

    @Test
    fun labelCrudTaskRenameAndProgressAggregationWork() = runBlocking {
        val first = repository.enqueue(
            DownloadRequest(
                gid = 301L,
                token = "tok-301",
                title = "Original title",
                pageCount = 2,
            ),
        ).successOrThrow().taskId
        val second = enqueue(gid = 302L, pageCount = 1)

        val collection = repository.createLabel("  画集  ").successOrThrow()
        assertEquals("画集", collection.name)
        assertFalse(collection.isDefault)
        val duplicate = repository.createLabel("画集").failureOrThrow()
        assertTrue(duplicate is AppError.Storage && duplicate.detail == DownloadErrors.LABEL_DUPLICATE)
        val invalid = repository.createLabel("   ").failureOrThrow()
        assertTrue(invalid is AppError.Storage && invalid.detail == DownloadErrors.LABEL_INVALID_NAME)

        val favorite = repository.createLabel("fav").successOrThrow()
        val pending = repository.createLabel("待读").successOrThrow()
        val protectedRename = repository.renameLabel(DownloadLabelEntity.DEFAULT_ID, "改名").failureOrThrow()
        assertTrue(protectedRename is AppError.Storage && protectedRename.detail == DownloadErrors.LABEL_PROTECTED)
        val renamed = repository.renameLabel(favorite.id, "收藏夹").successOrThrow()
        assertEquals("收藏夹", renamed.name)
        val duplicateRename = repository.renameLabel(pending.id, "收藏夹").failureOrThrow()
        assertTrue(duplicateRename is AppError.Storage && duplicateRename.detail == DownloadErrors.LABEL_DUPLICATE)
        val missingRename = repository.renameLabel(9_999L, "不存在").failureOrThrow()
        assertTrue(missingRename is AppError.Storage && missingRename.detail == DownloadErrors.LABEL_MISSING)

        val order = repository.reorderLabels(listOf(pending.id, favorite.id, DownloadLabelEntity.DEFAULT_ID)).successOrThrow()
        assertEquals(listOf(DownloadLabelEntity.DEFAULT_ID, pending.id, favorite.id, collection.id), order)
        assertEquals(
            listOf("默认", "待读", "收藏夹", "画集"),
            repository.observeLabels().first().map { it.name },
        )

        assertEquals(1, repository.moveTasksToLabel(listOf(first), collection.id).successOrThrow())
        assertEquals(collection.id, repository.getTask(first).successOrThrow()!!.labelId)
        assertTrue(repository.deleteLabel(collection.id).successOrThrow())
        assertEquals(DownloadLabelEntity.DEFAULT_ID, repository.getTask(first).successOrThrow()!!.labelId)

        val blankTitle = repository.renameTask(first, "   ").failureOrThrow()
        assertTrue(blankTitle is AppError.Storage && blankTitle.detail == DownloadErrors.TASK_INVALID_TITLE)
        val missingTask = repository.renameTask(9_999L, "标题").failureOrThrow()
        assertTrue(missingTask is AppError.Storage && missingTask.detail == DownloadErrors.TASK_MISSING)
        clock.advanceBy(250L)
        val renamedTask = repository.renameTask(first, "  新的标题  ").successOrThrow()
        assertEquals("新的标题", renamedTask.title)
        assertEquals(clock.nowMillis, renamedTask.updatedAt)
        assertEquals("新的标题", db.downloadDao().getTask(first)!!.title)

        repository.transitionTask(first, DownloadTaskEvent.Start).applied()
        repository.resolveTaskPages(
            first,
            listOf(
                DownloadPageSpec(0, "https://e-hentai.org/s/301/0", "https://img.example/301/0.jpg"),
                DownloadPageSpec(1, "https://e-hentai.org/s/301/1", "https://img.example/301/1.jpg"),
            ),
        ).applied()
        repository.startPage(first, 0).applied()
        repository.completePage(first, 0, "/tmp/301-0.jpg", 128L).applied()
        repository.startPage(first, 1).applied()
        repository.failPage(first, 1, "timeout").applied()

        val progress = repository.observeTaskProgress().first()[first]!!
        assertEquals(2, progress.totalPages)
        assertEquals(1, progress.donePages)
        assertEquals(1, progress.failedPages)
        assertEquals(128L, progress.doneBytes)
        assertEquals(0.5f, progress.fraction, 0.0001f)
        val secondProgress = repository.observeTaskProgress().first()[second]!!
        assertEquals(1, secondProgress.totalPages)
        assertEquals(0, secondProgress.donePages)
        assertEquals(0L, secondProgress.doneBytes)
    }

    @Test
    fun taskNotFoundMapsToStorageFailure() = runBlocking {
        assertTrue(
            repository.transitionTask(4_242L, DownloadTaskEvent.Pause).failureOrThrow() is AppError.Storage,
        )
        assertTrue(repository.getTask(4_242L).successOrThrow() == null)
        assertTrue(repository.reorderQueuedTasks(listOf(1L)).successOrThrow().isEmpty())
    }
}
