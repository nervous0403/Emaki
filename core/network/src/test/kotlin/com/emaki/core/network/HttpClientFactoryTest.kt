package com.emaki.core.network

import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

@Suppress("DEPRECATION")
class HttpClientFactoryTest {
    @Test
    fun dohClientUsesDohProfileTimeoutsAndRedirectPolicy() {
        val config = NetworkConfig()
        val doh = HttpClientFactory(config).createDohClient()

        assertEquals(config.doh.timeouts.connectMillis.toInt(), doh.connectTimeoutMillis)
        assertEquals(config.doh.timeouts.readMillis.toInt(), doh.readTimeoutMillis)
        assertEquals(config.doh.timeouts.writeMillis.toInt(), doh.writeTimeoutMillis)
        assertEquals(config.doh.timeouts.callMillis.toInt(), doh.callTimeoutMillis)
        assertTrue(doh.followRedirects)
        assertTrue(doh.followSslRedirects)
        assertTrue(doh.retryOnConnectionFailure)
    }

    @Test
    fun imageProfileUsesImageHeaders() = runBlocking {
        val server = MockWebServer()
        server.start()
        try {
            server.enqueue(MockResponse().setBody("img"))
            val client = HttpClientFactory().createImageClient()
            val result = client.execute(HttpRequest.get(server.url("/img/1.jpg").toString()))
            assertTrue(result.isSuccess)
            val recorded = server.takeRequest(2, java.util.concurrent.TimeUnit.SECONDS)!!
            assertEquals("Emaki (Android)", recorded.getHeader("User-Agent"))
            assertTrue(recorded.getHeader("Accept")!!.contains("image/webp"))
            assertTrue(recorded.getHeader("Accept-Language") == null)
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun defaultsExposeSystemDnsAndRateLimiterState() {
        val factory = HttpClientFactory()
        val dnsStatus = factory.dns.status()
        assertEquals(DnsMode.SYSTEM, dnsStatus.mode)
        assertNull(dnsStatus.endpoint)
        assertTrue(dnsStatus.endpointValid)
        assertTrue(dnsStatus.dohHealthy)
        assertFalse(dnsStatus.fallbackActive)

        val rateLimit = factory.rateLimiter.snapshot()
        assertEquals(4, rateLimit.maxConcurrentPerHost)
        assertTrue(rateLimit.activeHosts.isEmpty())
        assertTrue(rateLimit.coolingHosts.isEmpty())
    }

    @Test
    fun dohModeExposesEndpointValidationAndFallbackStatus() {
        val factory = HttpClientFactory(
            NetworkConfig(
                dnsPolicy = DnsPolicy(mode = DnsMode.DOH, dohEndpoint = "http://insecure.example/dns-query"),
            ),
        )
        val status = factory.dns.status()
        assertEquals(DnsMode.DOH, status.mode)
        assertEquals("http://insecure.example/dns-query", status.endpoint)
        assertFalse(status.endpointValid)
        assertFalse(status.dohHealthy)
        assertTrue(status.fallbackActive)
    }

    @Test
    fun rejectsInvalidConfiguration() {
        assertThrows(IllegalArgumentException::class.java) { HttpTimeouts(0, 1, 1, 1) }
        assertThrows(IllegalArgumentException::class.java) { HttpTimeouts(1, 0, 1, 1) }
        assertThrows(IllegalArgumentException::class.java) { HttpTimeouts(1, 1, 0, 1) }
        assertThrows(IllegalArgumentException::class.java) { HttpTimeouts(1, 1, 1, 0) }
        assertThrows(IllegalArgumentException::class.java) {
            HttpClientProfile(HttpTimeouts(1, 1, 1, 1), true, true, true, maxIdleConnections = 0, keepAliveMinutes = 1)
        }
        assertThrows(IllegalArgumentException::class.java) {
            HttpClientProfile(HttpTimeouts(1, 1, 1, 1), true, true, true, maxIdleConnections = 1, keepAliveMinutes = 0)
        }
        assertThrows(IllegalArgumentException::class.java) { NetworkConfig(diagnosticCapacity = 0) }
    }

    @Test
    fun rejectsInvalidManualProxyConfiguration() {
        assertThrows(IllegalArgumentException::class.java) { ProxyConfig.Manual(" ", 8080) }
        assertThrows(IllegalArgumentException::class.java) { ProxyConfig.Manual("127.0.0.1", 0) }
        assertThrows(IllegalArgumentException::class.java) { ProxyConfig.Manual("127.0.0.1", 65_536) }
    }

    @Test
    fun manualProxyRoutesRequestsThroughConfiguredProxy() = runBlocking {
        val proxyServer = MockWebServer()
        proxyServer.start()
        try {
            proxyServer.enqueue(MockResponse().setBody("via-proxy"))
            val client = HttpClientFactory(
                NetworkConfig(proxy = ProxyConfig.Manual(proxyServer.hostName, proxyServer.port)),
            ).createSiteClient()
            val result = client.execute(HttpRequest.get("http://example.invalid/g/1?token=abc"))
            assertTrue(result.isSuccess)
            val recorded = proxyServer.takeRequest(2, java.util.concurrent.TimeUnit.SECONDS)!!
            assertTrue(recorded.requestLine.contains("http://example.invalid/g/1?token=abc"))
            assertEquals("example.invalid", recorded.getHeader("Host"))
        } finally {
            proxyServer.shutdown()
        }
    }

    @Test
    fun builtInHostsPolicyBuildsSiteAndDoHClients() {
        val config = NetworkConfig(dnsPolicy = DnsPolicy(builtInHostsEnabled = true))
        val factory = HttpClientFactory(config)
        assertNotNull(factory.createSiteClient())
        assertNotNull(factory.createImageClient())
        assertNotNull(factory.createDohClient())
        assertNotNull(
            HttpClientFactory(
                NetworkConfig(
                    dnsPolicy = DnsPolicy(builtInHostsEnabled = true),
                    proxy = ProxyConfig.Manual("127.0.0.1", 7890),
                ),
            ).createSiteClient(),
        )
    }

    @Test
    fun directProxyReachesLocalServerWithoutSystemProxy() = runBlocking {
        val server = MockWebServer()
        server.start()
        try {
            server.enqueue(MockResponse().setBody("direct"))
            val client = HttpClientFactory(NetworkConfig(proxy = ProxyConfig.Direct)).createSiteClient()
            val result = client.execute(HttpRequest.get(server.url("/direct").toString()))
            assertTrue(result.isSuccess)
            assertEquals("/direct", server.takeRequest(2, java.util.concurrent.TimeUnit.SECONDS)!!.path)
        } finally {
            server.shutdown()
        }
    }
}
