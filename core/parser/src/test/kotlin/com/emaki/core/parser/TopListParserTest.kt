package com.emaki.core.parser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TopListParserTest {
    @Test
    fun parsesTopListOverviewBoardsCategoriesAndPeriods() {
        val page = TopListParser.parse(readFixture("toplist_overview.html")).successValue()

        assertEquals("EHG Toplists", page.title)
        assertEquals(28, page.boards.size)
        assertEquals(7, page.boards.map { it.category }.distinct().size)

        val first = page.boards.first()
        assertEquals(11, first.topListId)
        assertEquals("Galleries All-Time", first.title)
        assertEquals(TopListCategory.GALLERIES, first.category)
        assertEquals(TopListPeriod.ALL_TIME, first.period)
        assertEquals(10, first.entries.size)
        val top = first.entries.first()
        assertEquals(1, top.rank)
        assertEquals("[LemonFont] Shapeshifter Part 1-3", top.title)
        assertEquals("https://e-hentai.org/g/596447/3894f02c20/", top.url)
        assertEquals(596447L, top.gid)
        assertEquals("3894f02c20", top.token)

        val yesterday = page.boards.first { it.topListId == 15 }
        assertEquals("Galleries Yesterday", yesterday.title)
        assertEquals(TopListPeriod.YESTERDAY, yesterday.period)

        val uploaders = page.boards.first { it.topListId == 21 }
        assertEquals(TopListCategory.UPLOADERS, uploaders.category)
        val topUploader = uploaders.entries.first()
        assertEquals(1, topUploader.rank)
        assertEquals("pork:zero", topUploader.title)
        assertEquals("https://e-hentai.org/uploader/pork:zero", topUploader.url)
        assertNull(topUploader.gid)
        assertNull(topUploader.token)

        val last = page.boards.last()
        assertEquals(75, last.topListId)
        assertEquals("Rating & Reviewing Yesterday", last.title)
        assertEquals(TopListCategory.RATING_AND_REVIEWING, last.category)
        assertEquals(TopListPeriod.YESTERDAY, last.period)
        assertEquals(10, last.entries.size)
    }

    @Test
    fun parsesRankedGalleryListWithRanksScoresAndPagination() {
        val page = TopListParser.parseRankedGalleries(readFixture("toplist_galleries.html")).successValue()

        assertEquals("EHG Toplists > Galleries Yesterday", page.title)
        assertEquals(50, page.rankings.size)
        val first = page.rankings.first()
        assertEquals(1, first.rank)
        assertEquals(1745699L, first.score)
        assertEquals(2894663L, first.gallery.gid)
        assertEquals("0b84bdbcfc", first.gallery.token)
        assertTrue(first.gallery.title.startsWith("[Kansai Gyogyou Kyoudou Kumiai (Marushin)]"))
        assertEquals(GalleryCategory.DOUJINSHI, first.gallery.category)
        assertEquals("Vegaw", first.gallery.uploader)
        assertEquals("2024-04-20 13:04", first.gallery.postedAt)
        assertEquals(236, first.gallery.pageCount)
        assertEquals(4.5, first.gallery.rating!!, 0.0001)

        val second = page.rankings[1]
        assertEquals(2, second.rank)
        assertEquals(1159950L, second.score)
        assertEquals(2894709L, second.gallery.gid)

        val pagination = page.pagination
        assertEquals(1, pagination.currentPage)
        assertEquals(200, pagination.totalPages)
        assertEquals("https://e-hentai.org/toplist.php?tl=15&p=1", pagination.nextUrl)
        assertNull(pagination.prevUrl)
        assertTrue(pagination.hasNext)
    }

    @Test
    fun restrictedEmptyAndMalformedTopListPages() {
        assertEquals(
            ParseResult.Restricted(RestrictionReason.LOGIN_REQUIRED),
            TopListParser.parse(readFixture("restricted_login.html")),
        )

        val blank = TopListParser.parse("").failureValue()
        assertEquals("toplist", blank.pageType)
        assertEquals(listOf("html"), blank.missingFields)

        val noIdo = TopListParser.parse("<html><body>nothing</body></html>").failureValue()
        assertEquals("toplist", noIdo.pageType)
        assertEquals(listOf("ido"), noIdo.missingFields)

        val noBoards = TopListParser.parse("<div class=\"ido\"><h1>EHG Toplists</h1></div>").failureValue()
        assertEquals("toplist", noBoards.pageType)
        assertEquals(listOf("boards"), noBoards.missingFields)

        val rankedEmpty = TopListParser.parseRankedGalleries("<table class=\"itg\"><tr><th>Title</th></tr></table>")
        assertEquals(ParseResult.Empty, rankedEmpty)

        val rankedMalformed = TopListParser.parseRankedGalleries("<html><body>nothing</body></html>").failureValue()
        assertEquals("toplist_gallery", rankedMalformed.pageType)
        assertEquals(listOf("itg"), rankedMalformed.missingFields)
    }
}
