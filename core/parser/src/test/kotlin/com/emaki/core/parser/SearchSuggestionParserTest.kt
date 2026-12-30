package com.emaki.core.parser

import org.junit.Assert.assertEquals
import org.junit.Test

class SearchSuggestionParserTest {
    @Test
    fun parsesTagsSuggestResponseAndDeduplicates() {
        val suggestions = SearchSuggestionParser.parse(readFixture("search_suggestions.json")).successValue()

        assertEquals(
            listOf(
                TagSuggestion("female", "glasses"),
                TagSuggestion("language", "chinese"),
                TagSuggestion("", "mosaic censorship"),
            ),
            suggestions.suggestions,
        )
        assertEquals(
            listOf("female:glasses", "language:chinese", "mosaic censorship"),
            suggestions.suggestions.map { it.fullTag },
        )
    }

    @Test
    fun acceptsArrayShapedTagsAndReportsEmptyOrError() {
        val arrayShaped = SearchSuggestionParser.parse(
            """{"tags":[{"ns":"artist","tn":"foo"},{"ns":"","tn":"bar"}]}""",
        ).successValue()
        assertEquals(listOf("artist:foo", "bar"), arrayShaped.suggestions.map { it.fullTag })

        assertEquals(ParseResult.Empty, SearchSuggestionParser.parse("""{"tags":{}}"""))
        assertEquals(ParseResult.Empty, SearchSuggestionParser.parse("""{"tags":[]}"""))

        val error = SearchSuggestionParser.parse(readFixture("search_suggestions_error.json")).failureValue()
        assertEquals("search_suggestions", error.pageType)
        assertEquals(listOf("tags"), error.missingFields)
        assertEquals("Invalid request.", error.detail)
    }

    @Test
    fun malformedOrUnexpectedPayloadsReturnFailure() {
        val blank = SearchSuggestionParser.parse("  ").failureValue()
        assertEquals("search_suggestions", blank.pageType)
        assertEquals(listOf("json"), blank.missingFields)

        val malformed = SearchSuggestionParser.parse("{not json").failureValue()
        assertEquals(listOf("json"), malformed.missingFields)

        val notObject = SearchSuggestionParser.parse("[]").failureValue()
        assertEquals(listOf("tags"), notObject.missingFields)

        val missingTags = SearchSuggestionParser.parse("{}").failureValue()
        assertEquals(listOf("tags"), missingTags.missingFields)

        val invalidEntries = SearchSuggestionParser.parse("""{"tags":{"1":{"ns":"female"}}}""").failureValue()
        assertEquals(listOf("suggestions"), invalidEntries.missingFields)
    }
}
