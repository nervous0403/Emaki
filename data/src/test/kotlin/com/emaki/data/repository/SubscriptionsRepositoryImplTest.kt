package com.emaki.data.repository

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.emaki.core.common.result.AppError
import com.emaki.core.database.EmakiDatabase
import com.emaki.data.FakeClock
import com.emaki.data.FakeConnectivity
import com.emaki.data.enqueueHtml
import com.emaki.data.enqueueHtmlBody
import com.emaki.data.enqueueStatus
import com.emaki.data.failureOrThrow
import com.emaki.data.inMemoryDatabase
import com.emaki.data.newSiteContentSource
import com.emaki.data.successOrThrow
import com.emaki.domain.library.SubscriptionTag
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
class SubscriptionsRepositoryImplTest {
    @get:Rule
    val server = MockWebServer()

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var db: EmakiDatabase
    private lateinit var clock: FakeClock
    private lateinit var repository: SubscriptionsRepositoryImpl

    @Before
    fun setUp() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        db = inMemoryDatabase(app)
        clock = FakeClock()
        val source = newSiteContentSource(server, tempFolder, clock, signedIn = true)
        repository = SubscriptionsRepositoryImpl(
            source = source,
            subscriptionDao = db.subscriptionDao(),
            summaryDao = db.gallerySummaryDao(),
            clock = clock,
        )
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun refreshTagsMirrorsWatchedTagsAndClearsStaleEntries() = runBlocking {
        server.enqueueHtml("my_tags.html")

        val tags = repository.refreshTags().successOrThrow()

        assertEquals(
            listOf(
                SubscriptionTag(
                    namespace = "language",
                    tag = "chinese",
                    siteTagId = 3437L,
                    name = "language:chinese",
                    weight = 10,
                    color = null,
                    updatedAt = clock.nowMillis,
                ),
            ),
            tags,
        )
        assertEquals("/mytags", server.takeRequest().path)
        assertEquals(tags, repository.observeTags().first())
        assertEquals(1, db.subscriptionDao().count())

        server.enqueueHtml("my_tags_empty.html")
        assertTrue(repository.refreshTags().successOrThrow().isEmpty())
        assertTrue(repository.observeTags().first().isEmpty())
        assertEquals(0, db.subscriptionDao().count())
    }

    @Test
    fun refreshWatchedParsesPageCachesSummariesAndMapsStatuses() = runBlocking {
        server.enqueueHtml("watched_list.html")

        val page = repository.refreshWatched(page = 1).successOrThrow()

        assertTrue(page.hasWatchedTags)
        assertEquals(2, page.galleries.size)
        assertEquals(2001L, page.galleries.first().gid)
        assertEquals("Watched Gallery One", page.galleries.first().title)
        assertEquals(2, page.pagination.totalPages)
        assertTrue(page.pagination.hasNext)
        assertEquals("/watched?page=1", server.takeRequest().path)
        assertEquals(2, db.gallerySummaryDao().count())

        server.enqueueHtml("watched_no_tags.html")
        val noTags = repository.refreshWatched().successOrThrow()
        assertFalse(noTags.hasWatchedTags)
        assertTrue(noTags.galleries.isEmpty())

        server.enqueueHtml("restricted_login.html")
        assertTrue(repository.refreshWatched().failureOrThrow() is AppError.AuthRequired)

        server.enqueueStatus(500)
        val http = repository.refreshWatched().failureOrThrow()
        assertTrue(http is AppError.Http && (http as AppError.Http).code == 500)
        assertTrue(http.retryable)

        server.enqueueHtmlBody("<html><body>not watched</body></html>")
        val parse = repository.refreshWatched().failureOrThrow()
        assertTrue(parse is AppError.Parse)
        assertEquals("subscriptions", (parse as AppError.Parse).pageType)
    }

    @Test
    fun refreshTagsFailureKeepsMirrorAndMapsErrors() = runBlocking {
        server.enqueueHtml("my_tags.html")
        repository.refreshTags().successOrThrow()

        server.enqueueStatus(500)
        val http = repository.refreshTags().failureOrThrow()
        assertTrue(http is AppError.Http && (http as AppError.Http).code == 500)
        assertEquals(1, repository.observeTags().first().size)

        server.enqueueHtml("restricted_login.html")
        assertTrue(repository.refreshTags().failureOrThrow() is AppError.AuthRequired)
        assertEquals(1, repository.observeTags().first().size)
        assertEquals(1, db.subscriptionDao().count())
    }

    @Test
    fun addWatchedTagPostsMyTagsFormAndMirrorsReturnedPage() = runBlocking {
        server.enqueueHtml("my_tags.html")

        val tags = repository.addWatchedTag("  language:chinese  ").successOrThrow()

        assertEquals(listOf("language:chinese"), tags.map { it.name })
        assertEquals(3437L, tags.single().siteTagId)
        assertEquals(1, db.subscriptionDao().count())
        val request = server.takeRequest()
        assertEquals("POST", request.method)
        assertEquals("/mytags", request.path)
        assertEquals(
            "usertag_action=add&tagname_new=language%3Achinese&tagwatch_new=on" +
                "&tagcolor_new=&tagweight_new=10&usertag_target=0",
            request.body.readUtf8(),
        )
    }

    @Test
    fun removeWatchedTagPostsMassDeleteFormAndClearsMirror() = runBlocking {
        server.enqueueHtml("my_tags.html")
        val tag = repository.refreshTags().successOrThrow().single()
        server.takeRequest()

        server.enqueueHtml("my_tags_empty.html")
        val remaining = repository.removeWatchedTag(tag).successOrThrow()

        assertTrue(remaining.isEmpty())
        assertTrue(repository.observeTags().first().isEmpty())
        assertEquals(0, db.subscriptionDao().count())
        val request = server.takeRequest()
        assertEquals("POST", request.method)
        assertEquals("/mytags", request.path)
        assertEquals(
            "usertag_action=mass&tagname_new=&tagcolor_new=&tagweight_new=10" +
                "&modify_usertags%5B%5D=3437&usertag_target=0",
            request.body.readUtf8(),
        )
    }

    @Test
    fun tagMutationsValidateInputAndRequireLogin() = runBlocking {
        val invalidTag = repository.addWatchedTag("   ").failureOrThrow()
        assertTrue(invalidTag is AppError.Parse)
        assertEquals("subscription", (invalidTag as AppError.Parse).pageType)
        assertEquals(0, server.requestCount)

        val missingId = repository.removeWatchedTag(SubscriptionTag(tag = "chinese", name = "language:chinese"))
            .failureOrThrow()
        assertTrue(missingId is AppError.Parse)
        assertEquals(listOf("tag_id"), (missingId as AppError.Parse).missingFields)
        assertEquals(0, server.requestCount)

        val signedOut = SubscriptionsRepositoryImpl(
            source = newSiteContentSource(server, tempFolder, clock, signedIn = false),
            subscriptionDao = db.subscriptionDao(),
            summaryDao = db.gallerySummaryDao(),
            clock = clock,
        )
        assertTrue(signedOut.addWatchedTag("language:chinese").failureOrThrow() is AppError.AuthRequired)
        assertTrue(
            signedOut.removeWatchedTag(SubscriptionTag(tag = "chinese", name = "language:chinese", siteTagId = 3437L))
                .failureOrThrow() is AppError.AuthRequired,
        )
        assertEquals(0, server.requestCount)
    }

    @Test
    fun tagMutationMapsOfflineRestrictedAndParseFailuresWithoutTouchingMirror() = runBlocking {
        server.enqueueHtml("my_tags.html")
        repository.refreshTags().successOrThrow()
        server.takeRequest()

        server.enqueueHtml("restricted_login.html")
        assertTrue(repository.addWatchedTag("language:chinese").failureOrThrow() is AppError.AuthRequired)
        server.takeRequest()

        server.enqueueHtmlBody("<html><body>broken my tags</body></html>")
        val parse = repository.addWatchedTag("language:chinese").failureOrThrow()
        assertTrue(parse is AppError.Parse)
        assertEquals("user_tags", (parse as AppError.Parse).pageType)
        server.takeRequest()

        server.enqueueStatus(500)
        val http = repository.addWatchedTag("language:chinese").failureOrThrow()
        assertTrue(http is AppError.Http && (http as AppError.Http).code == 500)
        assertEquals(1, repository.observeTags().first().size)
        assertEquals(1, db.subscriptionDao().count())

        val offline = SubscriptionsRepositoryImpl(
            source = newSiteContentSource(
                server,
                tempFolder,
                clock,
                connectivity = FakeConnectivity(online = false),
                signedIn = true,
            ),
            subscriptionDao = db.subscriptionDao(),
            summaryDao = db.gallerySummaryDao(),
            clock = clock,
        )
        assertEquals(AppError.Offline, offline.addWatchedTag("language:chinese").failureOrThrow())
        assertEquals(AppError.Offline, offline.refreshWatched().failureOrThrow())
        assertEquals(1, repository.observeTags().first().size)
    }
}
