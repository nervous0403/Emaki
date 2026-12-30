package com.emaki.core.parser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UserTagsParserTest {
    @Test
    fun parsesMyTagsPageWithTagSetFlagsAndWatchedHiddenTags() {
        val page = UserTagsParser.parse(readFixture("my_tags.html")).successValue()

        assertEquals(listOf(TagSetOption(id = 1, name = "Tagset #1 (3)", selected = true)), page.tagSets)
        assertEquals(1, page.selectedTagSet)
        assertTrue(page.tagSetEnabled)
        assertEquals("#123456", page.tagSetColor)
        assertEquals(1000L, page.apiUid)
        assertEquals("test-api-key-0000", page.apiKey)

        assertEquals(3, page.tags.size)
        assertEquals(
            UserTagDto(
                id = 3437,
                name = "language:chinese",
                namespace = "language",
                tag = "chinese",
                watched = true,
                hidden = false,
                weight = 10,
                color = null,
            ),
            page.tags[0],
        )
        assertEquals(
            UserTagDto(
                id = 24747,
                name = "character:ran mouri",
                namespace = "character",
                tag = "ran mouri",
                watched = false,
                hidden = true,
                weight = -5,
                color = "#ff8800",
            ),
            page.tags[1],
        )
        assertEquals(
            UserTagDto(
                id = 3698,
                name = "male:horse",
                namespace = "male",
                tag = "horse",
                watched = false,
                hidden = false,
                weight = 0,
                color = null,
            ),
            page.tags[2],
        )
    }

    @Test
    fun parsesEmptyTagListAndBoundaries() {
        val page = UserTagsParser.parse(readFixture("my_tags_empty.html")).successValue()

        assertTrue(page.tags.isEmpty())
        assertEquals(1, page.tagSets.size)
        assertEquals(1, page.selectedTagSet)
        assertTrue(page.tagSetEnabled)
        assertNull(page.tagSetColor)
        assertEquals(1000L, page.apiUid)

        val tagWithoutNamespace = UserTagsParser.parse(
            """
            <div id="usertags_outer">
                <div id="usertag_5">
                    <div id="tagpreview_5" title="mosaic censorship">mosaic censorship</div>
                    <input type="checkbox" id="tagwatch_5" checked="checked"/>
                    <input type="text" id="tagweight_5" value="3"/>
                </div>
            </div>
            """.trimIndent(),
        ).successValue()
        val tag = tagWithoutNamespace.tags.single()
        assertNull(tag.namespace)
        assertEquals("mosaic censorship", tag.tag)
        assertTrue(tag.watched)
        assertFalse(tag.hidden)
        assertEquals(3, tag.weight)

        assertEquals(
            ParseResult.Restricted(RestrictionReason.LOGIN_REQUIRED),
            UserTagsParser.parse(readFixture("restricted_login.html")),
        )
        val blank = UserTagsParser.parse(" ").failureValue()
        assertEquals("user_tags", blank.pageType)
        assertEquals(listOf("html"), blank.missingFields)
        val malformed = UserTagsParser.parse("<html><body>nothing</body></html>").failureValue()
        assertEquals("user_tags", malformed.pageType)
        assertEquals(listOf("usertags_outer"), malformed.missingFields)
    }
}
