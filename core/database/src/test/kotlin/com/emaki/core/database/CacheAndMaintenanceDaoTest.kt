package com.emaki.core.database

import android.app.Application
import app.cash.turbine.test
import com.emaki.core.database.entity.DownloadLabelEntity
import com.emaki.core.database.entity.GalleryDetailEntity
import com.emaki.core.database.entity.GallerySummaryEntity
import com.emaki.core.database.entity.QuickSearchEntity
import com.emaki.core.database.entity.SearchHistoryEntity
import com.emaki.core.database.entity.TagDefinitionEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [36])
class CacheAndMaintenanceDaoTest {
    private lateinit var db: EmakiDatabase

    @Before
    fun setUp() {
        db = DatabaseTestSupport.inMemory()
    }

    @After
    fun tearDown() {
        db.close()
    }

    private fun summary(gid: Long, token: String, cachedAt: Long, title: String = "Gallery $gid") =
        GallerySummaryEntity(
            gid = gid,
            token = token,
            title = title,
            category = "MANGA",
            cachedAt = cachedAt,
        )

    @Test
    fun gallerySummaryCacheSupportsPagingLookupAndExpiry() = runBlocking {
        val dao = db.gallerySummaryDao()
        dao.upsertAll(
            listOf(
                summary(1L, "a", cachedAt = 100L, title = "One old token"),
                summary(2L, "b", cachedAt = 300L, title = "Two"),
                summary(1L, "a2", cachedAt = 200L, title = "One new token"),
            ),
        )
        assertEquals(3, dao.count())
        assertEquals(listOf(2L, 1L), dao.page(limit = 2, offset = 0).map { it.gid })
        assertEquals(listOf(2L, 1L), dao.observePage(limit = 2, offset = 0).first().map { it.gid })
        assertEquals("One new token", dao.getByGid(1L)?.title)

        assertEquals(2, dao.deleteOlderThan(250L))
        assertEquals(1, dao.count())
        assertNull(dao.getByGid(1L))
        assertEquals("Two", dao.getByGid(2L)?.title)

        dao.observeByGid(99L).test {
            assertNull(awaitItem())
            dao.upsert(summary(99L, "z", cachedAt = 400L, title = "Ninety-nine"))
            assertEquals("Ninety-nine", awaitItem()?.title)
            cancelAndIgnoreRemainingEvents()
        }

        dao.clear()
        assertEquals(0, dao.observeCount().first())
    }

    @Test
    fun galleryDetailCacheStoresBasicFieldsOnly() = runBlocking {
        val dao = db.galleryDetailDao()
        dao.upsert(
            GalleryDetailEntity(
                gid = 5L,
                token = "tok",
                title = "Detail",
                titleJpn = "詳細",
                category = "DOUJINSHI",
                uploader = "artist",
                pageCount = 20,
                rating = 4.25,
                ratingCount = 12,
                isFavorited = true,
                favoriteName = "Favorites 0",
                tagsJson = "[\"artist:foo\"]",
                previewPages = 4,
                cachedAt = 100L,
            ),
        )
        val loaded = dao.getByGid(5L)!!
        assertEquals("詳細", loaded.titleJpn)
        assertEquals(4.25, loaded.rating!!, 0.0)
        assertEquals(12, loaded.ratingCount)
        assertTrue(loaded.isFavorited)
        assertEquals("Favorites 0", loaded.favoriteName)
        assertEquals(4, loaded.previewPages)

        dao.upsert(loaded.copy(title = "Detail v2", cachedAt = 200L))
        dao.upsertAll(
            listOf(
                loaded.copy(gid = 6L, token = "tok-2", title = "Second detail", cachedAt = 150L),
            ),
        )
        assertEquals(2, dao.count())
        assertEquals("Detail v2", dao.observeByGid(5L).first()?.title)
        assertEquals(1, dao.deleteByGid(6L))
        assertEquals(1, dao.count())

        assertEquals(0, dao.deleteOlderThan(150L))
        assertEquals(1, dao.count())
        assertEquals(1, dao.deleteOlderThan(250L))
        dao.clear()
        assertEquals(0, dao.observeCount().first())
    }

    @Test
    fun searchHistoryDeduplicatesByQueryKeyAndKeepsRecentOrder() = runBlocking {
        val dao = db.searchHistoryDao()
        dao.upsert(SearchHistoryEntity(queryKey = "kw:foo", keyword = "foo", searchedAt = 100L))
        dao.upsert(SearchHistoryEntity(queryKey = "kw:bar", keyword = "bar", searchedAt = 200L))
        dao.upsert(
            SearchHistoryEntity(
                queryKey = "kw:foo",
                keyword = "foo",
                filtersJson = "{\"minRating\":4}",
                searchedAt = 300L,
            ),
        )

        assertEquals(2, dao.count())
        val recent = dao.observeRecent(10).first()
        assertEquals(listOf("foo", "bar"), recent.map { it.keyword })
        assertEquals("{\"minRating\":4}", recent.first().filtersJson)
        assertEquals(300L, recent.first().searchedAt)
        assertEquals("foo", dao.getByQueryKey("kw:foo")?.keyword)

        assertEquals(1, dao.deleteByQueryKey("kw:foo"))
        assertEquals(1, dao.count())
        dao.clear()
        assertEquals(0, dao.count())
    }

    @Test
    fun quickSearchUpsertsByNameAndReplacesAll() = runBlocking {
        val dao = db.quickSearchDao()
        dao.insertAll(
            listOf(
                QuickSearchEntity(name = "B", keyword = "b", sortOrder = 2),
                QuickSearchEntity(name = "A", keyword = "a", sortOrder = 1),
            ),
        )
        dao.insertAll(listOf(QuickSearchEntity(name = "A", keyword = "a-updated", sortOrder = 1)))

        assertEquals(2, dao.count())
        assertEquals(listOf("A", "B"), dao.observeAll().first().map { it.name })
        assertEquals("a-updated", dao.getAll().first().keyword)

        dao.replaceAll(listOf(QuickSearchEntity(name = "C", keyword = "c", sortOrder = 0)))
        assertEquals(listOf("C"), dao.observeAll().first().map { it.name })
        assertEquals(1, dao.deleteByName("C"))
        assertTrue(dao.getAll().isEmpty())
    }

    @Test
    fun tagDefinitionsSupportNamespaceAndPrefixQueries() = runBlocking {
        val dao = db.tagDefinitionDao()
        dao.upsertAll(
            listOf(
                TagDefinitionEntity(namespace = "artist", tag = "foo", cachedAt = 100L),
                TagDefinitionEntity(namespace = "artist", tag = "foobar", cachedAt = 100L),
                TagDefinitionEntity(namespace = "female", tag = "foofemale", cachedAt = 100L),
                TagDefinitionEntity(namespace = "", tag = "solo", cachedAt = 100L),
            ),
        )
        assertEquals(
            listOf("foo", "foobar"),
            dao.observeByNamespace("artist", limit = 10).first().map { it.tag },
        )
        assertEquals(
            listOf("solo"),
            dao.observeByTagPrefix("so", limit = 10).first().map { it.tag },
        )
        assertEquals(
            listOf("artist:foo", "artist:foobar", "female:foofemale"),
            dao.observeByTagPrefix("foo", limit = 10).first()
                .map { "${it.namespace}:${it.tag}" },
        )
        assertEquals(4, dao.count())
        dao.clear()
        assertEquals(0, dao.count())
    }

    @Test
    fun clearCacheOnlyRemovesCacheTables() = runBlocking {
        DatabaseTestSupport.seedAllTables(db)
        val maintenance = db.maintenanceDao()

        maintenance.clearCache()

        // Cache-class tables are empty.
        assertEquals(0, db.gallerySummaryDao().count())
        assertEquals(0, db.galleryDetailDao().count())
        assertEquals(0, db.searchHistoryDao().count())
        assertEquals(0, db.quickSearchDao().count())
        assertEquals(0, db.tagDefinitionDao().count())

        // User data survives.
        assertEquals(1, db.historyDao().count())
        assertEquals(1, db.bookmarkDao().observeCount().first())
        assertEquals(1, db.favoriteDao().getFolders().size)
        assertEquals(1, db.favoriteDao().count())
        assertEquals(1, db.subscriptionDao().count())
        assertEquals(1, db.uploaderBlockDao().count())

        // Downloads survive.
        val tasks = db.downloadDao().observeTasks().first()
        assertEquals(1, tasks.size)
        assertEquals(2, db.downloadDao().countPages(tasks.single().id))
        assertEquals(2, db.downloadDao().getLabels().size)
    }

    @Test
    fun clearUserDataOnlyRemovesUserTables() = runBlocking {
        DatabaseTestSupport.seedAllTables(db)
        val maintenance = db.maintenanceDao()

        maintenance.clearUserData()

        // User-data tables are empty.
        assertEquals(0, db.historyDao().count())
        assertEquals(0, db.bookmarkDao().observeCount().first())
        assertEquals(0, db.favoriteDao().count())
        assertTrue(db.favoriteDao().getFolders().isEmpty())
        assertEquals(0, db.subscriptionDao().count())
        assertEquals(0, db.uploaderBlockDao().count())

        // Cache survives.
        assertEquals(1, db.gallerySummaryDao().count())
        assertEquals(1, db.galleryDetailDao().count())
        assertEquals(1, db.searchHistoryDao().count())
        assertEquals(1, db.quickSearchDao().count())
        assertEquals(1, db.tagDefinitionDao().count())

        // Downloads survive.
        val tasks = db.downloadDao().observeTasks().first()
        assertEquals(1, tasks.size)
        assertEquals(2, db.downloadDao().countPages(tasks.single().id))
        assertEquals(2, db.downloadDao().getLabels().size)
    }

    @Test
    fun pruneCacheOnlyRemovesStaleCacheRowsAndKeepsOtherTablesIntact() = runBlocking {
        DatabaseTestSupport.seedAllTables(db, timestamp = 1_000L)
        val maintenance = db.maintenanceDao()
        // Fresh rows at or after the cutoff must survive.
        db.gallerySummaryDao().upsert(
            summary(1002L, "fresh", cachedAt = 2_000L, title = "Fresh summary"),
        )
        db.galleryDetailDao().upsert(
            GalleryDetailEntity(
                gid = 1002L,
                token = "fresh",
                title = "Fresh detail",
                category = "MANGA",
                cachedAt = 2_000L,
            ),
        )
        db.tagDefinitionDao().upsertAll(
            listOf(TagDefinitionEntity(namespace = "artist", tag = "fresh", cachedAt = 2_000L)),
        )
        db.searchHistoryDao().upsert(
            SearchHistoryEntity(queryKey = "kw:newer", keyword = "newer", searchedAt = 3_000L),
        )
        db.searchHistoryDao().upsert(
            SearchHistoryEntity(queryKey = "kw:newest", keyword = "newest", searchedAt = 4_000L),
        )

        val counts = maintenance.pruneCache(
            summaryCutoff = 2_000L,
            detailCutoff = 2_000L,
            tagDefinitionCutoff = 2_000L,
            maxSearchHistory = 2,
        )

        assertEquals(1, counts.summariesRemoved)
        assertEquals(1, counts.detailsRemoved)
        assertEquals(1, counts.tagDefinitionsRemoved)
        assertEquals(1, counts.searchHistoryRemoved)

        // Cache tables keep only fresh rows (cutoff is exclusive).
        assertEquals(1, db.gallerySummaryDao().count())
        assertEquals(1002L, db.gallerySummaryDao().getByGid(1002L)?.gid)
        assertNull(db.gallerySummaryDao().getByGid(1001L))
        assertEquals(1, db.galleryDetailDao().count())
        assertEquals(1002L, db.galleryDetailDao().getByGid(1002L)?.gid)
        assertEquals(1, db.tagDefinitionDao().count())
        assertEquals(
            listOf("newest", "newer"),
            db.searchHistoryDao().observeRecent(10).first().map { it.keyword },
        )
        assertEquals(1, db.quickSearchDao().count())

        // User data and downloads are untouched by cache pruning.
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
    fun clearAllDataWipesEveryTableAndRestoresDefaultLabel() = runBlocking {
        DatabaseTestSupport.seedAllTables(db)
        val maintenance = db.maintenanceDao()

        maintenance.clearAllData()

        assertEquals(0, db.gallerySummaryDao().count())
        assertEquals(0, db.galleryDetailDao().count())
        assertEquals(0, db.searchHistoryDao().count())
        assertEquals(0, db.quickSearchDao().count())
        assertEquals(0, db.tagDefinitionDao().count())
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

        // Idempotent: a second wipe keeps the restored default label intact.
        maintenance.clearAllData()
        assertEquals(1, db.downloadDao().getLabels().size)
        assertTrue(db.downloadDao().getLabels().single().isDefault)
    }

    @Test
    fun clearDownloadDataOnlyRemovesDownloadsAndKeepsDefaultLabel() = runBlocking {
        DatabaseTestSupport.seedAllTables(db)
        val taskId = db.downloadDao().observeTasks().first().single().id
        val maintenance = db.maintenanceDao()

        maintenance.clearDownloadData()

        // Download data is empty; the built-in default label remains.
        assertTrue(db.downloadDao().observeTasks().first().isEmpty())
        assertEquals(0, db.downloadDao().countPages(taskId))
        val labels = db.downloadDao().getLabels()
        assertEquals(1, labels.size)
        assertEquals(1L, labels.single().id)
        assertTrue(labels.single().isDefault)

        // Cache survives.
        assertEquals(1, db.gallerySummaryDao().count())
        assertEquals(1, db.galleryDetailDao().count())
        assertEquals(1, db.searchHistoryDao().count())
        assertEquals(1, db.quickSearchDao().count())
        assertEquals(1, db.tagDefinitionDao().count())

        // User data survives.
        assertEquals(1, db.historyDao().count())
        assertEquals(1, db.bookmarkDao().observeCount().first())
        assertEquals(1, db.favoriteDao().getFolders().size)
        assertEquals(1, db.favoriteDao().count())
        assertEquals(1, db.subscriptionDao().count())
        assertEquals(1, db.uploaderBlockDao().count())
    }
}
