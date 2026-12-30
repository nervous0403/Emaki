package com.emaki.data.remote

import android.app.Application
import com.emaki.core.common.result.AppError
import com.emaki.core.common.result.AppResult
import com.emaki.data.FakeClock
import com.emaki.data.enqueueHtml
import com.emaki.data.enqueueHtmlBody
import com.emaki.data.failureOrThrow
import com.emaki.data.newSiteContentSource
import com.emaki.data.successOrThrow
import com.emaki.domain.download.ArchiveRequestOutcome
import com.emaki.domain.download.DownloadErrors
import com.emaki.domain.gallery.ArchiveOptionKind
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@org.robolectric.annotation.ConscryptMode(org.robolectric.annotation.ConscryptMode.Mode.OFF)
@Config(application = Application::class, sdk = [36])
@Suppress("DEPRECATION")
class ArchiveRemoteClientImplTest {
    @get:Rule
    val server = MockWebServer()

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val clock = FakeClock()

    private fun client(): ArchiveRemoteClientImpl =
        ArchiveRemoteClientImpl(newSiteContentSource(server, tempFolder, clock))

    @Test
    fun requestArchivePostsDirectAndHathFormsAndMapsOutcomes() = runBlocking {
        server.enqueueHtml("archive_ready.html")
        server.enqueueHtml("archive_request_queued.html")
        server.enqueueHtml("archive_request_insufficient_gp.html")
        server.enqueueHtml("archive_request_link_expired.html")
        server.enqueueHtml("archive_ready.html")

        val client = client()
        val ready = client.requestArchive(
            gid = 4373431L,
            token = "4b7c0cab85",
            kind = ArchiveOptionKind.DIRECT,
            optionKey = "org",
            optionLabel = "Download Original Archive",
        ).successOrThrow()
        assertEquals(
            ArchiveRequestOutcome.Ready(
                "https://e-hentai.org/archiver.php?gid=4373431&token=4b7c0cab85&act=download&key=abc123",
            ),
            ready,
        )
        val directRequest = server.takeRequest(2, TimeUnit.SECONDS)!!
        assertEquals("POST", directRequest.method)
        assertEquals("/archiver.php?gid=4373431&token=4b7c0cab85", directRequest.path)
        assertEquals(
            "dltype=org&dlcheck=Download+Original+Archive",
            directRequest.body.readUtf8(),
        )

        assertEquals(
            ArchiveRequestOutcome.Queued,
            client.requestArchive(4373431L, "4b7c0cab85", ArchiveOptionKind.DIRECT, "org", "Original")
                .successOrThrow(),
        )
        assertEquals(
            ArchiveRequestOutcome.InsufficientFunds,
            client.requestArchive(4373431L, "4b7c0cab85", ArchiveOptionKind.DIRECT, "res", "Resample")
                .successOrThrow(),
        )
        assertEquals(
            ArchiveRequestOutcome.LinkExpired,
            client.checkArchive(4373431L, "4b7c0cab85").successOrThrow(),
        )
        val hath = client.requestArchive(
            4373431L,
            "4b7c0cab85",
            ArchiveOptionKind.HATH,
            "1280",
            "1280x",
        ).successOrThrow()
        assertTrue(hath is ArchiveRequestOutcome.Ready)
        server.takeRequest(2, TimeUnit.SECONDS)!!
        server.takeRequest(2, TimeUnit.SECONDS)!!
        val checkRequest = server.takeRequest(2, TimeUnit.SECONDS)!!
        assertEquals("GET", checkRequest.method)
        assertEquals("/archiver.php?gid=4373431&token=4b7c0cab85", checkRequest.path)
        val hathRequest = server.takeRequest(2, TimeUnit.SECONDS)!!
        assertEquals("hathdl_xres=1280", hathRequest.body.readUtf8())
    }

    @Test
    fun requestMapsPreparingPollUrlHathUnavailableAndRelativeReadyLink() = runBlocking {
        server.enqueueHtml("archive_request_preparing.html")
        server.enqueueHtml("archive_request_hath_unavailable.html")
        server.enqueueHtml("archive_ready_relative.html")

        val client = client()
        val preparing = client.requestArchive(
            gid = 4373431L,
            token = "4b7c0cab85",
            kind = ArchiveOptionKind.DIRECT,
            optionKey = "res",
            optionLabel = "Download Resample Archive",
        ).successOrThrow()
        assertEquals(
            ArchiveRequestOutcome.Preparing(
                "https://archive.example.test/archive/4373431/0123456789abcdef/abc123/1",
            ),
            preparing,
        )
        val request = server.takeRequest(2, TimeUnit.SECONDS)!!
        assertEquals("/archiver.php?gid=4373431&token=4b7c0cab85", request.path)

        val hath = client.requestArchive(
            gid = 4373431L,
            token = "4b7c0cab85",
            kind = ArchiveOptionKind.HATH,
            optionKey = "800",
            optionLabel = "800x",
        ).successOrThrow()
        assertEquals(ArchiveRequestOutcome.HathUnavailable, hath)
        assertEquals("hathdl_xres=800", server.takeRequest(2, TimeUnit.SECONDS)!!.body.readUtf8())

        val pollUrl = server.url("/archive/4373431/0123456789abcdef/abc123/1").toString()
        val ready = client.checkArchive(4373431L, "4b7c0cab85", pollUrl).successOrThrow()
        val expectedBase = server.url("/").toString().trimEnd('/')
        assertEquals(
            ArchiveRequestOutcome.Ready("$expectedBase/archive/4373431/0123456789abcdef/abc123/1?start=1"),
            ready,
        )
        val pollRequest = server.takeRequest(2, TimeUnit.SECONDS)!!
        assertEquals("GET", pollRequest.method)
        assertEquals("/archive/4373431/0123456789abcdef/abc123/1", pollRequest.path)
    }

    @Test
    fun requestMapsRestrictedAndInvalidParameters() = runBlocking {
        server.enqueueHtml("restricted_login.html")
        val client = client()
        val restricted = client.requestArchive(1L, "tok", ArchiveOptionKind.DIRECT, "org", "Original")
        assertTrue(restricted.failureOrThrow() is AppError.AuthRequired)

        val invalid = client.checkArchive(0L, " ")
        assertEquals(
            AppError.Parse(pageType = "archive_request", missingFields = listOf("token")),
            invalid.failureOrThrow(),
        )
        assertEquals(1, server.requestCount)
    }

    @Test
    fun downloadArchiveStreamsFileAndRejectsNonZipResponses() = runBlocking {
        val zip = "PK\u0003\u0004zip-payload".toByteArray()
        server.enqueue(MockResponse().setHeader("Content-Type", "application/zip").setBody("PK\u0003\u0004zip-payload"))
        val client = client()
        val target = File(tempFolder.root, "download.zip")
        val progress = mutableListOf<Pair<Long, Long?>>()

        val size = client.downloadArchive(server.url("/download/archive.zip").toString(), target) { done, total ->
            progress += done to total
        }.successOrThrow()

        assertEquals(zip.size.toLong(), size)
        assertArrayEquals(zip, target.readBytes())
        assertTrue(progress.isNotEmpty())
        assertEquals("/download/archive.zip", server.takeRequest(2, TimeUnit.SECONDS)!!.path)

        server.enqueueHtmlBody("<div id=\"db\"><p>This download link has expired.</p></div>")
        val expiredTarget = File(tempFolder.root, "expired.zip")
        val expired = client.downloadArchive(server.url("/download/expired.zip").toString(), expiredTarget)
        assertEquals(
            AppError.Storage(detail = DownloadErrors.ARCHIVE_LINK_EXPIRED),
            expired.failureOrThrow(),
        )
        assertFalse(expiredTarget.exists())

        server.enqueueHtmlBody("<div id=\"db\"><p>Something else entirely</p></div>")
        val corruptTarget = File(tempFolder.root, "corrupt.zip")
        val corrupt = client.downloadArchive(server.url("/download/corrupt.zip").toString(), corruptTarget)
        assertEquals(
            AppError.Storage(detail = DownloadErrors.ARCHIVE_CORRUPT),
            corrupt.failureOrThrow(),
        )
        assertFalse(corruptTarget.exists())

        server.enqueueHtmlBody("<div id=\"db\"><p>You do not have enough GP.</p></div>")
        val fundsTarget = File(tempFolder.root, "funds.zip")
        assertEquals(
            AppError.Storage(detail = DownloadErrors.ARCHIVE_INSUFFICIENT_FUNDS),
            client.downloadArchive(server.url("/download/funds.zip").toString(), fundsTarget).failureOrThrow(),
        )
        assertFalse(fundsTarget.exists())

        val unsafe = client.downloadArchive("file:///sdcard/archive.zip", File(tempFolder.root, "unsafe.zip"))
        assertEquals(
            AppError.Parse(pageType = "archive_download", missingFields = listOf("download_url")),
            unsafe.failureOrThrow(),
        )
    }

    @Test
    fun downloadFailsFastWhenOffline() = runBlocking {
        val offlineSource = newSiteContentSource(
            server = server,
            tempFolder = tempFolder,
            clock = clock,
            connectivity = com.emaki.core.common.connectivity.ConnectivityChecker { false },
        )
        val client = ArchiveRemoteClientImpl(offlineSource)
        val target = File(tempFolder.root, "offline.zip")
        val result = client.downloadArchive(server.url("/download/archive.zip").toString(), target)
        assertEquals(AppError.Offline, result.failureOrThrow())
        assertEquals(0, server.requestCount)
        assertFalse(target.exists())
    }
}
