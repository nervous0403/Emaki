package com.emaki.data.repository

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import app.cash.turbine.test
import com.emaki.core.common.result.AppError
import com.emaki.core.network.SessionProbeConfig
import com.emaki.core.network.Site
import com.emaki.core.network.SiteContext
import com.emaki.core.network.UConfig
import com.emaki.core.network.UConfigKey
import com.emaki.core.network.UConfigStore
import com.emaki.data.FakeClock
import com.emaki.data.FakeConnectivity
import com.emaki.data.failureOrThrow
import com.emaki.data.newCookieStore
import com.emaki.data.newSiteContext
import com.emaki.data.successOrThrow
import com.emaki.domain.account.AccountStatus
import com.emaki.domain.account.IdentityCookies
import com.emaki.domain.account.SessionState
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@org.robolectric.annotation.ConscryptMode(org.robolectric.annotation.ConscryptMode.Mode.OFF)
@Config(application = Application::class, sdk = [36])
@Suppress("DEPRECATION")
class AccountRepositoryImplTest {
    @get:Rule
    val server = MockWebServer()

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var clock: FakeClock
    private lateinit var repository: AccountRepositoryImpl
    private lateinit var siteContext: SiteContext
    private lateinit var cookieStore: com.emaki.core.network.CookieStore

    @Before
    fun setUp() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        clock = FakeClock()
        cookieStore = newCookieStore(tempFolder, clock)
        siteContext = newSiteContext(server, cookieStore, clock)
        repository = AccountRepositoryImpl(
            siteContext = siteContext,
            probeConfig = SessionProbeConfig(
                eHomeUrl = server.url("/home.php").toString(),
                exHomeUrl = server.url("/ex/").toString(),
            ),
        )
    }

    private fun useExHentaiSite() {
        siteContext = newSiteContext(server, cookieStore, clock, site = Site.EXHENTAI)
        repository = AccountRepositoryImpl(
            siteContext = siteContext,
            probeConfig = SessionProbeConfig(
                eHomeUrl = server.url("/home.php").toString(),
                exHomeUrl = server.url("/ex/").toString(),
            ),
        )
    }

    private fun enqueueLoggedInHome() {
        server.enqueue(
            MockResponse()
                .setHeader("Content-Type", "text/html; charset=utf-8")
                .setBody("<html><body><p>You are currently logged in as: tester</p></body></html>"),
        )
    }

    private fun enqueueLoggedOutHome() {
        server.enqueue(
            MockResponse()
                .setHeader("Content-Type", "text/html; charset=utf-8")
                .setBody("<html><body><p>You are not logged in.</p></body></html>"),
        )
    }

    private fun enqueueExPage(body: String = "<html><body>ExHentai front page</body></html>") {
        server.enqueue(
            MockResponse()
                .setHeader("Content-Type", "text/html; charset=utf-8")
                .setBody(body),
        )
    }

    @Test
    fun refreshMarksLoggedInUpdatesFlowAndSignOutClearsSession() = runBlocking {
        useExHentaiSite()
        cookieStore.saveIdentityCookies("42", "hash", "ig")
        assertTrue(repository.isSignedIn())
        enqueueLoggedInHome()
        enqueueExPage()

        repository.sessionState.test {
            assertEquals(SessionState.UNKNOWN, awaitItem())

            assertEquals(SessionState.LOGGED_IN, repository.refreshSession().successOrThrow())
            assertEquals(SessionState.LOGGED_IN, awaitItem())
            assertEquals("/home.php", server.takeRequest().path)
            assertEquals("/ex/", server.takeRequest().path)
            assertTrue(repository.isSignedIn())
            assertFalse(cookieStore.all().isEmpty())

            repository.signOut().successOrThrow()
            assertEquals(SessionState.UNKNOWN, awaitItem())
            assertFalse(repository.isSignedIn())
            assertTrue(cookieStore.all().isEmpty())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun refreshFailureKeepsPreviousSessionStateAndCookies() = runBlocking {
        useExHentaiSite()
        cookieStore.saveIdentityCookies("42", "hash", "ig")
        enqueueLoggedInHome()
        enqueueExPage()
        assertEquals(SessionState.LOGGED_IN, repository.refreshSession().successOrThrow())
        val cookiesBefore = cookieStore.all()

        server.enqueue(MockResponse().setResponseCode(500).setBody("error"))
        val error = repository.refreshSession().failureOrThrow()

        assertTrue(error is AppError.Http && (error as AppError.Http).code == 500)
        assertTrue(error.retryable)
        assertEquals(SessionState.LOGGED_IN, repository.sessionState.first())
        assertTrue(repository.isSignedIn())
        assertEquals(cookiesBefore, cookieStore.all())
    }

    @Test
    fun loggedOutAndExForbiddenStatesAreMapped() = runBlocking {
        enqueueLoggedOutHome()
        assertEquals(SessionState.LOGGED_OUT, repository.refreshSession().successOrThrow())
        assertEquals(SessionState.LOGGED_OUT, repository.sessionState.first())

        useExHentaiSite()
        enqueueLoggedInHome()
        server.enqueue(MockResponse().setResponseCode(403).setBody("forbidden"))
        assertEquals(SessionState.EXHENTAI_FORBIDDEN, repository.refreshSession().successOrThrow())
        assertEquals(SessionState.EXHENTAI_FORBIDDEN, repository.sessionState.first())
    }

    @Test
    fun refreshParsesUsernameAndReadsUconfigSummary() = runBlocking {
        cookieStore.saveIdentityCookies("42", "hash", "ig")
        UConfigStore(cookieStore).write(
            UConfig.EMPTY
                .with(UConfigKey.IMAGE_SIZE, "1280")
                .with(UConfigKey.RESULT_COUNT, "25"),
            sites = listOf(Site.EHENTAI),
        )
        enqueueLoggedInHome()

        assertEquals(SessionState.LOGGED_IN, repository.refreshSession().successOrThrow())
        val info = repository.accountInfo.first()
        assertEquals(AccountStatus.SIGNED_IN, info.status)
        assertEquals("tester", info.username)
        assertEquals("1280", info.siteConfig.imageSize)
        assertEquals("25", info.siteConfig.resultCount)
        assertTrue(info.siteConfig.hasValues)
    }

    @Test
    fun loggedOutSessionWithStoredIdentityIsReportedAsExpired() = runBlocking {
        cookieStore.saveIdentityCookies("42", "hash", "ig")
        enqueueLoggedInHome()
        repository.refreshSession().successOrThrow()
        assertEquals("tester", repository.accountInfo.first().username)

        enqueueLoggedOutHome()
        assertEquals(SessionState.LOGGED_OUT, repository.refreshSession().successOrThrow())
        val info = repository.accountInfo.first()
        assertEquals(AccountStatus.EXPIRED, info.status)
        assertEquals("tester", info.username)
        assertTrue(repository.isSignedIn())
        assertFalse(cookieStore.all().isEmpty())

        repository.signOut().successOrThrow()
        val afterSignOut = repository.accountInfo.first()
        assertEquals(AccountStatus.SIGNED_OUT, afterSignOut.status)
        assertNull(afterSignOut.username)
        assertFalse(afterSignOut.siteConfig.hasValues)
        assertTrue(cookieStore.all().isEmpty())
    }

    @Test
    fun loggedOutSessionWithoutCookiesIsReportedAsSignedOut() = runBlocking {
        enqueueLoggedOutHome()
        assertEquals(SessionState.LOGGED_OUT, repository.refreshSession().successOrThrow())
        assertEquals(AccountStatus.SIGNED_OUT, repository.accountInfo.first().status)
        assertNull(repository.accountInfo.first().username)
    }

    @Test
    fun exhentaiForbiddenUpdatesAccountStatusWithUsername() = runBlocking {
        useExHentaiSite()
        cookieStore.saveIdentityCookies("42", "hash", "ig")
        enqueueLoggedInHome()
        server.enqueue(MockResponse().setResponseCode(403).setBody("forbidden"))

        assertEquals(SessionState.EXHENTAI_FORBIDDEN, repository.refreshSession().successOrThrow())
        val info = repository.accountInfo.first()
        assertEquals(AccountStatus.EXHENTAI_FORBIDDEN, info.status)
        assertEquals("tester", info.username)
    }

    @Test
    fun eHentaiSiteDoesNotProbeExHentaiAndIgnoresExFailure() = runBlocking {
        cookieStore.saveIdentityCookies("42", "hash", "ig")
        enqueueLoggedInHome()

        assertEquals(SessionState.LOGGED_IN, repository.refreshSession().successOrThrow())
        assertEquals(AccountStatus.SIGNED_IN, repository.accountInfo.first().status)
        assertEquals(1, server.requestCount)
        assertEquals("/home.php", server.takeRequest().path)
    }

    @Test
    fun switchingToExHentaiEnablesExHentaiProbe() = runBlocking {
        useExHentaiSite()
        cookieStore.saveIdentityCookies("42", "hash", "ig")
        enqueueLoggedInHome()
        server.enqueue(MockResponse().setResponseCode(500).setBody("error"))

        assertTrue(repository.refreshSession().failureOrThrow() is AppError.Http)
        assertEquals(2, server.requestCount)
        assertEquals("/home.php", server.takeRequest().path)
        assertEquals("/ex/", server.takeRequest().path)
    }

    @Test
    fun webViewCookieImportRequiresIdentityAndStoresMirroredCookies() = runBlocking {
        val incomplete = repository.importWebViewCookies("igneous=ig-only; uconfig=xr_1280").successOrThrow()
        assertFalse(incomplete.identityComplete)
        assertEquals(0, incomplete.importedCount)
        assertTrue(cookieStore.all().isEmpty())
        assertFalse(repository.isSignedIn())

        val header = "ipb_member_id=42; ipb_pass_hash=hash; igneous=ig; uconfig=xr_1280-rc_25"
        val imported = repository.importWebViewCookies(header).successOrThrow()
        assertTrue(imported.identityComplete)
        assertEquals(8, imported.importedCount)
        assertTrue(repository.isSignedIn())
        val info = repository.accountInfo.first()
        assertEquals(AccountStatus.SIGNED_IN, info.status)
        assertNull(info.username)
        val identityDomains = cookieStore.all()
            .filter { it.name == "ipb_member_id" }
            .map { it.domain }
            .toSet()
        assertEquals(setOf("localhost", "127.0.0.1"), identityDomains)
        assertTrue(cookieStore.all().any { it.name == "uconfig" })
    }

    @Test
    fun manualCookieImportValidatesFormatAndStoresIdentity() = runBlocking {
        val invalid = repository.importManualCookies("abc", "short", null).failureOrThrow()
        assertTrue(invalid is AppError.Parse)
        invalid as AppError.Parse
        assertEquals("cookies", invalid.pageType)
        assertEquals(listOf("ipb_member_id", "ipb_pass_hash"), invalid.missingFields)
        assertFalse(repository.isSignedIn())

        val hash = "abcdef0123456789abcdef0123456789"
        repository.importManualCookies(" 42 ", " $hash ", " ig ").successOrThrow()

        assertTrue(repository.isSignedIn())
        assertEquals(AccountStatus.SIGNED_IN, repository.accountInfo.first().status)
        val identityDomains = cookieStore.all()
            .filter { it.name == "ipb_pass_hash" }
            .map { it.domain }
            .toSet()
        assertEquals(setOf("localhost", "127.0.0.1"), identityDomains)
        assertEquals("ig", cookieStore.all().first { it.name == "igneous" }.value)
        assertEquals(hash, cookieStore.all().first { it.name == "ipb_pass_hash" }.value)
    }

    @Test
    fun parseCookiePasteDelegatesToIdentityParser() {
        val parsed = repository.parseCookiePaste("ipb_member_id: 42\nipb_pass_hash: abcdef\nigneous: ig")
        assertEquals(IdentityCookies(memberId = "42", passHash = "abcdef", igneous = "ig"), parsed)
    }

    @Test
    fun initialAccountStatusReflectsStoredIdentityCookies() = runBlocking {
        assertEquals(AccountStatus.SIGNED_OUT, repository.accountInfo.first().status)
        assertFalse(repository.accountInfo.first().hasStoredCookies)

        cookieStore.saveIdentityCookies("42", "hash", "ig")
        val fresh = AccountRepositoryImpl(
            siteContext = newSiteContext(server, cookieStore, clock),
            probeConfig = SessionProbeConfig(
                eHomeUrl = server.url("/home.php").toString(),
                exHomeUrl = server.url("/ex/").toString(),
            ),
        )
        assertEquals(AccountStatus.UNKNOWN, fresh.accountInfo.first().status)
        assertTrue(fresh.accountInfo.first().hasStoredCookies)
    }

    private fun enqueueLoggedInHomeWithoutUsername() {
        server.enqueue(
            MockResponse()
                .setHeader("Content-Type", "text/html; charset=utf-8")
                .setBody("<html><body><div>My Home</div></body></html>"),
        )
    }

    private fun enqueueHtmlResponse(body: String) {
        server.enqueue(
            MockResponse()
                .setHeader("Content-Type", "text/html; charset=utf-8")
                .setBody(body),
        )
    }

    private fun profileRepository(
        usernameFile: File? = null,
        site: Site = Site.EHENTAI,
    ): AccountRepositoryImpl {
        cookieStore.saveIdentityCookies("42", "hash", "ig")
        return AccountRepositoryImpl(
            siteContext = newSiteContext(server, cookieStore, clock, site = site),
            probeConfig = SessionProbeConfig(
                eHomeUrl = server.url("/home.php").toString(),
                exHomeUrl = server.url("/ex/").toString(),
            ),
            connectivity = FakeConnectivity(true),
            forumsUrl = server.url("/forums/").toString(),
            usernameFile = usernameFile,
        )
    }

    @Test
    fun refreshResolvesUsernameFromForumsHomeWhenHomePageLacksName() = runBlocking {
        val repo = profileRepository(site = Site.EXHENTAI)
        enqueueLoggedInHomeWithoutUsername()
        enqueueExPage()
        enqueueHtmlResponse(
            "<div id=\"userlinks\"><p class=\"home\"><b>Logged in as: " +
                "<a href=\"#\">forums-tester</a></b></p></div>",
        )

        assertEquals(SessionState.LOGGED_IN, repo.refreshSession().successOrThrow())
        assertEquals("forums-tester", repo.accountInfo.first().username)
        assertEquals("/home.php", server.takeRequest().path)
        assertEquals("/ex/", server.takeRequest().path)
        val forumsRequest = server.takeRequest()
        assertEquals("/forums/", forumsRequest.path)
        assertTrue(forumsRequest.getHeader("User-Agent")!!.contains("Mozilla/5.0"))
    }

    @Test
    fun refreshFollowsForumsProfileLinkToResolveDisplayName() = runBlocking {
        val repo = profileRepository(site = Site.EXHENTAI)
        enqueueLoggedInHomeWithoutUsername()
        enqueueExPage()
        enqueueHtmlResponse(
            "<div id=\"userlinks\"><p class=\"home\"><b>Logged in as: " +
                "<a href=\"index.php?showuser=6254716\">member</a></b></p></div>",
        )
        enqueueHtmlResponse("<div id=\"profilename\"><a href=\"index.php?showuser=6254716\">Profile Name</a></div>")

        assertEquals(SessionState.LOGGED_IN, repo.refreshSession().successOrThrow())
        assertEquals("Profile Name", repo.accountInfo.first().username)
        assertEquals("/home.php", server.takeRequest().path)
        assertEquals("/ex/", server.takeRequest().path)
        assertEquals("/forums/", server.takeRequest().path)
        assertEquals("/forums/index.php?showuser=6254716", server.takeRequest().path)
    }

    @Test
    fun refreshSkipsChallengeForumsPageWithoutUsername() = runBlocking {
        val repo = profileRepository(site = Site.EXHENTAI)
        enqueueLoggedInHomeWithoutUsername()
        enqueueExPage()
        enqueueHtmlResponse("<html><title>Just a moment...</title><div id=\"cf-chl\"></div></html>")

        assertEquals(SessionState.LOGGED_IN, repo.refreshSession().successOrThrow())
        assertNull(repo.accountInfo.first().username)
    }

    @Test
    fun resolvedUsernamePersistsAcrossInstancesAndClearsOnSignOut() = runBlocking {
        val usernameFile = File(tempFolder.root, "account_username.txt")
        val first = profileRepository(usernameFile = usernameFile, site = Site.EXHENTAI)
        enqueueLoggedInHomeWithoutUsername()
        enqueueExPage()
        enqueueHtmlResponse(
            "<div id=\"userlinks\"><p class=\"home\"><b>Logged in as: " +
                "<a href=\"#\">persisted</a></b></p></div>",
        )
        first.refreshSession().successOrThrow()
        assertEquals("persisted", usernameFile.readText())

        val fresh = AccountRepositoryImpl(
            siteContext = newSiteContext(server, cookieStore, clock),
            probeConfig = SessionProbeConfig(
                eHomeUrl = server.url("/home.php").toString(),
                exHomeUrl = server.url("/ex/").toString(),
            ),
            forumsUrl = server.url("/forums/").toString(),
            usernameFile = usernameFile,
        )
        assertEquals("persisted", fresh.accountInfo.first().username)

        fresh.signOut().successOrThrow()
        assertFalse(usernameFile.exists())
        val afterSignOut = AccountRepositoryImpl(
            siteContext = newSiteContext(server, cookieStore, clock),
            usernameFile = usernameFile,
        )
        assertNull(afterSignOut.accountInfo.first().username)
    }

    @Test
    fun storedIdentityCookiesReturnsCurrentCookiesForEditing() = runBlocking {
        val hash = "abcdef0123456789abcdef0123456789"
        repository.importManualCookies(" 42 ", " $hash ", " ig ").successOrThrow()

        assertEquals(
            IdentityCookies(memberId = "42", passHash = hash, igneous = "ig"),
            repository.storedIdentityCookies(),
        )
    }

    @Test
    fun updateUsernameStoresDisplayNameAndRejectsBlank() = runBlocking {
        val repo = repository

        repo.updateUsername(" reader ").successOrThrow()
        assertEquals("reader", repo.accountInfo.first().username)
        assertTrue(repo.updateUsername("  ").failureOrThrow() is AppError.Parse)
    }
}
