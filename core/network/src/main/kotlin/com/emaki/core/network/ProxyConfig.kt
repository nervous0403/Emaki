package com.emaki.core.network

import java.net.InetSocketAddress
import java.net.Proxy

/**
 * Proxy selection for the OkHttp client roles:
 * [System] keeps OkHttp's default system proxy selector, [Direct] disables proxying, and
 * [Manual] routes every request through the configured HTTP proxy.
 */
sealed interface ProxyConfig {
    data object System : ProxyConfig

    data object Direct : ProxyConfig

    data class Manual(val host: String, val port: Int) : ProxyConfig {
        init {
            require(host.isNotBlank()) { "proxy host must not be blank" }
            require(port in 1..65535) { "proxy port must be in 1..65535" }
        }

        fun toProxy(): Proxy = Proxy(Proxy.Type.HTTP, InetSocketAddress.createUnresolved(host, port))
    }
}
