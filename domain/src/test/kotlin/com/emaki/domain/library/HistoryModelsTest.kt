package com.emaki.domain.library

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HistoryModelsTest {
    @Test
    fun historyEntryCompletionAndProgressDeriveFromClampedPages() {
        val entry = HistoryEntry(gid = 1L, readPage = 12, totalPages = 24, lastReadAt = 0L)
        assertFalse(entry.isCompleted)
        assertEquals(0.5f, entry.progressFraction, 0f)

        assertTrue(entry.copy(readPage = 24).isCompleted)
        assertEquals(1f, entry.copy(readPage = 24).progressFraction, 0f)
        assertTrue(entry.copy(readPage = 30).isCompleted)
        assertEquals(1f, entry.copy(readPage = 30).progressFraction, 0f)

        val unknownTotal = entry.copy(readPage = 5, totalPages = 0)
        assertFalse(unknownTotal.isCompleted)
        assertEquals(0f, unknownTotal.progressFraction, 0f)

        val negative = entry.copy(readPage = -3, totalPages = 10)
        assertFalse(negative.isCompleted)
        assertEquals(0f, negative.progressFraction, 0f)
    }

    @Test
    fun readingProgressNormalizesPageTurns() {
        val clamped = ReadingProgress(gid = 42L, readPage = 26, totalPages = 24)
        assertEquals(24, clamped.normalizedReadPage)
        assertTrue(clamped.isCompleted)
        assertEquals(1f, clamped.progressFraction, 0f)

        val unknownTotal = ReadingProgress(gid = 42L, readPage = 3, totalPages = 0)
        assertEquals(3, unknownTotal.normalizedReadPage)
        assertFalse(unknownTotal.isCompleted)
        assertEquals(0f, unknownTotal.progressFraction, 0f)

        val negative = ReadingProgress(gid = 42L, readPage = -4, totalPages = 10)
        assertEquals(0, negative.normalizedReadPage)
        assertEquals(0f, negative.progressFraction, 0f)
    }
}
