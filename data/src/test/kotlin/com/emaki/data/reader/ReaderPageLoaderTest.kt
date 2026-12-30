package com.emaki.data.reader

import com.emaki.core.common.result.AppError
import com.emaki.core.common.result.AppResult
import com.emaki.core.testing.FakeOfflineReaderPageSource
import com.emaki.core.testing.FakePageBytesFetcher
import com.emaki.core.testing.FakePageDecoder
import com.emaki.core.testing.FakeReaderPageSource
import com.emaki.domain.reader.DecodedPage
import com.emaki.domain.reader.PageCacheKey
import com.emaki.domain.reader.PageDiskKey
import com.emaki.domain.reader.PageLoadOrigin
import com.emaki.domain.reader.PageLoadResult
import com.emaki.domain.reader.PageSpread
import com.emaki.domain.reader.PageTargetSize
import com.emaki.domain.reader.ReaderGalleryRef
import com.emaki.domain.reader.ReaderPage
import com.emaki.domain.reader.ReaderPageAddress
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

@OptIn(ExperimentalCoroutinesApi::class)
class ReaderPageLoaderTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    private val gallery = ReaderGalleryRef(gid = 12L, token = "tok12", title = "Gallery")
    private val target = PageTargetSize(width = 100, height = 200)

    private fun page(index: Int) = ReaderPage(index = index, pageUrl = "https://e-hentai.org/s/0e82cbc893/12-${index + 1}")

    private fun pageKey(index: Int) = PageCacheKey(gid = gallery.gid, pageIndex = index, target = target)

    private fun decoded(marker: String, bytes: Long = 100L) = DecodedPage(
        image = marker,
        width = 100,
        height = 200,
        byteSize = bytes,
    )

    private class StringDecoder(
        private val decode: suspend (ByteArray) -> AppResult<DecodedPage<String>>,
    ) : com.emaki.domain.reader.PageDecoder<String> {
        val calls = mutableListOf<Int>()

        override suspend fun decode(bytes: ByteArray, target: PageTargetSize): AppResult<DecodedPage<String>> {
            calls += bytes.size
            return decode(bytes)
        }
    }

    @Test
    fun loadsFromOfflineSourceAndCachesInDiskAndMemory() = runTest {
        val source = FakeOfflineReaderPageSource(pageCount = 4, rootDir = "/offline")
        val fetcher = FakePageBytesFetcher { AppResult.Success(ByteArray(10) { 5 }) }
        val decoder = StringDecoder { bytes -> AppResult.Success(decoded("page:${bytes.size}")) }
        val memory = MemoryPageCache<String>(maxBytes = 1_000L)
        val disk = DiskPageCacheImpl(tempFolder.newFolder(), maxBytes = 1_000L, ioDispatcher = StandardTestDispatcher(testScheduler))
        val loader = ReaderPageLoaderImpl(source, fetcher, decoder, memory, disk)

        val list = (source.getPageList(gallery) as AppResult.Success).value
        assertEquals(4, list.pageCount)

        val first = loader.loadPage(gallery, list.pages[0], target)
        val loaded = (first as PageLoadResult.Success).loaded
        assertEquals(PageLoadOrigin.LOCAL_FILE, loaded.origin)
        assertEquals("page:10", loaded.page.image)
        assertEquals(1, source.resolveRequests.size)
        assertEquals(ReaderPageAddress.LocalFile("/offline/12/1.jpg"), fetcher.requests.single())
        assertEquals(1, decoder.calls.size)

        // Second load comes straight from the memory cache; no source/fetch/decode work.
        val second = loader.loadPage(gallery, list.pages[0], target) as PageLoadResult.Success
        assertEquals(PageLoadOrigin.MEMORY, second.loaded.origin)
        assertEquals(1, source.resolveRequests.size)
        assertEquals(1, fetcher.requests.size)
        assertEquals(1, decoder.calls.size)

        // Clear memory: the disk cache supplies the bytes without resolving/fetching again.
        loader.clearMemory()
        assertEquals(0, memory.size)
        val third = loader.loadPage(gallery, list.pages[0], target) as PageLoadResult.Success
        assertEquals(PageLoadOrigin.DISK, third.loaded.origin)
        assertEquals(1, source.resolveRequests.size)
        assertEquals(1, fetcher.requests.size)
        assertEquals(2, decoder.calls.size)
    }

    @Test
    fun corruptDiskEntryIsDroppedAndRefetchedFromSource() = runTest {
        val validBytes = ByteArray(8) { 1 }
        val freshBytes = ByteArray(12) { 2 }
        var fetchCount = 0
        val source = FakeReaderPageSource(
            onResolvePage = { _, _ ->
                AppResult.Success(ReaderPageAddress.Remote("https://img.example.invalid/p.jpg", "https://e-hentai.org/s/0e82cbc893/12-1"))
            },
        )
        val fetcher = FakePageBytesFetcher {
            fetchCount += 1
            AppResult.Success(freshBytes)
        }
        val decoder = StringDecoder { bytes ->
            if (bytes.size == 8) AppResult.Failure(AppError.Decode("corrupt"))
            else AppResult.Success(decoded("fresh:${bytes.size}"))
        }
        val memory = MemoryPageCache<String>(maxBytes = 1_000L)
        val diskDir = tempFolder.newFolder()
        DiskPageCacheImpl(diskDir, maxBytes = 1_000L, ioDispatcher = StandardTestDispatcher(testScheduler))
            .write(PageDiskKey(gallery.gid, 0), validBytes)
        val disk = DiskPageCacheImpl(diskDir, maxBytes = 1_000L, ioDispatcher = StandardTestDispatcher(testScheduler))
        val loader = ReaderPageLoaderImpl(source, fetcher, decoder, memory, disk)

        val result = loader.loadPage(gallery, page(0), target)

        val loaded = (result as PageLoadResult.Success).loaded
        assertEquals(PageLoadOrigin.NETWORK, loaded.origin)
        assertEquals("fresh:12", loaded.page.image)
        assertEquals(1, fetchCount)
        assertEquals(1, source.resolveRequests.size)
        assertEquals(listOf(8, 12), decoder.calls)
        assertTrue(disk.read(PageDiskKey(gallery.gid, 0))!!.contentEquals(freshBytes))
        assertNull(memory.get(pageKey(1)))
        assertEquals("fresh:12", memory.get(pageKey(0))?.image)
    }

    @Test
    fun decodeFailureReturnsPlaceholderErrorWithoutCaching() = runTest {
        val source = FakeReaderPageSource()
        val fetcher = FakePageBytesFetcher { AppResult.Success(ByteArray(6)) }
        val decoder = StringDecoder { AppResult.Failure(AppError.Decode("corrupt")) }
        val memory = MemoryPageCache<String>(maxBytes = 1_000L)
        val disk = DiskPageCacheImpl(tempFolder.newFolder(), maxBytes = 1_000L, ioDispatcher = StandardTestDispatcher(testScheduler))
        val loader = ReaderPageLoaderImpl(source, fetcher, decoder, memory, disk)

        val result = loader.loadPage(gallery, page(0), target)

        assertEquals(PageLoadResult.Failure(AppError.Decode("corrupt")), result)
        assertNull(memory.get(pageKey(0)))
        assertNull(disk.read(PageDiskKey(gallery.gid, 0)))
        assertEquals(1, fetcher.requests.size)
    }

    @Test
    fun sourceAndFetchFailuresPropagateAsNetworkErrorsAndAreNotCached() = runTest {
        val source = FakeReaderPageSource(
            onResolvePage = { _, _ -> AppResult.Failure(AppError.Timeout) },
        )
        val fetcher = FakePageBytesFetcher { AppResult.Failure(AppError.Http(500)) }
        val decoder = StringDecoder { AppResult.Success(decoded("x")) }
        val memory = MemoryPageCache<String>(maxBytes = 1_000L)
        val disk = DiskPageCacheImpl(tempFolder.newFolder(), maxBytes = 1_000L, ioDispatcher = StandardTestDispatcher(testScheduler))
        val loader = ReaderPageLoaderImpl(source, fetcher, decoder, memory, disk)

        val resolveFailure = loader.loadPage(gallery, page(0), target)
        assertEquals(PageLoadResult.Failure(AppError.Timeout), resolveFailure)
        assertEquals(0, fetcher.requests.size)

        source.onResolvePage = { _, _ ->
            AppResult.Success(ReaderPageAddress.Remote("https://img.example.invalid/p.jpg", "https://e-hentai.org/"))
        }
        val fetchFailure = loader.loadPage(gallery, page(0), target)
        assertEquals(PageLoadResult.Failure(AppError.Http(500)), fetchFailure)
        assertEquals(0, decoder.calls.size)
        assertEquals(0, memory.size)
        assertNull(disk.read(PageDiskKey(gallery.gid, 0)))
    }

    @Test
    fun memoryBudgetAssertionEvictsLeastRecentlyUsedPages() = runTest {
        // Budget holds exactly two pages of 100 bytes each.
        val source = FakeOfflineReaderPageSource(pageCount = 4)
        val fetcher = FakePageBytesFetcher { AppResult.Success(ByteArray(4)) }
        val decoder = StringDecoder { bytes -> AppResult.Success(decoded("p:${bytes.size}", bytes = 100L)) }
        val memory = MemoryPageCache<String>(maxBytes = 200L)
        val disk = DiskPageCacheImpl(tempFolder.newFolder(), maxBytes = 10_000L, ioDispatcher = StandardTestDispatcher(testScheduler))
        val loader = ReaderPageLoaderImpl(source, fetcher, decoder, memory, disk)

        loader.loadPage(gallery, page(0), target)
        loader.loadPage(gallery, page(1), target)
        assertEquals(200L, memory.currentBytes)
        assertEquals(listOf(pageKey(0), pageKey(1)), memory.keys())

        // Mark page 0 as most recently used; loading page 2 evicts page 1.
        loader.loadPage(gallery, page(0), target)
        loader.loadPage(gallery, page(2), target)
        assertEquals(200L, memory.currentBytes)
        assertEquals(listOf(pageKey(0), pageKey(2)), memory.keys())
        assertNull(memory.get(pageKey(1)))

        // Page 1 must be reloaded from disk (its bytes are still cached) instead of the source.
        val resolvesBefore = source.resolveRequests.size
        val reloaded = loader.loadPage(gallery, page(1), target) as PageLoadResult.Success
        assertEquals(PageLoadOrigin.DISK, reloaded.loaded.origin)
        assertEquals(resolvesBefore, source.resolveRequests.size)
        assertEquals(200L, memory.currentBytes)
        assertTrue(memory.size <= 2)
        assertTrue(memory.currentBytes <= memory.maxBytes)
    }

    @Test
    fun prefetchesNeighborsBySpreadAndSwitchesOnPageJump() = runTest {
        val source = FakeOfflineReaderPageSource(pageCount = 6)
        val fetcher = FakePageBytesFetcher { AppResult.Success(ByteArray(4)) }
        val decoder = StringDecoder { bytes -> AppResult.Success(decoded("p:${bytes.size}")) }
        val memory = MemoryPageCache<String>(maxBytes = 2_000L)
        val disk = DiskPageCacheImpl(tempFolder.newFolder(), maxBytes = 2_000L, ioDispatcher = StandardTestDispatcher(testScheduler))
        val loader = ReaderPageLoaderImpl(source, fetcher, decoder, memory, disk)
        val pages = (0 until 6).map { page(it) }

        val job = loader.prefetchNeighbors(gallery, pages, currentIndex = 2, target = target, spread = PageSpread.SINGLE, scope = this)
        advanceUntilIdle()
        assertTrue(job.isCompleted)
        // SINGLE prefetches 3 (+1) then 1 (-1); the current page 2 stays untouched.
        assertEquals(listOf(3, 1), source.resolveRequests)
        assertEquals(setOf(pageKey(3), pageKey(1)), memory.keys().toSet())

        // Fresh caches so the DOUBLE run exercises source resolution for all four neighbors.
        source.resolveRequests.clear()
        val memory2 = MemoryPageCache<String>(maxBytes = 2_000L)
        val disk2 = DiskPageCacheImpl(tempFolder.newFolder(), maxBytes = 2_000L, ioDispatcher = StandardTestDispatcher(testScheduler))
        val loader2 = ReaderPageLoaderImpl(source, fetcher, decoder, memory2, disk2)
        loader2.prefetchNeighbors(gallery, pages, currentIndex = 2, target = target, spread = PageSpread.DOUBLE, scope = this)
        advanceUntilIdle()
        assertEquals(listOf(3, 1, 4, 0), source.resolveRequests)
        assertEquals(setOf(3, 1, 4, 0).map { pageKey(it) }.toSet(), memory2.keys().toSet())
    }

    @Test
    fun cancellingPrefetchStopsFurtherPagesAndKeepsCacheClean() = runTest {
        val gate = CompletableDeferred<Unit>()
        val source = FakeOfflineReaderPageSource(pageCount = 6)
        var fetchCalls = 0
        val fetcher = FakePageBytesFetcher {
            fetchCalls += 1
            gate.await()
            AppResult.Success(ByteArray(4))
        }
        val decoder = StringDecoder { bytes -> AppResult.Success(decoded("p:${bytes.size}")) }
        val memory = MemoryPageCache<String>(maxBytes = 2_000L)
        val disk = DiskPageCacheImpl(tempFolder.newFolder(), maxBytes = 2_000L, ioDispatcher = StandardTestDispatcher(testScheduler))
        val loader = ReaderPageLoaderImpl(source, fetcher, decoder, memory, disk)
        val pages = (0 until 6).map { page(it) }

        val job = loader.prefetchNeighbors(gallery, pages, currentIndex = 2, target = target, spread = PageSpread.SINGLE, scope = this)
        advanceUntilIdle()
        assertEquals(1, fetchCalls)
        assertTrue(job.isActive)

        loader.cancelPrefetch()
        job.join()
        gate.complete(Unit)
        advanceUntilIdle()

        assertEquals(1, fetchCalls)
        assertEquals(listOf(3), source.resolveRequests.takeLast(1))
        assertTrue(memory.keys().isEmpty())
        assertEquals(0, memory.size)
    }

    @Test
    fun newPrefetchRequestCancelsThePreviousOne() = runTest {
        val gates = ArrayDeque<CompletableDeferred<Unit>>()
        val source = FakeOfflineReaderPageSource(pageCount = 6)
        val fetcher = FakePageBytesFetcher {
            val gate = gates.removeFirstOrNull() ?: CompletableDeferred<Unit>().apply { complete(Unit) }
            gate.await()
            AppResult.Success(ByteArray(4))
        }
        val decoder = StringDecoder { bytes -> AppResult.Success(decoded("p:${bytes.size}")) }
        val memory = MemoryPageCache<String>(maxBytes = 2_000L)
        val disk = DiskPageCacheImpl(tempFolder.newFolder(), maxBytes = 2_000L, ioDispatcher = StandardTestDispatcher(testScheduler))
        val loader = ReaderPageLoaderImpl(source, fetcher, decoder, memory, disk)
        val pages = (0 until 6).map { page(it) }
        val firstGate = CompletableDeferred<Unit>()
        gates.add(firstGate)

        val firstJob = loader.prefetchNeighbors(gallery, pages, currentIndex = 1, target = target, spread = PageSpread.SINGLE, scope = this)
        advanceUntilIdle()
        assertTrue(firstJob.isActive)

        val secondJob = loader.prefetchNeighbors(gallery, pages, currentIndex = 4, target = target, spread = PageSpread.SINGLE, scope = this)
        advanceUntilIdle()
        assertTrue(firstJob.isCancelled)
        assertTrue(secondJob.isCompleted)

        firstGate.complete(Unit)
        advanceUntilIdle()
        assertEquals(setOf(pageKey(5), pageKey(3)), memory.keys().toSet())
    }

    @Test
    fun cancellingLoadPropagatesAndDoesNotCachePartialWork() = runTest {
        val fetchStarted = CompletableDeferred<Unit>()
        val source = FakeOfflineReaderPageSource(pageCount = 3)
        val fetcher = FakePageBytesFetcher {
            fetchStarted.complete(Unit)
            awaitCancellation()
        }
        val decoder = FakePageDecoder()
        val memory = MemoryPageCache<String>(maxBytes = 1_000L)
        val disk = DiskPageCacheImpl(tempFolder.newFolder(), maxBytes = 1_000L, ioDispatcher = StandardTestDispatcher(testScheduler))
        val loader = ReaderPageLoaderImpl(source, fetcher, decoder, memory, disk)

        val job = launch { loader.loadPage(gallery, page(0), target) }
        advanceUntilIdle()
        assertTrue(fetchStarted.isCompleted)
        job.cancelAndJoin()
        advanceUntilIdle()

        assertTrue(job.isCancelled)
        assertEquals(0, memory.size)
        assertNull(disk.read(PageDiskKey(gallery.gid, 0)))
    }

    @Test
    fun concurrentLoadsOfDifferentPagesCompleteIndependently() = runTest {
        val source = FakeOfflineReaderPageSource(pageCount = 6)
        val fetcher = FakePageBytesFetcher { AppResult.Success(ByteArray(4)) }
        val decoder = StringDecoder { bytes -> AppResult.Success(decoded("p:${bytes.size}", bytes = 50L)) }
        val memory = MemoryPageCache<String>(maxBytes = 1_000L)
        val disk = DiskPageCacheImpl(tempFolder.newFolder(), maxBytes = 1_000L, ioDispatcher = StandardTestDispatcher(testScheduler))
        val loader = ReaderPageLoaderImpl(source, fetcher, decoder, memory, disk)

        val results = (0 until 5).map { index ->
            async { loader.loadPage(gallery, page(index), target) }
        }.awaitAll()

        assertEquals(5, results.count { it is PageLoadResult.Success })
        assertEquals(5, memory.size)
        assertEquals(5, source.resolveRequests.toSet().size)
    }
}
