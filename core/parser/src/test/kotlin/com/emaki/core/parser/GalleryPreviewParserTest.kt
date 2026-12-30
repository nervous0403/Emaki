package com.emaki.core.parser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GalleryPreviewParserTest {
    @Test
    fun parsesMultipagePreviewWithLegacySprite() {
        val preview = GalleryPreviewParser.parse(readFixture("gallery_preview_multipage.html")).successValue()

        assertEquals(PreviewMode.NORMAL, preview.mode)
        assertEquals(40, preview.items.size)
        val first = preview.items.first()
        assertEquals(1, first.pageNumber)
        assertEquals("https://e-hentai.org/s/8f98b5c426/2217617-1", first.pageUrl)
        assertEquals("https://ehgt.org/m/002217/2217617-00.jpg", first.imageUrl)
        assertEquals(100, first.width)
        assertEquals(34, first.height)
        assertEquals(0, first.xOffset)
        assertEquals(0, first.yOffset)
        assertEquals("1500x500.jpg", first.title)

        val second = preview.items[1]
        assertEquals(2, second.pageNumber)
        assertEquals("u0eeduH1_400x400.jpg", second.title)
        assertEquals(100, second.xOffset)
        assertEquals(101, second.height)

        val pagination = preview.pagination
        assertEquals(1, pagination.currentPage)
        assertEquals(10, pagination.totalPages)
        assertTrue(pagination.hasNext)
        assertFalse(pagination.isLastPage)
        assertEquals("https://e-hentai.org/g/2217617/36d9cc5391/?p=1", pagination.nextUrl)
    }

    @Test
    fun parsesSinglePagePreviewFixture() {
        val preview = GalleryPreviewParser.parse(readFixture("gallery_preview_single.html")).successValue()

        assertEquals(PreviewMode.NORMAL, preview.mode)
        assertEquals(8, preview.items.size)
        val first = preview.items.first()
        assertEquals(1, first.pageNumber)
        assertEquals("https://exhentai.org/s/580290279b/2564406-1", first.pageUrl)
        assertEquals("https://s.exhentai.org/m/002564/2564406-00.jpg", first.imageUrl)
        assertEquals(100, first.width)
        assertEquals(72, first.height)
        assertEquals(0, first.xOffset)
        assertEquals("01.png", first.title)
        assertEquals(100, preview.items[1].xOffset)

        assertEquals(1, preview.pagination.totalPages)
        assertEquals(1, preview.pagination.currentPage)
        assertFalse(preview.pagination.hasNext)
        assertTrue(preview.pagination.isLastPage)
    }

    @Test
    fun parsesLargePreviewFixture() {
        val preview = GalleryPreviewParser.parse(readFixture("gallery_preview_large.html")).successValue()

        assertEquals(PreviewMode.LARGE, preview.mode)
        assertEquals(2, preview.items.size)
        assertEquals(1, preview.items[0].pageNumber)
        assertEquals("one.jpg", preview.items[0].title)
        assertEquals("https://ehgt.org/t/large-1.jpg", preview.items[0].imageUrl)
        assertEquals(2, preview.items[1].pageNumber)
        assertEquals("two.jpg", preview.items[1].title)
        assertEquals(2, preview.pagination.totalPages)
        assertTrue(preview.pagination.hasNext)
        assertEquals("https://e-hentai.org/g/100/cccccccccc/?p=1", preview.pagination.nextUrl)
    }

    @Test
    fun emptyAndMalformedPreviewInputs() {
        val malformed = GalleryPreviewParser.parse("<html><body>no preview</body></html>").failureValue()
        assertEquals("gallery_preview", malformed.pageType)
        assertEquals(listOf("preview"), malformed.missingFields)

        assertEquals(ParseResult.Empty, GalleryPreviewParser.parse("<div class=\"gt200\"></div>"))
        val blank = GalleryPreviewParser.parse("   ").failureValue()
        assertEquals("gallery_preview", blank.pageType)
        assertEquals(listOf("html"), blank.missingFields)
    }

    @Test
    fun restrictedPreviewPagesAreReported() {
        assertEquals(
            ParseResult.Restricted(RestrictionReason.LOGIN_REQUIRED),
            GalleryPreviewParser.parse(readFixture("restricted_login.html")),
        )
    }
}
