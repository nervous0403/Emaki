package com.emaki.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/** Cache-class table for recent site searches; deduplicated by a normalized query signature. */
@Entity(
    tableName = "search_history",
    indices = [
        Index(value = ["query_key"], unique = true, name = "index_search_history_query_key"),
        Index(value = ["searched_at"], name = "index_search_history_searched_at"),
    ],
)
data class SearchHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    @ColumnInfo(name = "query_key") val queryKey: String,
    val keyword: String,
    @ColumnInfo(name = "filters_json") val filtersJson: String? = null,
    @ColumnInfo(name = "searched_at") val searchedAt: Long,
)

/** Cache-class table for quick-search presets imported from legacy exports or edited locally. */
@Entity(
    tableName = "quick_search",
    indices = [
        Index(value = ["name"], unique = true, name = "index_quick_search_name"),
    ],
)
data class QuickSearchEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val keyword: String? = null,
    val mode: Int? = null,
    val category: Int? = null,
    @ColumnInfo(name = "advance_search") val advanceSearch: Int? = null,
    @ColumnInfo(name = "min_rating") val minRating: Int? = null,
    @ColumnInfo(name = "page_from") val pageFrom: Int? = null,
    @ColumnInfo(name = "page_to") val pageTo: Int? = null,
    val time: Long? = null,
    @ColumnInfo(name = "sort_order") val sortOrder: Int = 0,
)

/** Cache-class table for tag suggestions / definitions used by search autocomplete. */
@Entity(
    tableName = "tag_definitions",
    primaryKeys = ["namespace", "tag"],
    indices = [
        Index(value = ["cached_at"], name = "index_tag_definitions_cached_at"),
    ],
)
data class TagDefinitionEntity(
    val namespace: String = "",
    val tag: String,
    @ColumnInfo(name = "cached_at") val cachedAt: Long,
)
