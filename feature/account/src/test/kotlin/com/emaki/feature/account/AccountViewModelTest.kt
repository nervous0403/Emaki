package com.emaki.feature.account

import android.app.Application
import com.emaki.core.common.result.AppError
import com.emaki.core.common.result.AppResult
import com.emaki.core.testing.FakeAccountRepository
import com.emaki.core.testing.FakeSettingsRepository
import com.emaki.core.testing.MainDispatcherRule
import com.emaki.domain.account.AccountStatus
import com.emaki.domain.account.IdentityCookies
import com.emaki.domain.account.SessionState
import com.emaki.domain.account.SiteConfigSummary
import com.emaki.domain.settings.AppSettings
import com.emaki.domain.settings.NetworkSettings
import com.emaki.domain.settings.SiteChoice
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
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
class AccountViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule(dispatcher)

    private fun createViewModel(
        account: FakeAccountRepository = FakeAccountRepository(signedIn = false),
        settings: FakeSettingsRepository = FakeSettingsRepository(),
    ) = AccountViewModel(account, settings)

    @Test
    fun reflectsAccountInfoAndSiteSettings() = runTest(dispatcher.scheduler) {
        val account = FakeAccountRepository(signedIn = true)
        account.username = "reader"
        val settings = FakeSettingsRepository(
            AppSettings(network = NetworkSettings(site = SiteChoice.EXHENTAI)),
        )
        val viewModel = createViewModel(account, settings)
        advanceUntilIdle()

        assertEquals(SiteChoice.EXHENTAI, viewModel.uiState.value.site)
        assertEquals(AccountStatus.SIGNED_IN, viewModel.uiState.value.info.status)
        assertEquals("reader", viewModel.uiState.value.info.username)

        settings.updateNetwork { it.copy(site = SiteChoice.EHENTAI) }
        advanceUntilIdle()
        assertEquals(SiteChoice.EHENTAI, viewModel.uiState.value.site)
    }

    @Test
    fun refreshUpdatesInfoAndSurfacesErrorsWithoutDroppingState() = runTest(dispatcher.scheduler) {
        val account = FakeAccountRepository(signedIn = false)
        account.username = "reader"
        account.siteConfig = SiteConfigSummary(imageSize = "1280")
        account.onRefreshSession = { AppResult.Success(SessionState.LOGGED_IN) }
        val viewModel = createViewModel(account)
        advanceUntilIdle()

        viewModel.refresh()
        advanceUntilIdle()
        val refreshed = viewModel.uiState.value
        assertFalse(refreshed.refreshing)
        assertEquals(AccountStatus.SIGNED_IN, refreshed.info.status)
        assertEquals("reader", refreshed.info.username)
        assertEquals("1280", refreshed.info.siteConfig.imageSize)
        assertNull(refreshed.notice)
        assertEquals(1, account.refreshCalls)

        account.onRefreshSession = { AppResult.Failure(AppError.Offline) }
        viewModel.refresh()
        advanceUntilIdle()
        assertEquals(AccountNotice.RefreshFailed(AppError.Offline), viewModel.uiState.value.notice)
        assertFalse(viewModel.uiState.value.refreshing)
        assertEquals(AccountStatus.SIGNED_IN, viewModel.uiState.value.info.status)

        account.onRefreshSession = { AppResult.Success(SessionState.LOGGED_IN) }
        viewModel.refresh()
        advanceUntilIdle()
        assertNull(viewModel.uiState.value.notice)
    }

    @Test
    fun manualImportPrefillsStoredCookiesAndKeepsEditsAcrossDismiss() = runTest(dispatcher.scheduler) {
        val account = FakeAccountRepository(signedIn = true)
        val oldHash = "11111111111111111111111111111111"
        val newHash = "22222222222222222222222222222222"
        account.storedIdentity = IdentityCookies(memberId = "42", passHash = oldHash, igneous = "ig")
        val viewModel = createViewModel(account)
        advanceUntilIdle()

        viewModel.openManualImport()
        var manual = viewModel.uiState.value.manual!!
        assertEquals("42", manual.memberId)
        assertEquals(oldHash, manual.passHash)
        assertEquals("ig", manual.igneous)
        assertEquals("reader", manual.username)

        viewModel.onManualPassHashChange(newHash)
        viewModel.onManualUsernameChange("Edited Reader")
        viewModel.dismissManualImport()
        assertNull(viewModel.uiState.value.manual)

        viewModel.openManualImport()
        manual = viewModel.uiState.value.manual!!
        assertEquals("42", manual.memberId)
        assertEquals(newHash, manual.passHash)
        assertEquals("ig", manual.igneous)
        assertEquals("Edited Reader", manual.username)
    }

    @Test
    fun manualImportSuccessClearsDraftAndReopenLoadsUpdatedCookies() = runTest(dispatcher.scheduler) {
        val account = FakeAccountRepository(signedIn = true)
        val oldHash = "11111111111111111111111111111111"
        val newHash = "22222222222222222222222222222222"
        account.storedIdentity = IdentityCookies(memberId = "42", passHash = oldHash, igneous = "ig")
        account.onRefreshSession = { AppResult.Success(SessionState.LOGGED_IN) }
        val viewModel = createViewModel(account)
        advanceUntilIdle()

        viewModel.openManualImport()
        viewModel.onManualPassHashChange(newHash)
        viewModel.submitManualCookies()
        advanceUntilIdle()
        assertNull(viewModel.uiState.value.manual)

        viewModel.openManualImport()
        val manual = viewModel.uiState.value.manual!!
        assertEquals(newHash, manual.passHash)
    }

    @Test
    fun manualImportSavesEditedDisplayName() = runTest(dispatcher.scheduler) {
        val account = FakeAccountRepository(signedIn = false)
        account.username = null
        account.onRefreshSession = { AppResult.Success(SessionState.LOGGED_IN) }
        val viewModel = createViewModel(account)
        advanceUntilIdle()

        viewModel.openManualImport()
        viewModel.onManualMemberIdChange("42")
        viewModel.onManualPassHashChange("abcdef0123456789abcdef0123456789")
        viewModel.onManualUsernameChange(" Manual Reader ")
        viewModel.submitManualCookies()
        advanceUntilIdle()

        assertEquals(listOf("Manual Reader"), account.usernameUpdates)
        assertEquals("Manual Reader", viewModel.uiState.value.info.username)
    }

    @Test
    fun manualPasteFillsFieldsAndEmptyPasteShowsNotice() = runTest(dispatcher.scheduler) {
        val account = FakeAccountRepository(signedIn = false)
        account.parsePasteResult = IdentityCookies(memberId = "42", passHash = "hash", igneous = "ig")
        val viewModel = createViewModel(account)
        advanceUntilIdle()

        viewModel.openManualImport()
        viewModel.onManualMemberIdChange("1")
        viewModel.onManualPaste("raw")
        advanceUntilIdle()
        val manual = viewModel.uiState.value.manual!!
        assertEquals("42", manual.memberId)
        assertEquals("hash", manual.passHash)
        assertEquals("ig", manual.igneous)
        assertNull(manual.memberIdError)
        assertNull(viewModel.uiState.value.notice)

        account.parsePasteResult = IdentityCookies()
        viewModel.onManualPaste("garbage")
        advanceUntilIdle()
        assertEquals(AccountNotice.ClipboardEmpty, viewModel.uiState.value.notice)
    }

    @Test
    fun manualValidationRejectsEmptyAndMalformedFields() = runTest(dispatcher.scheduler) {
        val account = FakeAccountRepository(signedIn = false)
        val viewModel = createViewModel(account)
        advanceUntilIdle()

        viewModel.openManualImport()
        viewModel.submitManualCookies()
        advanceUntilIdle()
        var manual = viewModel.uiState.value.manual!!
        assertEquals(ManualFieldError.EMPTY, manual.memberIdError)
        assertEquals(ManualFieldError.EMPTY, manual.passHashError)
        assertTrue(account.manualImportRequests.isEmpty())

        viewModel.onManualMemberIdChange("abc")
        viewModel.onManualPassHashChange("short")
        viewModel.submitManualCookies()
        advanceUntilIdle()
        manual = viewModel.uiState.value.manual!!
        assertEquals(ManualFieldError.INVALID_MEMBER_ID, manual.memberIdError)
        assertEquals(ManualFieldError.INVALID_PASS_HASH, manual.passHashError)
        assertTrue(account.manualImportRequests.isEmpty())

        viewModel.onManualMemberIdChange("42")
        assertNull(viewModel.uiState.value.manual!!.memberIdError)
        viewModel.onManualPassHashChange("abc")
        assertNull(viewModel.uiState.value.manual!!.passHashError)
    }

    @Test
    fun manualImportSuccessClosesSheetRefreshesAndNotifies() = runTest(dispatcher.scheduler) {
        val account = FakeAccountRepository(signedIn = false)
        account.username = "reader"
        account.onRefreshSession = { AppResult.Success(SessionState.LOGGED_IN) }
        val viewModel = createViewModel(account)
        advanceUntilIdle()

        viewModel.openManualImport()
        viewModel.onManualMemberIdChange(" 42 ")
        viewModel.onManualPassHashChange(" abcdef0123456789abcdef0123456789 ")
        viewModel.onManualIgneousChange(" ig ")
        viewModel.submitManualCookies()
        advanceUntilIdle()

        assertEquals(
            Triple("42", "abcdef0123456789abcdef0123456789", "ig"),
            account.manualImportRequests.single(),
        )
        assertEquals(1, account.refreshCalls)
        assertNull(viewModel.uiState.value.manual)
        assertEquals(AccountNotice.SessionVerified, viewModel.uiState.value.notice)
        assertEquals(AccountStatus.SIGNED_IN, viewModel.uiState.value.info.status)
        assertEquals("reader", viewModel.uiState.value.info.username)
    }

    @Test
    fun manualImportFailureKeepsSheetAndRefreshFailureShowsNotice() = runTest(dispatcher.scheduler) {
        val account = FakeAccountRepository(signedIn = false)
        account.onManualImport = { _, _, _ -> AppResult.Failure(AppError.Storage("disk")) }
        val viewModel = createViewModel(account)
        advanceUntilIdle()
        viewModel.openManualImport()
        viewModel.onManualMemberIdChange("42")
        viewModel.onManualPassHashChange("abcdef0123456789abcdef0123456789")

        viewModel.submitManualCookies()
        advanceUntilIdle()
        assertNotNull(viewModel.uiState.value.manual)
        assertFalse(viewModel.uiState.value.manual!!.submitting)
        assertEquals(
            AccountNotice.ManualImportFailed(AppError.Storage("disk")),
            viewModel.uiState.value.notice,
        )
        assertEquals(0, account.refreshCalls)

        account.onManualImport = { _, _, _ -> AppResult.Success(Unit) }
        account.onRefreshSession = { AppResult.Failure(AppError.Timeout) }
        viewModel.submitManualCookies()
        advanceUntilIdle()
        assertNull(viewModel.uiState.value.manual)
        assertEquals(AccountNotice.RefreshFailed(AppError.Timeout), viewModel.uiState.value.notice)
    }

    @Test
    fun signOutRequiresConfirmationAndClearsAccount() = runTest(dispatcher.scheduler) {
        val account = FakeAccountRepository(signedIn = true)
        val viewModel = createViewModel(account)
        advanceUntilIdle()
        assertEquals(AccountStatus.SIGNED_IN, viewModel.uiState.value.info.status)

        viewModel.requestSignOut()
        assertTrue(viewModel.uiState.value.showSignOutConfirm)
        viewModel.dismissSignOutConfirm()
        assertFalse(viewModel.uiState.value.showSignOutConfirm)
        assertEquals(0, account.signOutCalls)

        viewModel.requestSignOut()
        viewModel.confirmSignOut()
        advanceUntilIdle()
        assertEquals(1, account.signOutCalls)
        assertFalse(viewModel.uiState.value.showSignOutConfirm)
        assertFalse(viewModel.uiState.value.signingOut)
        assertEquals(AccountNotice.SignedOut, viewModel.uiState.value.notice)
        assertEquals(AccountStatus.SIGNED_OUT, viewModel.uiState.value.info.status)
        assertNull(viewModel.uiState.value.info.username)
        assertFalse(account.isSignedIn())
    }

    @Test
    fun signOutFailureShowsNoticeAndKeepsSession() = runTest(dispatcher.scheduler) {
        val account = FakeAccountRepository(signedIn = true)
        account.onSignOut = { AppResult.Failure(AppError.Storage("locked")) }
        val viewModel = createViewModel(account)
        advanceUntilIdle()

        viewModel.requestSignOut()
        viewModel.confirmSignOut()
        advanceUntilIdle()

        assertEquals(
            AccountNotice.SignOutFailed(AppError.Storage("locked")),
            viewModel.uiState.value.notice,
        )
        assertFalse(viewModel.uiState.value.showSignOutConfirm)
        assertFalse(viewModel.uiState.value.signingOut)
        assertEquals(AccountStatus.SIGNED_IN, viewModel.uiState.value.info.status)
        assertTrue(account.isSignedIn())
    }

    @Test
    fun dismissManualAndNoticeBehaveWhenIdle() = runTest(dispatcher.scheduler) {
        val viewModel = createViewModel()
        advanceUntilIdle()
        viewModel.openManualImport()
        assertNotNull(viewModel.uiState.value.manual)
        viewModel.dismissManualImport()
        assertNull(viewModel.uiState.value.manual)

        viewModel.onManualPaste("nothing")
        viewModel.dismissNotice()
        assertNull(viewModel.uiState.value.notice)
    }

    @Test
    fun staleRefreshResultDoesNotOverwriteSignOutNotice() = runTest(dispatcher.scheduler) {
        val pending = CompletableDeferred<AppResult<SessionState>>()
        val account = FakeAccountRepository(signedIn = true)
        account.onRefreshSession = { pending.await() }
        val viewModel = createViewModel(account)
        advanceUntilIdle()

        viewModel.refresh()
        assertTrue(viewModel.uiState.value.refreshing)
        viewModel.requestSignOut()
        viewModel.confirmSignOut()
        advanceUntilIdle()
        assertEquals(AccountNotice.SignedOut, viewModel.uiState.value.notice)
        assertFalse(viewModel.uiState.value.refreshing)

        pending.complete(AppResult.Failure(AppError.Offline))
        advanceUntilIdle()
        assertEquals(AccountNotice.SignedOut, viewModel.uiState.value.notice)
        assertEquals(AccountStatus.SIGNED_OUT, viewModel.uiState.value.info.status)
    }
}
