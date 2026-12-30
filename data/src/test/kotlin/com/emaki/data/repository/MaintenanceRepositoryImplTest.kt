package com.emaki.data.repository

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.emaki.core.common.result.AppError
import com.emaki.core.database.EmakiDatabase
import com.emaki.core.database.entity.BookmarkEntity
import com.emaki.core.database.entity.DownloadLabelEntity
import com.emaki.core.database.entity.DownloadPageEntity
import com.emaki.core.database.entity.DownloadTaskEntity
import com.emaki.core.database.entity.FavoriteFolderEntity
import com.emaki.core.database.entity.FavoriteGalleryEntity
import com.emaki.core.database.entity.GalleryDetailEntity
import com.emaki.core.database.entity.GallerySummaryEntity
import com.emaki.core.database.entity.HistoryEntryEntity
import com.emaki.core.database.entity.QuickSearchEntity
import com.emaki.core.database.entity.SearchHistoryEntity
import com.emaki.core.database.entity.SubscriptionEntity
import com.emaki.core.database.entity.TagDefinitionEntity
import com.emaki.core.database.entity.UploaderBlockEntity
import com.emaki.data.FakeClock
import com.emaki.data.failureOrThrow
import com.emaki.data.inMemoryDatabase
import com.emaki.data.maintenance.LocalStorageManager
import com.emaki.data.successOrThrow
import com.emaki.domain.maintenance.CacheRetentionPolicy
import kotlinx.coroutines.flow.first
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
import java.io.File

@RunWith(RobolectricTestRunner::class)
@org.robolectric.annotation.ConscryptMode(org.robolectric.annotation.ConscryptMode.Mode.OFF)
@Config(application = Application::class, sdk = [36])
class MaintenanceRepositoryImplTest {
    private lateinit var db: EmakiDatabase
    private lateinit var clock: FakeClock
    private lateinit var repository: MaintenanceRepositoryImpl

    @Before
    fun setUp() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        db = inMemoryDatabase(app)
        clock = FakeClock(1_000_000L)
        repository = MaintenanceRepositoryImpl(db.maintenanceDao(), clock)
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
    }

    @After
    fun tearDown() {
        db.close()
    }

    private fun seedAllTables(timestamp: Long = 1_000L) = runBlocking {
        db.gallerySummaryDao().upsert(
            GallerySummaryEntity(
                gid = 1001L,
                token = "tok-a",
                title = "Cached summary",
                category = "MANGA",
                uploader = "artist",
                pageCount = 24,
                rating = 4.5,
                tagsJson = "[\"artist:foo\"]",
                cachedAt = timestamp,
            ),
        )
        db.galleryDetailDao().upsert(
            GalleryDetailEntity(
                gid = 1001L,
                token = "tok-a",
                title = "Cached detail",
                category = "MANGA",
                pageCount = 24,
                rating = 4.5,
                isFavorited = true,
                favoriteName = "Favorites 0",
                cachedAt = timestamp,
            ),
        )
        db.searchHistoryDao().upsert(
            SearchHistoryEntity(queryKey = "keyword:foo", keyword = "foo", searchedAt = timestamp),
        )
        db.quickSearchDao().insert(QuickSearchEntity(name = "Preset A", keyword = "foo", sortOrder = 0))
        db.tagDefinitionDao().upsertAll(
            listOf(TagDefinitionEntity(namespace = "artist", tag = "foo", cachedAt = timestamp)),
        )

        db.historyDao().upsert(
            HistoryEntryEntity(
                gid = 2001L,
                token = "tok-h",
                title = "History gallery",
                readPage = 5,
                totalPages = 24,
                lastReadAt = timestamp,
            ),
        )
        db.bookmarkDao().upsert(
            BookmarkEntity(
                gid = 2002L,
                token = "tok-b",
                title = "Bookmarked gallery",
                page = 3,
                createdAt = timestamp,
                updatedAt = timestamp,
            ),
        )
        db.favoriteDao().upsertFolders(
            listOf(
                FavoriteFolderEntity(
                    folderIndex = 0,
                    name = "Favorites 0",
                    galleryCount = 1,
                    updatedAt = timestamp,
                ),
            ),
        )
        db.favoriteDao().upsertGallery(
            FavoriteGalleryEntity(
                gid = 2003L,
                token = "tok-f",
                folderIndex = 0,
                title = "Favorite gallery",
                syncedAt = timestamp,
            ),
        )
        db.subscriptionDao().upsertAll(
            listOf(
                SubscriptionEntity(
                    namespace = "artist",
                    tag = "watched",
                    name = "Watched artist",
                    updatedAt = timestamp,
                ),
            ),
        )
        db.uploaderBlockDao().upsert(UploaderBlockEntity(uploader = "blocked-uploader", createdAt = timestamp))

        val labelId = db.downloadDao().insertLabel(
            DownloadLabelEntity(
                name = "Custom label",
                isDefault = false,
                sortOrder = 1,
                createdAt = timestamp,
            ),
        )
        val taskId = db.downloadDao().enqueueTask(
            DownloadTaskEntity(
                gid = 3001L,
                token = "tok-d",
                title = "Download task",
                category = "DOUJINSHI",
                pageCount = 2,
                labelId = labelId,
                createdAt = timestamp,
                updatedAt = timestamp,
            ),
            listOf(
                DownloadPageEntity(pageIndex = 0, updatedAt = timestamp),
                DownloadPageEntity(pageIndex = 1, updatedAt = timestamp),
            ),
        )
        check(taskId > 0)
    }

    private suspend fun assertCacheTablesEmpty() {
        assertEquals(0, db.gallerySummaryDao().count())
        assertEquals(0, db.galleryDetailDao().count())
        assertEquals(0, db.searchHistoryDao().count())
        assertEquals(0, db.quickSearchDao().count())
        assertEquals(0, db.tagDefinitionDao().count())
    }

    private suspend fun assertUserDataAndDownloadsIntact() {
        assertEquals(1, db.historyDao().count())
        assertEquals(1, db.bookmarkDao().observeCount().first())
        assertEquals(1, db.favoriteDao().getFolders().size)
        assertEquals(1, db.favoriteDao().count())
        assertEquals(1, db.subscriptionDao().count())
        assertEquals(1, db.uploaderBlockDao().count())
        val tasks = db.downloadDao().observeTasks().first()
        assertEquals(1, tasks.size)
        assertEquals(2, db.downloadDao().countPages(tasks.single().id))
        assertEquals(2, db.downloadDao().getLabels().size)
    }

    @Test
    fun clearCacheRemovesOnlyCacheTablesAndKeepsHistoryFavoritesDownloadsAndLabels() = runBlocking {
        seedAllTables()

        repository.clearCache().successOrThrow()

        assertCacheTablesEmpty()
        assertUserDataAndDownloadsIntact()
    }

    @Test
    fun clearHistoryRemovesOnlyReadingHistory() = runBlocking {
        seedAllTables()

        repository.clearHistory().successOrThrow()

        assertEquals(0, db.historyDao().count())
        // Cache, other user data and downloads are untouched.
        assertEquals(1, db.gallerySummaryDao().count())
        assertEquals(1, db.galleryDetailDao().count())
        assertEquals(1, db.searchHistoryDao().count())
        assertEquals(1, db.quickSearchDao().count())
        assertEquals(1, db.tagDefinitionDao().count())
        assertEquals(1, db.bookmarkDao().observeCount().first())
        assertEquals(1, db.favoriteDao().getFolders().size)
        assertEquals(1, db.favoriteDao().count())
        assertEquals(1, db.subscriptionDao().count())
        assertEquals(1, db.uploaderBlockDao().count())
        val tasks = db.downloadDao().observeTasks().first()
        assertEquals(1, tasks.size)
        assertEquals(2, db.downloadDao().countPages(tasks.single().id))
        assertEquals(2, db.downloadDao().getLabels().size)
    }

    @Test
    fun clearAllDataWipesEveryTableAndRestoresDefaultLabel() = runBlocking {
        seedAllTables()

        repository.clearAllData().successOrThrow()

        assertCacheTablesEmpty()
        assertEquals(0, db.historyDao().count())
        assertEquals(0, db.bookmarkDao().observeCount().first())
        assertTrue(db.favoriteDao().getFolders().isEmpty())
        assertEquals(0, db.favoriteDao().count())
        assertEquals(0, db.subscriptionDao().count())
        assertEquals(0, db.uploaderBlockDao().count())
        assertTrue(db.downloadDao().observeTasks().first().isEmpty())
        val labels = db.downloadDao().getLabels()
        assertEquals(1, labels.size)
        assertEquals(DownloadLabelEntity.DEFAULT_ID, labels.single().id)
        assertEquals(DownloadLabelEntity.DEFAULT_NAME, labels.single().name)
        assertTrue(labels.single().isDefault)
    }

    @Test
    fun pruneCacheOnlyRemovesStaleCacheRowsAndHonorsPolicy() = runBlocking {
        val day = CacheRetentionPolicy.DAY_MILLIS
        val now = 100L * day
        clock.nowMillis = now
        val policy = CacheRetentionPolicy(maxSearchHistoryEntries = 2)
        repository = MaintenanceRepositoryImpl(db.maintenanceDao(), clock, policy)
        seedAllTables(timestamp = now - 12L * day)

        // Fresh cache rows: exactly at the 7/7/30-day cutoffs must survive.
        db.gallerySummaryDao().upsert(
            GallerySummaryEntity(
                gid = 1002L,
                token = "fresh",
                title = "Fresh summary",
                category = "MANGA",
                cachedAt = now - 7L * day,
            ),
        )
        db.galleryDetailDao().upsert(
            GalleryDetailEntity(
                gid = 1002L,
                token = "fresh",
                title = "Fresh detail",
                category = "MANGA",
                cachedAt = now - 7L * day,
            ),
        )
        db.tagDefinitionDao().upsertAll(
            listOf(
                // Seeded 12 days ago is still fresh for the 30-day tag policy; add a stale row.
                TagDefinitionEntity(namespace = "artist", tag = "stale", cachedAt = now - 31L * day),
                TagDefinitionEntity(namespace = "artist", tag = "fresh", cachedAt = now - 30L * day),
            ),
        )
        db.searchHistoryDao().upsert(
            SearchHistoryEntity(queryKey = "kw:newer", keyword = "newer", searchedAt = now - 2_000L),
        )
        db.searchHistoryDao().upsert(
            SearchHistoryEntity(queryKey = "kw:newest", keyword = "newest", searchedAt = now - 1_000L),
        )

        val result = repository.pruneCache().successOrThrow()

        assertEquals(1, result.summariesRemoved)
        assertEquals(1, result.detailsRemoved)
        assertEquals(1, result.tagDefinitionsRemoved)
        assertEquals(1, result.searchHistoryRemoved)
        assertEquals(4, result.totalRemoved)

        assertEquals(1, db.gallerySummaryDao().count())
        assertNull(db.gallerySummaryDao().getByGid(1001L))
        assertEquals(1002L, db.gallerySummaryDao().getByGid(1002L)?.gid)
        assertEquals(1, db.galleryDetailDao().count())
        assertNull(db.galleryDetailDao().getByGid(1001L))
        assertEquals(2, db.tagDefinitionDao().count())
        assertTrue(db.tagDefinitionDao().observeByTagPrefix("stale", 10).first().isEmpty())
        assertEquals(
            listOf("fresh"),
            db.tagDefinitionDao().observeByNamespace("artist", 10).first()
                .filter { it.cachedAt == now - 30L * day }
                .map { it.tag },
        )
        assertEquals(
            listOf("newest", "newer"),
            db.searchHistoryDao().observeRecent(10).first().map { it.keyword },
        )
        assertEquals(1, db.quickSearchDao().count())

        // User data and downloads are untouched by cache pruning.
        assertUserDataAndDownloadsIntact()
    }

    @Test
    fun maintenanceErrorsMapToStorage() = runBlocking {
        db.close()

        assertTrue(repository.clearCache().failureOrThrow() is AppError.Storage)
        assertTrue(repository.clearHistory().failureOrThrow() is AppError.Storage)
        assertTrue(repository.pruneCache().failureOrThrow() is AppError.Storage)
        assertTrue(repository.clearAllData().failureOrThrow() is AppError.Storage)
    }

    @Test
    fun storageUsageAndOrphanCleanupReflectRealFilesAndClearCacheKeepsDownloads() = runBlocking {
        val temp = TemporaryFolder()
        temp.create()
        try {
            val downloads = temp.newFolder("downloads")
            val cache = temp.newFolder("cache")
            val pageFile = File(File(downloads, "task_1").apply { mkdirs() }, "page_0001.jpg")
                .apply { writeBytes(ByteArray(300)) }
            val orphanPage = File(File(downloads, "task_99").apply { mkdirs() }, "page_0001.jpg")
                .apply { writeBytes(ByteArray(120)) }
            val cacheFile = File(File(cache, "reader_pages").apply { mkdirs() }, "1_1.img")
                .apply { writeBytes(ByteArray(500)) }
            val dbFile = File(temp.root, "emaki.db").apply { writeBytes(ByteArray(64)) }
            val apkFile = File(temp.root, "app.apk").apply { writeBytes(ByteArray(1024)) }

            val taskId = db.downloadDao().enqueueTask(
                DownloadTaskEntity(
                    gid = 5001L,
                    token = "tok",
                    title = "Done task",
                    pageCount = 1,
                    status = "COMPLETED",
                    createdAt = 1L,
                    updatedAt = 2L,
                    completedAt = 2L,
                ),
                listOf(
                    DownloadPageEntity(
                        pageIndex = 0,
                        filePath = pageFile.absolutePath,
                        status = "DONE",
                        sizeBytes = 300L,
                        updatedAt = 2L,
                    ),
                ),
            )
            check(taskId == 1L)
            val manager = LocalStorageManager(
                downloadsDir = downloads,
                cacheDir = cache,
                databaseFiles = { listOf(dbFile) },
                apkFile = { apkFile },
            )
            val repo = MaintenanceRepositoryImpl(db.maintenanceDao(), clock, storageManager = manager)

            val usage = repo.storageUsage().successOrThrow()
            assertEquals(420L, usage.downloadBytes)
            assertEquals(500L, usage.cacheBytes)
            assertEquals(64L, usage.databaseBytes)
            assertEquals(1024L, usage.apkBytes)
            assertEquals(1, usage.orphanFiles)
            assertEquals(120L, usage.orphanBytes)
            assertEquals(420L + 500L + 64L + 1024L, usage.totalBytes)

            val cleanup = repo.cleanOrphanDownloads().successOrThrow()
            assertEquals(1, cleanup.removedDirs)
            assertEquals(1, cleanup.removedFiles)
            assertEquals(120L, cleanup.freedBytes)
            assertTrue("completed download page stays", pageFile.isFile)
            assertFalse(orphanPage.exists())
            assertTrue(cacheFile.isFile)

            seedAllTables()
            repo.clearCache().successOrThrow()
            assertCacheTablesEmpty()
            assertTrue("download page survives cache cleanup", pageFile.isFile)
            assertFalse("cache directory is cleared", cacheFile.exists())
        } finally {
            temp.delete()
        }
    }
}
