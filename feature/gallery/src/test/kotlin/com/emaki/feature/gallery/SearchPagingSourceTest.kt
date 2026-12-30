package com.emaki.feature.gallery

import androidx.paging.PagingConfig
import androidx.paging.PagingSource
import androidx.paging.PagingState
import com.emaki.core.common.result.AppError
import com.emaki.core.common.result.AppResult
import com.emaki.core.testing.FakeGalleryData
import com.emaki.core.testing.FakeSearchRepository
import com.emaki.domain.gallery.GalleryListPage
import com.emaki.domain.gallery.PageInfo
import com.emaki.domain.search.SearchQuery
import com.emaki.domain.search.SearchResultSort
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchPagingSourceTest {
    private val baseQuery = SearchQuery(
        keyword = "artist:foo",
        resultSort = SearchResultSort.PAGES,
        hiddenCategories = emptySet(),
    )

    @Test
    fun firstPageSendsBaseQueryWithZeroPageAndExposesNextKey() = runTest {
        val repo = FakeSearchRepository(
            onSearch = { query ->
                AppResult.Success(
                    FakeGalleryData.page(
                        pageIndex = query.page,
                        hasNext = query.page < 1,
                        prefix = "搜索结果",
                        resultCount = "2",
                        totalPages = 2,
                    ),
                )
            },
        )
        val source = SearchPagingSource(baseQuery, initialPage = 0, repository = repo)

        val result = source.load(refreshParams()) as PagingSource.LoadResult.Page

        assertEquals(25, result.data.size)
        assertNull(result.prevKey)
        assertEquals(1, result.nextKey)
        assertEquals(listOf(0), repo.searchRequests.map { it.page })
        assertEquals(baseQuery, repo.searchRequests.single().copy(page = 0))
    }

    @Test
    fun appendStopsAtLastPageAndCarriesDateJump() = runTest {
        val repo = FakeSearchRepository(
            onSearch = { query ->
                AppResult.Success(
                    FakeGalleryData.page(
                        pageIndex = query.page,
                        count = if (query.page == 0) 25 else 4,
                        hasNext = query.page < 1,
                        prefix = "搜索结果",
                    ),
                )
            },
        )
        val query = baseQuery.copy(dateJump = "seek=2026-12-21")
        val source = SearchPagingSource(query, repository = repo)

        val first = source.load(refreshParams()) as PagingSource.LoadResult.Page
        val second = source.load(appendParams(first.nextKey!!)) as PagingSource.LoadResult.Page

        assertNull(second.nextKey)
        assertEquals(0, second.prevKey)
        assertEquals(listOf(0, 1), repo.searchRequests.map { it.page })
        assertTrue(repo.searchRequests.all { it.dateJump == "seek=2026-12-21" })
    }

    @Test
    fun appendFollowsNextUrlAndDeduplicatesRepeatedResults() = runTest {
        val repo = FakeSearchRepository(
            onSearch = { query ->
                if (query.page == 0) {
                    AppResult.Success(
                        GalleryListPage(
                            galleries = listOf(
                                FakeGalleryData.summary(1, prefix = "搜索结果"),
                                FakeGalleryData.summary(2, prefix = "搜索结果"),
                            ),
                            pagination = PageInfo(
                                currentPage = 1,
                                totalPages = 2,
                                nextUrl = "https://exhentai.org/?f_search=artist%3Afoo&next=2416609",
                            ),
                        ),
                    )
                } else {
                    AppResult.Success(
                        GalleryListPage(
                            galleries = listOf(
                                FakeGalleryData.summary(2, prefix = "搜索结果"),
                                FakeGalleryData.summary(3, prefix = "搜索结果"),
                            ),
                            pagination = PageInfo(currentPage = 2, totalPages = 2, nextUrl = null),
                        ),
                    )
                }
            },
        )
        val source = SearchPagingSource(baseQuery, repository = repo)

        val first = source.load(refreshParams()) as PagingSource.LoadResult.Page
        val second = source.load(appendParams(first.nextKey!!)) as PagingSource.LoadResult.Page

        assertEquals(
            listOf("https://exhentai.org/?f_search=artist%3Afoo&next=2416609"),
            repo.nextSearchRequests,
        )
        assertEquals(listOf(1L, 2L), first.data.map { it.gid })
        assertEquals(listOf(3L), second.data.map { it.gid })
        assertNull(second.nextKey)
    }

    @Test
    fun failureCarriesAppErrorForRestrictedPage() = runTest {
        val repo = FakeSearchRepository(
            onSearch = { AppResult.Failure(AppError.SiteChallenge(reason = "CAPTCHA")) },
        )
        var notified: AppError? = null
        val source = SearchPagingSource(
            query = baseQuery,
            repository = repo,
            onLoadError = { notified = it },
        )

        val result = source.load(refreshParams())

        assertTrue(result is PagingSource.LoadResult.Error)
        val error = (result as PagingSource.LoadResult.Error).throwable.toGalleryError()
        assertEquals(AppError.SiteChallenge(reason = "CAPTCHA"), error)
        assertEquals(AppError.SiteChallenge(reason = "CAPTCHA"), notified)
        val titleRes = error.errorTitleRes()
        assertEquals(R.string.error_title_challenge, titleRes)
    }

    @Test
    fun jumpedSourceUsesInitialPageAndDoesNotPrependPreviousPages() = runTest {
        val repo = FakeSearchRepository(
            onSearch = { query ->
                AppResult.Success(
                    FakeGalleryData.page(pageIndex = query.page, count = 3, hasNext = true),
                )
            },
        )
        val source = SearchPagingSource(baseQuery, initialPage = 2, repository = repo)

        val result = source.load(refreshParams()) as PagingSource.LoadResult.Page

        assertEquals(listOf(2), repo.searchRequests.map { it.page })
        assertNull(result.prevKey)
        assertEquals(3, result.nextKey)
        val refreshKey = source.getRefreshKey(
            PagingState(
                pages = listOf(result),
                anchorPosition = null,
                config = PagingConfig(pageSize = 25, enablePlaceholders = false),
                leadingPlaceholderCount = 0,
            ),
        )
        assertEquals(2, refreshKey)
    }

    @Test
    fun emptyPageIsSuccessfulAndHasNoNextKey() = runTest {
        val repo = FakeSearchRepository(
            onSearch = { AppResult.Success(FakeGalleryData.page(pageIndex = 0, count = 0, hasNext = false)) },
        )
        val source = SearchPagingSource(baseQuery, repository = repo)
        val result = source.load(refreshParams()) as PagingSource.LoadResult.Page
        assertTrue(result.data.isEmpty())
        assertNull(result.nextKey)
    }

    private fun refreshParams(): PagingSource.LoadParams<Int> =
        PagingSource.LoadParams.Refresh(key = null, loadSize = 25, placeholdersEnabled = false)

    private fun appendParams(key: Int): PagingSource.LoadParams<Int> =
        PagingSource.LoadParams.Append(key = key, loadSize = 25, placeholdersEnabled = false)
}
