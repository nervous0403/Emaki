package com.emaki.feature.reader

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import com.emaki.core.common.result.AppResult
import com.emaki.core.common.time.Clock
import com.emaki.core.testing.FakeBookmarksRepository
import com.emaki.core.testing.FakeDownloadRepository
import com.emaki.core.testing.FakeGalleryRepository
import com.emaki.core.testing.FakeHistoryRepository
import com.emaki.core.testing.FakePageDiskCache
import com.emaki.core.testing.FakeReaderOriginalImageLoader
import com.emaki.core.testing.FakeReaderPageSource
import com.emaki.core.testing.FakeReadingProgressRecorder
import com.emaki.core.testing.FakeSettingsRepository
import com.emaki.domain.gallery.GalleryCategory
import com.emaki.domain.gallery.GalleryDetail
import com.emaki.domain.reader.AnimatedPageHandle
import com.emaki.domain.reader.DecodedPage
import com.emaki.domain.reader.LoadedPage
import com.emaki.domain.reader.PageCacheKey
import com.emaki.domain.reader.PageLoadOrigin
import com.emaki.domain.reader.PageLoadResult
import com.emaki.domain.reader.PageSpread
import com.emaki.domain.reader.PageTargetSize
import com.emaki.domain.reader.ReaderGalleryRef
import com.emaki.domain.reader.ReaderPage
import com.emaki.domain.reader.ReaderPageContent
import com.emaki.domain.reader.ReaderPageList
import com.emaki.domain.reader.ReaderPageLoader
import com.emaki.domain.settings.ReadingSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

internal data class FixedClock(var now: Long = 1_700_000_000_000L) : Clock {
    override fun nowEpochMillis(): Long = now
}

internal data class LoadRequest(
    val gallery: ReaderGalleryRef,
    val page: ReaderPage,
    val target: PageTargetSize,
)

internal data class PrefetchRequest(
    val gallery: ReaderGalleryRef,
    val pageIndices: List<Int>,
    val currentIndex: Int,
    val target: PageTargetSize,
    val spread: PageSpread,
)

/** Records start/stop/release calls so tests can assert animation playback lifecycle. */
internal class RecordingAnimationController : AnimatedPageHandle.Controller {
    var starts: Int = 0
        private set
    var stops: Int = 0
        private set
    var releases: Int = 0
        private set
    var playing: Boolean = false
        private set

    override fun start() {
        starts += 1
        playing = true
    }

    override fun stop() {
        stops += 1
        playing = false
    }

    override fun release() {
        releases += 1
        playing = false
    }

    override fun isPlaying(): Boolean = playing
}

internal fun fakeAnimatedHandle(
    controller: AnimatedPageHandle.Controller = RecordingAnimationController(),
    frameCount: Int = 4,
    byteSize: Long = 300_000L,
    width: Int = 100,
    height: Int = 150,
    color: Int = Color.rgb(217, 72, 31),
): AnimatedPageHandle<Drawable> = AnimatedPageHandle(
    image = ColorDrawable(color),
    width = width,
    height = height,
    frameCount = frameCount,
    byteSize = byteSize,
    controller = controller,
)

internal fun staticContentPage(
    galleryGid: Long,
    page: ReaderPage,
    target: PageTargetSize,
    origin: PageLoadOrigin = PageLoadOrigin.NETWORK,
): PageLoadResult<ReaderPageContent<Bitmap, Drawable>> = PageLoadResult.Success(
    LoadedPage(
        key = PageCacheKey(galleryGid, page.index, target),
        page = DecodedPage(
            image = ReaderPageContent.Static(
                DecodedPage(
                    image = FakeReaderPageLoader.pageBitmap(page.index),
                    width = 100,
                    height = 150,
                    byteSize = 60_000L,
                ),
            ),
            width = 100,
            height = 150,
            byteSize = 60_000L,
        ),
        origin = origin,
    ),
)

internal fun animatedContentPage(
    galleryGid: Long,
    page: ReaderPage,
    target: PageTargetSize,
    animation: AnimatedPageHandle<Drawable>?,
    origin: PageLoadOrigin = PageLoadOrigin.NETWORK,
): PageLoadResult<ReaderPageContent<Bitmap, Drawable>> {
    val width = animation?.width ?: 100
    val height = animation?.height ?: 150
    val content = ReaderPageContent.Animated(
        poster = DecodedPage(
            image = FakeReaderPageLoader.pageBitmap(page.index),
            width = width,
            height = height,
            byteSize = 60_000L,
        ),
        animation = animation,
        frameCount = animation?.frameCount ?: 4,
        firstFrameOnly = animation == null,
    )
    return PageLoadResult.Success(
        LoadedPage(
            key = PageCacheKey(galleryGid, page.index, target),
            page = DecodedPage(
                image = content,
                width = content.width,
                height = content.height,
                byteSize = content.byteSize,
            ),
            origin = origin,
        ),
    )
}

internal class FakeReaderPageLoader(
    var onLoad: suspend (ReaderGalleryRef, ReaderPage, PageTargetSize) -> PageLoadResult<ReaderPageContent<Bitmap, Drawable>> = { gallery, page, target ->
        staticContentPage(gallery.gid, page, target)
    },
) : ReaderPageLoader<ReaderPageContent<Bitmap, Drawable>> {
    val loadRequests = mutableListOf<LoadRequest>()
    val prefetchRequests = mutableListOf<PrefetchRequest>()
    var cancelPrefetchCalls: Int = 0
        private set
    var clearMemoryCalls: Int = 0
        private set

    override suspend fun loadPage(
        gallery: ReaderGalleryRef,
        page: ReaderPage,
        target: PageTargetSize,
    ): PageLoadResult<ReaderPageContent<Bitmap, Drawable>> {
        loadRequests += LoadRequest(gallery, page, target)
        return onLoad(gallery, page, target)
    }

    override fun prefetchNeighbors(
        gallery: ReaderGalleryRef,
        pages: List<ReaderPage>,
        currentIndex: Int,
        target: PageTargetSize,
        spread: PageSpread,
        scope: CoroutineScope,
    ): Job {
        prefetchRequests += PrefetchRequest(gallery, pages.map { it.index }, currentIndex, target, spread)
        return scope.launch(start = CoroutineStart.UNDISPATCHED) { }
    }

    override fun cancelPrefetch() {
        cancelPrefetchCalls += 1
    }

    override fun clearMemory() {
        clearMemoryCalls += 1
    }

    companion object {
        fun pageBitmap(index: Int): Bitmap =
            Bitmap.createBitmap(100, 150, Bitmap.Config.ARGB_8888).apply { eraseColor(0x80000000.toInt() + index) }
    }
}

internal fun fakePageList(count: Int): suspend (ReaderGalleryRef) -> AppResult<ReaderPageList> = { ref ->
    AppResult.Success(
        ReaderPageList(
            gallery = ref,
            pages = (0 until count).map { index -> ReaderPage(index = index) },
        ),
    )
}

internal class FakeReaderThumbnailLoader(
    var onLoad: suspend (ReaderGalleryRef, ReaderPage, PageTargetSize) -> AppResult<DecodedPage<Bitmap>> = { _, page, target ->
        AppResult.Success(thumbnailPage(page.index, target))
    },
) : com.emaki.domain.reader.ReaderThumbnailLoader<Bitmap> {
    val requests = mutableListOf<Pair<Int, PageTargetSize>>()

    override suspend fun loadThumbnail(
        gallery: ReaderGalleryRef,
        page: ReaderPage,
        target: PageTargetSize,
    ): AppResult<DecodedPage<Bitmap>> {
        requests += page.index to target
        return onLoad(gallery, page, target)
    }

    companion object {
        fun thumbnailPage(index: Int, target: PageTargetSize, byteSize: Long? = null): DecodedPage<Bitmap> {
            val bitmap = Bitmap.createBitmap(target.width, target.height, Bitmap.Config.ARGB_8888)
                .apply { eraseColor(0x60000000 + index) }
            return DecodedPage(
                image = bitmap,
                width = target.width,
                height = target.height,
                byteSize = byteSize ?: (target.width.toLong() * target.height * 4L),
            )
        }
    }
}

internal class FakeReaderImageExporter : ReaderImageExporter {
    var pickerRequired: Boolean = false
    var saveResult: AppResult<Unit> = AppResult.Success(Unit)
    var documentResult: AppResult<Unit> = AppResult.Success(Unit)
    var shareResult: AppResult<Unit> = AppResult.Success(Unit)
    val saved = mutableListOf<Triple<ByteArray, String, String>>()
    val documents = mutableListOf<Pair<android.net.Uri, ByteArray>>()
    val shared = mutableListOf<Triple<ByteArray, String, String>>()

    override fun requiresDestinationPicker(): Boolean = pickerRequired

    override suspend fun saveToGallery(
        bytes: ByteArray,
        fileName: String,
        mimeType: String,
    ): AppResult<Unit> {
        saved += Triple(bytes, fileName, mimeType)
        return saveResult
    }

    override suspend fun saveToDocument(
        uri: android.net.Uri,
        bytes: ByteArray,
        mimeType: String,
    ): AppResult<Unit> {
        documents += uri to bytes
        return documentResult
    }

    override suspend fun share(
        bytes: ByteArray,
        fileName: String,
        mimeType: String,
    ): AppResult<Unit> {
        shared += Triple(bytes, fileName, mimeType)
        return shareResult
    }
}

internal fun fakeDetail(
    gid: Long,
    token: String,
    title: String = "月下的图书馆",
    category: GalleryCategory = GalleryCategory.DOUJINSHI,
    uploader: String? = "@aoi",
    pageCount: Int = 10,
): GalleryDetail = GalleryDetail(
    gid = gid,
    token = token,
    title = title,
    titleJpn = "月下の図書館",
    category = category,
    uploader = uploader,
    postedAt = "2026-12-01",
    language = "chinese",
    pageCount = pageCount,
    rating = 4.5,
    thumbUrl = "https://example.invalid/${gid}.jpg",
)

internal class ReaderTestHarness(
    val source: FakeReaderPageSource = FakeReaderPageSource(onPageList = fakePageList(5)),
    val loader: FakeReaderPageLoader = FakeReaderPageLoader(),
    val thumbnailLoader: FakeReaderThumbnailLoader = FakeReaderThumbnailLoader(),
    val originalImageLoader: FakeReaderOriginalImageLoader = FakeReaderOriginalImageLoader(),
    val diskCache: FakePageDiskCache = FakePageDiskCache(),
    val galleryRepository: FakeGalleryRepository = FakeGalleryRepository(),
    val downloadRepository: FakeDownloadRepository = FakeDownloadRepository(),
    val historyRepository: FakeHistoryRepository = FakeHistoryRepository(),
    val recorder: FakeReadingProgressRecorder = FakeReadingProgressRecorder(),
    val bookmarksRepository: FakeBookmarksRepository = FakeBookmarksRepository(),
    val settingsRepository: FakeSettingsRepository = FakeSettingsRepository(),
    val clock: FixedClock = FixedClock(),
    val savedStateHandle: androidx.lifecycle.SavedStateHandle = androidx.lifecycle.SavedStateHandle(),
) {
    val viewModel = ReaderViewModel(
        pageSource = source,
        pageLoader = loader,
        thumbnailLoader = thumbnailLoader,
        originalImageLoader = originalImageLoader,
        pageDiskCache = diskCache,
        galleryRepository = galleryRepository,
        downloadRepository = downloadRepository,
        historyRepository = historyRepository,
        progressRecorder = recorder,
        bookmarksRepository = bookmarksRepository,
        settingsRepository = settingsRepository,
        clock = clock,
        savedStateHandle = savedStateHandle,
    )

    fun open(
        gid: Long = 1L,
        token: String = "tok1",
        title: String = "月下的图书馆",
        startPage: Int? = null,
        requestId: Long? = null,
        viewportWidth: Int = 800,
        viewportHeight: Int = 1600,
        viewportWidthDp: Int = viewportWidth / 2,
        viewportHeightDp: Int = viewportHeight / 2,
    ) {
        viewModel.onViewportSizeChanged(viewportWidth, viewportHeight, viewportWidthDp, viewportHeightDp)
        viewModel.enter(gid = gid, token = token, title = title, startPage = startPage, requestId = requestId)
    }

    companion object {
        fun withPages(
            pages: Int,
            settings: ReadingSettings = ReadingSettings(),
            historyReadPage: Int? = null,
            gid: Long = 1L,
            token: String = "tok1",
            savedStateHandle: androidx.lifecycle.SavedStateHandle = androidx.lifecycle.SavedStateHandle(),
            settingsRepository: FakeSettingsRepository = FakeSettingsRepository(
                com.emaki.domain.settings.AppSettings(reading = settings),
            ),
        ): ReaderTestHarness {
            val history = FakeHistoryRepository(
                initial = if (historyReadPage == null) {
                    emptyList()
                } else {
                    listOf(
                        com.emaki.domain.library.HistoryEntry(
                            gid = gid,
                            token = token,
                            title = "历史标题",
                            readPage = historyReadPage,
                            totalPages = pages,
                            lastReadAt = 1_000L,
                        ),
                    )
                },
            )
            return ReaderTestHarness(
                source = FakeReaderPageSource(onPageList = fakePageList(pages)),
                historyRepository = history,
                settingsRepository = settingsRepository,
                savedStateHandle = savedStateHandle,
            )
        }
    }
}
