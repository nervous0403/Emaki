package com.emaki.core.testing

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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

/** In-memory [SettingsRepository] for feature and app tests; can simulate store write failures. */
class FakeSettingsRepository(initial: AppSettings = AppSettings()) : SettingsRepository {
    private val state = MutableStateFlow(initial)

    val current: AppSettings get() = state.value

    /** When set, every update/reset call throws this error without changing state. */
    var failUpdatesWith: Throwable? = null

    var updateCount: Int = 0
        private set

    override val settings: Flow<AppSettings> = state

    override val appearance: Flow<AppearanceSettings> =
        state.map { it.appearance }.distinctUntilChanged()

    override val reading: Flow<ReadingSettings> =
        state.map { it.reading }.distinctUntilChanged()

    override val download: Flow<DownloadSettings> =
        state.map { it.download }.distinctUntilChanged()

    override val network: Flow<NetworkSettings> =
        state.map { it.network }.distinctUntilChanged()

    override val onboarding: Flow<OnboardingSettings> =
        state.map { it.onboarding }.distinctUntilChanged()

    override val advanced: Flow<AdvancedSettings> =
        state.map { it.advanced }.distinctUntilChanged()

    override suspend fun updateAppearance(transform: (AppearanceSettings) -> AppearanceSettings) {
        maybeFail()
        updateCount += 1
        state.update { it.copy(appearance = transform(it.appearance)) }
    }

    override suspend fun updateReading(transform: (ReadingSettings) -> ReadingSettings) {
        maybeFail()
        updateCount += 1
        state.update { it.copy(reading = transform(it.reading)) }
    }

    override suspend fun updateDownload(transform: (DownloadSettings) -> DownloadSettings) {
        maybeFail()
        updateCount += 1
        state.update { it.copy(download = transform(it.download)) }
    }

    override suspend fun updateNetwork(transform: (NetworkSettings) -> NetworkSettings) {
        maybeFail()
        updateCount += 1
        state.update { it.copy(network = transform(it.network)) }
    }

    override suspend fun updateOnboarding(transform: (OnboardingSettings) -> OnboardingSettings) {
        maybeFail()
        updateCount += 1
        state.update { it.copy(onboarding = transform(it.onboarding)) }
    }

    override suspend fun updateAdvanced(transform: (AdvancedSettings) -> AdvancedSettings) {
        maybeFail()
        updateCount += 1
        state.update { it.copy(advanced = transform(it.advanced)) }
    }

    override suspend fun reset(group: SettingsGroup) {
        maybeFail()
        updateCount += 1
        state.update {
            when (group) {
                SettingsGroup.APPEARANCE -> it.copy(appearance = AppearanceSettings())
                SettingsGroup.READING -> it.copy(reading = ReadingSettings())
                SettingsGroup.DOWNLOAD -> it.copy(download = DownloadSettings())
                SettingsGroup.NETWORK -> it.copy(network = NetworkSettings())
                SettingsGroup.ONBOARDING -> it.copy(onboarding = OnboardingSettings())
                SettingsGroup.ADVANCED -> it.copy(advanced = AdvancedSettings())
            }
        }
    }

    private fun maybeFail() {
        failUpdatesWith?.let { throw it }
    }
}
