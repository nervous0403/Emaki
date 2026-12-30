package com.emaki.app

import android.app.Application
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.emaki.core.designsystem.theme.EmakiTheme
import com.emaki.core.designsystem.theme.FolioThemeMode
import com.emaki.domain.account.AccountInfo
import com.emaki.domain.account.AccountStatus
import com.emaki.domain.account.SiteConfigSummary
import com.emaki.domain.settings.SiteChoice
import com.emaki.feature.account.AccountActions
import com.emaki.feature.account.AccountScreen
import com.emaki.feature.account.AccountUiState
import com.emaki.feature.account.ManualCookieState
import com.emaki.feature.account.ManualFieldError
import com.emaki.feature.account.WebLoginActions
import com.emaki.feature.account.WebLoginPhase
import com.emaki.feature.account.WebLoginScreen
import com.emaki.feature.account.WebLoginUiState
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
class AccountScreenshotTest {
    @get:Rule
    val composeRule = createComposeRule()

    // Account: signed in

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun signedInCompactPaper() = captureAccount(FolioThemeMode.Paper, "account_compact_signed_in_paper.png", signedInState())

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun signedInCompactInk() = captureAccount(FolioThemeMode.Ink, "account_compact_signed_in_ink.png", signedInState())

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun signedInCompactBlack() = captureAccount(FolioThemeMode.Black, "account_compact_signed_in_black.png", signedInState())

    // Account: signed out

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun signedOutCompactPaper() = captureAccount(FolioThemeMode.Paper, "account_compact_signed_out_paper.png", signedOutState())

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun signedOutCompactInk() = captureAccount(FolioThemeMode.Ink, "account_compact_signed_out_ink.png", signedOutState())

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun signedOutCompactBlack() = captureAccount(FolioThemeMode.Black, "account_compact_signed_out_black.png", signedOutState())

    // Account: status hints

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun expiredCompactPaper() = captureAccount(FolioThemeMode.Paper, "account_compact_expired_paper.png", expiredState())

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun forbiddenCompactPaper() = captureAccount(FolioThemeMode.Paper, "account_compact_forbidden_paper.png", forbiddenState())

    // Account: overlays

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun manualSheetCompactPaper() = captureAccount(
        FolioThemeMode.Paper,
        "account_compact_manual_paper.png",
        signedOutState().copy(
            manual = ManualCookieState(
                memberId = "123456",
                passHash = "abcdef0123456789abcdef0123456789",
                igneous = "igneous-value",
                username = "reader",
            ),
        ),
    )

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun manualSheetErrorsCompactPaper() = captureAccount(
        FolioThemeMode.Paper,
        "account_compact_manual_error_paper.png",
        signedOutState().copy(
            manual = ManualCookieState(
                memberId = "abc",
                passHash = "short",
                username = "reader",
                memberIdError = ManualFieldError.INVALID_MEMBER_ID,
                passHashError = ManualFieldError.INVALID_PASS_HASH,
            ),
        ),
    )

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun signOutConfirmCompactPaper() = captureAccount(
        FolioThemeMode.Paper,
        "account_compact_sign_out_paper.png",
        signedInState().copy(showSignOutConfirm = true),
    )

    // Account: expanded

    @Test
    @Config(qualifiers = "zh-rCN-w1280dp-h800dp-xhdpi")
    fun signedInExpandedPaper() = captureAccount(
        FolioThemeMode.Paper,
        "account_expanded_signed_in_paper.png",
        signedInState(),
        compact = false,
        expanded = true,
    )

    @Test
    @Config(qualifiers = "zh-rCN-w1280dp-h800dp-xhdpi")
    fun manualDialogExpandedPaper() = captureAccount(
        FolioThemeMode.Paper,
        "account_expanded_manual_paper.png",
        signedOutState().copy(manual = ManualCookieState(memberId = "123456", username = "reader")),
        compact = false,
        expanded = true,
    )

    // Web login

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun webLoginErrorCompactPaper() = captureWebLogin(
        FolioThemeMode.Paper,
        "web_login_compact_error_paper.png",
        WebLoginUiState(phase = WebLoginPhase.ERROR),
    )

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun webLoginOfflineCompactPaper() = captureWebLogin(
        FolioThemeMode.Paper,
        "web_login_compact_offline_paper.png",
        WebLoginUiState(phase = WebLoginPhase.OFFLINE),
    )

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun webLoginUnavailableCompactPaper() = captureWebLogin(
        FolioThemeMode.Paper,
        "web_login_compact_unavailable_paper.png",
        WebLoginUiState(phase = WebLoginPhase.UNAVAILABLE),
    )

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun webLoginSyncingCompactPaper() = captureWebLogin(
        FolioThemeMode.Paper,
        "web_login_compact_syncing_paper.png",
        WebLoginUiState(phase = WebLoginPhase.READY, refreshing = true),
        freezeAnimations = true,
    )

    @Test
    @Config(qualifiers = "zh-rCN-w1280dp-h800dp-xhdpi")
    fun webLoginErrorExpandedPaper() = captureWebLogin(
        FolioThemeMode.Paper,
        "web_login_expanded_error_paper.png",
        WebLoginUiState(phase = WebLoginPhase.ERROR),
        compact = false,
    )

    private fun signedInState() = AccountUiState(
        info = AccountInfo(
            status = AccountStatus.SIGNED_IN,
            username = "reader",
            siteConfig = SiteConfigSummary(imageSize = "1280", resultCount = "25"),
        ),
        site = SiteChoice.EHENTAI,
    )

    private fun signedOutState() = AccountUiState(
        info = AccountInfo(status = AccountStatus.SIGNED_OUT),
        site = SiteChoice.EHENTAI,
    )

    private fun expiredState() = AccountUiState(
        info = AccountInfo(
            status = AccountStatus.EXPIRED,
            username = "reader",
            siteConfig = SiteConfigSummary(imageSize = "1280"),
        ),
        site = SiteChoice.EHENTAI,
    )

    private fun forbiddenState() = AccountUiState(
        info = AccountInfo(
            status = AccountStatus.EXHENTAI_FORBIDDEN,
            username = "reader",
            siteConfig = SiteConfigSummary(imageSize = "1280", excludedLanguages = "japanese"),
        ),
        site = SiteChoice.EHENTAI,
    )

    private fun captureAccount(
        theme: FolioThemeMode,
        fileName: String,
        state: AccountUiState,
        compact: Boolean = true,
        expanded: Boolean = false,
    ) {
        composeRule.setContent {
            EmakiTheme(themeMode = theme) {
                AccountScreen(
                    state = state,
                    actions = AccountActions(),
                    compact = compact,
                    expanded = expanded,
                    showBack = true,
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("src/test/screenshots/$fileName")
    }

    private fun captureWebLogin(
        theme: FolioThemeMode,
        fileName: String,
        state: WebLoginUiState,
        compact: Boolean = true,
        freezeAnimations: Boolean = false,
    ) {
        if (freezeAnimations) composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            EmakiTheme(themeMode = theme) {
                WebLoginScreen(
                    state = state,
                    actions = WebLoginActions(),
                    compact = compact,
                )
            }
        }
        if (freezeAnimations) composeRule.mainClock.advanceTimeBy(600)
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("src/test/screenshots/$fileName")
    }
}
