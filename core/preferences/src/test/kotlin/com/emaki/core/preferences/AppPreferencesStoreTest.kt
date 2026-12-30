package com.emaki.core.preferences

import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class AppPreferencesStoreTest {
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

    @Test
    fun editAndSnapshotPersistTypedValues() = runBlocking {
        val store = newStore()
        assertTrue(store.snapshot().asMap().isEmpty())

        store.edit { preferences ->
            preferences[SettingsKeys.THEME_MODE] = "INK"
            preferences[SettingsKeys.READING_BRIGHTNESS] = 75
            preferences[SettingsKeys.DOWNLOAD_DEFAULT_LABEL_ID] = 4L
            preferences[SettingsKeys.NETWORK_DOH_ENABLED] = true
        }

        val snapshot = store.snapshot()
        assertEquals("INK", snapshot[SettingsKeys.THEME_MODE])
        assertEquals(75, snapshot[SettingsKeys.READING_BRIGHTNESS])
        assertEquals(4L, snapshot[SettingsKeys.DOWNLOAD_DEFAULT_LABEL_ID])
        assertEquals(true, snapshot[SettingsKeys.NETWORK_DOH_ENABLED])
        assertEquals("INK", store.preferences.first()[SettingsKeys.THEME_MODE])
    }

    @Test
    fun corruptedFileIsReplacedWithEmptyPreferencesAndRemainsWritable() = runBlocking {
        file.writeBytes(byteArrayOf(0x0F, 0x7F, 0x13, 0x37))

        val store = newStore()
        assertTrue(store.snapshot().asMap().isEmpty())

        store.edit { it[SettingsKeys.LANGUAGE] = "EN" }
        assertEquals("EN", store.snapshot()[SettingsKeys.LANGUAGE])
    }

    @Test
    fun unknownKeysArePreservedUntilClear() = runBlocking {
        val unknown = stringPreferencesKey("legacy.unknown_key")
        val store = newStore()
        store.edit {
            it[SettingsKeys.THEME_MODE] = "PAPER"
            it[unknown] = "keep"
        }

        val snapshot = store.snapshot()
        assertEquals("PAPER", snapshot[SettingsKeys.THEME_MODE])
        assertEquals("keep", snapshot[unknown])

        store.clear()
        assertTrue(store.snapshot().asMap().isEmpty())
        assertNull(store.snapshot()[SettingsKeys.THEME_MODE])
    }

    @Test
    fun concurrentEditsDoNotLoseWrites() = runBlocking {
        val store = newStore()
        val counter = intPreferencesKey("test.counter")

        coroutineScope {
            repeat(50) {
                launch {
                    store.edit { preferences ->
                        preferences[counter] = (preferences[counter] ?: 0) + 1
                    }
                }
            }
        }

        assertEquals(50, store.snapshot()[counter])
    }

    @Test
    fun settingsKeysAreStableWhitelistedAndSecretFree() {
        val expectedNames = setOf(
            "appearance.theme_mode",
            "appearance.language",
            "appearance.gallery_title_lines",
            "appearance.gallery_columns",
            "appearance.tag_display_mode",
            "reading.page_turning_mode",
            "reading.scale_mode",
            "reading.direction",
            "reading.brightness_percent",
            "reading.keep_screen_on",
            "reading.show_status_bar",
            "reading.volume_keys_turn_page",
            "reading.preload_next_page",
            "reading.cache_limit_mb",
            "reading.auto_turn_enabled",
            "reading.auto_turn_interval_seconds",
            "download.concurrent_tasks",
            "download.storage_location",
            "download.naming_rule",
            "download.default_label_id",
            "network.site",
            "network.image_source",
            "network.doh_enabled",
            "network.doh_endpoint",
            "network.hosts_override_enabled",
            "network.hosts_overrides",
            "network.builtin_hosts_enabled",
            "network.proxy_mode",
            "network.proxy_host",
            "network.proxy_port",
            "onboarding.consent_version",
            "onboarding.security_lock_enabled",
            "onboarding.telemetry_enabled",
            "onboarding.reader_guide_seen",
            "advanced.verbose_network_logging",
        )
        assertEquals(expectedNames, SettingsKeys.ALL_NAMES)
        assertEquals(SettingsKeys.ALL.size, SettingsKeys.ALL_NAMES.size)
        val groups = setOf("appearance", "reading", "download", "network", "onboarding", "advanced")
        assertTrue(SettingsKeys.ALL_NAMES.all { it.substringBefore('.') in groups })
        assertTrue(
            SettingsKeys.ALL_NAMES.none { name ->
                name.contains("cookie", ignoreCase = true) ||
                    name.contains("uconfig", ignoreCase = true) ||
                    name.contains("token", ignoreCase = true)
            },
        )
    }
}
