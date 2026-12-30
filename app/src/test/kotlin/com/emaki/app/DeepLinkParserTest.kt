package com.emaki.app

import android.app.Application
import com.emaki.app.navigation.DeepLinkParser
import com.emaki.app.navigation.GalleryDeepLink
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [36])
class DeepLinkParserTest {
    @Test
    fun parsesValidGalleryLinksForBothSites() {
        assertEquals(
            GalleryDeepLink(3101249L, "7fb0ea5a0e"),
            DeepLinkParser.parseGallery("https://e-hentai.org/g/3101249/7fb0ea5a0e/"),
        )
        assertEquals(
            GalleryDeepLink(3101249L, "7fb0ea5a0e"),
            DeepLinkParser.parseGallery("https://exhentai.org/g/3101249/7fb0ea5a0e"),
        )
        assertEquals(
            GalleryDeepLink(1L, "tok_1-A"),
            DeepLinkParser.parseGallery("http://e-hentai.org/g/1/tok_1-A/?p=2#comments"),
        )
    }

    @Test
    fun rejectsInvalidHostsSchemesPathsAndParameters() {
        assertNull(DeepLinkParser.parseGallery(null as String?))
        assertNull(DeepLinkParser.parseGallery(""))
        assertNull(DeepLinkParser.parseGallery("ftp://e-hentai.org/g/3101249/7fb0ea5a0e/"))
        assertNull(DeepLinkParser.parseGallery("https://evil.example/g/3101249/7fb0ea5a0e/"))
        assertNull(DeepLinkParser.parseGallery("https://e-hentai.org/favorites.php?gid=1"))
        assertNull(DeepLinkParser.parseGallery("https://e-hentai.org/g/0/7fb0ea5a0e/"))
        assertNull(DeepLinkParser.parseGallery("https://e-hentai.org/g/abc/7fb0ea5a0e/"))
        assertNull(DeepLinkParser.parseGallery("https://e-hentai.org/g/3101249/"))
        assertNull(DeepLinkParser.parseGallery("https://e-hentai.org/g/3101249/bad%20token/"))
        assertNull(DeepLinkParser.parseGallery("https://e-hentai.org/g/3101249/7fb0ea5a0e/extra/"))
        assertNull(DeepLinkParser.parseGallery("https://e-hentai.org.evil.example/g/3101249/7fb0ea5a0e/"))
        assertNull(DeepLinkParser.parseGallery("https://evil.e-hentai.org/g/3101249/7fb0ea5a0e/"))
        assertNull(DeepLinkParser.parseGallery("https://e-hentai.org@evil.example/g/3101249/7fb0ea5a0e/"))
        assertNull(DeepLinkParser.parseGallery("https://user:pass@e-hentai.org/g/3101249/7fb0ea5a0e/"))
        assertNull(DeepLinkParser.parseGallery("https://e-hentai.org:8443/g/3101249/7fb0ea5a0e/"))
        assertNull(DeepLinkParser.parseGallery("javascript:alert(1)"))
        assertNull(DeepLinkParser.parseGallery("https://e-hentai.org/g/3101249/%2e%2e/"))
    }
}
