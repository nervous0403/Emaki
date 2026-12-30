package com.emaki.core.parser

import org.junit.Assert.assertEquals
import org.junit.Test

class QuickSearchParserTest {
    @Test
    fun parsesLegacyPresetArray() {
        val presets = QuickSearchParser.parse(readFixture("quick_search_presets.json")).successValue()

        assertEquals(2, presets.size)
        assertEquals(
            QuickSearchPreset(
                name = "Chinese Doujinshi",
                keyword = "language:chinese",
                mode = 0,
                category = 767,
                advanceSearch = 3,
                minRating = 4,
                pageFrom = 10,
                pageTo = 50,
                time = 1700000000000L,
            ),
            presets[0],
        )
        assertEquals(
            QuickSearchPreset(
                name = "Tag: artist:foo",
                keyword = "artist:foo",
                mode = 2,
                category = -1,
                advanceSearch = -1,
                minRating = -1,
                pageFrom = -1,
                pageTo = -1,
                time = 1700000001000L,
            ),
            presets[1],
        )
    }

    @Test
    fun parsesWrappedBackupAndSkipsInvalidEntries() {
        val presets = QuickSearchParser.parse(readFixture("quick_search_backup.json")).successValue()

        assertEquals(1, presets.size)
        assertEquals(
            QuickSearchPreset(
                name = "Wrapped Preset",
                keyword = "Pokom",
                mode = 1,
                category = 0,
                advanceSearch = 0,
                minRating = 3,
                pageFrom = 1,
                pageTo = 9,
                time = 55L,
            ),
            presets.single(),
        )
    }

    @Test
    fun emptyAndMalformedPayloads() {
        assertEquals(ParseResult.Empty, QuickSearchParser.parse("[]"))
        assertEquals(ParseResult.Empty, QuickSearchParser.parse("""{"quickSearches":[]}"""))

        val blank = QuickSearchParser.parse(" ").failureValue()
        assertEquals("quick_search", blank.pageType)
        assertEquals(listOf("json"), blank.missingFields)

        val malformed = QuickSearchParser.parse("[{").failureValue()
        assertEquals(listOf("json"), malformed.missingFields)

        val missingWrapper = QuickSearchParser.parse("{}").failureValue()
        assertEquals(listOf("quickSearches"), missingWrapper.missingFields)

        val notArray = QuickSearchParser.parse("""{"quickSearches":"nope"}""").failureValue()
        assertEquals(listOf("quickSearches"), notArray.missingFields)

        val allInvalid = QuickSearchParser.parse("""[{"keyword":"missing name"},{"name":"  "}]""").failureValue()
        assertEquals(listOf("name"), allInvalid.missingFields)
    }
}
