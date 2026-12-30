package com.emaki.feature.account

import android.app.Application
import com.emaki.core.common.connectivity.ConnectivityChecker
import com.emaki.core.common.result.AppError
import com.emaki.core.common.result.AppResult
import com.emaki.core.testing.FakeAccountRepository
import com.emaki.core.testing.FakeSettingsRepository
import com.emaki.core.testing.MainDispatcherRule
import com.emaki.domain.account.AccountLogin
import com.emaki.domain.account.SessionState
import com.emaki.domain.account.WebCookieImport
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

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [36])
class WebLoginViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule(dispatcher)

    private fun createViewModel(
        account: FakeAccountRepository = FakeAccountRepository(signedIn = false),
        online: Boolean = true,
    ) = WebLoginViewModel(account, ConnectivityChecker { online }, FakeSettingsRepository())

    @Test
    fun onEnterStartsLoadingWhenOnlineAndOfflineOtherwise() = runTest(dispatcher.scheduler) {
        val online = createViewModel(online = true)
        online.onEnter()
        assertEquals(WebLoginPhase.LOADING, online.uiState.value.phase)
        assertEquals(1, online.uiState.value.reloadToken)

        val offline = createViewModel(online = false)
        offline.onEnter()
        assertEquals(WebLoginPhase.OFFLINE, offline.uiState.value.phase)
        assertEquals(0, offline.uiState.value.reloadToken)
    }

    @Test
    fun pageFinishedWithoutIdentityStaysReadyAndImportsEveryHeader() = runTest(dispatcher.scheduler) {
        val account = FakeAccountRepository(signedIn = false)
        account.onWebCookieImport = {
            AppResult.Success(WebCookieImport(identityComplete = false, importedCount = 0))
        }
        val viewModel = createViewModel(account)
        viewModel.onEnter()

        viewModel.onPageFinished("ipb_member_id=42")
        advanceUntilIdle()

        assertEquals(WebLoginPhase.READY, viewModel.uiState.value.phase)
        assertEquals(listOf<String?>("ipb_member_id=42"), account.webCookieImports)
        assertEquals(0, account.refreshCalls)
        assertFalse(viewModel.uiState.value.completed)
    }

    @Test
    fun completeIdentityImportsRefreshesAndCompletesOnce() = runTest(dispatcher.scheduler) {
        val account = FakeAccountRepository(signedIn = false)
        account.onWebCookieImport = {
            AppResult.Success(WebCookieImport(identityComplete = true, importedCount = 8))
        }
        account.onRefreshSession = { AppResult.Success(SessionState.LOGGED_IN) }
        val viewModel = createViewModel(account)
        viewModel.onEnter()

        viewModel.onPageFinished("ipb_member_id=42; ipb_pass_hash=hash")
        advanceUntilIdle()

        assertEquals(WebLoginPhase.READY, viewModel.uiState.value.phase)
        assertFalse(viewModel.uiState.value.completed)
        assertTrue(viewModel.uiState.value.refreshing)
        assertEquals(AccountLogin.FORUMS_URL, viewModel.uiState.value.usernameProbeUrl)
        assertEquals(1, account.refreshCalls)
        assertEquals(1, account.webCookieImports.size)

        viewModel.onPageFinished(
            "ipb_member_id=42; ipb_pass_hash=hash",
            "<div id=\"userlinks\"><p class=\"home\"><b>Logged in as: " +
                "<a href=\"https://forums.e-hentai.org/index.php?showuser=1\">forums-tester</a></b></p></div>",
        )
        advanceUntilIdle()

        assertEquals(WebLoginPhase.READY, viewModel.uiState.value.phase)
        assertTrue(viewModel.uiState.value.completed)
        assertFalse(viewModel.uiState.value.refreshing)
        assertNull(viewModel.uiState.value.usernameProbeUrl)
        assertEquals(listOf("forums-tester"), account.usernameUpdates)
        assertEquals(1, account.webCookieImports.size)
        assertEquals(1, account.refreshCalls)

        viewModel.onPageFinished("ipb_member_id=42; ipb_pass_hash=hash")
        advanceUntilIdle()
        assertEquals(1, account.webCookieImports.size)
        assertEquals(1, account.refreshCalls)
    }

    @Test
    fun completeIdentityCapturesDisplayNameFromLoginPageHtml() = runTest(dispatcher.scheduler) {
        val account = FakeAccountRepository(signedIn = false)
        account.onWebCookieImport = {
            AppResult.Success(WebCookieImport(identityComplete = true, importedCount = 8))
        }
        account.onRefreshSession = { AppResult.Success(SessionState.LOGGED_IN) }
        val viewModel = createViewModel(account)
        viewModel.onEnter()

        viewModel.onPageFinished(
            "ipb_member_id=42; ipb_pass_hash=hash",
            "<div id=\\\"userlinks\\\"><p class=\\\"home\\\"><b>Logged in as: " +
                "<a href=\\\"https://forums.e-hentai.org/index.php?showuser=1\\\">brokendog</a></b></p></div>",
        )
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.completed)
        assertNull(viewModel.uiState.value.usernameProbeUrl)
        assertEquals(listOf("brokendog"), account.usernameUpdates)
    }

    @Test
    fun completeIdentityCapturesDisplayNameFromIpbLoginResultPage() = runTest(dispatcher.scheduler) {
        val account = FakeAccountRepository(signedIn = false)
        account.onWebCookieImport = {
            AppResult.Success(WebCookieImport(identityComplete = true, importedCount = 8))
        }
        account.onRefreshSession = { AppResult.Success(SessionState.LOGGED_IN) }
        val viewModel = createViewModel(account)
        viewModel.onEnter()

        viewModel.onPageFinished(
            "ipb_member_id=42; ipb_pass_hash=hash",
            "<p class=\"thin\">You are now logged in as: <b>Nervous User</b></p>",
        )
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.completed)
        assertNull(viewModel.uiState.value.usernameProbeUrl)
        assertEquals(listOf("Nervous User"), account.usernameUpdates)
        assertEquals(1, account.webCookieImports.size)
    }

    @Test
    fun probePageChallengeOrErrorStillCompletesWithoutUsername() = runTest(dispatcher.scheduler) {
        val challengeAccount = FakeAccountRepository(signedIn = false)
        challengeAccount.onWebCookieImport = {
            AppResult.Success(WebCookieImport(identityComplete = true, importedCount = 8))
        }
        challengeAccount.onRefreshSession = { AppResult.Success(SessionState.LOGGED_IN) }
        val challenged = createViewModel(challengeAccount)
        challenged.onEnter()
        challenged.onPageFinished("ipb_member_id=42; ipb_pass_hash=hash")
        advanceUntilIdle()
        assertEquals(AccountLogin.FORUMS_URL, challenged.uiState.value.usernameProbeUrl)
        challenged.onPageFinished(
            "ipb_member_id=42; ipb_pass_hash=hash",
            "<html><title>Just a moment...</title><div id=\"cf-chl\"></div></html>",
        )
        advanceUntilIdle()
        assertTrue(challenged.uiState.value.completed)
        assertTrue(challengeAccount.usernameUpdates.isEmpty())

        val errorAccount = FakeAccountRepository(signedIn = false)
        errorAccount.onWebCookieImport = {
            AppResult.Success(WebCookieImport(identityComplete = true, importedCount = 8))
        }
        errorAccount.onRefreshSession = { AppResult.Success(SessionState.LOGGED_IN) }
        val errored = createViewModel(errorAccount)
        errored.onEnter()
        errored.onPageFinished("ipb_member_id=42; ipb_pass_hash=hash")
        advanceUntilIdle()
        errored.onPageError()
        assertTrue(errored.uiState.value.completed)
        assertTrue(errorAccount.usernameUpdates.isEmpty())
    }

    @Test
    fun importFailureShowsErrorAndRetryReloads() = runTest(dispatcher.scheduler) {
        val account = FakeAccountRepository(signedIn = false)
        account.onWebCookieImport = { AppResult.Failure(AppError.Storage("disk")) }
        val viewModel = createViewModel(account)
        viewModel.onEnter()

        viewModel.onPageFinished("ipb_member_id=42; ipb_pass_hash=hash")
        advanceUntilIdle()
        assertEquals(WebLoginPhase.ERROR, viewModel.uiState.value.phase)
        assertFalse(viewModel.uiState.value.completed)

        viewModel.retry()
        advanceUntilIdle()
        assertEquals(WebLoginPhase.LOADING, viewModel.uiState.value.phase)
        assertEquals(2, viewModel.uiState.value.reloadToken)
    }

    @Test
    fun pageErrorsMapOfflineAndRetryHandlesConnectivity() = runTest(dispatcher.scheduler) {
        var online = true
        val account = FakeAccountRepository(signedIn = false)
        val viewModel = WebLoginViewModel(account, ConnectivityChecker { online }, FakeSettingsRepository())
        viewModel.onEnter()

        online = false
        viewModel.onPageError()
        assertEquals(WebLoginPhase.OFFLINE, viewModel.uiState.value.phase)
        viewModel.retry()
        assertEquals(WebLoginPhase.OFFLINE, viewModel.uiState.value.phase)
        assertEquals(1, viewModel.uiState.value.reloadToken)

        online = true
        viewModel.retry()
        assertEquals(WebLoginPhase.LOADING, viewModel.uiState.value.phase)
        assertEquals(2, viewModel.uiState.value.reloadToken)
        viewModel.onPageError()
        assertEquals(WebLoginPhase.ERROR, viewModel.uiState.value.phase)

        // The built-in error page still fires onPageFinished; it must not flip the error back.
        viewModel.onPageFinished("no-cookies")
        advanceUntilIdle()
        assertEquals(WebLoginPhase.ERROR, viewModel.uiState.value.phase)
        assertTrue(account.webCookieImports.isEmpty())
    }

    @Test
    fun pageStartedReturnsToLoadingUnlessCompletedOrOffline() = runTest(dispatcher.scheduler) {
        val account = FakeAccountRepository(signedIn = false)
        account.onWebCookieImport = {
            AppResult.Success(WebCookieImport(identityComplete = false, importedCount = 0))
        }
        val viewModel = createViewModel(account)
        viewModel.onEnter()
        viewModel.onPageFinished("no-identity")
        advanceUntilIdle()
        assertEquals(WebLoginPhase.READY, viewModel.uiState.value.phase)

        viewModel.onPageStarted()
        assertEquals(WebLoginPhase.LOADING, viewModel.uiState.value.phase)

        account.onWebCookieImport = {
            AppResult.Success(WebCookieImport(identityComplete = true, importedCount = 8))
        }
        viewModel.onPageFinished(
            "ipb_member_id=42; ipb_pass_hash=hash",
            "<p>You are now logged in as: <b>tester</b></p>",
        )
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.completed)
        viewModel.onPageStarted()
        assertEquals(WebLoginPhase.READY, viewModel.uiState.value.phase)
    }

    @Test
    fun webViewUnavailableShowsUnavailableAndExitResets() = runTest(dispatcher.scheduler) {
        val viewModel = createViewModel()
        viewModel.onEnter()
        viewModel.onWebViewUnavailable()
        assertEquals(WebLoginPhase.UNAVAILABLE, viewModel.uiState.value.phase)

        viewModel.onExit()
        assertEquals(WebLoginUiState(), viewModel.uiState.value)
    }
}
