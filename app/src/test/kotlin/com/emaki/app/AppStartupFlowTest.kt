package com.emaki.app

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.material3.Text
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.emaki.app.startup.AppRootViewModel
import com.emaki.app.ui.EmakiRoot
import com.emaki.app.ui.toFolioThemeMode
import com.emaki.core.designsystem.theme.EmakiTheme
import com.emaki.core.testing.FakeAppLockAuthenticator
import com.emaki.core.testing.FakeSettingsRepository
import com.emaki.core.testing.MainDispatcherRule
import com.emaki.domain.security.LockAuthResult
import com.emaki.domain.settings.AppSettings
import com.emaki.domain.settings.OnboardingSettings
import com.emaki.feature.onboarding.OnboardingRoute
import com.emaki.feature.onboarding.OnboardingViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [36], qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
class AppStartupFlowTest {
    private val dispatcher = UnconfinedTestDispatcher()

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule(dispatcher)

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private fun setRoot(
        repo: FakeSettingsRepository,
        auth: FakeAppLockAuthenticator,
    ): AppRootViewModel {
        val rootViewModel = AppRootViewModel(repo, auth)
        val onboardingViewModel = OnboardingViewModel(repo, auth)
        composeRule.setContent {
            val rootState by rootViewModel.uiState.collectAsState()
            EmakiTheme(themeMode = rootState.themeMode.toFolioThemeMode()) {
                EmakiRoot(
                    state = rootState,
                    onUnlock = rootViewModel::authenticate,
                    onboardingContent = {
                        OnboardingRoute(viewModel = onboardingViewModel, onExitApp = {})
                    },
                ) {
                    Text("主界面内容")
                }
            }
        }
        composeRule.waitForIdle()
        return rootViewModel
    }

    @Test
    fun freshInstallMustCompleteOnboardingBeforeMainContentAppears() {
        val repo = FakeSettingsRepository()
        setRoot(repo, FakeAppLockAuthenticator())

        composeRule.onNodeWithText("主界面内容").assertDoesNotExist()
        composeRule.onNodeWithText("欢迎来到 Emaki").assertExists()

        composeRule.onNodeWithTag("onboarding_next").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("选择站点").assertExists()
        composeRule.onNodeWithTag("onboarding_next").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("选择外观").assertExists()
        composeRule.onNodeWithTag("onboarding_next").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("隐私与安全").assertExists()
        composeRule.onNodeWithTag("onboarding_finish").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText("主界面内容").assertExists()
        composeRule.onNodeWithText("欢迎来到 Emaki").assertDoesNotExist()
        assertEquals(
            OnboardingSettings.CURRENT_CONSENT_VERSION,
            repo.current.onboarding.consentVersion,
        )
    }

    @Test
    fun enabledSecurityLockBlocksColdStartUntilAuthenticationSucceeds() {
        val repo = FakeSettingsRepository(
            AppSettings(
                onboarding = OnboardingSettings(
                    consentVersion = OnboardingSettings.CURRENT_CONSENT_VERSION,
                    securityLockEnabled = true,
                ),
            ),
        )
        val auth = FakeAppLockAuthenticator()
        auth.enqueue(LockAuthResult.Failed, LockAuthResult.Succeeded)
        setRoot(repo, auth)

        composeRule.onNodeWithText("主界面内容").assertDoesNotExist()
        composeRule.onNodeWithTag("app_lock_screen").assertExists()
        composeRule.onNodeWithTag("app_lock_error").assertExists()
        assertEquals(1, auth.attempts)

        composeRule.onNodeWithTag("app_lock_unlock").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText("主界面内容").assertExists()
        composeRule.onNodeWithTag("app_lock_screen").assertDoesNotExist()
        assertEquals(2, auth.attempts)
    }
}
