package com.emaki.data.repository

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.emaki.core.common.result.AppError
import com.emaki.core.database.EmakiDatabase
import com.emaki.core.database.entity.DownloadLabelEntity
import com.emaki.core.database.entity.DownloadPageEntity
import com.emaki.core.database.entity.DownloadPageStatus
import com.emaki.core.database.entity.DownloadTaskEntity
import com.emaki.core.database.entity.DownloadTaskStatus
import com.emaki.data.FakeClock
import com.emaki.data.failureOrThrow
import com.emaki.data.inMemoryDatabase
import com.emaki.data.successOrThrow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@org.robolectric.annotation.ConscryptMode(org.robolectric.annotation.ConscryptMode.Mode.OFF)
@Config(application = Application::class, sdk = [36])
class DownloadRepositoryRepairTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var db: EmakiDatabase
    private lateinit var clock: FakeClock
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
            ioDispatcher = Dispatchers.Unconfined,
        )
    }

    @After
    fun tearDown() {
        db.close()
    }

    private suspend fun insertTask(
        gid: Long,
        status: String,
        pageCount: Int,
        retryCount: Int = 0,
        errorMessage: String? = null,
        completedAt: Long? = null,
        pages: List<DownloadPageEntity> = emptyList(),
    ): Long {
        val now = clock.nowMillis
        return db.downloadDao().enqueueTask(
            DownloadTaskEntity(
                gid = gid,
                token = "tok-$gid",
                title = "Gallery $gid",
                category = "MANGA",
                pageCount = pageCount,
                status = status,
                retryCount = retryCount,
                errorMessage = errorMessage,
                completedAt = completedAt,
                createdAt = now,
                updatedAt = now,
            ),
            pages,
        )
    }

    private fun file(name: String, bytes: Int): String {
        val file = tempFolder.newFile(name)
        file.writeBytes(ByteArray(bytes))
        return file.absolutePath
    }

    @Test
    fun completedTaskWithMissingFileBecomesRetryableFailureAndRepairIsIdempotent() = runBlocking {
        val existing = file("page0.jpg", 10)
        val missing = tempFolder.root.resolve("missing-page.jpg").absolutePath
        val taskId = insertTask(
            gid = 301L,
            status = DownloadTaskStatus.COMPLETED,
            pageCount = 2,
            retryCount = 2,
            completedAt = 4_000L,
            pages = listOf(
                DownloadPageEntity(
                    pageIndex = 0,
                    filePath = existing,
                    status = DownloadPageStatus.DONE,
                    sizeBytes = 10L,
                    updatedAt = 1L,
                ),
                DownloadPageEntity(
                    pageIndex = 1,
                    filePath = missing,
                    status = DownloadPageStatus.DONE,
                    sizeBytes = 20L,
                    updatedAt = 1L,
                ),
            ),
        )

        val report = repository.repairOnStartup().successOrThrow()
        assertEquals(1, report.tasksCompletedToFailed)
        assertEquals(1, report.pagesResetPending)
        assertTrue(report.changed)

        val task = repository.getTask(taskId).successOrThrow()!!
        assertEquals(com.emaki.domain.download.DownloadTaskStatus.FAILED, task.status)
        assertEquals("missing_files", task.errorMessage)
        assertEquals(0, task.retryCount)
        assertNull(task.completedAt)
        assertEquals(clock.nowMillis, task.updatedAt)
        val pages = repository.getPages(taskId).successOrThrow().associateBy { it.pageIndex }
        assertEquals(com.emaki.domain.download.DownloadPageStatus.DONE, pages.getValue(0).status)
        assertEquals(existing, pages.getValue(0).filePath)
        assertEquals(com.emaki.domain.download.DownloadPageStatus.PENDING, pages.getValue(1).status)
        assertNull(pages.getValue(1).filePath)
        assertNull(pages.getValue(1).sizeBytes)
        assertEquals(0, pages.getValue(1).attemptCount)

        clock.advanceBy(1_000L)
        val second = repository.repairOnStartup().successOrThrow()
        assertFalse(second.changed)
        assertEquals(clock.nowMillis - 1_000L, repository.getTask(taskId).successOrThrow()!!.updatedAt)
    }

    @Test
    fun existingFilesCorrectIncompletePagesAndCompleteTheTask() = runBlocking {
        val file0 = file("page0.jpg", 100)
        val file1 = file("page1.jpg", 200)
        val taskId = insertTask(
            gid = 302L,
            status = DownloadTaskStatus.DOWNLOADING,
            pageCount = 2,
            retryCount = 1,
            errorMessage = "stale",
            pages = listOf(
                DownloadPageEntity(
                    pageIndex = 0,
                    filePath = file0,
                    status = DownloadPageStatus.PENDING,
                    updatedAt = 1L,
                ),
                DownloadPageEntity(
                    pageIndex = 1,
                    filePath = file1,
                    status = DownloadPageStatus.DOWNLOADING,
                    attemptCount = 2,
                    errorMessage = "timeout",
                    updatedAt = 1L,
                ),
            ),
        )

        val report = repository.repairOnStartup().successOrThrow()
        assertEquals(2, report.pagesCorrectedDone)
        assertEquals(1, report.tasksCompleted)
        assertEquals(0, report.tasksRequeued)

        val task = repository.getTask(taskId).successOrThrow()!!
        assertEquals(com.emaki.domain.download.DownloadTaskStatus.COMPLETED, task.status)
        assertNull(task.errorMessage)
        assertEquals(0, task.retryCount)
        assertEquals(clock.nowMillis, task.completedAt)
        val pages = repository.getPages(taskId).successOrThrow()
        assertEquals(listOf(com.emaki.domain.download.DownloadPageStatus.DONE, com.emaki.domain.download.DownloadPageStatus.DONE), pages.map { it.status })
        assertEquals(listOf(100L, 200L), pages.map { it.sizeBytes })
        assertTrue(pages.all { it.errorMessage == null })
    }

    @Test
    fun interruptedTasksAreRequeuedInFlightPagesResetAndOrphanPagesDeleted() = runBlocking {
        val resolvingId = insertTask(
            gid = 303L,
            status = DownloadTaskStatus.RESOLVING,
            pageCount = 1,
            retryCount = 1,
            pages = listOf(DownloadPageEntity(pageIndex = 0, updatedAt = 1L)),
        )
        val downloadingId = insertTask(
            gid = 304L,
            status = DownloadTaskStatus.DOWNLOADING,
            pageCount = 2,
            pages = listOf(
                DownloadPageEntity(pageIndex = 0, updatedAt = 1L),
                DownloadPageEntity(pageIndex = 1, status = DownloadPageStatus.DOWNLOADING, attemptCount = 2, updatedAt = 1L),
            ),
        )
        db.downloadDao().insertPages(
            listOf(
                DownloadPageEntity(
                    taskId = downloadingId,
                    pageIndex = 5,
                    status = DownloadPageStatus.DONE,
                    filePath = "/tmp/orphan.jpg",
                    updatedAt = 1L,
                ),
            ),
        )
        val orphanId = db.downloadDao().getPage(downloadingId, 5)!!.id

        val report = repository.repairOnStartup().successOrThrow()
        assertEquals(2, report.tasksRequeued)
        assertEquals(1, report.pagesResetPending)
        assertEquals(1, report.orphanPagesDeleted)

        val resolving = repository.getTask(resolvingId).successOrThrow()!!
        assertEquals(com.emaki.domain.download.DownloadTaskStatus.QUEUED, resolving.status)
        assertEquals(1, resolving.retryCount)
        val downloading = repository.getTask(downloadingId).successOrThrow()!!
        assertEquals(com.emaki.domain.download.DownloadTaskStatus.QUEUED, downloading.status)
        val pages = repository.getPages(downloadingId).successOrThrow()
        assertEquals(listOf(0, 1), pages.map { it.pageIndex })
        assertTrue(pages.all { it.status == com.emaki.domain.download.DownloadPageStatus.PENDING && it.attemptCount == 0 })
        assertNull(db.downloadDao().getPage(downloadingId, 5))
        assertEquals(2, db.downloadDao().countPages(downloadingId))
        assertTrue(orphanId > 0)
    }

    @Test
    fun repairMapsStorageFailureWhenDatabaseIsClosed() = runBlocking {
        db.close()
        assertTrue(repository.repairOnStartup().failureOrThrow() is AppError.Storage)
    }
}
