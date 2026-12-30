package com.emaki.domain.gallery

import java.net.URI

/** Where a torrent link should be handed off when opened outside Emaki (no built-in BT engine). */
enum class TorrentLinkKind {
    MAGNET,
    WEB,
}

/**
 * Validates torrent links before they are copied or handed to an external app. Only magnet links
 * with a well-formed BitTorrent info hash and HTTPS torrent URLs are accepted; every other scheme
 * (`file:`, `content:`, `javascript:`, custom schemes, ...) is rejected.
 */
object TorrentLinkPolicy {
    private const val MAGNET_PREFIX = "magnet:"
    private val BTIH_HEX = Regex("^[0-9a-fA-F]{40}$")
    private val BTIH_BASE32 = Regex("^[A-Za-z2-7]{32}$")
    private val WEB_SCHEMES = setOf("https")

    fun classify(rawUrl: String?): TorrentLinkKind? {
        val url = rawUrl?.trim().orEmpty()
        if (url.isEmpty()) return null
        if (url.startsWith(MAGNET_PREFIX, ignoreCase = true)) {
            return if (isValidMagnet(url)) TorrentLinkKind.MAGNET else null
        }
        return if (isValidWebUrl(url)) TorrentLinkKind.WEB else null
    }

    fun isAllowed(rawUrl: String?): Boolean = classify(rawUrl) != null

    private fun isValidMagnet(url: String): Boolean {
        val query = url.substringAfter('?', "")
        if (query.isEmpty()) return false
        val xtValues = query.split('&')
            .mapNotNull { part ->
                val key = part.substringBefore('=', "")
                if (key.equals("xt", ignoreCase = true)) part.substringAfter('=', "") else null
            }
        return xtValues.any { xt ->
            val value = xt.trim()
            if (!value.startsWith("urn:btih:", ignoreCase = true)) return@any false
            val hash = value.substringAfter("urn:btih:", "")
            BTIH_HEX.matches(hash) || BTIH_BASE32.matches(hash)
        }
    }

    private fun isValidWebUrl(url: String): Boolean {
        val uri = runCatching { URI(url) }.getOrNull() ?: return false
        if (uri.scheme?.lowercase() !in WEB_SCHEMES) return false
        return !uri.host.isNullOrBlank()
    }
}
