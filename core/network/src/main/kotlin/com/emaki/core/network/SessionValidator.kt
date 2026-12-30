package com.emaki.core.network

import com.emaki.core.common.result.AppError
import com.emaki.core.common.result.AppResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.util.Locale

enum class SessionState {
    UNKNOWN,
    LOGGED_OUT,
    LOGGED_IN,
    EXHENTAI_FORBIDDEN,
}

data class SessionProbeConfig(
    val eHomeUrl: String = "https://e-hentai.org/home.php",
    /** When null, the ExHentai access probe is skipped. */
    val exHomeUrl: String? = "https://exhentai.org/",
)

/**
 * Lightweight session probe: reads the E home page to tell logged-in from
 * logged-out, then optionally probes ExHentai to detect the "Sad Panda" no-access state.
 * Network/probe failures leave both [state] and stored cookies untouched.
 */
class SessionValidator(
    private val httpClientProvider: () -> HttpClient,
    private val probeConfig: SessionProbeConfig = SessionProbeConfig(),
) {
    constructor(
        httpClient: HttpClient,
        probeConfig: SessionProbeConfig = SessionProbeConfig(),
    ) : this({ httpClient }, probeConfig)

    private val _state = MutableStateFlow(SessionState.UNKNOWN)
    val state: StateFlow<SessionState> = _state.asStateFlow()

    private val _username = MutableStateFlow<String?>(null)
    val username: StateFlow<String?> = _username.asStateFlow()

    suspend fun validate(probeConfig: SessionProbeConfig = this.probeConfig): AppResult<SessionState> {
        val httpClient = httpClientProvider()
        val homeResponse = when (val result = httpClient.execute(HttpRequest.get(probeConfig.eHomeUrl))) {
            is AppResult.Failure -> return result
            is AppResult.Success -> result.value
        }
        val homeBody = homeResponse.text()
        val homePath = homeResponse.url.toHttpUrlOrNull()?.encodedPath.orEmpty()
        val homeState = when (val probe = classifyHome(homeBody, homePath)) {
            is HomeProbe.State -> probe.state
            HomeProbe.Challenge -> return AppResult.Failure(AppError.SiteChallenge(reason = "session_probe"))
            HomeProbe.Unknown -> return AppResult.Failure(
                AppError.Parse(pageType = "session", missingFields = listOf("session_state")),
            )
        }
        val exHomeUrl = probeConfig.exHomeUrl
        val resolved = if (homeState == SessionState.LOGGED_IN && exHomeUrl != null) {
            when (val exResult = checkExAccess(exHomeUrl)) {
                is AppResult.Failure -> return exResult
                is AppResult.Success -> exResult.value
            }
        } else {
            homeState
        }
        if (resolved == SessionState.LOGGED_OUT) {
            _username.value = null
        } else {
            _username.value = parseUsername(homeBody) ?: _username.value
        }
        _state.value = resolved
        return AppResult.Success(resolved)
    }

    fun reset() {
        _state.value = SessionState.UNKNOWN
        _username.value = null
    }

    private suspend fun checkExAccess(exHomeUrl: String): AppResult<SessionState> {
        return when (val result = httpClientProvider().execute(HttpRequest.get(exHomeUrl))) {
            is AppResult.Failure -> {
                if (result.error == AppError.Http(403)) {
                    AppResult.Success(SessionState.EXHENTAI_FORBIDDEN)
                } else {
                    result
                }
            }
            is AppResult.Success -> {
                val forbidden = isExForbidden(result.value, exHomeUrl)
                AppResult.Success(if (forbidden) SessionState.EXHENTAI_FORBIDDEN else SessionState.LOGGED_IN)
            }
        }
    }

    private fun classifyHome(body: String, finalPath: String): HomeProbe {
        val lower = body.lowercase(Locale.ROOT)
        if (
            finalPath.contains("bounce_login", ignoreCase = true) ||
            LOGIN_REQUIRED_MARKERS.any { lower.contains(it) }
        ) {
            return HomeProbe.State(SessionState.LOGGED_OUT)
        }
        if (CHALLENGE_MARKERS.any { lower.contains(it) }) return HomeProbe.Challenge
        if (LOGGED_IN_MARKERS.any { lower.contains(it) }) return HomeProbe.State(SessionState.LOGGED_IN)
        // Logout links on the login page contain `act=Login&CODE=03`, so only treat a bare
        // login marker as logged out when no stronger logged-in marker matched.
        if (lower.contains("act=login")) return HomeProbe.State(SessionState.LOGGED_OUT)
        // `/home.php` is login-gated: an HTML page served without bouncing to the login page
        // means the stored cookies authenticated, even when the legacy "logged in as" copy is absent.
        if (looksLikeHtml(body)) return HomeProbe.State(SessionState.LOGGED_IN)
        return HomeProbe.Unknown
    }

    private fun looksLikeHtml(body: String): Boolean =
        body.contains("<!doctype", ignoreCase = true) ||
            body.contains("<html", ignoreCase = true) ||
            body.contains("<body", ignoreCase = true)

    private fun parseUsername(body: String): String? {
        for (pattern in USERNAME_PATTERNS) {
            val match = pattern.find(body) ?: continue
            val cleaned = match.groupValues[1]
                .replace(HTML_TAG, "")
                .replace("&amp;", "&")
                .replace("&#039;", "'")
                .replace("&quot;", "\"")
                .trim()
                .trimEnd('.', ',', ';')
            if (cleaned.isNotEmpty() && cleaned.length <= MAX_USERNAME_LENGTH) return cleaned
        }
        return null
    }

    private fun isExForbidden(response: RawResponse, exHomeUrl: String): Boolean {
        val contentType = response.header("Content-Type")?.lowercase(Locale.ROOT).orEmpty()
        if (contentType.startsWith("image/")) return true
        val disposition = response.header("Content-Disposition")?.lowercase(Locale.ROOT).orEmpty()
        if (disposition.contains("sadpanda")) return true
        val expectedHost = exHomeUrl.toHttpUrlOrNull()?.host
        val finalHost = response.url.toHttpUrlOrNull()?.host
        if (expectedHost != null && finalHost != null && !SiteCookiePolicy.matchesDomain(finalHost, expectedHost)) {
            return true
        }
        if (response.body.isEmpty()) return true
        return !response.text().contains('<')
    }

    private sealed interface HomeProbe {
        data class State(val state: SessionState) : HomeProbe

        data object Challenge : HomeProbe

        data object Unknown : HomeProbe
    }

    private companion object {
        const val MAX_USERNAME_LENGTH = 64

        val LOGGED_IN_MARKERS = listOf(
            "you are currently logged in",
            "you are now logged in as",
            "logged in as",
            "act=logout",
        )
        val LOGIN_REQUIRED_MARKERS = listOf(
            "you are not logged in",
            "you are not currently logged in",
            "currently not logged in",
            "this page requires you to log on",
            "you must be logged in",
        )
        val CHALLENGE_MARKERS = listOf(
            "just a moment",
            "cf-chl",
            "cf_chl",
            "challenge-platform",
            "checking your browser",
            "enable javascript and cookies to continue",
            "attention required! | cloudflare",
            "cf-turnstile",
        )
        val USERNAME_PATTERNS = listOf(
            Regex("""You are (?:now|currently) logged in as:\s*<a[^>]*>([^<]+)</a>""", RegexOption.IGNORE_CASE),
            Regex("""You are (?:now|currently) logged in as:\s*([^<\r\n]+)""", RegexOption.IGNORE_CASE),
            Regex("""Logged in as:\s*<a[^>]*>([^<]+)</a>""", RegexOption.IGNORE_CASE),
            Regex("""Logged in as:\s*([^<\r\n(]+)""", RegexOption.IGNORE_CASE),
        )
        val HTML_TAG = Regex("""<[^>]+>""")
    }
}
