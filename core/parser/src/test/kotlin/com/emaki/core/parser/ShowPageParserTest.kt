package com.emaki.core.parser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ShowPageParserTest {
    @Test
    fun parsesLoaderPageWithImageOriginalLinkAndNavigation() {
        val page = (ShowPageParser.parse(readFixture("showpage_image.html")) as ShowPageParseResult.Image).page

        assertEquals(
            "https://img.example.invalid/h/5c63e9a5810d8d9c/keystamp=1700000000-abcdef1234/10.jpg",
            page.imageUrl,
        )
        assertEquals(
            "https://e-hentai.org/fullimg.php?gid=1363978&page=10&key=qt2hwrx98a4",
            page.originalImageUrl,
        )
        assertEquals("ghz0e5m98a4", page.showKey)
        assertEquals("26664-430636", page.skipHathKey)
        assertEquals(10, page.pageNumber)
        assertEquals(11, page.totalPages)
        assertEquals(1280, page.width)
        assertEquals(879, page.height)
        assertEquals("10.jpg", page.fileName)
        assertEquals("184.4 KB", page.fileSize)
    }

    @Test
    fun loadingPageIsDistinguishedFromMalformedMarkup() {
        assertEquals(ShowPageParseResult.Loading, ShowPageParser.parse(readFixture("showpage_loading.html")))

        val malformed = ShowPageParser.parse("<html><body>no image here</body></html>")
        assertEquals(ShowPageParseResult.Failure(listOf("image")), malformed)
        assertEquals(ShowPageParseResult.Failure(listOf("html")), ShowPageParser.parse("   "))
    }

    @Test
    fun quotaPlaceholderMapsToQuotaExceeded() {
        assertEquals(ShowPageParseResult.QuotaExceeded, ShowPageParser.parse(readFixture("showpage_quota.html")))

        val withQuery = """
            <div id="i3"><img id="img" src="https://ehgt.org/g/509s.gif?x=1" style="width:1px;height:1px" /></div>
        """.trimIndent()
        assertEquals(ShowPageParseResult.QuotaExceeded, ShowPageParser.parse(withQuery))
    }

    @Test
    fun restrictedPagesCarryRestrictionReason() {
        assertEquals(
            ShowPageParseResult.Restricted(RestrictionReason.LOGIN_REQUIRED),
            ShowPageParser.parse(readFixture("restricted_login.html")),
        )
        assertEquals(
            ShowPageParseResult.Restricted(RestrictionReason.CAPTCHA),
            ShowPageParser.parse(readFixture("restricted_captcha.html")),
        )
        assertEquals(
            ShowPageParseResult.Restricted(RestrictionReason.GALLERY_UNAVAILABLE),
            ShowPageParser.parse(readFixture("gallery_detail_unavailable.html")),
        )
    }

    @Test
    fun fallsBackToRegexForLegacyImageMarkup() {
        val html = """
            <html><body>
            <div id="i3"><img src="https://img.example.invalid/legacy.jpg" style="width:600px;height:800px"></div>
            <a href="https://e-hentai.org/fullimg.php?gid=9&amp;page=2&amp;key=abc">Download original</a>
            </body></html>
        """.trimIndent()
        val result = ShowPageParser.parse(html)
        assertTrue(result is ShowPageParseResult.Image)
        val page = (result as ShowPageParseResult.Image).page
        assertEquals("https://img.example.invalid/legacy.jpg", page.imageUrl)
        assertEquals("https://e-hentai.org/fullimg.php?gid=9&page=2&key=abc", page.originalImageUrl)
        assertEquals(600, page.width)
        assertEquals(800, page.height)
        assertNull(page.pageNumber)
        assertNull(page.totalPages)
        assertNull(page.showKey)
    }
}
