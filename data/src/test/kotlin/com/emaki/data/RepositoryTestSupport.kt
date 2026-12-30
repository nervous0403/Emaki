package com.emaki.data

import android.app.Application
import androidx.room.Room
import com.emaki.core.common.connectivity.ConnectivityChecker
import com.emaki.core.common.result.AppError
import com.emaki.core.common.result.AppResult
import com.emaki.core.common.time.Clock
import com.emaki.core.database.EmakiDatabase
import com.emaki.core.network.CookieCipher
import com.emaki.core.network.CookieStore
import com.emaki.core.network.HttpClientFactory
import com.emaki.core.network.HttpTimeouts
import com.emaki.core.network.NetworkConfig
import com.emaki.core.network.RetryPolicy
import com.emaki.core.network.Site
import com.emaki.core.network.SiteContext
import com.emaki.core.network.SiteCookiePolicy
import com.emaki.core.network.SiteProfile
import com.emaki.data.remote.SiteContentSource
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.rules.TemporaryFolder
import java.io.File

internal const val TEST_NOW_MILLIS = 1_700_000_000_000L

internal class FakeClock(var nowMillis: Long = TEST_NOW_MILLIS) : Clock {
    override fun nowEpochMillis(): Long = nowMillis

    fun advanceBy(millis: Long) {
        nowMillis += millis
    }
}

internal class FakeConnectivity(var online: Boolean = true) : ConnectivityChecker {
    override fun isOnline(): Boolean = online
}

internal class TestCookieCipher : CookieCipher {
    override fun encrypt(plaintext: ByteArray): ByteArray = plaintext.copyOf()

    override fun decrypt(ciphertext: ByteArray): ByteArray = ciphertext.copyOf()
}

internal fun testCookiePolicy(): SiteCookiePolicy = SiteCookiePolicy(
    allowedDomains = SiteCookiePolicy.DEFAULT_ALLOWED_DOMAINS + setOf("localhost", "127.0.0.1"),
    identityDomains = listOf("localhost", "127.0.0.1"),
    importDomains = listOf("localhost", "127.0.0.1"),
)

internal fun newCookieStore(tempFolder: TemporaryFolder, clock: Clock): CookieStore =
    CookieStore(
        file = File(tempFolder.root, "cookies-${System.nanoTime()}.bin"),
        cipher = TestCookieCipher(),
        clock = clock,
        policy = testCookiePolicy(),
    )

internal fun newSiteContext(
    server: MockWebServer,
    cookieStore: CookieStore,
    clock: Clock,
    site: Site = Site.EHENTAI,
): SiteContext {
    val baseUrl = server.url("/").toString()
    val factory = HttpClientFactory(
        config = NetworkConfig(
            site = NetworkConfig().site.copy(
                timeouts = HttpTimeouts(
                    connectMillis = 1_000,
                    readMillis = 2_000,
                    writeMillis = 1_000,
                    callMillis = 5_000,
                ),
            ),
            retry = RetryPolicy(maxAttempts = 1),
        ),
        clock = clock,
        delayBeforeRetry = { },
        cookieJar = cookieStore,
    )
    return SiteContext(
        initialProfile = SiteProfile.of(site).copy(
            baseUrl = baseUrl,
            uconfigUrl = baseUrl + "uconfig.php",
        ),
        cookieStore = cookieStore,
        httpClient = factory.createSiteClient(),
    )
}

internal fun newSiteContentSource(
    server: MockWebServer,
    tempFolder: TemporaryFolder,
    clock: Clock,
    connectivity: ConnectivityChecker = ConnectivityChecker { true },
    signedIn: Boolean? = null,
): SiteContentSource {
    val siteContext = newSiteContext(server, newCookieStore(tempFolder, clock), clock)
    return SiteContentSource(
        httpClient = siteContext.httpClient,
        baseUrlProvider = { siteContext.baseUrl },
        apiUrlOverride = server.url("/api.php").toString(),
        signedIn = { signedIn ?: siteContext.isSignedIn() },
        signOutAction = { siteContext.signOut() },
        connectivity = connectivity,
    )
}

internal fun inMemoryDatabase(app: Application): EmakiDatabase =
    Room.inMemoryDatabaseBuilder(app, EmakiDatabase::class.java)
        .allowMainThreadQueries()
        .build()

internal fun readFixture(name: String): String {
    val candidates = listOf(
        File("../core/parser/src/test/resources/fixtures/$name"),
        File("core/parser/src/test/resources/fixtures/$name"),
        File("src/test/resources/fixtures/$name"),
    )
    val file = candidates.firstOrNull { it.isFile }
        ?: error("Missing fixture: $name (cwd=${File(".").absolutePath})")
    return file.readText(Charsets.UTF_8)
}

@Suppress("DEPRECATION")
internal fun MockWebServer.enqueueHtml(fixtureName: String) {
    enqueue(
        MockResponse()
            .setHeader("Content-Type", "text/html; charset=utf-8")
            .setBody(readFixture(fixtureName)),
    )
}

@Suppress("DEPRECATION")
internal fun MockWebServer.enqueueHtmlBody(body: String) {
    enqueue(
        MockResponse()
            .setHeader("Content-Type", "text/html; charset=utf-8")
            .setBody(body),
    )
}

@Suppress("DEPRECATION")
internal fun MockWebServer.enqueueJson(fixtureName: String) {
    enqueue(
        MockResponse()
            .setHeader("Content-Type", "application/json; charset=utf-8")
            .setBody(readFixture(fixtureName)),
    )
}

@Suppress("DEPRECATION")
internal fun MockWebServer.enqueueJsonBody(body: String) {
    enqueue(
        MockResponse()
            .setHeader("Content-Type", "application/json; charset=utf-8")
            .setBody(body),
    )
}

@Suppress("DEPRECATION")
internal fun MockWebServer.enqueueStatus(code: Int) {
    enqueue(MockResponse().setResponseCode(code).setBody("error"))
}

internal fun <T> AppResult<T>.successOrThrow(): T = when (this) {
    is AppResult.Success -> value
    is AppResult.Failure -> throw AssertionError("Expected success but got $error")
}

internal fun <T> AppResult<T>.failureOrThrow(): AppError = when (this) {
    is AppResult.Success -> throw AssertionError("Expected failure but got $value")
    is AppResult.Failure -> error
}
