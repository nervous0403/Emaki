package com.emaki.app

import android.app.Application
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.emaki.core.designsystem.theme.EmakiTheme
import com.emaki.core.designsystem.theme.FolioThemeMode
import com.emaki.domain.settings.SiteChoice
import com.emaki.domain.settings.ThemeMode
import com.emaki.feature.onboarding.AppLockScreen
import com.emaki.feature.onboarding.AppLockUiState
import com.emaki.feature.onboarding.LockChange
import com.emaki.feature.onboarding.LockFailure
import com.emaki.feature.onboarding.OnboardingActions
import com.emaki.feature.onboarding.OnboardingScreen
import com.emaki.feature.onboarding.OnboardingStep
import com.emaki.feature.onboarding.OnboardingUiState
import com.emaki.feature.onboarding.SecurityLockState
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, sdk = [36])
class OnboardingScreenshotTest {
    @get:Rule
    val composeRule = createComposeRule()

    // Consent

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun consentCompactPaper() = captureOnboarding(FolioThemeMode.Paper, "onboarding_consent_compact_paper.png", consentState())

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun consentCompactInk() = captureOnboarding(FolioThemeMode.Ink, "onboarding_consent_compact_ink.png", consentState())

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun consentCompactBlack() = captureOnboarding(FolioThemeMode.Black, "onboarding_consent_compact_black.png", consentState())

    // Site

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun siteCompactPaper() = captureOnboarding(FolioThemeMode.Paper, "onboarding_site_compact_paper.png", siteState())

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun siteCompactInk() = captureOnboarding(FolioThemeMode.Ink, "onboarding_site_compact_ink.png", siteState())

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun siteCompactBlack() = captureOnboarding(FolioThemeMode.Black, "onboarding_site_compact_black.png", siteState())

    // Appearance

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun appearanceCompactPaper() = captureOnboarding(
        FolioThemeMode.Paper,
        "onboarding_appearance_compact_paper.png",
        appearanceState(ThemeMode.PAPER),
    )

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun appearanceCompactInk() = captureOnboarding(
        FolioThemeMode.Ink,
        "onboarding_appearance_compact_ink.png",
        appearanceState(ThemeMode.INK),
    )

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun appearanceCompactBlack() = captureOnboarding(
        FolioThemeMode.Black,
        "onboarding_appearance_compact_black.png",
        appearanceState(ThemeMode.BLACK),
    )

    // Preferences

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun preferencesCompactPaper() = captureOnboarding(
        FolioThemeMode.Paper,
        "onboarding_preferences_compact_paper.png",
        preferencesState(),
    )

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun preferencesCompactInk() = captureOnboarding(
        FolioThemeMode.Ink,
        "onboarding_preferences_compact_ink.png",
        preferencesState(),
    )

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun preferencesCompactBlack() = captureOnboarding(
        FolioThemeMode.Black,
        "onboarding_preferences_compact_black.png",
        preferencesState(),
    )

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun onboardingLockErrorCompactPaper() = captureOnboarding(
        FolioThemeMode.Paper,
        "onboarding_lock_error_compact_paper.png",
        preferencesState().copy(
            securityLockEnabled = false,
            securityLockState = SecurityLockState.Failed(
                change = LockChange.ENABLE,
                reason = LockFailure.FAILED,
            ),
        ),
    )

    // Expanded

    @Test
    @Config(qualifiers = "zh-rCN-w1280dp-h800dp-xhdpi")
    fun consentExpandedPaper() = captureOnboarding(
        FolioThemeMode.Paper,
        "onboarding_consent_expanded_paper.png",
        consentState(),
        compact = false,
    )

    @Test
    @Config(qualifiers = "zh-rCN-w1280dp-h800dp-xhdpi")
    fun consentExpandedInk() = captureOnboarding(
        FolioThemeMode.Ink,
        "onboarding_consent_expanded_ink.png",
        consentState(),
        compact = false,
    )

    @Test
    @Config(qualifiers = "zh-rCN-w1280dp-h800dp-xhdpi")
    fun consentExpandedBlack() = captureOnboarding(
        FolioThemeMode.Black,
        "onboarding_consent_expanded_black.png",
        consentState(),
        compact = false,
    )

    // Security lock screen

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun lockCompactPaper() = captureLock(FolioThemeMode.Paper, "app_lock_compact_paper.png", AppLockUiState())

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun lockCompactInk() = captureLock(FolioThemeMode.Ink, "app_lock_compact_ink.png", AppLockUiState())

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun lockCompactBlack() = captureLock(FolioThemeMode.Black, "app_lock_compact_black.png", AppLockUiState())

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun lockErrorCompactPaper() = captureLock(
        FolioThemeMode.Paper,
        "app_lock_error_state_compact_paper.png",
        AppLockUiState(error = LockFailure.FAILED),
    )

    @Test
    @Config(qualifiers = "zh-rCN-w1280dp-h800dp-xhdpi")
    fun lockExpandedPaper() = captureLock(FolioThemeMode.Paper, "app_lock_expanded_paper.png", AppLockUiState())

    private fun consentState() = OnboardingUiState(
        loaded = true,
        step = OnboardingStep.CONSENT,
        consentAccepted = false,
    )

    private fun siteState() = OnboardingUiState(
        loaded = true,
        step = OnboardingStep.SITE,
        consentAccepted = true,
        site = SiteChoice.EXHENTAI,
    )

    private fun appearanceState(themeMode: ThemeMode) = OnboardingUiState(
        loaded = true,
        step = OnboardingStep.APPEARANCE,
        consentAccepted = true,
        themeMode = themeMode,
    )

    private fun preferencesState() = OnboardingUiState(
        loaded = true,
        step = OnboardingStep.PREFERENCES,
        consentAccepted = true,
        telemetryEnabled = true,
        securityLockEnabled = true,
    )

    private fun captureOnboarding(
        theme: FolioThemeMode,
        fileName: String,
        state: OnboardingUiState,
        compact: Boolean = true,
    ) {
        composeRule.setContent {
            EmakiTheme(themeMode = theme) {
                OnboardingScreen(
                    state = state,
                    actions = OnboardingActions(),
                    compact = compact,
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("src/test/screenshots/$fileName")
    }

    private fun captureLock(
        theme: FolioThemeMode,
        fileName: String,
        state: AppLockUiState,
    ) {
        composeRule.setContent {
            EmakiTheme(themeMode = theme) {
                AppLockScreen(state = state, onUnlock = {})
            }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("src/test/screenshots/$fileName")
    }
}
