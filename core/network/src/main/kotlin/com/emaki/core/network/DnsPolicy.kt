package com.emaki.core.network

import com.emaki.core.common.time.Clock
import com.emaki.core.common.time.SystemClock
import okhttp3.Dns
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.dnsoverhttps.DnsOverHttps
import java.net.InetAddress
import java.net.UnknownHostException
import java.util.Locale

enum class DnsMode {
    SYSTEM,
    DOH,
}

enum class DohEndpointError {
    BLANK,
    MALFORMED,
    HTTPS_REQUIRED,
    CREDENTIALS_NOT_ALLOWED,
    FRAGMENT_NOT_ALLOWED,
}

sealed interface DohEndpointValidation {
    data class Valid(val endpoint: String) : DohEndpointValidation
    data class Invalid(val error: DohEndpointError) : DohEndpointValidation
}

object DohEndpointValidator {
    const val DEFAULT_ENDPOINT = "https://cloudflare-dns.com/dns-query"

    fun validate(raw: String?): DohEndpointValidation {
        val trimmed = raw?.trim()
        if (trimmed.isNullOrEmpty()) return DohEndpointValidation.Invalid(DohEndpointError.BLANK)
        val url = trimmed.toHttpUrlOrNull() ?: return DohEndpointValidation.Invalid(DohEndpointError.MALFORMED)
        if (url.scheme != "https") return DohEndpointValidation.Invalid(DohEndpointError.HTTPS_REQUIRED)
        if (url.username.isNotEmpty() || url.password.isNotEmpty()) {
            return DohEndpointValidation.Invalid(DohEndpointError.CREDENTIALS_NOT_ALLOWED)
        }
        if (url.fragment != null) return DohEndpointValidation.Invalid(DohEndpointError.FRAGMENT_NOT_ALLOWED)
        return DohEndpointValidation.Valid(url.toString())
    }
}

data class DnsPolicy(
    val mode: DnsMode = DnsMode.SYSTEM,
    val dohEndpoint: String? = null,
    val allowSystemFallback: Boolean = true,
    val dohCooldownMillis: Long = 60_000,
    val hostsEnabled: Boolean = false,
    val hostsOverrides: List<HostsOverride> = emptyList(),
    val builtInHostsEnabled: Boolean = false,
) {
    init {
        require(dohCooldownMillis >= 0) { "dohCooldownMillis must be >= 0" }
    }

    val effectiveDohEndpoint: String get() = dohEndpoint ?: DohEndpointValidator.DEFAULT_ENDPOINT
}

data class DnsStatus(
    val mode: DnsMode,
    val endpoint: String?,
    val endpointValid: Boolean,
    val dohHealthy: Boolean,
    val fallbackActive: Boolean,
    val lastFailureMillis: Long?,
    val lastFailureHost: String?,
    val lastFailureKind: String?,
    val consecutiveFailures: Int,
    val cooldownUntilMillis: Long?,
)

/**
 * Resolves hosts in this order: validated user hosts overrides -> built-in hosts -> DoH (when
 * enabled, valid and not cooling down) -> system DNS fallback. User overrides win over built-in
 * entries. DoH failures are recorded in [status] and logged; they never block the request when
 * fallback is allowed.
 */
class PolicyDns(
    private val policy: DnsPolicy,
    private val dohDns: Dns?,
    private val systemDns: Dns = Dns.SYSTEM,
    private val hosts: Map<String, List<InetAddress>> = emptyMap(),
    private val clock: Clock = SystemClock,
    private val logSink: (String) -> Unit = {},
) : Dns {
    private val lock = Any()
    private val validation: DohEndpointValidation? =
        if (policy.mode == DnsMode.DOH) DohEndpointValidator.validate(policy.effectiveDohEndpoint) else null
    private val endpointValid: Boolean = validation !is DohEndpointValidation.Invalid
    private var dohHealthy: Boolean = policy.mode != DnsMode.DOH || (endpointValid && dohDns != null)
    private var consecutiveFailures = 0
    private var lastFailureMillis: Long? = null
    private var lastFailureHost: String? = null
    private var lastFailureKind: String? = null
    private var dohUnavailableUntilMillis = 0L

    override fun lookup(hostname: String): List<InetAddress> {
        val normalized = hostname.lowercase(Locale.ROOT).trimEnd('.')
        hosts[normalized]?.takeIf { it.isNotEmpty() }?.let { return it }
        if (policy.mode == DnsMode.DOH && endpointValid && dohDns != null) {
            val now = clock.nowEpochMillis()
            val coolingDown = synchronized(lock) { now < dohUnavailableUntilMillis }
            if (!coolingDown) {
                try {
                    val resolved = dohDns.lookup(hostname)
                    if (resolved.isEmpty()) {
                        throw UnknownHostException("DoH returned no addresses for $hostname")
                    }
                    synchronized(lock) {
                        val recovered = !dohHealthy || consecutiveFailures > 0
                        dohHealthy = true
                        consecutiveFailures = 0
                        dohUnavailableUntilMillis = 0L
                        if (recovered) logSink("[dns] doh recovered host=$hostname")
                    }
                    return resolved
                } catch (e: Exception) {
                    recordDohFailure(hostname, e)
                    if (!policy.allowSystemFallback) {
                        throw if (e is UnknownHostException) {
                            e
                        } else {
                            UnknownHostException("DoH lookup failed for $hostname: ${e.javaClass.simpleName}")
                                .apply { initCause(e) }
                        }
                    }
                }
            } else if (!policy.allowSystemFallback) {
                throw UnknownHostException("DoH cooling down for $hostname")
            }
        }
        return systemDns.lookup(hostname)
    }

    private fun recordDohFailure(hostname: String, error: Exception) {
        val now = clock.nowEpochMillis()
        synchronized(lock) {
            dohHealthy = false
            consecutiveFailures++
            lastFailureMillis = now
            lastFailureHost = hostname
            lastFailureKind = error.javaClass.simpleName
            dohUnavailableUntilMillis = now + policy.dohCooldownMillis
        }
        logSink(
            "[dns] doh failed host=$hostname error=${error.javaClass.simpleName} " +
                "fallback=${if (policy.allowSystemFallback) "system" else "none"} " +
                "cooldownMs=${policy.dohCooldownMillis}",
        )
    }

    fun status(): DnsStatus {
        val now = clock.nowEpochMillis()
        synchronized(lock) {
            val coolingDown = now < dohUnavailableUntilMillis
            val fallbackActive = policy.mode == DnsMode.DOH && policy.allowSystemFallback &&
                (coolingDown || !endpointValid || dohDns == null)
            return DnsStatus(
                mode = policy.mode,
                endpoint = if (policy.mode == DnsMode.DOH) policy.effectiveDohEndpoint else null,
                endpointValid = endpointValid,
                dohHealthy = if (policy.mode == DnsMode.DOH && dohDns == null) false else dohHealthy,
                fallbackActive = fallbackActive,
                lastFailureMillis = lastFailureMillis,
                lastFailureHost = lastFailureHost,
                lastFailureKind = lastFailureKind,
                consecutiveFailures = consecutiveFailures,
                cooldownUntilMillis = dohUnavailableUntilMillis.takeIf { it > now },
            )
        }
    }

    companion object {
        fun create(
            policy: DnsPolicy,
            dohClient: OkHttpClient?,
            clock: Clock = SystemClock,
            systemDns: Dns = Dns.SYSTEM,
            logSink: (String) -> Unit = {},
        ): PolicyDns {
            val hosts = LinkedHashMap<String, List<InetAddress>>()
            if (policy.builtInHostsEnabled) {
                hosts.putAll(BuiltInHosts.addresses())
            }
            if (policy.hostsEnabled) {
                hosts.putAll(HostsOverridePolicy(enabled = true).validate(policy.hostsOverrides).accepted)
            }
            val dohDns: Dns? = if (policy.mode == DnsMode.DOH && dohClient != null) {
                when (val validation = DohEndpointValidator.validate(policy.effectiveDohEndpoint)) {
                    is DohEndpointValidation.Valid -> DnsOverHttps.Builder()
                        .client(dohClient)
                        .url(validation.endpoint.toHttpUrl())
                        .post(true)
                        .build()
                    is DohEndpointValidation.Invalid -> null
                }
            } else {
                null
            }
            return PolicyDns(policy, dohDns, systemDns, hosts, clock, logSink)
        }
    }
}
