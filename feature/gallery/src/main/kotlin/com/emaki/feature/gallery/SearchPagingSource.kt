package com.emaki.feature.gallery

import androidx.annotation.StringRes
import androidx.paging.PagingSource
import androidx.paging.PagingState
import com.emaki.core.common.result.AppError
import com.emaki.core.common.result.AppResult
import com.emaki.domain.gallery.GalleryListPage
import com.emaki.domain.gallery.GallerySummary
import com.emaki.domain.search.SearchQuery
import com.emaki.domain.search.SearchRepository

class SearchPagingSource(
    private val query: SearchQuery,
    private val initialPage: Int = 0,
    private val repository: SearchRepository,
    private val onPageLoaded: (GalleryListPage) -> Unit = {},
    private val onLoadError: (AppError) -> Unit = {},
) : PagingSource<Int, GallerySummary>() {
    private val seenGids = mutableSetOf<Long>()
    private val nextPageUrls = mutableMapOf<Int, String>()

    init {
        require(initialPage >= 0) { "initialPage must be >= 0" }
    }

    override suspend fun load(params: LoadParams<Int>): LoadResult<Int, GallerySummary> {
        val pageKey = params.key
        val page = pageKey ?: initialPage
        val nextUrl = if (pageKey != null && pageKey > initialPage) {
            synchronized(nextPageUrls) { nextPageUrls[page - 1] }
        } else {
            null
        }
        val result = if (nextUrl != null) {
            repository.searchNext(nextUrl)
        } else {
            repository.search(query.copy(page = page))
        }
        return when (result) {
            is AppResult.Success -> {
                result.value.pagination.nextUrl?.trim()?.takeIf { it.isNotEmpty() }?.let { url ->
                    synchronized(nextPageUrls) { nextPageUrls[page] = url }
                }
                onPageLoaded(result.value)
                val fresh = synchronized(seenGids) {
                    result.value.galleries.filter { seenGids.add(it.gid) }
                }
                LoadResult.Page(
                    data = fresh,
                    prevKey = if (page > initialPage) page - 1 else null,
                    nextKey = if (result.value.pagination.hasNext) page + 1 else null,
                )
            }
            is AppResult.Failure -> {
                onLoadError(result.error)
                LoadResult.Error(GalleryPagingException(result.error))
            }
        }
    }

    override fun getRefreshKey(state: PagingState<Int, GallerySummary>): Int? =
        state.anchorPosition?.let { anchor ->
            val closest = state.closestPageToPosition(anchor)
            closest?.prevKey?.plus(1) ?: closest?.nextKey?.minus(1)
        } ?: initialPage
}

@StringRes
internal fun AppError.errorTitleRes(): Int = when (this) {
    is AppError.AuthRequired -> R.string.error_title_auth
    is AppError.SiteChallenge -> R.string.error_title_challenge
    is AppError.Parse -> if (missingFields.contains("gallery_unavailable")) {
        R.string.error_title_unavailable
    } else {
        R.string.gallery_error_title
    }
    else -> R.string.gallery_error_title
}
