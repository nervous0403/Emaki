package com.emaki.feature.gallery

import androidx.paging.PagingSource
import androidx.paging.PagingState
import com.emaki.core.common.result.AppError
import com.emaki.core.common.result.AppResult
import com.emaki.domain.gallery.GalleryListPage
import com.emaki.domain.gallery.GalleryRepository
import com.emaki.domain.gallery.GallerySummary
import java.io.IOException

/** Carries the domain [AppError] through Paging 3's throwable-based load state. */
class GalleryPagingException(val error: AppError) : IOException(error.messageKey)

internal fun Throwable.toGalleryError(): AppError =
    (this as? GalleryPagingException)?.error ?: AppError.Network()

class GalleryPagingSource(
    private val channel: GalleryChannel,
    private val initialPage: Int = 0,
    private val repository: GalleryRepository,
    private val onPageLoaded: (GalleryListPage) -> Unit = {},
    private val onLoadError: (AppError) -> Unit = {},
) : PagingSource<Int, GallerySummary>() {
    // Offset pagination shifts when new galleries appear between page requests, so later pages can
    // repeat gids already shown; duplicates break waterfall key-based scroll anchoring.
    private val seenGids = mutableSetOf<Long>()
    private val nextPageUrls = mutableMapOf<Int, String>()

    init {
        require(initialPage >= 0) { "initialPage must be >= 0" }
        require(channel.supportsPaging) { "Channel $channel does not support paging" }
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
            repository.getNextPage(nextUrl)
        } else {
            when (channel) {
                GalleryChannel.HOME -> repository.getHome(page)
                GalleryChannel.POPULAR -> repository.getPopular(page)
                else -> return LoadResult.Error(IllegalArgumentException("Unsupported channel $channel"))
            }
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
                    // A jumped page becomes the first page of that pager, so Paging never prepends earlier pages.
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
