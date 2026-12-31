package com.emaki.core.preferences

import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey

/**
 * Single source of truth for DataStore preference keys. Prefer adding new settings to the typed
 * model in `:domain` and registering the key here together with defaults and tests.
 */
object SettingsKeys {
    // Appearance
    val THEME_MODE: Preferences.Key<String> = stringPreferencesKey("appearance.theme_mode")
    val LANGUAGE: Preferences.Key<String> = stringPreferencesKey("appearance.language")
    val GALLERY_TITLE_LINES: Preferences.Key<Int> = intPreferencesKey("appearance.gallery_title_lines")
    val GALLERY_COLUMNS: Preferences.Key<Int> = intPreferencesKey("appearance.gallery_columns")
    val TAG_DISPLAY_MODE: Preferences.Key<String> = stringPreferencesKey("appearance.tag_display_mode")

    // Reading
    val PAGE_TURNING_MODE: Preferences.Key<String> = stringPreferencesKey("reading.page_turning_mode")
    val SCALE_MODE: Preferences.Key<String> = stringPreferencesKey("reading.scale_mode")
    val READING_DIRECTION: Preferences.Key<String> = stringPreferencesKey("reading.direction")
    val READING_BRIGHTNESS: Preferences.Key<Int> = intPreferencesKey("reading.brightness_percent")
    val READING_KEEP_SCREEN_ON: Preferences.Key<Boolean> = booleanPreferencesKey("reading.keep_screen_on")
    val READING_SHOW_STATUS_BAR: Preferences.Key<Boolean> = booleanPreferencesKey("reading.show_status_bar")
    val READING_VOLUME_KEYS: Preferences.Key<Boolean> = booleanPreferencesKey("reading.volume_keys_turn_page")
    val READING_PRELOAD_NEXT: Preferences.Key<Boolean> = booleanPreferencesKey("reading.preload_next_page")
    val READING_CACHE_LIMIT_MB: Preferences.Key<Int> = intPreferencesKey("reading.cache_limit_mb")
    val READING_AUTO_TURN_ENABLED: Preferences.Key<Boolean> = booleanPreferencesKey("reading.auto_turn_enabled")
    val READING_AUTO_TURN_INTERVAL_SECONDS: Preferences.Key<Int> =
        intPreferencesKey("reading.auto_turn_interval_seconds")
    val READING_PAGE_TURN_ANIMATION: Preferences.Key<String> =
        stringPreferencesKey("reading.page_turn_animation")

    // Download
    val DOWNLOAD_CONCURRENT_TASKS: Preferences.Key<Int> = intPreferencesKey("download.concurrent_tasks")
    val DOWNLOAD_STORAGE_LOCATION: Preferences.Key<String> = stringPreferencesKey("download.storage_location")
    val DOWNLOAD_NAMING_RULE: Preferences.Key<String> = stringPreferencesKey("download.naming_rule")
    val DOWNLOAD_DEFAULT_LABEL_ID: Preferences.Key<Long> = longPreferencesKey("download.default_label_id")

    // Network
    val NETWORK_SITE: Preferences.Key<String> = stringPreferencesKey("network.site")
    val NETWORK_IMAGE_SOURCE: Preferences.Key<String> = stringPreferencesKey("network.image_source")
    val NETWORK_DOH_ENABLED: Preferences.Key<Boolean> = booleanPreferencesKey("network.doh_enabled")
    val NETWORK_DOH_ENDPOINT: Preferences.Key<String> = stringPreferencesKey("network.doh_endpoint")
    val NETWORK_HOSTS_ENABLED: Preferences.Key<Boolean> = booleanPreferencesKey("network.hosts_override_enabled")
    val NETWORK_HOSTS_OVERRIDES: Preferences.Key<String> = stringPreferencesKey("network.hosts_overrides")
    val NETWORK_BUILTIN_HOSTS_ENABLED: Preferences.Key<Boolean> = booleanPreferencesKey("network.builtin_hosts_enabled")
    val NETWORK_PROXY_MODE: Preferences.Key<String> = stringPreferencesKey("network.proxy_mode")
    val NETWORK_PROXY_HOST: Preferences.Key<String> = stringPreferencesKey("network.proxy_host")
    val NETWORK_PROXY_PORT: Preferences.Key<Int> = intPreferencesKey("network.proxy_port")

    // Onboarding
    val ONBOARDING_CONSENT_VERSION: Preferences.Key<Int> = intPreferencesKey("onboarding.consent_version")
    val ONBOARDING_SECURITY_LOCK: Preferences.Key<Boolean> = booleanPreferencesKey("onboarding.security_lock_enabled")
    val ONBOARDING_TELEMETRY: Preferences.Key<Boolean> = booleanPreferencesKey("onboarding.telemetry_enabled")
    val ONBOARDING_READER_GUIDE_SEEN: Preferences.Key<Boolean> = booleanPreferencesKey("onboarding.reader_guide_seen")

    // Advanced
    val ADVANCED_VERBOSE_LOGGING: Preferences.Key<Boolean> = booleanPreferencesKey("advanced.verbose_network_logging")

    val ALL: Set<Preferences.Key<*>> = setOf(
        THEME_MODE,
        LANGUAGE,
        GALLERY_TITLE_LINES,
        GALLERY_COLUMNS,
        TAG_DISPLAY_MODE,
        PAGE_TURNING_MODE,
        SCALE_MODE,
        READING_DIRECTION,
        READING_BRIGHTNESS,
        READING_KEEP_SCREEN_ON,
        READING_SHOW_STATUS_BAR,
        READING_VOLUME_KEYS,
        READING_PRELOAD_NEXT,
        READING_CACHE_LIMIT_MB,
        READING_AUTO_TURN_ENABLED,
        READING_AUTO_TURN_INTERVAL_SECONDS,
        READING_PAGE_TURN_ANIMATION,
        DOWNLOAD_CONCURRENT_TASKS,
        DOWNLOAD_STORAGE_LOCATION,
        DOWNLOAD_NAMING_RULE,
        DOWNLOAD_DEFAULT_LABEL_ID,
        NETWORK_SITE,
        NETWORK_IMAGE_SOURCE,
        NETWORK_DOH_ENABLED,
        NETWORK_DOH_ENDPOINT,
        NETWORK_HOSTS_ENABLED,
        NETWORK_HOSTS_OVERRIDES,
        NETWORK_BUILTIN_HOSTS_ENABLED,
        NETWORK_PROXY_MODE,
        NETWORK_PROXY_HOST,
        NETWORK_PROXY_PORT,
        ONBOARDING_CONSENT_VERSION,
        ONBOARDING_SECURITY_LOCK,
        ONBOARDING_TELEMETRY,
        ONBOARDING_READER_GUIDE_SEEN,
        ADVANCED_VERBOSE_LOGGING,
    )

    val ALL_NAMES: Set<String> = ALL.mapTo(LinkedHashSet()) { it.name }
}
