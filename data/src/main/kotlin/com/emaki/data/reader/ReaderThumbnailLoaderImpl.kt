package com.emaki.data.reader

import com.emaki.core.common.result.AppError
import com.emaki.core.common.result.AppResult
import com.emaki.domain.reader.DecodedPage
import com.emaki.domain.reader.PageBytesFetcher
import com.emaki.domain.reader.PageDecoder
import com.emaki.domain.reader.PageDiskCache
import com.emaki.domain.reader.PageDiskKey
import com.emaki.domain.reader.PageTargetSize
import com.emaki.domain.reader.ReaderGalleryRef
import com.emaki.domain.reader.ReaderPage
import com.emaki.domain.reader.ReaderPageSource
import com.emaki.domain.reader.ReaderThumbnailLoader

/**
 * Stateless thumbnail pipeline for the reader HUD spread strip: disk page cache → page source →
 * bytes fetcher → static sampling decoder. It shares the disk cache with the full-page loader so
 * thumbnails of already-read pages decode locally without new requests. No memory cache lives
 * here: callers own the budgeted thumbnail LRU so eviction stays under their control.
 */
class ReaderThumbnailLoaderImpl<T : Any>(
    private val source: ReaderPageSource,
    private val bytesFetcher: PageBytesFetcher,
    private val decoder: PageDecoder<T>,
    private val diskCache: PageDiskCache,
    private val logSink: (String) -> Unit = {},
) : ReaderThumbnailLoader<T> {
    override suspend fun loadThumbnail(
        gallery: ReaderGalleryRef,
        page: ReaderPage,
        target: PageTargetSize,
    ): AppResult<DecodedPage<T>> {
        val diskKey = PageDiskKey(gallery.gid, page.index)
        val cachedBytes = diskCache.read(diskKey)
        if (cachedBytes != null) {
            when (val decoded = decoder.decode(cachedBytes, target)) {
                is AppResult.Success -> return decoded
                is AppResult.Failure -> {
                    if (decoded.error == AppError.Cancelled) return decoded
                    logSink(
                        "[reader-thumbnails] cached bytes failed to decode gid=${gallery.gid} " +
                            "page=${page.index}; dropping and refetching",
                    )
                    diskCache.remove(diskKey)
                }
            }
        }
        val address = when (val resolved = source.resolvePage(gallery, page)) {
            is AppResult.Failure -> return resolved
            is AppResult.Success -> resolved.value
        }
        val bytes = when (val fetched = bytesFetcher.fetch(address)) {
            is AppResult.Failure -> return fetched
            is AppResult.Success -> fetched.value
        }
        val decoded = when (val result = decoder.decode(bytes, target)) {
            is AppResult.Failure -> return result
            is AppResult.Success -> result.value
        }
        diskCache.write(diskKey, bytes)
        return AppResult.Success(decoded)
    }
}
