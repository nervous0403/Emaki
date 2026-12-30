package com.emaki.core.network

import okhttp3.Cookie
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WebViewCookiesTest {
    private val exUrl = "https://exhentai.org/".toHttpUrl()
    private val forumsUrl = "https://forums.e-hentai.org/index.php?act=Login".toHttpUrl()

    @Test
    fun parsesCookieManagerStringIntoHostOnlySessionCookies() {
        val cookies = WebViewCookies.parseCookieString(forumsUrl, "ipb_member_id=123; ipb_pass_hash=abc; ")
        assertEquals(listOf("ipb_member_id", "ipb_pass_hash"), cookies.map { it.name })
        assertTrue(cookies.all { it.hostOnly && !it.persistent })
        assertTrue(cookies.all { it.domain == "forums.e-hentai.org" && it.path == "/" })
        assertEquals("123", cookies.first().value)
    }

    @Test
    fun parseCookieStringSkipsGarbageAndRejectsNonWhitelistedHosts() {
        val cookies = WebViewCookies.parseCookieString(forumsUrl, "ipb_member_id=123; =bad; bad; ipb_pass_hash=abc")
        assertEquals(listOf("ipb_member_id", "ipb_pass_hash"), cookies.map { it.name })
        assertTrue(WebViewCookies.parseCookieString(forumsUrl, null).isEmpty())
        assertTrue(WebViewCookies.parseCookieString(forumsUrl, "   ").isEmpty())
        val evilUrl = "https://evil.example/".toHttpUrl()
        assertTrue(WebViewCookies.parseCookieString(evilUrl, "ipb_member_id=123; ipb_pass_hash=abc").isEmpty())
    }

    @Test
    fun formatSetCookieEmitsExpectedAttributes() {
        val expiresAt = 1_700_000_000_000L
        val cookie = Cookie.Builder()
            .name("ipb_member_id")
            .value("42")
            .domain("e-hentai.org")
            .path("/")
            .expiresAt(expiresAt)
            .secure()
            .httpOnly()
            .build()
        assertEquals(
            "ipb_member_id=42; Domain=e-hentai.org; Path=/; Expires=Tue, 14 Nov 2023 22:13:20 GMT; Secure; HttpOnly",
            WebViewCookies.formatSetCookie(cookie),
        )

        val hostOnly = testCookie("sid", "abc", domain = "exhentai.org", path = "/g", hostOnly = true)
        assertEquals("sid=abc; Path=/g", WebViewCookies.formatSetCookie(hostOnly))
    }

    @Test
    fun formatForWebViewFiltersByHostExpiryAndWhitelist() {
        val now = 1_700_000_000_000L
        val cookies = listOf(
            testCookie("ex_cookie", "1", domain = "exhentai.org", expiresAt = now + 60_000),
            testCookie("e_cookie", "2", domain = "e-hentai.org", expiresAt = now + 60_000),
            testCookie("evil_cookie", "3", domain = "evil.com", expiresAt = now + 60_000),
            testCookie("expired", "4", domain = "exhentai.org", expiresAt = now - 1),
            testCookie("secure_cookie", "5", domain = "exhentai.org", expiresAt = now + 60_000, secure = true),
        )
        val exported = WebViewCookies.formatForWebView(exUrl, cookies, nowMillis = now)
        assertEquals(2, exported.size)
        assertTrue(exported.any { it.startsWith("ex_cookie=1") })
        assertTrue(exported.any { it.startsWith("secure_cookie=5") })
        assertTrue(WebViewCookies.formatForWebView("https://evil.com/".toHttpUrl(), cookies, nowMillis = now).isEmpty())
    }

    @Test
    fun formatAndParseRoundTripPreservesAttributes() {
        val expiresAt = 1_700_003_600_000L // whole seconds
        val domainCookie = Cookie.Builder()
            .name("ipb_member_id")
            .value("42")
            .domain("exhentai.org")
            .path("/")
            .expiresAt(expiresAt)
            .secure()
            .httpOnly()
            .build()
        val hostOnlyCookie = Cookie.Builder()
            .name("igneous")
            .value("ig-value")
            .hostOnlyDomain("exhentai.org")
            .path("/")
            .expiresAt(expiresAt)
            .build()

        val exported = WebViewCookies.formatForWebView(exUrl, listOf(domainCookie, hostOnlyCookie), nowMillis = expiresAt - 1)
        assertEquals(2, exported.size)
        val parsed = exported.map { Cookie.parse(exUrl, it) }
        assertTrue(parsed.all { it != null })
        assertEquals(domainCookie, parsed.first { it!!.name == "ipb_member_id" })
        assertEquals(hostOnlyCookie, parsed.first { it!!.name == "igneous" })
    }

    @Test
    fun mirrorForSiteImportCreatesLongLivedSharedCookies() {
        val parsed = WebViewCookies.parseCookieString(
            forumsUrl,
            "ipb_member_id=42; ipb_pass_hash=hash",
        ).first()
        val mirrored = WebViewCookies.mirrorForSiteImport(parsed)
        assertEquals(listOf("e-hentai.org", "exhentai.org"), mirrored.map { it.domain })
        assertTrue(mirrored.all { it.persistent && !it.hostOnly && it.path == "/" })
        assertTrue(mirrored.all { it.name == "ipb_member_id" && it.value == "42" })
        assertTrue(mirrored.all { it.expiresAt == mirrored[0].expiresAt })
    }

    @Test
    fun parseIdentityPasteSupportsColonAndEqualsFormats() {
        val colon = WebViewCookies.parseIdentityPaste("ipb_member_id: 123\nipb_pass_hash: abcdef\nigneous: xyz")
        assertEquals("123", colon.memberId)
        assertEquals("abcdef", colon.passHash)
        assertEquals("xyz", colon.igneous)
        assertTrue(colon.isComplete)

        val equals = WebViewCookies.parseIdentityPaste("ipb_member_id=123; ipb_pass_hash=abcdef; igneous=xyz")
        assertEquals(colon, equals)

        val withHeader = WebViewCookies.parseIdentityPaste("Cookie: ipb_member_id=123; ipb_pass_hash=abc")
        assertEquals("123", withHeader.memberId)
        assertEquals("abc", withHeader.passHash)
        assertNull(withHeader.igneous)
        assertTrue(withHeader.isComplete)

        val withBreaks = WebViewCookies.parseIdentityPaste("ipb_member_id: 123<br>ipb_pass_hash: abc<br/>")
        assertEquals("123", withBreaks.memberId)
        assertEquals("abc", withBreaks.passHash)

        val quoted = WebViewCookies.parseIdentityPaste("ipb_member_id=\"42\"\nipb_pass_hash='hash'")
        assertEquals("42", quoted.memberId)
        assertEquals("hash", quoted.passHash)
    }

    @Test
    fun parseIdentityPasteHandlesIncompleteAndInvalidInput() {
        val incomplete = WebViewCookies.parseIdentityPaste("ipb_member_id: 123")
        assertEquals("123", incomplete.memberId)
        assertNull(incomplete.passHash)
        assertFalse(incomplete.isComplete)

        val emptyValues = WebViewCookies.parseIdentityPaste("ipb_member_id: \nipb_pass_hash:")
        assertNull(emptyValues.memberId)
        assertNull(emptyValues.passHash)
        assertFalse(emptyValues.isComplete)

        val garbage = WebViewCookies.parseIdentityPaste("not a cookie at all")
        assertNull(garbage.memberId)
        assertNull(garbage.passHash)
        assertNull(garbage.igneous)
        assertNotNull(garbage)
        assertFalse(WebViewCookies.parseIdentityPaste("").isComplete)
    }
}
