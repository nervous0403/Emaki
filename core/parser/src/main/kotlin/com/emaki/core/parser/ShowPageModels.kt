package com.emaki.core.parser

/** Parsed showpage (`/s/<pageToken>/<gid>-<pageNumber>`) content. */
data class ShowPageDto(
    val imageUrl: String,
    val originalImageUrl: String? = null,
    val showKey: String? = null,
    val skipHathKey: String? = null,
    val pageNumber: Int? = null,
    val totalPages: Int? = null,
    val width: Int? = null,
    val height: Int? = null,
    val fileName: String? = null,
    val fileSize: String? = null,
)

/**
 * Showpage outcomes are kept distinct so the reader pipeline can tell a normal loader page
 * from an unfinished loading page, a login wall, a restricted page or an exhausted image quota.
 */
sealed interface ShowPageParseResult {
    data class Image(val page: ShowPageDto) : ShowPageParseResult

    /** The page loaded without an image URL yet (loading/fail placeholder); retrying may succeed. */
    data object Loading : ShowPageParseResult

    /** The image quota is exhausted (`509.gif` placeholder from the image server). */
    data object QuotaExceeded : ShowPageParseResult

    data class Restricted(
        val reason: RestrictionReason,
        val detail: String? = null,
    ) : ShowPageParseResult

    data class Failure(
        val missingFields: List<String> = listOf("image"),
        val detail: String? = null,
    ) : ShowPageParseResult
}

/** Parsed components of a reader showpage URL (`/s/<pageToken>/<gid>-<pageNumber>`). */
data class ShowPageUrl(
    val gid: Long,
    val pageToken: String,
    /** 1-based site page number as used in the showpage URL. */
    val pageNumber: Int,
)
