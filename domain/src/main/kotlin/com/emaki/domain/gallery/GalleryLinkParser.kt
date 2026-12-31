package com.emaki.domain.gallery

import java.net.URI

data class GalleryLink(
    val gid: Long,
    val token: String,
)

/** Parses official gallery detail links: `https://{e-hentai.org|exhentai.org}/g/<gid>/<token>/`. */
object GalleryLinkParser {
    private val ALLOWED_HOSTS = setOf("e-hentai.org", "exhentai.org")
    private val ALLOWED_SCHEMES = setOf("https", "http")
    private val TOKEN_PATTERN = Regex("[A-Za-z0-9_-]{1,64}")

    fun parseGalleryLink(url: String?): GalleryLink? {
        if (url.isNullOrBlank()) return null
        val uri = try {
            URI(url)
        } catch (_: Exception) {
            return null
        }
        val scheme = uri.scheme?.lowercase() ?: return null
        val host = uri.host?.lowercase() ?: return null
        if (scheme !in ALLOWED_SCHEMES || host !in ALLOWED_HOSTS) return null
        if (uri.userInfo != null || uri.port != -1) return null
        val rawPath = uri.rawPath ?: return null
        val segments = rawPath.removeSuffix("/").removePrefix("/").split('/')
        if (segments.size != 3 || segments[0] != "g") return null
        val gid = segments[1].toLongOrNull()?.takeIf { it > 0 } ?: return null
        val token = segments[2]
        if (!TOKEN_PATTERN.matches(token)) return null
        return GalleryLink(gid = gid, token = token)
    }
}
