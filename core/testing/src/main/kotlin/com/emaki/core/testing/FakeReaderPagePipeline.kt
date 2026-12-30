package com.emaki.core.testing

import com.emaki.core.common.result.AppError
import com.emaki.core.common.result.AppResult
import com.emaki.domain.reader.DecodedPage
import com.emaki.domain.reader.PageBytesFetcher
import com.emaki.domain.reader.PageDecoder
import com.emaki.domain.reader.PageTargetSize
import com.emaki.domain.reader.ReaderGalleryRef
import com.emaki.domain.reader.ReaderPage
import com.emaki.domain.reader.ReaderPageAddress
import com.emaki.domain.reader.ReaderPageList
import com.emaki.domain.reader.ReaderPageSource

/** Configurable remote/offline page source fake for pipeline and feature tests. */
class FakeReaderPageSource(
    var onPageList: suspend (ReaderGalleryRef) -> AppResult<ReaderPageList> = { ref ->
        AppResult.Success(
            ReaderPageList(
                gallery = ref,
                pages = (0 until 3).map { index -> ReaderPage(index = index) },
            ),
        )
    },
    var onResolvePage: suspend (ReaderGalleryRef, ReaderPage) -> AppResult<ReaderPageAddress> = { _, page ->
        AppResult.Success(ReaderPageAddress.LocalFile("/offline/${page.index}.jpg"))
    },
) : ReaderPageSource {
    val pageListRequests = mutableListOf<ReaderGalleryRef>()
    val resolveRequests = mutableListOf<Pair<ReaderGalleryRef, ReaderPage>>()

    override suspend fun getPageList(gallery: ReaderGalleryRef): AppResult<ReaderPageList> {
        pageListRequests += gallery
        return onPageList(gallery)
    }

    override suspend fun resolvePage(
        gallery: ReaderGalleryRef,
        page: ReaderPage,
    ): AppResult<ReaderPageAddress> {
        resolveRequests += gallery to page
        return onResolvePage(gallery, page)
    }
}

/** Offline-only fake: every page resolves to a local file without any network access. */
class FakeOfflineReaderPageSource(
    private val pageCount: Int = 3,
    private val rootDir: String = "/offline",
) : ReaderPageSource {
    val pageListRequests = mutableListOf<Long>()
    val resolveRequests = mutableListOf<Int>()

    override suspend fun getPageList(gallery: ReaderGalleryRef): AppResult<ReaderPageList> {
        pageListRequests += gallery.gid
        return AppResult.Success(
            ReaderPageList(
                gallery = gallery,
                pages = (0 until pageCount).map { index ->
                    ReaderPage(index = index, imageUrl = "$rootDir/${gallery.gid}/${index + 1}.jpg")
                },
            ),
        )
    }

    override suspend fun resolvePage(
        gallery: ReaderGalleryRef,
        page: ReaderPage,
    ): AppResult<ReaderPageAddress> {
        resolveRequests += page.index
        return AppResult.Success(
            ReaderPageAddress.LocalFile("$rootDir/${gallery.gid}/${page.pageNumber}.jpg"),
        )
    }
}

class FakePageBytesFetcher(
    var onFetch: suspend (ReaderPageAddress) -> AppResult<ByteArray> = { AppResult.Success(byteArrayOf(1, 2, 3)) },
) : PageBytesFetcher {
    val requests = mutableListOf<ReaderPageAddress>()

    override suspend fun fetch(address: ReaderPageAddress): AppResult<ByteArray> {
        requests += address
        return onFetch(address)
    }
}

/** String-backed fake decoder; [onDecode] can simulate failures, OOM or suspension/cancellation. */
class FakePageDecoder(
    var byteSize: Long = 100L,
    var onDecode: suspend (ByteArray, PageTargetSize) -> AppResult<DecodedPage<String>> = { bytes, _ ->
        AppResult.Success(
            DecodedPage(
                image = "decoded:${bytes.size}",
                width = 100,
                height = 200,
                byteSize = 100L,
            ),
        )
    },
) : PageDecoder<String> {
    val decodeRequests = mutableListOf<Pair<Int, PageTargetSize>>()

    override suspend fun decode(bytes: ByteArray, target: PageTargetSize): AppResult<DecodedPage<String>> {
        decodeRequests += bytes.size to target
        return onDecode(bytes, target)
    }
}

fun readerError(code: String = "fake"): AppError = AppError.Parse(pageType = code)

/** Records buffered reading progress and counts flush calls for reader ViewModel tests. */
class FakeReadingProgressRecorder : com.emaki.domain.library.ReadingProgressRecorder {
    val recorded = mutableListOf<com.emaki.domain.library.ReadingProgress>()
    var flushCalls: Int = 0
        private set
    var flushResult: AppResult<Unit> = AppResult.Success(Unit)

    override suspend fun record(progress: com.emaki.domain.library.ReadingProgress) {
        recorded += progress
    }

    override suspend fun flush(): AppResult<Unit> {
        flushCalls += 1
        return flushResult
    }
}

/** In-memory disk cache fake that records runtime capacity updates. */
class FakePageDiskCache(
    initialMaxBytes: Long = 256L * 1024 * 1024,
) : com.emaki.domain.reader.PageDiskCache {
    override var maxBytes: Long = initialMaxBytes
        private set

    val maxBytesHistory = mutableListOf<Long>()
    val entries = LinkedHashMap<com.emaki.domain.reader.PageDiskKey, ByteArray>()

    override suspend fun updateMaxBytes(maxBytes: Long) {
        require(maxBytes > 0) { "maxBytes must be > 0" }
        this.maxBytes = maxBytes
        maxBytesHistory += maxBytes
    }

    override suspend fun read(key: com.emaki.domain.reader.PageDiskKey): ByteArray? = entries[key]

    override suspend fun write(key: com.emaki.domain.reader.PageDiskKey, bytes: ByteArray) {
        entries[key] = bytes
    }

    override suspend fun remove(key: com.emaki.domain.reader.PageDiskKey) {
        entries.remove(key)
    }

    override suspend fun clear() {
        entries.clear()
    }

    override suspend fun sizeBytes(): Long = entries.values.sumOf { it.size.toLong() }

    override suspend fun keys(): List<com.emaki.domain.reader.PageDiskKey> = entries.keys.toList()
}

/** Configurable original-image loader fake; records requests for reader ViewModel tests. */
class FakeReaderOriginalImageLoader(
    var onLoad: suspend (ReaderGalleryRef, ReaderPage) -> AppResult<com.emaki.domain.reader.OriginalImage> = { _, _ ->
        AppResult.Success(
            com.emaki.domain.reader.OriginalImage(
                bytes = byteArrayOf(1, 2, 3),
                mimeType = com.emaki.domain.reader.PageImageMime.JPEG,
                isOriginal = true,
            ),
        )
    },
) : com.emaki.domain.reader.ReaderOriginalImageLoader {
    val requests = mutableListOf<Pair<ReaderGalleryRef, ReaderPage>>()

    override suspend fun loadOriginal(
        gallery: ReaderGalleryRef,
        page: ReaderPage,
    ): AppResult<com.emaki.domain.reader.OriginalImage> {
        requests += gallery to page
        return onLoad(gallery, page)
    }
}
