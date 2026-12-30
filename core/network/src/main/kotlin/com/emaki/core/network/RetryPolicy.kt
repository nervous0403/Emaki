package com.emaki.core.network

import com.emaki.core.common.result.AppError
import kotlin.math.pow
import kotlin.random.Random

data class RetryPolicy(
    val maxAttempts: Int = 3,
    val baseDelayMillis: Long = 300,
    val maxDelayMillis: Long = 5_000,
    val jitterRatio: Double = 0.25,
    val maxRetryAfterMillis: Long = 30_000,
) {
    init {
        require(maxAttempts >= 1) { "maxAttempts must be >= 1" }
        require(baseDelayMillis >= 0) { "baseDelayMillis must be >= 0" }
        require(maxDelayMillis >= 0) { "maxDelayMillis must be >= 0" }
        require(jitterRatio in 0.0..1.0) { "jitterRatio must be in 0..1" }
        require(maxRetryAfterMillis >= 0) { "maxRetryAfterMillis must be >= 0" }
    }

    /** Only idempotent GET requests are retried automatically. */
    fun maxAttemptsFor(request: HttpRequest): Int =
        if (request.method == HttpMethod.GET) maxAttempts else 1

    fun delayMillis(failedAttempt: Int, error: AppError, random: Random): Long {
        require(failedAttempt >= 1) { "failedAttempt must be >= 1" }
        val exponential = (baseDelayMillis.toDouble() * 2.0.pow(failedAttempt - 1))
            .coerceAtMost(maxDelayMillis.toDouble())
        val factor = 1.0 - jitterRatio + random.nextDouble() * (2.0 * jitterRatio)
        val backoff = (exponential * factor).toLong().coerceIn(0L, maxDelayMillis)
        val retryAfter = (error as? AppError.RateLimited)?.retryAfterSeconds
            ?.let { seconds -> (seconds.coerceAtLeast(0) * 1_000L).coerceAtMost(maxRetryAfterMillis) }
            ?: 0L
        return maxOf(backoff, retryAfter)
    }
}
