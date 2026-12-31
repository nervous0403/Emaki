package com.emaki.domain.gallery

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GalleryLinkParserTest {
    @Test
    fun parsesOfficialGalleryLinksFromBothSites() {
        assertEquals(
            GalleryLink(4431347L, "3a4209cd7e"),
            GalleryLinkParser.parseGalleryLink("https://e-hentai.org/g/4431347/3a4209cd7e/"),
        )
        assertEquals(
            GalleryLink(3101249L, "7fb0ea5a0e"),
            GalleryLinkParser.parseGalleryLink("https://exhentai.org/g/3101249/7fb0ea5a0e"),
        )
        assertEquals(
            GalleryLink(1L, "tok_1-A"),
            GalleryLinkParser.parseGalleryLink("http://E-Hentai.org/g/1/tok_1-A/?p=2#comments"),
        )
    }

    @Test
    fun rejectsNonGalleryAndMalformedUrls() {
        assertNull(GalleryLinkParser.parseGalleryLink(null))
        assertNull(GalleryLinkParser.parseGalleryLink(""))
        assertNull(GalleryLinkParser.parseGalleryLink("https://e-hentai.org/gallery/4431347/3a4209cd7e/"))
        assertNull(GalleryLinkParser.parseGalleryLink("https://e-hentai.org/favorites.php?gid=1"))
        assertNull(GalleryLinkParser.parseGalleryLink("https://evil.example/g/4431347/3a4209cd7e/"))
        assertNull(GalleryLinkParser.parseGalleryLink("https://e-hentai.org/g/0/3a4209cd7e/"))
        assertNull(GalleryLinkParser.parseGalleryLink("https://e-hentai.org/g/4431347/bad%20token/"))
        assertNull(GalleryLinkParser.parseGalleryLink("https://e-hentai.org/g/4431347/"))
        assertNull(GalleryLinkParser.parseGalleryLink("https://e-hentai.org:8443/g/4431347/3a4209cd7e/"))
        assertNull(GalleryLinkParser.parseGalleryLink("javascript:alert(1)"))
    }
}
