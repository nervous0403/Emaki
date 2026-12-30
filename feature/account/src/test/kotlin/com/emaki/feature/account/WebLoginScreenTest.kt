package com.emaki.feature.account

import android.app.Application
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.emaki.core.designsystem.theme.EmakiTheme
import com.emaki.core.designsystem.theme.FolioThemeMode
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [36], qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
class WebLoginScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun errorStateShowsRetryCloseAndBackCallbacks() {
        var retries = 0
        var closes = 0
        var backs = 0
        var browsers = 0
        composeRule.setContent {
            EmakiTheme(themeMode = FolioThemeMode.Paper) {
                WebLoginScreen(
                    state = WebLoginUiState(phase = WebLoginPhase.ERROR),
                    actions = WebLoginActions(
                        onBack = { backs += 1 },
                        onRetry = { retries += 1 },
                        onClose = { closes += 1 },
                        onOpenInBrowser = { browsers += 1 },
                    ),
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("web_login_error_content").assertExists()
        composeRule.onNodeWithText("登录页面加载失败").assertExists()
        composeRule.onNodeWithText("请重试，或用系统浏览器打开登录页；也可返回账号页改用手动 Cookie 导入。").assertExists()

        composeRule.onNodeWithTag("web_login_retry").performClick()
        composeRule.onNodeWithTag("web_login_close").performClick()
        composeRule.onNodeWithTag("web_login_back").performClick()
        composeRule.onNodeWithTag("web_login_open_browser").performClick()
        composeRule.onNodeWithTag("web_login_browser_fallback").performClick()
        composeRule.waitForIdle()
        assertEquals(1, retries)
        assertEquals(1, closes)
        assertEquals(1, backs)
        assertEquals(2, browsers)
    }

    @Test
    fun offlineAndUnavailableStatesShowMatchingCopyAndActions() {
        var retries = 0
        var closes = 0
        var phase by mutableStateOf(WebLoginPhase.OFFLINE)
        composeRule.setContent {
            EmakiTheme(themeMode = FolioThemeMode.Paper) {
                WebLoginScreen(
                    state = WebLoginUiState(phase = phase),
                    actions = WebLoginActions(
                        onRetry = { retries += 1 },
                        onClose = { closes += 1 },
                    ),
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("当前处于离线状态").assertExists()
        composeRule.onNodeWithTag("web_login_retry").performClick()
        composeRule.waitForIdle()
        assertEquals(1, retries)

        phase = WebLoginPhase.UNAVAILABLE
        composeRule.waitForIdle()
        composeRule.onNodeWithText("无法打开网页登录").assertExists()
        composeRule.onNodeWithTag("web_login_retry").assertDoesNotExist()
        composeRule.onNodeWithTag("web_login_close").performClick()
        composeRule.waitForIdle()
        assertEquals(1, closes)
    }

    @Test
    fun readyStateShowsWebViewSlotAndSyncingOverlay() {
        var phase by mutableStateOf(WebLoginPhase.READY)
        var syncing by mutableStateOf(false)
        composeRule.setContent {
            EmakiTheme(themeMode = FolioThemeMode.Paper) {
                WebLoginScreen(
                    state = WebLoginUiState(phase = phase, refreshing = syncing, completed = false),
                    actions = WebLoginActions(),
                    webViewContent = { Text("webview-slot") },
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("webview-slot").assertExists()
        composeRule.onNodeWithTag("web_login_syncing").assertDoesNotExist()

        syncing = true
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("web_login_syncing").assertExists()
        composeRule.onNodeWithText("登录成功，正在同步账号信息…").assertExists()
        composeRule.onNodeWithTag("web_login_syncing_progress").assertExists()

        syncing = false
        phase = WebLoginPhase.OFFLINE
        composeRule.waitForIdle()
        composeRule.onNodeWithText("webview-slot").assertDoesNotExist()
        composeRule.onNodeWithTag("web_login_error_content").assertExists()
    }
}
