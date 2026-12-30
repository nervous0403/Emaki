package com.emaki.feature.gallery

import androidx.paging.PagingConfig
import androidx.paging.PagingSource
import androidx.paging.PagingState
import com.emaki.core.common.result.AppError
import com.emaki.core.common.result.AppResult
import com.emaki.core.testing.FakeGalleryData
import com.emaki.core.testing.FakeGalleryRepository
import com.emaki.domain.gallery.GalleryListPage
import com.emaki.domain.gallery.PageInfo
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GalleryPagingSourceTest {
    @Test
    fun firstPageUsesZeroBasedKeyAndExposesNextPage() = runTest {
        val repo = FakeGalleryRepository(
            homeHandler = { page ->
                AppResult.Success(
                    FakeGalleryData.page(
                        pageIndex = page,
                        hasNext = page < 1,
                        resultCount = "1,284",
                    ),
                )
            },
        )
        val loaded = mutableListOf<com.emaki.domain.gallery.GalleryListPage>()
        val source = GalleryPagingSource(
            channel = GalleryChannel.HOME,
            initialPage = 0,
            repository = repo,
            onPageLoaded = { loaded += it },
        )

        val result = source.load(refreshParams()) as PagingSource.LoadResult.Page

        assertEquals(25, result.data.size)
        assertEquals("画廊 01", result.data.first().title)
        assertNull(result.prevKey)
        assertEquals(1, result.nextKey)
        assertEquals(listOf(0), repo.homeRequests)
        assertEquals("1,284", loaded.single().resultCount)
    }

    @Test
    fun appendLoadsNextPageAndLastPageStops() = runTest {
        val repo = FakeGalleryRepository(
            homeHandler = { page ->
                AppResult.Success(
                    FakeGalleryData.page(
                        pageIndex = page,
                        count = if (page == 0) 25 else 3,
                        hasNext = page < 1,
                    ),
                )
            },
        )
        val source = GalleryPagingSource(GalleryChannel.HOME, initialPage = 0, repository = repo)

        val first = source.load(refreshParams()) as PagingSource.LoadResult.Page
        val second = source.load(appendParams(first.nextKey!!)) as PagingSource.LoadResult.Page

        assertEquals(1, first.nextKey)
        assertEquals(0, second.prevKey)
        assertNull(second.nextKey)
        assertEquals(listOf(0, 1), repo.homeRequests)
        assertEquals("画廊 26", second.data.first().title)
    }

    @Test
    fun popularChannelCallsPopularEndpoint() = runTest {
        val repo = FakeGalleryRepository()
        val source = GalleryPagingSource(GalleryChannel.POPULAR, repository = repo)

        val result = source.load(refreshParams()) as PagingSource.LoadResult.Page

        assertEquals("热门 01", result.data.first().title)
        assertEquals(listOf(0), repo.popularRequests)
        assertTrue(repo.homeRequests.isEmpty())
    }

    @Test
    fun failureCarriesDomainErrorAndNotifiesListener() = runTest {
        val repo = FakeGalleryRepository(homeHandler = { AppResult.Failure(AppError.Http(500)) })
        var notified: AppError? = null
        val source = GalleryPagingSource(
            channel = GalleryChannel.HOME,
            repository = repo,
            onLoadError = { notified = it },
        )

        val result = source.load(refreshParams())

        assertTrue(result is PagingSource.LoadResult.Error)
        val throwable = (result as PagingSource.LoadResult.Error).throwable
        assertTrue(throwable is GalleryPagingException)
        assertEquals(AppError.Http(500), throwable.toGalleryError())
        assertEquals(AppError.Http(500), notified)
    }

    @Test
    fun emptyPageIsSuccessWithoutNextKey() = runTest {
        val repo = FakeGalleryRepository(
            homeHandler = {
                AppResult.Success(FakeGalleryData.page(pageIndex = 0, count = 0, hasNext = false))
            },
        )
        val source = GalleryPagingSource(GalleryChannel.HOME, repository = repo)

        val result = source.load(refreshParams()) as PagingSource.LoadResult.Page

        assertTrue(result.data.isEmpty())
        assertNull(result.nextKey)
    }

    @Test
    fun initialPageIsUsedForFirstLoadAndRefreshFallback() = runTest {
        val repo = FakeGalleryRepository(
            homeHandler = { page ->
                AppResult.Success(FakeGalleryData.page(pageIndex = page, count = 4, hasNext = false))
            },
        )
        val source = GalleryPagingSource(GalleryChannel.HOME, initialPage = 5, repository = repo)

        val result = source.load(refreshParams()) as PagingSource.LoadResult.Page

        assertEquals(listOf(5), repo.homeRequests)
        assertNull(result.prevKey)
        assertNull(result.nextKey)

        val refreshKey = source.getRefreshKey(
            PagingState(
                pages = listOf(result),
                anchorPosition = null,
                config = PagingConfig(pageSize = 25, enablePlaceholders = false),
                leadingPlaceholderCount = 0,
            ),
        )
        assertEquals(5, refreshKey)
    }

    @Test
    fun appendFollowsSiteNextUrlAndDeduplicatesRepeatedPages() = runTest {
        val repo = FakeGalleryRepository(
            homeHandler = { page ->
                if (page == 0) {
                    AppResult.Success(
                        GalleryListPage(
                            galleries = listOf(
                                FakeGalleryData.summary(1),
                                FakeGalleryData.summary(2),
                                FakeGalleryData.summary(3),
                            ),
                            pagination = PageInfo(
                                currentPage = 1,
                                totalPages = 2,
                                nextUrl = "https://e-hentai.org/?next=100",
                            ),
                        ),
                    )
                } else {
                    AppResult.Success(
                        GalleryListPage(
                            galleries = listOf(
                                FakeGalleryData.summary(3),
                                FakeGalleryData.summary(4),
                                FakeGalleryData.summary(5),
                            ),
                            pagination = PageInfo(currentPage = 2, totalPages = 2, nextUrl = null),
                        ),
                    )
                }
            },
        )
        val source = GalleryPagingSource(GalleryChannel.HOME, repository = repo)

        val first = source.load(refreshParams()) as PagingSource.LoadResult.Page
        val second = source.load(appendParams(first.nextKey!!)) as PagingSource.LoadResult.Page

        assertEquals(listOf("https://e-hentai.org/?next=100"), repo.nextPageRequests)
        assertEquals(listOf(1L, 2L, 3L), first.data.map { it.gid })
        assertEquals(listOf(4L, 5L), second.data.map { it.gid })
        assertNull(second.nextKey)
    }

    @Test
    fun refreshKeyFollowsAnchorPage() = runTest {
        val repo = FakeGalleryRepository()
        val source = GalleryPagingSource(GalleryChannel.HOME, initialPage = 0, repository = repo)
        val page = source.load(appendParams(4)) as PagingSource.LoadResult.Page

        val refreshKey = source.getRefreshKey(
            PagingState(
                pages = listOf(page),
                anchorPosition = 0,
                config = PagingConfig(pageSize = 25, enablePlaceholders = false),
                leadingPlaceholderCount = 0,
            ),
        )
        assertEquals(4, refreshKey)
    }

    private fun refreshParams(): PagingSource.LoadParams<Int> =
        PagingSource.LoadParams.Refresh(key = null, loadSize = 25, placeholdersEnabled = false)

    private fun appendParams(key: Int): PagingSource.LoadParams<Int> =
        PagingSource.LoadParams.Append(key = key, loadSize = 25, placeholdersEnabled = false)
}
