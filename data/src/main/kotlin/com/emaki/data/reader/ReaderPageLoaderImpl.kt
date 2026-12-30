package com.emaki.data.reader

import com.emaki.core.common.result.AppError
import com.emaki.core.common.result.AppResult
import com.emaki.domain.reader.DecodedPage
import com.emaki.domain.reader.LoadedPage
import com.emaki.domain.reader.PageBytesFetcher
import com.emaki.domain.reader.PageCache
import com.emaki.domain.reader.PageCacheKey
import com.emaki.domain.reader.PageDecoder
import com.emaki.domain.reader.PageDiskCache
import com.emaki.domain.reader.PageDiskKey
import com.emaki.domain.reader.PageLoadOrigin
import com.emaki.domain.reader.PageLoadResult
import com.emaki.domain.reader.PagePrefetchPlanner
import com.emaki.domain.reader.PageSpread
import com.emaki.domain.reader.PageTargetSize
import com.emaki.domain.reader.ReaderGalleryRef
import com.emaki.domain.reader.ReaderPage
import com.emaki.domain.reader.ReaderPageAddress
import com.emaki.domain.reader.ReaderPageLoader
import com.emaki.domain.reader.ReaderPageSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch

/**
 * Reader page pipeline: memory LRU → disk LRU → page source → bytes fetcher → sampling decoder,
 * shared by remote and offline sources. Prefetching neighbors cancels the previous prefetch
 * request and is best-effort; page loads never block on cache I/O failures.
 */
class ReaderPageLoaderImpl<T : Any>(
    private val source: ReaderPageSource,
    private val bytesFetcher: PageBytesFetcher,
    private val decoder: PageDecoder<T>,
    private val memoryCache: PageCache<T>,
    private val diskCache: PageDiskCache,
    private val logSink: (String) -> Unit = {},
) : ReaderPageLoader<T> {
    private val prefetchLock = Any()
    private var activePrefetch: Job? = null

    override suspend fun loadPage(
        gallery: ReaderGalleryRef,
        page: ReaderPage,
        target: PageTargetSize,
    ): PageLoadResult<T> {
        val key = PageCacheKey(gallery.gid, page.index, target)
        memoryCache.get(key)?.let { cached ->
            return PageLoadResult.Success(LoadedPage(key = key, page = cached, origin = PageLoadOrigin.MEMORY))
        }
        val diskKey = PageDiskKey(gallery.gid, page.index)
        val cachedBytes = diskCache.read(diskKey)
        if (cachedBytes != null) {
            when (val decoded = decoder.decode(cachedBytes, target)) {
                is AppResult.Success -> {
                    memoryCache.put(key, decoded.value)
                    return PageLoadResult.Success(
                        LoadedPage(key = key, page = decoded.value, origin = PageLoadOrigin.DISK),
                    )
                }
                is AppResult.Failure -> {
                    if (decoded.error == AppError.Cancelled) {
                        return PageLoadResult.Failure(decoded.error)
                    }
                    logSink(
                        "[page-loader] cached bytes failed to decode gid=${gallery.gid} " +
                            "page=${page.index}; dropping and refetching",
                    )
                    diskCache.remove(diskKey)
                }
            }
        }
        val address = when (val resolved = source.resolvePage(gallery, page)) {
            is AppResult.Failure -> return PageLoadResult.Failure(resolved.error)
            is AppResult.Success -> resolved.value
        }
        val bytes = when (val fetched = bytesFetcher.fetch(address)) {
            is AppResult.Failure -> return PageLoadResult.Failure(fetched.error)
            is AppResult.Success -> fetched.value
        }
        val decoded = when (val result = decoder.decode(bytes, target)) {
            is AppResult.Failure -> return PageLoadResult.Failure(result.error)
            is AppResult.Success -> result.value
        }
        diskCache.write(diskKey, bytes)
        memoryCache.put(key, decoded)
        val origin = when (address) {
            is ReaderPageAddress.Remote -> PageLoadOrigin.NETWORK
            is ReaderPageAddress.LocalFile -> PageLoadOrigin.LOCAL_FILE
        }
        return PageLoadResult.Success(LoadedPage(key = key, page = decoded, origin = origin))
    }

    override fun prefetchNeighbors(
        gallery: ReaderGalleryRef,
        pages: List<ReaderPage>,
        currentIndex: Int,
        target: PageTargetSize,
        spread: PageSpread,
        scope: CoroutineScope,
    ): Job {
        val neighbors = PagePrefetchPlanner.neighborIndices(currentIndex, pages.size, spread)
            .mapNotNull { index -> pages.firstOrNull { it.index == index } }
        val job = scope.launch(start = CoroutineStart.LAZY) {
            for (page in neighbors) {
                currentCoroutineContext().ensureActive()
                val key = PageCacheKey(gallery.gid, page.index, target)
                if (memoryCache.get(key) != null) continue
                when (val result = loadPage(gallery, page, target)) {
                    is PageLoadResult.Success -> Unit
                    is PageLoadResult.Failure -> {
                        if (result.error == AppError.Cancelled) break
                        logSink(
                            "[page-loader] prefetch failed gid=${gallery.gid} page=${page.index} " +
                                "error=${result.error.messageKey}",
                        )
                    }
                }
            }
        }
        val previous = synchronized(prefetchLock) {
            val old = activePrefetch
            activePrefetch = job
            old
        }
        previous?.cancel()
        job.invokeOnCompletion {
            synchronized(prefetchLock) {
                if (activePrefetch === job) activePrefetch = null
            }
        }
        job.start()
        return job
    }

    override fun cancelPrefetch() {
        val job = synchronized(prefetchLock) {
            val current = activePrefetch
            activePrefetch = null
            current
        }
        job?.cancel()
    }

    override fun clearMemory() {
        memoryCache.clear()
    }
}
