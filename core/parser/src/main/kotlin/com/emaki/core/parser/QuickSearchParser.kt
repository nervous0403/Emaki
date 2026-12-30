package com.emaki.core.parser

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject

object QuickSearchParser {
    private const val PAGE_TYPE = "quick_search"
    private val WRAPPER_KEYS = listOf("quickSearches", "presets", "items")

    fun parse(json: String): ParseResult<List<QuickSearchPreset>> {
        if (json.isBlank()) return ParseResult.Failure(PAGE_TYPE, listOf("json"))
        val root = try {
            Json.parseToJsonElement(json)
        } catch (e: Exception) {
            return ParseResult.Failure(PAGE_TYPE, listOf("json"), e.message)
        }
        val array: JsonArray = when (root) {
            is JsonArray -> root
            is JsonObject -> WRAPPER_KEYS.firstNotNullOfOrNull { root[it] as? JsonArray }
                ?: return ParseResult.Failure(PAGE_TYPE, listOf("quickSearches"))
            else -> return ParseResult.Failure(PAGE_TYPE, listOf("quickSearches"))
        }
        if (array.isEmpty()) return ParseResult.Empty
        val presets = array.mapNotNull { element ->
            val obj = element as? JsonObject ?: return@mapNotNull null
            val name = obj.string("name")?.trim()?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            QuickSearchPreset(
                name = name,
                keyword = obj.string("keyword"),
                mode = obj.int("mode"),
                category = obj.int("category"),
                advanceSearch = obj.int("advanceSearch"),
                minRating = obj.int("minRating"),
                pageFrom = obj.int("pageFrom"),
                pageTo = obj.int("pageTo"),
                time = obj.long("time"),
            )
        }
        if (presets.isEmpty()) return ParseResult.Failure(PAGE_TYPE, listOf("name"))
        return ParseResult.Success(presets)
    }
}
