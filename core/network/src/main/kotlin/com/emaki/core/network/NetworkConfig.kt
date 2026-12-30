package com.emaki.core.network

import okhttp3.EventListener

data class HttpTimeouts(
    val connectMillis: Long,
    val readMillis: Long,
    val writeMillis: Long,
    val callMillis: Long,
) {
    init {
        require(connectMillis > 0) { "connectMillis must be > 0" }
        require(readMillis > 0) { "readMillis must be > 0" }
        require(writeMillis > 0) { "writeMillis must be > 0" }
        require(callMillis > 0) { "callMillis must be > 0" }
    }
}

data class HttpClientProfile(
    val timeouts: HttpTimeouts,
    val followRedirects: Boolean,
    val followSslRedirects: Boolean,
    val retryOnConnectionFailure: Boolean,
    val maxIdleConnections: Int,
    val keepAliveMinutes: Long,
    val defaultHeaders: Map<String, String> = emptyMap(),
) {
    init {
        require(maxIdleConnections > 0) { "maxIdleConnections must be > 0" }
        require(keepAliveMinutes > 0) { "keepAliveMinutes must be > 0" }
    }
}

private const val DEFAULT_USER_AGENT = "Emaki (Android)"

private val DEFAULT_SITE_HEADERS = mapOf(
    "User-Agent" to DEFAULT_USER_AGENT,
    "Accept" to "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8",
    "Accept-Language" to "zh-CN,zh;q=0.9,en;q=0.8",
)

private val DEFAULT_IMAGE_HEADERS = mapOf(
    "User-Agent" to DEFAULT_USER_AGENT,
    "Accept" to "image/avif,image/webp,image/apng,image/*,*/*;q=0.8",
)

private val DEFAULT_DOH_HEADERS = mapOf(
    "User-Agent" to DEFAULT_USER_AGENT,
    "Accept" to "application/dns-message",
)

data class NetworkConfig(
    val site: HttpClientProfile = HttpClientProfile(
        timeouts = HttpTimeouts(
            connectMillis = 10_000,
            readMillis = 15_000,
            writeMillis = 15_000,
            callMillis = 30_000,
        ),
        followRedirects = true,
        followSslRedirects = true,
        retryOnConnectionFailure = true,
        maxIdleConnections = 8,
        keepAliveMinutes = 5,
        defaultHeaders = DEFAULT_SITE_HEADERS,
    ),
    val image: HttpClientProfile = HttpClientProfile(
        timeouts = HttpTimeouts(
            connectMillis = 10_000,
            readMillis = 20_000,
            writeMillis = 20_000,
            callMillis = 45_000,
        ),
        followRedirects = false,
        followSslRedirects = false,
        retryOnConnectionFailure = true,
        maxIdleConnections = 16,
        keepAliveMinutes = 5,
        defaultHeaders = DEFAULT_IMAGE_HEADERS,
    ),
    val doh: HttpClientProfile = HttpClientProfile(
        timeouts = HttpTimeouts(
            connectMillis = 5_000,
            readMillis = 5_000,
            writeMillis = 5_000,
            callMillis = 10_000,
        ),
        followRedirects = true,
        followSslRedirects = true,
        retryOnConnectionFailure = true,
        maxIdleConnections = 4,
        keepAliveMinutes = 2,
        defaultHeaders = DEFAULT_DOH_HEADERS,
    ),
    val retry: RetryPolicy = RetryPolicy(),
    val rateLimit: RateLimitConfig = RateLimitConfig(),
    val dnsPolicy: DnsPolicy = DnsPolicy(),
    val proxy: ProxyConfig = ProxyConfig.System,
    val verboseLogging: Boolean = false,
    val diagnosticCapacity: Int = 50,
    val eventListener: EventListener = EventListener.NONE,
) {
    init {
        require(diagnosticCapacity > 0) { "diagnosticCapacity must be > 0" }
    }
}
