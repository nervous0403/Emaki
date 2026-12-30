package com.emaki.core.parser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class GalleryCommentsParserTest {
    private fun instant(text: String): Long = Instant.parse(text).toEpochMilli()

    @Test
    fun parsesClassicDetailCommentsWithVotesAndEdits() {
        val page = GalleryCommentsParser.parse(readFixture("gallery_detail.html")).successValue()

        assertEquals(28, page.comments.size)
        assertFalse(page.hasMore)

        val uploaderComment = page.comments.first()
        assertEquals(0L, uploaderComment.id)
        assertTrue(uploaderComment.isUploaderComment)
        assertEquals("longshenadu", uploaderComment.user)
        assertEquals("25 October 2024, 08:20", uploaderComment.postedAt)
        assertEquals(instant("2024-10-25T08:20:00Z"), uploaderComment.postedAtMillis)
        assertEquals(0, uploaderComment.score)
        assertFalse(uploaderComment.voteUpAble)
        assertFalse(uploaderComment.voteDownAble)
        assertFalse(uploaderComment.editable)
        assertTrue(uploaderComment.contentText.startsWith("フラワーナイトガール公式サイト："))
        assertTrue(uploaderComment.contentHtml.contains("<br"))

        val voted = page.comments[1]
        assertEquals(5277323L, voted.id)
        assertEquals("cyh1012719457", voted.user)
        assertEquals("03 November 2022, 15:41", voted.postedAt)
        assertEquals(-43, voted.score)
        assertFalse(voted.isUploaderComment)
        assertTrue(voted.voteUpAble)
        assertTrue(voted.voteDownAble)
        assertFalse(voted.voteUpEd)
        assertFalse(voted.voteDownEd)
        assertFalse(voted.editable)
        assertTrue(voted.voteState!!.startsWith("Base +5"))
        assertTrue(voted.contentText.startsWith("为什么DMM"))

        val edited = page.comments.filter { it.lastEditedAt != null }
        assertEquals(6, edited.size)
        val editedComment = page.comments.first { it.id == 5538338L }
        assertEquals("Last edited marker should be parsed", "27 March 2023, 12:39", editedComment.lastEditedAt)
        assertEquals(instant("2023-03-27T12:39:00Z"), editedComment.lastEditedAtMillis)
        assertEquals("已编辑.", editedComment.contentText)
    }

    @Test
    fun parsesCommentsWithShowAllPaginationFromMultipageFixture() {
        val page = GalleryCommentsParser.parse(readFixture("gallery_preview_multipage.html")).successValue()

        assertEquals(52, page.comments.size)
        assertTrue(page.hasMore)
        val first = page.comments.first()
        assertEquals(0L, first.id)
        assertTrue(first.isUploaderComment)
        assertEquals("AdamAbbott", first.user)
        assertEquals("11 May 2022, 05:24", first.postedAt)
        assertTrue(page.comments.any { it.score == 86 })
        assertEquals(1, page.comments.count { it.lastEditedAt != null })
    }

    @Test
    fun parsesSyntheticVotingEditingAndMoreFeatures() {
        val page = GalleryCommentsParser.parse(readFixture("comments_features.html")).successValue()

        assertEquals(3, page.comments.size)
        assertTrue(page.hasMore)

        val uploader = page.comments[0]
        assertEquals(0L, uploader.id)
        assertTrue(uploader.isUploaderComment)
        assertEquals("uploader1", uploader.user)
        assertEquals("01 January 2024, 10:00", uploader.postedAt)
        assertEquals(instant("2024-01-01T10:00:00Z"), uploader.postedAtMillis)
        assertEquals("First comment from uploader", uploader.contentText)
        assertFalse(uploader.voteUpAble)
        assertFalse(uploader.voteDownAble)
        assertNull(uploader.voteState)

        val edited = page.comments[1]
        assertEquals(123456L, edited.id)
        assertEquals("reader1", edited.user)
        assertEquals("02 February 2024, 11:30", edited.postedAt)
        assertEquals(7, edited.score)
        assertTrue(edited.voteUpAble)
        assertTrue(edited.voteUpEd)
        assertTrue(edited.voteDownAble)
        assertFalse(edited.voteDownEd)
        assertTrue(edited.editable)
        assertEquals("Base +5, reader2 +2", edited.voteState)
        assertTrue(edited.contentHtml.contains("Line one"))
        assertTrue(edited.contentHtml.contains("Line two &amp; more"))
        assertTrue(edited.contentHtml.contains("<br"))
        assertEquals("Line one Line two & more", edited.contentText)
        assertEquals("03 March 2024, 12:45", edited.lastEditedAt)
        assertEquals(instant("2024-03-03T12:45:00Z"), edited.lastEditedAtMillis)

        val downVoted = page.comments[2]
        assertEquals(654321L, downVoted.id)
        assertEquals("reader2", downVoted.user)
        assertTrue(downVoted.voteUpAble)
        assertFalse(downVoted.voteUpEd)
        assertTrue(downVoted.voteDownAble)
        assertTrue(downVoted.voteDownEd)
        assertFalse(downVoted.editable)
        assertEquals(-2, downVoted.score)
        assertNull(downVoted.voteState)
        assertNull(downVoted.lastEditedAt)
    }

    @Test
    fun noCommentsYieldsEmptyAndMalformedInputsFail() {
        assertEquals(ParseResult.Empty, GalleryCommentsParser.parse(readFixture("gallery_detail_new.html")))

        val malformed = GalleryCommentsParser.parse("<html><body>no comments container</body></html>").failureValue()
        assertEquals("gallery_comments", malformed.pageType)
        assertEquals(listOf("cdiv"), malformed.missingFields)

        val blank = GalleryCommentsParser.parse("").failureValue()
        assertEquals("gallery_comments", blank.pageType)
        assertEquals(listOf("html"), blank.missingFields)

        assertEquals(
            ParseResult.Restricted(RestrictionReason.LOGIN_REQUIRED),
            GalleryCommentsParser.parse(readFixture("restricted_login.html")),
        )
        val brokenComments = GalleryCommentsParser.parse(
            "<div id=\"cdiv\"><div class=\"c1\"><div class=\"c3\">Posted on 01 January 2024, 10:00 by: x</div></div></div>",
        ).failureValue()
        assertEquals("gallery_comments", brokenComments.pageType)
        assertEquals(listOf("comments"), brokenComments.missingFields)
        assertNotNull(brokenComments.detail)
    }
}
