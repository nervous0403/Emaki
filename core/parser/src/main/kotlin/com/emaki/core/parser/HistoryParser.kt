package com.emaki.core.parser

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

object HistoryParser {
    const val PAGE_TYPE = "history_snapshot"
    const val CURRENT_VERSION = 1

    fun parse(json: String): ParseResult<HistorySnapshot> {
        if (json.isBlank()) return ParseResult.Failure(PAGE_TYPE, listOf("json"))
        val root = try {
            Json.parseToJsonElement(json)
        } catch (e: Exception) {
            return ParseResult.Failure(PAGE_TYPE, listOf("json"), e.message)
        }
        val version: Int
        val exportedAt: Long?
        val entriesArray: JsonArray
        when (root) {
            is JsonArray -> {
                version = CURRENT_VERSION
                exportedAt = null
                entriesArray = root
            }
            is JsonObject -> {
                version = when (val versionElement = root["version"]) {
                    null -> 1
                    else -> (versionElement as? JsonPrimitive)?.intOrNull()
                        ?: return ParseResult.Failure(PAGE_TYPE, listOf("version"))
                }
                if (version <= 0 || version > CURRENT_VERSION) {
                    return ParseResult.Failure(PAGE_TYPE, listOf("version"), "Unsupported history snapshot version: $version")
                }
                exportedAt = root.long("exportedAt")
                entriesArray = (root["entries"] as? JsonArray)
                    ?: return ParseResult.Failure(PAGE_TYPE, listOf("entries"))
            }
            else -> return ParseResult.Failure(PAGE_TYPE, listOf("entries"))
        }
        if (entriesArray.isEmpty()) return ParseResult.Empty
        val entries = entriesArray.mapNotNull { element ->
            val obj = element as? JsonObject ?: return@mapNotNull null
            parseEntry(obj)
        }
        if (entries.isEmpty()) {
            return ParseResult.Failure(PAGE_TYPE, listOf("gid"), "No valid history entries")
        }
        return ParseResult.Success(
            HistorySnapshot(version = version, exportedAt = exportedAt, entries = entries),
        )
    }

    fun serialize(snapshot: HistorySnapshot): String = buildJsonObject {
        put("version", snapshot.version)
        snapshot.exportedAt?.let { put("exportedAt", it) }
        putJsonArray("entries") {
            snapshot.entries.forEach { entry ->
                addJsonObject {
                    put("gid", entry.gid)
                    entry.token?.let { put("token", it) }
                    entry.title?.let { put("title", it) }
                    entry.titleJpn?.let { put("titleJpn", it) }
                    put("category", entry.category.name)
                    entry.uploader?.let { put("uploader", it) }
                    entry.postedAt?.let { put("postedAt", it) }
                    entry.thumbUrl?.let { put("thumbUrl", it) }
                    entry.rating?.let { put("rating", it) }
                    entry.language?.let { put("language", it) }
                    put("readPage", entry.readPage)
                    put("totalPages", entry.totalPages)
                    put("lastReadAt", entry.lastReadAt)
                }
            }
        }
    }.toString()

    private fun parseEntry(obj: JsonObject): HistoryEntryDto? {
        val gid = obj.long("gid")?.takeIf { it > 0 } ?: return null
        val totalPages = (obj.int("totalPages") ?: 0).coerceAtLeast(0)
        val readPage = (obj.int("readPage") ?: 0).coerceAtLeast(0)
            .let { page -> if (totalPages > 0) page.coerceAtMost(totalPages) else page }
        return HistoryEntryDto(
            gid = gid,
            token = obj.string("token")?.trim()?.takeIf { it.isNotEmpty() },
            title = obj.string("title")?.trim()?.takeIf { it.isNotEmpty() },
            titleJpn = obj.string("titleJpn")?.trim()?.takeIf { it.isNotEmpty() },
            category = parseCategory(obj.string("category")),
            uploader = obj.string("uploader")?.trim()?.takeIf { it.isNotEmpty() },
            postedAt = obj.string("postedAt")?.trim()?.takeIf { it.isNotEmpty() },
            thumbUrl = obj.string("thumbUrl")?.trim()?.takeIf { it.isNotEmpty() },
            rating = obj.double("rating"),
            language = obj.string("language")?.trim()?.takeIf { it.isNotEmpty() },
            readPage = readPage,
            totalPages = totalPages,
            lastReadAt = obj.long("lastReadAt") ?: 0L,
        )
    }

    private fun parseCategory(raw: String?): GalleryCategory {
        val value = raw?.trim().orEmpty()
        if (value.isEmpty()) return GalleryCategory.UNKNOWN
        return GalleryCategory.entries.firstOrNull { it.name.equals(value, ignoreCase = true) }
            ?: GalleryCategory.fromSiteText(value)
    }
}
