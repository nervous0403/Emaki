package com.emaki.data.repository

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.emaki.core.common.result.AppError
import com.emaki.core.database.EmakiDatabase
import com.emaki.data.FakeClock
import com.emaki.data.enqueueHtml
import com.emaki.data.enqueueHtmlBody
import com.emaki.data.enqueueStatus
import com.emaki.data.failureOrThrow
import com.emaki.data.inMemoryDatabase
import com.emaki.data.newSiteContentSource
import com.emaki.data.successOrThrow
import com.emaki.domain.toplist.TopListCategory
import com.emaki.domain.toplist.TopListPeriod
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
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
class TopListRepositoryImplTest {
    @get:Rule
    val server = MockWebServer()

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var db: EmakiDatabase
    private lateinit var clock: FakeClock
    private lateinit var repository: TopListRepositoryImpl

    @Before
    fun setUp() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        db = inMemoryDatabase(app)
        clock = FakeClock()
        val source = newSiteContentSource(server, tempFolder, clock)
        repository = TopListRepositoryImpl(
            source = source,
            summaryDao = db.gallerySummaryDao(),
            clock = clock,
        )
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun overviewAndRankedGalleriesParseAndCacheRankedSummaries() = runBlocking {
        server.enqueueHtml("toplist_overview.html")

        val overview = repository.getOverview().successOrThrow()

        assertEquals("EHG Toplists", overview.title)
        assertEquals(28, overview.boards.size)
        val first = overview.boards.first()
        assertEquals(11, first.topListId)
        assertEquals(TopListCategory.GALLERIES, first.category)
        assertEquals(TopListPeriod.ALL_TIME, first.period)
        assertEquals(10, first.entries.size)
        assertEquals(596447L, first.entries.first().gid)
        assertEquals("/toplist.php", server.takeRequest().path)

        server.enqueueHtml("toplist_galleries.html")
        val ranked = repository.getRankedGalleries(15, page = 1).successOrThrow()

        assertEquals("EHG Toplists > Galleries Yesterday", ranked.title)
        assertEquals(50, ranked.rankings.size)
        val top = ranked.rankings.first()
        assertEquals(1, top.rank)
        assertEquals(1745699L, top.score)
        assertEquals(2894663L, top.gallery.gid)
        assertEquals("0b84bdbcfc", top.gallery.token)
        assertEquals(236, top.gallery.pageCount)
        assertEquals(200, ranked.pagination.totalPages)
        assertTrue(ranked.pagination.hasNext)
        assertEquals("/toplist.php?tl=15&p=1", server.takeRequest().path)
        assertEquals(50, db.gallerySummaryDao().count())
    }

    @Test
    fun rankedFailureKeepsCachedSummariesAndMapsErrors() = runBlocking {
        server.enqueueHtml("toplist_galleries.html")
        repository.getRankedGalleries(15).successOrThrow()
        assertEquals(50, db.gallerySummaryDao().count())

        server.enqueueStatus(500)
        val http = repository.getRankedGalleries(15).failureOrThrow()
        assertTrue(http is AppError.Http && (http as AppError.Http).code == 500)
        assertTrue(http.retryable)
        assertEquals(50, db.gallerySummaryDao().count())

        server.enqueueHtml("restricted_login.html")
        assertTrue(repository.getRankedGalleries(15).failureOrThrow() is AppError.AuthRequired)

        server.enqueueHtmlBody("<html><body>broken toplist</body></html>")
        val parse = repository.getRankedGalleries(15).failureOrThrow()
        assertTrue(parse is AppError.Parse)

        server.enqueueStatus(500)
        val overviewFailure = repository.getOverview().failureOrThrow()
        assertTrue(overviewFailure is AppError.Http && overviewFailure.retryable)
    }
}
