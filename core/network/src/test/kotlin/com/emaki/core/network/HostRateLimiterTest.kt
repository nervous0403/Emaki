package com.emaki.core.network

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

class HostRateLimiterTest {
    private val clock = FakeClock()
    private val logs = mutableListOf<String>()

    @Test
    fun limitsConcurrentPermitsPerHost() = runBlocking {
        val limiter = HostRateLimiter(RateLimitConfig(maxConcurrentPerHost = 2), clock = clock)
        val active = AtomicInteger(0)
        val maxActive = AtomicInteger(0)
        val gate = CompletableDeferred<Unit>()
        val jobs = List(4) {
            launch(Dispatchers.Default) {
                limiter.withPermit("a.example") {
                    val now = active.incrementAndGet()
                    maxActive.updateAndGet { maxOf(it, now) }
                    gate.await()
                    active.decrementAndGet()
                }
            }
        }

        withTimeout(5_000) { while (active.get() < 2) delay(10) }
        delay(50)
        assertEquals(2, active.get())
        assertEquals(2, maxActive.get())
        assertEquals(mapOf("a.example" to 2), limiter.snapshot().activeHosts)

        gate.complete(Unit)
        withTimeout(5_000) { jobs.forEach { it.join() } }
        assertTrue(limiter.snapshot().activeHosts.isEmpty())
        assertEquals(0, active.get())
    }

    @Test
    fun differentHostsDoNotBlockEachOther() = runBlocking {
        val limiter = HostRateLimiter(RateLimitConfig(maxConcurrentPerHost = 1), clock = clock)
        val gate = CompletableDeferred<Unit>()
        val enteredHostA = CompletableDeferred<Unit>()
        val jobA = launch(Dispatchers.Default) {
            limiter.withPermit("a.example") {
                enteredHostA.complete(Unit)
                gate.await()
            }
        }
        withTimeout(5_000) { enteredHostA.await() }

        val hostBResult = withTimeout(1_000) { limiter.withPermit("b.example") { "b-ok" } }
        assertEquals("b-ok", hostBResult)

        gate.complete(Unit)
        jobA.join()
    }

    @Test
    fun cooldownWaitIsBoundedAndRecorded() = runBlocking {
        val sleeps = mutableListOf<Long>()
        val limiter = HostRateLimiter(
            config = RateLimitConfig(
                maxConcurrentPerHost = 1,
                failureBackoffBaseMillis = 100,
                failureBackoffMaxMillis = 5_000,
                maxCooldownWaitMillis = 1_000,
            ),
            clock = clock,
            sleeper = { millis ->
                sleeps += millis
                clock.advanceBy(millis)
            },
            logSink = { logs += it },
        )

        limiter.recordFailure("h.example", retryAfterSeconds = 3)
        assertEquals(3_000L, limiter.snapshot().coolingHosts["h.example"])

        assertEquals("ok", limiter.withPermit("h.example") { "ok" })
        assertEquals(listOf(1_000L), sleeps)
        assertTrue(logs.any { it.contains("cappedWait=1000") })
        // 2s of cooldown remains after the capped wait.
        assertEquals(2_000L, limiter.snapshot().coolingHosts["h.example"])
        limiter.recordSuccess("h.example")
        assertTrue(limiter.snapshot().coolingHosts.isEmpty())
        assertTrue(logs.any { it.contains("recovered") })

        limiter.recordFailure("short.example", retryAfterSeconds = 0)
        assertEquals(100L, limiter.snapshot().coolingHosts["short.example"])
        assertEquals("ok", limiter.withPermit("short.example") { "ok" })
        assertEquals(listOf(1_000L, 100L), sleeps)
        assertTrue(logs.any { it.contains("waiting=100ms") })
    }

    @Test
    fun backoffGrowsExponentiallyCapsAndResetsOnSuccess() {
        val limiter = HostRateLimiter(
            config = RateLimitConfig(
                maxConcurrentPerHost = 1,
                failureBackoffBaseMillis = 100,
                failureBackoffMaxMillis = 500,
            ),
            clock = clock,
        )
        limiter.recordFailure("h.example")
        assertEquals(100L, limiter.snapshot().coolingHosts["h.example"])
        limiter.recordFailure("h.example")
        assertEquals(200L, limiter.snapshot().coolingHosts["h.example"])
        limiter.recordFailure("h.example")
        assertEquals(400L, limiter.snapshot().coolingHosts["h.example"])
        limiter.recordFailure("h.example")
        assertEquals(500L, limiter.snapshot().coolingHosts["h.example"])

        limiter.recordSuccess("h.example")
        assertTrue(limiter.snapshot().coolingHosts.isEmpty())
        limiter.recordFailure("h.example")
        assertEquals(100L, limiter.snapshot().coolingHosts["h.example"])
    }

    @Test
    fun retryAfterOverridesBackoffAndIsCapped() {
        val limiter = HostRateLimiter(
            config = RateLimitConfig(
                maxConcurrentPerHost = 1,
                failureBackoffBaseMillis = 100,
                failureBackoffMaxMillis = 1_000,
            ),
            clock = clock,
        )
        limiter.recordFailure("capped.example", retryAfterSeconds = 5)
        assertEquals(1_000L, limiter.snapshot().coolingHosts["capped.example"])
        limiter.recordFailure("short.example", retryAfterSeconds = 0)
        assertEquals(100L, limiter.snapshot().coolingHosts["short.example"])
    }

    @Test
    fun rejectsInvalidConfiguration() {
        assertThrows(IllegalArgumentException::class.java) { RateLimitConfig(maxConcurrentPerHost = 0) }
        assertThrows(IllegalArgumentException::class.java) { RateLimitConfig(failureBackoffBaseMillis = -1) }
        assertThrows(IllegalArgumentException::class.java) { RateLimitConfig(failureBackoffMaxMillis = -1) }
        assertThrows(IllegalArgumentException::class.java) { RateLimitConfig(maxCooldownWaitMillis = -1) }
    }
}
