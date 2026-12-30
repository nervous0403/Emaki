package com.emaki.core.network

data class NetworkProfile(
    val site: Site,
    val siteHost: String,
    val imageSource: ImageSourceSnapshot,
    val dns: DnsStatus,
    val rateLimit: RateLimitSnapshot,
    val recentFailures: List<RequestDiagnostic>,
    val verboseLogging: Boolean,
)

/**
 * Site-scoped policy bundle shared by browsing, reader and downloads:
 * image source selection, DNS/DoH, per-host rate limiting and diagnostics.
 * Everything exposed here is metadata only (no Cookie, header or URL token).
 */
class SiteNetworkPolicy(
    val profile: SiteProfile,
    val imageSources: ImageSourcePolicy,
    val dns: PolicyDns,
    val rateLimiter: HostRateLimiter,
    val requestDiagnostics: RequestDiagnostics,
    private val verboseLogging: Boolean = false,
) {
    fun imageRequest(
        url: String,
        referer: String = profile.baseUrl,
        extraHeaders: Map<String, String> = emptyMap(),
    ): HttpRequest = imageSources.buildRequest(url, referer, extraHeaders)

    fun networkProfile(failureLimit: Int = 10): NetworkProfile = NetworkProfile(
        site = profile.site,
        siteHost = profile.host,
        imageSource = imageSources.snapshot(),
        dns = dns.status(),
        rateLimit = rateLimiter.snapshot(),
        recentFailures = requestDiagnostics.failures(failureLimit),
        verboseLogging = verboseLogging,
    )
}
