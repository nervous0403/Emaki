package com.emaki.data.settings

import com.emaki.domain.settings.AppSettings
import com.emaki.domain.settings.AppearanceSettings
import com.emaki.domain.settings.AdvancedSettings
import com.emaki.domain.settings.DohEndpointCheck
import com.emaki.domain.settings.DownloadSettings
import com.emaki.domain.settings.HostsOverrideEntry
import com.emaki.domain.settings.NetworkInputRules
import com.emaki.domain.settings.NetworkSettings
import com.emaki.domain.settings.ReadingSettings
import com.emaki.domain.settings.SettingsTransferError
import com.emaki.domain.settings.SettingsTransferFormat
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put

internal sealed interface TransferDecodeResult {
    data class Parsed(
        val appearance: AppearanceSettings? = null,
        val reading: ReadingSettings? = null,
        val download: DownloadSettings? = null,
        val network: NetworkSettings? = null,
        val advanced: AdvancedSettings? = null,
    ) : TransferDecodeResult

    data class Rejected(val error: SettingsTransferError) : TransferDecodeResult
}

private class InvalidTransferValue : Exception()

/**
 * Versioned JSON codec for settings-only export/import. Only the five non-secret preference
 * groups are encoded; onboarding consent/security lock and all Cookie/uconfig data are absent.
 */
internal object SettingsTransferCodec {
    private val pretty = Json { prettyPrint = true }
    private val lenient = Json { ignoreUnknownKeys = true }

    fun encode(settings: AppSettings, exportedAtMillis: Long): String = pretty.encodeToString(
        JsonElement.serializer(),
        buildJsonObject {
            put("format", SettingsTransferFormat.ID)
            put("version", SettingsTransferFormat.CURRENT_VERSION)
            put("exportedAt", exportedAtMillis)
            put("appearance", encodeAppearance(settings.appearance))
            put("reading", encodeReading(settings.reading))
            put("download", encodeDownload(settings.download))
            put("network", encodeNetwork(settings.network))
            put("advanced", encodeAdvanced(settings.advanced))
        },
    )

    fun decode(payload: String): TransferDecodeResult {
        val trimmed = payload.trim()
        if (trimmed.isEmpty()) return TransferDecodeResult.Rejected(SettingsTransferError.EMPTY)
        val root = try {
            lenient.parseToJsonElement(trimmed)
        } catch (_: Exception) {
            return TransferDecodeResult.Rejected(SettingsTransferError.MALFORMED)
        }
        val obj = root as? JsonObject
            ?: return TransferDecodeResult.Rejected(SettingsTransferError.MALFORMED)
        val format = obj.rawString("format")
            ?: return TransferDecodeResult.Rejected(SettingsTransferError.MALFORMED)
        if (format != SettingsTransferFormat.ID) {
            return TransferDecodeResult.Rejected(SettingsTransferError.MALFORMED)
        }
        val version = obj.rawInt("version")
            ?: return TransferDecodeResult.Rejected(SettingsTransferError.MALFORMED)
        if (version < 1) return TransferDecodeResult.Rejected(SettingsTransferError.MALFORMED)
        if (version > SettingsTransferFormat.CURRENT_VERSION) {
            return TransferDecodeResult.Rejected(SettingsTransferError.UNSUPPORTED_VERSION)
        }
        return try {
            val appearance = obj.groupOrNull("appearance")?.let(::decodeAppearance)
            val reading = obj.groupOrNull("reading")?.let(::decodeReading)
            val download = obj.groupOrNull("download")?.let(::decodeDownload)
            val network = obj.groupOrNull("network")?.let(::decodeNetwork)
            val advanced = obj.groupOrNull("advanced")?.let(::decodeAdvanced)
            if (appearance == null && reading == null && download == null && network == null && advanced == null) {
                TransferDecodeResult.Rejected(SettingsTransferError.NO_SETTINGS)
            } else {
                TransferDecodeResult.Parsed(
                    appearance = appearance,
                    reading = reading,
                    download = download,
                    network = network,
                    advanced = advanced,
                )
            }
        } catch (_: InvalidTransferValue) {
            TransferDecodeResult.Rejected(SettingsTransferError.INVALID_VALUES)
        } catch (_: IllegalArgumentException) {
            TransferDecodeResult.Rejected(SettingsTransferError.INVALID_VALUES)
        }
    }

    private fun encodeAppearance(appearance: AppearanceSettings): JsonElement = buildJsonObject {
        put("themeMode", appearance.themeMode.name)
        put("language", appearance.language.name)
        put("galleryTitleLines", appearance.galleryTitleLines)
        put("galleryColumns", appearance.galleryColumns)
        put("tagDisplayMode", appearance.tagDisplayMode.name)
    }

    private fun encodeReading(reading: ReadingSettings): JsonElement = buildJsonObject {
        put("pageTurningMode", reading.pageTurningMode.name)
        put("scaleMode", reading.scaleMode.name)
        put("direction", reading.direction.name)
        put("brightnessPercent", reading.brightnessPercent)
        put("keepScreenOn", reading.keepScreenOn)
        put("showStatusBar", reading.showStatusBar)
        put("volumeKeysTurnPage", reading.volumeKeysTurnPage)
        put("preloadNextPage", reading.preloadNextPage)
        put("cacheLimitMb", reading.cacheLimitMb)
        put("autoTurnEnabled", reading.autoTurnEnabled)
        put("autoTurnIntervalSeconds", reading.autoTurnIntervalSeconds)
        put("pageTurnAnimation", reading.pageTurnAnimation.name)
    }

    private fun encodeDownload(download: DownloadSettings): JsonElement = buildJsonObject {
        put("concurrentTasks", download.concurrentTasks)
        put("storageLocation", download.storageLocation)
        put("namingRule", download.namingRule.name)
        put("defaultLabelId", download.defaultLabelId)
    }

    private fun encodeNetwork(network: NetworkSettings): JsonElement = buildJsonObject {
        put("site", network.site.name)
        put("imageSource", network.imageSource.name)
        put("dohEnabled", network.dohEnabled)
        put("dohEndpoint", network.dohEndpoint)
        put("hostsOverrideEnabled", network.hostsOverrideEnabled)
        put("builtInHostsEnabled", network.builtInHostsEnabled)
        put(
            "hostsOverrides",
            JsonArray(
                network.hostsOverrides.map { entry ->
                    buildJsonObject {
                        put("host", entry.host)
                        put("addresses", JsonArray(entry.addresses.map(::JsonPrimitive)))
                    }
                },
            ),
        )
        put("proxyMode", network.proxyMode.name)
        put("proxyHost", network.proxyHost)
        put("proxyPort", network.proxyPort)
    }

    private fun encodeAdvanced(advanced: AdvancedSettings): JsonElement = buildJsonObject {
        put("verboseNetworkLogging", advanced.verboseNetworkLogging)
    }

    private fun decodeAppearance(obj: JsonObject): AppearanceSettings {
        val defaults = AppearanceSettings()
        return AppearanceSettings(
            themeMode = obj.enumOrDefault("themeMode", defaults.themeMode),
            language = obj.enumOrDefault("language", defaults.language),
            galleryTitleLines = obj.intOrDefault("galleryTitleLines", defaults.galleryTitleLines),
            galleryColumns = obj.intOrDefault("galleryColumns", defaults.galleryColumns),
            tagDisplayMode = obj.enumOrDefault("tagDisplayMode", defaults.tagDisplayMode),
        )
    }

    private fun decodeReading(obj: JsonObject): ReadingSettings {
        val defaults = ReadingSettings()
        val autoTurnInterval = obj.intOrDefault("autoTurnIntervalSeconds", defaults.autoTurnIntervalSeconds)
        if (autoTurnInterval !in ReadingSettings.AUTO_TURN_INTERVAL_RANGE) throw InvalidTransferValue()
        return ReadingSettings(
            pageTurningMode = obj.enumOrDefault("pageTurningMode", defaults.pageTurningMode),
            scaleMode = obj.enumOrDefault("scaleMode", defaults.scaleMode),
            direction = obj.enumOrDefault("direction", defaults.direction),
            brightnessPercent = obj.intOrDefault("brightnessPercent", defaults.brightnessPercent),
            keepScreenOn = obj.boolOrDefault("keepScreenOn", defaults.keepScreenOn),
            showStatusBar = obj.boolOrDefault("showStatusBar", defaults.showStatusBar),
            volumeKeysTurnPage = obj.boolOrDefault("volumeKeysTurnPage", defaults.volumeKeysTurnPage),
            preloadNextPage = obj.boolOrDefault("preloadNextPage", defaults.preloadNextPage),
            cacheLimitMb = obj.intOrDefault("cacheLimitMb", defaults.cacheLimitMb),
            autoTurnEnabled = obj.boolOrDefault("autoTurnEnabled", defaults.autoTurnEnabled),
            autoTurnIntervalSeconds = autoTurnInterval,
            pageTurnAnimation = obj.enumOrDefault("pageTurnAnimation", defaults.pageTurnAnimation),
        )
    }

    private fun decodeDownload(obj: JsonObject): DownloadSettings {
        val defaults = DownloadSettings()
        return DownloadSettings(
            concurrentTasks = obj.intOrDefault("concurrentTasks", defaults.concurrentTasks),
            storageLocation = obj.stringOrNull("storageLocation")?.trim()?.takeIf { it.isNotEmpty() },
            namingRule = obj.enumOrDefault("namingRule", defaults.namingRule),
            defaultLabelId = obj.longOrDefault("defaultLabelId", defaults.defaultLabelId),
        )
    }

    private fun decodeNetwork(obj: JsonObject): NetworkSettings {
        val defaults = NetworkSettings()
        val endpoint = obj.stringOrNull("dohEndpoint")?.let { raw ->
            when (val check = NetworkInputRules.validateDohEndpoint(raw)) {
                is DohEndpointCheck.Valid -> check.endpoint
                is DohEndpointCheck.Invalid -> throw InvalidTransferValue()
            }
        } ?: defaults.dohEndpoint
        return NetworkSettings(
            site = obj.enumOrDefault("site", defaults.site),
            imageSource = obj.enumOrDefault("imageSource", defaults.imageSource),
            dohEnabled = obj.boolOrDefault("dohEnabled", defaults.dohEnabled),
            dohEndpoint = endpoint,
            hostsOverrideEnabled = obj.boolOrDefault("hostsOverrideEnabled", defaults.hostsOverrideEnabled),
            hostsOverrides = obj.parseHostsOverrides(),
            builtInHostsEnabled = obj.boolOrDefault("builtInHostsEnabled", defaults.builtInHostsEnabled),
            proxyMode = obj.enumOrDefault("proxyMode", defaults.proxyMode),
            proxyHost = obj.stringOrNull("proxyHost")?.trim()?.takeIf { it.isNotEmpty() },
            proxyPort = obj.nullableInt("proxyPort"),
        )
    }

    private fun decodeAdvanced(obj: JsonObject): AdvancedSettings {
        val defaults = AdvancedSettings()
        return AdvancedSettings(
            verboseNetworkLogging = obj.boolOrDefault("verboseNetworkLogging", defaults.verboseNetworkLogging),
        )
    }

    private fun JsonObject.parseHostsOverrides(): List<HostsOverrideEntry> {
        val element = this["hostsOverrides"] ?: return emptyList()
        if (element is JsonNull) return emptyList()
        val array = element as? JsonArray ?: throw InvalidTransferValue()
        return array.map { item ->
            val entry = item as? JsonObject ?: throw InvalidTransferValue()
            val host = entry.requiredString("host").trim()
            val addressesElement = entry["addresses"] as? JsonArray ?: throw InvalidTransferValue()
            val addresses = addressesElement.map { address ->
                val text = (address as? JsonPrimitive)?.takeIf { it.isString }?.content
                    ?: throw InvalidTransferValue()
                text.trim().takeIf { it.isNotEmpty() } ?: throw InvalidTransferValue()
            }
            HostsOverrideEntry(host = host, addresses = addresses)
        }
    }

    private fun JsonObject.rawString(key: String): String? =
        (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content

    private fun JsonObject.rawInt(key: String): Int? =
        (this[key] as? JsonPrimitive)?.takeIf { !it.isString }?.intOrNull

    private fun JsonObject.groupOrNull(key: String): JsonObject? = when (val element = this[key]) {
        null, is JsonNull -> null
        is JsonObject -> element
        else -> throw InvalidTransferValue()
    }

    private fun JsonObject.requiredString(key: String): String =
        stringOrNull(key) ?: throw InvalidTransferValue()

    private fun JsonObject.stringOrNull(key: String): String? = when (val element = this[key]) {
        null, is JsonNull -> null
        is JsonPrimitive -> if (element.isString) element.content else throw InvalidTransferValue()
        else -> throw InvalidTransferValue()
    }

    private fun JsonObject.intOrDefault(key: String, default: Int): Int =
        (this[key] as? JsonPrimitive)?.let { primitive ->
            if (primitive.isString) throw InvalidTransferValue()
            primitive.intOrNull ?: throw InvalidTransferValue()
        } ?: default

    private fun JsonObject.nullableInt(key: String): Int? = when (val element = this[key]) {
        null, is JsonNull -> null
        is JsonPrimitive -> {
            if (element.isString) throw InvalidTransferValue()
            element.intOrNull ?: throw InvalidTransferValue()
        }
        else -> throw InvalidTransferValue()
    }

    private fun JsonObject.longOrDefault(key: String, default: Long): Long =
        (this[key] as? JsonPrimitive)?.let { primitive ->
            if (primitive.isString) throw InvalidTransferValue()
            primitive.longOrNull ?: throw InvalidTransferValue()
        } ?: default

    private fun JsonObject.boolOrDefault(key: String, default: Boolean): Boolean = when (val element = this[key]) {
        null, is JsonNull -> default
        is JsonPrimitive -> {
            if (element.isString) throw InvalidTransferValue()
            element.booleanOrNullValue()
        }
        else -> throw InvalidTransferValue()
    }

    private fun JsonPrimitive.booleanOrNullValue(): Boolean =
        content.toBooleanStrictOrNull() ?: throw InvalidTransferValue()

    private inline fun <reified T : Enum<T>> JsonObject.enumOrDefault(key: String, default: T): T {
        val raw = stringOrNull(key) ?: return default
        return enumValues<T>().firstOrNull { it.name == raw } ?: throw InvalidTransferValue()
    }
}
