package com.emaki.data.reader

import android.app.Application
import com.emaki.core.common.result.AppResult
import com.emaki.core.database.EmakiDatabase
import com.emaki.core.network.HttpClientFactory
import com.emaki.core.network.ImageHttpClient
import com.emaki.core.network.NetworkConfig
import com.emaki.core.network.RetryPolicy
import com.emaki.core.network.SiteProfile
import com.emaki.data.FakeClock
import com.emaki.data.enqueueHtml
import com.emaki.data.enqueueHtmlBody
import com.emaki.data.inMemoryDatabase
import com.emaki.data.newCookieStore
import com.emaki.data.newSiteContext
import com.emaki.data.readFixture
import com.emaki.data.remote.SiteContentSource
import com.emaki.data.repository.GalleryRepositoryImpl
import com.emaki.data.successOrThrow
import com.emaki.domain.reader.DecodedPage
import com.emaki.domain.reader.PageDecoder
import com.emaki.domain.reader.PageLoadOrigin
import com.emaki.domain.reader.PageLoadResult
import com.emaki.domain.reader.PageTargetSize
import com.emaki.domain.reader.ReaderGalleryRef
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@org.robolectric.annotation.ConscryptMode(org.robolectric.annotation.ConscryptMode.Mode.OFF)
@Config(application = Application::class, sdk = [36])
@Suppress("DEPRECATION")
class ReaderPipelineIntegrationTest {
    @get:Rule
    val server = MockWebServer()

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var db: EmakiDatabase
    private lateinit var pageSource: RemoteReaderPageSource
    private lateinit var loader: ReaderPageLoaderImpl<String>
    private lateinit var memory: MemoryPageCache<String>
    private lateinit var decoder: CountingDecoder
    private val gallery = ReaderGalleryRef(gid = 4391411L, token = "775e342b18", title = "Fixture")
    private val target = PageTargetSize(width = 100, height = 140)

    private class CountingDecoder : PageDecoder<String> {
        val decodedSizes = mutableListOf<Int>()

        override suspend fun decode(bytes: ByteArray, target: PageTargetSize): AppResult<DecodedPage<String>> {
            decodedSizes += bytes.size
            return AppResult.Success(
                DecodedPage(
                    image = String(bytes, Charsets.UTF_8),
                    width = 100,
                    height = 140,
                    byteSize = bytes.size.toLong() * 2,
                ),
            )
        }
    }

    @Before
    fun setUp() {
        val app = org.robolectric.RuntimeEnvironment.getApplication()
        db = inMemoryDatabase(app)
        val clock = FakeClock()
        val cookieStore = newCookieStore(tempFolder, clock)
        val siteContext = newSiteContext(server, cookieStore, clock)
        val contentSource = SiteContentSource.from(siteContext)
        val galleryRepository = GalleryRepositoryImpl(
            source = contentSource,
            summaryDao = db.gallerySummaryDao(),
            detailDao = db.galleryDetailDao(),
            clock = clock,
        )
        val imageFactory = HttpClientFactory(
            config = NetworkConfig(retry = RetryPolicy(maxAttempts = 1)),
            clock = clock,
            delayBeforeRetry = { },
            cookieJar = cookieStore,
        )
        val imageHttpClient = ImageHttpClient(
            httpClient = imageFactory.createImageClient(),
            policy = imageFactory.createSiteNetworkPolicy(SiteProfile.EHENTAI),
        )
        pageSource = RemoteReaderPageSource(galleryRepository, contentSource)
        memory = MemoryPageCache(maxBytes = 1_000L)
        decoder = CountingDecoder()
        loader = ReaderPageLoaderImpl(
            source = pageSource,
            bytesFetcher = PageBytesFetcherImpl(imageHttpClient, Dispatchers.Unconfined),
            decoder = decoder,
            memoryCache = memory,
            diskCache = DiskPageCacheImpl(
                directory = tempFolder.newFolder(),
                maxBytes = 1_000L,
                clock = clock,
                ioDispatcher = Dispatchers.Unconfined,
            ),
        )
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun remotePageFlowsThroughShowpageImageClientDecodeAndBothCaches() = runBlocking {
        val imageUrl = server.url("/h/10.jpg").toString()
        val showPageBody = readFixture("showpage_image.html").replace(SHOWPAGE_IMAGE_URL, imageUrl)
        server.enqueueHtml("gallery_detail_new.html")
        server.enqueueHtmlBody(showPageBody)
        server.enqueue(
            MockResponse()
                .setHeader("Content-Type", "image/jpeg")
                .setBody("jpeg-page-bytes"),
        )

        val list = pageSource.getPageList(gallery).successOrThrow()
        assertEquals(31, list.pageCount)
        val page = list.pages.first()

        val first = loader.loadPage(gallery, page, target) as PageLoadResult.Success
        assertEquals(PageLoadOrigin.NETWORK, first.loaded.origin)
        assertEquals("jpeg-page-bytes", first.loaded.page.image)
        assertEquals(100, first.loaded.page.width)
        assertEquals(140, first.loaded.page.height)
        assertEquals(1, decoder.decodedSizes.size)
        assertEquals(3, server.requestCount)

        val detailRequest = server.takeRequest(2, TimeUnit.SECONDS)!!
        assertEquals("/g/4391411/775e342b18/", detailRequest.path)
        val showRequest = server.takeRequest(2, TimeUnit.SECONDS)!!
        assertEquals("/s/22be9abe3f/4391411-1", showRequest.path)
        assertEquals(server.url("/g/4391411/775e342b18/").toString(), showRequest.getHeader("Referer"))
        val imageRequest = server.takeRequest(2, TimeUnit.SECONDS)!!
        assertEquals("/h/10.jpg", imageRequest.path)
        assertEquals(server.url("/s/22be9abe3f/4391411-1").toString(), imageRequest.getHeader("Referer"))

        // Memory hit: no network and no decode work.
        val fromMemory = loader.loadPage(gallery, page, target) as PageLoadResult.Success
        assertEquals(PageLoadOrigin.MEMORY, fromMemory.loaded.origin)
        assertEquals(3, server.requestCount)
        assertEquals(1, decoder.decodedSizes.size)

        // Disk hit after clearing memory: decoded again from cached bytes, still no network.
        loader.clearMemory()
        val fromDisk = loader.loadPage(gallery, page, target) as PageLoadResult.Success
        assertEquals(PageLoadOrigin.DISK, fromDisk.loaded.origin)
        assertEquals("jpeg-page-bytes", fromDisk.loaded.page.image)
        assertEquals(3, server.requestCount)
        assertEquals(2, decoder.decodedSizes.size)
        assertEquals(listOf(15, 15), decoder.decodedSizes)
    }

    private companion object {
        const val SHOWPAGE_IMAGE_URL =
            "https://img.example.invalid/h/5c63e9a5810d8d9c/keystamp=1700000000-abcdef1234/10.jpg"
    }
}
