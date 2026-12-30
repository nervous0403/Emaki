package com.emaki.data.diagnostics

import com.emaki.domain.diagnostics.ParseFailureSummary
import com.emaki.domain.network.NetworkDiagnostics
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

/**
 * Encodes the local diagnostics package (`emaki.diagnostics` v1). The payload only carries
 * app/device versions, the already-redacted [NetworkDiagnostics] snapshot and parser failure
 * field names; cookies, uconfig, URL tokens, headers and page content never enter the model.
 */
internal object DiagnosticsPackageCodec {
    const val FORMAT_ID = "emaki.diagnostics"
    const val CURRENT_VERSION = 1

    private val pretty = Json { prettyPrint = true }

    fun encode(
        generatedAtMillis: Long,
        appVersionName: String,
        appVersionCode: Long,
        buildType: String,
        sdkInt: Int,
        diagnostics: NetworkDiagnostics,
        parseFailures: List<ParseFailureSummary>,
    ): String = pretty.encodeToString(
        JsonElement.serializer(),
        buildJsonObject {
            put("format", FORMAT_ID)
            put("version", CURRENT_VERSION)
            put("generatedAt", generatedAtMillis)
            putJsonObject("app") {
                put("versionName", appVersionName)
                put("versionCode", appVersionCode)
                put("buildType", buildType)
            }
            putJsonObject("device") {
                put("sdkInt", sdkInt)
            }
            putJsonArray("redacted") {
                add("cookies")
                add("uconfig")
                add("url_tokens")
                add("request_headers")
                add("page_content")
            }
            putJsonObject("network") {
                put("site", diagnostics.site.name)
                put("siteHost", diagnostics.siteHost)
                putJsonObject("imageSource") {
                    put("primary", diagnostics.imageSource.primary.name)
                    put("active", diagnostics.imageSource.active.name)
                    putJsonArray("health") {
                        diagnostics.imageSource.health.forEach { summary ->
                            addJsonObject {
                                put("source", summary.source.name)
                                put("consecutiveFailures", summary.consecutiveFailures)
                                put("coolingDown", summary.coolingDown)
                            }
                        }
                    }
                }
                putJsonObject("dns") {
                    val dns = diagnostics.dns
                    put("dohEnabled", dns.dohEnabled)
                    put("endpoint", dns.endpoint)
                    put("endpointValid", dns.endpointValid)
                    put("dohHealthy", dns.dohHealthy)
                    put("fallbackActive", dns.fallbackActive)
                    put("lastFailureHost", dns.lastFailureHost)
                    put("lastFailureKind", dns.lastFailureKind)
                    put("consecutiveFailures", dns.consecutiveFailures)
                }
                putJsonObject("hosts") {
                    val hosts = diagnostics.hosts
                    put("enabled", hosts.enabled)
                    put("configuredCount", hosts.configuredCount)
                    put("acceptedCount", hosts.acceptedCount)
                    putJsonArray("rejected") {
                        hosts.rejected.forEach { entry ->
                            addJsonObject {
                                put("host", entry.host)
                                put("reason", entry.reason.name)
                            }
                        }
                    }
                }
                putJsonObject("proxy") {
                    val proxy = diagnostics.proxy
                    put("mode", proxy.mode.name)
                    put("host", proxy.host)
                    put("port", proxy.port)
                    put("fallbackToSystem", proxy.fallbackToSystem)
                }
                put("rateLimitMaxConcurrent", diagnostics.rateLimitMaxConcurrent)
                putJsonArray("rateLimitCoolingHosts") {
                    diagnostics.rateLimitCoolingHosts.forEach { add(it) }
                }
                putJsonArray("recentFailures") {
                    diagnostics.recentFailures.forEach { failure ->
                        addJsonObject {
                            put("timestampMillis", failure.timestampMillis)
                            put("client", failure.client)
                            put("method", failure.method)
                            put("host", failure.host)
                            put("statusCode", failure.statusCode)
                            put("errorType", failure.errorType)
                            put("durationMillis", failure.durationMillis)
                            put("attempt", failure.attempt)
                            put("maxAttempts", failure.maxAttempts)
                        }
                    }
                }
                put("verboseLogging", diagnostics.verboseLogging)
            }
            putJsonArray("parseFailures") {
                parseFailures.forEach { failure ->
                    addJsonObject {
                        put("timestampMillis", failure.timestampMillis)
                        put("pageType", failure.pageType)
                        putJsonArray("missingFields") {
                            failure.missingFields.forEach { add(it) }
                        }
                    }
                }
            }
        },
    )
}
