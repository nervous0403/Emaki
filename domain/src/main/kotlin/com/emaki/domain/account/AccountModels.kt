package com.emaki.domain.account

import java.net.URI
import java.util.Locale

enum class AccountStatus {
    UNKNOWN,
    SIGNED_OUT,
    SIGNED_IN,
    EXPIRED,
    EXHENTAI_FORBIDDEN,
}

data class SiteConfigSummary(
    val imageSize: String? = null,
    val resultCount: String? = null,
    val layoutMode: String? = null,
    val excludedLanguages: String? = null,
) {
    val hasValues: Boolean
        get() = !imageSize.isNullOrBlank() ||
            !resultCount.isNullOrBlank() ||
            !layoutMode.isNullOrBlank() ||
            !excludedLanguages.isNullOrBlank()
}

data class AccountInfo(
    val status: AccountStatus = AccountStatus.UNKNOWN,
    val username: String? = null,
    val siteConfig: SiteConfigSummary = SiteConfigSummary(),
    val hasStoredCookies: Boolean = false,
)

data class IdentityCookies(
    val memberId: String? = null,
    val passHash: String? = null,
    val igneous: String? = null,
) {
    val isComplete: Boolean
        get() = !memberId.isNullOrBlank() && !passHash.isNullOrBlank()
}

data class WebCookieImport(
    val identityComplete: Boolean,
    val importedCount: Int,
)

object AccountCookieRules {
    fun isValidMemberId(value: String): Boolean =
        value.isNotEmpty() && value.all { it in '0'..'9' }

    /** Matches the long-standing forum pass hash shape: 32 lowercase alphanumerics. */
    fun isValidPassHash(value: String): Boolean =
        value.length == 32 && value.all { it in '0'..'9' || it in 'a'..'z' }
}

/** Web login flow constraints shared by the account feature and the data layer. */
object AccountLogin {
    const val LOGIN_URL: String = "https://forums.e-hentai.org/index.php?act=Login"
    const val REGISTER_URL: String = "https://forums.e-hentai.org/index.php?act=Reg&CODE=00"
    const val FORUMS_URL: String = "https://forums.e-hentai.org/"

    val COOKIE_URLS: List<String> = listOf(
        "https://e-hentai.org/",
        "https://forums.e-hentai.org/",
        "https://exhentai.org/",
    )

    private val ALLOWED_HOSTS: List<String> = listOf(
        "e-hentai.org",
        "exhentai.org",
        "forums.e-hentai.org",
    )

    /** Only HTTPS pages on the site/login host whitelist may stay inside the WebView. */
    fun isAllowedUrl(url: String): Boolean {
        val uri = runCatching { URI(url) }.getOrNull() ?: return false
        if (!uri.scheme.equals("https", ignoreCase = true)) return false
        val host = uri.host?.lowercase(Locale.ROOT) ?: return false
        return ALLOWED_HOSTS.any { allowed -> host == allowed || host.endsWith(".$allowed") }
    }

    /** Returns [url] when it is an http(s) URL that should be handed to the system browser. */
    fun externalBrowserUrl(url: String): String? {
        val uri = runCatching { URI(url) }.getOrNull() ?: return null
        val scheme = uri.scheme?.lowercase(Locale.ROOT) ?: return null
        if (scheme != "http" && scheme != "https") return null
        if (uri.host.isNullOrBlank()) return null
        return url
    }
}

/** Extracts the signed-in display name from the IPB forums home/profile/login-result HTML. */
object AccountProfileParser {
    private val NOW_LOGGED_IN_LINK = Regex(
        """You\s+are\s+(?:now|currently)\s+logged\s+in\s+as:?\s*(?:<[^>]+>\s*)*<a[^>]*>([^<]+)</a>""",
        RegexOption.IGNORE_CASE,
    )
    private val LOGGED_IN_LINK = Regex(
        """Logged\s+in\s+as:\s*(?:<[^>]+>\s*)*<a[^>]*>([^<]+)</a>""",
        RegexOption.IGNORE_CASE,
    )
    private val NOW_LOGGED_IN_TEXT = Regex(
        """You\s+are\s+(?:now|currently)\s+logged\s+in\s+as:?\s*(?:<[^>]+>\s*)*([^<\r\n]+)""",
        RegexOption.IGNORE_CASE,
    )
    private val LOGGED_IN_TEXT = Regex(
        """Logged\s+in\s+as:\s*(?:<[^>]+>\s*)*([^<\r\n(]+)""",
        RegexOption.IGNORE_CASE,
    )
    private val USERLINKS_SHOWUSER = Regex(
        """id=["']userlinks["'][\s\S]{0,3000}?<a[^>]*showuser=\d+[^>]*>([^<]+)</a>""",
        RegexOption.IGNORE_CASE,
    )
    private val USERLINKS_PROFILE_HREF = Regex(
        """id=["']userlinks["'][\s\S]{0,3000}?<a[^>]*href=["']([^"']*showuser=\d+[^"']*)["']""",
        RegexOption.IGNORE_CASE,
    )
    private val PROFILENAME = Regex(
        """id=["']profilename["'][^>]*>\s*(?:<[^>]+>\s*)*([^<\r\n]+)""",
        RegexOption.IGNORE_CASE,
    )
    private val TAG = Regex("<[^>]+>")

    fun parseDisplayName(html: String?): String? {
        if (html.isNullOrBlank()) return null
        val normalized = normalizeHtml(html)
        val patterns = listOf(
            NOW_LOGGED_IN_LINK,
            LOGGED_IN_LINK,
            NOW_LOGGED_IN_TEXT,
            LOGGED_IN_TEXT,
            USERLINKS_SHOWUSER,
            PROFILENAME,
        )
        for (pattern in patterns) {
            val name = pattern.find(normalized)?.groupValues?.get(1)?.let(::clean)
            if (!name.isNullOrEmpty() && name.length <= MAX_DISPLAY_NAME) return name
        }
        return null
    }

    /** Resolves the first `showuser` link inside `#userlinks` to an absolute forums URL. */
    fun parseProfileUrl(html: String?, baseUrl: String = AccountLogin.FORUMS_URL): String? {
        if (html.isNullOrBlank()) return null
        val raw = USERLINKS_PROFILE_HREF.find(normalizeHtml(html))
            ?.groupValues?.get(1)
            ?.replace("&amp;", "&")
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: return null
        val resolved = runCatching { URI(baseUrl).resolve(raw).toString() }.getOrNull() ?: return null
        val baseUri = runCatching { URI(baseUrl) }.getOrNull() ?: return null
        val resolvedUri = runCatching { URI(resolved) }.getOrNull() ?: return null
        val sameHost = !baseUri.host.isNullOrBlank() &&
            baseUri.host.equals(resolvedUri.host, ignoreCase = true)
        val scheme = resolvedUri.scheme?.lowercase(Locale.ROOT)
        val baseScheme = baseUri.scheme?.lowercase(Locale.ROOT)
        return when {
            scheme == "https" && (AccountLogin.isAllowedUrl(resolved) || sameHost) -> resolved
            scheme == "http" && baseScheme == "http" && sameHost -> resolved
            else -> null
        }
    }

    /** Unescapes JSON/HTML forms returned by WebView `evaluateJavascript` before matching. */
    private fun normalizeHtml(html: String): String = html
        .replace("\\u003C", "<")
        .replace("\\u003c", "<")
        .replace("\\&quot;", "\"")
        .replace("&quot;", "\"")
        .replace("\\\"", "\"")
        .replace("&nbsp;", " ")
        .replace("\\n", "")
        .replace("\\t", "")

    private fun clean(raw: String): String = raw
        .replace(TAG, "")
        .replace("&amp;", "&")
        .replace("&#039;", "'")
        .replace("&quot;", "\"")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .trim()
        .trimEnd('.', ',', ';')

    private const val MAX_DISPLAY_NAME = 64
}
