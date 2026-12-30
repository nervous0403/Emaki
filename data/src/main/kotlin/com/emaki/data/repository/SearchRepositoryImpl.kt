package com.emaki.data.repository

import com.emaki.core.common.result.AppError
import com.emaki.core.common.result.AppResult
import com.emaki.core.common.result.NetworkFailureKind
import com.emaki.core.common.time.Clock
import com.emaki.core.common.time.SystemClock
import com.emaki.core.database.dao.QuickSearchDao
import com.emaki.core.database.dao.SearchHistoryDao
import com.emaki.core.database.dao.TagDefinitionDao
import com.emaki.core.database.entity.SearchHistoryEntity
import com.emaki.core.database.entity.TagDefinitionEntity
import com.emaki.core.parser.GalleryListParser
import com.emaki.core.parser.ParseResult
import com.emaki.core.parser.QuickSearchParser
import com.emaki.core.parser.SearchSuggestionParser
import com.emaki.data.mapper.filtersJson
import com.emaki.data.mapper.queryKey
import com.emaki.data.mapper.toDomain
import com.emaki.data.mapper.toDomainSuggestion
import com.emaki.data.mapper.toEntity
import com.emaki.data.mapper.toParserQuery
import com.emaki.data.mapper.toQuickSearch
import com.emaki.data.remote.SiteContentSource
import com.emaki.data.remote.toAppError
import com.emaki.data.support.storageCall
import com.emaki.data.support.tryCacheWrite
import com.emaki.domain.gallery.GalleryListPage
import com.emaki.domain.gallery.PageInfo
import com.emaki.domain.search.QuickSearch
import com.emaki.domain.search.SearchHistoryEntry
import com.emaki.domain.search.SearchQuery
import com.emaki.domain.search.SearchRepository
import com.emaki.domain.search.TagSuggestion
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

class SearchRepositoryImpl(
    private val source: SiteContentSource,
    private val searchHistoryDao: SearchHistoryDao,
    private val tagDefinitionDao: TagDefinitionDao,
    private val quickSearchDao: QuickSearchDao,
    private val clock: Clock = SystemClock,
    private val blockedUploaders: suspend () -> Set<String> = { emptySet() },
) : SearchRepository {
    override suspend fun search(query: SearchQuery): AppResult<GalleryListPage> {
        val url = source.urlBuilder.search(query.toParserQuery())
        val result = loadSearchPage(url, query.page)
        if (result is AppResult.Success) {
            recordSearchHistory(query)
        }
        return result
    }

    override suspend fun searchNext(nextUrl: String): AppResult<GalleryListPage> {
        val url = resolveSitePageUrl(source.urlBuilder.home(), nextUrl)
            ?: return AppResult.Failure(AppError.Network(NetworkFailureKind.INVALID_URL))
        return loadSearchPage(url, pageIndex = 0)
    }

    private suspend fun loadSearchPage(url: String, pageIndex: Int): AppResult<GalleryListPage> {
        val html = when (val content = source.getText(url)) {
            is AppResult.Failure -> return content
            is AppResult.Success -> content.value
        }
        return when (val parsed = GalleryListParser.parse(html)) {
            is ParseResult.Success -> {
                val page = parsed.value.toDomain()
                val blocked = runCatching { blockedUploaders() }.getOrDefault(emptySet())
                AppResult.Success(
                    if (blocked.isEmpty()) {
                        page
                    } else {
                        page.copy(galleries = page.galleries.filterNot { it.uploader in blocked })
                    },
                )
            }
            ParseResult.Empty -> AppResult.Success(
                GalleryListPage(
                    galleries = emptyList(),
                    pagination = PageInfo(currentPage = pageIndex),
                ),
            )
            is ParseResult.Restricted -> AppResult.Failure(parsed.toAppError())
            is ParseResult.Failure -> AppResult.Failure(parsed.toAppError())
        }
    }

    private suspend fun recordSearchHistory(query: SearchQuery) {
        val keyword = query.keyword?.trim().orEmpty()
        if (keyword.isEmpty()) return
        val now = clock.nowEpochMillis()
        tryCacheWrite {
            searchHistoryDao.upsert(
                SearchHistoryEntity(
                    queryKey = query.queryKey(),
                    keyword = keyword,
                    filtersJson = query.filtersJson(),
                    searchedAt = now,
                ),
            )
        }
    }

    override suspend fun suggestions(keyword: String): AppResult<List<TagSuggestion>> {
        val trimmed = keyword.trim()
        if (trimmed.isEmpty()) return AppResult.Success(emptyList())

        val remoteResult: AppResult<List<TagSuggestion>> = when (
            val content = source.postFormText(
                source.apiUrl,
                source.urlBuilder.tagSuggestForm(trimmed),
            )
        ) {
            is AppResult.Failure -> content
            is AppResult.Success -> when (val parsed = SearchSuggestionParser.parse(content.value)) {
                is ParseResult.Success -> {
                    val suggestions = parsed.value.suggestions.map { it.toDomain() }
                    val now = clock.nowEpochMillis()
                    tryCacheWrite {
                        tagDefinitionDao.upsertAll(
                            suggestions.map { suggestion ->
                                TagDefinitionEntity(
                                    namespace = suggestion.namespace,
                                    tag = suggestion.tag,
                                    cachedAt = now,
                                )
                            },
                        )
                    }
                    AppResult.Success(suggestions)
                }
                ParseResult.Empty -> AppResult.Success(emptyList())
                is ParseResult.Restricted -> AppResult.Failure(parsed.toAppError())
                is ParseResult.Failure -> AppResult.Failure(parsed.toAppError())
            }
        }
        if (remoteResult is AppResult.Success) return remoteResult

        val cached = runCatching { localSuggestions(trimmed) }.getOrDefault(emptyList())
        return if (cached.isNotEmpty()) AppResult.Success(cached) else remoteResult
    }

    private suspend fun localSuggestions(raw: String): List<TagSuggestion> {
        val namespacePrefix = if (':' in raw) raw.substringBefore(':') else null
        val tagPrefix = raw.substringAfter(':')
        return tagDefinitionDao.observeByTagPrefix(tagPrefix, LOCAL_SUGGESTION_LIMIT)
            .first()
            .filter { namespacePrefix == null || it.namespace == namespacePrefix }
            .map { it.toDomainSuggestion() }
    }

    override fun observeSearchHistory(limit: Int): Flow<List<SearchHistoryEntry>> =
        searchHistoryDao.observeRecent(limit).map { rows -> rows.map { it.toDomain() } }

    override suspend fun removeSearchHistory(queryKey: String): AppResult<Unit> =
        storageCall {
            searchHistoryDao.deleteByQueryKey(queryKey)
            Unit
        }

    override suspend fun clearSearchHistory(): AppResult<Unit> =
        storageCall { searchHistoryDao.clear() }

    override fun observeQuickSearches(): Flow<List<QuickSearch>> =
        quickSearchDao.observeAll().map { rows -> rows.map { it.toQuickSearch() } }

    override suspend fun importQuickSearches(json: String): AppResult<Int> =
        when (val parsed = QuickSearchParser.parse(json)) {
            is ParseResult.Success -> storageCall {
                val presets = parsed.value
                quickSearchDao.replaceAll(
                    presets.mapIndexed { index, preset -> preset.toEntity(sortOrder = index) },
                )
                presets.size
            }
            ParseResult.Empty -> AppResult.Success(0)
            is ParseResult.Restricted -> AppResult.Failure(parsed.toAppError())
            is ParseResult.Failure -> AppResult.Failure(parsed.toAppError())
        }

    private companion object {
        const val LOCAL_SUGGESTION_LIMIT = 10
    }
}
