package com.emaki.core.network

import com.emaki.core.common.result.AppError
import com.emaki.core.common.result.AppResult
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.concurrent.TimeUnit

@Suppress("DEPRECATION")
class ImageHttpClientTest {
    @get:Rule
    val server = MockWebServer()

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val clock = FakeClock()
    private val cipher = JvmAesGcmCipher()
    private val logs = mutableListOf<String>()

    private fun cookieStore(): CookieStore =
        CookieStore(File(tempFolder.root, "cookies.bin"), cipher, clock, mockFriendlyPolicy())

    private fun factory(store: CookieStore): HttpClientFactory = HttpClientFactory(
        config = NetworkConfig(
            image = NetworkConfig().image.copy(
                timeouts = HttpTimeouts(
                    connectMillis = 1_000,
                    readMillis = 2_000,
                    writeMillis = 1_000,
                    callMillis = 5_000,
                ),
            ),
            retry = RetryPolicy(maxAttempts = 1),
        ),
        clock = clock,
        delayBeforeRetry = { },
        cookieJar = store,
    )

    private fun imageClient(
        store: CookieStore = cookieStore(),
        connectivity: () -> Boolean = { true },
        sourceForHost: (String) -> ImageSource? = { ImageSource.EHGT },
    ): Pair<ImageHttpClient, SiteNetworkPolicy> {
        val factory = factory(store)
        val policy = factory.createSiteNetworkPolicy(
            profile = SiteProfile.of(Site.EHENTAI),
            imageConfig = ImageSourceConfig(failureThreshold = 1, cooldownMillis = 30_000),
        )
        return ImageHttpClient(
            httpClient = factory.createImageClient(),
            policy = policy,
            connectivity = { connectivity() },
            sourceForHost = sourceForHost,
            logSink = { logs += it },
        ) to policy
    }

    @Test
    fun fetchBytesSendsCookieAndRefererAndReturnsImageBytes() = runBlocking {
        val store = cookieStore()
        store.save(
            testCookie(
                "ipb_member_id",
                "42",
                domain = server.url("/").host,
                hostOnly = true,
                expiresAt = clock.nowMillis + 60_000,
            ),
        )
        val (client, _) = imageClient(store)
        server.enqueue(
            MockResponse()
                .setHeader("Content-Type", "image/jpeg")
                .setBody("jpeg-bytes"),
        )

        val bytes = (client.fetchBytes(server.url("/h/page.jpg").toString(), "https://e-hentai.org/s/0e82cbc893/1-1"))
            as AppResult.Success

        assertArrayEquals("jpeg-bytes".toByteArray(), bytes.value)
        val recorded = server.takeRequest(2, TimeUnit.SECONDS)!!
        assertEquals("https://e-hentai.org/s/0e82cbc893/1-1", recorded.getHeader("Referer"))
        assertEquals("ipb_member_id=42", recorded.getHeader("Cookie"))
        assertEquals("/h/page.jpg", recorded.path)
        assertTrue(recorded.getHeader("Accept")!!.startsWith("image/"))
    }

    @Test
    fun updateTransportAppliesRebuiltClientAndPolicyToSubsequentRequests() = runBlocking {
        val factory = factory(cookieStore())
        val firstPolicy = factory.createSiteNetworkPolicy(imageConfig = ImageSourceConfig(failureThreshold = 1))
        val secondPolicy = factory.createSiteNetworkPolicy(
            imageConfig = ImageSourceConfig(failureThreshold = 1, cooldownMillis = 30_000),
        )
        val client = ImageHttpClient(
            httpClient = factory.createImageClient(),
            policy = firstPolicy,
            sourceForHost = { ImageSource.EHGT },
            logSink = { logs += it },
        )

        server.enqueue(MockResponse().setResponseCode(500))
        client.fetch(server.url("/h/fail.jpg").toString(), referer = "https://e-hentai.org/")
        assertEquals(
            1,
            firstPolicy.imageSources.snapshot().health.first { it.source == ImageSource.EHGT }.consecutiveFailures,
        )

        client.updateTransport(
            httpClient = factory.createImageClient(),
            policy = secondPolicy,
            redirectingHttpClient = factory.createImageRedirectClient(),
        )
        server.enqueue(MockResponse().setResponseCode(500))
        client.fetch(server.url("/h/fail-again.jpg").toString(), referer = "https://e-hentai.org/")

        assertEquals(
            1,
            secondPolicy.imageSources.snapshot().health.first { it.source == ImageSource.EHGT }.consecutiveFailures,
        )
        assertEquals(
            1,
            firstPolicy.imageSources.snapshot().health.first { it.source == ImageSource.EHGT }.consecutiveFailures,
        )
    }

    @Test
    fun offlineFailsFastWithoutIssuingRequest() = runBlocking {
        val (client, _) = imageClient(connectivity = { false })
        val result = client.fetchBytes(server.url("/h/page.jpg").toString(), "https://e-hentai.org/s/0e82cbc893/1-1")
        assertEquals(AppResult.Failure(AppError.Offline), result)
        assertEquals(0, server.requestCount)
    }

    @Test
    fun htmlErrorPageIsRejectedAsNonImageContent() = runBlocking {
        val (client, policy) = imageClient()
        server.enqueue(
            MockResponse()
                .setHeader("Content-Type", "text/html; charset=utf-8")
                .setBody("<html>login</html>"),
        )

        val error = (client.fetchBytes(server.url("/h/page.jpg").toString(), "https://e-hentai.org/") as AppResult.Failure).error

        assertTrue(error is AppError.Parse)
        assertEquals(listOf("content_type"), (error as AppError.Parse).missingFields)
        // A 200 HTML page is still a successful transport response, so the source stays healthy.
        assertNull(policy.imageSources.snapshot().health.first { it.source == ImageSource.EHGT }.unavailableUntilMillis)
    }

    @Test
    fun emptyBodyIsRejected() = runBlocking {
        val (client, _) = imageClient()
        server.enqueue(MockResponse().setHeader("Content-Type", "image/png").setBody(""))
        val error = (client.fetchBytes(server.url("/h/empty.png").toString(), "https://e-hentai.org/") as AppResult.Failure).error
        assertTrue(error is AppError.Parse)
        assertEquals(listOf("body"), (error as AppError.Parse).missingFields)
    }

    @Test
    fun sourceFailuresAreReportedAndDriveImageSourceCooldown() = runBlocking {
        val (client, policy) = imageClient(sourceForHost = { ImageSource.EHGT })
        server.enqueue(MockResponse().setResponseCode(502).setBody("bad gateway"))

        val result = client.fetchBytes(server.url("/h/page.jpg").toString(), "https://e-hentai.org/")

        assertTrue(result is AppResult.Failure)
        assertEquals(AppError.Http(502), (result as AppResult.Failure).error)
        val snapshot = policy.imageSources.snapshot()
        assertEquals(ImageSource.HATH, snapshot.active)
        val ehgt = snapshot.health.first { it.source == ImageSource.EHGT }
        assertEquals(1, ehgt.consecutiveFailures)
        assertEquals(clock.nowMillis + 30_000, ehgt.unavailableUntilMillis)
    }

    @Test
    fun offlineFailureDoesNotPenalizeSourceAndSuccessClearsEarlierFailures() = runBlocking {        val (offlineClient, offlinePolicy) = imageClient(connectivity = { false }, sourceForHost = { ImageSource.HATH })
        assertTrue(
            offlineClient.fetch(server.url("/h/page.jpg").toString(), "https://e-hentai.org/") is AppResult.Failure,
        )
        val offlineHealth = offlinePolicy.imageSources.snapshot().health.first { it.source == ImageSource.HATH }
        assertEquals(0, offlineHealth.consecutiveFailures)
        assertNull(offlineHealth.unavailableUntilMillis)

        val store = cookieStore()
        val factory = factory(store)
        val policy = factory.createSiteNetworkPolicy(
            profile = SiteProfile.of(Site.EHENTAI),
            imageConfig = ImageSourceConfig(failureThreshold = 2, cooldownMillis = 30_000),
        )
        val client = ImageHttpClient(
            httpClient = factory.createImageClient(),
            policy = policy,
            sourceForHost = { ImageSource.HATH },
            logSink = { logs += it },
        )
        policy.imageSources.onFailure(ImageSource.HATH)
        assertEquals(1, policy.imageSources.snapshot().health.first { it.source == ImageSource.HATH }.consecutiveFailures)
        server.enqueue(MockResponse().setHeader("Content-Type", "image/jpeg").setBody("ok"))

        assertTrue(
            client.fetchBytes(server.url("/h/ok.jpg").toString(), "https://e-hentai.org/") is AppResult.Success,
        )
        val recovered = policy.imageSources.snapshot().health.first { it.source == ImageSource.HATH }
        assertEquals(0, recovered.consecutiveFailures)
        assertFalse(policy.imageSources.isCoolingDown(ImageSource.HATH))
        assertTrue(logs.none { it.contains("cookie", ignoreCase = true) })
    }

    @Test
    fun fetchBytesFollowsFullimgRedirectOnlyWhenRequested() = runBlocking {
        val factory = factory(cookieStore())
        val policy = factory.createSiteNetworkPolicy(
            profile = SiteProfile.of(Site.EHENTAI),
            imageConfig = ImageSourceConfig(failureThreshold = 2, cooldownMillis = 30_000),
        )
        val client = ImageHttpClient(
            httpClient = factory.createImageClient(),
            policy = policy,
            sourceForHost = { null },
            logSink = { logs += it },
            redirectingHttpClient = factory.createImageRedirectClient(),
        )
        val fullUrl = server.url("/fullimg.php?gid=1363978&page=10&key=qt2hwrx98a4").toString()
        val referer = "https://e-hentai.org/s/0e82cbc893/1363978-10"

        server.enqueue(
            MockResponse()
                .setResponseCode(302)
                .setHeader("Location", server.url("/cdn/original.jpg").toString()),
        )
        server.enqueue(
            MockResponse()
                .setHeader("Content-Type", "image/jpeg")
                .setBody("original-bytes"),
        )

        val followed = client.fetchBytes(fullUrl, referer, followRedirects = true)
        assertArrayEquals("original-bytes".toByteArray(), (followed as AppResult.Success).value)
        val fullRequest = server.takeRequest(2, TimeUnit.SECONDS)!!
        val redirected = server.takeRequest(2, TimeUnit.SECONDS)!!
        assertEquals("/fullimg.php?gid=1363978&page=10&key=qt2hwrx98a4", fullRequest.path)
        assertEquals(referer, fullRequest.getHeader("Referer"))
        assertEquals("/cdn/original.jpg", redirected.path)
        assertEquals(referer, redirected.getHeader("Referer"))

        server.enqueue(
            MockResponse()
                .setResponseCode(302)
                .setHeader("Location", server.url("/cdn/original.jpg").toString()),
        )
        val direct = client.fetchBytes(fullUrl, referer)
        assertTrue(direct is AppResult.Failure)
        assertEquals(AppError.Http(302), (direct as AppResult.Failure).error)
    }
}
