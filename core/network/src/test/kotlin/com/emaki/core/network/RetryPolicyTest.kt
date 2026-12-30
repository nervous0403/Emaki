package com.emaki.core.network

import com.emaki.core.common.result.AppError
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class RetryPolicyTest {
    @Test
    fun onlyGetRequestsAreRetried() {
        val policy = RetryPolicy(maxAttempts = 3)
        assertEquals(3, policy.maxAttemptsFor(HttpRequest("https://example.com/")))
        assertEquals(1, policy.maxAttemptsFor(HttpRequest("https://example.com/", method = HttpMethod.POST)))
        assertEquals(1, policy.maxAttemptsFor(HttpRequest("https://example.com/", method = HttpMethod.HEAD)))
        assertEquals(1, policy.maxAttemptsFor(HttpRequest("https://example.com/", method = HttpMethod.PUT)))
    }

    @Test
    fun backoffGrowsExponentiallyAndIsCapped() {
        val policy = RetryPolicy(maxAttempts = 6, baseDelayMillis = 100, maxDelayMillis = 1_000, jitterRatio = 0.0)
        val random = Random(0)
        assertEquals(100L, policy.delayMillis(1, AppError.Timeout, random))
        assertEquals(200L, policy.delayMillis(2, AppError.Timeout, random))
        assertEquals(400L, policy.delayMillis(3, AppError.Timeout, random))
        assertEquals(800L, policy.delayMillis(4, AppError.Timeout, random))
        assertEquals(1_000L, policy.delayMillis(5, AppError.Timeout, random))
        assertEquals(1_000L, policy.delayMillis(6, AppError.Timeout, random))
    }

    @Test
    fun jitterStaysWithinConfiguredBounds() {
        val policy = RetryPolicy(baseDelayMillis = 100, maxDelayMillis = 10_000, jitterRatio = 0.25)
        val random = Random(42)
        val samples = List(50) { policy.delayMillis(1, AppError.Timeout, random) }
        assertTrue(samples.all { it in 75L..125L })
        assertTrue(samples.toSet().size > 1)
    }

    @Test
    fun rateLimitRetryAfterOverridesBackoffAndIsCapped() {
        val policy = RetryPolicy(
            baseDelayMillis = 100,
            maxDelayMillis = 1_000,
            jitterRatio = 0.0,
            maxRetryAfterMillis = 3_000,
        )
        val random = Random(0)
        assertEquals(2_000L, policy.delayMillis(1, AppError.RateLimited(retryAfterSeconds = 2L), random))
        assertEquals(3_000L, policy.delayMillis(1, AppError.RateLimited(retryAfterSeconds = 60L), random))
        assertEquals(100L, policy.delayMillis(1, AppError.RateLimited(retryAfterSeconds = null), random))
    }

    @Test
    fun rejectsInvalidConfiguration() {
        assertThrows(IllegalArgumentException::class.java) { RetryPolicy(maxAttempts = 0) }
        assertThrows(IllegalArgumentException::class.java) { RetryPolicy(baseDelayMillis = -1) }
        assertThrows(IllegalArgumentException::class.java) { RetryPolicy(maxDelayMillis = -1) }
        assertThrows(IllegalArgumentException::class.java) { RetryPolicy(jitterRatio = 1.5) }
        assertThrows(IllegalArgumentException::class.java) { RetryPolicy(jitterRatio = -0.1) }
        assertThrows(IllegalArgumentException::class.java) { RetryPolicy(maxRetryAfterMillis = -1) }
        assertThrows(IllegalArgumentException::class.java) {
            RetryPolicy().delayMillis(0, AppError.Timeout, Random(0))
        }
    }
}
