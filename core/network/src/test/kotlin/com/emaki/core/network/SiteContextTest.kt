package com.emaki.core.network

import com.emaki.core.common.result.AppResult
import kotlinx.coroutines.runBlocking
import okhttp3.Cookie
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.concurrent.TimeUnit

@Suppress("DEPRECATION")
class SiteContextTest {
    @get:Rule
    val server = MockWebServer()

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val clock = FakeClock()
    private val cipher = JvmAesGcmCipher()
    private val policy = mockFriendlyPolicy()

    private fun cookieFile() = File(tempFolder.root, "cookies.bin")

    private fun newStore() = CookieStore(cookieFile(), cipher, clock, policy)

    private fun factory(store: CookieStore) = HttpClientFactory(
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

    private fun AppResult<RawResponse>.expectSuccess(): RawResponse = when (this) {
        is AppResult.Success -> value
        is AppResult.Failure -> throw AssertionError("expected success but got $error")
    }

    @Test
    fun contextExposesProfileBaseUrlAndSignedInState() {
        val store = newStore()
        val eContext = SiteContext.create(Site.EHENTAI, store, factory(store))
        val exContext = SiteContext.create(Site.EXHENTAI, store, factory(store))

        assertEquals(Site.EHENTAI, eContext.site)
        assertEquals("https://e-hentai.org/", eContext.baseUrl)
        assertEquals(Site.EXHENTAI, exContext.site)
        assertEquals("https://exhentai.org/", exContext.baseUrl)
        assertFalse(eContext.isSignedIn())
        assertFalse(exContext.isSignedIn())

        eContext.saveIdentityCookies("42", "hash", "ig")
        assertTrue(eContext.isSignedIn())
        assertTrue(exContext.isSignedIn())
        eContext.signOut()
        assertFalse(eContext.isSignedIn())
        assertFalse(exContext.isSignedIn())
    }

    @Test
    fun sitePrivateCookiesAreIsolatedWhileIdentityCookiesAreShared() {
        val store = newStore()
        store.saveIdentityCookies("42", "hash-value", "igneous-value")
        store.save(testCookie("e_private", "e", domain = "e-hentai.org", expiresAt = clock.nowMillis + 60_000))
        store.save(testCookie("ex_private", "x", domain = "exhentai.org", expiresAt = clock.nowMillis + 60_000))

        val eContext = SiteContext.create(Site.EHENTAI, store, factory(store))
        val exContext = SiteContext.create(Site.EXHENTAI, store, factory(store))

        val eNames = eContext.cookiesForBase().map { it.name }
        val exNames = exContext.cookiesForBase().map { it.name }
        assertTrue("e_private" in eNames)
        assertFalse("ex_private" in eNames)
        assertTrue("ex_private" in exNames)
        assertFalse("e_private" in exNames)
        assertTrue("ipb_member_id" in eNames)
        assertTrue("ipb_member_id" in exNames)
        assertTrue(eContext.isSignedIn())
        assertTrue(exContext.isSignedIn())
    }

    @Test
    fun sameSiteCookiesSurviveNewClientInstancesAndClearStopsSending() = runBlocking {
        val host = server.url("/").host
        val store1 = newStore()
        assertTrue(
            store1.save(
                testCookie("session_cookie", "v1", domain = host, hostOnly = true, expiresAt = clock.nowMillis + 60_000),
            ),
        )

        server.enqueue(MockResponse().setBody("one"))
        factory(store1).createSiteClient().execute(HttpRequest.get(server.url("/a").toString())).expectSuccess()
        assertEquals("session_cookie=v1", server.takeRequest(2, TimeUnit.SECONDS)!!.getHeader("Cookie"))

        // A fresh CookieStore (reloaded from the encrypted file) plus a fresh client still sends the cookie.
        val store2 = CookieStore(cookieFile(), cipher, clock, policy)
        val factory2 = factory(store2)
        server.enqueue(MockResponse().setBody("two"))
        factory2.createSiteClient().execute(HttpRequest.get(server.url("/b").toString())).expectSuccess()
        assertEquals("session_cookie=v1", server.takeRequest(2, TimeUnit.SECONDS)!!.getHeader("Cookie"))

        // Clearing the session stops the client from sending old cookies.
        store2.signOut()
        server.enqueue(MockResponse().setBody("three"))
        factory2.createSiteClient().execute(HttpRequest.get(server.url("/c").toString())).expectSuccess()
        assertNull(server.takeRequest(2, TimeUnit.SECONDS)!!.getHeader("Cookie"))
        assertTrue(store2.all().isEmpty())
    }

    @Test
    fun expiredCookieStopsBeingSentByClient() = runBlocking {
        val host = server.url("/").host
        val store = newStore()
        store.save(
            testCookie("short_lived", "v", domain = host, hostOnly = true, expiresAt = clock.nowMillis + 60_000),
        )
        val client = factory(store).createSiteClient()

        server.enqueue(MockResponse().setBody("ok"))
        client.execute(HttpRequest.get(server.url("/before").toString())).expectSuccess()
        assertEquals("short_lived=v", server.takeRequest(2, TimeUnit.SECONDS)!!.getHeader("Cookie"))

        clock.advanceBy(60_001)
        server.enqueue(MockResponse().setBody("ok"))
        client.execute(HttpRequest.get(server.url("/after").toString())).expectSuccess()
        assertNull(server.takeRequest(2, TimeUnit.SECONDS)!!.getHeader("Cookie"))
    }

    @Test
    fun imageClientSharesCookieJarWithSiteClient() = runBlocking {
        val host = server.url("/").host
        val store = newStore()
        store.save(
            testCookie("img_cookie", "yes", domain = host, hostOnly = true, expiresAt = clock.nowMillis + 60_000),
        )
        server.enqueue(MockResponse().setBody("bytes"))
        val result = factory(store).createImageClient().execute(HttpRequest.get(server.url("/img.jpg").toString()))
        assertTrue(result is AppResult.Success)
        assertEquals("img_cookie=yes", server.takeRequest(2, TimeUnit.SECONDS)!!.getHeader("Cookie"))
    }

    @Test
    fun webViewImportAndExportRoundTripThroughContext() {
        val store = newStore()
        val context = SiteContext.create(Site.EXHENTAI, store, factory(store))

        val imported = context.importWebViewCookies(
            "https://forums.e-hentai.org/index.php?act=Login",
            "ipb_member_id=42; ipb_pass_hash=hash123; igneous=ig-token",
        )
        assertEquals(6, imported.size) // 3 cookies mirrored to E and EX domains
        assertTrue(imported.all { it.persistent && !it.hostOnly })
        assertTrue(context.isSignedIn())

        val exported = context.exportCookiesForWebView()
        assertEquals(3, exported.size)
        val exUrl = "https://exhentai.org/".toHttpUrl()
        val parsedBack = exported.map { resolveNotNull(Cookie.parse(exUrl, it)) }
        assertEquals(
            setOf("ipb_member_id=42", "ipb_pass_hash=hash123", "igneous=ig-token"),
            parsedBack.map { "${it.name}=${it.value}" }.toSet(),
        )
        assertTrue(parsedBack.all { it.domain == "exhentai.org" && !it.hostOnly && it.persistent })
        val storedForEx = store.cookies(exUrl).filter { it.name in setOf("ipb_member_id", "ipb_pass_hash", "igneous") }
        assertEquals(parsedBack.map { "${it.name}=${it.value}" }.toSet(), storedForEx.map { "${it.name}=${it.value}" }.toSet())
    }

    @Test
    fun webViewImportRejectsNonWhitelistedHostsWithoutStoring() {
        val store = newStore()
        val context = SiteContext.create(Site.EHENTAI, store, factory(store))

        val imported = context.importWebViewCookies(
            "https://evil.example/login",
            "ipb_member_id=1; ipb_pass_hash=2",
        )
        assertTrue(imported.isEmpty())
        assertTrue(store.all().isEmpty())
        assertTrue(context.exportCookiesForWebView("https://evil.example/").isEmpty())
        assertTrue(context.importWebViewCookies("not a url", "ipb_member_id=1").isEmpty())
    }

    @Test
    fun uconfigIsAccessibleThroughZeroConfigStore() {
        val store = newStore()
        val eContext = SiteContext.create(Site.EHENTAI, store, factory(store))
        val exContext = SiteContext.create(Site.EXHENTAI, store, factory(store))
        eContext.uconfigStore().write(UConfig.EMPTY.with(UConfigKey.IMAGE_SIZE, "1280"))
        assertEquals("1280", exContext.uconfigStore().read(Site.EXHENTAI)[UConfigKey.IMAGE_SIZE])
    }

    @Test
    fun switchingSiteUpdatesProfileBaseUrlAndCookieScopeInPlace() {
        val store = newStore()
        store.saveIdentityCookies("42", "hash", "ig")
        val context = SiteContext.create(Site.EHENTAI, store, factory(store))
        assertEquals(Site.EHENTAI, context.site)
        assertEquals("https://e-hentai.org/", context.baseUrl)

        context.switchSite(Site.EXHENTAI)
        assertEquals(Site.EXHENTAI, context.site)
        assertEquals(SiteProfile.EXHENTAI, context.profile)
        assertEquals("https://exhentai.org/", context.baseUrl)
        assertTrue(context.isSignedIn())

        context.switchSite(Site.EHENTAI)
        assertEquals(SiteProfile.EHENTAI, context.profile)
        assertEquals("https://e-hentai.org/", context.baseUrl)
        assertTrue(context.isSignedIn())
    }

    @Test
    fun switchClientReplacesClientInPlace() {
        val store = newStore()
        val context = SiteContext.create(Site.EHENTAI, store, factory(store))
        val initial = context.httpClient
        val replacement = factory(store).createSiteClient()

        context.switchClient(replacement)

        assertSame(replacement, context.httpClient)
        assertNotSame(initial, context.httpClient)
    }

    private fun <T : Any> resolveNotNull(value: T?): T = value ?: throw AssertionError("expected non-null value")
}
