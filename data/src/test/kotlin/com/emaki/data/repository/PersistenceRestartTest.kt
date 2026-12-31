package com.emaki.data.repository

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.emaki.core.database.EmakiDatabase
import com.emaki.core.database.entity.DownloadLabelEntity
import com.emaki.core.database.entity.DownloadTaskStatus
import com.emaki.core.database.entity.FavoriteFolderEntity
import com.emaki.core.database.entity.FavoriteGalleryEntity
import com.emaki.core.database.entity.SubscriptionEntity
import com.emaki.data.FakeClock
import com.emaki.data.successOrThrow
import com.emaki.domain.download.ArchiveImportRules
import com.emaki.domain.download.DownloadImportRequest
import com.emaki.domain.download.DownloadImportedPage
import com.emaki.domain.download.DownloadPageSpec
import com.emaki.domain.download.DownloadPageStatus
import com.emaki.domain.download.DownloadRepository
import com.emaki.domain.download.DownloadRequest
import com.emaki.domain.download.DownloadTaskEvent
import com.emaki.domain.download.DownloadTaskStatus as DomainTaskStatus
import com.emaki.domain.download.DownloadTaskUpdate
import com.emaki.domain.library.Bookmark
import com.emaki.domain.library.BookmarksRepository
import com.emaki.domain.library.HistoryRepository
import com.emaki.domain.library.ReadingProgress
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@org.robolectric.annotation.ConscryptMode(org.robolectric.annotation.ConscryptMode.Mode.OFF)
@Config(application = Application::class, sdk = [36])
class PersistenceRestartTest {
    private val context: Context = ApplicationProvider.getApplicationContext<Application>()
    private val clock = FakeClock(1_700_000_000_000L)
    private val createdDatabases = mutableListOf<String>()

    @After
    fun tearDown() {
        createdDatabases.forEach { context.deleteDatabase(it) }
    }

    private fun newDbName(prefix: String): String =
        "restart-$prefix-${System.nanoTime()}.db".also { createdDatabases += it }

    @Test
    fun historyUserDataAndDownloadsSurviveDatabaseRestart() = runBlocking {
        val dbName = newDbName("keep")
        val first = EmakiDatabase.create(context, dbName)
        try {
            HistoryRepositoryImpl(first.historyDao(), clock).recordProgress(
                ReadingProgress(
                    gid = 8001L,
                    token = "tok-h",
                    title = "Restart history",
                    readPage = 7,
                    totalPages = 24,
                ),
            ).successOrThrow()
            BookmarksRepositoryImpl(first.bookmarkDao()).save(
                Bookmark(
                    gid = 8002L,
                    token = "tok-b",
                    title = "Restart bookmark",
                    page = 3,
                    createdAt = clock.nowMillis,
                    updatedAt = clock.nowMillis,
                ),
            ).successOrThrow()
            first.favoriteDao().upsertFolders(
                listOf(
                    FavoriteFolderEntity(
                        folderIndex = 0,
                        name = "Favorites 0",
                        galleryCount = 1,
                        updatedAt = clock.nowMillis,
                    ),
                ),
            )
            first.favoriteDao().upsertGallery(
                FavoriteGalleryEntity(
                    gid = 8004L,
                    token = "tok-f",
                    folderIndex = 0,
                    title = "Restart favorite",
                    syncedAt = clock.nowMillis,
                ),
            )
            first.subscriptionDao().upsertAll(
                listOf(
                    SubscriptionEntity(
                        namespace = "artist",
                        tag = "restart",
                        name = "Restart tag",
                        updatedAt = clock.nowMillis,
                    ),
                ),
            )
            DownloadRepositoryImpl(first.downloadDao(), clock).enqueue(
                DownloadRequest(gid = 8003L, token = "tok-d", title = "Restart download", pageCount = 4),
            ).successOrThrow()
        } finally {
            first.close()
        }

        val second = EmakiDatabase.create(context, dbName)
        try {
            val historyEntry = HistoryRepositoryImpl(second.historyDao(), clock).get(8001L).successOrThrow()
            assertNotNull(historyEntry)
            assertEquals("Restart history", historyEntry!!.title)
            assertEquals(7, historyEntry.readPage)
            assertEquals(24, historyEntry.totalPages)
            assertEquals(clock.nowMillis, historyEntry.lastReadAt)

            val bookmark = BookmarksRepositoryImpl(second.bookmarkDao()).get(8002L, 3).successOrThrow()
            assertEquals(3, bookmark?.page)
            assertEquals("Restart bookmark", bookmark?.title)

            assertEquals(listOf(0), second.favoriteDao().getFolders().map { it.folderIndex })
            assertEquals(
                listOf(8004L),
                second.favoriteDao().observeGalleries(0, 10, 0).first().map { it.gid },
            )
            assertEquals(
                listOf("restart"),
                second.subscriptionDao().observeAll().first().map { it.tag },
            )

            val task = second.downloadDao().findTask(8003L, "tok-d")
            assertNotNull(task)
            assertEquals(DownloadTaskStatus.QUEUED, task?.status)
            assertEquals("Restart download", task?.title)
            val labels = second.downloadDao().getLabels()
            assertEquals(1, labels.size)
            assertEquals(DownloadLabelEntity.DEFAULT_ID, labels.single().id)
            assertTrue(labels.single().isDefault)
        } finally {
            second.close()
        }
    }

    @Test
    fun downloadLabelsQueueOrderAndRenamedTaskSurviveDatabaseRestart() = runBlocking {
        val dbName = newDbName("download-ui")
        val first = EmakiDatabase.create(context, dbName)
        val taskIds: List<Long>
        try {
            val repository = DownloadRepositoryImpl(first.downloadDao(), clock)
            taskIds = listOf(8101L, 8102L, 8103L).map { gid ->
                repository.enqueue(
                    DownloadRequest(gid = gid, token = "tok-$gid", title = "Task $gid", pageCount = 2),
                ).successOrThrow().taskId
            }
            repository.reorderQueuedTasks(listOf(taskIds[2], taskIds[0])).successOrThrow()
            repository.renameTask(taskIds[1], "重命名后的任务").successOrThrow()
            val art = repository.createLabel("画集").successOrThrow()
            val fav = repository.createLabel("fav").successOrThrow()
            repository.reorderLabels(listOf(fav.id, art.id)).successOrThrow()
        } finally {
            first.close()
        }

        val second = EmakiDatabase.create(context, dbName)
        try {
            val repository = DownloadRepositoryImpl(second.downloadDao(), clock)
            assertEquals(
                listOf(taskIds[2], taskIds[0], taskIds[1]),
                repository.observeTasks().first().map { it.id },
            )
            assertEquals("重命名后的任务", repository.getTask(taskIds[1]).successOrThrow()!!.title)
            assertEquals(
                listOf("默认", "fav", "画集"),
                repository.observeLabels().first().map { it.name },
            )
            assertEquals(
                listOf(0, 1, 2),
                repository.observeLabels().first().map { label ->
                    second.downloadDao().getLabel(label.id)!!.sortOrder
                },
            )
        } finally {
            second.close()
        }
    }

    @Test
    fun downloadQueueStatePagesAndRetryCountersSurviveDatabaseRestart() = runBlocking {
        val dbName = newDbName("download-state")
        val first = EmakiDatabase.create(context, dbName)
        val taskId: Long
        try {
            val repository = DownloadRepositoryImpl(first.downloadDao(), clock)
            taskId = repository.enqueue(
                DownloadRequest(
                    gid = 8005L,
                    token = "tok-ds",
                    title = "Restart queue state",
                    pageCount = 2,
                ),
            ).successOrThrow().taskId
            repository.transitionTask(taskId, DownloadTaskEvent.Start).successOrThrow()
            repository.resolveTaskPages(
                taskId,
                listOf(
                    DownloadPageSpec(0, "https://e-hentai.org/s/8005/0", "https://img.example/8005/0.jpg"),
                    DownloadPageSpec(1, "https://e-hentai.org/s/8005/1", "https://img.example/8005/1.jpg"),
                ),
            ).successOrThrow()
            repository.startPage(taskId, 0).successOrThrow()
            repository.failPage(taskId, 0, "timeout").successOrThrow()
            repository.startPage(taskId, 1).successOrThrow()
            repository.completePage(taskId, 1, "/tmp/8005-1.jpg", 512L).successOrThrow()
            repository.transitionTask(taskId, DownloadTaskEvent.Fail("network down")).successOrThrow()
            val retried = repository.transitionTask(taskId, DownloadTaskEvent.AutoRetry).successOrThrow()
            assertTrue(retried is DownloadTaskUpdate.Applied)
        } finally {
            first.close()
        }

        val second = EmakiDatabase.create(context, dbName)
        try {
            val repository = DownloadRepositoryImpl(second.downloadDao(), clock)
            val task = repository.getTask(taskId).successOrThrow()!!
            assertEquals(DomainTaskStatus.QUEUED, task.status)
            assertEquals(1, task.retryCount)
            assertEquals(null, task.errorMessage)
            assertEquals("Restart queue state", task.title)
            val pages = repository.getPages(taskId).successOrThrow()
            assertEquals(listOf(0, 1), pages.map { it.pageIndex })
            assertEquals(DownloadPageStatus.PENDING, pages[0].status)
            assertEquals(1, pages[0].attemptCount)
            assertEquals(DownloadPageStatus.DONE, pages[1].status)
            assertEquals("/tmp/8005-1.jpg", pages[1].filePath)
            assertEquals(512L, pages[1].sizeBytes)
            assertEquals("https://img.example/8005/1.jpg", pages[1].imageUrl)
            val progress = repository.observeProgress(taskId).first()
            assertEquals(2, progress.totalPages)
            assertEquals(1, progress.donePages)
            assertEquals(512L, progress.doneBytes)
        } finally {
            second.close()
        }
    }

    @Test
    fun importedLocalTaskAndDonePagesSurviveDatabaseRestart() = runBlocking {
        val dbName = newDbName("download-import")
        val first = EmakiDatabase.create(context, dbName)
        val taskId: Long
        val gid: Long
        val token: String
        try {
            val repository = DownloadRepositoryImpl(first.downloadDao(), clock)
            val imported = repository.importCompletedTask(
                DownloadImportRequest(
                    title = "本地导入测试",
                    uploader = "aoi",
                    tags = listOf("Romance"),
                    pageCount = 2,
                    totalBytes = 3_000L,
                    pages = listOf(
                        DownloadImportedPage(0, "/files/downloads/import_x/page_0001.jpg", 1_000L),
                        DownloadImportedPage(1, "/files/downloads/import_x/page_0002.png", 2_000L),
                    ),
                ),
            ).successOrThrow()
            taskId = imported.id
            gid = imported.gid
            token = imported.token
            assertTrue(gid >= ArchiveImportRules.LOCAL_GID_BASE)
        } finally {
            first.close()
        }

        val second = EmakiDatabase.create(context, dbName)
        try {
            val repository = DownloadRepositoryImpl(second.downloadDao(), clock)
            val task = repository.getTask(taskId).successOrThrow()!!
            assertEquals(gid, task.gid)
            assertEquals(token, task.token)
            assertEquals("本地导入测试", task.title)
            assertEquals("aoi", task.uploader)
            assertEquals(listOf("Romance"), task.tags)
            assertEquals(DomainTaskStatus.COMPLETED, task.status)
            assertEquals(2, task.pageCount)
            assertEquals(3_000L, task.totalBytes)
            assertEquals("/files/downloads/import_x", task.saveDir)
            assertEquals("/files/downloads/import_x/page_0001.jpg", task.thumbUrl)
            assertEquals(clock.nowMillis, task.completedAt)
            val pages = repository.getPages(taskId).successOrThrow()
            assertEquals(listOf(0, 1), pages.map { it.pageIndex })
            assertEquals(listOf(DownloadPageStatus.DONE, DownloadPageStatus.DONE), pages.map { it.status })
            assertEquals(
                listOf("/files/downloads/import_x/page_0001.jpg", "/files/downloads/import_x/page_0002.png"),
                pages.map { it.filePath },
            )
            assertEquals(listOf(1_000L, 2_000L), pages.map { it.sizeBytes })
            val progress = repository.observeProgress(taskId).first()
            assertTrue(progress.isComplete)
            assertEquals(3_000L, progress.doneBytes)
        } finally {
            second.close()
        }
    }
}
