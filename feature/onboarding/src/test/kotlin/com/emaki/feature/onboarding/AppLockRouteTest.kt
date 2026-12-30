package com.emaki.feature.onboarding

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.emaki.core.designsystem.theme.EmakiTheme
import com.emaki.core.designsystem.theme.FolioThemeMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [36], qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
class AppLockRouteTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun autoPromptsOncePerLockEpochAndConsumesBackPresses() {
        var unlocks = 0
        var epoch by mutableIntStateOf(1)
        composeRule.setContent {
            EmakiTheme(themeMode = FolioThemeMode.Paper) {
                AppLockRoute(
                    state = AppLockUiState(),
                    lockEpoch = epoch,
                    onUnlock = { unlocks += 1 },
                )
            }
        }
        composeRule.waitForIdle()
        assertEquals(1, unlocks)

        composeRule.runOnUiThread {
            composeRule.activity.onBackPressedDispatcher.onBackPressed()
        }
        composeRule.waitForIdle()
        assertFalse(composeRule.activity.isFinishing)
        composeRule.onNodeWithTag("app_lock_screen").assertExists()

        composeRule.onNodeWithTag("app_lock_unlock").performClick()
        composeRule.waitForIdle()
        assertEquals(2, unlocks)

        epoch = 2
        composeRule.waitForIdle()
        assertEquals(3, unlocks)
    }

    @Test
    fun lockScreenShowsFailureLockoutAndDisablesUnlock() {
        var unlocks = 0
        var state by mutableStateOf(AppLockUiState(error = LockFailure.FAILED))
        composeRule.setContent {
            EmakiTheme(themeMode = FolioThemeMode.Paper) {
                AppLockScreen(state = state, onUnlock = { unlocks += 1 })
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("app_lock_error").assertExists()
        composeRule.onNodeWithText("验证未通过，请重试。").assertExists()
        composeRule.onNodeWithTag("app_lock_unlock").performClick()
        composeRule.waitForIdle()
        assertEquals(1, unlocks)

        state = AppLockUiState(lockoutRemainingSeconds = 12, error = LockFailure.FAILED)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("app_lock_lockout").assertExists()
        composeRule.onNodeWithText("尝试次数过多，请在 12 秒后重试。").assertExists()
        composeRule.onNodeWithTag("app_lock_unlock").performClick()
        composeRule.waitForIdle()
        assertEquals(1, unlocks)

        state = AppLockUiState(authenticating = true)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("app_lock_lockout").assertDoesNotExist()
        composeRule.onNodeWithText("正在验证…").assertExists()
        composeRule.onNodeWithTag("app_lock_unlock").performClick()
        composeRule.waitForIdle()
        assertEquals(1, unlocks)
    }
}
