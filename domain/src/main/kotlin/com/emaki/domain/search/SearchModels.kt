package com.emaki.domain.search

import com.emaki.core.common.result.AppResult
import com.emaki.domain.gallery.GalleryCategory
import com.emaki.domain.gallery.GalleryListPage
import kotlinx.coroutines.flow.Flow

enum class SearchFlag {
    SNAME,
    STAGS,
    SDESC,
    STORR,
    STO,
    SDT1,
    SDT2,
    SH,
    SFL,
    SFU,
    SFT,
}

/**
 * Client-side ordering applied to loaded search result pages. The site has no server-side search
 * sort (verified against the live advsearch form), so ordering never enters the request URL.
 */
enum class SearchResultSort {
    DEFAULT,
    RATING,
    PAGES,
}

data class SearchQuery(
    val keyword: String? = null,
    val hiddenCategories: Set<GalleryCategory> = emptySet(),
    val page: Int = 0,
    /** Local result ordering; persisted in search history but not sent to the site. */
    val resultSort: SearchResultSort = SearchResultSort.DEFAULT,
    val advanceFlags: Set<SearchFlag> = emptySet(),
    val minRating: Int? = null,
    val pageFrom: Int? = null,
    val pageTo: Int? = null,
    /** Date jump parameter (`jump=1d` / `seek=YYYY-MM-DD`) applied on top of the search URL. */
    val dateJump: String? = null,
) {
    init {
        require(page >= 0) { "page must be >= 0" }
        require(minRating == null || minRating in 1..5) { "minRating must be in 1..5" }
        require(pageFrom == null || pageFrom >= 0) { "pageFrom must be >= 0" }
        require(pageTo == null || pageTo >= 0) { "pageTo must be >= 0" }
        require(dateJump == null || DATE_JUMP_PATTERN.matches(dateJump)) {
            "dateJump must be jump=<n><y|m|w|d> or seek=<yyyy-mm-dd>"
        }
    }

    val hasFilters: Boolean
        get() = hiddenCategories.isNotEmpty() || resultSort != SearchResultSort.DEFAULT ||
            advanceFlags.isNotEmpty() || minRating != null || pageFrom != null || pageTo != null

    private companion object {
        val DATE_JUMP_PATTERN = Regex("(jump=[1-9][ymwd]|seek=\\d{4}-\\d{2}-\\d{2})")
    }
}

/** Saved quick-search preset loaded from the local quick_search table. */
data class QuickSearch(
    val id: Long,
    val name: String,
    val keyword: String? = null,
    val minRating: Int? = null,
    val pageFrom: Int? = null,
    val pageTo: Int? = null,
) {
    fun toSearchQuery(page: Int = 0): SearchQuery = SearchQuery(
        keyword = keyword?.trim()?.takeIf { it.isNotEmpty() },
        page = page,
        minRating = minRating?.takeIf { it in 1..5 },
        pageFrom = pageFrom?.takeIf { it >= 0 },
        pageTo = pageTo?.takeIf { it >= 0 },
    )
}

data class TagSuggestion(
    val namespace: String,
    val tag: String,
) {
    val fullTag: String
        get() = if (namespace.isBlank()) tag else "$namespace:$tag"
}

/** Persisted search filters replayed from a history entry. */
data class SearchHistoryFilters(
    val hiddenCategories: Set<GalleryCategory> = emptySet(),
    val resultSort: SearchResultSort = SearchResultSort.DEFAULT,
    val advanceFlags: Set<SearchFlag> = emptySet(),
    val minRating: Int? = null,
    val pageFrom: Int? = null,
    val pageTo: Int? = null,
    val dateJump: String? = null,
)

data class SearchHistoryEntry(
    val queryKey: String,
    val keyword: String,
    val filters: SearchHistoryFilters? = null,
    val searchedAt: Long,
)

/**
 * Search is never served from long-term cache. Successful keyword searches are recorded in local
 * search history, and tag suggestions fall back to cached tag definitions only when the network
 * request fails.
 */
interface SearchRepository {
    suspend fun search(query: SearchQuery): AppResult<GalleryListPage>

    /** Loads the next results page from the site-provided pagination URL (cursor links such as `?next=<gid>`). */
    suspend fun searchNext(nextUrl: String): AppResult<GalleryListPage>

    suspend fun suggestions(keyword: String): AppResult<List<TagSuggestion>>

    fun observeSearchHistory(limit: Int = 10): Flow<List<SearchHistoryEntry>>

    suspend fun removeSearchHistory(queryKey: String): AppResult<Unit>

    suspend fun clearSearchHistory(): AppResult<Unit>

    fun observeQuickSearches(): Flow<List<QuickSearch>>

    /** Parses a legacy quick-search JSON export and replaces the local preset table. */
    suspend fun importQuickSearches(json: String): AppResult<Int>
}
