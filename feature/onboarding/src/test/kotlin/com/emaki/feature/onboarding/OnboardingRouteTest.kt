package com.emaki.feature.onboarding

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.emaki.core.designsystem.theme.EmakiTheme
import com.emaki.core.designsystem.theme.FolioThemeMode
import com.emaki.core.testing.FakeAppLockAuthenticator
import com.emaki.core.testing.FakeSettingsRepository
import com.emaki.core.testing.MainDispatcherRule
import com.emaki.domain.security.LockAuthResult
import com.emaki.domain.settings.OnboardingSettings
import com.emaki.domain.settings.SiteChoice
import com.emaki.domain.settings.ThemeMode
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [36], qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
class OnboardingRouteTest {
    private val dispatcher = UnconfinedTestDispatcher()

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule(dispatcher)

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private fun setRoute(
        repo: FakeSettingsRepository = FakeSettingsRepository(),
        auth: FakeAppLockAuthenticator = FakeAppLockAuthenticator(),
        onExit: () -> Unit = {},
    ) {
        val viewModel = OnboardingViewModel(repo, auth)
        composeRule.setContent {
            EmakiTheme(themeMode = FolioThemeMode.Paper) {
                OnboardingRoute(viewModel = viewModel, onExitApp = onExit)
            }
        }
        composeRule.waitForIdle()
    }

    @Test
    fun freshInstallWalksThroughStepsAndPersistsChoicesAndConsent() {
        val repo = FakeSettingsRepository()
        val auth = FakeAppLockAuthenticator()
        setRoute(repo, auth)

        composeRule.onNodeWithText("欢迎来到 Emaki").assertExists()
        composeRule.onNodeWithTag("onboarding_step").assertTextContains("1 / 4")

        composeRule.onNodeWithTag("onboarding_next").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText("选择站点").assertExists()
        composeRule.onNodeWithTag("onboarding_step").assertTextContains("2 / 4")
        composeRule.onNodeWithTag("onboarding_site_exhentai").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("onboarding_site_exhentai").assertIsSelected()
        assertEquals(SiteChoice.EXHENTAI, repo.current.network.site)

        composeRule.onNodeWithTag("onboarding_next").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("选择外观").assertExists()
        composeRule.onNodeWithTag("onboarding_theme_ink").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("onboarding_theme_ink").assertIsSelected()
        assertEquals(ThemeMode.INK, repo.current.appearance.themeMode)

        composeRule.onNodeWithTag("onboarding_next").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("隐私与安全").assertExists()
        composeRule.onNodeWithTag("onboarding_telemetry_switch").performClick()
        composeRule.waitForIdle()
        assertTrue(repo.current.onboarding.telemetryEnabled)

        composeRule.onNodeWithTag("onboarding_lock_switch").performClick()
        composeRule.waitForIdle()
        assertTrue(repo.current.onboarding.securityLockEnabled)
        assertEquals(2, auth.attempts)

        composeRule.onNodeWithTag("onboarding_finish").performClick()
        composeRule.waitForIdle()
        assertEquals(
            OnboardingSettings.CURRENT_CONSENT_VERSION,
            repo.current.onboarding.consentVersion,
        )
    }

    @Test
    fun backButtonAndSystemBackReturnToPreviousStep() {
        val repo = FakeSettingsRepository()
        setRoute(repo)

        composeRule.onNodeWithTag("onboarding_back").assertDoesNotExist()
        composeRule.onNodeWithTag("onboarding_next").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("选择站点").assertExists()

        composeRule.onNodeWithTag("onboarding_back").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("欢迎来到 Emaki").assertExists()

        composeRule.onNodeWithTag("onboarding_next").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("选择站点").assertExists()

        composeRule.runOnUiThread {
            composeRule.activity.onBackPressedDispatcher.onBackPressed()
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("欢迎来到 Emaki").assertExists()
        assertFalse(composeRule.activity.isFinishing)
    }

    @Test
    fun securityLockFailureShowsRetryAndKeepsLockDisabled() {
        val repo = FakeSettingsRepository()
        val auth = FakeAppLockAuthenticator()
        auth.enqueue(LockAuthResult.Failed, LockAuthResult.Succeeded, LockAuthResult.Succeeded)
        setRoute(repo, auth)

        composeRule.onNodeWithTag("onboarding_next").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("onboarding_next").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("onboarding_next").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("隐私与安全").assertExists()

        composeRule.onNodeWithTag("onboarding_lock_switch").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("onboarding_lock_error").assertExists()
        composeRule.onNodeWithText("验证未通过，安全锁未更改。").assertExists()
        assertFalse(repo.current.onboarding.securityLockEnabled)

        composeRule.onNodeWithTag("onboarding_lock_retry").performClick()
        composeRule.waitForIdle()
        assertTrue(repo.current.onboarding.securityLockEnabled)
        composeRule.onNodeWithTag("onboarding_lock_error").assertDoesNotExist()
        assertEquals(3, auth.attempts)
    }

    @Test
    fun declineExitsApp() {
        var exits = 0
        setRoute(onExit = { exits += 1 })

        composeRule.onNodeWithTag("onboarding_decline").performClick()
        composeRule.waitForIdle()

        assertEquals(1, exits)
    }
}
