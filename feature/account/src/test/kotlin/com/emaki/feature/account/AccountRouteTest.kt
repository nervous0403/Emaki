package com.emaki.feature.account

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import com.emaki.core.common.result.AppError
import com.emaki.core.common.result.AppResult
import com.emaki.core.designsystem.theme.EmakiTheme
import com.emaki.core.designsystem.theme.FolioThemeMode
import com.emaki.core.testing.FakeAccountRepository
import com.emaki.core.testing.FakeSettingsRepository
import com.emaki.core.testing.MainDispatcherRule
import com.emaki.domain.account.AccountInfo
import com.emaki.domain.account.AccountStatus
import com.emaki.domain.account.SessionState
import com.emaki.domain.account.SiteConfigSummary
import com.emaki.domain.settings.AppSettings
import com.emaki.domain.settings.NetworkSettings
import com.emaki.domain.settings.SiteChoice
import kotlinx.coroutines.CompletableDeferred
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
class AccountRouteTest {
    private val dispatcher = UnconfinedTestDispatcher()

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule(dispatcher)

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private fun setRoute(
        account: FakeAccountRepository = FakeAccountRepository(signedIn = false),
        settings: FakeSettingsRepository = FakeSettingsRepository(),
        onBack: () -> Unit = {},
        onWebLogin: () -> Unit = {},
    ): AccountViewModel {
        val viewModel = AccountViewModel(account, settings)
        composeRule.setContent {
            EmakiTheme(themeMode = FolioThemeMode.Paper) {
                AccountRoute(
                    viewModel = viewModel,
                    onBack = onBack,
                    onOpenWebLogin = onWebLogin,
                    compact = true,
                    expanded = false,
                    showBack = true,
                )
            }
        }
        composeRule.waitForIdle()
        return viewModel
    }

    @Test
    fun signedOutAccountShowsLoginActionsAndRoutes() {
        var backClicks = 0
        var loginClicks = 0
        val account = FakeAccountRepository(signedIn = false)
        val settings = FakeSettingsRepository(
            AppSettings(network = NetworkSettings(site = SiteChoice.EHENTAI)),
        )
        setRoute(
            account = account,
            settings = settings,
            onBack = { backClicks += 1 },
            onWebLogin = { loginClicks += 1 },
        )

        assertEquals(1, account.refreshCalls)
        composeRule.onNodeWithTag("account_status_title", useUnmergedTree = true).assertTextContains("未登录")
        composeRule.onNodeWithTag("account_status_subtitle", useUnmergedTree = true).assertTextContains("E-Hentai · 游客浏览")
        composeRule.onNodeWithTag("account_site_row").assertExists()
        composeRule.onNodeWithText("站点默认").assertExists()
        composeRule.onNodeWithTag("account_sign_out").assertDoesNotExist()

        composeRule.onNodeWithTag("account_back").performClick()
        composeRule.waitForIdle()
        assertEquals(1, backClicks)

        composeRule.onNodeWithTag("account_web_login").performClick()
        composeRule.waitForIdle()
        assertEquals(1, loginClicks)
    }

    @Test
    fun signedInAccountShowsUsernameUconfigAndSignOutClearsSession() {
        val account = FakeAccountRepository(signedIn = true)
        account.username = "reader"
        account.siteConfig = SiteConfigSummary(imageSize = "1280", resultCount = "25")
        account.onRefreshSession = { AppResult.Success(SessionState.LOGGED_IN) }
        setRoute(account = account)

        composeRule.onNodeWithTag("account_status_title", useUnmergedTree = true).assertTextContains("已登录 · @reader")
        composeRule.onNodeWithTag("account_status_subtitle", useUnmergedTree = true).assertTextContains("E-Hentai · 会话正常")
        composeRule.onNodeWithText("图片尺寸 1280 · 每页 25").assertExists()
        composeRule.onNodeWithTag("account_sign_out").assertExists()

        composeRule.onNodeWithTag("account_sign_out").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("account_sign_out_dialog").assertExists()
        composeRule.onNodeWithTag("sign_out_cancel").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("account_sign_out_dialog").assertDoesNotExist()
        assertEquals(0, account.signOutCalls)

        composeRule.onNodeWithTag("account_sign_out").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("sign_out_confirm").performClick()
        composeRule.waitForIdle()

        assertEquals(1, account.signOutCalls)
        assertFalse(account.isSignedIn())
        composeRule.onNodeWithTag("account_status_title", useUnmergedTree = true).assertTextContains("未登录")
        composeRule.onNodeWithTag("account_sign_out").assertDoesNotExist()
        composeRule.onNodeWithTag("account_notice").assertExists()
        composeRule.onNodeWithText("已退出登录，Cookie 与账号缓存已清除。").assertExists()
    }

    @Test
    fun manualImportValidatesAndSubmitsFromSheet() {
        val account = FakeAccountRepository(signedIn = false)
        setRoute(account = account)

        composeRule.onNodeWithTag("account_manual_import").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("account_manual_content").assertExists()
        composeRule.onNodeWithText("显示明文").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("隐藏明文").assertExists()

        composeRule.onNodeWithTag("manual_submit").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("manual_member_id_error").assertExists()
        composeRule.onNodeWithTag("manual_pass_hash_error").assertExists()
        composeRule.onAllNodesWithText("不能为空").assertCountEquals(2)
        assertTrue(account.manualImportRequests.isEmpty())

        composeRule.onNodeWithTag("manual_member_id_input").performTextInput("abc")
        composeRule.onNodeWithTag("manual_pass_hash_input").performTextInput("short")
        composeRule.onNodeWithTag("manual_submit").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("应为纯数字账号 ID").assertExists()
        composeRule.onNodeWithText("应为 32 位小写字母或数字").assertExists()
        assertTrue(account.manualImportRequests.isEmpty())

        composeRule.onNodeWithTag("manual_member_id_input").performTextReplacement("42")
        composeRule.onNodeWithTag("manual_pass_hash_input")
            .performTextReplacement("abcdef0123456789abcdef0123456789")
        composeRule.onNodeWithTag("manual_igneous_input").performTextReplacement("ig")
        composeRule.onNodeWithTag("manual_username_input").performTextInput("RouteReader")
        composeRule.onNodeWithTag("manual_submit").performClick()
        composeRule.waitForIdle()

        assertEquals(
            Triple("42", "abcdef0123456789abcdef0123456789", "ig"),
            account.manualImportRequests.single(),
        )
        assertEquals(listOf("RouteReader"), account.usernameUpdates)
        assertEquals(2, account.refreshCalls)
        composeRule.onNodeWithTag("account_manual_content").assertDoesNotExist()
        composeRule.onNodeWithText("Cookie 已导入并完成会话校验。").assertExists()
        composeRule.onNodeWithTag("account_status_title", useUnmergedTree = true)
            .assertTextContains("已登录 · @RouteReader")
    }

    @Test
    fun exhentaiForbiddenShowsNormalSignedInStatus() {
        val account = FakeAccountRepository(signedIn = true)
        account.username = "reader"
        account.onRefreshSession = { AppResult.Success(SessionState.EXHENTAI_FORBIDDEN) }
        setRoute(account = account)

        composeRule.onNodeWithTag("account_forbidden_hint").assertDoesNotExist()
        composeRule.onNodeWithTag("account_expired_hint").assertDoesNotExist()
        composeRule.onNodeWithTag("account_status_title", useUnmergedTree = true)
            .assertTextContains("已登录 · @reader")
        composeRule.onNodeWithTag("account_status_subtitle", useUnmergedTree = true)
            .assertTextContains("E-Hentai · 会话正常")
        composeRule.onNodeWithTag("account_web_login").assertExists()
    }

    @Test
    fun expiredSessionShowsHintAndRelogin() {
        var loginClicks = 0
        val account = FakeAccountRepository(signedIn = true)
        account.username = "reader"
        account.onRefreshSession = { AppResult.Success(SessionState.LOGGED_OUT) }
        setRoute(account = account, onWebLogin = { loginClicks += 1 })

        composeRule.onNodeWithTag("account_status_title", useUnmergedTree = true).assertTextContains("登录已过期 · @reader")
        composeRule.onNodeWithTag("account_expired_hint").assertExists()
        composeRule.onNodeWithText("登录 Cookie 已失效，请重新登录以同步收藏与订阅。").assertExists()

        composeRule.onNodeWithTag("account_hint_action").performClick()
        composeRule.waitForIdle()
        assertEquals(1, loginClicks)
    }

    @Test
    fun refreshFailureShowsDismissibleNotice() {
        val account = FakeAccountRepository(signedIn = false)
        account.onRefreshSession = {
            AppResult.Failure(com.emaki.core.common.result.AppError.Offline)
        }
        setRoute(account = account)

        composeRule.onNodeWithTag("account_notice").assertExists()
        composeRule.onNodeWithText("刷新会话失败：当前处于离线状态，请检查网络连接。").assertExists()

        composeRule.onNodeWithTag("account_notice_dismiss").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("account_notice").assertDoesNotExist()
    }

    @Test
    fun failedProbeWithStoredIdentityShowsPendingStatus() {
        val account = FakeAccountRepository(signedIn = true)
        account.setAccountInfo(AccountInfo(status = AccountStatus.UNKNOWN, hasStoredCookies = true))
        account.onRefreshSession = { AppResult.Failure(AppError.Offline) }
        setRoute(account = account)

        composeRule.onNodeWithTag("account_status_title", useUnmergedTree = true)
            .assertTextContains("登录状态待确认")
        composeRule.onNodeWithTag("account_status_subtitle", useUnmergedTree = true)
            .assertTextContains("E-Hentai · 请稍后刷新会话")
        composeRule.onNodeWithTag("account_notice").assertExists()
    }

    @Test
    fun refreshingSessionShowsLoadingIndicatorInsteadOfCheckingText() {
        val account = FakeAccountRepository(signedIn = false)
        val pending = CompletableDeferred<AppResult<SessionState>>()
        account.onRefreshSession = { pending.await() }
        setRoute(account = account)

        composeRule.onNodeWithTag("account_refresh_loading").assertExists()
        composeRule.onAllNodesWithText("检查中…").assertCountEquals(0)

        pending.complete(AppResult.Success(SessionState.LOGGED_OUT))
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("account_refresh_loading").assertDoesNotExist()
    }
}
