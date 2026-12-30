package com.emaki.core.network

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RequestDiagnosticsTest {
    private fun diagnostic(index: Int) = RequestDiagnostic(
        timestampMillis = index.toLong(),
        client = "site",
        method = "GET",
        host = "example.com",
        statusCode = 200,
        errorType = null,
        durationMillis = 10,
        attempt = 1,
        maxAttempts = 3,
    )

    @Test
    fun keepsNewestEntriesWithinCapacity() {
        val diagnostics = RequestDiagnostics(capacity = 3)
        repeat(5) { diagnostics.record(diagnostic(it)) }
        assertEquals(listOf(4L, 3L, 2L), diagnostics.recent().map { it.timestampMillis })
    }

    @Test
    fun recentRespectsLimit() {
        val diagnostics = RequestDiagnostics(capacity = 5)
        repeat(4) { diagnostics.record(diagnostic(it)) }
        assertEquals(listOf(3L, 2L), diagnostics.recent(limit = 2).map { it.timestampMillis })
        assertTrue(diagnostics.recent(limit = 0).isEmpty())
        assertTrue(diagnostics.recent(limit = -1).isEmpty())
        assertEquals(4, diagnostics.recent(limit = 100).size)
    }

    @Test
    fun clearRemovesAllEntries() {
        val diagnostics = RequestDiagnostics(capacity = 2)
        diagnostics.record(diagnostic(1))
        diagnostics.clear()
        assertTrue(diagnostics.recent().isEmpty())
    }

    @Test
    fun capacityIsCoercedToAtLeastOne() {
        val diagnostics = RequestDiagnostics(capacity = 0)
        diagnostics.record(diagnostic(1))
        diagnostics.record(diagnostic(2))
        assertEquals(listOf(2L), diagnostics.recent().map { it.timestampMillis })
    }

    @Test
    fun failuresFilterOutSuccessesAndRespectLimit() {
        val diagnostics = RequestDiagnostics(capacity = 10)
        diagnostics.record(diagnostic(1).copy(errorType = "Http", statusCode = 500))
        diagnostics.record(diagnostic(2))
        diagnostics.record(diagnostic(3).copy(errorType = "Timeout", statusCode = null))
        diagnostics.record(diagnostic(4).copy(errorType = "Network", statusCode = null))

        assertEquals(listOf(4L, 3L), diagnostics.failures(limit = 2).map { it.timestampMillis })
        assertEquals(listOf(4L, 3L, 1L), diagnostics.failures(limit = 10).map { it.timestampMillis })
        assertTrue(diagnostics.failures(limit = 0).isEmpty())
    }
}
