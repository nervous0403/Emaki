package com.emaki.app

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import com.emaki.app.startup.AppGate
import com.emaki.app.startup.AppRootUiState
import com.emaki.app.ui.EmakiRoot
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
class EmakiRootTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun gatesSwitchExclusivelyBetweenLoadingOnboardingLockAndMain() {
        var state by mutableStateOf(AppRootUiState(gate = AppGate.LOADING))
        var unlocks = 0
        composeRule.setContent {
            EmakiTheme(themeMode = FolioThemeMode.Paper) {
                EmakiRoot(
                    state = state,
                    onUnlock = { unlocks += 1 },
                    onboardingContent = { Text("引导页内容") },
                    content = { Text("主界面内容") },
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("app_root_loading").assertExists()
        composeRule.onNodeWithText("引导页内容").assertDoesNotExist()
        composeRule.onNodeWithText("主界面内容").assertDoesNotExist()

        state = AppRootUiState(gate = AppGate.ONBOARDING, themeMode = state.themeMode)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("引导页内容").assertExists()
        composeRule.onNodeWithText("主界面内容").assertDoesNotExist()
        composeRule.onNodeWithTag("app_root_loading").assertDoesNotExist()

        state = AppRootUiState(
            gate = AppGate.LOCKED,
            securityLockEnabled = true,
            lockEpoch = 1,
        )
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("app_lock_screen").assertExists()
        composeRule.onNodeWithText("引导页内容").assertDoesNotExist()
        composeRule.onNodeWithText("主界面内容").assertDoesNotExist()
        assertEquals(1, unlocks)

        composeRule.runOnUiThread {
            composeRule.activity.onBackPressedDispatcher.onBackPressed()
        }
        composeRule.waitForIdle()
        assertFalse(composeRule.activity.isFinishing)
        composeRule.onNodeWithText("主界面内容").assertDoesNotExist()

        state = AppRootUiState(gate = AppGate.READY, securityLockEnabled = true)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("主界面内容").assertExists()
        composeRule.onNodeWithTag("app_lock_screen").assertDoesNotExist()
        composeRule.onNodeWithText("引导页内容").assertDoesNotExist()

        state = AppRootUiState(
            gate = AppGate.LOCKED,
            securityLockEnabled = true,
            lockEpoch = 2,
        )
        composeRule.waitForIdle()
        assertEquals(2, unlocks)
        composeRule.onNodeWithTag("app_lock_screen").assertExists()
        composeRule.onNodeWithText("主界面内容").assertDoesNotExist()
    }
}
