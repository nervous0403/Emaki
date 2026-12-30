package com.emaki.data.mapper

import com.emaki.core.database.entity.QuickSearchEntity
import com.emaki.core.database.entity.SearchHistoryEntity
import com.emaki.core.database.entity.TagDefinitionEntity
import com.emaki.core.parser.AdvanceSearchFlag
import com.emaki.core.parser.GalleryCategory as ParserCategory
import com.emaki.core.parser.GallerySearchQuery
import com.emaki.core.parser.QuickSearchPreset as ParserQuickSearch
import com.emaki.core.parser.TagSuggestion as ParserTagSuggestion
import com.emaki.domain.gallery.GalleryCategory
import com.emaki.domain.search.QuickSearch
import com.emaki.domain.search.SearchFlag
import com.emaki.domain.search.SearchHistoryEntry
import com.emaki.domain.search.SearchHistoryFilters
import com.emaki.domain.search.SearchQuery
import com.emaki.domain.search.SearchResultSort
import com.emaki.domain.search.TagSuggestion
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put

internal fun GalleryCategory.toParserCategory(): ParserCategory? =
    if (this == GalleryCategory.UNKNOWN) {
        null
    } else {
        ParserCategory.entries.firstOrNull { it.name == name }
    }

internal fun SearchFlag.toParser(): AdvanceSearchFlag =
    AdvanceSearchFlag.entries.firstOrNull { it.name == name } ?: AdvanceSearchFlag.SNAME

internal fun SearchQuery.toParserQuery(): GallerySearchQuery = GallerySearchQuery(
    keyword = keyword,
    hiddenCategories = hiddenCategories.mapNotNull { it.toParserCategory() }.toSet(),
    page = page,
    advanceFlags = advanceFlags.map { it.toParser() }.toSet(),
    minRating = minRating,
    pageFrom = pageFrom,
    pageTo = pageTo,
    dateJump = dateJump,
)

internal fun SearchQuery.queryKey(): String {
    val categories = hiddenCategories.map { it.name }.sorted().joinToString(",")
    val flags = advanceFlags.map { it.name }.sorted().joinToString(",")
    return listOf(
        keyword?.trim().orEmpty(),
        categories,
        flags,
        minRating?.toString().orEmpty(),
        pageFrom?.toString().orEmpty(),
        pageTo?.toString().orEmpty(),
        dateJump.orEmpty(),
    ).joinToString("|")
}

internal fun SearchQuery.filtersJson(): String? {
    if (!hasFilters && dateJump.isNullOrBlank()) return null
    return buildJsonObject {
        if (hiddenCategories.isNotEmpty()) {
            put(
                "hiddenCategories",
                buildJsonArray {
                    hiddenCategories.map { it.name }.sorted().forEach { add(JsonPrimitive(it)) }
                },
            )
        }
        if (resultSort != SearchResultSort.DEFAULT) put("resultSort", resultSort.name)
        if (advanceFlags.isNotEmpty()) {
            put(
                "advanceFlags",
                buildJsonArray {
                    advanceFlags.map { it.name }.sorted().forEach { add(JsonPrimitive(it)) }
                },
            )
        }
        minRating?.let { put("minRating", it) }
        pageFrom?.let { put("pageFrom", it) }
        pageTo?.let { put("pageTo", it) }
        dateJump?.let { put("dateJump", it) }
    }.toString()
}

internal fun SearchHistoryEntity.toDomain(): SearchHistoryEntry = SearchHistoryEntry(
    queryKey = queryKey,
    keyword = keyword,
    filters = parseSearchHistoryFilters(filtersJson),
    searchedAt = searchedAt,
)

internal fun parseSearchHistoryFilters(raw: String?): SearchHistoryFilters? {
    if (raw.isNullOrBlank()) return null
    val obj = try {
        Json.parseToJsonElement(raw) as? JsonObject
    } catch (_: Exception) {
        null
    } ?: return null
    fun stringList(key: String): List<String> =
        (obj[key] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull } ?: emptyList()
    fun intValue(key: String): Int? = (obj[key] as? JsonPrimitive)?.intOrNull

    val filters = SearchHistoryFilters(
        hiddenCategories = stringList("hiddenCategories")
            .mapNotNull { name -> GalleryCategory.entries.firstOrNull { it.name == name } }
            .toSet(),
        resultSort = (obj["resultSort"] as? JsonPrimitive)?.contentOrNull?.trim()
            ?.let { name -> SearchResultSort.entries.firstOrNull { it.name == name } }
            ?: SearchResultSort.DEFAULT,
        advanceFlags = stringList("advanceFlags")
            .mapNotNull { name -> SearchFlag.entries.firstOrNull { it.name == name } }
            .toSet(),
        minRating = intValue("minRating")?.takeIf { it in 1..5 },
        pageFrom = intValue("pageFrom")?.takeIf { it >= 0 },
        pageTo = intValue("pageTo")?.takeIf { it >= 0 },
        dateJump = (obj["dateJump"] as? JsonPrimitive)?.contentOrNull
            ?.takeIf { DATE_JUMP_PATTERN.matches(it) },
    )
    return filters.takeIf {
        it.hiddenCategories.isNotEmpty() || it.resultSort != SearchResultSort.DEFAULT ||
            it.advanceFlags.isNotEmpty() || it.minRating != null || it.pageFrom != null ||
            it.pageTo != null || it.dateJump != null
    }
}

private val DATE_JUMP_PATTERN = Regex("(jump=[1-9][ymwd]|seek=\\d{4}-\\d{2}-\\d{2})")

internal fun ParserTagSuggestion.toDomain(): TagSuggestion =
    TagSuggestion(namespace = namespace, tag = tag)

internal fun TagDefinitionEntity.toDomainSuggestion(): TagSuggestion =
    TagSuggestion(namespace = namespace, tag = tag)

internal fun ParserQuickSearch.toEntity(sortOrder: Int): QuickSearchEntity = QuickSearchEntity(
    name = name,
    keyword = keyword?.trim()?.takeIf { it.isNotEmpty() },
    mode = mode,
    category = category,
    advanceSearch = advanceSearch,
    minRating = minRating?.takeIf { it in 1..5 },
    pageFrom = pageFrom?.takeIf { it >= 0 },
    pageTo = pageTo?.takeIf { it >= 0 },
    time = time,
    sortOrder = sortOrder,
)

internal fun QuickSearchEntity.toQuickSearch(): QuickSearch = QuickSearch(
    id = id,
    name = name,
    keyword = keyword,
    minRating = minRating?.takeIf { it in 1..5 },
    pageFrom = pageFrom?.takeIf { it >= 0 },
    pageTo = pageTo?.takeIf { it >= 0 },
)
