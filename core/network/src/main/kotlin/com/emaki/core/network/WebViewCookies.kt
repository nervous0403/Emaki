package com.emaki.core.network

import okhttp3.Cookie
import okhttp3.HttpUrl
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

data class ParsedIdentityCookies(
    val memberId: String? = null,
    val passHash: String? = null,
    val igneous: String? = null,
) {
    val isComplete: Boolean get() = !memberId.isNullOrBlank() && !passHash.isNullOrBlank()
}

/**
 * Pure conversions between WebView CookieManager formats and OkHttp cookies.
 * Hosts outside [SiteCookiePolicy.allowedDomains] are rejected.
 */
object WebViewCookies {
    private val EXPIRES_FORMATTER: DateTimeFormatter =
        DateTimeFormatter.ofPattern("EEE, dd MMM yyyy HH:mm:ss 'GMT'", Locale.US).withZone(ZoneOffset.UTC)

    /** Parses a `CookieManager.getCookie(url)` string (`name=value; name2=value2`). */
    fun parseCookieString(
        url: HttpUrl,
        cookieString: String?,
        policy: SiteCookiePolicy = SiteCookiePolicy.Default,
    ): List<Cookie> {
        if (cookieString.isNullOrBlank() || !policy.isAllowedHost(url.host)) return emptyList()
        val result = ArrayList<Cookie>()
        for (piece in cookieString.split(';')) {
            val trimmed = piece.trim()
            if (trimmed.isEmpty()) continue
            val cookie = Cookie.parse(url, trimmed) ?: continue
            if (policy.isAllowedHost(cookie.domain)) result.add(cookie)
        }
        return result
    }

    /** Formats one cookie as a `Set-Cookie` value for `CookieManager.setCookie(url, value)`. */
    fun formatSetCookie(cookie: Cookie): String {
        val builder = StringBuilder()
        builder.append(cookie.name).append('=').append(cookie.value)
        if (!cookie.hostOnly && cookie.domain.isNotEmpty()) {
            builder.append("; Domain=").append(cookie.domain)
        }
        builder.append("; Path=").append(cookie.path.ifEmpty { "/" })
        if (cookie.persistent && cookie.expiresAt > 0) {
            builder.append("; Expires=")
                .append(EXPIRES_FORMATTER.format(Instant.ofEpochMilli(cookie.expiresAt)))
        }
        if (cookie.secure) builder.append("; Secure")
        if (cookie.httpOnly) builder.append("; HttpOnly")
        return builder.toString()
    }

    /** Set-Cookie strings for cookies applicable to [url]; non-whitelisted hosts yield nothing. */
    fun formatForWebView(
        url: HttpUrl,
        cookies: Iterable<Cookie>,
        policy: SiteCookiePolicy = SiteCookiePolicy.Default,
        nowMillis: Long = System.currentTimeMillis(),
    ): List<String> {
        if (!policy.isAllowedHost(url.host)) return emptyList()
        return cookies.asSequence()
            .filter { policy.isAllowedHost(it.domain) && it.expiresAt > nowMillis && it.matches(url) }
            .map(::formatSetCookie)
            .toList()
    }

    /** Mirrors an imported WebView cookie to the shared site domains as a long-lived cookie. */
    fun mirrorForSiteImport(
        cookie: Cookie,
        policy: SiteCookiePolicy = SiteCookiePolicy.Default,
    ): List<Cookie> = policy.importDomains.map { domain ->
        Cookie.Builder()
            .name(cookie.name)
            .value(cookie.value)
            .domain(domain)
            .path(cookie.path.ifEmpty { "/" })
            .expiresAt(Long.MAX_VALUE)
            .apply { if (cookie.secure) secure() }
            .apply { if (cookie.httpOnly) httpOnly() }
            .build()
    }

    /**
     * Parses manual cookie paste in either `name: value` (one per line) or
     * `name=value; name2=value2` form. Only identity cookies are extracted.
     */
    fun parseIdentityPaste(raw: String): ParsedIdentityCookies {
        if (raw.isBlank()) return ParsedIdentityCookies()
        val normalized = raw
            .replace(Regex("(?i)<br\\s*/?>"), "\n")
            .replace(Regex("(?i)^\\s*cookie\\s*:\\s*"), "")
        var memberId: String? = null
        var passHash: String? = null
        var igneous: String? = null
        for (piece in normalized.split(';', '\n', '\r')) {
            val token = piece.trim()
            if (token.isEmpty()) continue
            val equals = token.indexOf('=')
            val colon = token.indexOf(':')
            val delimiter = when {
                equals >= 0 && colon >= 0 -> minOf(equals, colon)
                equals >= 0 -> equals
                colon >= 0 -> colon
                else -> -1
            }
            if (delimiter <= 0) continue
            val name = token.substring(0, delimiter).trim().lowercase(Locale.ROOT)
            val value = token.substring(delimiter + 1).trim().removeSurrounding("\"").removeSurrounding("'")
            if (value.isEmpty()) continue
            when (name) {
                SiteCookieNames.IPB_MEMBER_ID -> memberId = value
                SiteCookieNames.IPB_PASS_HASH -> passHash = value
                SiteCookieNames.IGNEOUS -> igneous = value
            }
        }
        return ParsedIdentityCookies(memberId, passHash, igneous)
    }
}
