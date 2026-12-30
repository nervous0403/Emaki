package com.emaki.feature.gallery

import com.emaki.core.testing.FakeGalleryData
import com.emaki.domain.gallery.GallerySummary
import com.emaki.domain.search.SearchResultSort
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class SearchResultSortingTest {
    private fun gallery(
        index: Int,
        rating: Double? = null,
        pages: Int? = null,
    ): GallerySummary = FakeGalleryData.summary(index).copy(rating = rating, pageCount = pages)

    @Test
    fun defaultKeepsSiteOrderUntouched() {
        val items = listOf(gallery(1, rating = 3.0, pages = 10), gallery(2, rating = 5.0, pages = 5))

        assertSame(items, applySearchResultSort(items, SearchResultSort.DEFAULT))
    }

    @Test
    fun ratingSortsDescendingKeepsTiesAndPutsUnratedLast() {
        val items = listOf(
            gallery(1, rating = 3.5),
            gallery(2, rating = null),
            gallery(3, rating = 4.8),
            gallery(4, rating = 3.5),
            gallery(5, rating = 4.8),
        )

        val sorted = applySearchResultSort(items, SearchResultSort.RATING)

        assertEquals(listOf(3L, 5L, 1L, 4L, 2L), sorted.map { it.gid })
    }

    @Test
    fun pagesSortsDescendingKeepsTiesAndPutsUnknownLast() {
        val items = listOf(
            gallery(1, pages = 20),
            gallery(2, pages = null),
            gallery(3, pages = 120),
            gallery(4, pages = 20),
            gallery(5, pages = 120),
        )

        val sorted = applySearchResultSort(items, SearchResultSort.PAGES)

        assertEquals(listOf(3L, 5L, 1L, 4L, 2L), sorted.map { it.gid })
    }

    @Test
    fun emptyAndSingleItemListsAreSafe() {
        assertEquals(emptyList<GallerySummary>(), applySearchResultSort(emptyList(), SearchResultSort.RATING))
        val single = listOf(gallery(1, rating = 2.0, pages = 3))
        SearchResultSort.entries.forEach { sort ->
            assertEquals(single, applySearchResultSort(single, sort))
        }
    }
}
