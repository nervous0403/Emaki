package com.emaki.domain.settings

import java.net.URI
import java.util.Locale

enum class DohEndpointProblem {
    BLANK,
    MALFORMED,
    HTTPS_REQUIRED,
    CREDENTIALS_NOT_ALLOWED,
    FRAGMENT_NOT_ALLOWED,
}

sealed interface DohEndpointCheck {
    data class Valid(val endpoint: String) : DohEndpointCheck
    data class Invalid(val problem: DohEndpointProblem) : DohEndpointCheck
}

data class HostsOverrideParseResult(
    val entries: List<HostsOverrideEntry>,
    /** 1-based line numbers that failed `host=ip[,ip]` syntax. */
    val invalidLines: List<Int>,
)

data class ProxyFieldErrors(
    val hostBlank: Boolean = false,
    val portBlank: Boolean = false,
    val portInvalid: Boolean = false,
) {
    val hasErrors: Boolean get() = hostBlank || portBlank || portInvalid
}

data class ProxyInputValidation(
    val host: String,
    val port: Int?,
    val errors: ProxyFieldErrors = ProxyFieldErrors(),
) {
    val valid: Boolean get() = !errors.hasErrors && host.isNotEmpty() && port != null
}

/**
 * Pure validation/format rules for the site & network settings editors. The network layer keeps
 * its own authoritative validators (OkHttp URL parsing, hosts whitelist); these rules only stop
 * obviously invalid input from ever being persisted.
 */
object NetworkInputRules {
    fun validateDohEndpoint(raw: String): DohEndpointCheck {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return DohEndpointCheck.Invalid(DohEndpointProblem.BLANK)
        val uri = try {
            URI(trimmed)
        } catch (_: Exception) {
            return DohEndpointCheck.Invalid(DohEndpointProblem.MALFORMED)
        }
        val scheme = uri.scheme?.lowercase(Locale.ROOT)
            ?: return DohEndpointCheck.Invalid(DohEndpointProblem.MALFORMED)
        if (scheme != "https") return DohEndpointCheck.Invalid(DohEndpointProblem.HTTPS_REQUIRED)
        if (!uri.userInfo.isNullOrEmpty()) {
            return DohEndpointCheck.Invalid(DohEndpointProblem.CREDENTIALS_NOT_ALLOWED)
        }
        if (uri.fragment != null) return DohEndpointCheck.Invalid(DohEndpointProblem.FRAGMENT_NOT_ALLOWED)
        if (uri.host.isNullOrBlank()) return DohEndpointCheck.Invalid(DohEndpointProblem.MALFORMED)
        return DohEndpointCheck.Valid(trimmed)
    }

    fun validateManualProxy(host: String, portText: String): ProxyInputValidation {
        val trimmedHost = host.trim()
        val trimmedPort = portText.trim()
        val port = trimmedPort.toIntOrNull()?.takeIf { it in NetworkSettings.PROXY_PORT_RANGE }
        val errors = ProxyFieldErrors(
            hostBlank = trimmedHost.isEmpty(),
            portBlank = trimmedPort.isEmpty(),
            portInvalid = trimmedPort.isNotEmpty() && port == null,
        )
        return ProxyInputValidation(
            host = trimmedHost,
            port = port,
            errors = errors,
        )
    }

    fun parseHostsOverrides(text: String): HostsOverrideParseResult {
        val entries = mutableListOf<HostsOverrideEntry>()
        val invalid = mutableListOf<Int>()
        text.split('\n').forEachIndexed { index, rawLine ->
            val line = rawLine.trim()
            if (line.isEmpty() || line.startsWith('#')) return@forEachIndexed
            val separator = line.indexOf('=')
            if (separator <= 0 || separator == line.lastIndex) {
                invalid += index + 1
                return@forEachIndexed
            }
            val host = line.substring(0, separator).trim().lowercase(Locale.ROOT)
            val addresses = line.substring(separator + 1)
                .split(',')
                .map { it.trim() }
                .filter { it.isNotEmpty() }
            if (host.isEmpty() || host.any { it.isWhitespace() } || addresses.isEmpty()) {
                invalid += index + 1
                return@forEachIndexed
            }
            entries += HostsOverrideEntry(host = host, addresses = addresses)
        }
        return HostsOverrideParseResult(entries = entries, invalidLines = invalid)
    }

    fun formatHostsOverrides(entries: List<HostsOverrideEntry>): String =
        entries.joinToString("\n") { entry -> "${entry.host}=${entry.addresses.joinToString(",")}" }
}
