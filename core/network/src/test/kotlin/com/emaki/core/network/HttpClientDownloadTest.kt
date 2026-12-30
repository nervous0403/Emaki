package com.emaki.core.network

import com.emaki.core.common.result.AppError
import com.emaki.core.common.result.AppResult
import com.emaki.core.common.result.NetworkFailureKind
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okio.Buffer
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.concurrent.TimeUnit

@Suppress("DEPRECATION")
class HttpClientDownloadTest {
    @get:Rule
    val server = MockWebServer()

    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun factory(): HttpClientFactory = HttpClientFactory(
        config = NetworkConfig(
            site = NetworkConfig().site.copy(
                timeouts = HttpTimeouts(
                    connectMillis = 1_000,
                    readMillis = 2_000,
                    writeMillis = 1_000,
                    callMillis = 5_000,
                ),
            ),
            retry = RetryPolicy(maxAttempts = 1),
        ),
        delayBeforeRetry = { },
    )

    @Test
    fun downloadStreamsBodyToFileReportsProgressAndReplacesTarget() = runBlocking {
        val payload = ByteArray(96 * 1024) { index -> (index % 251).toByte() }
        server.enqueue(
            MockResponse()
                .setHeader("Content-Type", "application/zip")
                .setBody(Buffer().write(payload)),
        )
        val target = File(tempFolder.root, "archive.zip")
        target.writeText("stale")
        val progress = mutableListOf<Pair<Long, Long?>>()

        val result = factory().createSiteDownloadClient().downloadToFile(
            HttpRequest.get(server.url("/download/archive.zip").toString()),
            target,
        ) { downloaded, total -> progress += downloaded to total }

        val downloaded = (result as AppResult.Success).value
        assertEquals(payload.size.toLong(), downloaded.sizeBytes)
        assertEquals(payload.size.toLong(), target.length())
        assertArrayEquals(payload, target.readBytes())
        assertEquals(200, downloaded.statusCode)
        assertEquals("application/zip", downloaded.contentType)
        assertEquals(server.url("/download/archive.zip").toString(), downloaded.finalUrl)
        assertTrue(progress.isNotEmpty())
        assertEquals(payload.size.toLong(), progress.last().first)
        assertEquals(payload.size.toLong(), progress.last().second)
        assertFalse(File(tempFolder.root, "archive.zip.tmp").exists())
        val recorded = server.takeRequest(2, TimeUnit.SECONDS)!!
        assertEquals("GET", recorded.method)
        assertEquals("/download/archive.zip", recorded.path)
    }

    @Test
    fun downloadFollowsRedirectsAndCleansUpOnHttpErrors() = runBlocking {
        val payload = "PK\u0003\u0004zip-bytes".toByteArray()
        server.enqueue(
            MockResponse().setResponseCode(302).setHeader("Location", server.url("/mirror/file.zip")),
        )
        server.enqueue(MockResponse().setHeader("Content-Type", "application/zip").setBody(Buffer().write(payload)))
        val target = File(tempFolder.root, "nested/redirected.zip")

        val ok = factory().createSiteDownloadClient().downloadToFile(
            HttpRequest.get(server.url("/download/start").toString()),
            target,
        )
        assertTrue(ok is AppResult.Success)
        assertArrayEquals(payload, target.readBytes())
        assertEquals("/download/start", server.takeRequest(2, TimeUnit.SECONDS)!!.path)
        assertEquals("/mirror/file.zip", server.takeRequest(2, TimeUnit.SECONDS)!!.path)

        server.enqueue(MockResponse().setResponseCode(500).setBody("boom"))
        val failedTarget = File(tempFolder.root, "nested/failed.zip")
        val failure = factory().createSiteDownloadClient().downloadToFile(
            HttpRequest.get(server.url("/download/fail").toString()),
            failedTarget,
        )
        assertTrue(failure is AppResult.Failure)
        assertEquals(AppError.Http(500), (failure as AppResult.Failure).error)
        assertFalse(failedTarget.exists())
        assertFalse(File(failedTarget.parentFile, "failed.zip.tmp").exists())
    }

    @Test
    fun downloadRejectsInvalidUrlWithoutTouchingDisk() = runBlocking {
        val target = File(tempFolder.root, "bad.zip")
        val result = factory().createSiteDownloadClient().downloadToFile(
            HttpRequest.get("not-a-url"),
            target,
        )
        assertTrue(result is AppResult.Failure)
        assertEquals(
            AppError.Network(NetworkFailureKind.INVALID_URL),
            (result as AppResult.Failure).error,
        )
        assertFalse(target.exists())
    }
}
