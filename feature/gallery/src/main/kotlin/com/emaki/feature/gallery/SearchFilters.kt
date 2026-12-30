package com.emaki.feature.gallery

import androidx.annotation.StringRes
import com.emaki.domain.gallery.GalleryCategory
import com.emaki.domain.search.SearchFlag
import com.emaki.domain.search.SearchQuery
import com.emaki.domain.search.SearchResultSort

/**
 * Local ordering of loaded search results. The site exposes no search `sort` parameter, so the
 * choice is applied client-side and never changes the request URL.
 */
enum class SearchSortOption(
    val resultSort: SearchResultSort,
    @param:StringRes val labelRes: Int,
) {
    DEFAULT(SearchResultSort.DEFAULT, R.string.search_panel_sort_default),
    RATING(SearchResultSort.RATING, R.string.search_panel_sort_rating),
    PAGES(SearchResultSort.PAGES, R.string.search_panel_sort_pages),
}

data class SearchFilters(
    val hiddenCategories: Set<GalleryCategory> = emptySet(),
    val includeTags: List<String> = emptyList(),
    val excludeTags: List<String> = emptyList(),
    val sort: SearchSortOption = SearchSortOption.DEFAULT,
    val advanceFlags: Set<SearchFlag> = emptySet(),
    val minRating: Int? = null,
    val pageFrom: Int? = null,
    val pageTo: Int? = null,
) {
    val activeCount: Int
        get() = hiddenCategories.size +
            includeTags.count { it.isNotBlank() } +
            excludeTags.count { it.isNotBlank() } +
            (if (sort != SearchSortOption.DEFAULT) 1 else 0) +
            advanceFlags.size +
            (if (minRating != null) 1 else 0) +
            (if (pageFrom != null || pageTo != null) 1 else 0)

    fun toQuery(
        keyword: String?,
        page: Int = 0,
        dateJump: String? = null,
    ): SearchQuery {
        val parts = ArrayList<String>()
        keyword?.trim()?.takeIf { it.isNotEmpty() }?.let { parts += it }
        includeTags.forEach { tag -> tag.trim().takeIf { it.isNotEmpty() }?.let { parts += it } }
        excludeTags.forEach { tag -> tag.trim().takeIf { it.isNotEmpty() }?.let { parts += "-$it" } }
        return SearchQuery(
            keyword = parts.takeIf { it.isNotEmpty() }?.joinToString(" "),
            hiddenCategories = hiddenCategories,
            page = page,
            resultSort = sort.resultSort,
            advanceFlags = advanceFlags,
            minRating = minRating?.takeIf { it in 1..5 },
            pageFrom = pageFrom?.takeIf { it >= 0 },
            pageTo = pageTo?.takeIf { it >= 0 },
            dateJump = dateJump,
        )
    }

    fun reset(): SearchFilters = SearchFilters()
}

@StringRes
internal fun SearchFlag.labelRes(): Int = when (this) {
    SearchFlag.SNAME -> R.string.search_flag_sname
    SearchFlag.STAGS -> R.string.search_flag_stags
    SearchFlag.SDESC -> R.string.search_flag_sdesc
    SearchFlag.STORR -> R.string.search_flag_storr
    SearchFlag.STO -> R.string.search_flag_sto
    SearchFlag.SDT1 -> R.string.search_flag_sdt1
    SearchFlag.SDT2 -> R.string.search_flag_sdt2
    SearchFlag.SH -> R.string.search_flag_sh
    SearchFlag.SFL -> R.string.search_flag_sfl
    SearchFlag.SFU -> R.string.search_flag_sfu
    SearchFlag.SFT -> R.string.search_flag_sft
}
