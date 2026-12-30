package com.emaki.core.parser

import java.net.URI

/** Parses reader showpage links (`https://e-hentai.org/s/<pageToken>/<gid>-<pageNumber>`). */
object ShowPageUrlParser {
    private val PAGE_TOKEN_PATTERN = Regex("[0-9a-fA-F]{10}")

    fun parse(url: String?): ShowPageUrl? {
        val trimmed = url?.trim().orEmpty()
        if (trimmed.isEmpty()) return null
        val uri = try {
            URI(trimmed)
        } catch (e: Exception) {
            return null
        }
        if (!uri.scheme.equals("http", ignoreCase = true) && !uri.scheme.equals("https", ignoreCase = true)) {
            return null
        }
        if (uri.host.isNullOrBlank()) return null
        val segments = uri.path.orEmpty().trim('/').split('/').filter { it.isNotEmpty() }
        if (segments.size != 3 || segments[0].lowercase() != "s") return null
        val pageToken = segments[1]
        if (!PAGE_TOKEN_PATTERN.matches(pageToken)) return null
        val numberParts = segments[2].split('-')
        if (numberParts.size != 2) return null
        val gid = numberParts[0].toLongOrNull() ?: return null
        val pageNumber = numberParts[1].toIntOrNull() ?: return null
        if (gid <= 0 || pageNumber <= 0) return null
        return ShowPageUrl(gid = gid, pageToken = pageToken, pageNumber = pageNumber)
    }
}
