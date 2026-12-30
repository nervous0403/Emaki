package com.emaki.feature.library

import androidx.paging.PagingSource
import androidx.paging.PagingState
import com.emaki.core.common.result.AppError
import com.emaki.core.common.result.AppResult
import com.emaki.domain.gallery.GalleryListPage
import com.emaki.domain.gallery.GalleryRepository
import com.emaki.domain.gallery.GallerySummary
import java.io.IOException

/** Carries the domain [AppError] through Paging 3's throwable-based load state. */
class PopularPagingException(val error: AppError) : IOException(error.messageKey)

internal fun Throwable.toPopularError(): AppError =
    (this as? PopularPagingException)?.error ?: AppError.Network()

class PopularPagingSource(
    private val repository: GalleryRepository,
    private val onPageLoaded: (GalleryListPage) -> Unit = {},
    private val onLoadError: (AppError) -> Unit = {},
) : PagingSource<Int, GallerySummary>() {
    override suspend fun load(params: LoadParams<Int>): LoadResult<Int, GallerySummary> {
        val page = params.key ?: 0
        if (page < 0) return LoadResult.Error(IllegalArgumentException("page must be >= 0"))
        return when (val result = repository.getPopular(page)) {
            is AppResult.Success -> {
                onPageLoaded(result.value)
                LoadResult.Page(
                    data = result.value.galleries,
                    prevKey = if (page > 0) page - 1 else null,
                    nextKey = if (result.value.pagination.hasNext) page + 1 else null,
                )
            }
            is AppResult.Failure -> {
                onLoadError(result.error)
                LoadResult.Error(PopularPagingException(result.error))
            }
        }
    }

    /** Refreshing a popularity list always restarts from the top page. */
    override fun getRefreshKey(state: PagingState<Int, GallerySummary>): Int? = 0
}
