package com.emaki.domain.reader

import com.emaki.core.common.result.AppError
import com.emaki.core.common.result.AppResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job

/** Gallery identity passed to the reader page pipeline. */
data class ReaderGalleryRef(
    val gid: Long,
    val token: String,
    val title: String? = null,
) {
    init {
        require(gid > 0) { "gid must be > 0" }
        require(token.isNotBlank()) { "token must not be blank" }
    }
}

/**
 * One reader page. [index] is 0-based; [pageUrl] is the showpage URL when a remote source
 * already knows it and [imageUrl] is a direct image URL when available.
 */
data class ReaderPage(
    val index: Int,
    val pageUrl: String? = null,
    val imageUrl: String? = null,
    val width: Int? = null,
    val height: Int? = null,
    val title: String? = null,
) {
    init {
        require(index >= 0) { "index must be >= 0" }
    }

    /** 1-based page number used by the site and showpage URLs. */
    val pageNumber: Int get() = index + 1
}

/** Offline availability reported when a source serves downloaded local page files. */
data class ReaderOfflineInfo(
    val availablePages: Int,
    val totalPages: Int,
) {
    init {
        require(availablePages >= 0) { "availablePages must be >= 0" }
        require(totalPages >= availablePages) { "totalPages must be >= availablePages" }
    }

    val partial: Boolean get() = availablePages < totalPages
}

/** Ordered page list plus showpage pagination hints (preview page count for lazy resolution). */
data class ReaderPageList(
    val gallery: ReaderGalleryRef,
    val pages: List<ReaderPage>,
    val previewPages: Int? = null,
    /** Non-null when pages come from downloaded local files (complete or partial offline read). */
    val offline: ReaderOfflineInfo? = null,
) {
    val pageCount: Int get() = pages.size

    fun pageAt(index: Int): ReaderPage? = pages.firstOrNull { it.index == index }

    fun neighbors(currentIndex: Int, spread: PageSpread): List<ReaderPage> =
        PagePrefetchPlanner.neighborIndices(currentIndex, pages.size, spread)
            .mapNotNull { pageAt(it) }
}

/** Fetchable page location: a remote image address or an offline file (reserved for E6-04). */
sealed interface ReaderPageAddress {
    data class Remote(
        val imageUrl: String,
        val referer: String,
        val pageUrl: String? = null,
        val originalImageUrl: String? = null,
        val skipHathKey: String? = null,
    ) : ReaderPageAddress

    data class LocalFile(val path: String) : ReaderPageAddress
}

/** Original-resolution image bytes plus whether they actually came from the original source. */
class OriginalImage(
    val bytes: ByteArray,
    val mimeType: String,
    /** True when fetched from the showpage original link; false when fell back to the standard image. */
    val isOriginal: Boolean,
    /** Why the original image could not be fetched when [isOriginal] is false. */
    val originalError: AppError? = null,
)

/**
 * Loads the original (full-resolution) image for a reader page. Remote implementations follow
 * the showpage `fullimg` redirect and retry with the skip-hath key; when the original is
 * unavailable they fall back to the standard page image and report [OriginalImage.originalError].
 */
interface ReaderOriginalImageLoader {
    suspend fun loadOriginal(gallery: ReaderGalleryRef, page: ReaderPage): AppResult<OriginalImage>
}

/** Pure URL helpers for the site's skip-hath key (`nl` query parameter). */
object ReaderImageUrls {
    const val SKIP_HATH_PARAM = "nl"

    private val SAFE_KEY_PATTERN = Regex("^[0-9A-Za-z_-]+$")

    /**
     * Appends `nl=<skipHathKey>` to an image or showpage URL, keeping any fragment and existing
     * query intact. Blank, unsafe or already-present keys leave the URL untouched.
     */
    fun withSkipHath(url: String, skipHathKey: String?): String {
        val key = skipHathKey?.trim().orEmpty()
        if (key.isEmpty() || !SAFE_KEY_PATTERN.matches(key)) return url
        val fragmentIndex = url.indexOf('#').let { if (it < 0) url.length else it }
        val base = url.substring(0, fragmentIndex)
        val fragment = url.substring(fragmentIndex)
        val queryStart = base.indexOf('?')
        if (queryStart >= 0) {
            val query = base.substring(queryStart + 1)
            val hasParam = query.split('&').any { part -> part.substringBefore('=') == SKIP_HATH_PARAM }
            if (hasParam) return url
            val separator = if (base.endsWith("?") || base.endsWith("&")) "" else "&"
            return "$base$separator$SKIP_HATH_PARAM=$key$fragment"
        }
        return "$base?$SKIP_HATH_PARAM=$key$fragment"
    }
}

/** Sniffs common image formats from magic bytes with a URL-extension fallback. */
object PageImageMime {
    const val JPEG = "image/jpeg"
    const val PNG = "image/png"
    const val WEBP = "image/webp"
    const val GIF = "image/gif"

    fun detect(bytes: ByteArray, fallbackUrl: String? = null): String {
        if (bytes.size >= 3 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xD8.toByte() && bytes[2] == 0xFF.toByte()) {
            return JPEG
        }
        if (bytes.size >= 8 &&
            bytes[0] == 0x89.toByte() && bytes[1] == 0x50.toByte() && bytes[2] == 0x4E.toByte() &&
            bytes[3] == 0x47.toByte() && bytes[4] == 0x0D.toByte() && bytes[5] == 0x0A.toByte() &&
            bytes[6] == 0x1A.toByte() && bytes[7] == 0x0A.toByte()
        ) {
            return PNG
        }
        if (bytes.size >= 6 && bytes[0] == 0x47.toByte() && bytes[1] == 0x49.toByte() &&
            bytes[2] == 0x46.toByte() && bytes[3] == 0x38.toByte()
        ) {
            return GIF
        }
        if (bytes.size >= 12 && bytes[0] == 0x52.toByte() && bytes[1] == 0x49.toByte() &&
            bytes[2] == 0x46.toByte() && bytes[3] == 0x46.toByte() &&
            bytes[8] == 0x57.toByte() && bytes[9] == 0x45.toByte() &&
            bytes[10] == 0x42.toByte() && bytes[11] == 0x50.toByte()
        ) {
            return WEBP
        }
        val path = fallbackUrl?.substringBefore('#')?.substringBefore('?')?.lowercase().orEmpty()
        return when {
            path.endsWith(".png") -> PNG
            path.endsWith(".webp") -> WEBP
            path.endsWith(".gif") -> GIF
            else -> JPEG
        }
    }

    fun extensionFor(mimeType: String): String = when (mimeType.lowercase().substringBefore(';').trim()) {
        PNG -> "png"
        WEBP -> "webp"
        GIF -> "gif"
        else -> "jpg"
    }
}

/**
 * Resolves reader pages and their fetchable addresses. The remote implementation reads
 * gallery detail/preview + showpages; the offline implementation (E6-04) will resolve
 * downloaded files without touching the network.
 */
interface ReaderPageSource {
    suspend fun getPageList(gallery: ReaderGalleryRef): AppResult<ReaderPageList>

    suspend fun resolvePage(gallery: ReaderGalleryRef, page: ReaderPage): AppResult<ReaderPageAddress>
}

/** Fetches encoded image bytes for a resolved address (image client or local file). */
fun interface PageBytesFetcher {
    suspend fun fetch(address: ReaderPageAddress): AppResult<ByteArray>
}

data class PageTargetSize(
    val width: Int,
    val height: Int,
) {
    init {
        require(width > 0) { "width must be > 0" }
        require(height > 0) { "height must be > 0" }
    }
}

data class PageDimensions(val width: Int, val height: Int)

/** Pure sampling math shared by decoders and JVM unit tests. */
object PageSampling {
    fun fitInside(sourceWidth: Int, sourceHeight: Int, target: PageTargetSize): PageDimensions {
        if (sourceWidth <= 0 || sourceHeight <= 0) return PageDimensions(target.width, target.height)
        val scale = minOf(
            1.0,
            target.width.toDouble() / sourceWidth,
            target.height.toDouble() / sourceHeight,
        )
        return PageDimensions(
            width = maxOf(1, Math.round(sourceWidth * scale).toInt()),
            height = maxOf(1, Math.round(sourceHeight * scale).toInt()),
        )
    }

    /**
     * Largest power-of-two subsampling that keeps both decoded dimensions at least as large as
     * [target], so a large image is never allocated at full size and small images are not sampled.
     */
    fun sampleSizeFor(sourceWidth: Int, sourceHeight: Int, target: PageTargetSize): Int {
        if (sourceWidth <= 0 || sourceHeight <= 0) return 1
        var sample = 1
        while (sourceWidth / (sample * 2) >= target.width && sourceHeight / (sample * 2) >= target.height) {
            sample *= 2
        }
        return sample
    }
}

data class PageCacheKey(
    val gid: Long,
    val pageIndex: Int,
    val target: PageTargetSize,
) {
    init {
        require(gid > 0) { "gid must be > 0" }
        require(pageIndex >= 0) { "pageIndex must be >= 0" }
    }
}

/** Identity of an encoded page in the disk cache; independent of display size. */
data class PageDiskKey(val gid: Long, val pageIndex: Int) {
    init {
        require(gid > 0) { "gid must be > 0" }
        require(pageIndex >= 0) { "pageIndex must be >= 0" }
    }
}

data class DecodedPage<T : Any>(
    val image: T,
    val width: Int,
    val height: Int,
    val byteSize: Long,
) {
    init {
        require(width > 0) { "width must be > 0" }
        require(height > 0) { "height must be > 0" }
        require(byteSize >= 0) { "byteSize must be >= 0" }
    }
}

enum class PageLoadOrigin {
    MEMORY,
    DISK,
    NETWORK,
    LOCAL_FILE,
}

data class LoadedPage<T : Any>(
    val key: PageCacheKey,
    val page: DecodedPage<T>,
    val origin: PageLoadOrigin,
)

sealed interface PageLoadResult<out T : Any> {
    data class Success<T : Any>(val loaded: LoadedPage<T>) : PageLoadResult<T>

    data class Failure(val error: AppError) : PageLoadResult<Nothing>
}

/** Decodes encoded image bytes at a target display size without blocking the caller. */
interface PageDecoder<T : Any> {
    suspend fun decode(bytes: ByteArray, target: PageTargetSize): AppResult<DecodedPage<T>>

    /** Releases resources associated with a decoded page (e.g. `Bitmap.recycle`). */
    fun release(page: DecodedPage<T>) {}
}

/** Decoded-page memory LRU bounded by [maxBytes]. */
interface PageCache<T : Any> {
    val maxBytes: Long
    val currentBytes: Long
    val size: Int

    operator fun get(key: PageCacheKey): DecodedPage<T>?

    fun put(key: PageCacheKey, page: DecodedPage<T>)

    fun remove(key: PageCacheKey)

    fun removeIf(predicate: (PageCacheKey) -> Boolean)

    fun clear()

    fun keys(): List<PageCacheKey>
}

/** Encoded-byte disk LRU bounded by [maxBytes] bytes. */
interface PageDiskCache {
    val maxBytes: Long

    /** Updates the capacity at runtime and evicts least-recently-used entries when over budget. */
    suspend fun updateMaxBytes(maxBytes: Long) {}

    suspend fun read(key: PageDiskKey): ByteArray?

    suspend fun write(key: PageDiskKey, bytes: ByteArray)

    suspend fun remove(key: PageDiskKey)

    suspend fun clear()

    suspend fun sizeBytes(): Long

    suspend fun keys(): List<PageDiskKey>
}

enum class PageSpread {
    SINGLE,
    DOUBLE,
}

/** Neighbor prefetch plan: single page ±1, double-page spread ±2 (forward neighbor first). */
object PagePrefetchPlanner {
    fun radius(spread: PageSpread): Int = when (spread) {
        PageSpread.SINGLE -> 1
        PageSpread.DOUBLE -> 2
    }

    fun neighborIndices(currentIndex: Int, pageCount: Int, spread: PageSpread): List<Int> {
        if (pageCount <= 0 || currentIndex !in 0 until pageCount) return emptyList()
        val radius = radius(spread)
        val result = ArrayList<Int>(radius * 2)
        for (distance in 1..radius) {
            val next = currentIndex + distance
            if (next < pageCount) result += next
            val previous = currentIndex - distance
            if (previous >= 0) result += previous
        }
        return result
    }
}

/**
 * Memory/disk-cached reader page loader shared by remote and offline sources. Prefetching is
 * best-effort and cancellable; only the latest prefetch request stays active.
 */
interface ReaderPageLoader<T : Any> {
    suspend fun loadPage(
        gallery: ReaderGalleryRef,
        page: ReaderPage,
        target: PageTargetSize,
    ): PageLoadResult<T>

    fun prefetchNeighbors(
        gallery: ReaderGalleryRef,
        pages: List<ReaderPage>,
        currentIndex: Int,
        target: PageTargetSize,
        spread: PageSpread,
        scope: CoroutineScope,
    ): Job

    /** Cancels the in-flight prefetch request (e.g. on jump or leaving the reader). */
    fun cancelPrefetch()

    fun clearMemory()
}
