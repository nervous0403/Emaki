package com.emaki.core.network

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class ImageSourcePolicyTest {
    private val clock = FakeClock()
    private val logs = mutableListOf<String>()

    private fun policy(
        primary: ImageSource = ImageSource.EHGT,
        candidates: List<ImageSource> = listOf(ImageSource.HATH),
        threshold: Int = 2,
        cooldownMillis: Long = 60_000,
    ) = ImageSourcePolicy(
        primary = primary,
        candidates = candidates,
        failureThreshold = threshold,
        cooldownMillis = cooldownMillis,
        clock = clock,
        logSink = { logs += it },
    )

    @Test
    fun primarySwitchesToCandidateAfterThresholdAndRecoversAfterCooldown() {
        val policy = policy()
        assertEquals(ImageSource.EHGT, policy.activeSource())

        assertEquals(ImageSource.EHGT, policy.onFailure(ImageSource.EHGT))
        assertFalse(policy.isCoolingDown(ImageSource.EHGT))
        assertTrue(logs.any { it.contains("failure source=ehgt failures=1/2") })

        assertEquals(ImageSource.HATH, policy.onFailure(ImageSource.EHGT))
        assertTrue(policy.isCoolingDown(ImageSource.EHGT))
        assertEquals(ImageSource.HATH, policy.activeSource())
        assertTrue(logs.any { it.contains("cooldown source=ehgt") })
        assertTrue(logs.any { it.contains("switch from=ehgt to=hath reason=cooldown") })

        val snapshot = policy.snapshot()
        assertEquals(ImageSource.EHGT, snapshot.primary)
        assertEquals(listOf(ImageSource.HATH), snapshot.candidates)
        assertEquals(ImageSource.HATH, snapshot.active)
        val ehgtHealth = snapshot.health.first { it.source == ImageSource.EHGT }
        assertEquals(2, ehgtHealth.consecutiveFailures)
        assertEquals(clock.nowMillis + 60_000, ehgtHealth.unavailableUntilMillis)

        clock.advanceBy(60_000)
        assertFalse(policy.isCoolingDown(ImageSource.EHGT))
        assertEquals(ImageSource.EHGT, policy.activeSource())
        assertNull(policy.snapshot().health.first { it.source == ImageSource.EHGT }.unavailableUntilMillis)

        policy.onSuccess(ImageSource.EHGT)
        assertEquals(0, policy.snapshot().health.first { it.source == ImageSource.EHGT }.consecutiveFailures)
        assertTrue(logs.any { it.contains("recovered source=ehgt") })
    }

    @Test
    fun allSourcesCoolingDownPicksEarliestRecovery() {
        val policy = policy()
        policy.onFailure(ImageSource.EHGT)
        policy.onFailure(ImageSource.EHGT) // EHGT cooling until t0 + 60s

        clock.advanceBy(10_000)
        policy.onFailure(ImageSource.HATH)
        policy.onFailure(ImageSource.HATH) // HATH cooling until t0 + 70s

        assertEquals(ImageSource.EHGT, policy.activeSource())
        assertEquals(
            clock.nowMillis + 60_000,
            policy.snapshot().health.first { it.source == ImageSource.HATH }.unavailableUntilMillis,
        )

        clock.advanceBy(50_000) // t0 + 60s: EHGT available again, HATH still cooling
        assertEquals(ImageSource.EHGT, policy.activeSource())
        assertTrue(policy.isCoolingDown(ImageSource.HATH))
    }

    @Test
    fun candidateFailuresAreTrackedAndResetBySuccess() {
        val policy = policy()
        val next = policy.onFailure(ImageSource.HATH)
        assertEquals(ImageSource.EHGT, next)
        assertTrue(logs.any { it.contains("failure source=hath failures=1/2") })
        assertEquals(1, policy.snapshot().health.first { it.source == ImageSource.HATH }.consecutiveFailures)

        policy.onSuccess(ImageSource.HATH)
        assertEquals(0, policy.snapshot().health.first { it.source == ImageSource.HATH }.consecutiveFailures)
        assertTrue(logs.any { it.contains("recovered source=hath") })
    }

    @Test
    fun singleSourceNeverDeadlocksAndIgnoresUnknownSources() {
        val policy = policy(candidates = emptyList())
        assertEquals(ImageSource.EHGT, policy.onFailure(ImageSource.HATH))
        assertEquals(ImageSource.EHGT, policy.onFailure(ImageSource.EHGT))
        assertEquals(ImageSource.EHGT, policy.onFailure(ImageSource.EHGT))
        assertTrue(policy.isCoolingDown(ImageSource.EHGT))
        assertEquals(ImageSource.EHGT, policy.activeSource())
        assertFalse(logs.any { it.contains("switch") })
    }

    @Test
    fun buildRequestAlwaysCarriesRefererAndPreservesOtherHeaders() {
        val policy = policy()
        val request = policy.buildRequest(
            url = "https://ehgt.org/t/1.jpg",
            referer = "https://exhentai.org/g/1/token/",
            extraHeaders = mapOf("X-Trace" to "1", "referer" to "https://evil.example/"),
        )
        assertEquals(HttpMethod.GET, request.method)
        assertEquals("https://exhentai.org/g/1/token/", request.headers["Referer"])
        assertEquals("1", request.headers["X-Trace"])
        assertEquals(1, request.headers.keys.count { it.equals("Referer", ignoreCase = true) })
        assertThrows(IllegalArgumentException::class.java) {
            policy.buildRequest("https://ehgt.org/t/1.jpg", "   ")
        }
    }

    @Test
    fun sourceForHostMapsImageHosts() {
        assertEquals(ImageSource.EHGT, ImageSourcePolicy.sourceForHost("ehgt.org"))
        assertEquals(ImageSource.EHGT, ImageSourcePolicy.sourceForHost("gt2.ehgt.org"))
        assertEquals(ImageSource.HATH, ImageSourcePolicy.sourceForHost("abc.hath.network"))
        assertNull(ImageSourcePolicy.sourceForHost("e-hentai.org"))
        assertNull(ImageSourcePolicy.sourceForHost("not-ehgt.org"))
    }

    @Test
    fun rejectsInvalidConfiguration() {
        assertThrows(IllegalArgumentException::class.java) { ImageSourceConfig(failureThreshold = 0) }
        assertThrows(IllegalArgumentException::class.java) { ImageSourceConfig(cooldownMillis = -1) }
        assertThrows(IllegalArgumentException::class.java) {
            ImageSourcePolicy(ImageSource.EHGT, failureThreshold = 0)
        }
    }
}
