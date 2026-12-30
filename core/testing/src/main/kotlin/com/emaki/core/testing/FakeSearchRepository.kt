package com.emaki.core.testing

import com.emaki.core.common.result.AppResult
import com.emaki.domain.gallery.GalleryListPage
import com.emaki.domain.search.QuickSearch
import com.emaki.domain.search.SearchHistoryEntry
import com.emaki.domain.search.SearchQuery
import com.emaki.domain.search.SearchRepository
import com.emaki.domain.search.TagSuggestion
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

class FakeSearchRepository(
    var onSearch: suspend (SearchQuery) -> AppResult<GalleryListPage> = { query ->
        AppResult.Success(FakeGalleryData.page(pageIndex = query.page, prefix = "搜索结果"))
    },
    var onSuggestions: suspend (String) -> AppResult<List<TagSuggestion>> = {
        AppResult.Success(emptyList())
    },
) : SearchRepository {
    val searchRequests = mutableListOf<SearchQuery>()
    val nextSearchRequests = mutableListOf<String>()
    val suggestionRequests = mutableListOf<String>()
    val history = MutableStateFlow<List<SearchHistoryEntry>>(emptyList())
    val quickSearches = MutableStateFlow<List<QuickSearch>>(emptyList())
    var clearedHistory = 0
    var removedHistory = mutableListOf<String>()
    var importHandler: suspend (String) -> AppResult<Int> = { AppResult.Success(0) }
    private var lastQuery: SearchQuery? = null

    override suspend fun search(query: SearchQuery): AppResult<GalleryListPage> {
        lastQuery = query
        searchRequests += query
        return onSearch(query)
    }

    override suspend fun searchNext(nextUrl: String): AppResult<GalleryListPage> {
        nextSearchRequests += nextUrl
        val pathPage = Regex("/page/(\\d+)").find(nextUrl)
            ?.groupValues
            ?.get(1)
            ?.toIntOrNull()
            ?.minus(1)
            ?.coerceAtLeast(0)
        val page = pathPage ?: ((lastQuery?.page ?: 0) + 1)
        return search((lastQuery ?: SearchQuery()).copy(page = page))
    }

    override suspend fun suggestions(keyword: String): AppResult<List<TagSuggestion>> {
        suggestionRequests += keyword
        return onSuggestions(keyword)
    }

    override fun observeSearchHistory(limit: Int): Flow<List<SearchHistoryEntry>> = history

    override suspend fun removeSearchHistory(queryKey: String): AppResult<Unit> {
        removedHistory += queryKey
        history.value = history.value.filterNot { it.queryKey == queryKey }
        return AppResult.Success(Unit)
    }

    override suspend fun clearSearchHistory(): AppResult<Unit> {
        clearedHistory += 1
        history.value = emptyList()
        return AppResult.Success(Unit)
    }

    override fun observeQuickSearches(): Flow<List<QuickSearch>> = quickSearches

    override suspend fun importQuickSearches(json: String): AppResult<Int> = importHandler(json)
}
