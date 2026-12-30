package com.emaki.data.reader

import android.app.Application
import com.emaki.core.common.result.AppError
import com.emaki.core.common.result.AppResult
import com.emaki.core.database.EmakiDatabase
import com.emaki.data.FakeClock
import com.emaki.data.FakeConnectivity
import com.emaki.data.enqueueHtml
import com.emaki.data.enqueueHtmlBody
import com.emaki.data.failureOrThrow
import com.emaki.data.inMemoryDatabase
import com.emaki.data.newSiteContentSource
import com.emaki.data.repository.GalleryRepositoryImpl
import com.emaki.data.successOrThrow
import com.emaki.domain.gallery.GalleryRepository
import com.emaki.domain.reader.ReaderGalleryRef
import com.emaki.domain.reader.ReaderPageAddress
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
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
class RemoteReaderPageSourceTest {
    @get:Rule
    val server = MockWebServer()

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var db: EmakiDatabase
    private lateinit var galleryRepository: GalleryRepository
    private lateinit var source: RemoteReaderPageSource
    private val gallery = ReaderGalleryRef(gid = 4391411L, token = "775e342b18", title = "Fixture Gallery")

    @Before
    fun setUp() {
        val app = org.robolectric.RuntimeEnvironment.getApplication()
        db = inMemoryDatabase(app)
        val clock = FakeClock()
        val contentSource = newSiteContentSource(server, tempFolder, clock)
        galleryRepository = GalleryRepositoryImpl(
            source = contentSource,
            summaryDao = db.gallerySummaryDao(),
            detailDao = db.galleryDetailDao(),
            clock = clock,
        )
        source = RemoteReaderPageSource(galleryRepository, contentSource)
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun getPageListBuildsAllPagesAndLazilyResolvesShowPages() = runBlocking {
        server.enqueueHtml("gallery_detail_new.html")

        val list = source.getPageList(gallery).successOrThrow()

        assertEquals(31, list.pageCount)
        assertEquals(2, list.previewPages)
        assertEquals(0, list.pages.first().index)
        assertEquals(30, list.pages.last().index)
        val first = list.pages.first()
        assertEquals(server.url("/s/22be9abe3f/4391411-1").toString(), first.pageUrl)
        assertEquals("Hina1.png", first.title)
        assertNull(list.pages[20].pageUrl)
        assertEquals("/g/4391411/775e342b18/", server.takeRequest(2, TimeUnit.SECONDS)!!.path)
    }

    @Test
    fun resolvePageFetchesShowpageWithDetailRefererAndReturnsRemoteAddress() = runBlocking {
        server.enqueueHtml("gallery_detail_new.html")
        val list = source.getPageList(gallery).successOrThrow()
        server.enqueueHtml("showpage_image.html")

        val address = source.resolvePage(gallery, list.pages.first()).successOrThrow() as ReaderPageAddress.Remote

        assertEquals(
            "https://img.example.invalid/h/5c63e9a5810d8d9c/keystamp=1700000000-abcdef1234/10.jpg",
            address.imageUrl,
        )
        assertEquals(server.url("/s/22be9abe3f/4391411-1").toString(), address.referer)
        assertEquals(address.referer, address.pageUrl)
        assertEquals(
            "https://e-hentai.org/fullimg.php?gid=1363978&page=10&key=qt2hwrx98a4",
            address.originalImageUrl,
        )
        assertEquals("26664-430636", address.skipHathKey)

        val detailRequest = server.takeRequest(2, TimeUnit.SECONDS)!!
        assertEquals("/g/4391411/775e342b18/", detailRequest.path)
        val showPageRequest = server.takeRequest(2, TimeUnit.SECONDS)!!
        assertEquals("/s/22be9abe3f/4391411-1", showPageRequest.path)
        assertEquals(server.url("/g/4391411/775e342b18/").toString(), showPageRequest.getHeader("Referer"))
    }

    @Test
    fun resolvePageFetchesLaterPreviewPageOnDemand() = runBlocking {
        server.enqueueHtml("gallery_detail_new.html")
        val list = source.getPageList(gallery).successOrThrow()
        val page25 = list.pages[24]
        assertNull(page25.pageUrl)
        server.enqueueHtmlBody(previewPageHtml(21..31))
        server.enqueueHtml("showpage_image.html")

        val address = source.resolvePage(gallery, page25).successOrThrow() as ReaderPageAddress.Remote

        assertEquals(server.url("/s/aa00000019/4391411-25").toString(), address.referer)
        val previewRequest = server.takeRequest(2, TimeUnit.SECONDS)!!
        assertEquals("/g/4391411/775e342b18/", previewRequest.path)
        val previewPageRequest = server.takeRequest(2, TimeUnit.SECONDS)!!
        assertEquals("/g/4391411/775e342b18/?p=1", previewPageRequest.path)
        val showPageRequest = server.takeRequest(2, TimeUnit.SECONDS)!!
        assertEquals("/s/aa00000019/4391411-25", showPageRequest.path)
        assertEquals(server.url("/g/4391411/775e342b18/").toString(), showPageRequest.getHeader("Referer"))
    }

    @Test
    fun resolvePageDistinguishesLoginRestrictedLoadingAndQuotaPages() = runBlocking {
        server.enqueueHtml("gallery_detail_new.html")
        val list = source.getPageList(gallery).successOrThrow()

        server.enqueueHtml("restricted_login.html")
        assertTrue(source.resolvePage(gallery, list.pages[0]).failureOrThrow() is AppError.AuthRequired)

        server.enqueueHtml("restricted_captcha.html")
        assertTrue(source.resolvePage(gallery, list.pages[1]).failureOrThrow() is AppError.SiteChallenge)

        server.enqueueHtml("showpage_loading.html")
        val loading = source.resolvePage(gallery, list.pages[2]).failureOrThrow()
        assertTrue(loading is AppError.Parse)
        assertEquals("showpage", (loading as AppError.Parse).pageType)
        assertEquals(listOf("loading"), loading.missingFields)

        server.enqueueHtml("showpage_quota.html")
        assertTrue(source.resolvePage(gallery, list.pages[3]).failureOrThrow() is AppError.RateLimited)
    }

    @Test
    fun offlineGetPageListFailsFastWithoutRequests() = kotlinx.coroutines.runBlocking {
        val offlineSource = newSiteContentSource(
            server = server,
            tempFolder = tempFolder,
            clock = FakeClock(),
            connectivity = FakeConnectivity(online = false),
        )
        val repo = GalleryRepositoryImpl(
            source = offlineSource,
            summaryDao = db.gallerySummaryDao(),
            detailDao = db.galleryDetailDao(),
            clock = FakeClock(),
        )
        val remote = RemoteReaderPageSource(repo, offlineSource)

        assertTrue(remote.getPageList(gallery).failureOrThrow() is AppError.Offline)
        assertEquals(0, server.requestCount)
    }

    @Test
    fun detailFailurePropagatesAsReaderError() = runBlocking {
        server.enqueueHtml("restricted_login.html")

        assertTrue(source.getPageList(gallery).failureOrThrow() is AppError.AuthRequired)
    }

    private fun previewPageHtml(pages: IntRange): String {
        val items = pages.joinToString("\n") { page ->
            val token = "aa" + page.toString(16).padStart(8, '0')
            """
            <div class="gdtm" style="height:170px">
              <div style="margin:1px auto 0; width:100px; height:34px; background:transparent url(https://ehgt.org/m/002217/4391411-${page - 1}.jpg) -0px 0 no-repeat">
                <a href="https://e-hentai.org/s/$token/4391411-$page"><img alt="$page" title="Page $page: page-$page.jpg" src="https://ehgt.org/g/blank.gif" style="width:100px; height:33px;" /></a>
              </div>
            </div>
            """.trimIndent()
        }
        return "<html><body><div id=\"gdt\">$items</div></body></html>"
    }
}
