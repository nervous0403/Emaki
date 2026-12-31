package com.emaki.data.settings

import androidx.datastore.preferences.core.stringPreferencesKey
import app.cash.turbine.test
import com.emaki.core.preferences.AppPreferencesStore
import com.emaki.core.preferences.SettingsKeys
import com.emaki.domain.settings.AdvancedSettings
import com.emaki.domain.settings.AppLanguage
import com.emaki.domain.settings.AppSettings
import com.emaki.domain.settings.AppearanceSettings
import com.emaki.domain.settings.DownloadNamingRule
import com.emaki.domain.settings.DownloadSettings
import com.emaki.domain.settings.HostsOverrideEntry
import com.emaki.domain.settings.ImageSourceChoice
import com.emaki.domain.settings.NetworkSettings
import com.emaki.domain.settings.OnboardingSettings
import com.emaki.domain.settings.PageScaleMode
import com.emaki.domain.settings.PageTurnAnimation
import com.emaki.domain.settings.PageTurningMode
import com.emaki.domain.settings.ProxyMode
import com.emaki.domain.settings.ReadingDefaults
import com.emaki.domain.settings.ReadingDirection
import com.emaki.domain.settings.ReadingSettings
import com.emaki.domain.settings.SettingsGroup
import com.emaki.domain.settings.SiteChoice
import com.emaki.domain.settings.TagDisplayMode
import com.emaki.domain.settings.ThemeMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class SettingsRepositoryImplTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var scope: CoroutineScope
    private lateinit var file: File

    @Before
    fun setUp() {
        scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
        file = File(tempFolder.root, "settings.preferences_pb")
    }

    @After
    fun tearDown() {
        scope.cancel()
    }

    private fun newStore(target: File = file): AppPreferencesStore =
        AppPreferencesStore.create(produceFile = { target }, scope = scope)

    private fun newRepository(target: File = file): SettingsRepositoryImpl =
        SettingsRepositoryImpl(newStore(target))

    private suspend fun SettingsRepositoryImpl.expectStep(
        current: AppSettings,
        next: AppSettings,
        update: suspend () -> Unit,
    ) {
        settings.test {
            assertEquals(current, awaitItem())
            update()
            assertEquals(next, awaitItem())
            yield()
            expectNoEvents()
            cancelAndIgnoreRemainingEvents()
        }
    }

    private suspend fun <T, U> assertOnlyTargetEmits(
        target: Flow<T>,
        expectedTarget: T,
        other: Flow<U>,
        beforeUpdate: U,
        update: suspend () -> Unit,
    ) {
        target.test {
            val targetTurbine = this
            awaitItem()
            other.test {
                assertEquals(beforeUpdate, awaitItem())
                update()
                assertEquals(expectedTarget, targetTurbine.awaitItem())
                yield()
                expectNoEvents()
                cancelAndIgnoreRemainingEvents()
            }
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun emptyStoreEmitsDocumentedDefaultsForAllGroups() = runBlocking {
        val repo = newRepository()
        assertEquals(AppSettings(), repo.settings.first())
        assertEquals(AppearanceSettings(), repo.appearance.first())
        assertEquals(ReadingSettings(), repo.reading.first())
        assertEquals(DownloadSettings(), repo.download.first())
        assertEquals(NetworkSettings(), repo.network.first())
        assertEquals(OnboardingSettings(), repo.onboarding.first())
        assertEquals(AdvancedSettings(), repo.advanced.first())
    }

    @Test
    fun freshInstallUsesDeviceReadingDefaultsUntilUserOverridesThem() = runBlocking {
        val wideDefaults = ReadingDefaults.forDevice(wideScreen = true)
        val repo = SettingsRepositoryImpl(newStore(), wideDefaults)
        val initial = repo.reading.first()
        assertEquals(PageTurningMode.DOUBLE_PAGE, initial.pageTurningMode)
        assertEquals(PageScaleMode.FIT_HEIGHT, initial.scaleMode)
        assertEquals(PageTurnAnimation.DEFAULT, initial.pageTurnAnimation)

        repo.updateReading { it.copy(pageTurnAnimation = PageTurnAnimation.PUSH) }
        assertEquals(PageTurnAnimation.PUSH, repo.reading.first().pageTurnAnimation)

        repo.reset(SettingsGroup.READING)
        assertEquals(wideDefaults, repo.reading.first())

        val phoneDefaults = ReadingDefaults.forDevice(wideScreen = false)
        val phoneRepo = SettingsRepositoryImpl(newStore(File(tempFolder.root, "phone.preferences_pb")), phoneDefaults)
        assertEquals(PageTurningMode.HORIZONTAL, phoneRepo.reading.first().pageTurningMode)
        assertEquals(PageScaleMode.FIT_WIDTH, phoneRepo.reading.first().scaleMode)
    }

    @Test
    fun everyFieldUpdateEmitsUpdatedSettings() = runBlocking {
        val repo = newRepository()
        var current = AppSettings()

        suspend fun apply(next: AppSettings, update: suspend () -> Unit) {
            repo.expectStep(current, next, update)
            current = next
        }

        apply(current.copy(appearance = current.appearance.copy(themeMode = ThemeMode.INK))) {
            repo.updateAppearance { it.copy(themeMode = ThemeMode.INK) }
        }
        apply(current.copy(appearance = current.appearance.copy(language = AppLanguage.EN))) {
            repo.updateAppearance { it.copy(language = AppLanguage.EN) }
        }
        apply(current.copy(appearance = current.appearance.copy(galleryTitleLines = 2))) {
            repo.updateAppearance { it.copy(galleryTitleLines = 2) }
        }
        apply(current.copy(appearance = current.appearance.copy(galleryColumns = 3))) {
            repo.updateAppearance { it.copy(galleryColumns = 3) }
        }
        apply(current.copy(appearance = current.appearance.copy(tagDisplayMode = TagDisplayMode.BOTH))) {
            repo.updateAppearance { it.copy(tagDisplayMode = TagDisplayMode.BOTH) }
        }

        apply(current.copy(reading = current.reading.copy(pageTurningMode = PageTurningMode.VERTICAL))) {
            repo.updateReading { it.copy(pageTurningMode = PageTurningMode.VERTICAL) }
        }
        apply(current.copy(reading = current.reading.copy(scaleMode = PageScaleMode.ORIGINAL))) {
            repo.updateReading { it.copy(scaleMode = PageScaleMode.ORIGINAL) }
        }
        apply(current.copy(reading = current.reading.copy(direction = ReadingDirection.LEFT_TO_RIGHT))) {
            repo.updateReading { it.copy(direction = ReadingDirection.LEFT_TO_RIGHT) }
        }
        apply(current.copy(reading = current.reading.copy(brightnessPercent = 85))) {
            repo.updateReading { it.copy(brightnessPercent = 85) }
        }
        apply(current.copy(reading = current.reading.copy(keepScreenOn = false))) {
            repo.updateReading { it.copy(keepScreenOn = false) }
        }
        apply(current.copy(reading = current.reading.copy(showStatusBar = false))) {
            repo.updateReading { it.copy(showStatusBar = false) }
        }
        apply(current.copy(reading = current.reading.copy(volumeKeysTurnPage = true))) {
            repo.updateReading { it.copy(volumeKeysTurnPage = true) }
        }
        apply(current.copy(reading = current.reading.copy(preloadNextPage = false))) {
            repo.updateReading { it.copy(preloadNextPage = false) }
        }
        apply(current.copy(reading = current.reading.copy(cacheLimitMb = 512))) {
            repo.updateReading { it.copy(cacheLimitMb = 512) }
        }

        apply(current.copy(download = current.download.copy(concurrentTasks = 5))) {
            repo.updateDownload { it.copy(concurrentTasks = 5) }
        }
        apply(current.copy(download = current.download.copy(storageLocation = "content://emaki/downloads"))) {
            repo.updateDownload { it.copy(storageLocation = "content://emaki/downloads") }
        }
        apply(current.copy(download = current.download.copy(namingRule = DownloadNamingRule.TITLE_AND_GID))) {
            repo.updateDownload { it.copy(namingRule = DownloadNamingRule.TITLE_AND_GID) }
        }
        apply(current.copy(download = current.download.copy(defaultLabelId = 7L))) {
            repo.updateDownload { it.copy(defaultLabelId = 7L) }
        }

        apply(current.copy(network = current.network.copy(site = SiteChoice.EXHENTAI))) {
            repo.updateNetwork { it.copy(site = SiteChoice.EXHENTAI) }
        }
        apply(current.copy(network = current.network.copy(imageSource = ImageSourceChoice.HATH))) {
            repo.updateNetwork { it.copy(imageSource = ImageSourceChoice.HATH) }
        }
        apply(current.copy(network = current.network.copy(dohEnabled = true))) {
            repo.updateNetwork { it.copy(dohEnabled = true) }
        }
        apply(current.copy(network = current.network.copy(dohEndpoint = "https://doh.example/dns-query"))) {
            repo.updateNetwork { it.copy(dohEndpoint = "https://doh.example/dns-query") }
        }
        apply(current.copy(network = current.network.copy(hostsOverrideEnabled = true))) {
            repo.updateNetwork { it.copy(hostsOverrideEnabled = true) }
        }
        apply(current.copy(network = current.network.copy(builtInHostsEnabled = false))) {
            repo.updateNetwork { it.copy(builtInHostsEnabled = false) }
        }
        apply(
            current.copy(
                network = current.network.copy(
                    hostsOverrides = listOf(HostsOverrideEntry("e-hentai.org", listOf("203.0.113.10"))),
                ),
            ),
        ) {
            repo.updateNetwork {
                it.copy(hostsOverrides = listOf(HostsOverrideEntry("e-hentai.org", listOf("203.0.113.10"))))
            }
        }
        apply(current.copy(network = current.network.copy(proxyMode = ProxyMode.MANUAL))) {
            repo.updateNetwork { it.copy(proxyMode = ProxyMode.MANUAL) }
        }
        apply(current.copy(network = current.network.copy(proxyHost = "127.0.0.1"))) {
            repo.updateNetwork { it.copy(proxyHost = "127.0.0.1") }
        }
        apply(current.copy(network = current.network.copy(proxyPort = 8080))) {
            repo.updateNetwork { it.copy(proxyPort = 8080) }
        }

        apply(current.copy(onboarding = current.onboarding.copy(consentVersion = 1))) {
            repo.updateOnboarding { it.copy(consentVersion = 1) }
        }
        apply(current.copy(onboarding = current.onboarding.copy(securityLockEnabled = true))) {
            repo.updateOnboarding { it.copy(securityLockEnabled = true) }
        }
        apply(current.copy(onboarding = current.onboarding.copy(telemetryEnabled = true))) {
            repo.updateOnboarding { it.copy(telemetryEnabled = true) }
        }
        apply(current.copy(onboarding = current.onboarding.copy(readerGuideSeen = true))) {
            repo.updateOnboarding { it.copy(readerGuideSeen = true) }
        }

        apply(current.copy(advanced = current.advanced.copy(verboseNetworkLogging = true))) {
            repo.updateAdvanced { it.copy(verboseNetworkLogging = true) }
        }

        assertEquals(current, repo.settings.first())
    }

    @Test
    fun updatingOneGroupOnlyEmitsThatGroupsFlow() = runBlocking {
        val repo = newRepository()
        assertOnlyTargetEmits(
            target = repo.reading,
            expectedTarget = ReadingSettings(brightnessPercent = 72),
            other = repo.appearance,
            beforeUpdate = AppearanceSettings(),
        ) {
            repo.updateReading { it.copy(brightnessPercent = 72) }
        }
        assertOnlyTargetEmits(
            target = repo.appearance,
            expectedTarget = AppearanceSettings(themeMode = ThemeMode.INK),
            other = repo.reading,
            beforeUpdate = ReadingSettings(brightnessPercent = 72),
        ) {
            repo.updateAppearance { it.copy(themeMode = ThemeMode.INK) }
        }
        assertOnlyTargetEmits(
            target = repo.download,
            expectedTarget = DownloadSettings(concurrentTasks = 5),
            other = repo.network,
            beforeUpdate = NetworkSettings(),
        ) {
            repo.updateDownload { it.copy(concurrentTasks = 5) }
        }
        assertOnlyTargetEmits(
            target = repo.network,
            expectedTarget = NetworkSettings(site = SiteChoice.EXHENTAI),
            other = repo.onboarding,
            beforeUpdate = OnboardingSettings(),
        ) {
            repo.updateNetwork { it.copy(site = SiteChoice.EXHENTAI) }
        }
        assertOnlyTargetEmits(
            target = repo.onboarding,
            expectedTarget = OnboardingSettings(consentVersion = 3),
            other = repo.advanced,
            beforeUpdate = AdvancedSettings(),
        ) {
            repo.updateOnboarding { it.copy(consentVersion = 3) }
        }
        assertOnlyTargetEmits(
            target = repo.advanced,
            expectedTarget = AdvancedSettings(verboseNetworkLogging = true),
            other = repo.appearance,
            beforeUpdate = AppearanceSettings(themeMode = ThemeMode.INK),
        ) {
            repo.updateAdvanced { it.copy(verboseNetworkLogging = true) }
        }
    }

    @Test
    fun concurrentUpdatesDoNotLoseWrites() = runBlocking {
        val repo = newRepository()

        coroutineScope {
            repeat(50) {
                launch {
                    repo.updateDownload { current ->
                        current.copy(
                            concurrentTasks = if (current.concurrentTasks >= 8) 1 else current.concurrentTasks + 1,
                        )
                    }
                }
            }
        }
        assertEquals(5, repo.download.first().concurrentTasks)

        val parallelUpdates: List<suspend () -> Unit> = listOf(
            { repo.updateReading { it.copy(brightnessPercent = 77) } },
            { repo.updateReading { it.copy(keepScreenOn = false) } },
            { repo.updateAppearance { it.copy(themeMode = ThemeMode.INK, language = AppLanguage.ZH_TW) } },
            {
                repo.updateDownload {
                    it.copy(storageLocation = "content://emaki/downloads", defaultLabelId = 3L)
                }
            },
            {
                repo.updateNetwork {
                    it.copy(
                        site = SiteChoice.EXHENTAI,
                        dohEnabled = true,
                        proxyMode = ProxyMode.MANUAL,
                        proxyHost = "10.0.0.1",
                        proxyPort = 3128,
                    )
                }
            },
            { repo.updateOnboarding { it.copy(consentVersion = 1, securityLockEnabled = true) } },
            { repo.updateAdvanced { it.copy(verboseNetworkLogging = true) } },
        )
        coroutineScope {
            parallelUpdates.forEach { update -> launch { update() } }
        }

        val settings = repo.settings.first()
        assertEquals(77, settings.reading.brightnessPercent)
        assertFalse(settings.reading.keepScreenOn)
        assertEquals(ThemeMode.INK, settings.appearance.themeMode)
        assertEquals(AppLanguage.ZH_TW, settings.appearance.language)
        assertEquals(5, settings.download.concurrentTasks)
        assertEquals("content://emaki/downloads", settings.download.storageLocation)
        assertEquals(3L, settings.download.defaultLabelId)
        assertEquals(SiteChoice.EXHENTAI, settings.network.site)
        assertTrue(settings.network.dohEnabled)
        assertEquals(ProxyMode.MANUAL, settings.network.proxyMode)
        assertEquals("10.0.0.1", settings.network.proxyHost)
        assertEquals(3128, settings.network.proxyPort)
        assertEquals(1, settings.onboarding.consentVersion)
        assertTrue(settings.onboarding.securityLockEnabled)
        assertTrue(settings.advanced.verboseNetworkLogging)
    }

    @Test
    fun corruptedValuesFallBackToDefaultsWithoutCrashing() = runBlocking {
        val store = newStore()
        store.edit { prefs ->
            prefs[SettingsKeys.THEME_MODE] = "NEBULA"
            prefs[SettingsKeys.LANGUAGE] = "KLINGON"
            prefs[SettingsKeys.TAG_DISPLAY_MODE] = "PIRATE"
            prefs[SettingsKeys.PAGE_TURNING_MODE] = "SPIRAL"
            prefs[SettingsKeys.SCALE_MODE] = "STRETCH"
            prefs[SettingsKeys.READING_DIRECTION] = "DIAGONAL"
            prefs[stringPreferencesKey(SettingsKeys.READING_BRIGHTNESS.name)] = "bright"
            prefs[stringPreferencesKey(SettingsKeys.READING_KEEP_SCREEN_ON.name)] = "false"
            prefs[stringPreferencesKey(SettingsKeys.READING_VOLUME_KEYS.name)] = "true"
            prefs[SettingsKeys.READING_CACHE_LIMIT_MB] = 16
            prefs[stringPreferencesKey(SettingsKeys.READING_AUTO_TURN_ENABLED.name)] = "yes"
            prefs[SettingsKeys.READING_AUTO_TURN_INTERVAL_SECONDS] = 1
            prefs[stringPreferencesKey(SettingsKeys.ONBOARDING_READER_GUIDE_SEEN.name)] = "yes"
            prefs[SettingsKeys.DOWNLOAD_CONCURRENT_TASKS] = 99
            prefs[SettingsKeys.DOWNLOAD_NAMING_RULE] = "BAD_RULE"
            prefs[SettingsKeys.DOWNLOAD_DEFAULT_LABEL_ID] = -5L
            prefs[SettingsKeys.NETWORK_SITE] = "NYA"
            prefs[SettingsKeys.NETWORK_IMAGE_SOURCE] = "FAST"
            prefs[SettingsKeys.NETWORK_DOH_ENDPOINT] = "http://insecure.example/dns-query"
            prefs[SettingsKeys.NETWORK_HOSTS_OVERRIDES] = "garbage line without separator"
            prefs[SettingsKeys.NETWORK_PROXY_MODE] = "TOR"
            prefs[SettingsKeys.NETWORK_PROXY_PORT] = 70_000
            prefs[SettingsKeys.ONBOARDING_CONSENT_VERSION] = -3
            prefs[stringPreferencesKey("legacy.unknown_key")] = "ignored"
            prefs[SettingsKeys.DOWNLOAD_STORAGE_LOCATION] = "   "
        }

        val repo = SettingsRepositoryImpl(store)
        assertEquals(AppSettings(), repo.settings.first())
    }

    @Test
    fun validValuesSurviveAlongsideCorruptedOnes() = runBlocking {
        val store = newStore()
        store.edit { prefs ->
            prefs[SettingsKeys.THEME_MODE] = "INK"
            prefs[SettingsKeys.READING_BRIGHTNESS] = 999
            prefs[SettingsKeys.READING_CACHE_LIMIT_MB] = 512
            prefs[SettingsKeys.DOWNLOAD_CONCURRENT_TASKS] = 4
            prefs[SettingsKeys.NETWORK_PROXY_PORT] = 0
            prefs[stringPreferencesKey("legacy.unknown_key")] = "ignored"
        }

        val settings = SettingsRepositoryImpl(store).settings.first()
        assertEquals(ThemeMode.INK, settings.appearance.themeMode)
        assertEquals(ReadingSettings.DEFAULT_BRIGHTNESS_PERCENT, settings.reading.brightnessPercent)
        assertEquals(512, settings.reading.cacheLimitMb)
        assertEquals(4, settings.download.concurrentTasks)
        assertNull(settings.network.proxyPort)
    }

    @Test
    fun corruptedFileFallsBackToDefaultsAndRecovers() = runBlocking {
        file.writeBytes(byteArrayOf(0x0F, 0x7F, 0x13, 0x37))
        val repo = newRepository()

        assertEquals(AppSettings(), repo.settings.first())

        repo.updateAdvanced { it.copy(verboseNetworkLogging = true) }
        assertTrue(repo.advanced.first().verboseNetworkLogging)
    }

    @Test
    fun resetRestoresOnlyRequestedGroup() = runBlocking {
        val repo = newRepository()
        repo.updateAppearance { it.copy(themeMode = ThemeMode.BLACK, language = AppLanguage.EN) }
        repo.updateReading {
            it.copy(
                pageTurningMode = PageTurningMode.VERTICAL,
                brightnessPercent = 90,
                keepScreenOn = false,
                preloadNextPage = false,
                cacheLimitMb = 512,
                autoTurnEnabled = true,
                autoTurnIntervalSeconds = 12,
            )
        }
        repo.updateDownload {
            it.copy(
                concurrentTasks = 6,
                storageLocation = "content://emaki/downloads",
                namingRule = DownloadNamingRule.TITLE,
                defaultLabelId = 9L,
            )
        }
        repo.updateNetwork {
            it.copy(
                site = SiteChoice.EXHENTAI,
                imageSource = ImageSourceChoice.HATH,
                dohEnabled = true,
                dohEndpoint = "https://doh.example/dns-query",
                hostsOverrideEnabled = true,
                hostsOverrides = listOf(HostsOverrideEntry("e-hentai.org", listOf("203.0.113.10"))),
                builtInHostsEnabled = false,
                proxyMode = ProxyMode.MANUAL,
                proxyHost = "127.0.0.1",
                proxyPort = 1234,
            )
        }
        repo.updateOnboarding {
            it.copy(consentVersion = 1, securityLockEnabled = true, telemetryEnabled = true, readerGuideSeen = true)
        }
        repo.updateAdvanced { it.copy(verboseNetworkLogging = true) }
        val customized = repo.settings.first()

        repo.reading.test {
            assertEquals(90, awaitItem().brightnessPercent)
            repo.reset(SettingsGroup.READING)
            assertEquals(ReadingSettings(), awaitItem())
            cancelAndIgnoreRemainingEvents()
        }

        val afterReadingReset = repo.settings.first()
        assertEquals(ReadingSettings(), afterReadingReset.reading)
        assertEquals(customized.appearance, afterReadingReset.appearance)
        assertEquals(customized.download, afterReadingReset.download)
        assertEquals(customized.network, afterReadingReset.network)
        assertEquals(customized.onboarding, afterReadingReset.onboarding)
        assertEquals(customized.advanced, afterReadingReset.advanced)

        for (group in listOf(
            SettingsGroup.APPEARANCE,
            SettingsGroup.DOWNLOAD,
            SettingsGroup.NETWORK,
            SettingsGroup.ONBOARDING,
            SettingsGroup.ADVANCED,
        )) {
            repo.reset(group)
        }
        assertEquals(AppSettings(), repo.settings.first())
    }

    @Test
    fun settingsPersistAcrossFreshStoreInstances() = runBlocking {
        val firstScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
        val firstStore = AppPreferencesStore.create(produceFile = { file }, scope = firstScope)
        SettingsRepositoryImpl(firstStore).updateReading {
            it.copy(brightnessPercent = 88, preloadNextPage = false)
        }
        firstScope.coroutineContext.job.cancelAndJoin()

        val secondScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
        val secondStore = AppPreferencesStore.create(produceFile = { file }, scope = secondScope)
        val restored = SettingsRepositoryImpl(secondStore).settings.first()
        assertEquals(88, restored.reading.brightnessPercent)
        assertFalse(restored.reading.preloadNextPage)
        secondScope.coroutineContext.job.cancelAndJoin()
    }

    @Test
    fun onboardingConsentAndSecurityLockPersistAcrossFreshStoreInstances() = runBlocking {
        val firstScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
        val firstStore = AppPreferencesStore.create(produceFile = { file }, scope = firstScope)
        SettingsRepositoryImpl(firstStore).updateOnboarding {
            it.copy(
                consentVersion = OnboardingSettings.CURRENT_CONSENT_VERSION,
                securityLockEnabled = true,
                telemetryEnabled = true,
                readerGuideSeen = true,
            )
        }
        firstScope.coroutineContext.job.cancelAndJoin()

        val secondScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
        val secondStore = AppPreferencesStore.create(produceFile = { file }, scope = secondScope)
        val restored = SettingsRepositoryImpl(secondStore).onboarding.first()
        assertEquals(OnboardingSettings.CURRENT_CONSENT_VERSION, restored.consentVersion)
        assertFalse(restored.requiresConsent)
        assertTrue(restored.securityLockEnabled)
        assertTrue(restored.telemetryEnabled)
        assertTrue(restored.readerGuideSeen)
        secondScope.coroutineContext.job.cancelAndJoin()
    }

    @Test
    fun hostsOverridesPersistAsTextAndIgnoreCorruptedLines() = runBlocking {
        val repo = newRepository()
        val entries = listOf(
            HostsOverrideEntry("e-hentai.org", listOf("203.0.113.10", "203.0.113.11")),
            HostsOverrideEntry("exhentai.org", listOf("203.0.113.20")),
        )
        repo.updateNetwork { it.copy(hostsOverrides = entries) }
        assertEquals(entries, repo.network.first().hostsOverrides)

        val other = File(tempFolder.root, "hosts.preferences_pb")
        val store = newStore(other)
        store.edit { prefs ->
            prefs[SettingsKeys.NETWORK_HOSTS_OVERRIDES] = "e-hentai.org=203.0.113.10\ngarbage\n=1.2.3.4"
        }
        val restored = SettingsRepositoryImpl(store).network.first().hostsOverrides
        assertEquals(listOf(HostsOverrideEntry("e-hentai.org", listOf("203.0.113.10"))), restored)
    }

    @Test
    fun dataStoreOnlyContainsWhitelistedSmallPrimitiveValues() = runBlocking {
        val store = newStore()
        val repo = SettingsRepositoryImpl(store)
        repo.updateAppearance { it.copy(themeMode = ThemeMode.INK, language = AppLanguage.EN) }
        repo.updateReading {
            it.copy(
                pageTurningMode = PageTurningMode.VERTICAL,
                scaleMode = PageScaleMode.ORIGINAL,
                direction = ReadingDirection.LEFT_TO_RIGHT,
                brightnessPercent = 85,
                keepScreenOn = false,
                showStatusBar = false,
                volumeKeysTurnPage = true,
                preloadNextPage = false,
                cacheLimitMb = 512,
                autoTurnEnabled = true,
                autoTurnIntervalSeconds = 12,
            )
        }
        repo.updateDownload {
            it.copy(
                concurrentTasks = 5,
                storageLocation = "content://emaki/downloads",
                namingRule = DownloadNamingRule.TITLE_AND_GID,
                defaultLabelId = 7L,
            )
        }
        repo.updateNetwork {
            it.copy(
                site = SiteChoice.EXHENTAI,
                imageSource = ImageSourceChoice.HATH,
                dohEnabled = true,
                dohEndpoint = "https://doh.example/dns-query",
                hostsOverrideEnabled = true,
                hostsOverrides = listOf(HostsOverrideEntry("e-hentai.org", listOf("203.0.113.10"))),
                builtInHostsEnabled = false,
                proxyMode = ProxyMode.MANUAL,
                proxyHost = "127.0.0.1",
                proxyPort = 8080,
            )
        }
        repo.updateOnboarding {
            it.copy(consentVersion = 1, securityLockEnabled = true, telemetryEnabled = true, readerGuideSeen = true)
        }
        repo.updateAdvanced { it.copy(verboseNetworkLogging = true) }

        val snapshot = store.snapshot()
        val keys = snapshot.asMap().keys.map { it.name }.toSet()
        assertEquals(SettingsKeys.ALL_NAMES, keys)
        assertEquals(snapshot.asMap().size, keys.size)
        assertTrue(
            snapshot.asMap().values.all { value ->
                value is Boolean || value is Int || value is Long || value is String
            },
        )
        assertTrue(file.length() > 0)
        assertTrue("settings file should stay tiny but was ${file.length()} bytes", file.length() < 8 * 1024)
    }
}
