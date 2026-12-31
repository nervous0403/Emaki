package com.emaki.feature.reader

import android.graphics.Bitmap
import android.graphics.drawable.Drawable
import android.view.KeyEvent
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.emaki.core.common.result.AppError
import com.emaki.core.common.result.AppResult
import com.emaki.core.common.time.Clock
import com.emaki.domain.download.DownloadPageStatus
import com.emaki.domain.download.DownloadRepository
import com.emaki.domain.gallery.GalleryCategory
import com.emaki.domain.gallery.GalleryDetail
import com.emaki.domain.gallery.GalleryRepository
import com.emaki.domain.library.Bookmark
import com.emaki.domain.library.BookmarkColor
import com.emaki.domain.library.BookmarkRules
import com.emaki.domain.library.BookmarksRepository
import com.emaki.domain.library.HistoryRepository
import com.emaki.domain.library.ReadingProgress
import com.emaki.domain.library.ReadingProgressRecorder
import com.emaki.domain.reader.DecodedPage
import com.emaki.domain.reader.PageDiskCache
import com.emaki.domain.reader.PageImageMime
import com.emaki.domain.reader.PageLoadOrigin
import com.emaki.domain.reader.PageLoadResult
import com.emaki.domain.reader.PageSpread
import com.emaki.domain.reader.PageTargetSize
import com.emaki.domain.reader.ReaderGalleryRef
import com.emaki.domain.reader.ReaderOriginalImageLoader
import com.emaki.domain.reader.ReaderPage
import com.emaki.domain.reader.ReaderPageContent
import com.emaki.domain.reader.ReaderPageLoader
import com.emaki.domain.reader.ReaderPageSource
import com.emaki.domain.reader.ReaderThumbnailLoader
import com.emaki.domain.settings.PageScaleMode
import com.emaki.domain.settings.PageTurningMode
import com.emaki.domain.settings.ReadingDirection
import com.emaki.domain.settings.ReadingSettings
import com.emaki.domain.settings.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@HiltViewModel
class ReaderViewModel @Inject constructor(
    private val pageSource: ReaderPageSource,
    private val pageLoader: ReaderPageLoader<ReaderPageContent<Bitmap, Drawable>>,
    private val thumbnailLoader: ReaderThumbnailLoader<Bitmap>,
    private val originalImageLoader: ReaderOriginalImageLoader,
    private val pageDiskCache: PageDiskCache,
    private val galleryRepository: GalleryRepository,
    private val downloadRepository: DownloadRepository,
    private val historyRepository: HistoryRepository,
    private val progressRecorder: ReadingProgressRecorder,
    private val bookmarksRepository: BookmarksRepository,
    private val settingsRepository: SettingsRepository,
    private val clock: Clock,
    private val savedStateHandle: SavedStateHandle,
) : ViewModel() {
    private val _uiState = MutableStateFlow(ReaderUiState())
    val uiState: StateFlow<ReaderUiState> = _uiState.asStateFlow()

    private data class AutoTurnSignal(
        val active: Boolean,
        val intervalSeconds: Int,
    )

    private data class ThumbnailSignal(
        val gid: Long,
        val ready: Boolean,
        val spread: Boolean,
        val stripVisible: Boolean,
        val hudVisible: Boolean,
        val foreground: Boolean,
        val currentIndex: Int,
        val currentSpread: Int,
        val spreadCount: Int,
        val pageCount: Int,
        val viewportWidthDp: Int,
    )

    /** Budgeted LRU (insertion order = least recently used first) of decoded spread-strip thumbnails. */
    private val thumbnailCache = LinkedHashMap<Int, DecodedPage<Bitmap>>()
    private var thumbnailBytes = 0L

    private var active = false
    private var galleryRef: ReaderGalleryRef? = null
    private var entryStartIndex: Int? = null
    private var galleryMeta: GalleryDetail? = null
    private var allBookmarks: List<Bookmark> = emptyList()
    private var viewportPx: Pair<Int, Int>? = null
    private var viewportDp: Pair<Int, Int>? = null
    private var targetSize: PageTargetSize? = null
    private var spreadFallback = false
    private var loadGeneration = 0
    private var listJob: Job? = null
    private var pageJob: Job? = null
    private var metaJob: Job? = null
    private val neighborLoads = mutableMapOf<Int, Job>()
    private var guideDismissedThisSession = false
    @Volatile
    private var guideSeen = false
    private var appliedCacheLimitMb: Int? = null
    private var activeExport: ReaderExportRequest? = null
    private var handledReaderRequestId: Long? = savedStateHandle.get(KEY_READER_REQUEST_ID)

    init {
        viewModelScope.launch {
            settingsRepository.reading.collect { newReading ->
                val previous = _uiState.value.reading
                _uiState.update { state ->
                    state.copy(
                        reading = newReading,
                        autoTurnPaused = if (newReading.autoTurnEnabled) state.autoTurnPaused else false,
                    )
                }
                if (previous.pageTurningMode != newReading.pageTurningMode ||
                    previous.scaleMode != newReading.scaleMode
                ) {
                    updateLayout(reload = true)
                }
                if (previous.preloadNextPage != newReading.preloadNextPage) {
                    if (newReading.preloadNextPage) startPrefetchIfEnabled() else pageLoader.cancelPrefetch()
                }
                if (appliedCacheLimitMb != newReading.cacheLimitMb) {
                    appliedCacheLimitMb = newReading.cacheLimitMb
                    viewModelScope.launch {
                        pageDiskCache.updateMaxBytes(newReading.cacheLimitMb.toLong() * BYTES_PER_MB)
                    }
                }
            }
        }
        viewModelScope.launch {
            settingsRepository.onboarding.collect { onboarding ->
                guideSeen = onboarding.readerGuideSeen
            }
        }
        viewModelScope.launch {
            bookmarksRepository.observeAll().collect { bookmarks ->
                allBookmarks = bookmarks
                val gid = _uiState.value.gid
                _uiState.update {
                    it.copy(bookmarks = bookmarks.filter { bookmark -> bookmark.gid == gid })
                }
            }
        }
        // Auto page turn: restarts the countdown whenever the page is ready and the reader is
        // unobstructed; page turns reset the countdown because the page becomes Loading first.
        viewModelScope.launch {
            _uiState
                .map { state ->
                    AutoTurnSignal(
                        active = state.autoTurnActive,
                        intervalSeconds = state.reading.autoTurnIntervalSeconds,
                    )
                }
                .distinctUntilChanged()
                .collectLatest { signal ->
                    if (!signal.active) return@collectLatest
                    delay(ReaderAutoTurnPolicy.intervalMillis(signal.intervalSeconds))
                    nextPage()
                }
        }
        // HUD-strip thumbnails: decode only the items currently visible in the strip.
        viewModelScope.launch {
            _uiState
                .map { state ->
                    ThumbnailSignal(
                        gid = state.gid,
                        ready = state.readyPages != null,
                        spread = state.spreadEnabled,
                        stripVisible = state.spreadThumbsVisible,
                        hudVisible = state.hudVisible,
                        foreground = state.foreground,
                        currentIndex = state.currentIndex,
                        currentSpread = state.currentSpreadIndex,
                        spreadCount = state.spreadCount,
                        pageCount = state.pageCount,
                        viewportWidthDp = viewportDp?.first ?: 0,
                    )
                }
                .distinctUntilChanged()
                .collectLatest { signal -> loadVisibleThumbnails(signal) }
        }
    }

    fun enter(
        gid: Long,
        token: String,
        title: String,
        startPage: Int? = null,
        requestId: Long? = null,
    ) {
        if (gid <= 0 || token.isBlank()) return
        active = true
        val isNewRequest = requestId != null && requestId != handledReaderRequestId
        if (isNewRequest) {
            handledReaderRequestId = requestId
            savedStateHandle[KEY_READER_REQUEST_ID] = requestId
        }
        val current = _uiState.value
        if (current.gid == gid && current.token == token.trim() &&
            current.pagesState !is ReaderPagesState.Error &&
            !(isNewRequest && startPage != null)
        ) {
            _uiState.update { state ->
                state.copy(
                    title = state.title.ifBlank { title },
                    hudVisible = true,
                    overlay = null,
                    bookmarkDraft = null,
                    foreground = true,
                    animationPaused = false,
                )
            }
            if (current.pagesState is ReaderPagesState.Ready) {
                if (current.pageState is ReaderPageUiState.Loading) loadCurrentPage()
                startPrefetchIfEnabled()
            }
            return
        }
        loadGeneration += 1
        listJob?.cancel()
        pageJob?.cancel()
        metaJob?.cancel()
        pageLoader.cancelPrefetch()
        clearThumbnails()
        galleryMeta = null
        activeExport = null
        val cleanToken = token.trim()
        val ref = ReaderGalleryRef(
            gid = gid,
            token = cleanToken,
            title = title.takeIf { it.isNotBlank() },
        )
        galleryRef = ref
        _uiState.update {
            ReaderUiState(
                gid = gid,
                token = cleanToken,
                title = title,
                reading = it.reading,
                bookmarks = allBookmarks.filter { bookmark -> bookmark.gid == gid },
                hudVisible = true,
                spreadFallback = spreadFallback,
            )
        }
        // A fresh navigation request (e.g. tapping a preview or downloaded page thumbnail) should
        // honor its explicit start page; restored sessions keep their saved reading position.
        val restoreIndex = if (isNewRequest && startPage != null) {
            startPage.takeIf { it > 0 }?.minus(1)
        } else {
            savedStateHandle.get<Int>(savedKey(gid))
                ?: startPage?.takeIf { it > 0 }?.minus(1)
        }
        entryStartIndex = restoreIndex
        loadPageList(ref, restoreIndex)
    }

    private fun loadPageList(ref: ReaderGalleryRef, restoreIndex: Int?) {
        val generation = loadGeneration
        listJob?.cancel()
        pageJob?.cancel()
        pageLoader.cancelPrefetch()
        clearNeighborPages()
        stopVisibleAnimations()
        _uiState.update {
            it.copy(
                pagesState = ReaderPagesState.Loading,
                pageState = ReaderPageUiState.Loading,
                secondaryPageIndex = null,
                secondaryPageState = null,
                currentIndex = 0,
                overlay = null,
                bookmarkDraft = null,
                notice = null,
                guideVisible = false,
                offlineInfo = null,
                animationPaused = false,
                neighborPageStates = emptyMap(),
            )
        }
        listJob = viewModelScope.launch {
            val result = pageSource.getPageList(ref)
            if (generation != loadGeneration) return@launch
            when (result) {
                is AppResult.Failure -> _uiState.update {
                    it.copy(
                        pagesState = ReaderPagesState.Error(result.error),
                        pageState = ReaderPageUiState.Loading,
                    )
                }
                is AppResult.Success -> {
                    val pages = result.value.pages.sortedBy { it.index }
                    if (pages.isEmpty()) {
                        _uiState.update {
                            it.copy(
                                pagesState = ReaderPagesState.Empty,
                                pageState = ReaderPageUiState.Loading,
                            )
                        }
                        return@launch
                    }
                    val historyReadPage = if (restoreIndex == null) {
                        when (val history = historyRepository.get(ref.gid)) {
                            is AppResult.Success -> history.value?.readPage
                            is AppResult.Failure -> null
                        }
                    } else {
                        null
                    }
                    val rawIndex = restoreIndex ?: historyReadPage?.takeIf { it > 0 }?.minus(1) ?: 0
                    val clampedIndex = rawIndex.coerceIn(0, pages.lastIndex)
                    val spread = shouldUseSpread(_uiState.value.reading)
                    val index = if (spread) {
                        ReaderSpreadPlanner.spreadStartForPage(clampedIndex, pages.size)
                    } else {
                        clampedIndex
                    }
                    val secondaryIndex = if (spread) secondaryIndexFor(index, pages.size) else null
                    val showGuide = !guideDismissedThisSession && !readGuideSeen()
                    savedStateHandle[savedKey(ref.gid)] = index
                    _uiState.update { state ->
                        state.copy(
                            pagesState = ReaderPagesState.Ready(pages, result.value.previewPages),
                            currentIndex = index,
                            spreadEnabled = spread,
                            spreadThumbsVisible = thumbsStripFits(),
                            secondaryPageIndex = secondaryIndex,
                            secondaryPageState = if (secondaryIndex != null) ReaderPageUiState.Loading else null,
                            pageState = ReaderPageUiState.Loading,
                            guideVisible = showGuide,
                            offlineInfo = result.value.offline,
                        )
                    }
                    // Offline lists (downloaded or imported) never trigger metadata network calls.
                    if (result.value.offline == null) {
                        loadMeta(ref)
                    } else {
                        loadOfflineMeta(ref)
                    }
                    loadCurrentPage()
                    recordProgress()
                }
            }
        }
    }

    private suspend fun readGuideSeen(): Boolean {
        if (guideSeen) return true
        return try {
            settingsRepository.onboarding.first().readerGuideSeen.also { guideSeen = it }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            guideSeen
        }
    }

    private fun loadMeta(ref: ReaderGalleryRef) {
        val generation = loadGeneration
        metaJob?.cancel()
        metaJob = viewModelScope.launch {
            val result = galleryRepository.getDetail(ref.gid, ref.token)
            if (generation != loadGeneration) return@launch
            if (result is AppResult.Success) {
                galleryMeta = result.value
                val metaTitle = result.value.title
                if (metaTitle.isNotBlank()) {
                    _uiState.update { state ->
                        if (state.title.isBlank()) state.copy(title = metaTitle) else state
                    }
                }
                recordProgress()
            }
        }
    }

    /**
     * Offline downloads never call the network for metadata, which left history/bookmarks without
     * cover art. Fill the metadata from the local download task (falling back to the first
     * downloaded page as the cover for archive imports).
     */
    private suspend fun loadOfflineMeta(ref: ReaderGalleryRef) {
        val tasks = runCatching { downloadRepository.observeTasks().first() }.getOrNull().orEmpty()
        val task = tasks.firstOrNull { it.gid == ref.gid && it.token == ref.token }
            ?: tasks.firstOrNull { it.sourceGid == ref.gid }
            ?: return
        val cover = task.thumbUrl?.trim()?.takeIf { it.isNotEmpty() } ?: firstDonePagePath(task.id)
        galleryMeta = GalleryDetail(
            gid = ref.gid,
            token = ref.token,
            title = task.title,
            titleJpn = task.titleJpn,
            category = task.category,
            uploader = task.uploader,
            thumbUrl = cover,
            pageCount = task.pageCount,
        )
        if (task.title.isNotBlank()) {
            _uiState.update { state ->
                if (state.title.isBlank()) state.copy(title = task.title) else state
            }
        }
    }

    private suspend fun firstDonePagePath(taskId: Long): String? =
        when (val pages = downloadRepository.getPages(taskId)) {
            is AppResult.Success -> pages.value
                .filter { it.status == DownloadPageStatus.DONE && !it.filePath.isNullOrBlank() }
                .minByOrNull { it.pageIndex }
                ?.filePath
            is AppResult.Failure -> null
        }

    fun onViewportSizeChanged(width: Int, height: Int, widthDp: Int, heightDp: Int) {
        if (width <= 0 || height <= 0 || widthDp <= 0 || heightDp <= 0) return
        val nextPx = width to height
        val nextDp = widthDp to heightDp
        if (viewportPx == nextPx && viewportDp == nextDp) return
        viewportPx = nextPx
        viewportDp = nextDp
        updateLayout(reload = true)
    }

    /**
     * Loads a non-current page into [ReaderUiState.neighborPageStates] so the pager can render
     * the previous/next page while swiping (edge to edge, like the classic pager).
     */
    fun requestNeighborPage(index: Int) {
        val state = _uiState.value
        if (index == state.currentIndex) return
        if (state.spreadEnabled && index == state.secondaryPageIndex) return
        val page = state.readyPages?.firstOrNull { it.index == index } ?: return
        val target = targetSize ?: return
        val ref = galleryRef ?: return
        val existing = state.neighborPageStates[index]
        if (existing is ReaderPageUiState.Ready || existing is ReaderPageUiState.Error) return
        if (neighborLoads[index]?.isActive == true) return
        val generation = loadGeneration
        val gid = state.gid
        neighborLoads[index] = viewModelScope.launch {
            val result = try {
                pageLoader.loadPage(ref, page, target)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                PageLoadResult.Failure(AppError.Decode(error.message))
            }
            if (generation != loadGeneration ||
                targetSize != target ||
                _uiState.value.gid != gid
            ) {
                return@launch
            }
            val loaded = when (result) {
                is PageLoadResult.Success ->
                    result.loaded.page.image.toReaderPageUiState(result.loaded.origin)
                is PageLoadResult.Failure ->
                    if (result.error == AppError.Cancelled) {
                        return@launch
                    } else {
                        ReaderPageUiState.Error(result.error)
                    }
            }
            _uiState.update { current ->
                current.copy(
                    neighborPageStates = current.neighborPageStates + (index to loaded),
                )
            }
        }
    }

    private fun clearNeighborPages() {
        neighborLoads.values.forEach { it.cancel() }
        neighborLoads.clear()
        if (_uiState.value.neighborPageStates.isNotEmpty()) {
            _uiState.update { it.copy(neighborPageStates = emptyMap()) }
        }
    }

    private fun shouldUseSpread(reading: ReadingSettings): Boolean {
        val dp = viewportDp ?: return false
        return !spreadFallback &&
            reading.pageTurningMode == PageTurningMode.DOUBLE_PAGE &&
            ReaderSpreadPlanner.isSpreadViewport(dp.first, dp.second)
    }

    private fun thumbsStripFits(): Boolean =
        viewportDp?.let { ReaderSpreadLayout.showsThumbStrip(it.second) } == true

    private fun computeTargetSize(spread: Boolean, reading: ReadingSettings): PageTargetSize? {
        val px = viewportPx ?: return null
        return if (spread) {
            val dp = viewportDp ?: return null
            ReaderSpreadLayout.pageTargetSize(px.first, px.second, dp.first, dp.second, reading.scaleMode)
        } else {
            ReaderDisplayPolicy.targetSize(px.first, px.second, reading.scaleMode)
        }
    }

    private fun secondaryIndexFor(spreadStart: Int, pageCount: Int): Int? =
        ReaderSpreadPlanner.spreadForPage(spreadStart, pageCount)?.pages?.getOrNull(1)

    /** Recomputes spread activation and decode target; reloads the current spread/page when the layout changes. */
    private fun updateLayout(reload: Boolean) {
        val state = _uiState.value
        val spread = shouldUseSpread(state.reading)
        val newTarget = computeTargetSize(spread, state.reading) ?: return
        val pages = state.readyPages
        val pageCount = pages?.size ?: 0
        val alignedIndex = if (spread && pageCount > 0) {
            ReaderSpreadPlanner.spreadStartForPage(state.currentIndex, pageCount)
        } else {
            state.currentIndex
        }
        val indexChanged = alignedIndex != state.currentIndex
        val thumbsVisible = thumbsStripFits()
        val targetChanged = newTarget != targetSize
        val layoutChanged = spread != state.spreadEnabled ||
            targetChanged ||
            indexChanged ||
            thumbsVisible != state.spreadThumbsVisible
        if (targetChanged || spread != state.spreadEnabled) {
            clearNeighborPages()
        }
        targetSize = newTarget
        if (!layoutChanged) {
            if (pages != null && state.pageState is ReaderPageUiState.Loading && pageJob?.isActive != true) {
                loadCurrentPage()
            }
            return
        }
        val secondaryIndex = if (spread && pageCount > 0) {
            secondaryIndexFor(alignedIndex, pageCount)
        } else {
            null
        }
        val pagesReady = pages != null
        if (indexChanged && pages != null) savedStateHandle[savedKey(state.gid)] = alignedIndex
        stopVisibleAnimations()
        _uiState.update { current ->
            current.copy(
                spreadEnabled = spread,
                spreadThumbsVisible = thumbsVisible,
                currentIndex = alignedIndex,
                secondaryPageIndex = secondaryIndex,
                secondaryPageState = if (spread && secondaryIndex != null) ReaderPageUiState.Loading else null,
                pageState = if (pagesReady) ReaderPageUiState.Loading else current.pageState,
                animationPaused = false,
            )
        }
        if (pages != null) {
            if (indexChanged) recordProgress()
            if (reload) loadCurrentPage()
        }
    }

    private fun loadCurrentPage() {
        val state = _uiState.value
        val pages = state.readyPages ?: return
        val primary = pages.firstOrNull { it.index == state.currentIndex } ?: return
        val target = targetSize
        if (target == null) {
            _uiState.update {
                it.copy(
                    pageState = ReaderPageUiState.Loading,
                    secondaryPageState = if (it.secondaryPageIndex != null) ReaderPageUiState.Loading else null,
                )
            }
            return
        }
        val ref = galleryRef ?: return
        pageJob?.cancel()
        val generation = loadGeneration
        val primaryIndex = state.currentIndex
        val spreadAtStart = state.spreadEnabled
        val secondaryIndex = if (spreadAtStart) state.secondaryPageIndex else null
        val secondary = secondaryIndex?.let { index -> pages.firstOrNull { it.index == index } }
        stopVisibleAnimations()
        _uiState.update {
            it.copy(
                pageState = ReaderPageUiState.Loading,
                secondaryPageState = if (secondaryIndex != null) ReaderPageUiState.Loading else null,
            )
        }
        pageJob = viewModelScope.launch {
            coroutineScope {
                launch {
                    loadPageResult(ref, primary, target, generation, primaryIndex, spreadAtStart, secondary = false)
                }
                if (secondary != null) {
                    launch {
                        loadPageResult(ref, secondary, target, generation, primaryIndex, spreadAtStart, secondary = true)
                    }
                }
            }
            val current = _uiState.value
            if (generation == loadGeneration &&
                current.currentIndex == primaryIndex &&
                current.spreadEnabled == spreadAtStart &&
                targetSize == target &&
                current.pageState is ReaderPageUiState.Ready
            ) {
                startPrefetchIfEnabled()
            }
        }
    }

    private suspend fun loadPageResult(
        ref: ReaderGalleryRef,
        page: ReaderPage,
        target: PageTargetSize,
        generation: Int,
        primaryIndex: Int,
        spreadAtStart: Boolean,
        secondary: Boolean,
    ) {
        val result = try {
            pageLoader.loadPage(ref, page, target)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            PageLoadResult.Failure(AppError.Decode(error.message))
        }
        val current = _uiState.value
        if (generation != loadGeneration ||
            current.currentIndex != primaryIndex ||
            current.spreadEnabled != spreadAtStart ||
            targetSize != target ||
            (secondary && current.secondaryPageIndex != page.index)
        ) {
            return
        }
        when (result) {
            is PageLoadResult.Success -> {
                val loaded = result.loaded
                val ready = loaded.page.image.toReaderPageUiState(loaded.origin)
                _uiState.update { state ->
                    if (secondary) state.copy(secondaryPageState = ready) else state.copy(pageState = ready)
                }
            }
            is PageLoadResult.Failure -> if (result.error != AppError.Cancelled) {
                _uiState.update { state ->
                    if (secondary) {
                        state.copy(secondaryPageState = ReaderPageUiState.Error(result.error))
                    } else {
                        state.copy(pageState = ReaderPageUiState.Error(result.error))
                    }
                }
            }
        }
    }

    private fun ReaderPageContent<Bitmap, Drawable>.toReaderPageUiState(origin: PageLoadOrigin): ReaderPageUiState =
        when (this) {
            is ReaderPageContent.Static -> ReaderPageUiState.Ready(
                bitmap = page.image,
                width = width,
                height = height,
                origin = origin,
            )
            is ReaderPageContent.Animated -> ReaderPageUiState.Ready(
                bitmap = poster.image,
                width = width,
                height = height,
                origin = origin,
                animation = animation,
                firstFrameOnly = firstFrameOnly,
            )
        }

    /** Stops the animations of the pages currently on screen (page turn, background, exit). */
    private fun stopVisibleAnimations() {
        val state = _uiState.value
        (state.pageState as? ReaderPageUiState.Ready)?.animation?.stop()
        (state.secondaryPageState as? ReaderPageUiState.Ready)?.animation?.stop()
    }

    /**
     * Decodes the thumbnails currently visible in the HUD strip on demand. Works in both
     * single-page and spread layouts while the strip and HUD are visible in the foreground;
     * already-decoded pages stay in the budgeted [thumbnailCache].
     */
    private suspend fun loadVisibleThumbnails(signal: ThumbnailSignal) {
        if (!signal.ready || !signal.stripVisible || !signal.hudVisible || !signal.foreground) {
            return
        }
        if (signal.gid <= 0L) return
        val pages = _uiState.value.readyPages ?: return
        val ref = galleryRef ?: return
        val visible = visibleThumbnailPageIndices(
            spread = signal.spread,
            currentIndex = signal.currentIndex,
            currentSpread = signal.currentSpread,
            spreadCount = signal.spreadCount,
            pageCount = signal.pageCount,
            viewportWidthDp = signal.viewportWidthDp,
        )
        for (index in visible) {
            if (thumbnailCache.containsKey(index)) continue
            val page = pages.firstOrNull { it.index == index } ?: continue
            val result = try {
                thumbnailLoader.loadThumbnail(ref, page, ReaderThumbnailPolicy.DECODE_TARGET)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                AppResult.Failure(AppError.Decode("thumbnail_failed"))
            }
            if (_uiState.value.gid != signal.gid) return
            if (result is AppResult.Success) {
                storeThumbnail(index, result.value)
            }
        }
    }

    private fun visibleThumbnailPageIndices(
        spread: Boolean,
        currentIndex: Int,
        currentSpread: Int,
        spreadCount: Int,
        pageCount: Int,
        viewportWidthDp: Int,
    ): List<Int> {
        if (pageCount <= 0) return emptyList()
        val capacity = if (viewportWidthDp > 0) {
            ReaderThumbnailPolicy.visibleItemCount(viewportWidthDp, spread)
        } else {
            ReaderThumbnailPolicy.MAX_VISIBLE_SPREADS
        }
        return if (spread) {
            ReaderThumbnailPolicy.visibleSpreadPageIndices(
                currentSpread = currentSpread,
                spreadCount = spreadCount,
                pageCount = pageCount,
                maxVisible = capacity,
            )
        } else {
            ReaderThumbnailPolicy.visiblePageIndices(
                currentIndex = currentIndex,
                pageCount = pageCount,
                maxVisible = capacity,
            ).toList()
        }
    }

    private fun storeThumbnail(index: Int, decoded: DecodedPage<Bitmap>) {
        thumbnailCache.remove(index)?.let { thumbnailBytes -= it.byteSize }
        thumbnailCache[index] = decoded
        thumbnailBytes += decoded.byteSize
        val state = _uiState.value
        val visible = visibleThumbnailPageIndices(
            spread = state.spreadEnabled,
            currentIndex = state.currentIndex,
            currentSpread = state.currentSpreadIndex,
            spreadCount = state.spreadCount,
            pageCount = state.pageCount,
            viewportWidthDp = viewportDp?.first ?: 0,
        ).toSet()
        val evicted = ReaderThumbnailPolicy.evictOrder(
            keysInLruOrder = thumbnailCache.keys.toList(),
            visible = visible,
            totalBytes = thumbnailBytes,
            entryCount = thumbnailCache.size,
            bytesOf = { key -> thumbnailCache[key]?.byteSize ?: 0L },
        )
        evicted.forEach { key -> thumbnailCache.remove(key)?.let { thumbnailBytes -= it.byteSize } }
        _uiState.update { current -> current.copy(thumbnails = thumbnailCache.mapValues { it.value.image }) }
    }

    private fun clearThumbnails() {
        if (thumbnailCache.isEmpty() && thumbnailBytes == 0L && _uiState.value.thumbnails.isEmpty()) return
        thumbnailCache.clear()
        thumbnailBytes = 0L
        _uiState.update { it.copy(thumbnails = emptyMap()) }
    }

    private fun startPrefetchIfEnabled() {
        val state = _uiState.value
        if (!state.reading.preloadNextPage) {
            pageLoader.cancelPrefetch()
            return
        }
        if (!active) return
        val pages = state.readyPages ?: return
        val target = targetSize ?: return
        val ref = galleryRef ?: return
        pageLoader.prefetchNeighbors(
            gallery = ref,
            pages = pages,
            currentIndex = state.currentIndex,
            target = target,
            spread = if (state.spreadEnabled) PageSpread.DOUBLE else PageSpread.SINGLE,
            scope = viewModelScope,
        )
    }

    fun retryList() {
        val ref = galleryRef ?: return
        val restore = savedStateHandle.get<Int>(savedKey(ref.gid)) ?: entryStartIndex
        loadPageList(ref, restore)
    }

    fun retryPage() {
        if (_uiState.value.pagesState is ReaderPagesState.Ready) loadCurrentPage()
    }

    fun goToPage(index: Int) {
        val state = _uiState.value
        val pages = state.readyPages ?: return
        val clamped = index.coerceIn(0, pages.lastIndex)
        val target = if (state.spreadEnabled) {
            ReaderSpreadPlanner.spreadStartForPage(clamped, pages.size)
        } else {
            clamped
        }
        if (target == state.currentIndex) return
        pageJob?.cancel()
        savedStateHandle[savedKey(state.gid)] = target
        val secondaryIndex = if (state.spreadEnabled) secondaryIndexFor(target, pages.size) else null
        val seededNeighbors = state.neighborPageStates.toMutableMap()
        (state.pageState as? ReaderPageUiState.Ready)?.let { seededNeighbors[state.currentIndex] = it }
        state.secondaryPageIndex?.let { oldSecondary ->
            (state.secondaryPageState as? ReaderPageUiState.Ready)?.let { seededNeighbors[oldSecondary] = it }
        }
        val neighborRange = if (state.spreadEnabled) {
            (target - 3)..(target + 3)
        } else {
            (target - 1)..(target + 1)
        }
        val retainedNeighbors = seededNeighbors.filterKeys { key -> key in neighborRange }
        stopVisibleAnimations()
        _uiState.update {
            it.copy(
                currentIndex = target,
                secondaryPageIndex = secondaryIndex,
                secondaryPageState = if (secondaryIndex != null) ReaderPageUiState.Loading else null,
                pageState = ReaderPageUiState.Loading,
                overlay = null,
                notice = null,
                animationPaused = false,
                neighborPageStates = retainedNeighbors,
            )
        }
        recordProgress()
        loadCurrentPage()
    }

    fun nextPage() {
        val state = _uiState.value
        val pages = state.readyPages ?: return
        if (state.spreadEnabled) {
            val next = ReaderSpreadPlanner.nextSpreadStart(state.currentIndex, pages.size) ?: return
            goToPage(next)
        } else {
            if (state.currentIndex >= pages.lastIndex) return
            goToPage(state.currentIndex + 1)
        }
    }

    fun previousPage() {
        val state = _uiState.value
        val pages = state.readyPages ?: return
        if (state.spreadEnabled) {
            val previous = ReaderSpreadPlanner.previousSpreadStart(state.currentIndex, pages.size) ?: return
            goToPage(previous)
        } else {
            if (state.currentIndex <= 0) return
            goToPage(state.currentIndex - 1)
        }
    }

    fun confirmJump(pageNumber: Int) {
        val pages = _uiState.value.readyPages ?: return
        val clamped = pageNumber.coerceIn(1, pages.size)
        _uiState.update { it.copy(overlay = null) }
        goToPage(clamped - 1)
    }

    fun onTapZone(zone: ReaderTapZone) {
        val state = _uiState.value
        if (state.overlay != null || state.guideVisible) return
        when (ReaderGestures.tapAction(zone, state.reading.direction)) {
            ReaderTapAction.TOGGLE_HUD -> toggleHud()
            ReaderTapAction.NEXT -> nextPage()
            ReaderTapAction.PREVIOUS -> previousPage()
        }
    }

    fun showHud() {
        if (active && _uiState.value.hasPages) _uiState.update { it.copy(hudVisible = true) }
    }

    fun hideHud() {
        if (_uiState.value.overlay == null && !_uiState.value.guideVisible) {
            _uiState.update { it.copy(hudVisible = false) }
        }
    }

    fun toggleHud() {
        _uiState.update { it.copy(hudVisible = !it.hudVisible) }
    }

    fun openSettings() {
        if (!_uiState.value.hasPages) return
        _uiState.update { it.copy(overlay = ReaderOverlay.SETTINGS, hudVisible = true) }
    }

    fun openJump() {
        if (!_uiState.value.hasPages) return
        _uiState.update { it.copy(overlay = ReaderOverlay.JUMP, hudVisible = true) }
    }

    fun openBrightness() {
        if (!_uiState.value.hasPages) return
        _uiState.update { it.copy(overlay = ReaderOverlay.BRIGHTNESS, hudVisible = true) }
    }

    fun openPageMenu() {
        if (!_uiState.value.hasPages) return
        _uiState.update { it.copy(overlay = ReaderOverlay.PAGE_MENU, hudVisible = true) }
    }

    fun dismissOverlay() {
        _uiState.update { state ->
            state.copy(
                overlay = null,
                bookmarkDraft = if (state.overlay == ReaderOverlay.BOOKMARK_EDITOR) null else state.bookmarkDraft,
            )
        }
    }

    fun dismissGuide() {
        guideDismissedThisSession = true
        guideSeen = true
        _uiState.update { it.copy(guideVisible = false) }
        viewModelScope.launch {
            try {
                settingsRepository.updateOnboarding { it.copy(readerGuideSeen = true) }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // Guide stays dismissed for this session even if persistence fails.
            }
        }
    }

    /** Re-opens the gesture guide from the settings sheet; does not change the persisted flag. */
    fun showGuide() {
        if (!_uiState.value.hasPages) return
        _uiState.update { it.copy(overlay = null, guideVisible = true, hudVisible = true) }
    }

    fun toggleBookmark() {
        val state = _uiState.value
        if (state.gid <= 0 || state.bookmarkBusy || !state.hasPages) return
        val page = state.currentPageNumber
        if (page <= 0) return
        val removing = state.currentBookmark != null
        _uiState.update { it.copy(bookmarkBusy = true, notice = null) }
        viewModelScope.launch {
            val created = if (removing) {
                null
            } else {
                val now = clock.nowEpochMillis()
                bookmarkForPage(
                    state = state,
                    page = page,
                    color = BookmarkColor.Default,
                    note = null,
                    createdAt = now,
                    updatedAt = now,
                )
            }
            val result: AppResult<*> = if (created != null) {
                bookmarksRepository.save(created)
            } else {
                bookmarksRepository.remove(state.gid, page)
            }
            if (_uiState.value.gid != state.gid) return@launch
            when (result) {
                is AppResult.Success -> _uiState.update { current ->
                    val bookmarks = current.bookmarks
                        .filterNot { it.page == page }
                        .let { rest -> if (created != null) rest + created else rest }
                        .sortedBy { it.page }
                    current.copy(
                        bookmarkBusy = false,
                        bookmarks = bookmarks,
                        notice = if (removing) ReaderNotice.BookmarkRemoved else ReaderNotice.Bookmarked,
                    )
                }
                is AppResult.Failure -> _uiState.update {
                    it.copy(
                        bookmarkBusy = false,
                        notice = ReaderNotice.ActionFailed(result.error),
                    )
                }
            }
        }
    }

    fun openBookmarkEditor() {
        val state = _uiState.value
        if (state.gid <= 0 || state.bookmarkBusy || !state.hasPages) return
        val page = state.currentPageNumber
        val existing = state.currentBookmark
        val draft = if (existing != null) {
            ReaderBookmarkDraft(
                page = existing.page,
                color = existing.color,
                note = existing.note.orEmpty(),
                isNew = false,
            )
        } else {
            ReaderBookmarkDraft(
                page = page,
                color = BookmarkColor.Default,
                note = "",
                isNew = true,
            )
        }
        _uiState.update {
            it.copy(
                overlay = ReaderOverlay.BOOKMARK_EDITOR,
                bookmarkDraft = draft,
                notice = null,
            )
        }
    }

    fun updateBookmarkDraftColor(color: BookmarkColor) {
        _uiState.update { state ->
            val draft = state.bookmarkDraft ?: return@update state
            state.copy(bookmarkDraft = draft.copy(color = color, error = null))
        }
    }

    fun updateBookmarkDraftNote(note: String) {
        _uiState.update { state ->
            val draft = state.bookmarkDraft ?: return@update state
            state.copy(
                bookmarkDraft = draft.copy(
                    note = note.take(BookmarkRules.MAX_NOTE_LENGTH),
                    error = null,
                ),
            )
        }
    }

    fun saveBookmarkDraft() {
        val state = _uiState.value
        val draft = state.bookmarkDraft ?: return
        if (state.gid <= 0 || draft.saving) return
        _uiState.update { it.copy(bookmarkDraft = draft.copy(saving = true, error = null)) }
        viewModelScope.launch {
            val now = clock.nowEpochMillis()
            val existing = state.bookmarks.firstOrNull { it.page == draft.page }
            val bookmark = bookmarkForPage(
                state = state,
                page = draft.page,
                color = draft.color,
                note = BookmarkRules.normalizeNote(draft.note),
                createdAt = existing?.createdAt ?: now,
                updatedAt = now,
                existing = existing,
            )
            when (val result = bookmarksRepository.save(bookmark)) {
                is AppResult.Success -> {
                    if (_uiState.value.gid != state.gid) return@launch
                    _uiState.update { current ->
                        current.copy(
                            overlay = if (current.overlay == ReaderOverlay.BOOKMARK_EDITOR) null else current.overlay,
                            bookmarkDraft = null,
                            bookmarks = (current.bookmarks.filterNot { it.page == bookmark.page } + bookmark)
                                .sortedBy { it.page },
                            notice = if (existing == null) ReaderNotice.Bookmarked else ReaderNotice.BookmarkUpdated,
                        )
                    }
                }
                is AppResult.Failure -> {
                    if (_uiState.value.gid != state.gid) return@launch
                    _uiState.update { current ->
                        val currentDraft = current.bookmarkDraft ?: return@update current
                        current.copy(bookmarkDraft = currentDraft.copy(saving = false, error = result.error))
                    }
                }
            }
        }
    }

    private fun bookmarkForPage(
        state: ReaderUiState,
        page: Int,
        color: BookmarkColor,
        note: String?,
        createdAt: Long,
        updatedAt: Long,
        existing: Bookmark? = null,
    ): Bookmark {
        val meta = galleryMeta
        return Bookmark(
            gid = state.gid,
            token = existing?.token ?: state.token,
            title = existing?.title ?: meta?.title ?: state.title.takeIf { it.isNotBlank() },
            titleJpn = existing?.titleJpn ?: meta?.titleJpn,
            category = existing?.category ?: meta?.category ?: GalleryCategory.UNKNOWN,
            uploader = existing?.uploader ?: meta?.uploader,
            postedAt = existing?.postedAt ?: meta?.postedAt,
            thumbUrl = existing?.thumbUrl ?: meta?.thumbUrl,
            rating = existing?.rating ?: meta?.rating,
            language = existing?.language ?: meta?.language,
            page = page,
            color = color,
            note = note,
            createdAt = createdAt,
            updatedAt = updatedAt,
        )
    }

    fun dismissNotice() {
        _uiState.update { it.copy(notice = null) }
    }

    /** Pauses or resumes the current animated page(s); reset automatically on page change. */
    fun toggleAnimation() {
        if (!_uiState.value.hasPlayableAnimation) return
        _uiState.update { it.copy(animationPaused = !it.animationPaused) }
    }

    fun setPageTurningMode(mode: PageTurningMode) = updateReading { it.copy(pageTurningMode = mode) }

    fun setScaleMode(mode: PageScaleMode) = updateReading { it.copy(scaleMode = mode) }

    fun setDirection(direction: ReadingDirection) = updateReading { it.copy(direction = direction) }

    fun setBrightness(percent: Int) =
        updateReading { it.copy(brightnessPercent = percent.coerceIn(0, 100)) }

    fun setKeepScreenOn(enabled: Boolean) = updateReading { it.copy(keepScreenOn = enabled) }

    fun setShowStatusBar(enabled: Boolean) = updateReading { it.copy(showStatusBar = enabled) }

    fun setVolumeKeysTurnPage(enabled: Boolean) = updateReading { it.copy(volumeKeysTurnPage = enabled) }

    fun setPreloadNextPage(enabled: Boolean) = updateReading { it.copy(preloadNextPage = enabled) }

    fun setCacheLimitMb(limitMb: Int) = updateReading {
        it.copy(cacheLimitMb = limitMb.coerceIn(ReadingSettings.CACHE_LIMIT_RANGE))
    }

    fun setAutoTurnEnabled(enabled: Boolean) = updateReading { it.copy(autoTurnEnabled = enabled) }

    fun setAutoTurnIntervalSeconds(seconds: Int) = updateReading {
        it.copy(autoTurnIntervalSeconds = seconds.coerceIn(ReadingSettings.AUTO_TURN_INTERVAL_RANGE))
    }

    /** Pauses or resumes auto page turn from the HUD toggle. */
    fun toggleAutoTurn() {
        val state = _uiState.value
        if (!state.reading.autoTurnEnabled || !state.hasPages) return
        _uiState.update { it.copy(autoTurnPaused = !it.autoTurnPaused) }
    }

    fun saveOriginal() = requestExport(ReaderExportAction.SAVE_ORIGINAL)

    fun shareOriginal() = requestExport(ReaderExportAction.SHARE_ORIGINAL)

    private fun requestExport(action: ReaderExportAction) {
        val state = _uiState.value
        if (state.exportBusy || state.gid <= 0) return
        val pages = state.readyPages ?: return
        val page = pages.firstOrNull { it.index == state.currentIndex } ?: return
        val ref = galleryRef ?: return
        _uiState.update { it.copy(exportBusy = true, overlay = null, notice = null) }
        viewModelScope.launch {
            val result = try {
                originalImageLoader.loadOriginal(ref, page)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                AppResult.Failure(AppError.Storage(error.message ?: "original_image_failed"))
            }
            val current = _uiState.value
            if (!active || current.gid != state.gid) return@launch
            when (result) {
                is AppResult.Failure -> _uiState.update {
                    it.copy(exportBusy = false, notice = ReaderNotice.ActionFailed(result.error))
                }
                is AppResult.Success -> {
                    val image = result.value
                    val request = ReaderExportRequest(
                        action = action,
                        pageNumber = page.pageNumber,
                        bytes = image.bytes,
                        mimeType = image.mimeType,
                        fileName = originalFileName(state.gid, page.pageNumber, image.mimeType),
                        fellBackToStandard = !image.isOriginal,
                        fallbackError = image.originalError,
                    )
                    activeExport = request
                    _uiState.update { it.copy(exportRequest = request) }
                }
            }
        }
    }

    /** Called by the route once it has taken ownership of [ReaderUiState.exportRequest]. */
    fun clearExportRequest() {
        _uiState.update { it.copy(exportRequest = null) }
    }

    fun onExportResult(outcome: ReaderExportOutcome) {
        val request = activeExport ?: return
        activeExport = null
        val notice: ReaderNotice? = when (outcome) {
            is ReaderExportOutcome.Saved -> ReaderNotice.Saved(
                viaPicker = outcome.viaPicker,
                fellBack = request.fellBackToStandard,
                fallbackError = request.fallbackError,
            )
            ReaderExportOutcome.Shared -> ReaderNotice.Shared(
                fellBack = request.fellBackToStandard,
                fallbackError = request.fallbackError,
            )
            ReaderExportOutcome.Cancelled -> null
            is ReaderExportOutcome.Failed -> ReaderNotice.ActionFailed(outcome.error)
        }
        _uiState.update { it.copy(exportBusy = false, notice = notice) }
    }

    /** Cancels in-flight loads/prefetch when the reader leaves the foreground. */
    fun onAppBackgrounded() {
        _uiState.update { it.copy(foreground = false) }
        stopVisibleAnimations()
        pageLoader.cancelPrefetch()
        pageJob?.cancel()
        pageJob = null
    }

    /** Resumes a cancelled page load or restarts prefetch when the reader returns to foreground. */
    fun onAppForegrounded() {
        if (!active) return
        _uiState.update { it.copy(foreground = true) }
        val state = _uiState.value
        if (state.pagesState !is ReaderPagesState.Ready) return
        val loading = state.pageState is ReaderPageUiState.Loading ||
            (state.spreadEnabled && state.secondaryPageState is ReaderPageUiState.Loading)
        if (loading) {
            loadCurrentPage()
        } else {
            startPrefetchIfEnabled()
        }
    }

    private fun originalFileName(gid: Long, pageNumber: Int, mimeType: String): String =
        "emaki_${gid}_${pageNumber}.${PageImageMime.extensionFor(mimeType)}"

    /** Process-local performance fallback: forces single-page rendering even on an Expanded double-page viewport. */
    fun setSpreadFallback(enabled: Boolean) {
        if (spreadFallback == enabled) return
        spreadFallback = enabled
        _uiState.update { it.copy(spreadFallback = enabled) }
        updateLayout(reload = true)
    }

    private fun updateReading(transform: (ReadingSettings) -> ReadingSettings) {
        viewModelScope.launch {
            try {
                settingsRepository.updateReading(transform)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // Keep the previous settings when persistence fails; the repository flow stays authoritative.
            }
        }
    }

    private fun recordProgress() {
        val state = _uiState.value
        val pages = state.readyPages ?: return
        if (state.gid <= 0) return
        val meta = galleryMeta
        val progress = ReadingProgress(
            gid = state.gid,
            token = state.token,
            title = meta?.title ?: state.title.takeIf { it.isNotBlank() },
            titleJpn = meta?.titleJpn,
            category = meta?.category ?: GalleryCategory.UNKNOWN,
            uploader = meta?.uploader,
            postedAt = meta?.postedAt,
            thumbUrl = meta?.thumbUrl,
            rating = meta?.rating,
            language = meta?.language,
            readPage = state.currentIndex + 1,
            totalPages = pages.size,
        )
        viewModelScope.launch { progressRecorder.record(progress) }
    }

    fun flushProgress() {
        viewModelScope.launch { progressRecorder.flush() }
    }

    /** Returns true when volume keys belong to the reader and must not change system volume. */
    fun shouldConsumeVolumeKey(keyCode: Int): Boolean {
        val state = _uiState.value
        if (keyCode != KeyEvent.KEYCODE_VOLUME_DOWN && keyCode != KeyEvent.KEYCODE_VOLUME_UP) return false
        return active && state.reading.volumeKeysTurnPage && state.hasPages
    }

    /** Returns true when the volume key was consumed as a reader page turn. */
    fun handleVolumeKey(keyCode: Int): Boolean {
        if (!shouldConsumeVolumeKey(keyCode)) return false
        return when (keyCode) {
            KeyEvent.KEYCODE_VOLUME_DOWN -> {
                nextPage()
                true
            }
            KeyEvent.KEYCODE_VOLUME_UP -> {
                previousPage()
                true
            }
            else -> false
        }
    }

    fun exit() {
        active = false
        activeExport = null
        stopVisibleAnimations()
        pageLoader.cancelPrefetch()
        pageJob?.cancel()
        pageJob = null
        clearNeighborPages()
        clearThumbnails()
        flushProgress()
        _uiState.update {
            it.copy(
                overlay = null,
                hudVisible = true,
                exportBusy = false,
                exportRequest = null,
                foreground = false,
                animationPaused = false,
                autoTurnPaused = false,
                neighborPageStates = emptyMap(),
            )
        }
    }

    override fun onCleared() {
        listJob?.cancel()
        pageJob?.cancel()
        metaJob?.cancel()
        clearNeighborPages()
        pageLoader.cancelPrefetch()
        stopVisibleAnimations()
        pageLoader.clearMemory()
        thumbnailCache.clear()
        thumbnailBytes = 0L
        super.onCleared()
    }

    private fun savedKey(gid: Long): String = "reader_page_$gid"

    private companion object {
        const val BYTES_PER_MB = 1024L * 1024L
        const val KEY_READER_REQUEST_ID = "reader_request_id"
    }
}
