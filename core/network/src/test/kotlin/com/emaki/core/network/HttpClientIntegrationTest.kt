package com.emaki.core.network

import com.emaki.core.common.result.AppError
import com.emaki.core.common.result.AppResult
import com.emaki.core.common.result.NetworkFailureKind
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.Call
import okhttp3.EventListener
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.SocketPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

@OptIn(ExperimentalCoroutinesApi::class)
@Suppress("DEPRECATION")
class HttpClientIntegrationTest {
    @get:Rule
    val server = MockWebServer()

    private val delays = mutableListOf<Long>()
    private val logs = mutableListOf<String>()
    private val clock = FakeClock()

    private fun fastTimeouts(
        readMillis: Long = 5_000,
        callMillis: Long = 10_000,
    ) = HttpTimeouts(
        connectMillis = 1_000,
        readMillis = readMillis,
        writeMillis = 1_000,
        callMillis = callMillis,
    )

    private fun factory(
        retry: RetryPolicy = RetryPolicy(maxAttempts = 1),
        site: HttpClientProfile? = null,
        image: HttpClientProfile? = null,
        eventListener: EventListener = EventListener.NONE,
        verboseLogging: Boolean = false,
    ): HttpClientFactory {
        val base = NetworkConfig()
        return HttpClientFactory(
            config = NetworkConfig(
                site = site ?: base.site.copy(timeouts = fastTimeouts()),
                image = image ?: base.image.copy(timeouts = fastTimeouts()),
                retry = retry,
                eventListener = eventListener,
                verboseLogging = verboseLogging,
            ),
            clock = clock,
            logSink = NetworkLogSink { logs += it },
            delayBeforeRetry = { delays += it },
        )
    }

    private fun url(path: String): String = server.url(path).toString()

    @Test
    fun getReturnsRawResponseAndRecordsDiagnostic() = runBlocking {
        server.enqueue(
            MockResponse()
                .setHeader("Content-Type", "text/html; charset=utf-8")
                .setHeader("X-Test", "yes")
                .setBody("<html>你好</html>"),
        )
        val factory = factory(retry = RetryPolicy(maxAttempts = 3))
        val result = factory.createSiteClient().execute(HttpRequest.get(url("/g/1")))
        val response = result.expectSuccess()

        assertEquals(200, response.statusCode)
        assertTrue(response.isSuccessful)
        assertEquals("<html>你好</html>", response.text())
        assertEquals("yes", response.header("x-test"))
        assertEquals("text/html; charset=utf-8", response.header("Content-Type"))
        assertEquals(url("/g/1"), response.url)
        assertTrue(response.durationMillis >= 0)

        val recorded = server.takeRequest(2, TimeUnit.SECONDS)!!
        assertEquals("GET", recorded.method)
        assertEquals("Emaki (Android)", recorded.getHeader("User-Agent"))
        assertEquals("zh-CN,zh;q=0.9,en;q=0.8", recorded.getHeader("Accept-Language"))

        val diagnostic = factory.diagnostics.recent().single()
        assertEquals("site", diagnostic.client)
        assertEquals("GET", diagnostic.method)
        assertEquals(server.url("/").host, diagnostic.host)
        assertEquals(200, diagnostic.statusCode)
        assertNull(diagnostic.errorType)
        assertEquals(1, diagnostic.attempt)
        assertEquals(3, diagnostic.maxAttempts)
        assertTrue(diagnostic.durationMillis >= 0)
    }

    @Test
    fun defaultHeadersApplyUnlessOverridden() = runBlocking {
        server.enqueue(MockResponse().setBody("ok"))
        server.enqueue(MockResponse().setBody("ok"))
        val client = factory().createSiteClient()

        client.execute(HttpRequest.get(url("/a"), mapOf("User-Agent" to "Custom/1.0"))).expectSuccess()
        client.execute(HttpRequest.get(url("/b"))).expectSuccess()

        val first = server.takeRequest(2, TimeUnit.SECONDS)!!
        val second = server.takeRequest(2, TimeUnit.SECONDS)!!
        assertEquals("Custom/1.0", first.getHeader("User-Agent"))
        assertEquals("Emaki (Android)", second.getHeader("User-Agent"))
        assertEquals("text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8", second.getHeader("Accept"))
    }

    @Test
    fun siteClientFollowsRedirects() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(302).setHeader("Location", "/final"))
        server.enqueue(MockResponse().setBody("final-page"))
        val response = factory().createSiteClient().execute(HttpRequest.get(url("/start"))).expectSuccess()

        assertEquals("final-page", response.text())
        assertEquals(url("/final"), response.url)
        assertEquals(2, server.requestCount)
    }

    @Test
    fun imageClientDoesNotFollowRedirects() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(302).setHeader("Location", "/final"))
        val error = factory().createImageClient().execute(HttpRequest.get(url("/image"))).expectFailure()

        assertEquals(AppError.Http(302), error)
        assertFalse(error.retryable)
        assertEquals(1, server.requestCount)
    }

    @Test
    fun notFoundMapsToHttpErrorWithoutRetry() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(404).setBody("missing"))
        val factory = factory(retry = RetryPolicy(maxAttempts = 3))
        val error = factory.createSiteClient().execute(HttpRequest.get(url("/missing"))).expectFailure()

        assertEquals(AppError.Http(404), error)
        assertFalse(error.retryable)
        assertEquals(1, server.requestCount)
        assertTrue(delays.isEmpty())
        val diagnostic = factory.diagnostics.recent().single()
        assertEquals(404, diagnostic.statusCode)
        assertEquals("Http", diagnostic.errorType)
        assertEquals(1, diagnostic.attempt)
        assertEquals(3, diagnostic.maxAttempts)
    }

    @Test
    fun tooManyRequestsMapsToRateLimitedAndHonorsRetryAfter() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(429).setHeader("Retry-After", "1"))
        server.enqueue(MockResponse().setBody("recovered"))
        val factory = factory(
            retry = RetryPolicy(
                maxAttempts = 2,
                baseDelayMillis = 100,
                maxDelayMillis = 1_000,
                jitterRatio = 0.0,
            ),
        )
        val response = factory.createSiteClient().execute(HttpRequest.get(url("/limited"))).expectSuccess()

        assertEquals("recovered", response.text())
        assertEquals(2, server.requestCount)
        assertEquals(listOf(1_000L), delays)
        val diagnostics = factory.diagnostics.recent()
        assertEquals(2, diagnostics.size)
        assertNull(diagnostics[0].errorType)
        assertEquals(200, diagnostics[0].statusCode)
        assertEquals(2, diagnostics[0].attempt)
        assertEquals("RateLimited", diagnostics[1].errorType)
        assertEquals(429, diagnostics[1].statusCode)
        assertEquals(1, diagnostics[1].attempt)
    }

    @Test
    fun tooManyRequestsWithoutRetryReturnsRateLimited() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(429).setHeader("Retry-After", "5"))
        val error = factory(retry = RetryPolicy(maxAttempts = 1))
            .createSiteClient()
            .execute(HttpRequest.get(url("/limited")))
            .expectFailure()

        assertEquals(AppError.RateLimited(retryAfterSeconds = 5L), error)
        assertTrue(error.retryable)
        assertEquals(1, server.requestCount)
    }

    @Test
    fun serverErrorsRetryWithExponentialBackoff() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(500))
        server.enqueue(MockResponse().setResponseCode(503))
        server.enqueue(MockResponse().setBody("third-time"))
        val factory = factory(
            retry = RetryPolicy(
                maxAttempts = 3,
                baseDelayMillis = 100,
                maxDelayMillis = 1_000,
                jitterRatio = 0.0,
            ),
        )
        val response = factory.createSiteClient().execute(HttpRequest.get(url("/flaky"))).expectSuccess()

        assertEquals("third-time", response.text())
        assertEquals(3, server.requestCount)
        assertEquals(listOf(100L, 200L), delays)
        val diagnostics = factory.diagnostics.recent()
        assertEquals(listOf(3, 2, 1), diagnostics.map { it.attempt })
        assertEquals(listOf(200, 503, 500), diagnostics.map { it.statusCode })
        assertEquals(listOf(null, "Http", "Http"), diagnostics.map { it.errorType })
    }

    @Test
    fun retryStopsAtMaxAttempts() = runBlocking {
        repeat(3) { server.enqueue(MockResponse().setResponseCode(503)) }
        val factory = factory(
            retry = RetryPolicy(
                maxAttempts = 3,
                baseDelayMillis = 50,
                maxDelayMillis = 1_000,
                jitterRatio = 0.0,
            ),
        )
        val error = factory.createSiteClient().execute(HttpRequest.get(url("/down"))).expectFailure()

        assertEquals(AppError.Http(503), error)
        assertEquals(3, server.requestCount)
        assertEquals(listOf(50L, 100L), delays)
        val diagnostics = factory.diagnostics.recent()
        assertEquals(3, diagnostics.size)
        assertTrue(diagnostics.all { it.errorType == "Http" && it.statusCode == 503 })
    }

    @Test
    fun nonGetRequestsAreNotRetried() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(500))
        val factory = factory(
            retry = RetryPolicy(
                maxAttempts = 3,
                baseDelayMillis = 100,
                maxDelayMillis = 1_000,
                jitterRatio = 0.0,
            ),
        )
        val request = HttpRequest(
            url = url("/submit"),
            method = HttpMethod.POST,
            body = HttpBody("payload".toByteArray(), "text/plain"),
        )
        val error = factory.createSiteClient().execute(request).expectFailure()

        assertEquals(AppError.Http(500), error)
        assertTrue(error.retryable)
        assertEquals(1, server.requestCount)
        assertTrue(delays.isEmpty())
        val recorded = server.takeRequest(2, TimeUnit.SECONDS)!!
        assertEquals("POST", recorded.method)
        assertEquals("payload", recorded.body.readUtf8())
        assertEquals("text/plain", recorded.getHeader("Content-Type"))
        val diagnostic = factory.diagnostics.recent().single()
        assertEquals("POST", diagnostic.method)
        assertEquals(1, diagnostic.maxAttempts)
    }

    @Test
    fun readTimeoutMapsToTimeout() = runBlocking {
        server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE))
        val site = NetworkConfig().site.copy(timeouts = fastTimeouts(readMillis = 200, callMillis = 2_000))
        val factory = factory(retry = RetryPolicy(maxAttempts = 1), site = site)
        val error = factory.createSiteClient().execute(HttpRequest.get(url("/hang"))).expectFailure()

        assertEquals(AppError.Timeout, error)
        assertTrue(error.retryable)
        val diagnostic = factory.diagnostics.recent().single()
        assertNull(diagnostic.statusCode)
        assertEquals("Timeout", diagnostic.errorType)
    }

    @Test
    fun callTimeoutMapsToTimeout() = runBlocking {
        server.enqueue(MockResponse().setBody("late").setBodyDelay(2, TimeUnit.SECONDS))
        val site = NetworkConfig().site.copy(timeouts = fastTimeouts(readMillis = 3_000, callMillis = 150))
        val factory = factory(retry = RetryPolicy(maxAttempts = 1), site = site)
        val error = factory.createSiteClient().execute(HttpRequest.get(url("/slow-body"))).expectFailure()

        assertEquals(AppError.Timeout, error)
        val diagnostic = factory.diagnostics.recent().single()
        assertNull(diagnostic.statusCode)
        assertEquals("Timeout", diagnostic.errorType)
    }

    @Test
    fun coroutineCancellationCancelsOkHttpCall() = runBlocking {
        val canceledLatch = CountDownLatch(1)
        val listener = object : EventListener() {
            override fun canceled(call: Call) {
                canceledLatch.countDown()
            }
        }
        val site = NetworkConfig().site.copy(timeouts = fastTimeouts(readMillis = 5_000, callMillis = 10_000))
        val client = factory(retry = RetryPolicy(maxAttempts = 1), site = site, eventListener = listener)
            .createSiteClient()
        server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE))

        var result: AppResult<RawResponse>? = null
        val job = launch(Dispatchers.Default) {
            result = client.execute(HttpRequest.get(url("/slow")))
        }
        assertNotNull(server.takeRequest(5, TimeUnit.SECONDS))
        job.cancel()
        withTimeout(5_000) { job.join() }

        assertTrue(job.isCancelled)
        assertTrue(canceledLatch.await(5, TimeUnit.SECONDS))
        assertNull(result)
    }

    @Test
    fun executeDoesNotBlockCallerThread() = runBlocking {
        server.enqueue(MockResponse().setBody("delayed").setBodyDelay(600, TimeUnit.MILLISECONDS))
        val client = factory(retry = RetryPolicy(maxAttempts = 1)).createSiteClient()
        val executor = Executors.newSingleThreadExecutor { runnable -> Thread(runnable, "emaki-test-caller") }
        val callerDispatcher = executor.asCoroutineDispatcher()
        try {
            val result = CompletableDeferred<AppResult<RawResponse>>()
            val job = launch(callerDispatcher) {
                result.complete(client.execute(HttpRequest.get(url("/slow-body"))))
            }
            assertNotNull(server.takeRequest(5, TimeUnit.SECONDS))

            // The request is still being delayed, yet the caller thread must stay free for other work.
            val marker = CompletableDeferred<Unit>()
            launch(callerDispatcher) { marker.complete(Unit) }
            withTimeout(400) { marker.await() }

            assertEquals("delayed", result.await().expectSuccess().text())
            job.join()
        } finally {
            executor.shutdownNow()
        }
    }

    @Test
    fun invalidUrlFailsFastWithoutNetworkCall() = runBlocking {
        val factory = factory(retry = RetryPolicy(maxAttempts = 3))
        val error = factory.createSiteClient().execute(HttpRequest.get("ftp://example.com/file")).expectFailure()

        assertEquals(AppError.Network(NetworkFailureKind.INVALID_URL), error)
        assertFalse(error.retryable)
        assertEquals(0, server.requestCount)
        val diagnostic = factory.diagnostics.recent().single()
        assertEquals("Network", diagnostic.errorType)
        assertNull(diagnostic.statusCode)
        assertEquals("", diagnostic.host)
    }

    @Test
    fun retryableFailureRecordsHostBackoff() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(500))
        val factory = factory(retry = RetryPolicy(maxAttempts = 1))
        val error = factory.createSiteClient().execute(HttpRequest.get(url("/fails"))).expectFailure()

        assertEquals(AppError.Http(500), error)
        val snapshot = factory.rateLimiter.snapshot()
        val host = server.url("/").host
        assertEquals(500L, snapshot.coolingHosts[host])
        assertTrue(snapshot.activeHosts.isEmpty())
    }

    @Test
    fun nonRetryableFailureDoesNotBackOffHost() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(404))
        val factory = factory(retry = RetryPolicy(maxAttempts = 1))
        val error = factory.createSiteClient().execute(HttpRequest.get(url("/missing"))).expectFailure()

        assertEquals(AppError.Http(404), error)
        assertTrue(factory.rateLimiter.snapshot().coolingHosts.isEmpty())
    }
}

private fun AppResult<RawResponse>.expectSuccess(): RawResponse = when (this) {
    is AppResult.Success -> value
    is AppResult.Failure -> throw AssertionError("expected success but got $error")
}

private fun AppResult<RawResponse>.expectFailure(): AppError = when (this) {
    is AppResult.Success -> throw AssertionError("expected failure but got status ${value.statusCode}")
    is AppResult.Failure -> error
}
