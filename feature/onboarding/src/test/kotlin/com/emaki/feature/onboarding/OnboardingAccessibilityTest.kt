package com.emaki.feature.onboarding

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.emaki.core.designsystem.theme.EmakiTheme
import com.emaki.core.designsystem.theme.FolioThemeMode
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [36], qualifiers = "zh-rCN-w390dp-h844dp-xhdpi", fontScale = 1.5f)
class OnboardingAccessibilityTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun largeFontScaleKeepsEveryStepScrollableAndActionsReachable() {
        var state by mutableStateOf(
            OnboardingUiState(loaded = true, step = OnboardingStep.CONSENT),
        )
        var nextClicks = 0
        var finishClicks = 0
        composeRule.setContent {
            EmakiTheme(themeMode = FolioThemeMode.Paper) {
                OnboardingScreen(
                    state = state,
                    actions = OnboardingActions(
                        onNext = { nextClicks += 1 },
                        onFinish = { finishClicks += 1 },
                    ),
                    compact = true,
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("欢迎来到 Emaki").assertExists()
        composeRule.onNodeWithTag("onboarding_next").performClick()
        composeRule.waitForIdle()
        assertEquals(1, nextClicks)

        state = OnboardingUiState(
            loaded = true,
            step = OnboardingStep.PREFERENCES,
            consentAccepted = true,
        )
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("onboarding_lock_switch").performScrollTo().assertExists()
        composeRule.onNodeWithTag("onboarding_finish").assertExists()
        composeRule.onNodeWithTag("onboarding_finish").performClick()
        composeRule.waitForIdle()
        assertEquals(1, finishClicks)
    }
}
