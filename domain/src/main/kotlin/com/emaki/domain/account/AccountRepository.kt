package com.emaki.domain.account

import com.emaki.core.common.result.AppResult
import kotlinx.coroutines.flow.Flow

enum class SessionState {
    UNKNOWN,
    LOGGED_OUT,
    LOGGED_IN,
    EXHENTAI_FORBIDDEN,
}

/**
 * Account session boundary. A failed probe never clears stored cookies and leaves the last
 * observed [sessionState] untouched.
 */
interface AccountRepository {
    val sessionState: Flow<SessionState>

    /** Rich account state for UI: login status, parsed username and site `uconfig` summary. */
    val accountInfo: Flow<AccountInfo>

    fun isSignedIn(): Boolean

    /** Parses pasted identity cookies (`name: value` lines or a `name=value; ...` header). */
    fun parseCookiePaste(raw: String): IdentityCookies

    /** Reads the currently stored identity cookies so the manual form can be edited in place. */
    fun storedIdentityCookies(): IdentityCookies

    /**
     * Imports WebView `CookieManager` cookies; persists them only when both identity cookies
     * (`ipb_member_id` + `ipb_pass_hash`) are present, mirroring to the shared E/EX domains.
     */
    suspend fun importWebViewCookies(cookieHeader: String?): AppResult<WebCookieImport>

    /** Validates and stores manually pasted identity cookies in the encrypted cookie store. */
    suspend fun importManualCookies(
        memberId: String,
        passHash: String,
        igneous: String?,
    ): AppResult<Unit>

    /** Stores the display name resolved from the IPB forums page or manual entry. */
    suspend fun updateUsername(username: String): AppResult<Unit>

    suspend fun refreshSession(): AppResult<SessionState>

    suspend fun signOut(): AppResult<Unit>
}
