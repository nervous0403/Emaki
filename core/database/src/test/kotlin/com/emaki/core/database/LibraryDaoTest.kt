package com.emaki.core.database

import android.app.Application
import app.cash.turbine.test
import com.emaki.core.database.dao.FolderGalleryCount
import com.emaki.core.database.entity.BookmarkEntity
import com.emaki.core.database.entity.FavoriteFolderEntity
import com.emaki.core.database.entity.FavoriteGalleryEntity
import com.emaki.core.database.entity.HistoryEntryEntity
import com.emaki.core.database.entity.SubscriptionEntity
import com.emaki.core.database.entity.UploaderBlockEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [36])
class LibraryDaoTest {
    private lateinit var db: EmakiDatabase

    @Before
    fun setUp() {
        db = DatabaseTestSupport.inMemory()
    }

    @After
    fun tearDown() {
        db.close()
    }

    private fun folder(index: Int, name: String, count: Int = 0) = FavoriteFolderEntity(
        folderIndex = index,
        name = name,
        galleryCount = count,
        updatedAt = 100L,
    )

    private fun favorite(
        gid: Long,
        token: String,
        folderIndex: Int,
        title: String,
        favoritedAt: Long? = null,
    ) = FavoriteGalleryEntity(
        gid = gid,
        token = token,
        folderIndex = folderIndex,
        title = title,
        favoritedAt = favoritedAt,
        syncedAt = 100L,
    )

    @Test
    fun historyObserveByGidTracksInsertProgressAndDelete() = runBlocking {
        val dao = db.historyDao()
        dao.observeByGid(1001L).test {
            assertNull(awaitItem())

            dao.upsert(
                HistoryEntryEntity(
                    gid = 1001L,
                    title = "Alpha",
                    readPage = 2,
                    totalPages = 24,
                    lastReadAt = 1_000L,
                ),
            )
            val inserted = awaitItem()
            assertEquals("Alpha", inserted?.title)
            assertEquals(2, inserted?.readPage)

            dao.upsert(inserted!!.copy(readPage = 12, lastReadAt = 2_000L))
            val updated = awaitItem()
            assertEquals(12, updated?.readPage)
            assertEquals(2_000L, updated?.lastReadAt)

            assertEquals(1, dao.deleteByGid(1001L))
            assertNull(awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun historyQueriesOrderByLastReadAndCount() = runBlocking {
        val dao = db.historyDao()
        dao.upsertAll(
            listOf(
                HistoryEntryEntity(gid = 1L, title = "Old", lastReadAt = 100L),
                HistoryEntryEntity(gid = 2L, title = "Newest", lastReadAt = 300L),
                HistoryEntryEntity(gid = 3L, title = "Middle", lastReadAt = 200L),
            ),
        )
        assertEquals(listOf(2L, 3L, 1L), dao.observeAll().first().map { it.gid })
        assertEquals(listOf(2L, 3L), dao.observeRecent(2).first().map { it.gid })
        assertEquals(3, dao.observeCount().first())
        assertEquals("Middle", dao.getByGid(3L)?.title)
        dao.clear()
        assertTrue(dao.observeAll().first().isEmpty())
    }

    @Test
    fun historyReadProgressProjectionSkipsUnreadEntriesAndClampsOnUpdate() = runBlocking {
        val dao = db.historyDao()
        dao.upsertAll(
            listOf(
                HistoryEntryEntity(gid = 1L, title = "Reading", readPage = 6, totalPages = 24, lastReadAt = 100L),
                HistoryEntryEntity(gid = 2L, title = "Finished", readPage = 30, totalPages = 30, lastReadAt = 200L),
                HistoryEntryEntity(gid = 3L, title = "Never opened", readPage = 0, totalPages = 0, lastReadAt = 300L),
                HistoryEntryEntity(gid = 4L, title = "Zero read", readPage = 0, totalPages = 12, lastReadAt = 400L),
            ),
        )

        val rows = dao.observeReadProgress().first().associateBy { it.gid }
        assertEquals(setOf(1L, 2L), rows.keys)
        assertEquals(6, rows.getValue(1L).readPage)
        assertEquals(24, rows.getValue(1L).totalPages)
        assertEquals(30, rows.getValue(2L).readPage)

        dao.upsert(
            HistoryEntryEntity(gid = 1L, title = "Reading", readPage = 24, totalPages = 24, lastReadAt = 500L),
        )
        assertEquals(
            24,
            dao.observeReadProgress().first().first { it.gid == 1L }.readPage,
        )

        dao.deleteByGid(1L)
        assertEquals(listOf(2L), dao.observeReadProgress().first().map { it.gid })
    }

    @Test
    fun historyUpsertAndTrimKeepsNewestEntriesAndPrunesOldest() = runBlocking {
        val dao = db.historyDao()
        dao.upsertAll(
            listOf(
                HistoryEntryEntity(gid = 1L, title = "One", lastReadAt = 100L),
                HistoryEntryEntity(gid = 2L, title = "Two", lastReadAt = 200L),
                HistoryEntryEntity(gid = 3L, title = "Three", lastReadAt = 200L),
            ),
        )

        dao.upsertAndTrim(
            HistoryEntryEntity(gid = 4L, title = "Four", lastReadAt = 300L),
            maxEntries = 3,
        )

        // Newest three by last_read_at DESC, gid DESC: 4, 3, 2.
        assertEquals(listOf(4L, 3L, 2L), dao.observeAll().first().map { it.gid })
        assertEquals(1, dao.pruneToLimit(2))
        assertEquals(listOf(4L, 3L), dao.observeAll().first().map { it.gid })
        assertEquals(0, dao.pruneToLimit(5))
        assertEquals(2, dao.count())
    }

    @Test
    fun bookmarksKeyByGidAndPageAndClear() = runBlocking {
        val dao = db.bookmarkDao()
        dao.upsert(BookmarkEntity(gid = 1L, title = "A", page = 4, createdAt = 10L, updatedAt = 10L))
        dao.upsert(BookmarkEntity(gid = 2L, title = "B", page = 1, createdAt = 20L, updatedAt = 20L))
        dao.upsert(BookmarkEntity(gid = 1L, title = "A2", page = 8, createdAt = 11L, updatedAt = 11L))
        assertEquals(listOf(2L to 1, 1L to 8, 1L to 4), dao.observeAll().first().map { it.gid to it.page })
        assertEquals(3, dao.observeCount().first())
        assertEquals(listOf(4, 8), dao.observeByGid(1L).first().map { it.page })

        dao.upsert(
            BookmarkEntity(
                gid = 1L,
                title = "A2 edited",
                page = 8,
                color = "PLUM",
                createdAt = 11L,
                updatedAt = 30L,
            ),
        )
        val updated = dao.getByGidAndPage(1L, 8)
        assertEquals("A2 edited", updated?.title)
        assertEquals("PLUM", updated?.color)
        assertEquals(3, dao.observeAll().first().size)

        assertEquals(1, dao.deleteByGidAndPage(1L, 4))
        assertNull(dao.getByGidAndPage(1L, 4))
        assertEquals(1, dao.deleteByGid(1L))
        assertTrue(dao.observeAll().first().single().gid == 2L)
        dao.clear()
        assertTrue(dao.observeAll().first().isEmpty())
    }

    @Test
    fun favoritesQueryByFolderAndAggregateFolderCounts() = runBlocking {
        val dao = db.favoriteDao()
        dao.upsertFolders(
            listOf(
                folder(0, "Favorites 0", 1),
                folder(1, "Manga", 0),
                folder(5, "To read", 2),
            ),
        )
        dao.upsertGalleries(
            listOf(
                favorite(10L, "a", 0, "Zero", favoritedAt = 100L),
                favorite(11L, "b", 5, "Five newest", favoritedAt = 200L),
                favorite(12L, "c", 5, "Five older", favoritedAt = 150L),
            ),
        )

        assertEquals(
            listOf(FolderGalleryCount(0, 1), FolderGalleryCount(5, 2)),
            dao.observeFolderCounts().first(),
        )
        assertEquals(
            listOf(11L, 12L),
            dao.observeGalleries(folderIndex = 5, limit = 10, offset = 0).first().map { it.gid },
        )
        assertEquals(
            listOf(11L, 12L, 10L),
            dao.observeGalleries(folderIndex = null, limit = 10, offset = 0).first().map { it.gid },
        )
        assertEquals(
            listOf(12L, 10L),
            dao.observeGalleries(folderIndex = null, limit = 2, offset = 1).first().map { it.gid },
        )
        assertEquals("Five newest", dao.getByGidAndToken(11L, "b")?.title)
        assertEquals("Five newest", dao.observeByGid(11L).first()?.title)
        assertEquals(3, dao.count())
    }

    @Test
    fun replacingFoldersMovesOrphanedFavoritesToDefaultFolder() = runBlocking {
        val dao = db.favoriteDao()
        dao.upsertFolders(listOf(folder(0, "Favorites 0"), folder(5, "To read")))
        dao.upsertGalleries(
            listOf(
                favorite(21L, "a", 0, "Stay"),
                favorite(22L, "b", 5, "Moves back"),
            ),
        )

        dao.replaceFolders(listOf(folder(0, "Favorites 0")))

        assertEquals(listOf(0), dao.getFolders().map { it.folderIndex })
        assertEquals(0, dao.getByGidAndToken(22L, "b")?.folderIndex)
        assertEquals(0, dao.getByGidAndToken(21L, "a")?.folderIndex)
        assertEquals(2, dao.count())
        assertTrue(dao.observeGalleries(folderIndex = 5, limit = 10, offset = 0).first().isEmpty())
    }

    @Test
    fun favoritesUpsertByGidTokenDeleteAndClear() = runBlocking {
        val dao = db.favoriteDao()
        dao.upsertFolders(listOf(folder(0, "Favorites 0")))
        dao.upsertGallery(favorite(31L, "a", 0, "Original"))
        dao.upsertGallery(favorite(31L, "a", 0, "Renamed"))
        assertEquals(1, dao.count())
        assertEquals("Renamed", dao.getByGidAndToken(31L, "a")?.title)

        dao.upsertGalleries(
            listOf(
                favorite(32L, "b", 0, "Second"),
                favorite(33L, "c", 0, "Third"),
            ),
        )
        assertEquals(1, dao.deleteGallery(31L, "a"))
        assertEquals(2, dao.count())
        assertEquals(2, dao.deleteGalleriesInFolder(0))
        assertEquals(0, dao.count())

        dao.clearAll()
        assertTrue(dao.getFolders().isEmpty())
        assertEquals(0, dao.count())
    }

    @Test
    fun favoritesBulkMoveDeleteAndFolderCountAdjustments() = runBlocking {
        val dao = db.favoriteDao()
        dao.upsertFolders(listOf(folder(0, "Favorites 0", 2), folder(5, "To read", 1)))
        dao.upsertGalleries(
            listOf(
                favorite(41L, "a", 0, "One"),
                favorite(42L, "b", 0, "Two"),
                favorite(43L, "c", 5, "Three"),
            ),
        )

        assertEquals(listOf(41L, 42L), dao.getGalleriesByGids(listOf(41L, 42L, 99L)).map { it.gid }.sorted())
        assertEquals(1, dao.moveGalleriesByGids(listOf(41L), targetFolder = 5, syncedAt = 200L))
        assertEquals(5, dao.getByGidAndToken(41L, "a")?.folderIndex)
        assertEquals(200L, dao.getByGidAndToken(41L, "a")?.syncedAt)

        assertEquals(1, dao.moveGallery(42L, "b", folderIndex = 5, syncedAt = 300L))
        assertEquals(5, dao.getByGidAndToken(42L, "b")?.folderIndex)

        assertEquals(1, dao.adjustFolderCount(0, -1))
        assertEquals(1, dao.adjustFolderCount(5, 2))
        val folders = dao.getFolders().associateBy { it.folderIndex }
        assertEquals(1, folders[0]?.galleryCount)
        assertEquals(3, folders[5]?.galleryCount)
        assertEquals(1, dao.adjustFolderCount(0, -10))
        assertEquals(0, dao.getFolders().first { it.folderIndex == 0 }.galleryCount)

        assertEquals(2, dao.deleteGalleriesByGids(listOf(41L, 43L)))
        assertEquals(1, dao.count())
        assertEquals("Two", dao.getByGidAndToken(42L, "b")?.title)
    }

    @Test
    fun subscriptionsReplaceAllReplacesWatchedTags() = runBlocking {
        val dao = db.subscriptionDao()
        dao.replaceAll(
            listOf(
                SubscriptionEntity(namespace = "artist", tag = "beta", name = "Beta", weight = 5, updatedAt = 10L),
                SubscriptionEntity(namespace = "artist", tag = "alpha", name = "Alpha", weight = 5, updatedAt = 10L),
                SubscriptionEntity(namespace = "", tag = "solo", name = "Solo", weight = 1, updatedAt = 10L),
            ),
        )
        assertEquals(listOf("alpha", "beta", "solo"), dao.observeAll().first().map { it.tag })
        assertEquals(3, dao.count())

        dao.replaceAll(
            listOf(SubscriptionEntity(namespace = "", tag = "solo", name = "Solo v2", updatedAt = 20L)),
        )
        assertEquals(listOf("solo"), dao.observeAll().first().map { it.tag })
        assertEquals("Solo v2", dao.observeAll().first().single().name)
        assertEquals(1, dao.count())

        assertEquals(1, dao.delete("", "solo"))
        assertEquals(0, dao.count())
    }

    @Test
    fun uploaderBlocksToggleAndObserve() = runBlocking {
        val dao = db.uploaderBlockDao()
        dao.upsert(UploaderBlockEntity(uploader = "foo", createdAt = 10L))
        dao.upsert(UploaderBlockEntity(uploader = "bar", createdAt = 20L))

        assertTrue(dao.isBlocked("foo"))
        assertFalse(dao.isBlocked("baz"))
        assertEquals(listOf("bar", "foo"), dao.observeAll().first().map { it.uploader })
        assertEquals(2, dao.count())

        dao.observeIsBlocked("foo").test {
            assertTrue(awaitItem())
            assertEquals(1, dao.delete("foo"))
            assertFalse(awaitItem())
            cancelAndIgnoreRemainingEvents()
        }

        assertEquals(1, dao.count())
        dao.clear()
        assertEquals(0, dao.count())
    }
}
