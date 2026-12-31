package com.emaki.data.settings

import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import com.emaki.core.network.DohEndpointValidation
import com.emaki.core.network.DohEndpointValidator
import com.emaki.core.preferences.SettingsKeys
import com.emaki.domain.settings.AdvancedSettings
import com.emaki.domain.settings.AppLanguage
import com.emaki.domain.settings.AppSettings
import com.emaki.domain.settings.AppearanceSettings
import com.emaki.domain.settings.DownloadNamingRule
import com.emaki.domain.settings.DownloadSettings
import com.emaki.domain.settings.ImageSourceChoice
import com.emaki.domain.settings.NetworkInputRules
import com.emaki.domain.settings.NetworkSettings
import com.emaki.domain.settings.OnboardingSettings
import com.emaki.domain.settings.PageScaleMode
import com.emaki.domain.settings.PageTurnAnimation
import com.emaki.domain.settings.PageTurningMode
import com.emaki.domain.settings.ProxyMode
import com.emaki.domain.settings.ReadingDirection
import com.emaki.domain.settings.ReadingSettings
import com.emaki.domain.settings.SiteChoice
import com.emaki.domain.settings.TagDisplayMode
import com.emaki.domain.settings.ThemeMode

/**
 * Maps typed settings to Preferences DataStore entries. Decoding is defensive: wrong types,
 * unknown enum names and out-of-range numbers fall back to the defaults declared in `:domain`.
 */
internal object AppSettingsCodec {
    fun decode(
        preferences: Preferences,
        readingDefaults: ReadingSettings = ReadingSettings(),
    ): AppSettings = AppSettings(
        appearance = decodeAppearance(preferences),
        reading = decodeReading(preferences, readingDefaults),
        download = decodeDownload(preferences),
        network = decodeNetwork(preferences),
        onboarding = decodeOnboarding(preferences),
        advanced = decodeAdvanced(preferences),
    )

    fun decodeAppearance(preferences: Preferences): AppearanceSettings {
        val defaults = AppearanceSettings()
        return AppearanceSettings(
            themeMode = preferences.enumOr(SettingsKeys.THEME_MODE, defaults.themeMode),
            language = preferences.enumOr(SettingsKeys.LANGUAGE, defaults.language),
            galleryTitleLines = preferences.intIn(
                SettingsKeys.GALLERY_TITLE_LINES,
                AppearanceSettings.GALLERY_TITLE_LINES_RANGE,
                defaults.galleryTitleLines,
            ),
            galleryColumns = preferences.intIn(
                SettingsKeys.GALLERY_COLUMNS,
                AppearanceSettings.GALLERY_COLUMNS_RANGE,
                defaults.galleryColumns,
            ),
            tagDisplayMode = preferences.enumOr(SettingsKeys.TAG_DISPLAY_MODE, defaults.tagDisplayMode),
        )
    }

    fun decodeReading(
        preferences: Preferences,
        defaults: ReadingSettings = ReadingSettings(),
    ): ReadingSettings {
        return ReadingSettings(
            pageTurningMode = preferences.enumOr(SettingsKeys.PAGE_TURNING_MODE, defaults.pageTurningMode),
            scaleMode = preferences.enumOr(SettingsKeys.SCALE_MODE, defaults.scaleMode),
            direction = preferences.enumOr(SettingsKeys.READING_DIRECTION, defaults.direction),
            brightnessPercent = preferences.intIn(
                SettingsKeys.READING_BRIGHTNESS,
                ReadingSettings.BRIGHTNESS_RANGE,
                defaults.brightnessPercent,
            ),
            keepScreenOn = preferences.booleanOr(SettingsKeys.READING_KEEP_SCREEN_ON, defaults.keepScreenOn),
            showStatusBar = preferences.booleanOr(SettingsKeys.READING_SHOW_STATUS_BAR, defaults.showStatusBar),
            volumeKeysTurnPage = preferences.booleanOr(SettingsKeys.READING_VOLUME_KEYS, defaults.volumeKeysTurnPage),
            preloadNextPage = preferences.booleanOr(SettingsKeys.READING_PRELOAD_NEXT, defaults.preloadNextPage),
            cacheLimitMb = preferences.intIn(
                SettingsKeys.READING_CACHE_LIMIT_MB,
                ReadingSettings.CACHE_LIMIT_RANGE,
                defaults.cacheLimitMb,
            ),
            autoTurnEnabled = preferences.booleanOr(
                SettingsKeys.READING_AUTO_TURN_ENABLED,
                defaults.autoTurnEnabled,
            ),
            autoTurnIntervalSeconds = preferences.intIn(
                SettingsKeys.READING_AUTO_TURN_INTERVAL_SECONDS,
                ReadingSettings.AUTO_TURN_INTERVAL_RANGE,
                defaults.autoTurnIntervalSeconds,
            ),
            pageTurnAnimation = preferences.enumOr(
                SettingsKeys.READING_PAGE_TURN_ANIMATION,
                defaults.pageTurnAnimation,
            ),
        )
    }

    fun decodeDownload(preferences: Preferences): DownloadSettings {
        val defaults = DownloadSettings()
        return DownloadSettings(
            concurrentTasks = preferences.intIn(
                SettingsKeys.DOWNLOAD_CONCURRENT_TASKS,
                DownloadSettings.CONCURRENT_TASK_RANGE,
                defaults.concurrentTasks,
            ),
            storageLocation = preferences.nullableString(SettingsKeys.DOWNLOAD_STORAGE_LOCATION),
            namingRule = preferences.enumOr(SettingsKeys.DOWNLOAD_NAMING_RULE, defaults.namingRule),
            defaultLabelId = preferences.positiveLongOr(
                SettingsKeys.DOWNLOAD_DEFAULT_LABEL_ID,
                defaults.defaultLabelId,
            ),
        )
    }

    fun decodeNetwork(preferences: Preferences): NetworkSettings {
        val defaults = NetworkSettings()
        val storedEndpoint = preferences.nullableString(SettingsKeys.NETWORK_DOH_ENDPOINT)
        val dohEndpoint = when (val validation = DohEndpointValidator.validate(storedEndpoint)) {
            is DohEndpointValidation.Valid -> validation.endpoint
            is DohEndpointValidation.Invalid -> defaults.dohEndpoint
        }
        return NetworkSettings(
            site = preferences.enumOr(SettingsKeys.NETWORK_SITE, defaults.site),
            imageSource = preferences.enumOr(SettingsKeys.NETWORK_IMAGE_SOURCE, defaults.imageSource),
            dohEnabled = preferences.booleanOr(SettingsKeys.NETWORK_DOH_ENABLED, defaults.dohEnabled),
            dohEndpoint = dohEndpoint,
            hostsOverrideEnabled = preferences.booleanOr(SettingsKeys.NETWORK_HOSTS_ENABLED, defaults.hostsOverrideEnabled),
            hostsOverrides = preferences.nullableString(SettingsKeys.NETWORK_HOSTS_OVERRIDES)
                ?.let { raw -> NetworkInputRules.parseHostsOverrides(raw).entries }
                ?: emptyList(),
            builtInHostsEnabled = preferences.booleanOr(SettingsKeys.NETWORK_BUILTIN_HOSTS_ENABLED, defaults.builtInHostsEnabled),
            proxyMode = preferences.enumOr(SettingsKeys.NETWORK_PROXY_MODE, defaults.proxyMode),
            proxyHost = preferences.nullableString(SettingsKeys.NETWORK_PROXY_HOST),
            proxyPort = preferences.portOrNull(SettingsKeys.NETWORK_PROXY_PORT),
        )
    }

    fun decodeOnboarding(preferences: Preferences): OnboardingSettings {
        val defaults = OnboardingSettings()
        return OnboardingSettings(
            consentVersion = preferences.nonNegativeIntOr(
                SettingsKeys.ONBOARDING_CONSENT_VERSION,
                defaults.consentVersion,
            ),
            securityLockEnabled = preferences.booleanOr(SettingsKeys.ONBOARDING_SECURITY_LOCK, defaults.securityLockEnabled),
            telemetryEnabled = preferences.booleanOr(SettingsKeys.ONBOARDING_TELEMETRY, defaults.telemetryEnabled),
            readerGuideSeen = preferences.booleanOr(SettingsKeys.ONBOARDING_READER_GUIDE_SEEN, defaults.readerGuideSeen),
        )
    }

    fun decodeAdvanced(preferences: Preferences): AdvancedSettings {
        val defaults = AdvancedSettings()
        return AdvancedSettings(
            verboseNetworkLogging = preferences.booleanOr(
                SettingsKeys.ADVANCED_VERBOSE_LOGGING,
                defaults.verboseNetworkLogging,
            ),
        )
    }
}

internal fun MutablePreferences.writeAppearance(settings: AppearanceSettings) {
    this[SettingsKeys.THEME_MODE] = settings.themeMode.name
    this[SettingsKeys.LANGUAGE] = settings.language.name
    this[SettingsKeys.GALLERY_TITLE_LINES] = settings.galleryTitleLines
    this[SettingsKeys.GALLERY_COLUMNS] = settings.galleryColumns
    this[SettingsKeys.TAG_DISPLAY_MODE] = settings.tagDisplayMode.name
}

internal fun MutablePreferences.writeReading(settings: ReadingSettings) {
    this[SettingsKeys.PAGE_TURNING_MODE] = settings.pageTurningMode.name
    this[SettingsKeys.SCALE_MODE] = settings.scaleMode.name
    this[SettingsKeys.READING_DIRECTION] = settings.direction.name
    this[SettingsKeys.READING_BRIGHTNESS] = settings.brightnessPercent
    this[SettingsKeys.READING_KEEP_SCREEN_ON] = settings.keepScreenOn
    this[SettingsKeys.READING_SHOW_STATUS_BAR] = settings.showStatusBar
    this[SettingsKeys.READING_VOLUME_KEYS] = settings.volumeKeysTurnPage
    this[SettingsKeys.READING_PRELOAD_NEXT] = settings.preloadNextPage
    this[SettingsKeys.READING_CACHE_LIMIT_MB] = settings.cacheLimitMb
    this[SettingsKeys.READING_AUTO_TURN_ENABLED] = settings.autoTurnEnabled
    this[SettingsKeys.READING_AUTO_TURN_INTERVAL_SECONDS] = settings.autoTurnIntervalSeconds
    this[SettingsKeys.READING_PAGE_TURN_ANIMATION] = settings.pageTurnAnimation.name
}

internal fun MutablePreferences.writeDownload(settings: DownloadSettings) {
    this[SettingsKeys.DOWNLOAD_CONCURRENT_TASKS] = settings.concurrentTasks
    val storageLocation = settings.storageLocation
    if (storageLocation != null) {
        this[SettingsKeys.DOWNLOAD_STORAGE_LOCATION] = storageLocation
    } else {
        remove(SettingsKeys.DOWNLOAD_STORAGE_LOCATION)
    }
    this[SettingsKeys.DOWNLOAD_NAMING_RULE] = settings.namingRule.name
    this[SettingsKeys.DOWNLOAD_DEFAULT_LABEL_ID] = settings.defaultLabelId
}

internal fun MutablePreferences.writeNetwork(settings: NetworkSettings) {
    this[SettingsKeys.NETWORK_SITE] = settings.site.name
    this[SettingsKeys.NETWORK_IMAGE_SOURCE] = settings.imageSource.name
    this[SettingsKeys.NETWORK_DOH_ENABLED] = settings.dohEnabled
    this[SettingsKeys.NETWORK_DOH_ENDPOINT] = settings.dohEndpoint
    this[SettingsKeys.NETWORK_HOSTS_ENABLED] = settings.hostsOverrideEnabled
    this[SettingsKeys.NETWORK_HOSTS_OVERRIDES] = NetworkInputRules.formatHostsOverrides(settings.hostsOverrides)
    this[SettingsKeys.NETWORK_BUILTIN_HOSTS_ENABLED] = settings.builtInHostsEnabled
    this[SettingsKeys.NETWORK_PROXY_MODE] = settings.proxyMode.name
    val proxyHost = settings.proxyHost
    if (proxyHost != null) {
        this[SettingsKeys.NETWORK_PROXY_HOST] = proxyHost
    } else {
        remove(SettingsKeys.NETWORK_PROXY_HOST)
    }
    val proxyPort = settings.proxyPort
    if (proxyPort != null) {
        this[SettingsKeys.NETWORK_PROXY_PORT] = proxyPort
    } else {
        remove(SettingsKeys.NETWORK_PROXY_PORT)
    }
}

internal fun MutablePreferences.writeOnboarding(settings: OnboardingSettings) {
    this[SettingsKeys.ONBOARDING_CONSENT_VERSION] = settings.consentVersion
    this[SettingsKeys.ONBOARDING_SECURITY_LOCK] = settings.securityLockEnabled
    this[SettingsKeys.ONBOARDING_TELEMETRY] = settings.telemetryEnabled
    this[SettingsKeys.ONBOARDING_READER_GUIDE_SEEN] = settings.readerGuideSeen
}

internal fun MutablePreferences.writeAdvanced(settings: AdvancedSettings) {
    this[SettingsKeys.ADVANCED_VERBOSE_LOGGING] = settings.verboseNetworkLogging
}

private fun Preferences.rawValue(key: Preferences.Key<*>): Any? = asMap()[key]

private fun Preferences.booleanOr(key: Preferences.Key<Boolean>, default: Boolean): Boolean =
    rawValue(key) as? Boolean ?: default

private fun Preferences.intIn(key: Preferences.Key<Int>, range: IntRange, default: Int): Int =
    (rawValue(key) as? Int)?.takeIf { it in range } ?: default

private fun Preferences.nonNegativeIntOr(key: Preferences.Key<Int>, default: Int): Int =
    intIn(key, 0..Int.MAX_VALUE, default)

private fun Preferences.positiveLongOr(key: Preferences.Key<Long>, default: Long): Long =
    (rawValue(key) as? Long)?.takeIf { it > 0L } ?: default

private fun Preferences.nullableString(key: Preferences.Key<String>): String? =
    (rawValue(key) as? String)?.trim()?.takeIf { it.isNotEmpty() }

private fun Preferences.portOrNull(key: Preferences.Key<Int>): Int? =
    (rawValue(key) as? Int)?.takeIf { it in NetworkSettings.PROXY_PORT_RANGE }

private inline fun <reified E : Enum<E>> Preferences.enumOr(key: Preferences.Key<String>, default: E): E {
    val stored = rawValue(key) as? String ?: return default
    return enumValues<E>().firstOrNull { it.name == stored } ?: default
}
