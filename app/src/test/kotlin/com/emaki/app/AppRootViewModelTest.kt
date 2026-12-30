package com.emaki.app.startup

import com.emaki.core.testing.FakeAppLockAuthenticator
import com.emaki.core.testing.FakeSettingsRepository
import com.emaki.core.testing.MainDispatcherRule
import com.emaki.domain.security.LockAuthResult
import com.emaki.domain.settings.AppSettings
import com.emaki.domain.settings.AppLanguage
import com.emaki.domain.settings.AppearanceSettings
import com.emaki.domain.settings.OnboardingSettings
import com.emaki.domain.settings.ThemeMode
import com.emaki.feature.onboarding.LockFailure
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AppRootViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule(dispatcher)

    private fun acceptedSettings(
        lock: Boolean = false,
        theme: ThemeMode = ThemeMode.SYSTEM,
    ) = AppSettings(
        appearance = AppearanceSettings(themeMode = theme),
        onboarding = OnboardingSettings(
            consentVersion = OnboardingSettings.CURRENT_CONSENT_VERSION,
            securityLockEnabled = lock,
        ),
    )

    private fun createViewModel(
        repository: FakeSettingsRepository,
        authenticator: FakeAppLockAuthenticator = FakeAppLockAuthenticator(),
    ) = AppRootViewModel(repository, authenticator)

    @Test
    fun freshInstallOpensOnboardingGate() = runTest(dispatcher.scheduler) {
        val viewModel = createViewModel(FakeSettingsRepository())
        advanceUntilIdle()

        assertEquals(AppGate.ONBOARDING, viewModel.uiState.value.gate)
        assertEquals(0, viewModel.uiState.value.lockEpoch)
    }

    @Test
    fun acceptedConsentSkipsOnboardingAndAppliesThemeUpdates() = runTest(dispatcher.scheduler) {
        val repo = FakeSettingsRepository(acceptedSettings(theme = ThemeMode.INK))
        val viewModel = createViewModel(repo)
        advanceUntilIdle()

        assertEquals(AppGate.READY, viewModel.uiState.value.gate)
        assertEquals(ThemeMode.INK, viewModel.uiState.value.themeMode)

        repo.updateAppearance { it.copy(themeMode = ThemeMode.BLACK) }
        advanceUntilIdle()

        assertEquals(ThemeMode.BLACK, viewModel.uiState.value.themeMode)
        assertEquals(AppGate.READY, viewModel.uiState.value.gate)
    }

    @Test
    fun appearanceLanguageUpdatesArePublishedForLocaleRendering() = runTest(dispatcher.scheduler) {
        val repo = FakeSettingsRepository(acceptedSettings())
        val viewModel = createViewModel(repo)
        advanceUntilIdle()

        assertEquals(AppLanguage.SYSTEM, viewModel.uiState.value.language)

        repo.updateAppearance { it.copy(language = AppLanguage.EN) }
        advanceUntilIdle()
        assertEquals(AppLanguage.EN, viewModel.uiState.value.language)

        repo.updateAppearance { it.copy(language = AppLanguage.ZH_TW) }
        advanceUntilIdle()
        assertEquals(AppLanguage.ZH_TW, viewModel.uiState.value.language)
    }

    @Test
    fun galleryDisplaySettingsArePublishedForWaterfall() = runTest(dispatcher.scheduler) {
        val repo = FakeSettingsRepository(acceptedSettings())
        val viewModel = createViewModel(repo)
        advanceUntilIdle()

        assertEquals(1, viewModel.uiState.value.galleryTitleLines)
        assertEquals(0, viewModel.uiState.value.galleryColumns)

        repo.updateAppearance { it.copy(galleryTitleLines = 2, galleryColumns = 6) }
        advanceUntilIdle()

        assertEquals(2, viewModel.uiState.value.galleryTitleLines)
        assertEquals(6, viewModel.uiState.value.galleryColumns)
    }

    @Test
    fun outdatedConsentVersionRePromptsUntilCurrentVersionAccepted() = runTest(dispatcher.scheduler) {
        val previous = OnboardingSettings.CURRENT_CONSENT_VERSION - 1
        val repo = FakeSettingsRepository(
            AppSettings(onboarding = OnboardingSettings(consentVersion = previous)),
        )
        val viewModel = createViewModel(repo)
        advanceUntilIdle()
        assertEquals(AppGate.ONBOARDING, viewModel.uiState.value.gate)

        repo.updateOnboarding { it.copy(consentVersion = OnboardingSettings.CURRENT_CONSENT_VERSION) }
        advanceUntilIdle()

        assertEquals(AppGate.READY, viewModel.uiState.value.gate)
    }

    @Test
    fun securityLockColdStartLocksAndSuccessfulAuthenticationUnlocks() = runTest(dispatcher.scheduler) {
        val auth = FakeAppLockAuthenticator()
        val viewModel = createViewModel(FakeSettingsRepository(acceptedSettings(lock = true)), auth)
        advanceUntilIdle()

        val initial = viewModel.uiState.value
        assertEquals(AppGate.LOCKED, initial.gate)
        assertEquals(1, initial.lockEpoch)
        assertTrue(initial.securityLockEnabled)
        assertFalse(initial.lock.authenticating)

        viewModel.authenticate()
        advanceUntilIdle()

        assertEquals(AppGate.READY, viewModel.uiState.value.gate)
        assertEquals(1, auth.attempts)
        assertNull(viewModel.uiState.value.lock.error)
    }

    @Test
    fun failedAuthenticationStaysLockedShowsErrorAndAllowsRetry() = runTest(dispatcher.scheduler) {
        val auth = FakeAppLockAuthenticator()
        auth.enqueue(LockAuthResult.Failed, LockAuthResult.Succeeded)
        val viewModel = createViewModel(FakeSettingsRepository(acceptedSettings(lock = true)), auth)
        advanceUntilIdle()

        viewModel.authenticate()
        advanceUntilIdle()
        assertEquals(AppGate.LOCKED, viewModel.uiState.value.gate)
        assertEquals(LockFailure.FAILED, viewModel.uiState.value.lock.error)

        viewModel.authenticate()
        advanceUntilIdle()
        assertEquals(AppGate.READY, viewModel.uiState.value.gate)
        assertEquals(2, auth.attempts)
        assertNull(viewModel.uiState.value.lock.error)
    }

    @Test
    fun canceledUnavailableAndErrorStayLockedWithoutLockingOut() = runTest(dispatcher.scheduler) {
        val auth = FakeAppLockAuthenticator()
        auth.enqueue(
            LockAuthResult.Canceled,
            LockAuthResult.Unavailable,
            LockAuthResult.Error("vendor"),
        )
        val viewModel = createViewModel(FakeSettingsRepository(acceptedSettings(lock = true)), auth)
        advanceUntilIdle()

        viewModel.authenticate()
        advanceUntilIdle()
        assertEquals(LockFailure.CANCELED, viewModel.uiState.value.lock.error)
        assertEquals(AppGate.LOCKED, viewModel.uiState.value.gate)

        viewModel.authenticate()
        advanceUntilIdle()
        assertEquals(LockFailure.UNAVAILABLE, viewModel.uiState.value.lock.error)

        viewModel.authenticate()
        advanceUntilIdle()
        assertEquals(LockFailure.ERROR, viewModel.uiState.value.lock.error)
        assertEquals(0, viewModel.uiState.value.lock.lockoutRemainingSeconds)
        assertEquals(3, auth.attempts)
    }

    @Test
    fun authenticatorExceptionStaysLockedWithError() = runTest(dispatcher.scheduler) {
        val auth = FakeAppLockAuthenticator(onAuthenticate = { throw IllegalStateException("boom") })
        val viewModel = createViewModel(FakeSettingsRepository(acceptedSettings(lock = true)), auth)
        advanceUntilIdle()

        viewModel.authenticate()
        advanceUntilIdle()

        assertEquals(AppGate.LOCKED, viewModel.uiState.value.gate)
        assertEquals(LockFailure.ERROR, viewModel.uiState.value.lock.error)
        assertEquals(1, auth.attempts)
    }

    @Test
    fun repeatedFailuresTriggerTemporaryLockoutThenAllowRetry() = runTest(dispatcher.scheduler) {
        val auth = FakeAppLockAuthenticator()
        auth.enqueue(
            LockAuthResult.Failed,
            LockAuthResult.Failed,
            LockAuthResult.Failed,
            LockAuthResult.Failed,
            LockAuthResult.Failed,
            LockAuthResult.Succeeded,
        )
        val viewModel = createViewModel(FakeSettingsRepository(acceptedSettings(lock = true)), auth)
        advanceUntilIdle()

        repeat(5) { viewModel.authenticate() }
        val lockedOut = viewModel.uiState.value
        assertEquals(AppGate.LOCKED, lockedOut.gate)
        assertEquals(30, lockedOut.lock.lockoutRemainingSeconds)
        assertEquals(LockFailure.FAILED, lockedOut.lock.error)
        assertEquals(5, auth.attempts)

        viewModel.authenticate()
        assertEquals(5, auth.attempts)

        advanceTimeBy(1_000)
        runCurrent()
        assertEquals(29, viewModel.uiState.value.lock.lockoutRemainingSeconds)

        advanceTimeBy(29_000)
        runCurrent()
        val cleared = viewModel.uiState.value
        assertEquals(0, cleared.lock.lockoutRemainingSeconds)
        assertNull(cleared.lock.error)

        viewModel.authenticate()
        assertEquals(AppGate.READY, viewModel.uiState.value.gate)
        assertEquals(6, auth.attempts)
    }

    @Test
    fun returningFromBackgroundRelocksOnlyWhenEnabled() = runTest(dispatcher.scheduler) {
        val auth = FakeAppLockAuthenticator()
        val viewModel = createViewModel(FakeSettingsRepository(acceptedSettings(lock = true)), auth)
        advanceUntilIdle()
        assertEquals(AppGate.LOCKED, viewModel.uiState.value.gate)
        assertEquals(1, viewModel.uiState.value.lockEpoch)

        viewModel.authenticate()
        advanceUntilIdle()
        assertEquals(AppGate.READY, viewModel.uiState.value.gate)
        assertEquals(1, auth.attempts)

        viewModel.onAppBackgrounded()
        assertEquals(AppGate.LOCKED, viewModel.uiState.value.gate)
        assertEquals(2, viewModel.uiState.value.lockEpoch)

        viewModel.authenticate()
        advanceUntilIdle()
        assertEquals(AppGate.READY, viewModel.uiState.value.gate)

        viewModel.onAppBackgrounded()
        assertEquals(AppGate.LOCKED, viewModel.uiState.value.gate)
        assertEquals(3, viewModel.uiState.value.lockEpoch)

        val unlocked = createViewModel(FakeSettingsRepository(acceptedSettings(lock = false)))
        advanceUntilIdle()
        unlocked.onAppBackgrounded()
        assertEquals(AppGate.READY, unlocked.uiState.value.gate)
        assertEquals(0, unlocked.uiState.value.lockEpoch)
    }

    @Test
    fun backgroundDoesNotInterruptOnboarding() = runTest(dispatcher.scheduler) {
        val viewModel = createViewModel(FakeSettingsRepository())
        advanceUntilIdle()
        assertEquals(AppGate.ONBOARDING, viewModel.uiState.value.gate)

        viewModel.onAppBackgrounded()

        assertEquals(AppGate.ONBOARDING, viewModel.uiState.value.gate)
        assertEquals(0, viewModel.uiState.value.lockEpoch)
    }

    @Test
    fun completingOnboardingKeepsSessionUnlockedButColdStartRecreationLocksAgain() = runTest(dispatcher.scheduler) {
        val repo = FakeSettingsRepository()
        val viewModel = createViewModel(repo)
        advanceUntilIdle()
        assertEquals(AppGate.ONBOARDING, viewModel.uiState.value.gate)

        repo.updateOnboarding {
            it.copy(
                consentVersion = OnboardingSettings.CURRENT_CONSENT_VERSION,
                securityLockEnabled = true,
            )
        }
        advanceUntilIdle()
        assertEquals(AppGate.READY, viewModel.uiState.value.gate)
        assertTrue(viewModel.uiState.value.securityLockEnabled)

        // Simulated process recreation: a fresh ViewModel reads persisted settings and starts locked.
        val recreated = createViewModel(repo)
        advanceUntilIdle()
        assertEquals(AppGate.LOCKED, recreated.uiState.value.gate)
        assertEquals(1, recreated.uiState.value.lockEpoch)
    }

    @Test
    fun disablingSecurityLockClearsLockedGate() = runTest(dispatcher.scheduler) {
        val repo = FakeSettingsRepository(acceptedSettings(lock = true))
        val viewModel = createViewModel(repo)
        advanceUntilIdle()
        assertEquals(AppGate.LOCKED, viewModel.uiState.value.gate)

        repo.updateOnboarding { it.copy(securityLockEnabled = false) }
        advanceUntilIdle()

        assertEquals(AppGate.READY, viewModel.uiState.value.gate)
        assertFalse(viewModel.uiState.value.securityLockEnabled)
    }
}
