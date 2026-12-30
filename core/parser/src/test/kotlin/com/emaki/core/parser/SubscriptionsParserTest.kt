package com.emaki.core.parser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SubscriptionsParserTest {
    @Test
    fun watchedPageWithoutWatchedTagsIsSuccessfulWithFlag() {
        val page = SubscriptionsParser.parse(readFixture("watched_no_tags.html")).successValue()

        assertFalse(page.hasWatchedTags)
        assertTrue(page.galleries.isEmpty())
        assertFalse(page.pagination.hasNext)
    }

    @Test
    fun watchedPageWithGalleriesReusesListParsing() {
        val page = SubscriptionsParser.parse(readFixture("watched_list.html")).successValue()

        assertTrue(page.hasWatchedTags)
        assertEquals(2, page.galleries.size)
        val first = page.galleries.first()
        assertEquals(2001L, first.gid)
        assertEquals("cccccccccc", first.token)
        assertEquals("Watched Gallery One", first.title)
        assertEquals(GalleryCategory.DOUJINSHI, first.category)
        assertEquals("alice", first.uploader)
        assertEquals("2024-03-01 10:00", first.postedAt)
        assertEquals(20, first.pageCount)
        assertEquals(4.5, first.rating!!, 0.0001)
        assertEquals("https://ehgt.org/t/wa/tc/one.jpg", first.thumbUrl)

        val second = page.galleries[1]
        assertEquals(2002L, second.gid)
        assertEquals(GalleryCategory.NON_H, second.category)
        assertEquals(3.0, second.rating!!, 0.0001)
        assertEquals(7, second.pageCount)

        val pagination = page.pagination
        assertEquals(1, pagination.currentPage)
        assertEquals(2, pagination.totalPages)
        assertEquals("https://e-hentai.org/watched?page=1", pagination.nextUrl)
        assertTrue(pagination.hasNext)
    }

    @Test
    fun emptyAndRestrictedAndMalformedPages() {
        val empty = SubscriptionsParser.parse("<table class=\"itg\"><tr><td>No hits found</td></tr></table>")
        assertEquals(ParseResult.Empty, empty)

        assertEquals(
            ParseResult.Restricted(RestrictionReason.LOGIN_REQUIRED),
            SubscriptionsParser.parse(readFixture("restricted_login.html")),
        )

        val blank = SubscriptionsParser.parse(" ").failureValue()
        assertEquals("subscriptions", blank.pageType)
        assertEquals(listOf("html"), blank.missingFields)

        val malformed = SubscriptionsParser.parse("<html><body>not a gallery list</body></html>").failureValue()
        assertEquals("subscriptions", malformed.pageType)
        assertEquals(listOf("itg"), malformed.missingFields)
    }
}
