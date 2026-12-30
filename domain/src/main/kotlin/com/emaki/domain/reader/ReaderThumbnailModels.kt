package com.emaki.domain.reader

import com.emaki.core.common.result.AppResult

/**
 * Decodes small static thumbnails for the reader HUD spread strip. Implementations reuse the page
 * source, bytes fetcher and disk page cache but keep no memory cache of their own: callers own
 * the (budgeted) thumbnail memory cache so eviction stays under their control.
 */
interface ReaderThumbnailLoader<T : Any> {
    suspend fun loadThumbnail(
        gallery: ReaderGalleryRef,
        page: ReaderPage,
        target: PageTargetSize,
    ): AppResult<DecodedPage<T>>
}
