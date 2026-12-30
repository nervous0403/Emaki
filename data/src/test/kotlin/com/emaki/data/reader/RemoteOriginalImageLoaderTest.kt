package com.emaki.data.reader

import com.emaki.core.common.result.AppError
import com.emaki.core.common.result.AppResult
import com.emaki.core.network.HttpClientFactory
import com.emaki.core.network.ImageHttpClient
import com.emaki.core.network.NetworkConfig
import com.emaki.core.network.RetryPolicy
import com.emaki.core.testing.FakeReaderPageSource
import com.emaki.domain.reader.PageImageMime
import com.emaki.domain.reader.ReaderGalleryRef
import com.emaki.domain.reader.ReaderPage
import com.emaki.domain.reader.ReaderPageAddress
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import okhttp3.CookieJar
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.util.concurrent.TimeUnit

@Suppress("DEPRECATION")
class RemoteOriginalImageLoaderTest {
    @get:Rule
    val server = MockWebServer()

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val gallery = ReaderGalleryRef(gid = 4391411L, token = "775e342b18")
    private val page = ReaderPage(index = 9)

    private fun loader(
        address: ReaderPageAddress,
    ): Pair<RemoteOriginalImageLoader, FakeReaderPageSource> {
        val factory = HttpClientFactory(
            config = NetworkConfig(retry = RetryPolicy(maxAttempts = 1)),
            cookieJar = CookieJar.NO_COOKIES,
        )
        val imageClient = ImageHttpClient(
            httpClient = factory.createImageClient(),
            policy = factory.createSiteNetworkPolicy(),
            redirectingHttpClient = factory.createImageRedirectClient(),
        )
        val source = FakeReaderPageSource(onResolvePage = { _, _ -> AppResult.Success(address) })
        val fetcher = PageBytesFetcherImpl(imageClient, Dispatchers.Unconfined)
        return RemoteOriginalImageLoader(source, fetcher, imageClient) to source
    }

    private fun remoteAddress(
        imageUrl: String = server.url("/h/standard.jpg").toString(),
        originalImageUrl: String? = server.url("/fullimg.php?gid=4391411&page=10&key=qt2hwrx98a4").toString(),
        skipHathKey: String? = "26664-430636",
    ): ReaderPageAddress.Remote = ReaderPageAddress.Remote(
        imageUrl = imageUrl,
        referer = server.url("/s/22be9abe3f/4391411-10").toString(),
        pageUrl = server.url("/s/22be9abe3f/4391411-10").toString(),
        originalImageUrl = originalImageUrl,
        skipHathKey = skipHathKey,
    )

    @Test
    fun followsFullimgRedirectAndPreservesReferer() = runBlocking {
        val address = remoteAddress()
        val (loader, _) = loader(address)
        val pngBytes = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 1, 2, 3)
        server.enqueue(
            MockResponse()
                .setResponseCode(302)
                .setHeader("Location", server.url("/cdn/original.png").toString()),
        )
        server.enqueue(
            MockResponse()
                .setHeader("Content-Type", "image/png")
                .setBody(okio.Buffer().write(pngBytes)),
        )

        val image = (loader.loadOriginal(gallery, page) as AppResult.Success).value

        assertTrue(image.isOriginal)
        assertEquals(PageImageMime.PNG, image.mimeType)
        assertArrayEquals(pngBytes, image.bytes)
        val fullRequest = server.takeRequest(2, TimeUnit.SECONDS)!!
        val redirected = server.takeRequest(2, TimeUnit.SECONDS)!!
        assertEquals("/fullimg.php?gid=4391411&page=10&key=qt2hwrx98a4", fullRequest.path)
        assertEquals(address.referer, fullRequest.getHeader("Referer"))
        assertEquals("/cdn/original.png", redirected.path)
        assertEquals(address.referer, redirected.getHeader("Referer"))
    }

    @Test
    fun retriesOriginalWithSkipHathKeyWhenFirstAttemptFails() = runBlocking {
        val address = remoteAddress()
        val (loader, _) = loader(address)
        server.enqueue(MockResponse().setResponseCode(502).setBody("hath down"))
        server.enqueue(MockResponse().setHeader("Content-Type", "image/jpeg").setBody("original-retry"))

        val image = (loader.loadOriginal(gallery, page) as AppResult.Success).value

        assertTrue(image.isOriginal)
        assertEquals(PageImageMime.JPEG, image.mimeType)
        assertArrayEquals("original-retry".toByteArray(), image.bytes)
        val first = server.takeRequest(2, TimeUnit.SECONDS)!!
        val second = server.takeRequest(2, TimeUnit.SECONDS)!!
        assertEquals("/fullimg.php?gid=4391411&page=10&key=qt2hwrx98a4", first.path)
        assertEquals("/fullimg.php?gid=4391411&page=10&key=qt2hwrx98a4&nl=26664-430636", second.path)
        assertEquals(2, server.requestCount)
    }

    @Test
    fun fallsBackToStandardImageAndReportsWhyWhenOriginalFails() = runBlocking {
        val address = remoteAddress()
        val (loader, _) = loader(address)
        server.enqueue(MockResponse().setResponseCode(502).setBody("bad"))
        server.enqueue(MockResponse().setResponseCode(502).setBody("still bad"))
        server.enqueue(MockResponse().setHeader("Content-Type", "image/jpeg").setBody("standard-jpeg"))

        val image = (loader.loadOriginal(gallery, page) as AppResult.Success).value

        assertFalse(image.isOriginal)
        assertEquals(AppError.Http(502), image.originalError)
        assertEquals(PageImageMime.JPEG, image.mimeType)
        assertArrayEquals("standard-jpeg".toByteArray(), image.bytes)
        assertEquals(3, server.requestCount)
        server.takeRequest(2, TimeUnit.SECONDS)
        server.takeRequest(2, TimeUnit.SECONDS)
        val third = server.takeRequest(2, TimeUnit.SECONDS)!!
        assertEquals("/h/standard.jpg", third.path)
    }

    @Test
    fun missingOriginalLinkFallsBackWithoutRequestingFullimg() = runBlocking {
        val address = remoteAddress(originalImageUrl = null)
        val (loader, _) = loader(address)
        server.enqueue(MockResponse().setHeader("Content-Type", "image/jpeg").setBody("standard-only"))

        val image = (loader.loadOriginal(gallery, page) as AppResult.Success).value

        assertFalse(image.isOriginal)
        val error = image.originalError as AppError.Parse
        assertEquals(listOf("original_image"), error.missingFields)
        assertArrayEquals("standard-only".toByteArray(), image.bytes)
        assertEquals(1, server.requestCount)
        assertEquals("/h/standard.jpg", server.takeRequest(2, TimeUnit.SECONDS)!!.path)
    }

    @Test
    fun returnsFailureWhenBothOriginalAndStandardFail() = runBlocking {
        val address = remoteAddress(skipHathKey = null)
        val (loader, _) = loader(address)
        server.enqueue(MockResponse().setResponseCode(502).setBody("bad"))
        server.enqueue(MockResponse().setResponseCode(503).setBody("standard bad"))

        val result = loader.loadOriginal(gallery, page)

        assertEquals(AppError.Http(503), (result as AppResult.Failure).error)
        assertEquals(2, server.requestCount)
    }

    @Test
    fun offlineLocalFileIsReturnedAsOriginal() = runBlocking {
        val file = java.io.File(tempFolder.root, "offline_1.webp")
        val webp = "RIFFxxxxWEBP".toByteArray()
        file.writeBytes(webp)
        val (loader, _) = loader(ReaderPageAddress.LocalFile(file.absolutePath))

        val image = (loader.loadOriginal(gallery, page) as AppResult.Success).value

        assertTrue(image.isOriginal)
        assertEquals(PageImageMime.WEBP, image.mimeType)
        assertArrayEquals(webp, image.bytes)
        assertEquals(0, server.requestCount)
    }
}
