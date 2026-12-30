package com.emaki.core.network

import java.util.Locale

object SiteCookieNames {
    const val IPB_MEMBER_ID = "ipb_member_id"
    const val IPB_PASS_HASH = "ipb_pass_hash"
    const val IGNEOUS = "igneous"
    const val UCONFIG = "uconfig"
}

data class SiteCookiePolicy(
    val allowedDomains: Set<String> = DEFAULT_ALLOWED_DOMAINS,
    val identityDomains: List<String> = DEFAULT_IDENTITY_DOMAINS,
    val importDomains: List<String> = DEFAULT_IMPORT_DOMAINS,
) {
    init {
        require(allowedDomains.isNotEmpty()) { "allowedDomains must not be empty" }
        require(identityDomains.isNotEmpty()) { "identityDomains must not be empty" }
        require(importDomains.isNotEmpty()) { "importDomains must not be empty" }
    }

    fun isAllowedHost(host: String): Boolean = allowedDomains.any { matchesDomain(host, it) }

    companion object {
        const val E_HOST = "e-hentai.org"
        const val EX_HOST = "exhentai.org"
        const val FORUMS_HOST = "forums.e-hentai.org"

        val DEFAULT_ALLOWED_DOMAINS: Set<String> = setOf(E_HOST, EX_HOST, FORUMS_HOST)
        val DEFAULT_IDENTITY_DOMAINS: List<String> = listOf(E_HOST, EX_HOST, FORUMS_HOST)
        val DEFAULT_IMPORT_DOMAINS: List<String> = listOf(E_HOST, EX_HOST)

        val Default: SiteCookiePolicy = SiteCookiePolicy()

        fun matchesDomain(host: String, domain: String): Boolean {
            val normalizedHost = host.lowercase(Locale.ROOT).trimEnd('.')
            val normalizedDomain = domain.lowercase(Locale.ROOT).removePrefix(".").trimEnd('.')
            if (normalizedHost.isEmpty() || normalizedDomain.isEmpty()) return false
            if (normalizedHost == normalizedDomain) return true
            if (isIpAddress(normalizedHost)) return false
            return normalizedHost.endsWith(".$normalizedDomain")
        }

        private fun isIpAddress(host: String): Boolean {
            if (host.contains(':')) return true
            val parts = host.split('.')
            if (parts.size != 4) return false
            return parts.all { part -> part.isNotEmpty() && part.length <= 3 && part.all { it in '0'..'9' } }
        }
    }
}
