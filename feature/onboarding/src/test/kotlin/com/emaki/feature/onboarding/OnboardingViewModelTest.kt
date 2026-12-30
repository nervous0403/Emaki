package com.emaki.feature.onboarding

import android.app.Application
import com.emaki.core.testing.FakeAppLockAuthenticator
import com.emaki.core.testing.FakeSettingsRepository
import com.emaki.core.testing.MainDispatcherRule
import com.emaki.domain.security.LockAuthResult
import com.emaki.domain.settings.AppSettings
import com.emaki.domain.settings.AppearanceSettings
import com.emaki.domain.settings.NetworkSettings
import com.emaki.domain.settings.OnboardingSettings
import com.emaki.domain.settings.SiteChoice
import com.emaki.domain.settings.ThemeMode
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [36])
class OnboardingViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule(dispatcher)

    private fun createViewModel(
        repository: FakeSettingsRepository = FakeSettingsRepository(),
        authenticator: FakeAppLockAuthenticator = FakeAppLockAuthenticator(),
    ) = OnboardingViewModel(repository, authenticator)

    @Test
    fun prefillsFromPersistedSettingsAndStartsAtConsent() = runTest(dispatcher.scheduler) {
        val repo = FakeSettingsRepository(
            AppSettings(
                appearance = AppearanceSettings(themeMode = ThemeMode.INK),
                network = NetworkSettings(site = SiteChoice.EXHENTAI),
                onboarding = OnboardingSettings(
                    consentVersion = 0,
                    securityLockEnabled = true,
                    telemetryEnabled = true,
                ),
            ),
        )
        val viewModel = createViewModel(repo)
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertTrue(state.loaded)
        assertEquals(OnboardingStep.CONSENT, state.step)
        assertFalse(state.consentAccepted)
        assertTrue(state.canContinue)
        assertFalse(state.canGoBack)
        assertEquals(ThemeMode.INK, state.themeMode)
        assertEquals(SiteChoice.EXHENTAI, state.site)
        assertTrue(state.telemetryEnabled)
        assertTrue(state.securityLockEnabled)
    }

    @Test
    fun consentIsGrantedByContinueAndStepsNavigateForwardAndBack() = runTest(dispatcher.scheduler) {
        val viewModel = createViewModel()
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.consentAccepted)
        assertTrue(viewModel.uiState.value.canContinue)
        viewModel.onNext()
        assertTrue(viewModel.uiState.value.consentAccepted)
        assertEquals(OnboardingStep.SITE, viewModel.uiState.value.step)
        assertTrue(viewModel.uiState.value.canGoBack)
        viewModel.onNext()
        assertEquals(OnboardingStep.APPEARANCE, viewModel.uiState.value.step)
        viewModel.onNext()
        assertEquals(OnboardingStep.PREFERENCES, viewModel.uiState.value.step)
        assertTrue(viewModel.uiState.value.step.isLast)
        viewModel.onNext()
        assertEquals(OnboardingStep.PREFERENCES, viewModel.uiState.value.step)

        viewModel.onBack()
        assertEquals(OnboardingStep.APPEARANCE, viewModel.uiState.value.step)
        viewModel.onBack()
        assertEquals(OnboardingStep.SITE, viewModel.uiState.value.step)
        viewModel.onBack()
        assertEquals(OnboardingStep.CONSENT, viewModel.uiState.value.step)
        viewModel.onBack()
        assertEquals(OnboardingStep.CONSENT, viewModel.uiState.value.step)
    }

    @Test
    fun siteThemeAndTelemetrySelectionsPersistImmediately() = runTest(dispatcher.scheduler) {
        val repo = FakeSettingsRepository()
        val viewModel = createViewModel(repo)
        advanceUntilIdle()

        viewModel.onSelectSite(SiteChoice.EXHENTAI)
        viewModel.onSelectTheme(ThemeMode.BLACK)
        viewModel.onTelemetryChange(true)
        advanceUntilIdle()

        assertEquals(SiteChoice.EXHENTAI, viewModel.uiState.value.site)
        assertEquals(ThemeMode.BLACK, viewModel.uiState.value.themeMode)
        assertTrue(viewModel.uiState.value.telemetryEnabled)
        assertEquals(SiteChoice.EXHENTAI, repo.current.network.site)
        assertEquals(ThemeMode.BLACK, repo.current.appearance.themeMode)
        assertTrue(repo.current.onboarding.telemetryEnabled)
    }

    @Test
    fun finishRequiresLastStepAndPersistsCurrentConsentVersion() = runTest(dispatcher.scheduler) {
        val repo = FakeSettingsRepository()
        val viewModel = createViewModel(repo)
        advanceUntilIdle()

        viewModel.onTelemetryChange(true)
        viewModel.onFinish()
        advanceUntilIdle()
        assertEquals(0, repo.current.onboarding.consentVersion)

        viewModel.onNext()
        viewModel.onNext()
        viewModel.onNext()
        assertEquals(OnboardingStep.PREFERENCES, viewModel.uiState.value.step)
        viewModel.onFinish()
        advanceUntilIdle()

        assertEquals(OnboardingSettings.CURRENT_CONSENT_VERSION, repo.current.onboarding.consentVersion)
        assertFalse(repo.current.onboarding.requiresConsent)
        assertTrue(repo.current.onboarding.telemetryEnabled)
        assertFalse(viewModel.uiState.value.finishing)
    }

    @Test
    fun finishWithoutCompletingConsentStepIsRejected() = runTest(dispatcher.scheduler) {
        val repo = FakeSettingsRepository()
        val viewModel = createViewModel(repo)
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.consentAccepted)
        viewModel.onFinish()
        advanceUntilIdle()
        assertEquals(0, repo.current.onboarding.consentVersion)
        assertTrue(repo.current.onboarding.requiresConsent)

        viewModel.onNext()
        assertTrue(viewModel.uiState.value.consentAccepted)
        assertEquals(OnboardingStep.SITE, viewModel.uiState.value.step)
    }

    @Test
    fun enablingSecurityLockRequiresTwoSuccessfulVerifications() = runTest(dispatcher.scheduler) {
        val first = CompletableDeferred<LockAuthResult>()
        val second = CompletableDeferred<LockAuthResult>()
        val queued = ArrayDeque<CompletableDeferred<LockAuthResult>>(listOf(first, second))
        val auth = FakeAppLockAuthenticator()
        auth.onAuthenticate = { queued.removeFirst().await() }
        val repo = FakeSettingsRepository()
        val viewModel = createViewModel(repo, auth)
        advanceUntilIdle()

        viewModel.onSecurityLockChange(true)
        assertEquals(
            SecurityLockState.Verifying(LockChange.ENABLE, round = 1, totalRounds = 2),
            viewModel.uiState.value.securityLockState,
        )
        assertTrue(viewModel.uiState.value.lockBusy)
        assertEquals(1, auth.attempts)

        first.complete(LockAuthResult.Succeeded)
        advanceUntilIdle()
        assertEquals(
            SecurityLockState.Verifying(LockChange.ENABLE, round = 2, totalRounds = 2),
            viewModel.uiState.value.securityLockState,
        )
        assertEquals(2, auth.attempts)
        assertFalse(viewModel.uiState.value.securityLockEnabled)
        assertFalse(repo.current.onboarding.securityLockEnabled)

        second.complete(LockAuthResult.Succeeded)
        advanceUntilIdle()
        assertEquals(SecurityLockState.Idle, viewModel.uiState.value.securityLockState)
        assertTrue(viewModel.uiState.value.securityLockEnabled)
        assertTrue(repo.current.onboarding.securityLockEnabled)
    }

    @Test
    fun enablingSecurityLockStopsOnFailureAndRetryRestartsBothRounds() = runTest(dispatcher.scheduler) {
        val auth = FakeAppLockAuthenticator()
        auth.enqueue(
            LockAuthResult.Succeeded,
            LockAuthResult.Failed,
            LockAuthResult.Succeeded,
            LockAuthResult.Succeeded,
        )
        val repo = FakeSettingsRepository()
        val viewModel = createViewModel(repo, auth)
        advanceUntilIdle()

        viewModel.onSecurityLockChange(true)
        advanceUntilIdle()
        assertEquals(
            SecurityLockState.Failed(LockChange.ENABLE, LockFailure.FAILED),
            viewModel.uiState.value.securityLockState,
        )
        assertFalse(viewModel.uiState.value.securityLockEnabled)
        assertEquals(2, auth.attempts)

        viewModel.onRetrySecurityLock()
        advanceUntilIdle()
        assertEquals(SecurityLockState.Idle, viewModel.uiState.value.securityLockState)
        assertTrue(viewModel.uiState.value.securityLockEnabled)
        assertTrue(repo.current.onboarding.securityLockEnabled)
        assertEquals(4, auth.attempts)
    }

    @Test
    fun disablingSecurityLockRequiresOneVerification() = runTest(dispatcher.scheduler) {
        val auth = FakeAppLockAuthenticator()
        auth.enqueue(LockAuthResult.Failed, LockAuthResult.Succeeded)
        val repo = FakeSettingsRepository(
            AppSettings(onboarding = OnboardingSettings(securityLockEnabled = true)),
        )
        val viewModel = createViewModel(repo, auth)
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.securityLockEnabled)

        viewModel.onSecurityLockChange(false)
        advanceUntilIdle()
        assertEquals(
            SecurityLockState.Failed(LockChange.DISABLE, LockFailure.FAILED),
            viewModel.uiState.value.securityLockState,
        )
        assertTrue(viewModel.uiState.value.securityLockEnabled)
        assertEquals(1, auth.attempts)

        viewModel.onRetrySecurityLock()
        advanceUntilIdle()
        assertEquals(SecurityLockState.Idle, viewModel.uiState.value.securityLockState)
        assertFalse(viewModel.uiState.value.securityLockEnabled)
        assertFalse(repo.current.onboarding.securityLockEnabled)
        assertEquals(2, auth.attempts)
    }

    @Test
    fun lockVerificationMapsEveryFailureReasonWithoutChangingSetting() = runTest(dispatcher.scheduler) {
        val cases = listOf(
            LockAuthResult.Failed to LockFailure.FAILED,
            LockAuthResult.Canceled to LockFailure.CANCELED,
            LockAuthResult.Unavailable to LockFailure.UNAVAILABLE,
            LockAuthResult.Error("boom") to LockFailure.ERROR,
        )
        for ((result, expected) in cases) {
            val auth = FakeAppLockAuthenticator()
            auth.enqueue(result)
            val repo = FakeSettingsRepository()
            val viewModel = createViewModel(repo, auth)
            advanceUntilIdle()

            viewModel.onSecurityLockChange(true)
            advanceUntilIdle()

            assertEquals(
                SecurityLockState.Failed(LockChange.ENABLE, expected),
                viewModel.uiState.value.securityLockState,
            )
            assertFalse(viewModel.uiState.value.securityLockEnabled)
            assertFalse(repo.current.onboarding.securityLockEnabled)
            assertEquals(1, auth.attempts)
        }
    }

    @Test
    fun authenticatorExceptionIsReportedAsError() = runTest(dispatcher.scheduler) {
        val auth = FakeAppLockAuthenticator(
            onAuthenticate = { throw IllegalStateException("prompt crashed") },
        )
        val viewModel = createViewModel(authenticator = auth)
        advanceUntilIdle()

        viewModel.onSecurityLockChange(true)
        advanceUntilIdle()

        assertEquals(
            SecurityLockState.Failed(LockChange.ENABLE, LockFailure.ERROR),
            viewModel.uiState.value.securityLockState,
        )
        assertFalse(viewModel.uiState.value.securityLockEnabled)
    }

    @Test
    fun saveFailuresSurfaceNoticeAndKeepConsentUnchanged() = runTest(dispatcher.scheduler) {
        val repo = FakeSettingsRepository()
        val viewModel = createViewModel(repo)
        advanceUntilIdle()
        viewModel.onNext()
        viewModel.onNext()
        viewModel.onNext()

        repo.failUpdatesWith = IOException("disk full")
        viewModel.onFinish()
        advanceUntilIdle()
        assertEquals(OnboardingNotice.SAVE_FAILED, viewModel.uiState.value.notice)
        assertFalse(viewModel.uiState.value.finishing)
        assertEquals(0, repo.current.onboarding.consentVersion)
        viewModel.onDismissNotice()
        assertNull(viewModel.uiState.value.notice)

        repo.failUpdatesWith = null
        viewModel.onFinish()
        advanceUntilIdle()
        assertEquals(
            OnboardingSettings.CURRENT_CONSENT_VERSION,
            repo.current.onboarding.consentVersion,
        )
        assertNull(viewModel.uiState.value.notice)
    }

    @Test
    fun selectionSaveFailureShowsNotice() = runTest(dispatcher.scheduler) {
        val repo = FakeSettingsRepository()
        repo.failUpdatesWith = IOException("disk full")
        val viewModel = createViewModel(repo)
        advanceUntilIdle()

        viewModel.onSelectSite(SiteChoice.EXHENTAI)
        advanceUntilIdle()

        assertEquals(OnboardingNotice.SAVE_FAILED, viewModel.uiState.value.notice)
        assertEquals(SiteChoice.EHENTAI, repo.current.network.site)
    }
}
