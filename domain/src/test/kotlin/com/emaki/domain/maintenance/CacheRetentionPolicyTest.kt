package com.emaki.domain.maintenance

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class CacheRetentionPolicyTest {
    @Test
    fun defaultsMatchDocumentedCacheLimits() {
        val policy = CacheRetentionPolicy()
        assertEquals(7L * 24 * 60 * 60 * 1000, policy.summaryMaxAgeMillis)
        assertEquals(7L * 24 * 60 * 60 * 1000, policy.detailMaxAgeMillis)
        assertEquals(30L * 24 * 60 * 60 * 1000, policy.tagDefinitionMaxAgeMillis)
        assertEquals(20, policy.maxSearchHistoryEntries)

        assertEquals(0, CachePruneResult().totalRemoved)
        assertEquals(10, CachePruneResult(1, 2, 3, 4).totalRemoved)
    }

    @Test
    fun rejectsNegativeLimits() {
        assertThrows(IllegalArgumentException::class.java) {
            CacheRetentionPolicy(summaryMaxAgeMillis = -1)
        }
        assertThrows(IllegalArgumentException::class.java) {
            CacheRetentionPolicy(detailMaxAgeMillis = -1)
        }
        assertThrows(IllegalArgumentException::class.java) {
            CacheRetentionPolicy(tagDefinitionMaxAgeMillis = -1)
        }
        assertThrows(IllegalArgumentException::class.java) {
            CacheRetentionPolicy(maxSearchHistoryEntries = -1)
        }
    }

    @Test
    fun zeroLimitsAreAccepted() {
        val policy = CacheRetentionPolicy(
            summaryMaxAgeMillis = 0,
            detailMaxAgeMillis = 0,
            tagDefinitionMaxAgeMillis = 0,
            maxSearchHistoryEntries = 0,
        )
        assertEquals(0, policy.summaryMaxAgeMillis)
        assertEquals(0, policy.maxSearchHistoryEntries)
    }
}
