package com.emaki.core.network

import com.emaki.core.common.result.AppResult
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.util.concurrent.TimeUnit

@Suppress("DEPRECATION")
class HttpClientLoggingTest {
    @get:Rule
    val server = MockWebServer()

    private val logs = mutableListOf<String>()

    private fun client(verbose: Boolean): HttpClient = HttpClientFactory(
        config = NetworkConfig(verboseLogging = verbose, retry = RetryPolicy(maxAttempts = 1)),
        logSink = NetworkLogSink { logs += it },
        delayBeforeRetry = { },
    ).createSiteClient()

    @Test
    fun verboseLoggingRedactsSensitiveHeadersQueryAndCookies() = runBlocking {
        server.enqueue(
            MockResponse()
                .setHeader("Content-Type", "text/plain")
                .setHeader("Set-Cookie", "sk=super-secret-setcookie; HttpOnly")
                .setHeader("X-Reply", "visible-reply")
                .setBody("hidden-body"),
        )
        val request = HttpRequest(
            url = server.url(
                "/g/1?page=2&ipb_member_id=super-secret-member&ipb_pass_hash=super-secret-hash&sk=super-secret-query-key",
            ).toString(),
            headers = mapOf(
                "Cookie" to "ipb_member_id=super-secret-member; sk=super-secret-cookie",
                "Authorization" to "Bearer super-secret-auth",
                "X-Custom" to "visible-request-header",
            ),
        )

        val response = client(verbose = true).execute(request)
        assertTrue(response is AppResult.Success)

        val snapshot = logs.joinToString("\n")
        assertTrue(snapshot.contains("GET"))
        assertTrue(snapshot.contains("page=2"))
        assertTrue(snapshot.contains("X-Custom: visible-request-header"))
        assertTrue(snapshot.contains("X-Reply: visible-reply"))
        assertTrue(snapshot.contains("200"))
        assertTrue(snapshot.contains(NetworkLogRedactor.REDACTED))
        assertFalse(snapshot.contains("super-secret"))
        assertFalse(snapshot.contains("hidden-body"))

        val recorded = server.takeRequest(2, TimeUnit.SECONDS)!!
        assertEquals("visible-request-header", recorded.getHeader("X-Custom"))
    }

    @Test
    fun loggingIsSilentWhenDisabled() = runBlocking {
        server.enqueue(MockResponse().setBody("ok"))
        val response = client(verbose = false).execute(HttpRequest.get(server.url("/quiet").toString()))
        assertTrue(response is AppResult.Success)
        assertTrue(logs.isEmpty())
    }

    @Test
    fun redactorSanitizesUrlQueriesAndHeaders() {
        val url = "https://e-hentai.org/g/1/?page=2&ipb_member_id=abc&ipb_pass_hash=def&sk=ghi&f_shash=jkl".toHttpUrl()
        val sanitized = NetworkLogRedactor.sanitizeUrl(url)

        assertTrue(sanitized.startsWith("https://e-hentai.org/g/1/?"))
        assertTrue(sanitized.contains("page=2"))
        assertFalse(sanitized.contains("abc"))
        assertFalse(sanitized.contains("def"))
        assertFalse(sanitized.contains("ghi"))
        assertFalse(sanitized.contains("jkl"))
        assertEquals(4, Regex(Regex.escape(NetworkLogRedactor.REDACTED)).findAll(sanitized).count())

        assertEquals(NetworkLogRedactor.REDACTED, NetworkLogRedactor.sanitizeHeader("Set-Cookie", "a=b"))
        assertEquals(NetworkLogRedactor.REDACTED, NetworkLogRedactor.sanitizeHeader("Authorization", "Bearer x"))
        assertEquals(NetworkLogRedactor.REDACTED, NetworkLogRedactor.sanitizeHeader("Cookie", "a=b"))
        assertEquals(NetworkLogRedactor.REDACTED, NetworkLogRedactor.sanitizeHeader("Proxy-Authorization", "Basic x"))
        assertEquals("plain", NetworkLogRedactor.sanitizeHeader("X-Test", "plain"))
    }

    @Test
    fun redactorLeavesUrlsWithoutQueryUntouched() {
        val url = "https://e-hentai.org/g/123/abcdef/".toHttpUrl()
        assertEquals(url.toString(), NetworkLogRedactor.sanitizeUrl(url))
    }
}
