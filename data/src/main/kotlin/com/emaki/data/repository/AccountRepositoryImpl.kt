package com.emaki.data.repository

import com.emaki.core.common.connectivity.ConnectivityChecker
import com.emaki.core.common.result.AppError
import com.emaki.core.common.result.AppResult
import com.emaki.core.network.HttpRequest
import com.emaki.core.network.SessionProbeConfig
import com.emaki.core.network.SessionState as NetworkSessionState
import com.emaki.core.network.SessionValidator
import com.emaki.core.network.Site
import com.emaki.core.network.SiteContext
import com.emaki.core.network.SiteCookieNames
import com.emaki.core.network.SiteProfile
import com.emaki.core.network.UConfigKey
import com.emaki.core.network.UConfigStore
import com.emaki.core.network.WebViewCookies
import com.emaki.domain.account.AccountCookieRules
import com.emaki.domain.account.AccountInfo
import com.emaki.domain.account.AccountLogin
import com.emaki.domain.account.AccountProfileParser
import com.emaki.domain.account.AccountRepository
import com.emaki.domain.account.AccountStatus
import com.emaki.domain.account.IdentityCookies
import com.emaki.domain.account.SessionState
import com.emaki.domain.account.SiteConfigSummary
import com.emaki.domain.account.WebCookieImport
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import java.io.File
import java.util.Locale

class AccountRepositoryImpl(
    private val siteContext: SiteContext,
    private val probeConfig: SessionProbeConfig = SessionProbeConfig(),
    private val connectivity: ConnectivityChecker = ConnectivityChecker { true },
    private val forumsUrl: String = AccountLogin.FORUMS_URL,
    private val usernameFile: File? = null,
) : AccountRepository {
    private val validator = SessionValidator({ siteContext.httpClient }, probeConfig)
    private val uconfigStore = UConfigStore(siteContext.cookieStore)
    private val _accountInfo = MutableStateFlow(
        AccountInfo(
            status = if (siteContext.isSignedIn()) {
                AccountStatus.UNKNOWN
            } else {
                AccountStatus.SIGNED_OUT
            },
            username = if (siteContext.isSignedIn()) readPersistedUsername() else null,
            hasStoredCookies = siteContext.isSignedIn(),
        ),
    )

    override val sessionState: Flow<SessionState> =
        validator.state.map { it.toDomain() }.distinctUntilChanged()

    override val accountInfo: Flow<AccountInfo> = _accountInfo.asStateFlow()

    override fun isSignedIn(): Boolean = siteContext.isSignedIn()

    override fun parseCookiePaste(raw: String): IdentityCookies =
        WebViewCookies.parseIdentityPaste(raw).toDomain()

    override fun storedIdentityCookies(): IdentityCookies {
        val base = siteContext.cookiesForBase()
        val all = siteContext.cookieStore.all()
        fun value(name: String): String? =
            base.firstOrNull { it.name == name }?.value ?: all.firstOrNull { it.name == name }?.value
        return IdentityCookies(
            memberId = value(SiteCookieNames.IPB_MEMBER_ID),
            passHash = value(SiteCookieNames.IPB_PASS_HASH),
            igneous = value(SiteCookieNames.IGNEOUS),
        )
    }

    override suspend fun updateUsername(username: String): AppResult<Unit> {
        val cleaned = username.trim().takeIf { it.isNotEmpty() }
            ?: return AppResult.Failure(
                AppError.Parse(pageType = "profile", missingFields = listOf("display_name")),
            )
        _accountInfo.value = _accountInfo.value.copy(username = cleaned, hasStoredCookies = true)
        persistUsername(cleaned)
        return AppResult.Success(Unit)
    }

    override suspend fun importWebViewCookies(cookieHeader: String?): AppResult<WebCookieImport> {
        if (cookieHeader.isNullOrBlank()) {
            return AppResult.Success(WebCookieImport(identityComplete = false, importedCount = 0))
        }
        return try {
            val identity = WebViewCookies.parseIdentityPaste(cookieHeader)
            if (!identity.isComplete) {
                return AppResult.Success(WebCookieImport(identityComplete = false, importedCount = 0))
            }
            val imported = siteContext.importWebViewCookies(SiteProfile.EHENTAI.baseUrl, cookieHeader)
            if (imported.isEmpty()) {
                AppResult.Success(WebCookieImport(identityComplete = false, importedCount = 0))
            } else {
                clearPersistedUsername()
                _accountInfo.value = AccountInfo(
                    status = AccountStatus.SIGNED_IN,
                    username = null,
                    siteConfig = readSiteConfig(),
                    hasStoredCookies = true,
                )
                AppResult.Success(
                    WebCookieImport(
                        identityComplete = true,
                        importedCount = imported.size,
                    ),
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppResult.Failure(AppError.Storage(detail = e::class.simpleName))
        }
    }

    override suspend fun importManualCookies(
        memberId: String,
        passHash: String,
        igneous: String?,
    ): AppResult<Unit> {
        val id = memberId.trim()
        val hash = passHash.trim()
        val ig = igneous?.trim()?.takeIf { it.isNotEmpty() }
        val missing = buildList {
            if (!AccountCookieRules.isValidMemberId(id)) add("ipb_member_id")
            if (!AccountCookieRules.isValidPassHash(hash)) add("ipb_pass_hash")
        }
        if (missing.isNotEmpty()) {
            return AppResult.Failure(AppError.Parse(pageType = "cookies", missingFields = missing))
        }
        return try {
            siteContext.saveIdentityCookies(id, hash, ig)
            clearPersistedUsername()
            _accountInfo.value = AccountInfo(
                status = AccountStatus.SIGNED_IN,
                username = null,
                siteConfig = readSiteConfig(),
                hasStoredCookies = true,
            )
            AppResult.Success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppResult.Failure(AppError.Storage(detail = e::class.simpleName))
        }
    }

    override suspend fun refreshSession(): AppResult<SessionState> {
        if (!connectivity.isOnline()) return AppResult.Failure(AppError.Offline)
        return when (val result = validator.validate(probeConfigForSite())) {
            is AppResult.Success -> {
                val state = result.value.toDomain()
                applySessionState(state)
                if (state.isSignedInState() && _accountInfo.value.username.isNullOrBlank()) {
                    resolveProfileUsername()
                }
                AppResult.Success(state)
            }
            is AppResult.Failure -> result
        }
    }

    /** Only probe ExHentai access when ExHentai is the active site. */
    private fun probeConfigForSite(): SessionProbeConfig =
        if (siteContext.site == Site.EXHENTAI) probeConfig else probeConfig.copy(exHomeUrl = null)

    /**
     * Best-effort fallback for username lookup when the session validator could not extract it.
     * Some networks route forums behind a Cloudflare challenge; failures are ignored silently and
     * the user can still set a display name manually in the cookie editor.
     */
    private suspend fun resolveProfileUsername() {
        if (!connectivity.isOnline()) return
        val homeHtml = fetchForumsText(forumsUrl) ?: return
        if (isChallengePage(homeHtml)) return
        val profileUrl = AccountProfileParser.parseProfileUrl(homeHtml, forumsUrl)
        if (profileUrl != null) {
            val profileHtml = fetchForumsText(profileUrl)
            if (profileHtml != null && !isChallengePage(profileHtml)) {
                val profileName = AccountProfileParser.parseDisplayName(profileHtml)
                if (!profileName.isNullOrBlank()) {
                    updateUsername(profileName)
                    return
                }
            }
        }
        val homeName = AccountProfileParser.parseDisplayName(homeHtml) ?: return
        if (homeName.isNotBlank()) updateUsername(homeName)
    }

    private suspend fun fetchForumsText(url: String): String? {
        val result = try {
            siteContext.httpClient.execute(HttpRequest.get(url, FORUMS_HEADERS))
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            return null
        }
        return (result as? AppResult.Success)?.value?.text()
    }

    private fun isChallengePage(html: String): Boolean {
        val lower = html.lowercase(Locale.ROOT)
        return CHALLENGE_MARKERS.any { lower.contains(it) }
    }

    private fun readPersistedUsername(): String? {
        val file = usernameFile?.takeIf { it.isFile } ?: return null
        return runCatching { file.readText().trim() }
            .getOrNull()
            ?.takeIf { it.isNotEmpty() && it.length <= MAX_USERNAME_LENGTH }
    }

    private fun persistUsername(username: String) {
        val file = usernameFile ?: return
        runCatching {
            file.parentFile?.mkdirs()
            file.writeText(username)
        }
    }

    private fun clearPersistedUsername() {
        runCatching { usernameFile?.delete() }
    }

    override suspend fun signOut(): AppResult<Unit> = try {
        siteContext.signOut()
        validator.reset()
        clearPersistedUsername()
        _accountInfo.value = AccountInfo(status = AccountStatus.SIGNED_OUT, hasStoredCookies = false)
        AppResult.Success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        AppResult.Failure(AppError.Storage(detail = e::class.simpleName))
    }

    private fun applySessionState(state: SessionState) {
        val parsedUsername = validator.username.value
        val previous = _accountInfo.value
        val next = when (state) {
            SessionState.LOGGED_IN -> previous.copy(
                status = AccountStatus.SIGNED_IN,
                username = parsedUsername ?: previous.username,
                siteConfig = readSiteConfig(),
                hasStoredCookies = true,
            )
            SessionState.EXHENTAI_FORBIDDEN -> previous.copy(
                status = AccountStatus.EXHENTAI_FORBIDDEN,
                username = parsedUsername ?: previous.username,
                siteConfig = readSiteConfig(),
                hasStoredCookies = true,
            )
            SessionState.LOGGED_OUT -> if (siteContext.isSignedIn()) {
                previous.copy(
                    status = AccountStatus.EXPIRED,
                    siteConfig = readSiteConfig(),
                    hasStoredCookies = true,
                )
            } else {
                previous.copy(
                    status = AccountStatus.SIGNED_OUT,
                    username = null,
                    siteConfig = SiteConfigSummary(),
                    hasStoredCookies = false,
                ).also { clearPersistedUsername() }
            }
            SessionState.UNKNOWN -> previous
        }
        _accountInfo.value = next
    }

    private fun readSiteConfig(): SiteConfigSummary {
        val config = try {
            uconfigStore.read(siteContext.site)
        } catch (e: Exception) {
            return SiteConfigSummary()
        }
        return SiteConfigSummary(
            imageSize = config[UConfigKey.IMAGE_SIZE],
            resultCount = config[UConfigKey.RESULT_COUNT],
            layoutMode = config[UConfigKey.LAYOUT_MODE],
            excludedLanguages = config[UConfigKey.EXCLUDED_LANGUAGES],
        )
    }

    private fun NetworkSessionState.toDomain(): SessionState = when (this) {
        NetworkSessionState.UNKNOWN -> SessionState.UNKNOWN
        NetworkSessionState.LOGGED_OUT -> SessionState.LOGGED_OUT
        NetworkSessionState.LOGGED_IN -> SessionState.LOGGED_IN
        NetworkSessionState.EXHENTAI_FORBIDDEN -> SessionState.EXHENTAI_FORBIDDEN
    }

    private fun com.emaki.core.network.ParsedIdentityCookies.toDomain(): IdentityCookies =
        IdentityCookies(
            memberId = memberId,
            passHash = passHash,
            igneous = igneous,
        )

    private companion object {
        const val MAX_USERNAME_LENGTH = 64

        val FORUMS_HEADERS = mapOf(
            "User-Agent" to "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
                "(KHTML, like Gecko) Chrome/118.0.0.0 Safari/537.36",
            "Accept" to "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8",
            "Accept-Language" to "zh-CN,zh;q=0.9,en-US;q=0.8,en;q=0.7",
            "Referer" to "https://e-hentai.org/",
        )

        val CHALLENGE_MARKERS = listOf(
            "just a moment",
            "cf-chl",
            "challenge-platform",
            "checking your browser",
            "verify you are human",
            "attention required",
            "turnstile",
        )
    }
}

private fun SessionState.isSignedInState(): Boolean =
    this == SessionState.LOGGED_IN || this == SessionState.EXHENTAI_FORBIDDEN
