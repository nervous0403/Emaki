package com.emaki.core.network

import com.emaki.core.common.time.Clock
import com.emaki.core.common.time.SystemClock
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Semaphore
import kotlin.math.pow

data class RateLimitConfig(
    val maxConcurrentPerHost: Int = 4,
    val failureBackoffBaseMillis: Long = 500,
    val failureBackoffMaxMillis: Long = 30_000,
    val maxCooldownWaitMillis: Long = 5_000,
) {
    init {
        require(maxConcurrentPerHost >= 1) { "maxConcurrentPerHost must be >= 1" }
        require(failureBackoffBaseMillis >= 0) { "failureBackoffBaseMillis must be >= 0" }
        require(failureBackoffMaxMillis >= 0) { "failureBackoffMaxMillis must be >= 0" }
        require(maxCooldownWaitMillis >= 0) { "maxCooldownWaitMillis must be >= 0" }
    }
}

data class RateLimitSnapshot(
    val maxConcurrentPerHost: Int,
    val activeHosts: Map<String, Int>,
    val coolingHosts: Map<String, Long>,
)

/**
 * Per-host concurrency gate and failure backoff. The limiter never retries by
 * itself (retry counts stay bounded by [RetryPolicy]); it only bounds parallel
 * requests per host and delays requests after failures/Retry-After.
 */
class HostRateLimiter(
    private val config: RateLimitConfig = RateLimitConfig(),
    private val clock: Clock = SystemClock,
    private val sleeper: suspend (Long) -> Unit = { millis -> delay(millis) },
    private val logSink: (String) -> Unit = {},
) {
    private class HostState(
        val permits: Semaphore,
        var active: Int = 0,
        var consecutiveFailures: Int = 0,
        var cooldownUntilMillis: Long = 0L,
    )

    private val lock = Any()
    private val hosts = HashMap<String, HostState>()

    private fun stateLocked(host: String): HostState = hosts.getOrPut(host) {
        HostState(Semaphore(config.maxConcurrentPerHost))
    }

    suspend fun <T> withPermit(host: String, block: suspend () -> T): T {
        awaitCooldown(host)
        val state = synchronized(lock) { stateLocked(host) }
        state.permits.acquire()
        synchronized(lock) { state.active++ }
        try {
            return block()
        } finally {
            synchronized(lock) { state.active-- }
            state.permits.release()
        }
    }

    private suspend fun awaitCooldown(host: String) {
        val now = clock.nowEpochMillis()
        val remaining = synchronized(lock) { (hosts[host]?.cooldownUntilMillis ?: 0L) - now }
        if (remaining <= 0L) return
        val wait = remaining.coerceAtMost(config.maxCooldownWaitMillis)
        if (wait < remaining) {
            logSink("[rate-limit] host=$host cooldown=$remaining ms cappedWait=$wait ms")
        } else {
            logSink("[rate-limit] host=$host waiting=${wait}ms for backoff")
        }
        sleeper(wait)
    }

    fun recordFailure(host: String, retryAfterSeconds: Long? = null) {
        val now = clock.nowEpochMillis()
        synchronized(lock) {
            val state = stateLocked(host)
            state.consecutiveFailures++
            val exponential = (
                config.failureBackoffBaseMillis.toDouble() *
                    2.0.pow((state.consecutiveFailures - 1).coerceAtMost(30))
                ).toLong().coerceAtMost(config.failureBackoffMaxMillis)
            val retryAfter = retryAfterSeconds
                ?.let { (it.coerceAtLeast(0) * 1_000L).coerceAtMost(config.failureBackoffMaxMillis) }
                ?: 0L
            val backoff = maxOf(exponential, retryAfter)
            state.cooldownUntilMillis = now + backoff
            logSink("[rate-limit] host=$host failures=${state.consecutiveFailures} backoffMs=$backoff")
        }
    }

    fun recordSuccess(host: String) {
        synchronized(lock) {
            val state = hosts[host] ?: return
            val hadState = state.consecutiveFailures > 0 || state.cooldownUntilMillis > 0L
            state.consecutiveFailures = 0
            state.cooldownUntilMillis = 0L
            if (hadState) logSink("[rate-limit] host=$host recovered")
        }
    }

    fun snapshot(): RateLimitSnapshot {
        val now = clock.nowEpochMillis()
        synchronized(lock) {
            val active = hosts.mapNotNull { (host, state) ->
                if (state.active > 0) host to state.active else null
            }.toMap()
            val cooling = hosts.mapNotNull { (host, state) ->
                val remaining = state.cooldownUntilMillis - now
                if (remaining > 0L) host to remaining else null
            }.toMap()
            return RateLimitSnapshot(
                maxConcurrentPerHost = config.maxConcurrentPerHost,
                activeHosts = active,
                coolingHosts = cooling,
            )
        }
    }
}
