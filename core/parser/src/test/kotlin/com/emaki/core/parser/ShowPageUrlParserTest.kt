package com.emaki.core.parser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ShowPageUrlParserTest {
    @Test
    fun parsesSiteShowPageUrlsAndFixtureLinks() {
        assertEquals(
            ShowPageUrl(gid = 1363978L, pageToken = "0e82cbc893", pageNumber = 1),
            ShowPageUrlParser.parse("https://e-hentai.org/s/0e82cbc893/1363978-1"),
        )
        assertEquals(
            ShowPageUrl(gid = 2564406L, pageToken = "580290279b", pageNumber = 8),
            ShowPageUrlParser.parse("https://exhentai.org/s/580290279b/2564406-8/"),
        )
        assertEquals(
            ShowPageUrl(gid = 901103L, pageToken = "91ea4b6d89", pageNumber = 12),
            ShowPageUrlParser.parse("http://exhentai.org/s/91ea4b6d89/901103-12"),
        )

        val preview = GalleryPreviewParser.parse(readFixture("gallery_preview_multipage.html")).successValue()
        val parsed = preview.items.map { ShowPageUrlParser.parse(it.pageUrl) }
        val first = parsed.first()
        assertEquals(ShowPageUrl(gid = 2217617L, pageToken = "8f98b5c426", pageNumber = 1), first)
        assertEquals(40, parsed.filterNotNull().size)
    }

    @Test
    fun rejectsMalformedShowPageUrls() {
        assertNull(ShowPageUrlParser.parse(null))
        assertNull(ShowPageUrlParser.parse(""))
        assertNull(ShowPageUrlParser.parse("ftp://e-hentai.org/s/0e82cbc893/1363978-1"))
        assertNull(ShowPageUrlParser.parse("/s/0e82cbc893/1363978-1"))
        assertNull(ShowPageUrlParser.parse("https://e-hentai.org/g/1363978/88616cdd73/"))
        assertNull(ShowPageUrlParser.parse("https://e-hentai.org/s/nothex/1363978-1"))
        assertNull(ShowPageUrlParser.parse("https://e-hentai.org/s/0e82cbc893/1363978-0"))
        assertNull(ShowPageUrlParser.parse("https://e-hentai.org/s/0e82cbc893/0-1"))
        assertNull(ShowPageUrlParser.parse("https://e-hentai.org/s/0e82cbc893/1363978-1/extra"))
        assertNull(ShowPageUrlParser.parse("https://e-hentai.org/s/0e82cbc893/1363978"))
    }
}
