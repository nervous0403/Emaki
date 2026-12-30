package com.emaki.core.network

import java.net.InetAddress
import java.util.Locale

data class HostsOverride(val host: String, val addresses: List<String>)

enum class HostsOverrideRejectReason {
    DISABLED,
    EMPTY_HOST,
    HOST_NOT_ALLOWED,
    EMPTY_ADDRESSES,
    INVALID_ADDRESS,
}

data class RejectedHostsOverride(val override: HostsOverride, val reason: HostsOverrideRejectReason)

data class HostsOverrideValidation(
    val accepted: Map<String, List<InetAddress>>,
    val rejected: List<RejectedHostsOverride>,
)

/**
 * Hosts overrides are opt-in (advanced/debug settings) and only accepted for
 * whitelisted site/image domains with literal IP addresses.
 */
class HostsOverridePolicy(
    val enabled: Boolean = false,
    val allowedDomains: Set<String> = DEFAULT_ALLOWED_DOMAINS,
) {
    fun validate(overrides: List<HostsOverride>): HostsOverrideValidation {
        val accepted = LinkedHashMap<String, List<InetAddress>>()
        val rejected = mutableListOf<RejectedHostsOverride>()
        for (override in overrides) {
            val host = override.host.trim().lowercase(Locale.ROOT)
            val reason = when {
                !enabled -> HostsOverrideRejectReason.DISABLED
                host.isEmpty() -> HostsOverrideRejectReason.EMPTY_HOST
                allowedDomains.none { SiteCookiePolicy.matchesDomain(host, it) } ->
                    HostsOverrideRejectReason.HOST_NOT_ALLOWED
                override.addresses.isEmpty() -> HostsOverrideRejectReason.EMPTY_ADDRESSES
                override.addresses.any { !isValidIpLiteral(it.trim()) } -> HostsOverrideRejectReason.INVALID_ADDRESS
                else -> null
            }
            if (reason != null) {
                rejected += RejectedHostsOverride(override, reason)
                continue
            }
            accepted[host] = override.addresses.map { InetAddress.getByName(it.trim()) }
        }
        return HostsOverrideValidation(accepted, rejected)
    }

    companion object {
        val DEFAULT_ALLOWED_DOMAINS: Set<String> = setOf(
            "e-hentai.org",
            "exhentai.org",
            "forums.e-hentai.org",
            "ehgt.org",
            "hath.network",
        )

        private val IPV4 = Regex("^(\\d{1,3})\\.(\\d{1,3})\\.(\\d{1,3})\\.(\\d{1,3})$")
        private val IPV6_CHARS = Regex("^[0-9a-fA-F:.]+$")

        fun isValidIpLiteral(raw: String): Boolean {
            if (raw.isEmpty()) return false
            IPV4.matchEntire(raw)?.let { match ->
                return (1..4).all { index ->
                    val part = match.groupValues[index]
                    part.length <= 3 && part.toInt() in 0..255 && !(part.length > 1 && part.startsWith('0'))
                }
            }
            if (!raw.contains(':') || !IPV6_CHARS.matches(raw)) return false
            return try {
                InetAddress.getByName(raw)
                true
            } catch (e: Exception) {
                false
            }
        }
    }
}
