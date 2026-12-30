package com.emaki.data.support

import com.emaki.core.common.connectivity.ConnectivityChecker
import com.emaki.core.common.result.AppError
import com.emaki.core.common.result.AppResult
import com.emaki.core.network.HttpRequest
import com.emaki.data.FakeClock
import com.emaki.data.newCookieStore
import com.emaki.data.repository.NetworkDiagnosticsRepositoryImpl
import com.emaki.domain.network.NetworkDiagnostics
import com.emaki.domain.settings.AdvancedSettings
import com.emaki.domain.settings.HostsOverrideEntry
import com.emaki.domain.settings.ImageSourceChoice
import com.emaki.domain.settings.NetworkSettings
import com.emaki.domain.settings.ProxyMode
import com.emaki.domain.settings.SiteChoice
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

@Suppress("DEPRECATION")
class SiteNetworkRuntimeTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    @get:Rule
    val server = MockWebServer()

    private val clock = FakeClock()

    @Test
    fun applyMapsAllNetworkSettingsIntoDiagnosticsAndSwapsClients() {
        val cookieStore = newCookieStore(tempFolder, clock)
        val runtime = SiteNetworkRuntime(cookieStore = cookieStore, clock = clock)
        val initialClient = runtime.siteContext.httpClient

        runtime.apply(
            network = NetworkSettings(
                site = SiteChoice.EXHENTAI,
                imageSource = ImageSourceChoice.HATH,
                dohEnabled = true,
                dohEndpoint = "https://user:pass@dns.example/dns-query",
                hostsOverrideEnabled = true,
                hostsOverrides = listOf(
                    HostsOverrideEntry("e-hentai.org", listOf("203.0.113.10")),
                    HostsOverrideEntry("e-hentai.org", listOf("not-an-ip")),
                ),
                proxyMode = ProxyMode.MANUAL,
                proxyHost = "127.0.0.1",
                proxyPort = 7890,
            ),
            advanced = AdvancedSettings(verboseNetworkLogging = true),
        )

        val diagnostics = runtime.diagnostics.value
        assertEquals(SiteChoice.EXHENTAI, diagnostics.site)
        assertEquals("exhentai.org", diagnostics.siteHost)
        assertEquals(ImageSourceChoice.HATH, diagnostics.imageSource.primary)
        assertEquals(ImageSourceChoice.HATH, diagnostics.imageSource.active)
        assertEquals(2, diagnostics.imageSource.health.size)
        assertTrue(diagnostics.dns.dohEnabled)
        assertEquals("https://user:pass@dns.example/dns-query", diagnostics.dns.endpoint)
        assertFalse(diagnostics.dns.endpointValid)
        assertTrue(diagnostics.dns.fallbackActive)
        assertEquals(2, diagnostics.hosts.configuredCount)
        assertEquals(1, diagnostics.hosts.acceptedCount)
        assertEquals(1, diagnostics.hosts.rejected.size)
        assertEquals(com.emaki.domain.network.HostsRejectReason.INVALID_ADDRESS, diagnostics.hosts.rejected.single().reason)
        assertEquals(ProxyMode.MANUAL, diagnostics.proxy.mode)
        assertEquals("127.0.0.1", diagnostics.proxy.host)
        assertEquals(7890, diagnostics.proxy.port)
        assertFalse(diagnostics.proxy.fallbackToSystem)
        assertTrue(diagnostics.verboseLogging)
        assertNotSame(initialClient, runtime.siteContext.httpClient)
        assertEquals("exhentai", runtime.snapshot().site.id)

        runtime.apply(
            network = NetworkSettings(proxyMode = ProxyMode.MANUAL),
            advanced = AdvancedSettings(),
        )
        assertTrue(runtime.diagnostics.value.proxy.fallbackToSystem)
        assertEquals(SiteChoice.EHENTAI, runtime.diagnostics.value.site)
        assertEquals(ImageSourceChoice.EHGT, runtime.diagnostics.value.imageSource.primary)
        assertFalse(runtime.diagnostics.value.verboseLogging)
    }

    @Test
    fun appliedManualProxyRoutesSubsequentRequestsThroughNewProxyClient() = runBlocking {
        val cookieStore = newCookieStore(tempFolder, clock)
        val runtime = SiteNetworkRuntime(cookieStore = cookieStore, clock = clock)
        server.enqueue(MockResponse().setBody("via-new-proxy"))

        runtime.apply(
            network = NetworkSettings(
                proxyMode = ProxyMode.MANUAL,
                proxyHost = server.hostName,
                proxyPort = server.port,
            ),
            advanced = AdvancedSettings(),
        )
        val result = runtime.siteContext.httpClient.execute(HttpRequest.get("http://example.invalid/g/1"))

        assertTrue(result is AppResult.Success)
        val recorded = server.takeRequest(2, java.util.concurrent.TimeUnit.SECONDS)!!
        assertTrue(recorded.requestLine.contains("http://example.invalid/g/1"))
        assertEquals("example.invalid", recorded.getHeader("Host"))
    }

    @Test
    fun refreshPicksUpFailuresAndDiagnosticsNeverLeakTokensOrCookies() = runBlocking {
        val cookieStore = newCookieStore(tempFolder, clock)
        cookieStore.saveIdentityCookies("secret-member", "secret-pass", "secret-igneous")
        val runtime = SiteNetworkRuntime(
            cookieStore = cookieStore,
            connectivity = ConnectivityChecker { true },
            clock = clock,
        )
        val repository = NetworkDiagnosticsRepositoryImpl(runtime)
        assertTrue(repository.diagnostics.first().recentFailures.isEmpty())

        server.enqueue(MockResponse().setResponseCode(404).setBody("missing"))
        val result = runtime.siteContext.httpClient.execute(
            HttpRequest.get(
                server.url("/g/1/token-abc123?ipb_member_id=secret-member&ipb_pass_hash=secret-pass").toString(),
            ),
        )
        assertTrue(result is AppResult.Failure)
        assertEquals(AppError.Http(404), (result as AppResult.Failure).error)

        repository.refresh()

        val diagnostics: NetworkDiagnostics = repository.diagnostics.first()
        val failure = diagnostics.recentFailures.single()
        assertEquals(server.url("/").host, failure.host)
        assertEquals("GET", failure.method)
        assertEquals(404, failure.statusCode)
        assertEquals("Http", failure.errorType)
        val rendered = diagnostics.toString() + runtime.snapshot().toString()
        assertTrue(rendered.contains(server.url("/").host))
        assertFalse(rendered.contains("secret-member"))
        assertFalse(rendered.contains("secret-pass"))
        assertFalse(rendered.contains("secret-igneous"))
        assertFalse(rendered.contains("token-abc123"))
        assertFalse(rendered.contains("ipb_member_id"))
    }
}
