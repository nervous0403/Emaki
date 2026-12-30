package com.emaki.data.repository

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SiteUrlResolverTest {
    @Test
    fun resolvesSiteRelativeAndAbsolutePaginationUrls() {
        assertEquals(
            "https://e-hentai.org/?next=4437468",
            resolveSitePageUrl("https://e-hentai.org/", "https://e-hentai.org/?next=4437468"),
        )
        assertEquals(
            "https://exhentai.org/?f_search=artist%3Afoo&next=2416609",
            resolveSitePageUrl(
                "https://exhentai.org/",
                "https://exhentai.org/?f_search=artist%3Afoo&next=2416609",
            ),
        )
        assertEquals(
            "https://e-hentai.org/?page=1",
            resolveSitePageUrl("https://e-hentai.org/", "?page=1"),
        )
        assertEquals(
            "https://e-hentai.org/?page=2",
            resolveSitePageUrl("https://e-hentai.org/", "/?page=2"),
        )
    }

    @Test
    fun rejectsBlankOtherHostAndOtherSchemeUrls() {
        assertNull(resolveSitePageUrl("https://e-hentai.org/", "   "))
        assertNull(resolveSitePageUrl("https://e-hentai.org/", "https://evil.example/?next=1"))
        assertNull(resolveSitePageUrl("https://e-hentai.org/", "http://e-hentai.org/?next=1"))
        assertNull(resolveSitePageUrl("https://e-hentai.org/", "javascript:alert(1)"))
        assertNull(resolveSitePageUrl("https://e-hentai.org/", "https://e-hentai.org.evil.example/?next=1"))
    }
}
