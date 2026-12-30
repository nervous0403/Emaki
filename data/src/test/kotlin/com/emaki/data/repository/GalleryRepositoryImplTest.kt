package com.emaki.data.repository

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import app.cash.turbine.test
import com.emaki.core.common.result.AppError
import com.emaki.core.database.EmakiDatabase
import com.emaki.core.database.entity.GalleryDetailEntity
import com.emaki.data.FakeClock
import com.emaki.data.enqueueHtml
import com.emaki.data.enqueueHtmlBody
import com.emaki.data.enqueueJsonBody
import com.emaki.data.enqueueStatus
import com.emaki.data.failureOrThrow
import com.emaki.data.inMemoryDatabase
import com.emaki.data.newSiteContentSource
import com.emaki.data.readFixture
import com.emaki.data.remote.SiteContentSource
import com.emaki.data.successOrThrow
import com.emaki.domain.event.DailyEvent
import com.emaki.domain.event.DailyEventNotifier
import com.emaki.domain.gallery.ArchiveOptionKind
import com.emaki.domain.gallery.GalleryCategory
import com.emaki.domain.gallery.GalleryDetail
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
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

@RunWith(RobolectricTestRunner::class)
@org.robolectric.annotation.ConscryptMode(org.robolectric.annotation.ConscryptMode.Mode.OFF)
@Config(application = Application::class, sdk = [36])
@Suppress("DEPRECATION")
class GalleryRepositoryImplTest {
    @get:Rule
    val server = MockWebServer()

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var db: EmakiDatabase
    private lateinit var clock: FakeClock
    private lateinit var source: SiteContentSource
    private lateinit var repository: GalleryRepositoryImpl

    @Before
    fun setUp() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        db = inMemoryDatabase(app)
        clock = FakeClock()
        source = newSiteContentSource(server, tempFolder, clock)
        repository = GalleryRepositoryImpl(
            source = source,
            summaryDao = db.gallerySummaryDao(),
            detailDao = db.galleryDetailDao(),
            clock = clock,
            detailTtlMillis = DETAIL_TTL,
        )
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun homePageCachesSummariesAndExposesCachedFlow() = runBlocking {
        server.enqueueHtml("gallery_list_e_minimal.html")

        val page = repository.getHome().successOrThrow()

        assertEquals(25, page.galleries.size)
        val first = page.galleries.first()
        assertEquals(1392268L, first.gid)
        assertEquals("7ff56437fa", first.token)
        assertEquals("[NekoNiwa] Stomach-filling Activity", first.title)
        assertEquals(GalleryCategory.NON_H, first.category)
        assertEquals(26, first.pageCount)
        assertTrue(page.pagination.hasNext)
        assertEquals("/", server.takeRequest().path)

        assertEquals(25, db.gallerySummaryDao().count())
        val cached = repository.observeCachedSummaries(50).first()
        assertEquals(25, cached.size)
        val cachedFirst = cached.first { it.gid == 1392268L }
        assertEquals(first.title, cachedFirst.title)
        assertEquals(first.category, cachedFirst.category)
        assertEquals(first.rating, cachedFirst.rating)
        assertEquals(first.thumbUrl, cachedFirst.thumbUrl)
        assertEquals(first.tags, cachedFirst.tags)
    }

    @Test
    fun homeRefreshFailureKeepsCachedSummariesAndReturnsRetryableError() = runBlocking {
        server.enqueueHtml("gallery_list_e_minimal.html")
        repository.getHome().successOrThrow()

        server.enqueueStatus(500)
        val error = repository.getHome().failureOrThrow()

        assertTrue(error is AppError.Http)
        assertEquals(500, (error as AppError.Http).code)
        assertTrue(error.retryable)
        assertEquals(25, db.gallerySummaryDao().count())
        assertEquals(25, repository.observeCachedSummaries(50).first().size)
    }

    @Test
    fun detailCacheHitWithinTtlSkipsNetworkAndKeepsCachedTags() = runBlocking {
        db.galleryDetailDao().upsert(
            GalleryDetailEntity(
                gid = 10L,
                token = "tok",
                title = "Cached title",
                category = "MANGA",
                rating = 4.0,
                isFavorited = true,
                tagsJson = """[{"namespace":"artist","tags":["foo"]}]""",
                cachedAt = clock.nowMillis - 1_000L,
            ),
        )

        val detail = repository.getDetail(10L, "tok").successOrThrow()

        assertEquals("Cached title", detail.title)
        assertEquals(4.0, detail.rating!!, 0.0)
        assertTrue(detail.isFavorited)
        assertEquals(1, detail.tags.size)
        assertEquals("artist", detail.tags.single().namespace)
        assertEquals(listOf("foo"), detail.tags.single().tags)
        assertNull(detail.preview)
        assertTrue(detail.comments.isEmpty())
        assertNull(detail.apiKey)
        assertEquals(0, server.requestCount)
        assertEquals("Cached title", repository.observeCachedDetail(10L).first()?.title)
        assertEquals("Cached title", repository.cachedDetail(10L).successOrThrow()?.title)
    }

    @Test
    fun detailCacheExpiresAndRefreshesFromNetworkWhileUpdatingCache() = runBlocking {
        val gid = 3101249L
        val token = "7fb0ea5a0e"
        db.galleryDetailDao().upsert(
            GalleryDetailEntity(
                gid = gid,
                token = token,
                title = "Stale title",
                cachedAt = clock.nowMillis - DETAIL_TTL - 1L,
            ),
        )
        server.enqueueHtml("gallery_detail.html")

        val detail = repository.getDetail(gid, token).successOrThrow()

        assertEquals("[DMM.com] Flower Knight Girl (event CG) 2022.11～", detail.title)
        assertEquals(838, detail.pageCount)
        assertEquals(4596468L, detail.apiUid)
        assertNotNull(detail.apiKey)
        assertEquals(5, detail.tags.size)
        assertEquals(42, detail.previewPages)
        assertNotNull(detail.preview)
        assertEquals(20, detail.preview!!.items.size)
        assertEquals(28, detail.comments.size)
        assertEquals(1, server.requestCount)

        val cached = db.galleryDetailDao().getByGid(gid)!!
        assertEquals(clock.nowMillis, cached.cachedAt)
        assertEquals(detail.title, cached.title)
        val cachedDomain = repository.cachedDetail(gid).successOrThrow()!!
        assertEquals(detail.title, cachedDomain.title)
        assertEquals(5, cachedDomain.tags.size)
        assertNull(cachedDomain.apiKey)
    }

    @Test
    fun detailRefreshFailureKeepsCacheAndMapsErrors() = runBlocking {
        val gid = 20L
        val token = "tok"
        db.galleryDetailDao().upsert(
            GalleryDetailEntity(
                gid = gid,
                token = token,
                title = "Cached fallback",
                cachedAt = clock.nowMillis - DETAIL_TTL - 1L,
            ),
        )

        server.enqueueStatus(500)
        val httpError = repository.getDetail(gid, token, forceRefresh = true).failureOrThrow()
        assertTrue(httpError is AppError.Http && (httpError as AppError.Http).code == 500)
        assertTrue(httpError.retryable)
        assertEquals(1, server.requestCount)
        assertEquals("Cached fallback", repository.cachedDetail(gid).successOrThrow()?.title)

        server.enqueueHtml("restricted_login.html")
        assertTrue(repository.getDetail(gid, token, forceRefresh = true).failureOrThrow() is AppError.AuthRequired)

        server.enqueueHtml("restricted_captcha.html")
        assertTrue(repository.getDetail(gid, token, forceRefresh = true).failureOrThrow() is AppError.SiteChallenge)

        server.enqueueHtml("gallery_detail_unavailable.html")
        val unavailable = repository.getDetail(gid, token, forceRefresh = true).failureOrThrow()
        assertTrue(unavailable is AppError.Parse)
        assertEquals("gallery", (unavailable as AppError.Parse).pageType)
        assertEquals(listOf("gallery_unavailable"), unavailable.missingFields)

        server.enqueueHtmlBody("<html><body>broken page</body></html>")
        val malformed = repository.getDetail(gid, token, forceRefresh = true).failureOrThrow()
        assertTrue(malformed is AppError.Parse)
        assertEquals("gallery_detail", (malformed as AppError.Parse).pageType)
        assertTrue(malformed.missingFields.contains("gid"))
        assertEquals("Cached fallback", repository.cachedDetail(gid).successOrThrow()?.title)
    }

    @Test
    fun previewAndCommentsUseUrlBuilderAndParsers() = runBlocking {
        server.enqueueHtml("gallery_preview_multipage.html")
        val preview = repository.getPreview(2217617L, "36d9cc5391", previewPage = 2).successOrThrow()
        assertEquals(40, preview.items.size)
        assertEquals(1, preview.items.first().pageNumber)
        assertEquals(10, preview.pagination.totalPages)
        assertTrue(preview.pagination.hasNext)
        assertEquals("/g/2217617/36d9cc5391/?p=2", server.takeRequest().path)

        server.enqueueHtml("gallery_detail.html")
        val comments = repository.getComments(3101249L, "7fb0ea5a0e", allComments = true).successOrThrow()
        assertEquals(28, comments.comments.size)
        assertEquals("longshenadu", comments.comments.first().user)
        assertTrue(comments.comments.first().isUploaderComment)
        assertEquals("/g/3101249/7fb0ea5a0e/?hc=1", server.takeRequest().path)

        server.enqueueHtml("restricted_login.html")
        assertTrue(repository.getPreview(2217617L, "36d9cc5391").failureOrThrow() is AppError.AuthRequired)
    }

    @Test
    fun cachedDetailFlowEmitsUpdates() = runBlocking {
        repository.observeCachedDetail(30L).test {
            assertNull(awaitItem())
            db.galleryDetailDao().upsert(
                GalleryDetailEntity(gid = 30L, token = "tok", title = "First", cachedAt = 100L),
            )
            assertEquals("First", awaitItem()?.title)
            db.galleryDetailDao().upsert(
                GalleryDetailEntity(gid = 30L, token = "tok", title = "Second", cachedAt = 200L),
            )
            assertEquals("Second", awaitItem()?.title)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun rateGalleryUsesLiveDetailCredentialsAndParsesResponse() = runBlocking {
        val signedRepo = GalleryRepositoryImpl(
            newSiteContentSource(server, tempFolder, clock, signedIn = true),
            db.gallerySummaryDao(),
            db.galleryDetailDao(),
            clock,
        )
        server.enqueueHtml("gallery_detail.html")
        server.enqueueJsonBody("""{"rating_avg":4.75,"rating_cnt":130}""")

        val rating = signedRepo.rateGallery(3101249L, "7fb0ea5a0e", 9).successOrThrow()

        assertEquals(4.75, rating.rating, 0.0001)
        assertEquals(130, rating.ratingCount)
        assertEquals("/g/3101249/7fb0ea5a0e/", server.takeRequest().path)
        val apiRequest = server.takeRequest()
        assertEquals("POST", apiRequest.method)
        assertEquals("/api.php", apiRequest.path)
        assertTrue(apiRequest.getHeader("Content-Type").orEmpty().startsWith("application/json"))
        val body = apiRequest.body.readUtf8()
        assertTrue(body, body.contains("\"method\":\"rategallery\""))
        assertTrue(body, body.contains("\"apiuid\":4596468"))
        assertTrue(body, body.contains("\"apikey\":\"71ecdd05c929c7fdcd61\""))
        assertTrue(body, body.contains("\"gid\":3101249"))
        assertTrue(body, body.contains("\"token\":\"7fb0ea5a0e\""))
        assertTrue(body, body.contains("\"rating\":9"))
    }

    @Test
    fun rateGalleryRequiresSignInAndMapsApiFailures() = runBlocking {
        val notSigned = repository.rateGallery(1L, "tok", 8).failureOrThrow()
        assertTrue(notSigned is AppError.AuthRequired)
        assertEquals(0, server.requestCount)

        val signedRepo = GalleryRepositoryImpl(
            newSiteContentSource(server, tempFolder, clock, signedIn = true),
            db.gallerySummaryDao(),
            db.galleryDetailDao(),
            clock,
        )
        val invalidRating = signedRepo.rateGallery(1L, "tok", 11).failureOrThrow()
        assertTrue(invalidRating is AppError.Parse)
        assertEquals(0, server.requestCount)

        server.enqueueHtml("gallery_detail.html")
        server.enqueueStatus(500)
        val httpError = signedRepo.rateGallery(3101249L, "7fb0ea5a0e", 8).failureOrThrow()
        assertTrue(httpError is AppError.Http && (httpError as AppError.Http).code == 500)

        server.enqueueHtml("gallery_detail.html")
        server.enqueueJsonBody("""{"error":"Invalid API"}""")
        val authError = signedRepo.rateGallery(3101249L, "7fb0ea5a0e", 8).failureOrThrow()
        assertTrue(authError is AppError.AuthRequired)

        server.enqueueHtml("gallery_detail.html")
        server.enqueueJsonBody("not json")
        val parseError = signedRepo.rateGallery(3101249L, "7fb0ea5a0e", 8).failureOrThrow()
        assertTrue(parseError is AppError.Parse)
    }

    @Test
    fun torrentsAndArchiveInfoParseFixturesAndHandleEmptyTorrents() = runBlocking {
        server.enqueueHtml("torrent_list_multi.html")
        val torrents = repository.getTorrents(3906770L, "4d49b5c7bf").successOrThrow()
        assertEquals(2, torrents.size)
        assertEquals("252.0 MiB", torrents[0].size)
        assertEquals(13, torrents[0].seeds)
        assertEquals("Konazumi", torrents[0].uploader)
        assertTrue(torrents[0].torrentUrl.contains("ehtracker.org"))
        assertEquals(2052868L, torrents[0].gtid)
        assertEquals("/gallerytorrents.php?gid=3906770&t=4d49b5c7bf", server.takeRequest().path)

        server.enqueueHtml("archive_download_eh.html")
        val archive = repository.getArchiveInfo(4373431L, "4b7c0cab85").successOrThrow()
        assertEquals(6982528L, archive.gp)
        assertEquals(7902714L, archive.credits)
        assertEquals(7, archive.options.size)
        assertEquals("org", archive.options.first().key)
        assertEquals("Free!", archive.options.first().cost)
        assertEquals(ArchiveOptionKind.DIRECT, archive.options.first().kind)
        assertTrue(archive.options.any { it.key == "800" && it.size == "7.14 MiB" && it.kind == ArchiveOptionKind.HATH })
        assertTrue(archive.options.any { it.key == "org" && it.kind == ArchiveOptionKind.HATH })
        assertEquals("/archiver.php?gid=4373431&token=4b7c0cab85", server.takeRequest().path)

        server.enqueueHtmlBody("<div id=\"torrentinfo\"><h1>No Torrents</h1></div>")
        assertTrue(repository.getTorrents(1L, "tok").successOrThrow().isEmpty())
        val invalidToken = repository.getTorrents(1L, " ").failureOrThrow()
        assertTrue(invalidToken is AppError.Parse)
    }

    @Test
    fun detailPagePublishesDailyEventPaneWhenPresent() = runBlocking {
        val notifier = DailyEventNotifier()
        val repo = GalleryRepositoryImpl(
            source = source,
            summaryDao = db.gallerySummaryDao(),
            detailDao = db.galleryDetailDao(),
            clock = clock,
            detailTtlMillis = DETAIL_TTL,
            dailyEvents = notifier,
        )
        val eventPane = "<div id=\"eventpane\"><p>It is the dawn of a new day!</p>" +
            "<p>You gain <strong>35</strong> EXP, <strong>7</strong> Credits!</p></div>"
        val html = readFixture("gallery_detail_new.html").replace("</body>", "$eventPane</body>")
        server.enqueueHtmlBody(html)

        val detail = repo.getDetail(4391411L, "775e342b18", forceRefresh = true).successOrThrow()

        assertEquals(4391411L, detail.gid)
        assertEquals(
            DailyEvent("It is the dawn of a new day!\nYou gain 35 EXP, 7 Credits!", exp = 35, credits = 7),
            notifier.event.first(),
        )
    }

    @Test
    fun blockedUploaderGalleriesAreFilteredOutOfListAndCache() = runBlocking {
        val blockedRepo = GalleryRepositoryImpl(
            source,
            db.gallerySummaryDao(),
            db.galleryDetailDao(),
            clock,
            blockedUploaders = { setOf("maverih345456") },
        )
        server.enqueueHtml("gallery_list_e_minimal.html")

        val page = blockedRepo.getHome().successOrThrow()

        assertEquals(23, page.galleries.size)
        assertTrue(page.galleries.none { it.uploader == "maverih345456" })
        assertEquals(23, db.gallerySummaryDao().count())
    }

    @Test
    fun updateCachedDetailPersistsFavoriteAndRatingChanges() = runBlocking {
        val detail = GalleryDetail(
            gid = 77L,
            token = "tok77",
            title = "Local update",
            isFavorited = true,
            favoriteName = "Favorites 3",
            favoriteCount = 42,
            rating = 4.8,
            ratingCount = 320,
        )

        repository.updateCachedDetail(detail).successOrThrow()

        val cached = repository.cachedDetail(77L).successOrThrow()
        assertNotNull(cached)
        assertTrue(cached!!.isFavorited)
        assertEquals("Favorites 3", cached.favoriteName)
        assertEquals(42, cached.favoriteCount)
        assertEquals(4.8, cached.rating!!, 0.0001)
        assertEquals(320, cached.ratingCount)
        assertEquals(1, db.galleryDetailDao().count())

        clock.advanceBy(1_000L)
        repository.updateCachedDetail(detail.copy(rating = 5.0)).successOrThrow()
        val refreshed = repository.cachedDetail(77L).successOrThrow()
        assertEquals(5.0, refreshed!!.rating!!, 0.0001)
        assertEquals(1, db.galleryDetailDao().count())
    }

    private companion object {
        const val DETAIL_TTL = 10 * 60_000L
    }
}
