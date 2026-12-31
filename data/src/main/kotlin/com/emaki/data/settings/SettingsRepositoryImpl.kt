package com.emaki.data.settings

import com.emaki.core.preferences.AppPreferencesStore
import com.emaki.domain.settings.AdvancedSettings
import com.emaki.domain.settings.AppSettings
import com.emaki.domain.settings.AppearanceSettings
import com.emaki.domain.settings.DownloadSettings
import com.emaki.domain.settings.NetworkSettings
import com.emaki.domain.settings.OnboardingSettings
import com.emaki.domain.settings.ReadingSettings
import com.emaki.domain.settings.SettingsGroup
import com.emaki.domain.settings.SettingsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/**
 * DataStore-backed [SettingsRepository]. Every update runs as an atomic DataStore edit that
 * re-reads the current preferences before applying the transform, so concurrent writers never
 * lose each other's changes.
 */
class SettingsRepositoryImpl(
    private val store: AppPreferencesStore,
    private val readingDefaults: ReadingSettings = ReadingSettings(),
) : SettingsRepository {
    override val settings: Flow<AppSettings> = store.preferences
        .map { AppSettingsCodec.decode(it, readingDefaults) }
        .distinctUntilChanged()

    override val appearance: Flow<AppearanceSettings> = store.preferences
        .map(AppSettingsCodec::decodeAppearance)
        .distinctUntilChanged()

    override val reading: Flow<ReadingSettings> = store.preferences
        .map { AppSettingsCodec.decodeReading(it, readingDefaults) }
        .distinctUntilChanged()

    override val download: Flow<DownloadSettings> = store.preferences
        .map(AppSettingsCodec::decodeDownload)
        .distinctUntilChanged()

    override val network: Flow<NetworkSettings> = store.preferences
        .map(AppSettingsCodec::decodeNetwork)
        .distinctUntilChanged()

    override val onboarding: Flow<OnboardingSettings> = store.preferences
        .map(AppSettingsCodec::decodeOnboarding)
        .distinctUntilChanged()

    override val advanced: Flow<AdvancedSettings> = store.preferences
        .map(AppSettingsCodec::decodeAdvanced)
        .distinctUntilChanged()

    override suspend fun updateAppearance(transform: (AppearanceSettings) -> AppearanceSettings) {
        store.edit { preferences ->
            preferences.writeAppearance(transform(AppSettingsCodec.decodeAppearance(preferences)))
        }
    }

    override suspend fun updateReading(transform: (ReadingSettings) -> ReadingSettings) {
        store.edit { preferences ->
            preferences.writeReading(
                transform(AppSettingsCodec.decodeReading(preferences, readingDefaults)),
            )
        }
    }

    override suspend fun updateDownload(transform: (DownloadSettings) -> DownloadSettings) {
        store.edit { preferences ->
            preferences.writeDownload(transform(AppSettingsCodec.decodeDownload(preferences)))
        }
    }

    override suspend fun updateNetwork(transform: (NetworkSettings) -> NetworkSettings) {
        store.edit { preferences ->
            preferences.writeNetwork(transform(AppSettingsCodec.decodeNetwork(preferences)))
        }
    }

    override suspend fun updateOnboarding(transform: (OnboardingSettings) -> OnboardingSettings) {
        store.edit { preferences ->
            preferences.writeOnboarding(transform(AppSettingsCodec.decodeOnboarding(preferences)))
        }
    }

    override suspend fun updateAdvanced(transform: (AdvancedSettings) -> AdvancedSettings) {
        store.edit { preferences ->
            preferences.writeAdvanced(transform(AppSettingsCodec.decodeAdvanced(preferences)))
        }
    }

    override suspend fun reset(group: SettingsGroup) {
        store.edit { preferences ->
            when (group) {
                SettingsGroup.APPEARANCE -> preferences.writeAppearance(AppearanceSettings())
                SettingsGroup.READING -> preferences.writeReading(readingDefaults)
                SettingsGroup.DOWNLOAD -> preferences.writeDownload(DownloadSettings())
                SettingsGroup.NETWORK -> preferences.writeNetwork(NetworkSettings())
                SettingsGroup.ONBOARDING -> preferences.writeOnboarding(OnboardingSettings())
                SettingsGroup.ADVANCED -> preferences.writeAdvanced(AdvancedSettings())
            }
        }
    }
}
