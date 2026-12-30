package com.emaki.feature.gallery

import com.emaki.domain.gallery.GallerySummary
import com.emaki.domain.search.SearchResultSort

/**
 * Orders the loaded search result snapshot for the selected local sort. Ties keep the site order
 * and entries missing the sort key go last.
 */
internal fun applySearchResultSort(
    items: List<GallerySummary>,
    sort: SearchResultSort,
): List<GallerySummary> = when (sort) {
    SearchResultSort.DEFAULT -> items
    SearchResultSort.RATING -> items.sortedByDescending { it.rating ?: Double.NEGATIVE_INFINITY }
    SearchResultSort.PAGES -> items.sortedByDescending { it.pageCount ?: Int.MIN_VALUE }
}
