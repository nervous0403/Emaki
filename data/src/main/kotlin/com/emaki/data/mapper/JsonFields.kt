package com.emaki.data.mapper

import com.emaki.domain.gallery.GalleryTagGroup
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.put

internal object JsonFields {
    private val json = Json { ignoreUnknownKeys = true }

    fun encodeStringList(values: List<String>): String =
        buildJsonArray { values.forEach { add(JsonPrimitive(it)) } }.toString()

    fun decodeStringList(raw: String?): List<String> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            json.parseToJsonElement(raw).jsonArray.mapNotNull { element ->
                (element as? JsonPrimitive)?.takeIf { it.isString }?.content
            }
        }.getOrDefault(emptyList())
    }

    fun encodeLongList(values: Iterable<Long>): String =
        buildJsonArray { values.forEach { add(JsonPrimitive(it)) } }.toString()

    fun decodeLongList(raw: String?): List<Long> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            json.parseToJsonElement(raw).jsonArray.mapNotNull { element ->
                (element as? JsonPrimitive)?.content?.toLongOrNull()
            }
        }.getOrDefault(emptyList())
    }

    fun encodeTagGroups(groups: List<GalleryTagGroup>): String =
        buildJsonArray {
            groups.forEach { group ->
                add(
                    buildJsonObject {
                        put("namespace", group.namespace)
                        put(
                            "tags",
                            buildJsonArray { group.tags.forEach { add(JsonPrimitive(it)) } },
                        )
                    },
                )
            }
        }.toString()

    fun decodeTagGroups(raw: String?): List<GalleryTagGroup> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            json.parseToJsonElement(raw).jsonArray.mapNotNull { element ->
                val obj = element as? JsonObject ?: return@mapNotNull null
                val namespace = (obj["namespace"] as? JsonPrimitive)?.content ?: ""
                val tags = (obj["tags"] as? JsonArray)?.mapNotNull { tag ->
                    (tag as? JsonPrimitive)?.takeIf { it.isString }?.content
                }.orEmpty()
                if (namespace.isBlank() || tags.isEmpty()) null else GalleryTagGroup(namespace, tags)
            }
        }.getOrDefault(emptyList())
    }
}
