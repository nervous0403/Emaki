package com.emaki.core.parser

data class TagSuggestion(
    val namespace: String,
    val tag: String,
) {
    val fullTag: String
        get() = if (namespace.isBlank()) tag else "$namespace:$tag"
}

data class SearchSuggestions(val suggestions: List<TagSuggestion>)

data class QuickSearchPreset(
    val name: String,
    val keyword: String? = null,
    val mode: Int? = null,
    /** Legacy category mask stored by old exports. */
    val category: Int? = null,
    val advanceSearch: Int? = null,
    val minRating: Int? = null,
    val pageFrom: Int? = null,
    val pageTo: Int? = null,
    val time: Long? = null,
)
