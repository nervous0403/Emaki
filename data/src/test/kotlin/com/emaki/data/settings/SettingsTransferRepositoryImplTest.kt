package com.emaki.data.settings

import com.emaki.core.common.result.AppError
import com.emaki.core.common.result.AppResult
import com.emaki.core.testing.FakeSettingsRepository
import com.emaki.data.FakeClock
import com.emaki.domain.settings.AdvancedSettings
import com.emaki.domain.settings.AppSettings
import com.emaki.domain.settings.AppearanceSettings
import com.emaki.domain.settings.AppLanguage
import com.emaki.domain.settings.DownloadNamingRule
import com.emaki.domain.settings.DownloadSettings
import com.emaki.domain.settings.HostsOverrideEntry
import com.emaki.domain.settings.ImageSourceChoice
import com.emaki.domain.settings.NetworkSettings
import com.emaki.domain.settings.OnboardingSettings
import com.emaki.domain.settings.PageScaleMode
import com.emaki.domain.settings.PageTurningMode
import com.emaki.domain.settings.ProxyMode
import com.emaki.domain.settings.ReadingDirection
import com.emaki.domain.settings.ReadingSettings
import com.emaki.domain.settings.SettingsImportOutcome
import com.emaki.domain.settings.SettingsTransferError
import com.emaki.domain.settings.SiteChoice
import com.emaki.domain.settings.TagDisplayMode
import com.emaki.domain.settings.ThemeMode
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsTransferRepositoryImplTest {
    private val clock = FakeClock()

    private fun repository(settings: AppSettings = AppSettings()): Pair<SettingsTransferRepositoryImpl, FakeSettingsRepository> {
        val store = FakeSettingsRepository(settings)
        return SettingsTransferRepositoryImpl(store, clock) to store
    }

    private fun customizedSettings(): AppSettings = AppSettings(
        appearance = AppearanceSettings(
            themeMode = ThemeMode.INK,
            language = AppLanguage.EN,
            galleryTitleLines = 2,
            galleryColumns = 3,
            tagDisplayMode = TagDisplayMode.BOTH,
        ),
        reading = ReadingSettings(
            pageTurningMode = PageTurningMode.VERTICAL,
            scaleMode = PageScaleMode.ORIGINAL,
            direction = ReadingDirection.LEFT_TO_RIGHT,
            brightnessPercent = 80,
            keepScreenOn = false,
            showStatusBar = false,
            volumeKeysTurnPage = true,
            preloadNextPage = false,
            cacheLimitMb = 512,
            autoTurnEnabled = true,
            autoTurnIntervalSeconds = 12,
        ),
        download = DownloadSettings(
            concurrentTasks = 6,
            storageLocation = "content://emaki/downloads",
            namingRule = DownloadNamingRule.TITLE_AND_GID,
            defaultLabelId = 9L,
        ),
        network = NetworkSettings(
            site = SiteChoice.EXHENTAI,
            imageSource = ImageSourceChoice.HATH,
            dohEnabled = true,
            dohEndpoint = "https://doh.example/dns-query",
            hostsOverrideEnabled = true,
            hostsOverrides = listOf(
                HostsOverrideEntry("e-hentai.org", listOf("203.0.113.10", "203.0.113.11")),
            ),
            builtInHostsEnabled = false,
            proxyMode = ProxyMode.MANUAL,
            proxyHost = "127.0.0.1",
            proxyPort = 7890,
        ),
        advanced = AdvancedSettings(verboseNetworkLogging = true),
    )

    @Test
    fun exportEncodesOnlyNonSecretGroupsAndNeverCookies() = runBlocking {
        val (repo, _) = repository(customizedSettings())

        val payload = (repo.exportSettings() as AppResult.Success).value
        val lower = payload.lowercase()

        assertTrue(payload.contains("\"format\": \"emaki.settings\""))
        assertTrue(payload.contains("\"version\": 1"))
        assertTrue(payload.contains("\"exportedAt\": ${clock.nowMillis}"))
        assertTrue(payload.contains("\"appearance\""))
        assertTrue(payload.contains("\"reading\""))
        assertTrue(payload.contains("\"download\""))
        assertTrue(payload.contains("\"network\""))
        assertTrue(payload.contains("\"advanced\""))
        assertTrue(payload.contains("203.0.113.10"))
        assertFalse(lower.contains("cookie"))
        assertFalse(lower.contains("ipb_"))
        assertFalse(lower.contains("igneous"))
        assertFalse(lower.contains("uconfig"))
        assertFalse(lower.contains("onboarding"))
        assertFalse(lower.contains("securitylock"))
        assertFalse(lower.contains("consent"))
    }

    @Test
    fun roundTripRestoresSettingsAndLeavesOnboardingUntouched() = runBlocking {
        val (source, _) = repository(customizedSettings())
        val payload = (source.exportSettings() as AppResult.Success).value

        val onboarding = OnboardingSettings(
            consentVersion = OnboardingSettings.CURRENT_CONSENT_VERSION,
            securityLockEnabled = true,
            telemetryEnabled = false,
            readerGuideSeen = true,
        )
        val (target, targetStore) = repository(AppSettings(onboarding = onboarding))

        val outcome = (target.importSettings(payload) as AppResult.Success).value

        assertEquals(SettingsImportOutcome.Imported, outcome)
        assertEquals(customizedSettings().appearance, targetStore.current.appearance)
        assertEquals(customizedSettings().reading, targetStore.current.reading)
        assertEquals(customizedSettings().download, targetStore.current.download)
        assertEquals(customizedSettings().network, targetStore.current.network)
        assertEquals(customizedSettings().advanced, targetStore.current.advanced)
        assertEquals(onboarding, targetStore.current.onboarding)
    }

    @Test
    fun partialImportOnlyUpdatesProvidedGroups() = runBlocking {
        val (repo, store) = repository(
            AppSettings(appearance = AppearanceSettings(themeMode = ThemeMode.BLACK)),
        )

        val result = repo.importSettings(
            """{"format":"emaki.settings","version":1,"reading":{"pageTurningMode":"VERTICAL"}}""",
        )

        assertEquals(SettingsImportOutcome.Imported, (result as AppResult.Success).value)
        assertEquals(ThemeMode.BLACK, store.current.appearance.themeMode)
        assertEquals(PageTurningMode.VERTICAL, store.current.reading.pageTurningMode)
        assertEquals(ReadingSettings().brightnessPercent, store.current.reading.brightnessPercent)
        assertEquals(DownloadSettings(), store.current.download)
    }

    @Test
    fun legacyAppearancePayloadWithoutTagDisplayModeDefaultsToEnglish() = runBlocking {
        val (repo, store) = repository()

        val result = repo.importSettings(
            """{"format":"emaki.settings","version":1,"appearance":{"themeMode":"INK"}}""",
        )

        assertEquals(SettingsImportOutcome.Imported, (result as AppResult.Success).value)
        assertEquals(ThemeMode.INK, store.current.appearance.themeMode)
        assertEquals(TagDisplayMode.ENGLISH, store.current.appearance.tagDisplayMode)
    }

    @Test
    fun legacyReadingPayloadWithoutAutoTurnDefaultsToDisabledAndFiveSeconds() = runBlocking {
        val (repo, store) = repository()

        val result = repo.importSettings(
            """{"format":"emaki.settings","version":1,"reading":{"cacheLimitMb":128}}""",
        )

        assertEquals(SettingsImportOutcome.Imported, (result as AppResult.Success).value)
        assertEquals(128, store.current.reading.cacheLimitMb)
        assertFalse(store.current.reading.autoTurnEnabled)
        assertEquals(ReadingSettings.DEFAULT_AUTO_TURN_INTERVAL_SECONDS, store.current.reading.autoTurnIntervalSeconds)
    }

    @Test
    fun rejectsInvalidPayloadsWithoutTouchingSettings() = runBlocking {
        val cases = listOf(
            "" to SettingsTransferError.EMPTY,
            "   \n " to SettingsTransferError.EMPTY,
            "not json" to SettingsTransferError.MALFORMED,
            "[]" to SettingsTransferError.MALFORMED,
            """{"version":1,"reading":{}}""" to SettingsTransferError.MALFORMED,
            """{"format":"other.app","version":1,"reading":{}}""" to SettingsTransferError.MALFORMED,
            """{"format":"emaki.settings","version":"1","reading":{}}""" to SettingsTransferError.MALFORMED,
            """{"format":"emaki.settings","version":0,"reading":{}}""" to SettingsTransferError.MALFORMED,
            """{"format":"emaki.settings","version":99,"reading":{}}""" to SettingsTransferError.UNSUPPORTED_VERSION,
            """{"format":"emaki.settings","version":1}""" to SettingsTransferError.NO_SETTINGS,
            """{"format":"emaki.settings","version":1,"reading":"oops"}""" to SettingsTransferError.INVALID_VALUES,
            """{"format":"emaki.settings","version":1,"reading":{"brightnessPercent":999}}""" to SettingsTransferError.INVALID_VALUES,
            """{"format":"emaki.settings","version":1,"reading":{"pageTurningMode":"SPIRAL"}}""" to SettingsTransferError.INVALID_VALUES,
            """{"format":"emaki.settings","version":1,"reading":{"autoTurnIntervalSeconds":1}}""" to SettingsTransferError.INVALID_VALUES,
            """{"format":"emaki.settings","version":1,"appearance":{"tagDisplayMode":"PIRATE"}}""" to SettingsTransferError.INVALID_VALUES,
            """{"format":"emaki.settings","version":1,"download":{"concurrentTasks":99}}""" to SettingsTransferError.INVALID_VALUES,
            """{"format":"emaki.settings","version":1,"network":{"dohEndpoint":"http://insecure.example/dns-query"}}""" to SettingsTransferError.INVALID_VALUES,
            """{"format":"emaki.settings","version":1,"network":{"hostsOverrides":[{"host":"","addresses":["1.2.3.4"]}]}}""" to SettingsTransferError.INVALID_VALUES,
            """{"format":"emaki.settings","version":1,"network":{"proxyPort":70000}}""" to SettingsTransferError.INVALID_VALUES,
        )
        for ((payload, expected) in cases) {
            val (repo, store) = repository(customizedSettings())
            val before = store.current

            val result = repo.importSettings(payload)

            assertEquals(
                "payload=$payload",
                SettingsImportOutcome.Rejected(expected),
                (result as AppResult.Success).value,
            )
            assertEquals("payload must not touch settings: $payload", before, store.current)
            assertEquals("payload must not write: $payload", 0, store.updateCount)
        }
    }

    @Test
    fun storageFailureSurfacesStorageError() = runBlocking {
        val (repo, store) = repository()
        store.failUpdatesWith = IllegalStateException("disk full")

        val result = repo.importSettings("""{"format":"emaki.settings","version":1,"advanced":{"verboseNetworkLogging":true}}""")

        val failure = result as AppResult.Failure
        assertTrue(failure.error is AppError.Storage)
    }
}
