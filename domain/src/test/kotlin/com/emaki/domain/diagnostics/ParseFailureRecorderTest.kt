package com.emaki.domain.diagnostics

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

class ParseFailureRecorderTest {
    @Before
    fun setUp() = ParseFailureRecorder.clear()

    @After
    fun tearDown() = ParseFailureRecorder.clear()

    @Test
    fun recordSanitizesFieldsAndKeepsNewestEntriesWithinCapacity() {
        ParseFailureRecorder.record(
            pageType = " gallery ",
            missingFields = listOf(" items ", "", "items", "titles"),
            timestampMillis = 1L,
        )
        assertEquals(
            listOf(ParseFailureSummary(1L, "gallery", listOf("items", "titles"))),
            ParseFailureRecorder.snapshot(),
        )

        for (i in 0 until ParseFailureRecorder.MAX_ENTRIES + 5) {
            ParseFailureRecorder.record("page$i", listOf("f$i"), timestampMillis = 100L + i)
        }
        val snapshot = ParseFailureRecorder.snapshot()
        assertEquals(ParseFailureRecorder.MAX_ENTRIES, snapshot.size)
        assertEquals("page5", snapshot.first().pageType)
        assertEquals(100L + ParseFailureRecorder.MAX_ENTRIES + 4, snapshot.last().timestampMillis)
    }

    @Test
    fun blankPageTypeFallsBackToUnknownAndLongValuesAreTruncated() {
        ParseFailureRecorder.record(
            pageType = "   ",
            missingFields = listOf("x".repeat(100), "ok"),
            timestampMillis = 7L,
        )
        val entry = ParseFailureRecorder.snapshot().single()
        assertEquals("unknown", entry.pageType)
        assertEquals(listOf("x".repeat(64), "ok"), entry.missingFields)
    }
}
