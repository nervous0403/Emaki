package com.emaki.core.common.result

enum class NetworkFailureKind {
    DNS,
    CONNECT,
    TLS,
    PROTOCOL,
    IO,
    INVALID_URL,
    UNKNOWN,
}

/**
 * Unified error model shared across data, domain and UI layers.
 * UI renders [messageKey] as a string resource; it never parses exception text.
 */
sealed interface AppError {
    val retryable: Boolean
    val messageKey: String

    data class Network(
        val kind: NetworkFailureKind = NetworkFailureKind.IO,
    ) : AppError {
        override val retryable: Boolean get() = kind != NetworkFailureKind.INVALID_URL
        override val messageKey: String get() = "error_network"
    }

    data object Timeout : AppError {
        override val retryable: Boolean get() = true
        override val messageKey: String get() = "error_timeout"
    }

    data class Http(
        val code: Int,
    ) : AppError {
        override val retryable: Boolean get() = code == 408 || code >= 500
        override val messageKey: String get() = "error_http"
    }

    data class RateLimited(
        val retryAfterSeconds: Long? = null,
    ) : AppError {
        override val retryable: Boolean get() = true
        override val messageKey: String get() = "error_rate_limited"
    }

    data class AuthRequired(
        val reason: String? = null,
    ) : AppError {
        override val retryable: Boolean get() = false
        override val messageKey: String get() = "error_auth_required"
    }

    data class SiteChallenge(
        val reason: String? = null,
    ) : AppError {
        override val retryable: Boolean get() = false
        override val messageKey: String get() = "error_site_challenge"
    }

    data class Parse(
        val pageType: String? = null,
        val missingFields: List<String> = emptyList(),
        val detail: String? = null,
    ) : AppError {
        override val retryable: Boolean get() = false
        override val messageKey: String get() = "error_parse"
    }

    /** Encoded image bytes could not be decoded into a displayable page (reader pipeline). */
    data class Decode(
        val detail: String? = null,
    ) : AppError {
        override val retryable: Boolean get() = false
        override val messageKey: String get() = "error_decode"
    }

    data class Storage(
        val detail: String? = null,
    ) : AppError {
        override val retryable: Boolean get() = false
        override val messageKey: String get() = "error_storage"
    }

    /** No usable network connection; checked before issuing remote calls so offline fails fast. */
    data object Offline : AppError {
        override val retryable: Boolean get() = true
        override val messageKey: String get() = "error_offline"
    }

    data object Cancelled : AppError {
        override val retryable: Boolean get() = false
        override val messageKey: String get() = "error_cancelled"
    }
}
