package com.emaki.data.repository

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.emaki.core.common.result.AppError
import com.emaki.core.database.EmakiDatabase
import com.emaki.core.database.entity.DownloadLabelEntity
import com.emaki.core.network.CookieStore
import com.emaki.core.network.SessionProbeConfig
import com.emaki.data.FakeClock
import com.emaki.data.FakeConnectivity
import com.emaki.data.enqueueHtml
import com.emaki.data.enqueueHtmlBody
import com.emaki.data.enqueueJson
import com.emaki.data.failureOrThrow
import com.emaki.data.inMemoryDatabase
import com.emaki.data.newCookieStore
import com.emaki.data.newSiteContentSource
import com.emaki.data.newSiteContext
import com.emaki.data.remote.SiteContentSource
import com.emaki.data.successOrThrow
import com.emaki.domain.account.AccountRepository
import com.emaki.domain.account.SessionState
import com.emaki.domain.download.DownloadRepository
import com.emaki.domain.download.DownloadRequest
import com.emaki.domain.gallery.GalleryRepository
import com.emaki.domain.library.Bookmark
import com.emaki.domain.library.BookmarksRepository
import com.emaki.domain.library.FavoritesRepository
import com.emaki.domain.library.HistoryRepository
import com.emaki.domain.library.ReadingProgress
import com.emaki.domain.library.SubscriptionsRepository
import com.emaki.domain.search.SearchQuery
import com.emaki.domain.search.SearchRepository
import com.emaki.domain.search.TagSuggestion
import com.emaki.domain.toplist.TopListRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
class OfflinePolicyTest {
    @get:Rule
    val server = MockWebServer()

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var db: EmakiDatabase
    private lateinit var clock: FakeClock
    private lateinit var connectivity: FakeConnectivity
    private lateinit var source: SiteContentSource
    private lateinit var accountCookieStore: CookieStore
    private lateinit var galleryRepo: GalleryRepository
    private lateinit var searchRepo: SearchRepository
    private lateinit var favoritesRepo: FavoritesRepository
    private lateinit var subscriptionsRepo: SubscriptionsRepository
    private lateinit var topListRepo: TopListRepository
    private lateinit var historyRepo: HistoryRepository
    private lateinit var bookmarksRepo: BookmarksRepository
    private lateinit var downloadRepo: DownloadRepository
    private lateinit var accountRepo: AccountRepository

    @Before
    fun setUp() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        db = inMemoryDatabase(app)
        clock = FakeClock()
        connectivity = FakeConnectivity(online = true)
        source = newSiteContentSource(server, tempFolder, clock, connectivity)
        galleryRepo = GalleryRepositoryImpl(source, db.gallerySummaryDao(), db.galleryDetailDao(), clock)
        searchRepo = SearchRepositoryImpl(
            source,
            db.searchHistoryDao(),
            db.tagDefinitionDao(),
            db.quickSearchDao(),
            clock,
        )
        favoritesRepo = FavoritesRepositoryImpl(source, db.favoriteDao(), clock)
        subscriptionsRepo = SubscriptionsRepositoryImpl(
            source,
            db.subscriptionDao(),
            db.gallerySummaryDao(),
            clock,
        )
        topListRepo = TopListRepositoryImpl(source, db.gallerySummaryDao(), clock)
        historyRepo = HistoryRepositoryImpl(db.historyDao(), clock)
        bookmarksRepo = BookmarksRepositoryImpl(db.bookmarkDao())
        downloadRepo = DownloadRepositoryImpl(db.downloadDao(), clock)
        accountCookieStore = newCookieStore(tempFolder, clock)
        accountRepo = AccountRepositoryImpl(
            siteContext = newSiteContext(server, accountCookieStore, clock),
            probeConfig = SessionProbeConfig(
                eHomeUrl = server.url("/home.php").toString(),
                exHomeUrl = server.url("/ex/").toString(),
            ),
            connectivity = connectivity,
        )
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
    fun remoteCallsFailFastWithOfflineErrorWithoutNetworkRequests() = runBlocking {
        connectivity.online = false

        assertTrue(galleryRepo.getHome().failureOrThrow() is AppError.Offline)
        assertTrue(galleryRepo.getDetail(1L, "tok").failureOrThrow() is AppError.Offline)
        assertTrue(searchRepo.search(SearchQuery(keyword = "query")).failureOrThrow() is AppError.Offline)
        assertTrue(favoritesRepo.refreshFavorites().failureOrThrow() is AppError.Offline)
        assertTrue(subscriptionsRepo.refreshTags().failureOrThrow() is AppError.Offline)
        assertTrue(subscriptionsRepo.refreshWatched().failureOrThrow() is AppError.Offline)
        assertTrue(topListRepo.getOverview().failureOrThrow() is AppError.Offline)
        assertTrue(accountRepo.refreshSession().failureOrThrow() is AppError.Offline)
        assertEquals(0, server.requestCount)
    }

    @Test
    fun libraryReadsUseSnapshotsWhileOfflineAndLocalWritesStillWork() = runBlocking {
        server.enqueueHtml("gallery_list_e_minimal.html")
        server.enqueueHtml("favorites_list.html")
        server.enqueueHtml("my_tags.html")
        server.enqueueHtml("watched_list.html")
        assertEquals(25, galleryRepo.getHome().successOrThrow().galleries.size)
        favoritesRepo.refreshFavorites(folderIndex = 0).successOrThrow()
        subscriptionsRepo.refreshTags().successOrThrow()
        subscriptionsRepo.refreshWatched().successOrThrow()
        val requestsBeforeOffline = server.requestCount

        connectivity.online = false

        assertTrue(galleryRepo.getHome().failureOrThrow() is AppError.Offline)
        assertTrue(favoritesRepo.refreshFavorites(folderIndex = 0).failureOrThrow() is AppError.Offline)
        assertTrue(subscriptionsRepo.refreshTags().failureOrThrow() is AppError.Offline)
        assertTrue(subscriptionsRepo.refreshWatched().failureOrThrow() is AppError.Offline)
        assertEquals(requestsBeforeOffline, server.requestCount)

        // Room mirrors remain readable offline: 25 home summaries + 2 watched galleries.
        assertEquals(27, galleryRepo.observeCachedSummaries(50).first().size)
        assertEquals(11, favoritesRepo.observeFolders().first().size)
        assertEquals(50, favoritesRepo.observeFavorites(0, 50).first().size)
        assertEquals(1, subscriptionsRepo.observeTags().first().size)

        // Local user data keeps working offline.
        val recorded = historyRepo.recordProgress(
            ReadingProgress(gid = 7001L, title = "Offline read", readPage = 4, totalPages = 12),
        ).successOrThrow()
        assertEquals(4, recorded.readPage)
        assertTrue(historyRepo.observeAll().first().any { it.gid == 7001L && it.readPage == 4 })

        bookmarksRepo.save(
            Bookmark(
                gid = 7002L,
                title = "Offline bookmark",
                page = 2,
                createdAt = clock.nowMillis,
                updatedAt = clock.nowMillis,
            ),
        ).successOrThrow()
        assertTrue(bookmarksRepo.observeAll().first().any { it.gid == 7002L })

        val enqueued = downloadRepo.enqueue(
            DownloadRequest(gid = 7003L, token = "off", title = "Offline download", pageCount = 5),
        ).successOrThrow()
        assertFalse(enqueued.alreadyQueued)
    }

    @Test
    fun searchSuggestionsFallBackToCachedTagDefinitionsWhenOffline() = runBlocking {
        server.enqueueJson("search_suggestions.json")
        val online = searchRepo.suggestions("gla").successOrThrow()
        assertEquals(3, online.size)
        val requestsBeforeOffline = server.requestCount

        connectivity.online = false
        val offline = searchRepo.suggestions("gla").successOrThrow()

        // Local fallback matches cached tags by prefix: only "glasses" starts with "gla".
        assertEquals(listOf(TagSuggestion(namespace = "female", tag = "glasses")), offline)
        assertEquals(requestsBeforeOffline, server.requestCount)
        assertTrue(searchRepo.suggestions("nomatch").failureOrThrow() is AppError.Offline)
    }

    @Test
    fun accountOfflineRefreshKeepsSessionStateAndCookies() = runBlocking {
        accountCookieStore.saveIdentityCookies("42", "hash", "ig")
        server.enqueueHtmlBody("<html><body><p>You are currently logged in as: tester</p></body></html>")
        server.enqueueHtmlBody("<html><body>ExHentai front page</body></html>")
        assertEquals(SessionState.LOGGED_IN, accountRepo.refreshSession().successOrThrow())
        val cookiesBefore = accountCookieStore.all()
        val requestsBeforeOffline = server.requestCount

        connectivity.online = false

        assertTrue(accountRepo.refreshSession().failureOrThrow() is AppError.Offline)
        assertEquals(requestsBeforeOffline, server.requestCount)
        assertEquals(SessionState.LOGGED_IN, accountRepo.sessionState.first())
        assertTrue(accountRepo.isSignedIn())
        assertEquals(cookiesBefore, accountCookieStore.all())
    }
}
