package com.emaki.data.support

import com.emaki.core.testing.FakeSettingsRepository
import com.emaki.data.FakeClock
import com.emaki.data.newCookieStore
import com.emaki.data.remote.SiteContentSource
import com.emaki.domain.network.DnsDiagnostics
import com.emaki.domain.settings.AdvancedSettings
import com.emaki.domain.settings.AppSettings
import com.emaki.domain.settings.HostsOverrideEntry
import com.emaki.domain.settings.ImageSourceChoice
import com.emaki.domain.settings.NetworkSettings
import com.emaki.domain.settings.ProxyMode
import com.emaki.domain.settings.SiteChoice
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

@OptIn(ExperimentalCoroutinesApi::class)
class SiteSettingsCoordinatorTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    private val clock = FakeClock()

    private fun newRuntime(): SiteNetworkRuntime {
        val cookieStore = newCookieStore(tempFolder, clock)
        return SiteNetworkRuntime(cookieStore = cookieStore, clock = clock)
    }

    @Test
    fun coordinatorAppliesPersistedSiteAndFollowsLaterUpdates() = runTest {
        val runtime = newRuntime()
        val settings = FakeSettingsRepository(
            AppSettings(network = AppSettings().network.copy(site = SiteChoice.EXHENTAI)),
        )
        val coordinator = SiteSettingsCoordinator(runtime, settings, backgroundScope)

        coordinator.start()
        runCurrent()

        assertEquals(com.emaki.core.network.Site.EXHENTAI, runtime.siteContext.site)
        assertEquals(com.emaki.core.network.SiteProfile.EXHENTAI, runtime.siteContext.profile)
        assertEquals("https://exhentai.org/", runtime.siteContext.baseUrl)
        assertEquals(SiteChoice.EXHENTAI, runtime.diagnostics.value.site)
        assertEquals("exhentai.org", runtime.diagnostics.value.siteHost)

        settings.updateNetwork { it.copy(site = SiteChoice.EHENTAI) }
        runCurrent()

        assertEquals(com.emaki.core.network.Site.EHENTAI, runtime.siteContext.site)
        assertEquals(com.emaki.core.network.SiteProfile.EHENTAI, runtime.siteContext.profile)
        assertEquals(SiteChoice.EHENTAI, runtime.diagnostics.value.site)
    }

    @Test
    fun contentSourceUrlsFollowSiteSwitchWithoutRebuildingTheSource() = runTest {
        val runtime = newRuntime()
        val source = SiteContentSource.from(runtime.siteContext)
        assertTrue(source.urlBuilder.home(0).startsWith("https://e-hentai.org/"))
        assertTrue(source.urlBuilder.popular(0).startsWith("https://e-hentai.org/popular"))

        runtime.siteContext.switchSite(com.emaki.core.network.Site.EXHENTAI)

        assertTrue(source.urlBuilder.home(0).startsWith("https://exhentai.org/"))
        assertTrue(source.urlBuilder.galleryDetail(1L, "tok").startsWith("https://exhentai.org/g/1/tok/"))
        assertEquals("https://api.e-hentai.org/api.php", source.apiUrl)
    }

    @Test
    fun coordinatorIgnoresDuplicateSiteEmissions() = runTest {
        val runtime = newRuntime()
        val settings = FakeSettingsRepository(
            AppSettings(network = AppSettings().network.copy(site = SiteChoice.EXHENTAI)),
        )
        val coordinator = SiteSettingsCoordinator(runtime, settings, backgroundScope)

        coordinator.start()
        runCurrent()
        settings.updateNetwork { it.copy(imageSource = ImageSourceChoice.HATH) }
        runCurrent()

        assertEquals(com.emaki.core.network.Site.EXHENTAI, runtime.siteContext.site)
        assertEquals(ImageSourceChoice.HATH, runtime.diagnostics.value.imageSource.primary)

        coordinator.stop()
        settings.updateNetwork { it.copy(site = SiteChoice.EHENTAI) }
        runCurrent()
        assertEquals(com.emaki.core.network.Site.EXHENTAI, runtime.siteContext.site)
    }

    @Test
    fun coordinatorAppliesNetworkAndAdvancedSettingsToLivePolicy() = runTest {
        val runtime = newRuntime()
        val settings = FakeSettingsRepository(
            AppSettings(
                network = NetworkSettings(
                    site = SiteChoice.EXHENTAI,
                    imageSource = ImageSourceChoice.HATH,
                    dohEnabled = true,
                    dohEndpoint = "https://dns.example/dns-query",
                    hostsOverrideEnabled = true,
                    hostsOverrides = listOf(
                        HostsOverrideEntry("e-hentai.org", listOf("203.0.113.10")),
                        HostsOverrideEntry("evil.example", listOf("203.0.113.11")),
                    ),
                    proxyMode = ProxyMode.MANUAL,
                    proxyHost = null,
                    proxyPort = null,
                ),
                advanced = AdvancedSettings(verboseNetworkLogging = true),
            ),
        )
        val coordinator = SiteSettingsCoordinator(runtime, settings, backgroundScope)
        val clientBefore = runtime.siteContext.httpClient

        coordinator.start()
        runCurrent()

        val diagnostics = runtime.diagnostics.value
        assertEquals(SiteChoice.EXHENTAI, diagnostics.site)
        assertEquals(ImageSourceChoice.HATH, diagnostics.imageSource.primary)
        assertEquals(ImageSourceChoice.HATH, diagnostics.imageSource.active)
        assertEquals(DnsDiagnostics(
            dohEnabled = true,
            endpoint = "https://dns.example/dns-query",
            endpointValid = true,
            dohHealthy = true,
            fallbackActive = false,
        ), diagnostics.dns)
        assertTrue(diagnostics.hosts.enabled)
        assertEquals(2, diagnostics.hosts.configuredCount)
        assertEquals(1, diagnostics.hosts.acceptedCount)
        assertEquals(1, diagnostics.hosts.rejected.size)
        assertEquals("evil.example", diagnostics.hosts.rejected.single().host)
        assertEquals(com.emaki.domain.network.HostsRejectReason.HOST_NOT_ALLOWED, diagnostics.hosts.rejected.single().reason)
        assertEquals(ProxyMode.MANUAL, diagnostics.proxy.mode)
        assertTrue(diagnostics.proxy.fallbackToSystem)
        assertTrue(diagnostics.verboseLogging)
        assertEquals(4, diagnostics.rateLimitMaxConcurrent)
        assertNotSame(clientBefore, runtime.siteContext.httpClient)

        val clientAfterFirstApply = runtime.siteContext.httpClient
        settings.updateNetwork { it.copy(dohEnabled = false) }
        runCurrent()
        assertNotSame(clientAfterFirstApply, runtime.siteContext.httpClient)
        assertFalse(runtime.diagnostics.value.dns.dohEnabled)
        assertTrue(runtime.diagnostics.value.verboseLogging)
    }
}
