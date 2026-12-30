package com.emaki.domain.settings

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

enum class SettingsGroup {
    APPEARANCE,
    READING,
    DOWNLOAD,
    NETWORK,
    ONBOARDING,
    ADVANCED,
}

/**
 * Typed app settings. Consumers collect the specific group flow they depend on so a change in one
 * group never notifies unrelated consumers; writes go through group-scoped read-modify-write
 * updates and reset only touches the requested group.
 */
interface SettingsRepository {
    val settings: Flow<AppSettings>

    val appearance: Flow<AppearanceSettings>

    val reading: Flow<ReadingSettings>

    val download: Flow<DownloadSettings>

    val network: Flow<NetworkSettings>

    val onboarding: Flow<OnboardingSettings>

    val advanced: Flow<AdvancedSettings>

    suspend fun updateAppearance(transform: (AppearanceSettings) -> AppearanceSettings)

    suspend fun updateReading(transform: (ReadingSettings) -> ReadingSettings)

    suspend fun updateDownload(transform: (DownloadSettings) -> DownloadSettings)

    suspend fun updateNetwork(transform: (NetworkSettings) -> NetworkSettings)

    suspend fun updateOnboarding(transform: (OnboardingSettings) -> OnboardingSettings)

    suspend fun updateAdvanced(transform: (AdvancedSettings) -> AdvancedSettings)

    suspend fun reset(group: SettingsGroup)
}

/** No-op read-only settings source used as the default when a consumer only needs default values. */
object EmptySettingsRepository : SettingsRepository {
    private val defaults = AppSettings()

    override val settings: Flow<AppSettings> = flowOf(defaults)

    override val appearance: Flow<AppearanceSettings> = flowOf(defaults.appearance)

    override val reading: Flow<ReadingSettings> = flowOf(defaults.reading)

    override val download: Flow<DownloadSettings> = flowOf(defaults.download)

    override val network: Flow<NetworkSettings> = flowOf(defaults.network)

    override val onboarding: Flow<OnboardingSettings> = flowOf(defaults.onboarding)

    override val advanced: Flow<AdvancedSettings> = flowOf(defaults.advanced)

    override suspend fun updateAppearance(transform: (AppearanceSettings) -> AppearanceSettings) = Unit

    override suspend fun updateReading(transform: (ReadingSettings) -> ReadingSettings) = Unit

    override suspend fun updateDownload(transform: (DownloadSettings) -> DownloadSettings) = Unit

    override suspend fun updateNetwork(transform: (NetworkSettings) -> NetworkSettings) = Unit

    override suspend fun updateOnboarding(transform: (OnboardingSettings) -> OnboardingSettings) = Unit

    override suspend fun updateAdvanced(transform: (AdvancedSettings) -> AdvancedSettings) = Unit

    override suspend fun reset(group: SettingsGroup) = Unit
}
