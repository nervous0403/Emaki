package com.emaki.core.parser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GalleryListParserTest {
    @Test
    fun parsesMinimalTableListFixture() {
        val page = GalleryListParser.parse(readFixture("gallery_list_e_minimal.html")).successValue()

        assertEquals(25, page.galleries.size)
        val first = page.galleries.first()
        assertEquals(1392268L, first.gid)
        assertEquals("7ff56437fa", first.token)
        assertEquals("[NekoNiwa] Stomach-filling Activity", first.title)
        assertEquals(GalleryCategory.NON_H, first.category)
        assertEquals("maverih345456", first.uploader)
        assertEquals("2019-04-03 10:59", first.postedAt)
        assertEquals(26, first.pageCount)
        assertEquals(0.0, first.rating!!, 0.0001)
        assertEquals("https://ul.ehgt.org/dc/ad/dcad4eda683c3fa6422737048171330dcf1215cd-753622-2150-3035-jpg_250.jpg", first.thumbUrl)
        assertEquals(250, first.thumbWidth)
        assertEquals(353, first.thumbHeight)
        assertFalse(first.isPinned)

        assertTrue(page.galleries.any { (it.rating ?: 0.0) == 4.5 })
        assertTrue(page.galleries.any { it.pageCount != null && it.pageCount!! > 26 })

        val pagination = page.pagination
        assertEquals(1, pagination.currentPage)
        assertEquals(1928, pagination.totalPages)
        assertTrue(pagination.hasNext)
        assertFalse(pagination.isLastPage)
        assertNotNull(pagination.nextUrl)
        assertNull(pagination.prevUrl)
        assertNull(page.resultCount)
    }

    @Test
    fun parsesThumbnailGridListFixture() {
        val page = GalleryListParser.parse(readFixture("gallery_list_e_thumbnail.html")).successValue()

        assertEquals(25, page.galleries.size)
        val first = page.galleries.first()
        assertEquals(1392268L, first.gid)
        assertEquals("7ff56437fa", first.token)
        assertEquals("[NekoNiwa] Stomach-filling Activity", first.title)
        assertEquals(GalleryCategory.NON_H, first.category)
        assertNull("thumbnail layout has no uploader column", first.uploader)
        assertEquals("2019-04-03 10:59", first.postedAt)
        assertEquals(26, first.pageCount)
        assertEquals(250, first.thumbWidth)
        assertEquals(353, first.thumbHeight)
        assertTrue(first.thumbUrl!!.contains("ul.ehgt.org"))
        assertEquals(1928, page.pagination.totalPages)
        assertTrue(page.pagination.hasNext)
    }

    @Test
    fun parsesExtendedListFixtureWithUploaderTagsAndRating() {
        val page = GalleryListParser.parse(readFixture("gallery_list_e_extended.html")).successValue()

        assertEquals(25, page.galleries.size)
        val first = page.galleries.first()
        assertEquals(1392268L, first.gid)
        assertEquals("[NekoNiwa] Stomach-filling Activity", first.title)
        assertEquals("maverih345456", first.uploader)
        assertTrue(first.tags.contains("parody:kantai collection"))
        assertEquals(26, first.pageCount)
        assertTrue(page.galleries.any { (it.rating ?: 0.0) == 5.0 })
        assertTrue(page.galleries.any { it.tags.isNotEmpty() })
        assertTrue(page.galleries.all { it.tags.size == it.tags.distinct().size })
    }

    @Test
    fun parsesSearchListWithResultCountAndJsPagination() {
        val page = GalleryListParser.parse(readFixture("gallery_list_search_new.html")).successValue()

        assertEquals(25, page.galleries.size)
        assertEquals("1,000+", page.resultCount)
        val first = page.galleries.first()
        assertEquals(2426224L, first.gid)
        assertEquals("85f3da11e1", first.token)
        assertTrue(first.title.startsWith("[Shunjou Shuusuke]"))
        assertEquals(GalleryCategory.MANGA, first.category)
        assertEquals("xcaliber9999", first.uploader)
        assertEquals("2023-01-06 16:58", first.postedAt)
        assertEquals(17, first.pageCount)
        assertEquals(4.5, first.rating!!, 0.0001)
        assertTrue(
            first.tags.containsAll(listOf("female:milf", "female:mother", "mixed:incest", "language:english")),
        )
        assertEquals(first.tags.size, first.tags.distinct().size)
        assertEquals("https://exhentai.org/?f_search=female:mother++female:cheating&next=2416609", page.pagination.nextUrl)
        assertTrue(page.pagination.hasNext)
        assertNull(page.pagination.prevUrl)
        assertNull(page.pagination.totalPages)
    }

    @Test
    fun emptyGalleryListReturnsEmpty() {
        assertEquals(ParseResult.Empty, GalleryListParser.parse(readFixture("gallery_list_empty.html")))
    }

    @Test
    fun handlesAdsPinnedRowsAndLastPagePagination() {
        val page = GalleryListParser.parse(readFixture("gallery_list_ads_pinned.html")).successValue()

        assertEquals("ad row must be skipped", 2, page.galleries.size)
        assertEquals("2", page.resultCount)

        val pinned = page.galleries[0]
        assertEquals(1001L, pinned.gid)
        assertEquals("Pinned Gallery", pinned.title)
        assertTrue(pinned.isPinned)
        assertEquals(GalleryCategory.DOUJINSHI, pinned.category)
        assertEquals("alice", pinned.uploader)
        assertEquals("2024-01-02 03:04", pinned.postedAt)
        assertEquals(12, pinned.pageCount)
        assertEquals(4.5, pinned.rating!!, 0.0001)

        val normal = page.galleries[1]
        assertEquals(1002L, normal.gid)
        assertEquals("Normal Gallery", normal.title)
        assertFalse(normal.isPinned)
        assertEquals(GalleryCategory.NON_H, normal.category)
        assertEquals("bob", normal.uploader)
        assertEquals("2024-02-03 04:05", normal.postedAt)
        assertEquals(3, normal.pageCount)
        assertEquals("https://ehgt.org/t/no/rm/normal.jpg", normal.thumbUrl)
        assertEquals(0.0, normal.rating!!, 0.0001)

        val pagination = page.pagination
        assertEquals(3, pagination.currentPage)
        assertEquals(3, pagination.totalPages)
        assertEquals("https://e-hentai.org/?page=1", pagination.prevUrl)
        assertNull(pagination.nextUrl)
        assertFalse(pagination.hasNext)
        assertTrue(pagination.isLastPage)
    }

    @Test
    fun parsesPopularPageFixture() {
        val page = GalleryListParser.parse(readFixture("popular.html")).successValue()

        assertEquals(50, page.galleries.size)
        val first = page.galleries.first()
        assertEquals(2054066L, first.gid)
        assertEquals("9e235966da", first.token)
        assertEquals("[Pononozo] Utsumi Erice + Mash (Fate/Grand Order)", first.title)
        assertEquals(GalleryCategory.ARTIST_CG, first.category)
        assertEquals("Pokom", first.uploader)
        assertEquals("2021-11-06 08:45", first.postedAt)
        assertEquals(74, first.pageCount)
        assertEquals(4.5, first.rating!!, 0.0001)
        assertEquals(250, first.thumbWidth)
        assertEquals(358, first.thumbHeight)
        assertTrue(first.thumbUrl!!.startsWith("https://exhentai.org/t/"))
        assertTrue(first.tags.contains("parody:fate grand order"))
        assertFalse(page.pagination.hasNext)
        assertTrue(page.pagination.isLastPage)
    }

    @Test
    fun restrictedPagesAreDetected() {
        assertEquals(
            ParseResult.Restricted(RestrictionReason.LOGIN_REQUIRED),
            GalleryListParser.parse(readFixture("restricted_login.html")),
        )
        assertEquals(
            ParseResult.Restricted(RestrictionReason.CAPTCHA),
            GalleryListParser.parse(readFixture("restricted_captcha.html")),
        )
    }

    @Test
    fun malformedHtmlReturnsFailureWithoutCrashing() {
        val blank = GalleryListParser.parse("   ").failureValue()
        assertEquals("gallery_list", blank.pageType)
        assertEquals(listOf("html"), blank.missingFields)

        val malformed = GalleryListParser.parse("<html><body>not a gallery list</body></html>").failureValue()
        assertEquals("gallery_list", malformed.pageType)
        assertEquals(listOf("itg"), malformed.missingFields)

        val headerOnly = GalleryListParser.parse("<table class=\"itg\"><tr><th>Title</th></tr></table>")
        assertEquals(ParseResult.Empty, headerOnly)
    }
}
