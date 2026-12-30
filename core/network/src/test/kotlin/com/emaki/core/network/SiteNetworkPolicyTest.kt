package com.emaki.core.network

import com.emaki.core.common.result.AppResult
import kotlinx.coroutines.runBlocking
import okhttp3.Dns
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.net.InetAddress
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit

@Suppress("DEPRECATION")
class SiteNetworkPolicyTest {
    @get:Rule
    val server = MockWebServer()

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val clock = FakeClock()
    private val cipher = JvmAesGcmCipher()
    private val cookiePolicy = mockFriendlyPolicy()
    private val logs = mutableListOf<String>()

    private fun store() = CookieStore(File(tempFolder.root, "cookies.bin"), cipher, clock, cookiePolicy)

    private fun factory(
        store: CookieStore,
        retry: RetryPolicy = RetryPolicy(maxAttempts = 1),
    ) = HttpClientFactory(
        config = NetworkConfig(
            site = NetworkConfig().site.copy(
                timeouts = HttpTimeouts(
                    connectMillis = 1_000,
                    readMillis = 2_000,
                    writeMillis = 1_000,
                    callMillis = 5_000,
                ),
            ),
            retry = retry,
        ),
        clock = clock,
        logSink = NetworkLogSink { logs += it },
        delayBeforeRetry = { },
        cookieJar = store,
    )

    @Test
    fun imageRequestsCarryCookieAndReferer() = runBlocking {
        val host = server.url("/").host
        val cookieStore = store()
        cookieStore.save(
            testCookie(
                "ipb_member_id",
                "42",
                domain = host,
                hostOnly = true,
                expiresAt = clock.nowMillis + 60_000,
            ),
        )
        val clientFactory = factory(cookieStore)
        val sitePolicy = clientFactory.createSiteNetworkPolicy(SiteProfile.of(Site.EXHENTAI))

        server.enqueue(MockResponse().setBody("image-bytes"))
        val result = clientFactory.createImageClient()
            .execute(sitePolicy.imageRequest(server.url("/img/1.jpg").toString()))
        assertTrue(result is AppResult.Success)

        val recorded = server.takeRequest(2, TimeUnit.SECONDS)!!
        assertEquals("https://exhentai.org/", recorded.getHeader("Referer"))
        assertEquals("ipb_member_id=42", recorded.getHeader("Cookie"))
        assertEquals("/img/1.jpg", recorded.path)
    }

    @Test
    fun networkProfileReflectsSiteSwitchAndDefaults() {
        val cookieStore = store()
        val clientFactory = factory(cookieStore)
        val exPolicy = clientFactory.createSiteNetworkPolicy(SiteProfile.of(Site.EXHENTAI))
        val ePolicy = clientFactory.createSiteNetworkPolicy(SiteProfile.of(Site.EHENTAI))

        val exProfile = exPolicy.networkProfile()
        assertEquals(Site.EXHENTAI, exProfile.site)
        assertEquals("exhentai.org", exProfile.siteHost)
        assertEquals(ImageSource.EHGT, exProfile.imageSource.primary)
        assertEquals(ImageSource.EHGT, exProfile.imageSource.active)
        assertEquals(DnsMode.SYSTEM, exProfile.dns.mode)
        assertTrue(exProfile.dns.endpointValid)
        assertTrue(exProfile.dns.dohHealthy)
        assertFalse(exProfile.dns.fallbackActive)
        assertEquals(4, exProfile.rateLimit.maxConcurrentPerHost)
        assertTrue(exProfile.rateLimit.activeHosts.isEmpty())
        assertTrue(exProfile.rateLimit.coolingHosts.isEmpty())
        assertTrue(exProfile.recentFailures.isEmpty())
        assertFalse(exProfile.verboseLogging)

        val eProfile = ePolicy.networkProfile()
        assertEquals(Site.EHENTAI, eProfile.site)
        assertEquals("e-hentai.org", eProfile.siteHost)
    }

    @Test
    fun imageSourceSwitchIsVisibleInNetworkProfileAndLogs() {
        val clientFactory = factory(store())
        val sitePolicy = clientFactory.createSiteNetworkPolicy(
            profile = SiteProfile.of(Site.EHENTAI),
            imageConfig = ImageSourceConfig(failureThreshold = 1, cooldownMillis = 30_000),
        )

        assertEquals(ImageSource.HATH, sitePolicy.imageSources.onFailure(ImageSource.EHGT))
        val snapshot = sitePolicy.networkProfile()
        assertEquals(ImageSource.HATH, snapshot.imageSource.active)
        val ehgt = snapshot.imageSource.health.first { it.source == ImageSource.EHGT }
        assertEquals(1, ehgt.consecutiveFailures)
        assertEquals(clock.nowMillis + 30_000, ehgt.unavailableUntilMillis)
        assertTrue(logs.any { it.contains("switch from=ehgt to=hath reason=cooldown") })
        assertTrue(logs.any { it.contains("cooldown source=ehgt") })
    }

    @Test
    fun imageSourcePreferenceOverridesProfileDefaultAsPrimary() {
        val sitePolicy = factory(store()).createSiteNetworkPolicy(
            profile = SiteProfile.of(Site.EHENTAI),
            imageConfig = ImageSourceConfig(primary = ImageSource.HATH, failureThreshold = 1),
        )

        val snapshot = sitePolicy.networkProfile().imageSource
        assertEquals(ImageSource.HATH, snapshot.primary)
        assertEquals(ImageSource.HATH, snapshot.active)
        assertEquals(listOf(ImageSource.EHGT), snapshot.candidates)
        assertEquals(ImageSource.EHGT, sitePolicy.imageSources.onFailure(ImageSource.HATH))
    }

    @Test
    fun networkProfileContainsNoCookiesOrTokens() = runBlocking {
        val host = server.url("/").host
        val cookieStore = store()
        cookieStore.save(
            testCookie(
                "ipb_member_id",
                "secret-cookie-value",
                domain = host,
                hostOnly = true,
                expiresAt = clock.nowMillis + 60_000,
            ),
        )
        val clientFactory = factory(cookieStore)
        server.enqueue(MockResponse().setResponseCode(500).setBody("boom"))
        val url = server.url("/g/123/secret-path-token?token=super-secret-token&ipb_member_id=secret-query-value")
        val result = clientFactory.createSiteClient().execute(HttpRequest.get(url.toString()))
        assertTrue(result is AppResult.Failure)

        val dns = PolicyDns(
            policy = DnsPolicy(mode = DnsMode.DOH, dohEndpoint = "https://dns.example/dns-query"),
            dohDns = Dns { throw UnknownHostException("doh down") },
            systemDns = Dns { listOf(InetAddress.getByName("127.0.0.1")) },
            clock = clock,
        )
        assertEquals(1, dns.lookup("exhentai.org").size)

        val sitePolicy = SiteNetworkPolicy(
            profile = SiteProfile.of(Site.EXHENTAI),
            imageSources = ImageSourcePolicy(ImageSource.EHGT, clock = clock),
            dns = dns,
            rateLimiter = clientFactory.rateLimiter,
            requestDiagnostics = clientFactory.diagnostics,
            verboseLogging = true,
        )

        val profile = sitePolicy.networkProfile()
        assertEquals(1, profile.recentFailures.size)
        val failure = profile.recentFailures.single()
        assertEquals("Http", failure.errorType)
        assertEquals(500, failure.statusCode)
        assertEquals(host, failure.host)
        assertTrue(profile.dns.endpointValid)
        assertFalse(profile.dns.dohHealthy)
        assertTrue(profile.dns.fallbackActive)
        assertEquals(1, profile.dns.consecutiveFailures)
        assertEquals("exhentai.org", profile.dns.lastFailureHost)
        assertEquals(1, profile.rateLimit.coolingHosts.size)
        assertTrue(profile.verboseLogging)

        val text = profile.toString()
        assertFalse(text.contains("secret-cookie-value"))
        assertFalse(text.contains("secret-path-token"))
        assertFalse(text.contains("super-secret-token"))
        assertFalse(text.contains("secret-query-value"))
        assertFalse(text.contains("ipb_member_id"))
        assertFalse(text.contains("token=", ignoreCase = true))
        assertFalse(text.contains("cookie", ignoreCase = true))
    }
}
