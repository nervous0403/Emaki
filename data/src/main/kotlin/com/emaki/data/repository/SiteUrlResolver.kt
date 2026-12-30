package com.emaki.data.repository

import java.net.URL

/** Resolves a site-provided pagination URL against the active site base, rejecting other hosts or schemes. */
internal fun resolveSitePageUrl(baseUrl: String, nextUrl: String): String? {
    val trimmed = nextUrl.trim()
    if (trimmed.isEmpty()) return null
    return try {
        val base = URL(baseUrl)
        val target = URL(base, trimmed)
        when {
            !target.host.equals(base.host, ignoreCase = true) -> null
            target.protocol != base.protocol -> null
            target.protocol != "https" && target.protocol != "http" -> null
            else -> target.toString()
        }
    } catch (_: Exception) {
        null
    }
}
