package com.emaki.core.network

import java.net.InetAddress
import java.util.Locale

data class BuiltInHostEntry(
    val host: String,
    val addresses: List<String>,
    /**
     * True when the upstream resets ClientHellos carrying this host's SNI but still serves a
     * certificate valid for the hostname when no SNI is sent (Cloudflare default cert / ExHentai).
     */
    val bypassSni: Boolean,
)

/**
 * Built-in host-to-IP mappings used before DoH/system DNS so direct connections survive DNS
 * poisoning, mirroring the classic EhViewer built-in hosts.txt. Entries are refreshed with the
 * current site and image CDN addresses; user hosts overrides still take precedence.
 */
object BuiltInHosts {
    val entries: List<BuiltInHostEntry> = listOf(
        BuiltInHostEntry(
            host = "e-hentai.org",
            addresses = listOf("172.66.140.62", "172.66.132.196"),
            bypassSni = true,
        ),
        BuiltInHostEntry(
            host = "forums.e-hentai.org",
            addresses = listOf("172.66.140.62", "172.66.132.196"),
            bypassSni = true,
        ),
        BuiltInHostEntry(
            host = "upld.e-hentai.org",
            addresses = listOf("85.17.247.144", "95.211.142.153"),
            bypassSni = true,
        ),
        BuiltInHostEntry(
            host = "repo.e-hentai.org",
            addresses = listOf("85.17.247.144", "95.211.142.153"),
            bypassSni = true,
        ),
        BuiltInHostEntry(
            host = "ehgt.org",
            addresses = listOf("185.132.132.79", "62.112.8.152", "185.132.132.76"),
            bypassSni = false,
        ),
        BuiltInHostEntry(
            host = "exhentai.org",
            addresses = listOf(
                "178.175.132.22",
                "178.175.129.254",
                "178.175.128.254",
                "178.175.132.19",
                "178.175.132.20",
                "178.175.132.21",
                "178.175.128.251",
                "178.175.128.252",
                "178.175.128.253",
                "178.175.129.251",
                "178.175.129.252",
                "178.175.129.253",
            ),
            bypassSni = true,
        ),
        BuiltInHostEntry(
            host = "upld.exhentai.org",
            addresses = listOf("178.175.132.22", "178.175.129.254", "178.175.128.254"),
            bypassSni = true,
        ),
        BuiltInHostEntry(
            host = "s.exhentai.org",
            addresses = listOf(
                "178.175.129.253",
                "178.175.129.254",
                "178.175.128.253",
                "178.175.128.254",
                "178.175.132.21",
                "178.175.132.22",
            ),
            bypassSni = true,
        ),
    )

    private val addressesByHost: Map<String, List<InetAddress>> = entries.associate { entry ->
        entry.host to entry.addresses.map { InetAddress.getByName(it) }
    }

    private val sniBypassHosts: List<String> = entries.filter { it.bypassSni }.map { it.host.lowercase(Locale.ROOT) }

    fun addresses(): Map<String, List<InetAddress>> = addressesByHost

    fun lookup(hostname: String): List<InetAddress>? {
        val host = normalize(hostname)
        return addressesByHost[host]?.takeIf { it.isNotEmpty() }
    }

    fun shouldBypassSni(hostname: String): Boolean {
        val host = normalize(hostname)
        return sniBypassHosts.any { blocked -> host == blocked || host.endsWith(".$blocked") }
    }

    private fun normalize(hostname: String): String = hostname.lowercase(Locale.ROOT).trimEnd('.')
}
