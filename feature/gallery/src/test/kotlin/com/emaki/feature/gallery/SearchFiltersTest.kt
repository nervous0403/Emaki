package com.emaki.feature.gallery

import com.emaki.domain.gallery.GalleryCategory
import com.emaki.domain.search.SearchFlag
import com.emaki.domain.search.SearchResultSort
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchFiltersTest {
    @Test
    fun defaultFiltersHaveNoActiveCountAndProducePlainQuery() {
        val filters = SearchFilters()

        assertEquals(0, filters.activeCount)
        val query = filters.toQuery(keyword = "  artist:foo  ")
        assertEquals("artist:foo", query.keyword)
        assertEquals(SearchResultSort.DEFAULT, query.resultSort)
        assertTrue(query.hiddenCategories.isEmpty())
        assertTrue(query.advanceFlags.isEmpty())
        assertNull(query.minRating)
        assertNull(query.dateJump)
        assertTrue(filters.reset() == SearchFilters())
    }

    @Test
    fun fullFiltersCountEachActiveChoiceAndBuildQuery() {
        val filters = SearchFilters(
            hiddenCategories = setOf(GalleryCategory.ASIAN_PORN, GalleryCategory.MISC),
            includeTags = listOf("female:glasses", "language:chinese"),
            excludeTags = listOf("male:glasses"),
            sort = SearchSortOption.RATING,
            advanceFlags = setOf(SearchFlag.SNAME, SearchFlag.STAGS),
            minRating = 4,
            pageFrom = 10,
            pageTo = 50,
        )

        assertEquals(2 + 2 + 1 + 1 + 2 + 1 + 1, filters.activeCount)
        val query = filters.toQuery(keyword = "keyword", page = 2, dateJump = "jump=1d")

        assertEquals("keyword female:glasses language:chinese -male:glasses", query.keyword)
        assertEquals(setOf(GalleryCategory.ASIAN_PORN, GalleryCategory.MISC), query.hiddenCategories)
        assertEquals(2, query.page)
        assertEquals(SearchResultSort.RATING, query.resultSort)
        assertEquals(setOf(SearchFlag.SNAME, SearchFlag.STAGS), query.advanceFlags)
        assertEquals(4, query.minRating)
        assertEquals(10, query.pageFrom)
        assertEquals(50, query.pageTo)
        assertEquals("jump=1d", query.dateJump)
        assertEquals("seek=2026-12-21", filters.toQuery("k", dateJump = "seek=2026-12-21").dateJump)
    }

    @Test
    fun blankInputsAreIgnoredAndDailyRangeCountsOnce() {
        val filters = SearchFilters(
            includeTags = listOf(" ", "tag"),
            excludeTags = listOf(" ", "bad"),
            pageFrom = 5,
        )

        assertEquals(3, filters.activeCount)
        val query = filters.toQuery(keyword = "  ")
        assertEquals("tag -bad", query.keyword)
        assertEquals(5, query.pageFrom)
        assertNull(query.pageTo)
    }

    @Test
    fun queryValidationRejectsInvalidDateJump() {
        assertThrows(IllegalArgumentException::class.java) {
            SearchFilters().toQuery("k", dateJump = "jump=0d")
        }
        assertThrows(IllegalArgumentException::class.java) {
            SearchFilters().toQuery("k", dateJump = "seek=bad")
        }
    }

    @Test
    fun sortOptionsMapToLocalResultSortWithoutSiteParameter() {
        SearchSortOption.entries.forEach { option ->
            val query = SearchFilters(sort = option).toQuery(keyword = "k")
            assertEquals(option.resultSort, query.resultSort)
        }
        assertEquals(SearchResultSort.DEFAULT, SearchSortOption.DEFAULT.resultSort)
        assertEquals(SearchResultSort.RATING, SearchSortOption.RATING.resultSort)
        assertEquals(SearchResultSort.PAGES, SearchSortOption.PAGES.resultSort)
        assertEquals(3, SearchSortOption.entries.size)
        assertEquals(1, SearchFilters(sort = SearchSortOption.PAGES).activeCount)
    }
}
