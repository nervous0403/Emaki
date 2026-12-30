package com.emaki.data.reader

import com.emaki.core.common.result.AppError
import com.emaki.core.common.result.AppResult
import com.emaki.core.testing.FakeOfflineReaderPageSource
import com.emaki.core.testing.FakePageBytesFetcher
import com.emaki.core.testing.FakeReaderPageSource
import com.emaki.domain.reader.DecodedPage
import com.emaki.domain.reader.PageDecoder
import com.emaki.domain.reader.PageDiskKey
import com.emaki.domain.reader.PageTargetSize
import com.emaki.domain.reader.ReaderGalleryRef
import com.emaki.domain.reader.ReaderPage
import com.emaki.domain.reader.ReaderPageAddress
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ReaderThumbnailLoaderImplTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    private val gallery = ReaderGalleryRef(gid = 12L, token = "tok12", title = "Gallery")
    private val target = PageTargetSize(width = 96, height = 136)

    private fun page(index: Int) = ReaderPage(index = index, pageUrl = "https://e-hentai.org/s/0e82cbc893/12-${index + 1}")

    private class ThumbDecoder(
        private val decode: suspend (ByteArray) -> AppResult<DecodedPage<String>>,
    ) : PageDecoder<String> {
        val calls = mutableListOf<Pair<Int, PageTargetSize>>()

        override suspend fun decode(bytes: ByteArray, target: PageTargetSize): AppResult<DecodedPage<String>> {
            calls += bytes.size to target
            return decode(bytes)
        }
    }

    private fun decoded(marker: String, bytes: Long = 64L) = DecodedPage(
        image = marker,
        width = 96,
        height = 136,
        byteSize = bytes,
    )

    @Test
    fun decodesFromDiskCacheWithoutTouchingSourceAndFetcher() = runTest {
        val source = FakeReaderPageSource()
        val fetcher = FakePageBytesFetcher { AppResult.Success(ByteArray(5)) }
        val decoder = ThumbDecoder { AppResult.Success(decoded("cached:${it.size}")) }
        val disk = DiskPageCacheImpl(
            tempFolder.newFolder(),
            maxBytes = 1_000L,
            ioDispatcher = StandardTestDispatcher(testScheduler),
        )
        disk.write(PageDiskKey(gallery.gid, 0), ByteArray(9) { 7 })
        val loader = ReaderThumbnailLoaderImpl(source, fetcher, decoder, disk)

        val result = loader.loadThumbnail(gallery, page(0), target) as AppResult.Success

        assertEquals("cached:9", result.value.image)
        assertEquals(target, decoder.calls.single().second)
        assertTrue(source.resolveRequests.isEmpty())
        assertTrue(fetcher.requests.isEmpty())
    }

    @Test
    fun fetchDecodesWritesDiskCacheAndStaysStateless() = runTest {
        val source = FakeReaderPageSource(
            onResolvePage = { _, _ ->
                AppResult.Success(
                    ReaderPageAddress.Remote(
                        imageUrl = "https://img.example.invalid/thumb.jpg",
                        referer = "https://e-hentai.org/",
                    ),
                )
            },
        )
        val bytes = ByteArray(12) { 3 }
        val fetcher = FakePageBytesFetcher { AppResult.Success(bytes) }
        val decoder = ThumbDecoder { AppResult.Success(decoded("fresh:${it.size}")) }
        val disk = DiskPageCacheImpl(
            tempFolder.newFolder(),
            maxBytes = 1_000L,
            ioDispatcher = StandardTestDispatcher(testScheduler),
        )
        val loader = ReaderThumbnailLoaderImpl(source, fetcher, decoder, disk)

        val first = loader.loadThumbnail(gallery, page(1), target) as AppResult.Success
        assertEquals("fresh:12", first.value.image)
        assertEquals(1, source.resolveRequests.size)
        assertEquals(1, fetcher.requests.size)
        assertTrue(disk.read(PageDiskKey(gallery.gid, 1))!!.contentEquals(bytes))

        // No memory cache here: the second call decodes from the disk cache with no new fetch.
        val second = loader.loadThumbnail(gallery, page(1), target) as AppResult.Success
        assertEquals("fresh:12", second.value.image)
        assertEquals(1, source.resolveRequests.size)
        assertEquals(1, fetcher.requests.size)
        assertEquals(2, decoder.calls.size)
    }

    @Test
    fun corruptDiskEntryIsDroppedAndRefetched() = runTest {
        val valid = ByteArray(8) { 1 }
        val fresh = ByteArray(12) { 2 }
        val source = FakeReaderPageSource(
            onResolvePage = { _, _ ->
                AppResult.Success(
                    ReaderPageAddress.Remote(
                        imageUrl = "https://img.example.invalid/p.jpg",
                        referer = "https://e-hentai.org/s/0e82cbc893/12-1",
                    ),
                )
            },
        )
        val fetcher = FakePageBytesFetcher { AppResult.Success(fresh) }
        val decoder = ThumbDecoder { bytes ->
            if (bytes.size == 8) AppResult.Failure(AppError.Decode("corrupt"))
            else AppResult.Success(decoded("fresh:${bytes.size}"))
        }
        val dir = tempFolder.newFolder()
        DiskPageCacheImpl(dir, maxBytes = 1_000L, ioDispatcher = StandardTestDispatcher(testScheduler))
            .write(PageDiskKey(gallery.gid, 0), valid)
        val disk = DiskPageCacheImpl(dir, maxBytes = 1_000L, ioDispatcher = StandardTestDispatcher(testScheduler))
        val loader = ReaderThumbnailLoaderImpl(source, fetcher, decoder, disk)

        val loaded = loader.loadThumbnail(gallery, page(0), target) as AppResult.Success

        assertEquals("fresh:12", loaded.value.image)
        assertEquals(1, source.resolveRequests.size)
        assertEquals(listOf(8, 12), decoder.calls.map { it.first })
        assertTrue(disk.read(PageDiskKey(gallery.gid, 0))!!.contentEquals(fresh))
    }

    @Test
    fun cancelledDecodeKeepsDiskEntryAndPropagatesCancellation() = runTest {
        val source = FakeReaderPageSource()
        val fetcher = FakePageBytesFetcher { AppResult.Success(ByteArray(5)) }
        val decoder = ThumbDecoder { AppResult.Failure(AppError.Cancelled) }
        val dir = tempFolder.newFolder()
        val bytes = ByteArray(9) { 7 }
        DiskPageCacheImpl(dir, maxBytes = 1_000L, ioDispatcher = StandardTestDispatcher(testScheduler))
            .write(PageDiskKey(gallery.gid, 0), bytes)
        val disk = DiskPageCacheImpl(dir, maxBytes = 1_000L, ioDispatcher = StandardTestDispatcher(testScheduler))
        val loader = ReaderThumbnailLoaderImpl(source, fetcher, decoder, disk)

        val result = loader.loadThumbnail(gallery, page(0), target)

        assertEquals(AppError.Cancelled, (result as AppResult.Failure).error)
        assertTrue(source.resolveRequests.isEmpty())
        assertTrue(fetcher.requests.isEmpty())
        assertTrue(disk.read(PageDiskKey(gallery.gid, 0))!!.contentEquals(bytes))
    }

    @Test
    fun sourceFetchAndDecodeFailuresPropagateWithoutWritingDiskCache() = runTest {
        val diskDir = tempFolder.newFolder()
        val decodeFailSource = FakeReaderPageSource(
            onResolvePage = { _, _ ->
                AppResult.Success(ReaderPageAddress.Remote("https://img.example.invalid/p.jpg", "https://e-hentai.org/"))
            },
        )
        val decoder = ThumbDecoder { AppResult.Failure(AppError.Decode("bad_frame")) }
        val disk = DiskPageCacheImpl(
            diskDir,
            maxBytes = 1_000L,
            ioDispatcher = StandardTestDispatcher(testScheduler),
        )
        val decodeFailLoader = ReaderThumbnailLoaderImpl(
            decodeFailSource,
            FakePageBytesFetcher { AppResult.Success(ByteArray(4)) },
            decoder,
            disk,
        )
        val decodeFailure = decodeFailLoader.loadThumbnail(gallery, page(2), target) as AppResult.Failure
        assertEquals(AppError.Decode("bad_frame"), decodeFailure.error)
        assertNull(disk.read(PageDiskKey(gallery.gid, 2)))

        val fetchFailLoader = ReaderThumbnailLoaderImpl(
            decodeFailSource,
            FakePageBytesFetcher { AppResult.Failure(AppError.Offline) },
            ThumbDecoder { AppResult.Success(decoded("never")) },
            disk,
        )
        val fetchFailure = fetchFailLoader.loadThumbnail(gallery, page(3), target) as AppResult.Failure
        assertEquals(AppError.Offline, fetchFailure.error)
        assertNull(disk.read(PageDiskKey(gallery.gid, 3)))

        val resolveFailLoader = ReaderThumbnailLoaderImpl(
            FakeReaderPageSource(onResolvePage = { _, _ -> AppResult.Failure(AppError.Parse("showpage")) }),
            FakePageBytesFetcher { AppResult.Success(ByteArray(4)) },
            ThumbDecoder { AppResult.Success(decoded("never")) },
            disk,
        )
        val resolveFailure = resolveFailLoader.loadThumbnail(gallery, page(4), target) as AppResult.Failure
        assertEquals(AppError.Parse("showpage"), resolveFailure.error)
    }

    @Test
    fun offlineSourceThumbnailsReadLocalFilesWithoutNetwork() = runTest {
        val source = FakeOfflineReaderPageSource(pageCount = 4, rootDir = "/offline")
        val fetcher = FakePageBytesFetcher { AppResult.Success(ByteArray(6) { 1 }) }
        val decoder = ThumbDecoder { AppResult.Success(decoded("local:${it.size}")) }
        val disk = DiskPageCacheImpl(
            tempFolder.newFolder(),
            maxBytes = 1_000L,
            ioDispatcher = StandardTestDispatcher(testScheduler),
        )
        val loader = ReaderThumbnailLoaderImpl(source, fetcher, decoder, disk)
        val list = (source.getPageList(gallery) as AppResult.Success).value

        val result = loader.loadThumbnail(gallery, list.pages[1], target) as AppResult.Success

        assertEquals("local:6", result.value.image)
        assertEquals(ReaderPageAddress.LocalFile("/offline/12/2.jpg"), fetcher.requests.single())
        assertEquals(target, decoder.calls.single().second)
    }
}
