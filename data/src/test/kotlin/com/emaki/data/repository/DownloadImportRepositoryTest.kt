package com.emaki.data.repository

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.emaki.core.common.result.AppError
import com.emaki.core.common.result.AppResult
import com.emaki.core.database.EmakiDatabase
import com.emaki.core.database.entity.DownloadLabelEntity
import com.emaki.data.FakeClock
import com.emaki.data.inMemoryDatabase
import com.emaki.data.successOrThrow
import com.emaki.domain.download.ArchiveImportRules
import com.emaki.domain.download.DownloadErrors
import com.emaki.domain.download.DownloadImportRequest
import com.emaki.domain.download.DownloadImportedPage
import com.emaki.domain.download.DownloadPageStatus
import com.emaki.domain.download.DownloadTaskStatus
import com.emaki.domain.gallery.GalleryCategory
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@org.robolectric.annotation.ConscryptMode(org.robolectric.annotation.ConscryptMode.Mode.OFF)
@Config(application = Application::class, sdk = [36])
class DownloadImportRepositoryTest {
    private lateinit var db: EmakiDatabase
    private lateinit var clock: FakeClock
    private lateinit var repository: DownloadRepositoryImpl

    @Before
    fun setUp() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        db = inMemoryDatabase(app)
        clock = FakeClock(1_700_000_000_000L)
        runBlocking {
            db.downloadDao().insertLabel(
                DownloadLabelEntity(
                    id = DownloadLabelEntity.DEFAULT_ID,
                    name = DownloadLabelEntity.DEFAULT_NAME,
                    isDefault = true,
                    sortOrder = 0,
                    createdAt = 0L,
                ),
            )
        }
        repository = DownloadRepositoryImpl(db.downloadDao(), clock)
    }

    @After
    fun tearDown() {
        db.close()
    }

    private fun importRequest(
        title: String = "[Group] Moon Library",
        labelId: Long = DownloadLabelEntity.DEFAULT_ID,
        pages: List<DownloadImportedPage> = listOf(
            DownloadImportedPage(0, "/files/downloads/import_a/page_0001.jpg", 1_200L),
            DownloadImportedPage(1, "/files/downloads/import_a/page_0002.png", 2_400L),
            DownloadImportedPage(2, "/files/downloads/import_a/page_0003.webp", 3_600L),
        ),
        pageCount: Int = 3,
        uploader: String? = "aoi",
        tags: List<String> = listOf("Romance", "Fantasy"),
        sourceGid: Long? = null,
    ) = DownloadImportRequest(
        title = title,
        uploader = uploader,
        tags = tags,
        labelId = labelId,
        pageCount = pageCount,
        totalBytes = pages.sumOf { it.sizeBytes },
        pages = pages,
        sourceGid = sourceGid,
    )

    @Test
    fun importCompletedTaskPersistsCompletedTaskAndDonePages() = runBlocking {
        val task = repository.importCompletedTask(importRequest()).successOrThrow()

        assertTrue(task.id > 0L)
        assertTrue(task.gid >= ArchiveImportRules.LOCAL_GID_BASE)
        assertEquals("local_${task.gid}", task.token)
        assertEquals("[Group] Moon Library", task.title)
        assertEquals("aoi", task.uploader)
        assertEquals(listOf("Romance", "Fantasy"), task.tags)
        assertEquals(GalleryCategory.UNKNOWN, task.category)
        assertEquals(3, task.pageCount)
        assertEquals(7_200L, task.totalBytes)
        assertEquals(DownloadTaskStatus.COMPLETED, task.status)
        assertEquals(DownloadLabelEntity.DEFAULT_ID, task.labelId)
        assertEquals(clock.nowMillis, task.createdAt)
        assertEquals(clock.nowMillis, task.completedAt)
        assertEquals("/files/downloads/import_a/page_0001.jpg", task.thumbUrl)
        assertEquals("/files/downloads/import_a", task.saveDir)
        assertEquals(task.id, task.copy(id = task.id).id)

        val pages = repository.getPages(task.id).successOrThrow()
        assertEquals(3, pages.size)
        assertEquals(listOf(0, 1, 2), pages.map { it.pageIndex })
        assertTrue(pages.all { it.status == DownloadPageStatus.DONE })
        assertEquals(
            listOf("/files/downloads/import_a/page_0001.jpg", "/files/downloads/import_a/page_0002.png", "/files/downloads/import_a/page_0003.webp"),
            pages.map { it.filePath },
        )
        assertEquals(listOf(1_200L, 2_400L, 3_600L), pages.map { it.sizeBytes })

        val persisted = db.downloadDao().getTask(task.id)!!
        assertEquals("COMPLETED", persisted.status)
        assertEquals(3, db.downloadDao().countPages(task.id))
        val observed = repository.observeTasks().first()
        assertEquals(listOf(task.id), observed.map { it.id })
    }

    @Test
    fun successiveImportsGetDistinctSyntheticGidsAndSortOrder() = runBlocking {
        val first = repository.importCompletedTask(importRequest(title = "第一本")).successOrThrow()
        val second = repository.importCompletedTask(importRequest(title = "第二本")).successOrThrow()

        assertEquals(ArchiveImportRules.LOCAL_GID_BASE, first.gid)
        assertEquals(ArchiveImportRules.LOCAL_GID_BASE + 1, second.gid)
        assertEquals("local_${first.gid}", first.token)
        assertEquals("local_${second.gid}", second.token)
        assertEquals(0, first.sortOrder)
        assertEquals(1, second.sortOrder)
        assertEquals(2, repository.observeTasks().first().size)
    }

    @Test
    fun importFallsBackToDefaultLabelWhenRequestedLabelIsMissing() = runBlocking {
        val task = repository.importCompletedTask(importRequest(labelId = 999L)).successOrThrow()
        assertEquals(DownloadLabelEntity.DEFAULT_ID, task.labelId)
    }

    @Test
    fun importRejectsInvalidTitleAndNonContiguousPages() = runBlocking {
        val blankTitle = runCatching {
            repository.importCompletedTask(importRequest(title = "   ")).successOrThrow()
        }.exceptionOrNull()
        assertTrue(blankTitle != null)

        val result = repository.importCompletedTask(
            importRequest(
                pages = listOf(
                    DownloadImportedPage(0, "/tmp/a.jpg", 10L),
                    DownloadImportedPage(2, "/tmp/b.jpg", 10L),
                ),
                pageCount = 2,
            ),
        )
        assertTrue(result is AppResult.Failure)
        assertEquals(0, repository.observeTasks().first().size)
    }

    @Test
    fun importedTaskIsRecognizedAsDownloadedPagesByObservePagesAndProgress() = runBlocking {
        val task = repository.importCompletedTask(importRequest()).successOrThrow()
        val progress = repository.observeProgress(task.id).first()
        assertEquals(3, progress.totalPages)
        assertEquals(3, progress.donePages)
        assertEquals(7_200L, progress.doneBytes)
        assertTrue(progress.isComplete)
    }

    @Test
    fun siteArchiveImportRecordsSourceGidAndRejectsDuplicateImports() = runBlocking {
        val first = repository.importCompletedTask(importRequest(title = "站点归档", sourceGid = 4373431L))
            .successOrThrow()
        assertEquals(4373431L, first.sourceGid)
        assertEquals(first, repository.findCompletedImportBySourceGid(4373431L).successOrThrow())
        assertTrue(repository.findCompletedImportBySourceGid(999L).successOrThrow() == null)

        val duplicate = repository.importCompletedTask(
            importRequest(title = "另一个标题", sourceGid = 4373431L),
        )
        assertEquals(
            AppError.Storage(detail = DownloadErrors.ARCHIVE_ALREADY_IMPORTED),
            (duplicate as AppResult.Failure).error,
        )
        assertEquals(1, repository.observeTasks().first().size)

        val other = repository.importCompletedTask(importRequest(title = "别的归档", sourceGid = 4373432L))
            .successOrThrow()
        assertEquals(4373432L, other.sourceGid)
        assertEquals(2, repository.observeTasks().first().size)
    }

    @Test
    fun localImportWithSameTitlePageCountAndBytesIsRejectedAsDuplicate() = runBlocking {
        repository.importCompletedTask(importRequest()).successOrThrow()
        val duplicate = repository.importCompletedTask(importRequest())
        assertEquals(
            AppError.Storage(detail = DownloadErrors.ARCHIVE_ALREADY_IMPORTED),
            (duplicate as AppResult.Failure).error,
        )
        repository.importCompletedTask(importRequest(title = "另一个本地导入")).successOrThrow()
        assertEquals(2, repository.observeTasks().first().size)
    }
}
