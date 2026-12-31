package com.emaki.data.support

import com.emaki.core.common.connectivity.ConnectivityChecker
import com.emaki.core.common.time.Clock
import com.emaki.core.common.time.SystemClock
import com.emaki.core.network.CookieStore
import com.emaki.core.network.DnsMode
import com.emaki.core.network.DnsPolicy
import com.emaki.core.network.HostsOverride
import com.emaki.core.network.HostsOverridePolicy
import com.emaki.core.network.HostsOverrideRejectReason
import com.emaki.core.network.HostsOverrideValidation
import com.emaki.core.network.HttpClient
import com.emaki.core.network.HttpClientFactory
import com.emaki.core.network.ImageHttpClient
import com.emaki.core.network.ImageSource
import com.emaki.core.network.ImageSourceConfig
import com.emaki.core.network.NetworkConfig
import com.emaki.core.network.NetworkLogSink
import com.emaki.core.network.NetworkProfile
import com.emaki.core.network.ProxyConfig
import com.emaki.core.network.Site
import com.emaki.core.network.SiteContext
import com.emaki.core.network.SiteNetworkPolicy
import com.emaki.core.network.SiteProfile
import com.emaki.data.remote.SiteContentSource
import com.emaki.domain.network.DnsDiagnostics
import com.emaki.domain.network.HostsDiagnostics
import com.emaki.domain.network.HostsRejectReason
import com.emaki.domain.network.HostsRejectSummary
import com.emaki.domain.network.ImageSourceDiagnostics
import com.emaki.domain.network.ImageSourceHealthSummary
import com.emaki.domain.network.NetworkDiagnostics
import com.emaki.domain.network.NetworkFailureSummary
import com.emaki.domain.network.ProxyDiagnostics
import com.emaki.domain.settings.AdvancedSettings
import com.emaki.domain.settings.ImageSourceChoice
import com.emaki.domain.settings.NetworkSettings
import com.emaki.domain.settings.ProxyMode
import com.emaki.domain.settings.SiteChoice
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Owns the live site network stack (site/image/DoH clients, DNS + image-source policies and
 * diagnostics). [apply] rebuilds that stack whenever persisted network settings change and swaps
 * the clients in place behind [siteContext], [siteContentSource] and [imageHttpClient], so every
 * repository/engine transparently uses the new policy for subsequent requests.
 */
class SiteNetworkRuntime(
    private val cookieStore: CookieStore,
    private val connectivity: ConnectivityChecker = ConnectivityChecker { true },
    private val clock: Clock = SystemClock,
    private val logSink: NetworkLogSink = NetworkLogSink.NoOp,
    initialNetwork: NetworkSettings = NetworkSettings(),
    initialAdvanced: AdvancedSettings = AdvancedSettings(),
) {
    private class Applied(
        val factory: HttpClientFactory,
        val policy: SiteNetworkPolicy,
        val network: NetworkSettings,
        val hostsValidation: HostsOverrideValidation,
        val proxyFallbackToSystem: Boolean,
        val downloadClient: HttpClient,
    )

    @Volatile
    private var applied: Applied

    val siteContext: SiteContext
    val imageHttpClient: ImageHttpClient
    val siteContentSource: SiteContentSource

    private val _diagnostics: MutableStateFlow<NetworkDiagnostics>
    val diagnostics: StateFlow<NetworkDiagnostics> get() = _diagnostics.asStateFlow()

    init {
        val first = build(initialNetwork, initialAdvanced, SiteProfile.of(initialNetwork.site.toNetworkSite()))
        applied = first
        siteContext = SiteContext(
            initialProfile = first.policy.profile,
            cookieStore = cookieStore,
            httpClient = first.factory.createSiteClient(),
        )
        imageHttpClient = ImageHttpClient(
            httpClient = first.factory.createImageClient(),
            policy = first.policy,
            connectivity = connectivity,
            logSink = { line -> logSink.log(line) },
            redirectingHttpClient = first.factory.createImageRedirectClient(),
        )
        siteContentSource = SiteContentSource(
            httpClientProvider = { siteContext.httpClient },
            baseUrlProvider = { siteContext.baseUrl },
            signedIn = { siteContext.isSignedIn() },
            signOutAction = { siteContext.signOut() },
            connectivity = connectivity,
            downloadClientProvider = { applied.downloadClient },
        )
        _diagnostics = MutableStateFlow(toDomainDiagnostics(first))
    }

    /**
     * Applies persisted settings to the live stack: switches the active site profile and rebuilds
     * site/image/DoH clients plus DNS, hosts, proxy and image-source policy. Diagnostics reset to
     * the freshly built policy (previous failures belonged to the old configuration).
     */
    fun apply(network: NetworkSettings, advanced: AdvancedSettings) {
        val profile = SiteProfile.of(network.site.toNetworkSite())
        siteContext.switchSite(profile.site)
        val next = build(network, advanced, profile)
        applied = next
        siteContext.switchClient(next.factory.createSiteClient())
        imageHttpClient.updateTransport(
            httpClient = next.factory.createImageClient(),
            policy = next.policy,
            redirectingHttpClient = next.factory.createImageRedirectClient(),
        )
        _diagnostics.value = toDomainDiagnostics(next)
    }

    fun snapshot(): NetworkProfile = applied.policy.networkProfile()

    /**
     * Client for GitHub Releases update checks. It inherits the live proxy/DNS/retry policy but is
     * built on demand because update checks are rare; site cookies are scoped to site hosts only.
     */
    fun updateHttpClient(): HttpClient = applied.factory.createSiteClient()

    /** Recomputes diagnostics from the live policy (picks up accumulated failures and health). */
    fun refreshDiagnostics() {
        _diagnostics.value = toDomainDiagnostics(applied)
    }

    private fun build(network: NetworkSettings, advanced: AdvancedSettings, profile: SiteProfile): Applied {
        val proxyConfig = when (network.proxyMode) {
            ProxyMode.SYSTEM -> ProxyConfig.System
            ProxyMode.NONE -> ProxyConfig.Direct
            ProxyMode.MANUAL -> if (network.manualProxyConfigured) {
                ProxyConfig.Manual(network.proxyHost!!.trim(), network.proxyPort!!)
            } else {
                ProxyConfig.System
            }
        }
        val hostsOverrides = network.hostsOverrides.map { HostsOverride(it.host, it.addresses) }
        val hostsValidation = HostsOverridePolicy(enabled = network.hostsOverrideEnabled).validate(hostsOverrides)
        val dnsPolicy = DnsPolicy(
            mode = if (network.dohEnabled) DnsMode.DOH else DnsMode.SYSTEM,
            dohEndpoint = network.dohEndpoint,
            hostsEnabled = network.hostsOverrideEnabled,
            hostsOverrides = hostsOverrides,
            builtInHostsEnabled = network.builtInHostsEnabled,
        )
        val factory = HttpClientFactory(
            config = NetworkConfig(
                dnsPolicy = dnsPolicy,
                proxy = proxyConfig,
                verboseLogging = advanced.verboseNetworkLogging,
            ),
            clock = clock,
            logSink = logSink,
            cookieJar = cookieStore,
        )
        val policy = factory.createSiteNetworkPolicy(
            profile = profile,
            imageConfig = ImageSourceConfig(primary = network.imageSource.toNetworkImageSource()),
        )
        return Applied(
            factory = factory,
            policy = policy,
            network = network,
            hostsValidation = hostsValidation,
            proxyFallbackToSystem = network.proxyFallsBackToSystem,
            downloadClient = factory.createSiteDownloadClient(),
        )
    }

    private fun toDomainDiagnostics(entry: Applied): NetworkDiagnostics {
        val profile = entry.policy.networkProfile()
        val image = profile.imageSource
        val dns = profile.dns
        return NetworkDiagnostics(
            site = profile.site.toDomainChoice(),
            siteHost = profile.siteHost,
            imageSource = ImageSourceDiagnostics(
                primary = image.primary.toDomainChoice(),
                active = image.active.toDomainChoice(),
                health = image.health.map { health ->
                    ImageSourceHealthSummary(
                        source = health.source.toDomainChoice(),
                        consecutiveFailures = health.consecutiveFailures,
                        coolingDown = health.unavailableUntilMillis != null,
                    )
                },
            ),
            dns = DnsDiagnostics(
                dohEnabled = dns.mode == DnsMode.DOH,
                endpoint = dns.endpoint,
                endpointValid = dns.endpointValid,
                dohHealthy = dns.dohHealthy,
                fallbackActive = dns.fallbackActive,
                lastFailureHost = dns.lastFailureHost,
                lastFailureKind = dns.lastFailureKind,
                consecutiveFailures = dns.consecutiveFailures,
            ),
            hosts = HostsDiagnostics(
                enabled = entry.network.hostsOverrideEnabled,
                configuredCount = entry.network.hostsOverrides.size,
                acceptedCount = entry.hostsValidation.accepted.size,
                rejected = entry.hostsValidation.rejected.map { rejected ->
                    HostsRejectSummary(
                        host = rejected.override.host,
                        reason = rejected.reason.toDomainReason(),
                    )
                },
            ),
            proxy = ProxyDiagnostics(
                mode = entry.network.proxyMode,
                host = entry.network.proxyHost,
                port = entry.network.proxyPort,
                fallbackToSystem = entry.proxyFallbackToSystem,
            ),
            rateLimitMaxConcurrent = profile.rateLimit.maxConcurrentPerHost,
            rateLimitCoolingHosts = profile.rateLimit.coolingHosts.keys.sorted(),
            recentFailures = profile.recentFailures.map { failure ->
                NetworkFailureSummary(
                    timestampMillis = failure.timestampMillis,
                    client = failure.client,
                    method = failure.method,
                    host = failure.host,
                    statusCode = failure.statusCode,
                    errorType = failure.errorType,
                    durationMillis = failure.durationMillis,
                    attempt = failure.attempt,
                    maxAttempts = failure.maxAttempts,
                )
            },
            verboseLogging = profile.verboseLogging,
        )
    }

    private companion object {
        fun Site.toDomainChoice(): SiteChoice = when (this) {
            Site.EHENTAI -> SiteChoice.EHENTAI
            Site.EXHENTAI -> SiteChoice.EXHENTAI
        }

        fun ImageSource.toDomainChoice(): ImageSourceChoice = when (this) {
            ImageSource.EHGT -> ImageSourceChoice.EHGT
            ImageSource.HATH -> ImageSourceChoice.HATH
        }

        fun HostsOverrideRejectReason.toDomainReason(): HostsRejectReason = when (this) {
            HostsOverrideRejectReason.DISABLED -> HostsRejectReason.DISABLED
            HostsOverrideRejectReason.EMPTY_HOST -> HostsRejectReason.EMPTY_HOST
            HostsOverrideRejectReason.HOST_NOT_ALLOWED -> HostsRejectReason.HOST_NOT_ALLOWED
            HostsOverrideRejectReason.EMPTY_ADDRESSES -> HostsRejectReason.EMPTY_ADDRESSES
            HostsOverrideRejectReason.INVALID_ADDRESS -> HostsRejectReason.INVALID_ADDRESS
        }
    }
}
