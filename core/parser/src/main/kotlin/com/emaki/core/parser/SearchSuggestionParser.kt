package com.emaki.core.parser

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

object SearchSuggestionParser {
    private const val PAGE_TYPE = "search_suggestions"

    fun parse(json: String): ParseResult<SearchSuggestions> {
        if (json.isBlank()) return ParseResult.Failure(PAGE_TYPE, listOf("json"))
        val root = try {
            Json.parseToJsonElement(json)
        } catch (e: Exception) {
            return ParseResult.Failure(PAGE_TYPE, listOf("json"), e.message)
        }
        if (root !is JsonObject) return ParseResult.Failure(PAGE_TYPE, listOf("tags"))
        val error = root["error"] ?: root["message"]
        if (error != null && error !is JsonNull) {
            val detail = (error as? JsonPrimitive)?.content ?: error.toString()
            return ParseResult.Failure(PAGE_TYPE, listOf("tags"), detail)
        }
        val tags = root["tags"] ?: return ParseResult.Failure(PAGE_TYPE, listOf("tags"))
        val items: List<JsonElement> = when (tags) {
            is JsonObject -> tags.values.toList()
            is JsonArray -> tags.toList()
            else -> return ParseResult.Failure(PAGE_TYPE, listOf("tags"))
        }
        if (items.isEmpty()) return ParseResult.Empty
        val suggestions = items.mapNotNull { element ->
            val obj = element as? JsonObject ?: return@mapNotNull null
            val tag = obj.string("tn")?.trim()?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            TagSuggestion(namespace = obj.string("ns").orEmpty().trim(), tag = tag)
        }.distinct()
        if (suggestions.isEmpty()) {
            return ParseResult.Failure(PAGE_TYPE, listOf("suggestions"), "No valid tag suggestions")
        }
        return ParseResult.Success(SearchSuggestions(suggestions))
    }
}
