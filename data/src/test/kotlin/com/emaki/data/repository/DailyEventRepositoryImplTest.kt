package com.emaki.data.repository

import com.emaki.core.common.result.AppError
import com.emaki.domain.event.DailyEvent
import com.emaki.domain.event.DailyEventNotifier
import com.emaki.data.FakeClock
import com.emaki.data.failureOrThrow
import com.emaki.data.newSiteContentSource
import com.emaki.data.successOrThrow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@org.robolectric.annotation.ConscryptMode(org.robolectric.annotation.ConscryptMode.Mode.OFF)
@Config(application = android.app.Application::class, sdk = [36])
class DailyEventRepositoryImplTest {
    @get:Rule
    val server = MockWebServer()

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val clock = FakeClock()

    private fun repository(
        signedIn: Boolean = true,
        notifier: DailyEventNotifier = DailyEventNotifier(),
    ): DailyEventRepositoryImpl = DailyEventRepositoryImpl(
        source = newSiteContentSource(server, tempFolder, clock, signedIn = signedIn),
        notifier = notifier,
        newsUrl = server.url("/news.php").toString(),
    )

    @Test
    fun signedOutSessionSkipsNewsRequest() = runBlocking {
        val repo = repository(signedIn = false)

        assertNull(repo.fetchNewsEvent().successOrThrow())
        assertEquals(0, server.requestCount)
    }

    @Test
    fun newsEventPaneIsPublishedAndReturned() = runBlocking {
        val notifier = DailyEventNotifier()
        server.enqueue(
            okhttp3.mockwebserver.MockResponse()
                .setHeader("Content-Type", "text/html; charset=utf-8")
                .setBody(
                    """
                    <html><body><div id="eventpane">
                      <p>It is the dawn of a new day!</p>
                      <p>You gain <strong>35</strong> EXP, <strong>7</strong> Credits!</p>
                    </div></body></html>
                    """.trimIndent(),
                ),
        )
        val repo = repository(notifier = notifier)

        val event = repo.fetchNewsEvent().successOrThrow()

        assertEquals(DailyEvent("It is the dawn of a new day!\nYou gain 35 EXP, 7 Credits!", exp = 35, credits = 7), event)
        assertEquals(event, notifier.event.first())
        assertEquals("/news.php", server.takeRequest().path)
    }

    @Test
    fun newsPageWithoutEventPaneReturnsNull() = runBlocking {
        val notifier = DailyEventNotifier()
        server.enqueue(
            okhttp3.mockwebserver.MockResponse()
                .setHeader("Content-Type", "text/html; charset=utf-8")
                .setBody("<html><body><div id=\"newsinner\">No event today</div></body></html>"),
        )
        val repo = repository(notifier = notifier)

        assertNull(repo.fetchNewsEvent().successOrThrow())
        assertNull(notifier.event.first())
    }

    @Test
    fun networkFailureIsReturnedWithoutPublishing() = runBlocking {
        val notifier = DailyEventNotifier()
        server.enqueue(okhttp3.mockwebserver.MockResponse().setResponseCode(500))
        val repo = repository(notifier = notifier)

        val error = repo.fetchNewsEvent().failureOrThrow()

        assertTrue(error is AppError.Http)
        assertNull(notifier.event.first())
    }
}
