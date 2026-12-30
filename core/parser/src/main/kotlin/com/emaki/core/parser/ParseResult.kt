package com.emaki.core.parser

sealed interface ParseResult<out T> {
    data class Success<T>(val value: T) : ParseResult<T>

    data object Empty : ParseResult<Nothing>

    data class Restricted(
        val reason: RestrictionReason,
        val detail: String? = null,
    ) : ParseResult<Nothing>

    data class Failure(
        val pageType: String,
        val missingFields: List<String> = emptyList(),
        val detail: String? = null,
    ) : ParseResult<Nothing>
}

enum class RestrictionReason {
    LOGIN_REQUIRED,
    CAPTCHA,
    GALLERY_UNAVAILABLE,
    CONTENT_RESTRICTED,
}

data class PageInfo(
    val currentPage: Int? = null,
    val totalPages: Int? = null,
    val firstUrl: String? = null,
    val prevUrl: String? = null,
    val nextUrl: String? = null,
    val lastUrl: String? = null,
) {
    /** Explicit pagination termination: there is a next page only when a next URL exists. */
    val hasNext: Boolean get() = !nextUrl.isNullOrBlank()

    val isLastPage: Boolean get() = !hasNext
}
