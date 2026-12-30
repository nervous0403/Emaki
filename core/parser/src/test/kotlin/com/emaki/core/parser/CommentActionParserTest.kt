package com.emaki.core.parser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CommentActionParserTest {
    @Test
    fun parsesVoteResponseAndErrors() {
        val vote = CommentVoteParser.parse(readFixture("comment_vote.json")).successValue()
        assertEquals(1253922L, vote.commentId)
        assertEquals(-19, vote.score)
        assertEquals(0, vote.vote)

        val error = CommentVoteParser.parse("""{"error":"Invalid API"}""").failureValue()
        assertEquals("comment_vote", error.pageType)
        assertEquals(listOf("error"), error.missingFields)
        assertEquals("Invalid API", error.detail)

        val malformed = CommentVoteParser.parse("{").failureValue()
        assertEquals(listOf("json"), malformed.missingFields)
        val missing = CommentVoteParser.parse("""{"comment_id":1}""").failureValue()
        assertEquals(listOf("comment_score"), missing.missingFields)
    }

    @Test
    fun parsesEditableCommentTextareaAndErrors() {
        val text = EditableCommentParser.parse(readFixture("editable_comment.json")).successValue()
        assertEquals("hello & world", text)

        val error = EditableCommentParser.parse("""{"error":"You cannot edit this comment"}""").failureValue()
        assertEquals("edit_comment", error.pageType)
        assertEquals(listOf("error"), error.missingFields)
        val missing = EditableCommentParser.parse("""{"comment_id":1}""").failureValue()
        assertEquals(listOf("editable_comment"), missing.missingFields)
        val noTextarea = EditableCommentParser.parse(
            """{"editable_comment":"<div>nothing</div>"}""",
        ).failureValue()
        assertEquals(listOf("commenttext_edit"), noTextarea.missingFields)
    }

    @Test
    fun detectsSubmitErrorNextToHeaderOnly() {
        assertEquals(
            "You are not logged in",
            CommentSubmitParser.parseError(readFixture("comment_submit_error.html")),
        )
        assertNull(CommentSubmitParser.parseError(readFixture("gallery_detail.html")))
        assertNull(CommentSubmitParser.parseError(" "))
        assertNull(CommentSubmitParser.parseError("<div id=\"cdiv\"><div id=\"chd\">Comments</div><div class=\"c1\">x</div></div>"))
    }
}
