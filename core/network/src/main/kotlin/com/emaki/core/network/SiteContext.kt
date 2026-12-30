package com.emaki.core.network

import okhttp3.Cookie
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/**
 * Combines the active [SiteProfile] (settings), the session [CookieStore] and
 * the cookie-carrying site [HttpClient] for one site selection. The active
 * profile can be switched in place so shared site sources follow settings changes.
 */
class SiteContext(
    initialProfile: SiteProfile,
    val cookieStore: CookieStore,
    httpClient: HttpClient,
) {
    @Volatile
    private var activeProfile: SiteProfile = initialProfile

    @Volatile
    private var activeClient: HttpClient = httpClient

    val profile: SiteProfile get() = activeProfile
    val site: Site get() = profile.site
    val baseUrl: String get() = profile.baseUrl

    /** Site HTTP client for the active network policy; swapped in place after policy rebuilds. */
    val httpClient: HttpClient get() = activeClient

    /** Switches the active site profile; identity cookies stay shared across both sites. */
    fun switchSite(site: Site) {
        activeProfile = SiteProfile.of(site)
    }

    /** Replaces the site HTTP client after a network policy rebuild (DNS/Hosts/Proxy/logging). */
    fun switchClient(client: HttpClient) {
        activeClient = client
    }

    fun isSignedIn(): Boolean {
        val url = activeProfile.baseUrl.toHttpUrlOrNull() ?: return false
        return cookieStore.hasIdentityCookies(url)
    }

    fun cookiesForBase(): List<Cookie> {
        val url = activeProfile.baseUrl.toHttpUrlOrNull() ?: return emptyList()
        return cookieStore.cookies(url)
    }

    fun saveIdentityCookies(memberId: String, passHash: String, igneous: String?): List<Cookie> =
        cookieStore.saveIdentityCookies(memberId, passHash, igneous)

    /**
     * Imports a WebView `CookieManager.getCookie(pageUrl)` string; non-whitelisted
     * hosts yield nothing. Accepted cookies are mirrored to the shared site domains.
     */
    fun importWebViewCookies(pageUrl: String, cookieString: String?): List<Cookie> {
        val url = pageUrl.toHttpUrlOrNull() ?: return emptyList()
        val parsed = WebViewCookies.parseCookieString(url, cookieString, cookieStore.policy)
        if (parsed.isEmpty()) return emptyList()
        val mirrored = parsed.flatMap { WebViewCookies.mirrorForSiteImport(it, cookieStore.policy) }
        cookieStore.saveAll(mirrored)
        return mirrored
    }

    /** Exports cookies matching [url] as WebView `Set-Cookie` strings. */
    fun exportCookiesForWebView(url: String = profile.baseUrl): List<String> {
        val parsed = url.toHttpUrlOrNull() ?: return emptyList()
        return WebViewCookies.formatForWebView(parsed, cookieStore.cookies(parsed), cookieStore.policy)
    }

    fun uconfigStore(): UConfigStore = UConfigStore(cookieStore)

    fun signOut() = cookieStore.signOut()

    companion object {
        fun create(site: Site, cookieStore: CookieStore, clientFactory: HttpClientFactory): SiteContext =
            SiteContext(
                initialProfile = SiteProfile.of(site),
                cookieStore = cookieStore,
                httpClient = clientFactory.createSiteClient(),
            )
    }
}
