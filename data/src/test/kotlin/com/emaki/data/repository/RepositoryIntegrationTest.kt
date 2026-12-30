package com.emaki.data.repository

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.emaki.core.database.EmakiDatabase
import com.emaki.core.database.entity.DownloadLabelEntity
import com.emaki.data.FakeClock
import com.emaki.data.enqueueHtml
import com.emaki.data.enqueueJson
import com.emaki.data.inMemoryDatabase
import com.emaki.data.newSiteContentSource
import com.emaki.data.successOrThrow
import com.emaki.domain.download.DownloadRepository
import com.emaki.domain.download.DownloadRequest
import com.emaki.domain.gallery.GalleryRepository
import com.emaki.domain.library.Bookmark
import com.emaki.domain.library.BookmarksRepository
import com.emaki.domain.library.FavoritesRepository
import com.emaki.domain.library.HistoryEntry
import com.emaki.domain.library.HistoryRepository
import com.emaki.domain.library.SubscriptionsRepository
import com.emaki.domain.search.SearchQuery
import com.emaki.domain.search.SearchRepository
import com.emaki.domain.toplist.TopListRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockWebServer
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
@Suppress("DEPRECATION")
class RepositoryIntegrationTest {
    @get:Rule
    val server = MockWebServer()

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var db: EmakiDatabase
    private lateinit var clock: FakeClock

    @Before
    fun setUp() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        db = inMemoryDatabase(app)
        clock = FakeClock()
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

    @Test
    fun featureCanDriveCoreRepositoriesThroughDomainInterfaces() = runBlocking {
        val source = newSiteContentSource(server, tempFolder, clock)
        val galleryRepo: GalleryRepository = GalleryRepositoryImpl(
            source,
            db.gallerySummaryDao(),
            db.galleryDetailDao(),
            clock,
        )
        val searchRepo: SearchRepository = SearchRepositoryImpl(
            source,
            db.searchHistoryDao(),
            db.tagDefinitionDao(),
            db.quickSearchDao(),
            clock,
        )
        val favoritesRepo: FavoritesRepository = FavoritesRepositoryImpl(source, db.favoriteDao(), clock)
        val historyRepo: HistoryRepository = HistoryRepositoryImpl(db.historyDao())
        val bookmarksRepo: BookmarksRepository = BookmarksRepositoryImpl(db.bookmarkDao())
        val subscriptionsRepo: SubscriptionsRepository = SubscriptionsRepositoryImpl(
            source,
            db.subscriptionDao(),
            db.gallerySummaryDao(),
            clock,
        )
        val topListRepo: TopListRepository = TopListRepositoryImpl(source, db.gallerySummaryDao(), clock)
        val downloadRepo: DownloadRepository = DownloadRepositoryImpl(db.downloadDao(), clock)

        server.enqueueHtml("gallery_list_e_minimal.html")
        server.enqueueHtml("gallery_detail.html")
        server.enqueueHtml("favorites_list.html")
        server.enqueueHtml("my_tags.html")
        server.enqueueHtml("watched_list.html")
        server.enqueueHtml("toplist_overview.html")
        server.enqueueHtml("toplist_galleries.html")
        server.enqueueHtml("gallery_list_search_new.html")
        server.enqueueJson("search_suggestions.json")

        // Home list and detail.
        assertEquals(25, galleryRepo.getHome().successOrThrow().galleries.size)
        assertEquals(25, galleryRepo.observeCachedSummaries(50).first().size)
        val detail = galleryRepo.getDetail(3101249L, "7fb0ea5a0e", forceRefresh = true).successOrThrow()
        assertEquals(28, detail.comments.size)
        assertEquals(20, detail.preview!!.items.size)

        // Favorites mirror.
        val favorites = favoritesRepo.refreshFavorites(folderIndex = 0).successOrThrow()
        assertEquals(10, favorites.folders.size)
        assertEquals(10, favoritesRepo.observeFolders().first().size)
        assertEquals(50, favoritesRepo.observeFavorites(0, 50).first().size)

        // Local user data.
        historyRepo.save(
            HistoryEntry(
                gid = 5001L,
                title = "History",
                readPage = 2,
                totalPages = 10,
                lastReadAt = 1_000L,
            ),
        ).successOrThrow()
        bookmarksRepo.save(
            Bookmark(
                gid = 5002L,
                title = "Bookmark",
                page = 4,
                createdAt = 1_000L,
                updatedAt = 1_000L,
            ),
        ).successOrThrow()
        assertEquals(1, historyRepo.observeAll().first().size)
        assertEquals(1, bookmarksRepo.observeAll().first().size)

        // Subscriptions.
        assertEquals(1, subscriptionsRepo.refreshTags().successOrThrow().size)
        assertEquals(1, subscriptionsRepo.observeTags().first().size)
        assertEquals(2, subscriptionsRepo.refreshWatched().successOrThrow().galleries.size)

        // Ranking.
        assertEquals(28, topListRepo.getOverview().successOrThrow().boards.size)
        assertEquals(50, topListRepo.getRankedGalleries(15).successOrThrow().rankings.size)

        // Search and suggestions.
        assertEquals(25, searchRepo.search(SearchQuery(keyword = "test")).successOrThrow().galleries.size)
        assertEquals(3, searchRepo.suggestions("gla").successOrThrow().size)

        // Download enqueue contract.
        val firstEnqueue = downloadRepo.enqueue(
            DownloadRequest(gid = 6001L, token = "dl", title = "Download me", pageCount = 12),
        ).successOrThrow()
        assertFalse(firstEnqueue.alreadyQueued)
        val duplicateEnqueue = downloadRepo.enqueue(
            DownloadRequest(gid = 6001L, token = "dl", title = "Download me", pageCount = 12),
        ).successOrThrow()
        assertTrue(duplicateEnqueue.alreadyQueued)
        assertEquals(firstEnqueue.taskId, duplicateEnqueue.taskId)

        // Cache cleanup must never remove user data or downloads.
        db.maintenanceDao().clearCache()
        assertTrue(galleryRepo.observeCachedSummaries(50).first().isEmpty())
        assertNull(galleryRepo.cachedDetail(3101249L).successOrThrow())
        assertEquals(1, historyRepo.observeAll().first().size)
        assertEquals(1, bookmarksRepo.observeAll().first().size)
        assertEquals(10, favoritesRepo.observeFolders().first().size)
        assertEquals(50, favoritesRepo.observeFavorites(0, 100).first().size)
        assertEquals(1, subscriptionsRepo.observeTags().first().size)
        assertEquals(1, db.downloadDao().observeTasks().first().size)
    }
}
