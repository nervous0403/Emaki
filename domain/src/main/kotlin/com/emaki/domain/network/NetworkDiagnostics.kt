package com.emaki.domain.network

import com.emaki.domain.settings.ImageSourceChoice
import com.emaki.domain.settings.ProxyMode
import com.emaki.domain.settings.SiteChoice
import kotlinx.coroutines.flow.Flow

enum class HostsRejectReason {
    DISABLED,
    EMPTY_HOST,
    HOST_NOT_ALLOWED,
    EMPTY_ADDRESSES,
    INVALID_ADDRESS,
}

data class HostsRejectSummary(
    val host: String,
    val reason: HostsRejectReason,
)

data class HostsDiagnostics(
    val enabled: Boolean = false,
    val configuredCount: Int = 0,
    val acceptedCount: Int = 0,
    val rejected: List<HostsRejectSummary> = emptyList(),
)

data class ProxyDiagnostics(
    val mode: ProxyMode = ProxyMode.SYSTEM,
    val host: String? = null,
    val port: Int? = null,
    /** Manual proxy without host/port falls back to the system proxy. */
    val fallbackToSystem: Boolean = false,
)

data class DnsDiagnostics(
    val dohEnabled: Boolean = false,
    val endpoint: String? = null,
    val endpointValid: Boolean = true,
    val dohHealthy: Boolean = true,
    val fallbackActive: Boolean = false,
    val lastFailureHost: String? = null,
    val lastFailureKind: String? = null,
    val consecutiveFailures: Int = 0,
)

data class ImageSourceHealthSummary(
    val source: ImageSourceChoice,
    val consecutiveFailures: Int,
    val coolingDown: Boolean,
)

data class ImageSourceDiagnostics(
    val primary: ImageSourceChoice = ImageSourceChoice.EHGT,
    val active: ImageSourceChoice = ImageSourceChoice.EHGT,
    val health: List<ImageSourceHealthSummary> = emptyList(),
)

/** One failed-request metadata row: host/status/error class only, never URL, headers or bodies. */
data class NetworkFailureSummary(
    val timestampMillis: Long,
    val client: String,
    val method: String,
    val host: String,
    val statusCode: Int?,
    val errorType: String?,
    val durationMillis: Long,
    val attempt: Int,
    val maxAttempts: Int,
)

/** Redacted connection diagnostics shown in the site & network settings page. */
data class NetworkDiagnostics(
    val site: SiteChoice = SiteChoice.EHENTAI,
    val siteHost: String = "",
    val imageSource: ImageSourceDiagnostics = ImageSourceDiagnostics(),
    val dns: DnsDiagnostics = DnsDiagnostics(),
    val hosts: HostsDiagnostics = HostsDiagnostics(),
    val proxy: ProxyDiagnostics = ProxyDiagnostics(),
    val rateLimitMaxConcurrent: Int = 4,
    val rateLimitCoolingHosts: List<String> = emptyList(),
    val recentFailures: List<NetworkFailureSummary> = emptyList(),
    val verboseLogging: Boolean = false,
)

/** Read-only diagnostics boundary backed by the live network stack policy. */
interface NetworkDiagnosticsRepository {
    val diagnostics: Flow<NetworkDiagnostics>

    /** Re-reads the live network stack so recent failures and policy state are current. */
    suspend fun refresh()
}
