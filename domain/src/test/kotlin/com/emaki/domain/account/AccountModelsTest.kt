package com.emaki.domain.account

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AccountModelsTest {
    @Test
    fun loginWhitelistAllowsOnlyHttpsSiteAndForumsHosts() {
        assertTrue(AccountLogin.isAllowedUrl("https://e-hentai.org/"))
        assertTrue(AccountLogin.isAllowedUrl("https://exhentai.org/g/1/tok/"))
        assertTrue(AccountLogin.isAllowedUrl("https://forums.e-hentai.org/index.php?act=Login"))
        assertTrue(AccountLogin.isAllowedUrl("https://forums.e-hentai.org/index.php?act=Login&CODE=01"))

        assertFalse(AccountLogin.isAllowedUrl("http://e-hentai.org/"))
        assertFalse(AccountLogin.isAllowedUrl("https://evil.example/"))
        assertFalse(AccountLogin.isAllowedUrl("https://e-hentai.org.evil.example/"))
        assertFalse(AccountLogin.isAllowedUrl("https://not-e-hentai.org/"))
        assertFalse(AccountLogin.isAllowedUrl("https://e-hentai.org@evil.example/"))
        assertFalse(AccountLogin.isAllowedUrl("javascript:alert(1)"))
        assertFalse(AccountLogin.isAllowedUrl("not a url"))
    }

    @Test
    fun externalBrowserUrlReturnsHttpUrlsOnly() {
        assertEquals("https://example.com/path", AccountLogin.externalBrowserUrl("https://example.com/path"))
        assertEquals("http://example.com/", AccountLogin.externalBrowserUrl("http://example.com/"))
        assertNull(AccountLogin.externalBrowserUrl("javascript:alert(1)"))
        assertNull(AccountLogin.externalBrowserUrl("file:///etc/passwd"))
        assertNull(AccountLogin.externalBrowserUrl("intent://foo"))
        assertNull(AccountLogin.externalBrowserUrl("mailto:test@example.com"))
        assertNull(AccountLogin.externalBrowserUrl("not a url"))
    }

    @Test
    fun cookieRulesMatchLegacyFormats() {
        assertTrue(AccountCookieRules.isValidMemberId("123456"))
        assertFalse(AccountCookieRules.isValidMemberId(""))
        assertFalse(AccountCookieRules.isValidMemberId("12a"))
        assertFalse(AccountCookieRules.isValidMemberId(" 12"))

        val hash = "abcdef0123456789abcdef0123456789"
        assertTrue(AccountCookieRules.isValidPassHash(hash))
        assertFalse(AccountCookieRules.isValidPassHash(hash.dropLast(1)))
        assertFalse(AccountCookieRules.isValidPassHash("ABCDEF0123456789ABCDEF0123456789"))
        assertFalse(AccountCookieRules.isValidPassHash("abcdef0123456789abcdef012345678!"))
    }

    @Test
    fun identityCookiesRequireMemberIdAndPassHash() {
        assertFalse(IdentityCookies().isComplete)
        assertFalse(IdentityCookies(memberId = "42").isComplete)
        assertFalse(IdentityCookies(passHash = "hash").isComplete)
        assertTrue(IdentityCookies(memberId = "42", passHash = "hash").isComplete)
    }

    @Test
    fun siteConfigSummaryReportsWhetherAnyValuePresent() {
        assertFalse(SiteConfigSummary().hasValues)
        assertFalse(SiteConfigSummary(imageSize = " ").hasValues)
        assertTrue(SiteConfigSummary(imageSize = "1280").hasValues)
        assertTrue(SiteConfigSummary(excludedLanguages = "japanese").hasValues)
    }

    @Test
    fun profileParserExtractsDisplayNameFromForumsHtml() {
        val forumsHome = """
            <div id="userlinks">
              <p class="home"><b>Logged in as: <a href="https://forums.e-hentai.org/index.php?showuser=6254716">brokendog</a></b>
              ( <a href="https://forums.e-hentai.org/index.php?act=Login&amp;CODE=03">Log Out</a> )</p>
            </div>
        """.trimIndent()
        assertEquals("brokendog", AccountProfileParser.parseDisplayName(forumsHome))

        val showUserOnly = """
            <div id="userlinks"><p><a href="https://forums.e-hentai.org/index.php?showuser=7">A &amp; B</a></p></div>
        """.trimIndent()
        assertEquals("A & B", AccountProfileParser.parseDisplayName(showUserOnly))

        val profilePage = """<div id="profilename"><a href="index.php?showuser=7">Moon Reader</a></div>"""
        assertEquals("Moon Reader", AccountProfileParser.parseDisplayName(profilePage))

        assertNull(AccountProfileParser.parseDisplayName("<html><body>no userlinks</body></html>"))
        assertNull(AccountProfileParser.parseDisplayName(""))
        assertNull(AccountProfileParser.parseDisplayName(null))
    }

    @Test
    fun profileParserExtractsDisplayNameFromIpbLoginResultPages() {
        val anchored = """<p class="thin">You are now logged in as: <a href="https://forums.e-hentai.org/index.php?showuser=7">Nervous User</a></p>"""
        assertEquals("Nervous User", AccountProfileParser.parseDisplayName(anchored))

        val bold = """<p class="thin">You are now logged in as: <b>Nervous User</b></p>"""
        assertEquals("Nervous User", AccountProfileParser.parseDisplayName(bold))

        val currently = """<p>You are currently logged in as: <strong>Member 42</strong>.</p>"""
        assertEquals("Member 42", AccountProfileParser.parseDisplayName(currently))

        assertEquals(
            "plainmember",
            AccountProfileParser.parseDisplayName("""<p>You are now logged in as: plainmember</p>"""),
        )
        assertEquals(
            "tester",
            AccountProfileParser.parseDisplayName("""<p>Logged in as: tester (Log Out)</p>"""),
        )
    }

    @Test
    fun profileParserHandlesEscapedWebViewHtmlAndProfileLinks() {
        val jsonEscaped = "<div id=\\\"userlinks\\\"><p class=\\\"home\\\"><b>Logged in as: " +
            "<a href=\\\"https://forums.e-hentai.org/index.php?showuser=6254716\\\">brokendog</a></b></p></div>"
        assertEquals("brokendog", AccountProfileParser.parseDisplayName(jsonEscaped))

        val escapedProfile = "<div id=\\\"profilename\\\"><a>Json User</a></div>"
        assertEquals("Json User", AccountProfileParser.parseDisplayName(escapedProfile))

        val home = """
            <div id="userlinks"><p class="home"><b>Logged in as:
            <a href="https://forums.e-hentai.org/index.php?showuser=42&amp;k=abc">tester</a></b></p></div>
        """.trimIndent()
        assertEquals(
            "https://forums.e-hentai.org/index.php?showuser=42&k=abc",
            AccountProfileParser.parseProfileUrl(home),
        )
        assertEquals(
            "http://127.0.0.1:8080/forums/index.php?showuser=42",
            AccountProfileParser.parseProfileUrl(
                """<div id="userlinks"><a href="index.php?showuser=42">tester</a></div>""",
                baseUrl = "http://127.0.0.1:8080/forums/",
            ),
        )
        assertNull(AccountProfileParser.parseProfileUrl("""<div id="userlinks"><a href="https://evil.example/?showuser=1">x</a></div>"""))
        assertNull(AccountProfileParser.parseProfileUrl("<html></html>"))
    }
}
