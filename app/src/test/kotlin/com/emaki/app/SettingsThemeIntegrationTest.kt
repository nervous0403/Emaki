package com.emaki.app

import com.emaki.app.startup.AppRootViewModel
import com.emaki.core.common.time.Clock
import com.emaki.core.testing.FakeAppLockAuthenticator
import com.emaki.core.testing.FakeAppUpdateRepository
import com.emaki.core.testing.FakeBackupRepository
import com.emaki.core.testing.FakeDiagnosticsPackageRepository
import com.emaki.core.testing.FakeDownloadMigrationRepository
import com.emaki.core.testing.FakeDownloadRepository
import com.emaki.core.testing.FakeMaintenanceRepository
import com.emaki.core.testing.FakeNetworkDiagnosticsRepository
import com.emaki.core.testing.FakeSettingsRepository
import com.emaki.core.testing.FakeSettingsTransferRepository
import com.emaki.core.testing.FakeUploaderBlockRepository
import com.emaki.core.testing.MainDispatcherRule
import com.emaki.domain.settings.AppSettings
import com.emaki.domain.settings.OnboardingSettings
import com.emaki.domain.settings.ThemeMode
import com.emaki.feature.settings.SettingsViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsThemeIntegrationTest {
    private val dispatcher = UnconfinedTestDispatcher()

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule(dispatcher)

    @Test
    fun appearanceSelectionInSettingsUpdatesAppThemeWithoutRestart() = runTest(dispatcher.scheduler) {
        val repository = FakeSettingsRepository(
            AppSettings(
                onboarding = OnboardingSettings(
                    consentVersion = OnboardingSettings.CURRENT_CONSENT_VERSION,
                ),
            ),
        )
        val rootViewModel = AppRootViewModel(repository, FakeAppLockAuthenticator())
        val settingsViewModel = SettingsViewModel(
            repository,
            FakeDownloadRepository(),
            FakeMaintenanceRepository(),
            FakeNetworkDiagnosticsRepository(),
            FakeSettingsTransferRepository(),
            FakeBackupRepository(),
            FakeDownloadMigrationRepository(),
            FakeUploaderBlockRepository(),
            FakeDiagnosticsPackageRepository(),
            FakeAppUpdateRepository(),
            Clock { 1_700_000_000_000L },
        )
        advanceUntilIdle()
        assertEquals(ThemeMode.SYSTEM, rootViewModel.uiState.value.themeMode)
        assertEquals(ThemeMode.SYSTEM, settingsViewModel.uiState.value.appearance.themeMode)

        settingsViewModel.selectTheme(ThemeMode.BLACK)
        advanceUntilIdle()

        assertEquals(ThemeMode.BLACK, settingsViewModel.uiState.value.appearance.themeMode)
        assertEquals(ThemeMode.BLACK, rootViewModel.uiState.value.themeMode)
        assertEquals(ThemeMode.BLACK, repository.current.appearance.themeMode)
    }
}
