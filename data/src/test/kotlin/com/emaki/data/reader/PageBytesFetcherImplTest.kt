package com.emaki.data.reader

import com.emaki.core.common.result.AppError
import com.emaki.core.common.result.AppResult
import com.emaki.core.network.HttpClientFactory
import com.emaki.core.network.ImageHttpClient
import com.emaki.core.network.NetworkConfig
import com.emaki.core.network.RetryPolicy
import com.emaki.domain.reader.ReaderPageAddress
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import okhttp3.CookieJar
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.concurrent.TimeUnit

@Suppress("DEPRECATION")
class PageBytesFetcherImplTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    @get:Rule
    val server = MockWebServer()

    private fun fetcher(): PageBytesFetcherImpl {
        val factory = HttpClientFactory(
            config = NetworkConfig(retry = RetryPolicy(maxAttempts = 1)),
            cookieJar = CookieJar.NO_COOKIES,
        )
        val imageHttpClient = ImageHttpClient(
            httpClient = factory.createImageClient(),
            policy = factory.createSiteNetworkPolicy(),
        )
        return PageBytesFetcherImpl(imageHttpClient, Dispatchers.Unconfined)
    }

    @Test
    fun readsOfflineLocalFileAndReportsMissingOrEmptyFiles() = runBlocking {
        val file = File(tempFolder.root, "1.jpg").apply { writeBytes(ByteArray(5) { 3 }) }
        val fetcher = fetcher()

        val success = fetcher.fetch(ReaderPageAddress.LocalFile(file.absolutePath))
        assertArrayEquals(ByteArray(5) { 3 }, (success as AppResult.Success).value)

        val missing = fetcher.fetch(ReaderPageAddress.LocalFile(File(tempFolder.root, "missing.jpg").absolutePath))
        assertTrue((missing as AppResult.Failure).error is AppError.Storage)

        val empty = File(tempFolder.root, "empty.jpg").apply { writeBytes(ByteArray(0)) }
        val emptyResult = fetcher.fetch(ReaderPageAddress.LocalFile(empty.absolutePath))
        assertTrue((emptyResult as AppResult.Failure).error is AppError.Parse)
        assertEquals(0, server.requestCount)
    }

    @Test
    fun fetchesRemotePageBytesWithRefererThroughImageClient() = runBlocking {
        val fetcher = fetcher()
        server.enqueue(
            MockResponse()
                .setHeader("Content-Type", "image/jpeg")
                .setBody("remote-jpeg"),
        )

        val address = ReaderPageAddress.Remote(
            imageUrl = server.url("/h/1.jpg").toString(),
            referer = "https://e-hentai.org/s/0e82cbc893/1-1",
        )
        val result = fetcher.fetch(address)

        assertArrayEquals("remote-jpeg".toByteArray(), (result as AppResult.Success).value)
        val recorded = server.takeRequest(2, TimeUnit.SECONDS)!!
        assertEquals("https://e-hentai.org/s/0e82cbc893/1-1", recorded.getHeader("Referer"))
    }

    @Test
    fun retriesRemoteImageWithSkipHathKeyWhenFirstAttemptFails() = runBlocking {
        val fetcher = fetcher()
        server.enqueue(MockResponse().setResponseCode(502).setBody("bad gateway"))
        server.enqueue(MockResponse().setHeader("Content-Type", "image/jpeg").setBody("retried-jpeg"))

        val address = ReaderPageAddress.Remote(
            imageUrl = server.url("/h/1.jpg?ks=abc").toString(),
            referer = "https://e-hentai.org/s/0e82cbc893/1-1",
            skipHathKey = "26664-430636",
        )
        val result = fetcher.fetch(address)

        assertArrayEquals("retried-jpeg".toByteArray(), (result as AppResult.Success).value)
        val first = server.takeRequest(2, TimeUnit.SECONDS)!!
        val second = server.takeRequest(2, TimeUnit.SECONDS)!!
        assertEquals("/h/1.jpg?ks=abc", first.path)
        assertEquals("/h/1.jpg?ks=abc&nl=26664-430636", second.path)
        assertEquals("https://e-hentai.org/s/0e82cbc893/1-1", second.getHeader("Referer"))
    }

    @Test
    fun skipHathRetryIsSkippedWhenKeyMissingOrNotRetryable() = runBlocking {
        val fetcher = fetcher()
        server.enqueue(MockResponse().setResponseCode(502).setBody("bad gateway"))

        val withoutKey = ReaderPageAddress.Remote(
            imageUrl = server.url("/h/1.jpg").toString(),
            referer = "https://e-hentai.org/s/0e82cbc893/1-1",
        )
        val first = fetcher.fetch(withoutKey)
        assertEquals(AppError.Http(502), (first as AppResult.Failure).error)
        assertEquals(1, server.requestCount)

        server.enqueue(MockResponse().setResponseCode(429).setBody("slow down"))
        val rateLimited = ReaderPageAddress.Remote(
            imageUrl = server.url("/h/2.jpg").toString(),
            referer = "https://e-hentai.org/s/0e82cbc893/1-1",
            skipHathKey = "26664-430636",
        )
        val second = fetcher.fetch(rateLimited)
        assertTrue((second as AppResult.Failure).error is AppError.RateLimited)
        assertEquals(2, server.requestCount)
    }
}
