package com.emaki.core.network

import com.emaki.core.common.result.AppError
import com.emaki.core.common.result.AppResult
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.concurrent.TimeUnit

@Suppress("DEPRECATION")
class SessionValidatorTest {
    @get:Rule
    val server = MockWebServer()

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val clock = FakeClock()
    private val policy = mockFriendlyPolicy()
    private val store by lazy {
        CookieStore(File(tempFolder.root, "cookies.bin"), JvmAesGcmCipher(), clock, policy)
    }

    private fun validator(): SessionValidator {
        val factory = HttpClientFactory(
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
            cookieJar = store,
            delayBeforeRetry = { },
        )
        return SessionValidator(
            httpClient = factory.createSiteClient(),
            probeConfig = SessionProbeConfig(
                eHomeUrl = server.url("/home.php").toString(),
                exHomeUrl = server.url("/ex/").toString(),
            ),
        )
    }

    private fun enqueueHtml(body: String) {
        server.enqueue(
            MockResponse()
                .setHeader("Content-Type", "text/html; charset=utf-8")
                .setBody(body),
        )
    }

    private fun saveKeepCookie() {
        val host = server.url("/").host
        store.save(
            testCookie(
                "keep",
                "1",
                domain = host,
                hostOnly = true,
                expiresAt = clock.nowMillis + 60_000,
            ),
        )
    }

    private fun AppResult<SessionState>.expectFailure(): AppError = when (this) {
        is AppResult.Success -> throw AssertionError("expected failure but got $value")
        is AppResult.Failure -> error
    }

    @Test
    fun loggedOutPageUpdatesStateAndKeepsCookies() = runBlocking {
        saveKeepCookie()
        enqueueHtml("<html><body><p>You are not logged in.</p><form action=\"index.php?act=Login\"></form></body></html>")
        val validator = validator()

        assertEquals(AppResult.Success(SessionState.LOGGED_OUT), validator.validate())
        assertEquals(SessionState.LOGGED_OUT, validator.state.value)
        assertEquals(1, server.requestCount)
        assertTrue(store.all().any { it.name == "keep" })
    }

    @Test
    fun loggedInAndExAccessibleEndsLoggedIn() = runBlocking {
        enqueueHtml("<html><body><p>You are currently logged in as: tester</p></body></html>")
        enqueueHtml("<html><body>ExHentai front page</body></html>")
        val validator = validator()

        assertEquals(AppResult.Success(SessionState.LOGGED_IN), validator.validate())
        assertEquals(SessionState.LOGGED_IN, validator.state.value)
        assertEquals(2, server.requestCount)
    }

    @Test
    fun loggedInButExSadPandaIsForbidden() = runBlocking {
        enqueueHtml("<html><body>Logged in as: tester</body></html>")
        server.enqueue(
            MockResponse()
                .setHeader("Content-Type", "image/gif")
                .setHeader("Content-Disposition", "inline; filename=\"sadpanda.jpg\"")
                .setBody("GIF89a-sad-panda"),
        )
        val validator = validator()

        assertEquals(AppResult.Success(SessionState.EXHENTAI_FORBIDDEN), validator.validate())
        assertEquals(SessionState.EXHENTAI_FORBIDDEN, validator.state.value)
    }

    @Test
    fun loggedInButExEmptyBodyIsForbidden() = runBlocking {
        enqueueHtml("<html><body>You are now logged in as: tester</body></html>")
        enqueueHtml("")
        val validator = validator()

        assertEquals(AppResult.Success(SessionState.EXHENTAI_FORBIDDEN), validator.validate())
        assertEquals(SessionState.EXHENTAI_FORBIDDEN, validator.state.value)
    }

    @Test
    fun loggedInButExReturns403IsForbidden() = runBlocking {
        enqueueHtml("<html><body>act=Logout</body></html>")
        server.enqueue(MockResponse().setResponseCode(403).setBody("forbidden"))
        val validator = validator()

        assertEquals(AppResult.Success(SessionState.EXHENTAI_FORBIDDEN), validator.validate())
        assertEquals(SessionState.EXHENTAI_FORBIDDEN, validator.state.value)
    }

    @Test
    fun nullExHomeUrlSkipsExHentaiProbe() = runBlocking {
        enqueueHtml("<html><body><p>You are currently logged in as: tester</p></body></html>")
        val validator = validator()

        assertEquals(
            AppResult.Success(SessionState.LOGGED_IN),
            validator.validate(
                SessionProbeConfig(
                    eHomeUrl = server.url("/home.php").toString(),
                    exHomeUrl = null,
                ),
            ),
        )
        assertEquals(SessionState.LOGGED_IN, validator.state.value)
        assertEquals(1, server.requestCount)
    }

    @Test
    fun ambiguousHomePageReturnsParseFailureWithoutChangingState() = runBlocking {
        saveKeepCookie()
        enqueueHtml("unexpected non-html payload")
        val validator = validator()

        assertEquals(
            AppError.Parse(pageType = "session", missingFields = listOf("session_state")),
            validator.validate().expectFailure(),
        )
        assertEquals(SessionState.UNKNOWN, validator.state.value)
        assertEquals(1, server.requestCount)
        assertTrue(store.all().any { it.name == "keep" })
    }

    @Test
    fun loggedInHomeWithoutLegacyMarkersIsClassifiedLoggedIn() = runBlocking {
        // Real authenticated /home.php returns the My Home page with a BOM and no "logged in as" copy.
        enqueueHtml("﻿<!DOCTYPE html><html><body><div>My Stats</div><div>My Tags</div></body></html>")
        enqueueHtml("<html><body>ExHentai front page</body></html>")
        val validator = validator()

        assertEquals(AppResult.Success(SessionState.LOGGED_IN), validator.validate())
        assertEquals(SessionState.LOGGED_IN, validator.state.value)
        assertEquals(2, server.requestCount)
    }

    @Test
    fun loginRequiredPageIsClassifiedLoggedOut() = runBlocking {
        enqueueHtml("<html><body><div class=\"d\"><p>This page requires you to log on.</p></div></body></html>")
        val validator = validator()

        assertEquals(AppResult.Success(SessionState.LOGGED_OUT), validator.validate())
        assertEquals(SessionState.LOGGED_OUT, validator.state.value)
        assertEquals(1, server.requestCount)
    }

    @Test
    fun cloudflareChallengeMapsToSiteChallengeFailure() = runBlocking {
        saveKeepCookie()
        enqueueHtml("<html><title>Just a moment...</title><div id=\"cf-chl-widget\"></div></html>")
        val validator = validator()

        val error = validator.validate().expectFailure()
        assertTrue(error is AppError.SiteChallenge && error.reason == "session_probe")
        assertEquals(SessionState.UNKNOWN, validator.state.value)
        assertTrue(store.all().any { it.name == "keep" })
    }

    @Test
    fun homeProbeFailureLeavesStateAndCookiesUntouched() = runBlocking {
        val validator = validator()
        enqueueHtml("<html><body>Logged in as: tester</body></html>")
        enqueueHtml("<html><body>ok</body></html>")
        assertEquals(AppResult.Success(SessionState.LOGGED_IN), validator.validate())

        saveKeepCookie()
        server.enqueue(MockResponse().setResponseCode(500).setBody("oops"))
        assertEquals(AppError.Http(500), validator.validate().expectFailure())
        assertEquals(SessionState.LOGGED_IN, validator.state.value)
        assertTrue(store.all().any { it.name == "keep" })
    }

    @Test
    fun exProbeFailureLeavesStateAndCookiesUntouched() = runBlocking {
        saveKeepCookie()
        enqueueHtml("<html><body>You are currently logged in as: tester</body></html>")
        server.enqueue(MockResponse().setResponseCode(503).setBody("down"))
        val validator = validator()

        assertEquals(AppError.Http(503), validator.validate().expectFailure())
        assertEquals(SessionState.UNKNOWN, validator.state.value)
        assertTrue(store.all().any { it.name == "keep" })
    }

    @Test
    fun timeoutFailureDoesNotClearCookies() = runBlocking {
        saveKeepCookie()
        server.enqueue(MockResponse().setSocketPolicy(okhttp3.mockwebserver.SocketPolicy.NO_RESPONSE))
        val factory = HttpClientFactory(
            config = NetworkConfig(
                site = NetworkConfig().site.copy(
                    timeouts = HttpTimeouts(
                        connectMillis = 1_000,
                        readMillis = 200,
                        writeMillis = 1_000,
                        callMillis = 2_000,
                    ),
                ),
                retry = RetryPolicy(maxAttempts = 1),
            ),
            cookieJar = store,
            delayBeforeRetry = { },
        )
        val validator = SessionValidator(
            httpClient = factory.createSiteClient(),
            probeConfig = SessionProbeConfig(
                eHomeUrl = server.url("/home.php").toString(),
                exHomeUrl = server.url("/ex/").toString(),
            ),
        )

        assertEquals(AppError.Timeout, validator.validate().expectFailure())
        assertEquals(SessionState.UNKNOWN, validator.state.value)
        assertTrue(store.all().any { it.name == "keep" })
    }

    @Test
    fun probeRequestsCarryStoredCookies() = runBlocking {
        val host = server.url("/").host
        store.save(
            testCookie("probe_cookie", "yes", domain = host, hostOnly = true, expiresAt = clock.nowMillis + 60_000),
        )
        enqueueHtml("<p>You are not logged in.</p>")
        val validator = validator()

        assertEquals(AppResult.Success(SessionState.LOGGED_OUT), validator.validate())
        val recorded = server.takeRequest(2, TimeUnit.SECONDS)!!
        assertEquals("probe_cookie=yes", recorded.getHeader("Cookie"))
        assertEquals("GET", recorded.method)
    }

    @Test
    fun resetReturnsStateToUnknown() = runBlocking {
        enqueueHtml("<p>You are not logged in.</p>")
        val validator = validator()
        assertEquals(AppResult.Success(SessionState.LOGGED_OUT), validator.validate())
        validator.reset()
        assertEquals(SessionState.UNKNOWN, validator.state.value)
    }

    @Test
    fun loggedInHomeParsesUsernameFromCurrentMarker() = runBlocking {
        enqueueHtml("<html><body><p>You are currently logged in as: tester</p></body></html>")
        enqueueHtml("<html><body>ExHentai front page</body></html>")
        val validator = validator()

        assertEquals(AppResult.Success(SessionState.LOGGED_IN), validator.validate())
        assertEquals("tester", validator.username.value)
    }

    @Test
    fun forumStyleLoggedInLinkParsesUsername() = runBlocking {
        enqueueHtml(
            "<html><body><p class=\"home\"><b>Logged in as: " +
                "<a href=\"https://forums.e-hentai.org/index.php?showuser=1\">brokendog</a></b></p></body></html>",
        )
        enqueueHtml("<html><body>ExHentai front page</body></html>")
        val validator = validator()

        assertEquals(AppResult.Success(SessionState.LOGGED_IN), validator.validate())
        assertEquals("brokendog", validator.username.value)
    }

    @Test
    fun loginSuccessStyleMarkerParsesUsername() = runBlocking {
        enqueueHtml("<html><body><p>You are now logged in as: alice</p></body></html>")
        enqueueHtml("<html><body>ExHentai front page</body></html>")
        val validator = validator()

        assertEquals(AppResult.Success(SessionState.LOGGED_IN), validator.validate())
        assertEquals("alice", validator.username.value)
    }

    @Test
    fun loggedInPageWithLogoutLinkContainingActLoginStaysLoggedIn() = runBlocking {
        enqueueHtml(
            "<p>Logged in as: tester</p>" +
                "<a href=\"https://forums.e-hentai.org/index.php?act=Login&CODE=03\">Log Out</a>",
        )
        enqueueHtml("<html><body>ok</body></html>")
        val validator = validator()

        assertEquals(AppResult.Success(SessionState.LOGGED_IN), validator.validate())
        assertEquals("tester", validator.username.value)
    }

    @Test
    fun loggedOutAndResetClearUsernameWhileProbeFailureKeepsIt() = runBlocking {
        enqueueHtml("<p>You are currently logged in as: tester</p>")
        enqueueHtml("<html><body>ok</body></html>")
        val validator = validator()
        assertEquals(AppResult.Success(SessionState.LOGGED_IN), validator.validate())
        assertEquals("tester", validator.username.value)

        server.enqueue(MockResponse().setResponseCode(500).setBody("oops"))
        assertTrue(validator.validate() is AppResult.Failure)
        assertEquals("tester", validator.username.value)

        enqueueHtml("<p>You are not logged in.</p>")
        assertEquals(AppResult.Success(SessionState.LOGGED_OUT), validator.validate())
        assertNull(validator.username.value)

        enqueueHtml("<p>You are currently logged in as: tester</p>")
        enqueueHtml("<html><body>ok</body></html>")
        assertEquals(AppResult.Success(SessionState.LOGGED_IN), validator.validate())
        validator.reset()
        assertEquals(SessionState.UNKNOWN, validator.state.value)
        assertNull(validator.username.value)
    }
}
