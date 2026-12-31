package com.emaki.domain.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class AppSettingsTest {
    @Test
    fun defaultsMatchPrototypeAndSpec() {
        val defaults = AppSettings()

        assertEquals(ThemeMode.SYSTEM, defaults.appearance.themeMode)
        assertEquals(AppLanguage.SYSTEM, defaults.appearance.language)
        assertEquals(TagDisplayMode.ENGLISH, defaults.appearance.tagDisplayMode)

        assertEquals(PageTurningMode.DOUBLE_PAGE, defaults.reading.pageTurningMode)
        assertEquals(PageScaleMode.FIT_WIDTH, defaults.reading.scaleMode)
        assertEquals(PageTurnAnimation.DEFAULT, defaults.reading.pageTurnAnimation)
        assertEquals(ReadingDirection.RIGHT_TO_LEFT, defaults.reading.direction)
        assertEquals(60, defaults.reading.brightnessPercent)
        assertTrue(defaults.reading.keepScreenOn)
        assertTrue(defaults.reading.showStatusBar)
        assertFalse(defaults.reading.volumeKeysTurnPage)
        assertTrue(defaults.reading.preloadNextPage)
        assertEquals(256, defaults.reading.cacheLimitMb)
        assertFalse(defaults.reading.autoTurnEnabled)
        assertEquals(ReadingSettings.DEFAULT_AUTO_TURN_INTERVAL_SECONDS, defaults.reading.autoTurnIntervalSeconds)

        assertEquals(3, defaults.download.concurrentTasks)
        assertNull(defaults.download.storageLocation)
        assertEquals(DownloadNamingRule.GID_AND_TITLE, defaults.download.namingRule)
        assertEquals(1L, defaults.download.defaultLabelId)

        assertEquals(SiteChoice.EHENTAI, defaults.network.site)
        assertEquals(ImageSourceChoice.EHGT, defaults.network.imageSource)
        assertFalse(defaults.network.dohEnabled)
        assertEquals("https://cloudflare-dns.com/dns-query", defaults.network.dohEndpoint)
        assertFalse(defaults.network.hostsOverrideEnabled)
        assertTrue(defaults.network.builtInHostsEnabled)
        assertEquals(ProxyMode.SYSTEM, defaults.network.proxyMode)
        assertNull(defaults.network.proxyHost)
        assertNull(defaults.network.proxyPort)

        assertEquals(0, defaults.onboarding.consentVersion)
        assertTrue(defaults.onboarding.consentVersion < OnboardingSettings.CURRENT_CONSENT_VERSION)
        assertFalse(defaults.onboarding.securityLockEnabled)
        assertFalse(defaults.onboarding.telemetryEnabled)
        assertFalse(defaults.onboarding.readerGuideSeen)

        assertFalse(defaults.advanced.verboseNetworkLogging)
    }

    @Test
    fun readingDefaultsDependOnDeviceFormFactor() {
        val phone = ReadingDefaults.forDevice(wideScreen = false)
        assertEquals(PageTurningMode.HORIZONTAL, phone.pageTurningMode)
        assertEquals(PageScaleMode.FIT_WIDTH, phone.scaleMode)
        assertEquals(PageTurnAnimation.DEFAULT, phone.pageTurnAnimation)

        val wide = ReadingDefaults.forDevice(wideScreen = true)
        assertEquals(PageTurningMode.DOUBLE_PAGE, wide.pageTurningMode)
        assertEquals(PageScaleMode.FIT_HEIGHT, wide.scaleMode)

        assertFalse(ReadingDefaults.isWideScreen(smallestScreenWidthDp = 390, screenWidthDp = 390))
        assertTrue(ReadingDefaults.isWideScreen(smallestScreenWidthDp = 600, screenWidthDp = 600))
        assertTrue(ReadingDefaults.isWideScreen(smallestScreenWidthDp = 390, screenWidthDp = 844))
    }

    @Test
    fun downloadNamingRuleIncludesIdOnlyTemplate() {
        assertEquals("{gid}", DownloadNamingRule.GID_ONLY.template)
    }

    @Test
    fun readingBrightnessAcceptsRangeAndRejectsOutOfRange() {
        assertEquals(0, ReadingSettings(brightnessPercent = 0).brightnessPercent)
        assertEquals(100, ReadingSettings(brightnessPercent = 100).brightnessPercent)
        assertThrows(IllegalArgumentException::class.java) { ReadingSettings(brightnessPercent = -1) }
        assertThrows(IllegalArgumentException::class.java) { ReadingSettings(brightnessPercent = 101) }
    }

    @Test
    fun readingAutoTurnIntervalAcceptsRangeRejectsOutOfRangeAndMapsSliderFractions() {
        assertEquals(2, ReadingSettings(autoTurnIntervalSeconds = 2).autoTurnIntervalSeconds)
        assertEquals(60, ReadingSettings(autoTurnIntervalSeconds = 60).autoTurnIntervalSeconds)
        assertThrows(IllegalArgumentException::class.java) { ReadingSettings(autoTurnIntervalSeconds = 1) }
        assertThrows(IllegalArgumentException::class.java) { ReadingSettings(autoTurnIntervalSeconds = 61) }
        assertEquals(0f, ReadingSettings.autoTurnIntervalFraction(2))
        assertEquals(1f, ReadingSettings.autoTurnIntervalFraction(60))
        assertEquals(2, ReadingSettings.autoTurnSecondsForFraction(0f))
        assertEquals(60, ReadingSettings.autoTurnSecondsForFraction(1f))
        assertEquals(31, ReadingSettings.autoTurnSecondsForFraction(0.5f))
        assertEquals(2, ReadingSettings.autoTurnSecondsForFraction(-1f))
        assertEquals(60, ReadingSettings.autoTurnSecondsForFraction(2f))
    }

    @Test
    fun readingCacheLimitAcceptsRangeAndRejectsOutOfRange() {
        assertEquals(64, ReadingSettings(cacheLimitMb = 64).cacheLimitMb)
        assertEquals(1024, ReadingSettings(cacheLimitMb = 1024).cacheLimitMb)
        assertThrows(IllegalArgumentException::class.java) { ReadingSettings(cacheLimitMb = 63) }
        assertThrows(IllegalArgumentException::class.java) { ReadingSettings(cacheLimitMb = 1025) }
        assertTrue(ReadingSettings.CACHE_LIMIT_OPTIONS.all { it in ReadingSettings.CACHE_LIMIT_RANGE })
        assertTrue(ReadingSettings.DEFAULT_CACHE_LIMIT_MB in ReadingSettings.CACHE_LIMIT_OPTIONS)
    }

    @Test
    fun downloadSettingsValidateConcurrencyStorageAndLabel() {
        assertEquals(1, DownloadSettings(concurrentTasks = 1).concurrentTasks)
        assertEquals(8, DownloadSettings(concurrentTasks = 8).concurrentTasks)
        assertThrows(IllegalArgumentException::class.java) { DownloadSettings(concurrentTasks = 0) }
        assertThrows(IllegalArgumentException::class.java) { DownloadSettings(concurrentTasks = 9) }
        assertThrows(IllegalArgumentException::class.java) { DownloadSettings(storageLocation = "  ") }
        assertThrows(IllegalArgumentException::class.java) { DownloadSettings(defaultLabelId = 0L) }
        assertEquals(
            "content://com.android.externalstorage.documents/tree/primary%3AEmaki",
            DownloadSettings(storageLocation = "content://com.android.externalstorage.documents/tree/primary%3AEmaki")
                .storageLocation,
        )
    }

    @Test
    fun networkSettingsValidateEndpointProxyHostAndPort() {
        assertThrows(IllegalArgumentException::class.java) { NetworkSettings(dohEndpoint = " ") }
        assertThrows(IllegalArgumentException::class.java) { NetworkSettings(proxyHost = " ") }
        assertThrows(IllegalArgumentException::class.java) { NetworkSettings(proxyPort = 0) }
        assertThrows(IllegalArgumentException::class.java) { NetworkSettings(proxyPort = 65536) }
        assertEquals(
            8080,
            NetworkSettings(proxyMode = ProxyMode.MANUAL, proxyHost = "127.0.0.1", proxyPort = 8080).proxyPort,
        )
        assertEquals(emptyList<HostsOverrideEntry>(), NetworkSettings().hostsOverrides)
        assertThrows(IllegalArgumentException::class.java) { HostsOverrideEntry(" ", listOf("1.2.3.4")) }
        assertThrows(IllegalArgumentException::class.java) { HostsOverrideEntry("e-hentai.org", emptyList()) }
        assertThrows(IllegalArgumentException::class.java) { HostsOverrideEntry("e-hentai.org", listOf(" ")) }
    }

    @Test
    fun manualProxyFlagsReflectCompleteness() {
        val system = NetworkSettings()
        assertFalse(system.manualProxyConfigured)
        assertFalse(system.proxyFallsBackToSystem)

        val incomplete = NetworkSettings(proxyMode = ProxyMode.MANUAL, proxyHost = "127.0.0.1", proxyPort = null)
        assertFalse(incomplete.manualProxyConfigured)
        assertTrue(incomplete.proxyFallsBackToSystem)

        val complete = NetworkSettings(proxyMode = ProxyMode.MANUAL, proxyHost = "127.0.0.1", proxyPort = 7890)
        assertTrue(complete.manualProxyConfigured)
        assertFalse(complete.proxyFallsBackToSystem)
        assertFalse(NetworkSettings(proxyMode = ProxyMode.NONE, proxyHost = "127.0.0.1", proxyPort = 7890).proxyFallsBackToSystem)
    }

    @Test
    fun onboardingConsentVersionMustNotBeNegative() {
        assertEquals(OnboardingSettings.CURRENT_CONSENT_VERSION, OnboardingSettings(consentVersion = 1).consentVersion)
        assertThrows(IllegalArgumentException::class.java) { OnboardingSettings(consentVersion = -1) }
    }

    @Test
    fun onboardingRequiresConsentUntilCurrentVersionIsAccepted() {
        assertTrue(OnboardingSettings().requiresConsent)
        assertTrue(
            OnboardingSettings(
                consentVersion = OnboardingSettings.CURRENT_CONSENT_VERSION - 1,
            ).requiresConsent,
        )
        assertFalse(
            OnboardingSettings(
                consentVersion = OnboardingSettings.CURRENT_CONSENT_VERSION,
            ).requiresConsent,
        )
        assertFalse(
            OnboardingSettings(
                consentVersion = OnboardingSettings.CURRENT_CONSENT_VERSION + 1,
            ).requiresConsent,
        )
    }

    @Test
    fun siteAndImageSourceChoicesMatchNetworkLayerIds() {
        assertEquals(listOf("ehentai", "exhentai"), SiteChoice.entries.map { it.id })
        assertEquals(listOf("ehgt", "hath"), ImageSourceChoice.entries.map { it.id })
        assertTrue(DownloadNamingRule.entries.all { it.template.isNotBlank() })
    }

    @Test
    fun updatingOneGroupKeepsOtherGroupsUnchanged() {
        val defaults = AppSettings()
        val updated = defaults.copy(reading = defaults.reading.copy(brightnessPercent = 75))

        assertEquals(75, updated.reading.brightnessPercent)
        assertEquals(defaults.appearance, updated.appearance)
        assertEquals(defaults.download, updated.download)
        assertEquals(defaults.network, updated.network)
        assertEquals(defaults.onboarding, updated.onboarding)
        assertEquals(defaults.advanced, updated.advanced)
    }
}
