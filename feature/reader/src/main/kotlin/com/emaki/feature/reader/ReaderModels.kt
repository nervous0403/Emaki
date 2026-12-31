package com.emaki.feature.reader

import android.graphics.Bitmap
import android.graphics.drawable.Drawable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import com.emaki.core.common.result.AppError
import com.emaki.domain.library.Bookmark
import com.emaki.domain.library.BookmarkColor
import com.emaki.domain.reader.AnimatedPageHandle
import com.emaki.domain.reader.PageLoadOrigin
import com.emaki.domain.reader.PageTargetSize
import com.emaki.domain.reader.ReaderOfflineInfo
import com.emaki.domain.reader.ReaderPage
import com.emaki.domain.settings.PageScaleMode
import com.emaki.domain.settings.PageTurningMode
import com.emaki.domain.settings.ReadingDirection
import com.emaki.domain.settings.ReadingSettings
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

enum class ReaderAxis { HORIZONTAL, VERTICAL }

enum class ReaderTapZone { LEFT, CENTER, RIGHT }

enum class ReaderTapAction { PREVIOUS, NEXT, TOGGLE_HUD }

/** Pure tap-zone arbitration shared by the reader ViewModel and Compose gesture layer. */
object ReaderGestures {
    const val EDGE_ZONE_FRACTION = 0.3f

    fun tapZone(x: Float, width: Float): ReaderTapZone {
        if (width <= 0f) return ReaderTapZone.CENTER
        val fraction = (x / width).coerceIn(0f, 1f)
        return when {
            fraction < EDGE_ZONE_FRACTION -> ReaderTapZone.LEFT
            fraction > 1f - EDGE_ZONE_FRACTION -> ReaderTapZone.RIGHT
            else -> ReaderTapZone.CENTER
        }
    }

    /**
     * In right-to-left reading the left side advances to the next page; left-to-right flips the
     * mapping. The center third always toggles the HUD.
     */
    fun tapAction(zone: ReaderTapZone, direction: ReadingDirection): ReaderTapAction = when (zone) {
        ReaderTapZone.CENTER -> ReaderTapAction.TOGGLE_HUD
        ReaderTapZone.LEFT -> if (direction == ReadingDirection.RIGHT_TO_LEFT) {
            ReaderTapAction.NEXT
        } else {
            ReaderTapAction.PREVIOUS
        }
        ReaderTapZone.RIGHT -> if (direction == ReadingDirection.RIGHT_TO_LEFT) {
            ReaderTapAction.PREVIOUS
        } else {
            ReaderTapAction.NEXT
        }
    }

    /** Phone reader renders double-page mode as single-page horizontal paging (E5-03 adds spreads). */
    fun axis(mode: PageTurningMode): ReaderAxis = when (mode) {
        PageTurningMode.VERTICAL -> ReaderAxis.VERTICAL
        PageTurningMode.HORIZONTAL, PageTurningMode.DOUBLE_PAGE -> ReaderAxis.HORIZONTAL
    }

    fun isVertical(mode: PageTurningMode): Boolean = axis(mode) == ReaderAxis.VERTICAL
}

/** One reader spread: the single cover (page 1), a pair, or a single trailing page. */
data class ReaderSpread(
    val pages: List<Int>,
) {
    init {
        require(pages.isNotEmpty() && pages.size <= 2) { "spread must contain 1 or 2 pages" }
        require(pages == pages.sorted() && pages.distinct() == pages) { "spread pages must be ascending and unique" }
    }

    val isPair: Boolean get() = pages.size == 2

    val startIndex: Int get() = pages.first()

    val endIndex: Int get() = pages.last()

    val startPageNumber: Int get() = startIndex + 1

    val endPageNumber: Int get() = endIndex + 1

    fun contains(pageIndex: Int): Boolean = pageIndex == startIndex || pageIndex == endIndex

    /** Page indices in left-to-right display order (RTL puts the spread's first page on the right). */
    fun displayOrder(direction: ReadingDirection): List<Int> =
        if (direction == ReadingDirection.RIGHT_TO_LEFT) pages.reversed() else pages
}

/**
 * Folio spread pairing: the first page is a single cover, remaining pages pair up (2–3, 4–5, …)
 * and an odd page count leaves the last page single. All functions are pure and 0-based.
 */
object ReaderSpreadPlanner {
    /** Landscape viewports at least this wide (landscape phones and tablets) can show spreads. */
    const val MIN_SPREAD_WIDTH_DP = 600

    /** Spread layout requires a landscape viewport at least 600dp wide (landscape phone / tablet). */
    fun isSpreadViewport(widthDp: Int, heightDp: Int): Boolean =
        widthDp >= MIN_SPREAD_WIDTH_DP && widthDp > heightDp

    /** Cover spread plus one spread per pair = 1 + ceil((pageCount - 1) / 2) = 1 + pageCount / 2. */
    fun spreadCount(pageCount: Int): Int =
        if (pageCount <= 0) 0 else 1 + pageCount / 2

    fun spreadAt(spreadIndex: Int, pageCount: Int): ReaderSpread? {
        if (spreadIndex < 0 || spreadIndex >= spreadCount(pageCount)) return null
        if (spreadIndex == 0) return ReaderSpread(listOf(0))
        val first = 1 + (spreadIndex - 1) * 2
        if (first >= pageCount) return null
        val second = first + 1
        return ReaderSpread(if (second < pageCount) listOf(first, second) else listOf(first))
    }

    fun spreadIndexOfPage(pageIndex: Int, pageCount: Int): Int {
        if (pageCount <= 0) return 0
        val clamped = pageIndex.coerceIn(0, pageCount - 1)
        return if (clamped == 0) 0 else 1 + (clamped - 1) / 2
    }

    fun spreadForPage(pageIndex: Int, pageCount: Int): ReaderSpread? =
        spreadAt(spreadIndexOfPage(pageIndex, pageCount), pageCount)

    fun spreadStartForPage(pageIndex: Int, pageCount: Int): Int =
        spreadForPage(pageIndex, pageCount)?.startIndex ?: 0

    fun nextSpreadStart(currentIndex: Int, pageCount: Int): Int? =
        spreadAt(spreadIndexOfPage(currentIndex, pageCount) + 1, pageCount)?.startIndex

    fun previousSpreadStart(currentIndex: Int, pageCount: Int): Int? =
        spreadAt(spreadIndexOfPage(currentIndex, pageCount) - 1, pageCount)?.startIndex

    fun fractionForSpread(spreadIndex: Int, spreadCount: Int): Float =
        if (spreadCount <= 1) 0f else spreadIndex.coerceIn(0, spreadCount - 1).toFloat() / (spreadCount - 1)

    fun spreadForFraction(fraction: Float, spreadCount: Int): Int =
        if (spreadCount <= 1) {
            0
        } else {
            (fraction.coerceIn(0f, 1f) * (spreadCount - 1)).roundToInt().coerceIn(0, spreadCount - 1)
        }
}

data class ReaderSpreadSlot(
    val widthDp: Int,
    val heightDp: Int,
)

/**
 * Screen-relative spread geometry: pages carry no fixed frame, keep their own aspect ratio and
 * fill as much of the display as fits (two pages share one scale so they meet at the spine).
 */
object ReaderSpreadLayout {
    const val BOTTOM_BAR_MAX_WIDTH_DP = 640

    /** Short landscape windows (landscape phones) drop the thumb strip so the pages stay visible. */
    const val THUMB_STRIP_MIN_HEIGHT_DP = 480
    val FALLBACK_PAGE_SIZE: Size = Size(720f, 1080f)

    fun showsThumbStrip(viewportHeightDp: Int): Boolean = viewportHeightDp >= THUMB_STRIP_MIN_HEIGHT_DP

    /** Max display slot for one page of a pair: half the screen width, full screen height. */
    fun pageSlot(viewportWidthDp: Int, viewportHeightDp: Int): ReaderSpreadSlot {
        val width = viewportWidthDp.coerceAtLeast(1)
        val height = viewportHeightDp.coerceAtLeast(1)
        return ReaderSpreadSlot(widthDp = (width / 2).coerceAtLeast(1), heightDp = height)
    }

    /**
     * Base rectangles (in stage pixels) for one or two pages in display order. A null
     * [scaleMode] keeps the legacy contain-inside-viewport layout; otherwise fit-width,
     * fit-height and original scale the pages along the requested axis.
     */
    fun pageFrames(
        viewportWidth: Float,
        viewportHeight: Float,
        pageSizes: List<Size>,
        scaleMode: PageScaleMode? = null,
    ): List<Rect> {
        if (viewportWidth <= 0f || viewportHeight <= 0f || pageSizes.isEmpty()) return emptyList()
        if (pageSizes.size == 1) {
            val size = pageSizes.first()
            if (size.width <= 0f || size.height <= 0f) return emptyList()
            val scale = when (scaleMode) {
                null -> min(viewportWidth / size.width, viewportHeight / size.height)
                PageScaleMode.FIT_WIDTH -> viewportWidth / size.width
                PageScaleMode.FIT_HEIGHT -> viewportHeight / size.height
                PageScaleMode.ORIGINAL -> 1f
            }
            val width = size.width * scale
            val height = size.height * scale
            val left = (viewportWidth - width) / 2f
            val top = (viewportHeight - height) / 2f
            return listOf(Rect(left, top, left + width, top + height))
        }
        val validSizes = pageSizes.map { size ->
            if (size.width <= 0f || size.height <= 0f) FALLBACK_PAGE_SIZE else size
        }
        val totalWidth = validSizes.fold(0f) { acc, size -> acc + size.width }
        val maxHeight = validSizes.maxOf { it.height }
        if (totalWidth <= 0f || maxHeight <= 0f) return emptyList()
        val scale = when (scaleMode) {
            null -> min(viewportWidth / totalWidth, viewportHeight / maxHeight)
            PageScaleMode.FIT_WIDTH -> viewportWidth / totalWidth
            PageScaleMode.FIT_HEIGHT -> viewportHeight / maxHeight
            PageScaleMode.ORIGINAL -> 1f
        }
        val scaledWidths = validSizes.map { it.width * scale }
        var x = (viewportWidth - scaledWidths.sum()) / 2f
        return validSizes.mapIndexed { index, size ->
            val width = scaledWidths[index]
            val height = size.height * scale
            val top = (viewportHeight - height) / 2f
            val rect = Rect(x, top, x + width, top + height)
            x += width
            rect
        }
    }

    /** Decode target for one page of the spread, derived from the same screen-relative slot. */
    fun pageTargetSize(
        viewportWidthPx: Int,
        viewportHeightPx: Int,
        viewportWidthDp: Int,
        viewportHeightDp: Int,
        scaleMode: PageScaleMode,
    ): PageTargetSize {
        val slot = pageSlot(viewportWidthDp, viewportHeightDp)
        val densityX = viewportWidthPx.toFloat() / viewportWidthDp.coerceAtLeast(1)
        val densityY = viewportHeightPx.toFloat() / viewportHeightDp.coerceAtLeast(1)
        val widthPx = (slot.widthDp * densityX).roundToInt().coerceAtLeast(1)
        val heightPx = (slot.heightDp * densityY).roundToInt().coerceAtLeast(1)
        return ReaderDisplayPolicy.targetSize(widthPx, heightPx, scaleMode)
    }
}

object ReaderDisplayPolicy {
    /** Tallest/widest aspect decoded for fit-width/fit-height so pages are not shrunk by the other axis. */
    const val TARGET_FACTOR = 4
    const val ORIGINAL_TARGET_SIDE = 100_000
    const val MAX_DIM_ALPHA = 0.8f


    fun targetSize(viewportWidthPx: Int, viewportHeightPx: Int, scaleMode: PageScaleMode): PageTargetSize {
        val width = viewportWidthPx.coerceAtLeast(1)
        val height = viewportHeightPx.coerceAtLeast(1)
        return when (scaleMode) {
            PageScaleMode.FIT_WIDTH -> PageTargetSize(
                width = width,
                height = maxOf(height, width * TARGET_FACTOR),
            )
            PageScaleMode.FIT_HEIGHT -> PageTargetSize(
                width = maxOf(width, height * TARGET_FACTOR),
                height = height,
            )
            PageScaleMode.ORIGINAL -> PageTargetSize(
                width = ORIGINAL_TARGET_SIDE,
                height = ORIGINAL_TARGET_SIDE,
            )
        }
    }

    fun baseScale(
        scaleMode: PageScaleMode,
        viewportWidth: Float,
        viewportHeight: Float,
        imageWidth: Float,
        imageHeight: Float,
    ): Float {
        if (viewportWidth <= 0f || viewportHeight <= 0f || imageWidth <= 0f || imageHeight <= 0f) return 1f
        return when (scaleMode) {
            PageScaleMode.FIT_WIDTH -> viewportWidth / imageWidth
            PageScaleMode.FIT_HEIGHT -> viewportHeight / imageHeight
            PageScaleMode.ORIGINAL -> 1f
        }
    }

    /** Quadratic dim curve: 60% stays bright (12.8%) while low values darken quickly. */
    fun overlayAlpha(brightnessPercent: Int): Float {
        val darkness = (100 - brightnessPercent.coerceIn(0, 100)) / 100f
        return darkness * darkness * MAX_DIM_ALPHA
    }

    fun fractionForPage(index: Int, pageCount: Int): Float =
        if (pageCount <= 1) 0f else index.coerceIn(0, pageCount - 1).toFloat() / (pageCount - 1)

    fun pageForFraction(fraction: Float, pageCount: Int): Int =
        if (pageCount <= 1) 0 else (fraction.coerceIn(0f, 1f) * (pageCount - 1)).roundToInt().coerceIn(0, pageCount - 1)
}

/** Zoom/pan math for a single page; offsets are relative to the centered content. */
object ReaderZoom {
    const val MIN_SCALE = 1f
    const val MAX_SCALE = 4f
    const val DOUBLE_TAP_SCALE = 2.5f

    fun clampScale(scale: Float): Float = scale.coerceIn(MIN_SCALE, MAX_SCALE)

    fun contentSize(baseScale: Float, zoom: Float, imageWidth: Float, imageHeight: Float): Size =
        Size(imageWidth * baseScale * zoom, imageHeight * baseScale * zoom)

    fun maxOffset(contentSize: Size, viewportWidth: Float, viewportHeight: Float): Offset = Offset(
        max(0f, (contentSize.width - viewportWidth) / 2f),
        max(0f, (contentSize.height - viewportHeight) / 2f),
    )

    fun clampOffset(
        offset: Offset,
        contentSize: Size,
        viewportWidth: Float,
        viewportHeight: Float,
    ): Offset {
        val max = maxOffset(contentSize, viewportWidth, viewportHeight)
        val x = if (max.x <= 0f) 0f else offset.x.coerceIn(-max.x, max.x)
        val y = if (max.y <= 0f) 0f else offset.y.coerceIn(-max.y, max.y)
        return Offset(x, y)
    }

    /** Changes [scale] to [targetScale] while keeping the content point under [focus] fixed. */
    fun zoomAround(
        scale: Float,
        offset: Offset,
        focus: Offset,
        center: Offset,
        targetScale: Float,
    ): Pair<Float, Offset> {
        val newScale = clampScale(targetScale)
        if (scale <= 0f) return newScale to Offset.Zero
        val ratio = newScale / scale
        val focusFromCenter = focus - center
        val newOffset = focusFromCenter - (focusFromCenter - offset) * ratio
        return newScale to newOffset
    }

    fun toggleDoubleTap(scale: Float, offset: Offset, focus: Offset, center: Offset): Pair<Float, Offset> =
        if (scale > MIN_SCALE) {
            MIN_SCALE to Offset.Zero
        } else {
            zoomAround(scale, offset, focus, center, DOUBLE_TAP_SCALE)
        }
}

sealed interface ReaderPagesState {
    data object Loading : ReaderPagesState

    data class Ready(
        val pages: List<ReaderPage>,
        val previewPages: Int? = null,
    ) : ReaderPagesState

    data object Empty : ReaderPagesState

    data class Error(val error: AppError) : ReaderPagesState
}

sealed interface ReaderPageUiState {
    data object Loading : ReaderPageUiState

    data class Ready(
        val bitmap: Bitmap,
        val width: Int,
        val height: Int,
        val origin: PageLoadOrigin,
        /** Non-null when the page is an animated image the platform can play (API 28+). */
        val animation: AnimatedPageHandle<Drawable>? = null,
        /** True when the page is animated but only the first frame is available (API 26–27). */
        val firstFrameOnly: Boolean = false,
    ) : ReaderPageUiState

    data class Error(val error: AppError) : ReaderPageUiState
}

/** Decides whether animated pages should be playing in the current reader state. */
object ReaderAnimationPolicy {
    fun shouldPlay(
        hasPlayableAnimation: Boolean,
        foreground: Boolean,
        overlayOpen: Boolean,
        guideVisible: Boolean,
        userPaused: Boolean,
    ): Boolean = hasPlayableAnimation && foreground && !overlayOpen && !guideVisible && !userPaused
}

enum class ReaderOverlay {
    SETTINGS,
    JUMP,
    BRIGHTNESS,
    PAGE_MENU,
    BOOKMARK_EDITOR,
}

/** Budget, decode target and visibility rules for the reader HUD spread-strip thumbnails. */
object ReaderThumbnailPolicy {
    const val MAX_VISIBLE_SPREADS = 5
    const val MEMORY_BUDGET_BYTES: Long = 4L * 1024 * 1024
    const val MAX_CACHED = 24
    val DECODE_TARGET = PageTargetSize(width = 96, height = 136)

    /** Minimum touch-target width and spacing shared by the HUD strip items. */
    const val THUMB_CELL_MIN_WIDTH_DP = 48
    const val THUMB_PAIR_WIDTH_DP = 50
    const val THUMB_SPACING_DP = 6
    const val BOTTOM_BAR_OUTER_MARGIN_DP = 28
    const val BOTTOM_BAR_INNER_PADDING_DP = 30

    /**
     * How many thumbnail items fit in the bottom bar on a [viewportWidthDp]-wide window.
     * The bar is capped at [ReaderSpreadLayout.BOTTOM_BAR_MAX_WIDTH_DP], and pair items are
     * wider because they draw both pages side by side.
     */
    fun visibleItemCount(
        viewportWidthDp: Int,
        spread: Boolean,
        maxBarWidthDp: Int = ReaderSpreadLayout.BOTTOM_BAR_MAX_WIDTH_DP,
    ): Int {
        val barWidth = minOf(viewportWidthDp - BOTTOM_BAR_OUTER_MARGIN_DP, maxBarWidthDp).coerceAtLeast(0)
        val contentWidth = (barWidth - BOTTOM_BAR_INNER_PADDING_DP).coerceAtLeast(0)
        val itemWidth = if (spread) THUMB_PAIR_WIDTH_DP else THUMB_CELL_MIN_WIDTH_DP
        return ((contentWidth + THUMB_SPACING_DP) / (itemWidth + THUMB_SPACING_DP)).coerceAtLeast(1)
    }

    /** Spread indices shown in the thumb strip, centred on [currentSpread]. */
    fun visibleSpreadIndices(
        currentSpread: Int,
        spreadCount: Int,
        maxVisible: Int = MAX_VISIBLE_SPREADS,
    ): IntRange {
        if (spreadCount <= 0 || maxVisible <= 0) return IntRange.EMPTY
        val visible = minOf(maxVisible, spreadCount)
        val current = currentSpread.coerceIn(0, spreadCount - 1)
        val start = (current - visible / 2).coerceIn(0, (spreadCount - visible).coerceAtLeast(0))
        return start until (start + visible)
    }

    /** Page indices shown in single-page mode, centred on [currentIndex]. */
    fun visiblePageIndices(
        currentIndex: Int,
        pageCount: Int,
        maxVisible: Int,
    ): IntRange {
        if (pageCount <= 0 || maxVisible <= 0) return IntRange.EMPTY
        val visible = minOf(maxVisible, pageCount)
        val current = currentIndex.coerceIn(0, pageCount - 1)
        val start = (current - visible / 2).coerceIn(0, (pageCount - visible).coerceAtLeast(0))
        return start until (start + visible)
    }

    /**
     * Page indices whose thumbnails the visible strip shows: the start page of each visible
     * spread (a pair shares one strip thumbnail, drawn from its first page), ascending.
     */
    fun visibleThumbIndices(
        currentSpread: Int,
        spreadCount: Int,
        pageCount: Int,
        maxVisible: Int = MAX_VISIBLE_SPREADS,
    ): List<Int> = visibleSpreadIndices(currentSpread, spreadCount, maxVisible).mapNotNull { spreadIndex ->
        ReaderSpreadPlanner.spreadAt(spreadIndex, pageCount)?.startIndex
    }

    /**
     * All page indices needed by the visible spread thumbnails: in double-page mode each pair
     * item shows both of its pages side by side, while a single cover/tail still contributes one.
     */
    fun visibleSpreadPageIndices(
        currentSpread: Int,
        spreadCount: Int,
        pageCount: Int,
        maxVisible: Int,
    ): List<Int> = visibleSpreadIndices(currentSpread, spreadCount, maxVisible)
        .flatMap { spreadIndex -> ReaderSpreadPlanner.spreadAt(spreadIndex, pageCount)?.pages.orEmpty() }
        .sorted()

    /**
     * Keys to evict (least recently used first) until the cache fits [maxBytes] and
     * [maxEntries]; keys in [visible] are never evicted.
     */
    fun evictOrder(
        keysInLruOrder: List<Int>,
        visible: Set<Int>,
        totalBytes: Long,
        entryCount: Int,
        bytesOf: (Int) -> Long,
        maxBytes: Long = MEMORY_BUDGET_BYTES,
        maxEntries: Int = MAX_CACHED,
    ): List<Int> {
        if (totalBytes <= maxBytes && entryCount <= maxEntries) return emptyList()
        var bytes = totalBytes
        var count = entryCount
        val evicted = mutableListOf<Int>()
        for (key in keysInLruOrder) {
            if (bytes <= maxBytes && count <= maxEntries) break
            if (key in visible) continue
            evicted += key
            bytes -= bytesOf(key)
            count -= 1
        }
        return evicted
    }
}

/** Decides when auto page turn may advance the reader; pure and shared with the ViewModel. */
object ReaderAutoTurnPolicy {
    fun shouldAdvance(
        enabled: Boolean,
        userPaused: Boolean,
        foreground: Boolean,
        overlayOpen: Boolean,
        guideVisible: Boolean,
        hasPages: Boolean,
        isLastPage: Boolean,
        currentPageReady: Boolean,
    ): Boolean = enabled &&
        !userPaused &&
        foreground &&
        !overlayOpen &&
        !guideVisible &&
        hasPages &&
        !isLastPage &&
        currentPageReady

    fun intervalMillis(seconds: Int): Long = seconds.coerceIn(ReadingSettings.AUTO_TURN_INTERVAL_RANGE) * 1_000L
}

enum class ReaderExportAction {
    SAVE_ORIGINAL,
    SHARE_ORIGINAL,
}

/** Prepared original/standard image bytes handed from the ViewModel to the platform exporter. */
data class ReaderExportRequest(
    val action: ReaderExportAction,
    val pageNumber: Int,
    val bytes: ByteArray,
    val mimeType: String,
    val fileName: String,
    val fellBackToStandard: Boolean,
    val fallbackError: AppError? = null,
)

/** Platform outcome reported back to the ViewModel after a save/share action completes. */
sealed interface ReaderExportOutcome {
    data class Saved(val viaPicker: Boolean) : ReaderExportOutcome

    data object Shared : ReaderExportOutcome

    data object Cancelled : ReaderExportOutcome

    data class Failed(val error: AppError) : ReaderExportOutcome
}

sealed interface ReaderNotice {
    data object Bookmarked : ReaderNotice

    data object BookmarkRemoved : ReaderNotice

    data object BookmarkUpdated : ReaderNotice

    data class ActionFailed(val error: AppError) : ReaderNotice

    data class Saved(
        val viaPicker: Boolean,
        val fellBack: Boolean,
        val fallbackError: AppError? = null,
    ) : ReaderNotice

    data class Shared(
        val fellBack: Boolean,
        val fallbackError: AppError? = null,
    ) : ReaderNotice

    val isError: Boolean get() = this is ActionFailed
}

/** Editable draft for the current page bookmark opened by long-pressing the HUD bookmark button. */
data class ReaderBookmarkDraft(
    val page: Int,
    val color: BookmarkColor = BookmarkColor.Default,
    val note: String = "",
    val isNew: Boolean = true,
    val saving: Boolean = false,
    val error: AppError? = null,
)

data class ReaderUiState(
    val gid: Long = 0L,
    val token: String = "",
    val title: String = "",
    val pagesState: ReaderPagesState = ReaderPagesState.Loading,
    val currentIndex: Int = 0,
    val pageState: ReaderPageUiState = ReaderPageUiState.Loading,
    val reading: ReadingSettings = ReadingSettings(),
    val bookmarks: List<Bookmark> = emptyList(),
    val bookmarkBusy: Boolean = false,
    val bookmarkDraft: ReaderBookmarkDraft? = null,
    val hudVisible: Boolean = true,
    val overlay: ReaderOverlay? = null,
    val guideVisible: Boolean = false,
    val notice: ReaderNotice? = null,
    val spreadEnabled: Boolean = false,
    val spreadFallback: Boolean = false,
    val secondaryPageIndex: Int? = null,
    val secondaryPageState: ReaderPageUiState? = null,
    val exportBusy: Boolean = false,
    val exportRequest: ReaderExportRequest? = null,
    /** Non-null when pages are served from downloaded local files (E6-04 offline reading). */
    val offlineInfo: ReaderOfflineInfo? = null,
    /** False while the reader is backgrounded; animated pages pause until it returns. */
    val foreground: Boolean = true,
    /** User-initiated pause from the HUD toggle; reset when the current page changes. */
    val animationPaused: Boolean = false,
    /** True when the HUD viewport is tall enough for the bottom quick-thumbnail strip. */
    val spreadThumbsVisible: Boolean = true,
    /** Budgeted spread-strip thumbnails keyed by 0-based page index (see [ReaderThumbnailPolicy]). */
    val thumbnails: Map<Int, Bitmap> = emptyMap(),
    /** User-initiated pause of auto page turn from the HUD toggle; reset on exit. */
    val autoTurnPaused: Boolean = false,
    /** Decoded states for adjacent pages kept visible while swiping in the default pager. */
    val neighborPageStates: Map<Int, ReaderPageUiState> = emptyMap(),
) {
    val readyPages: List<ReaderPage>? get() = (pagesState as? ReaderPagesState.Ready)?.pages

    val pageCount: Int get() = readyPages?.size ?: 0

    val hasPages: Boolean get() = pageCount > 0

    val currentPageNumber: Int get() = currentIndex + 1

    /** Bookmark attached to the page currently in front; bookmarks are per page. */
    val currentBookmark: Bookmark?
        get() = bookmarks.firstOrNull { it.page == currentPageNumber }

    val bookmarked: Boolean get() = currentBookmark != null

    /** True when the current page or its spread partner has a playable animation. */
    val hasPlayableAnimation: Boolean
        get() = (pageState as? ReaderPageUiState.Ready)?.animation != null ||
            (secondaryPageState as? ReaderPageUiState.Ready)?.animation != null

    /** True when the visible page(s) are animated but only first frames can be shown (API 26–27). */
    val hasFirstFrameOnlyAnimation: Boolean
        get() = (pageState as? ReaderPageUiState.Ready)?.firstFrameOnly == true ||
            (secondaryPageState as? ReaderPageUiState.Ready)?.firstFrameOnly == true

    /** Effective playback state driving the UI start/stop effects. */
    val animationPlaying: Boolean
        get() = ReaderAnimationPolicy.shouldPlay(
            hasPlayableAnimation = hasPlayableAnimation,
            foreground = foreground,
            overlayOpen = overlay != null,
            guideVisible = guideVisible,
            userPaused = animationPaused,
        )

    /** True when auto page turn should be counting down and advancing to the next page. */
    val autoTurnActive: Boolean
        get() = ReaderAutoTurnPolicy.shouldAdvance(
            enabled = reading.autoTurnEnabled,
            userPaused = autoTurnPaused,
            foreground = foreground,
            overlayOpen = overlay != null,
            guideVisible = guideVisible,
            hasPages = hasPages,
            isLastPage = isLastPage,
            currentPageReady = pageState is ReaderPageUiState.Ready,
        )

    /** The HUD pause/resume toggle only shows while auto page turn is running or user-paused. */
    val autoTurnToggleVisible: Boolean
        get() = reading.autoTurnEnabled && hasPages && !isLastPage && (autoTurnActive || autoTurnPaused)

    /** Active spread when the tablet layout is on; null in single-page mode. */
    val currentSpread: ReaderSpread?
        get() = if (spreadEnabled && pageCount > 0) {
            ReaderSpreadPlanner.spreadForPage(currentIndex, pageCount)
        } else {
            null
        }

    val currentSpreadIndex: Int
        get() = if (pageCount > 0) ReaderSpreadPlanner.spreadIndexOfPage(currentIndex, pageCount) else 0

    val spreadCount: Int get() = ReaderSpreadPlanner.spreadCount(pageCount)

    val isFirstPage: Boolean
        get() = if (spreadEnabled) currentSpreadIndex <= 0 else currentIndex <= 0

    val isLastPage: Boolean
        get() = when {
            pageCount <= 0 -> false
            spreadEnabled -> currentSpreadIndex >= spreadCount - 1
            else -> currentIndex >= pageCount - 1
        }

    val pageTitle: String get() = title.ifBlank { "#$gid" }
}

data class ReaderActions(
    val onBack: () -> Unit = {},
    val onRetryList: () -> Unit = {},
    val onRetryPage: () -> Unit = {},
    val onTapZone: (ReaderTapZone) -> Unit = {},
    val onNextPage: () -> Unit = {},
    val onPreviousPage: () -> Unit = {},
    val onSeekPage: (Int) -> Unit = { _ -> },
    val onToggleHud: () -> Unit = {},
    val onToggleBookmark: () -> Unit = {},
    val onEditBookmark: () -> Unit = {},
    val onBookmarkColorSelect: (BookmarkColor) -> Unit = {},
    val onBookmarkNoteChange: (String) -> Unit = {},
    val onSaveBookmark: () -> Unit = {},
    val onOpenSettings: () -> Unit = {},
    val onOpenJump: () -> Unit = {},
    val onOpenBrightness: () -> Unit = {},
    val onOpenPageMenu: () -> Unit = {},
    val onDismissOverlay: () -> Unit = {},
    val onConfirmJump: (Int) -> Unit = { _ -> },
    val onDismissGuide: () -> Unit = {},
    val onDismissNotice: () -> Unit = {},
    val onSetPageTurningMode: (PageTurningMode) -> Unit = {},
    val onSetScaleMode: (PageScaleMode) -> Unit = {},
    val onSetDirection: (ReadingDirection) -> Unit = {},
    val onSetBrightness: (Int) -> Unit = {},
    val onSetKeepScreenOn: (Boolean) -> Unit = {},
    val onSetShowStatusBar: (Boolean) -> Unit = {},
    val onSetVolumeKeysTurnPage: (Boolean) -> Unit = {},
    val onSetPreloadNextPage: (Boolean) -> Unit = {},
    val onSetSpreadFallback: (Boolean) -> Unit = {},
    val onSetCacheLimitMb: (Int) -> Unit = {},
    val onSetAutoTurnEnabled: (Boolean) -> Unit = {},
    val onSetAutoTurnIntervalSeconds: (Int) -> Unit = {},
    val onToggleAutoTurn: () -> Unit = {},
    val onSaveOriginal: () -> Unit = {},
    val onShareOriginal: () -> Unit = {},
    val onShowGuide: () -> Unit = {},
    val onToggleAnimation: () -> Unit = {},
    val onRequestNeighborPage: (Int) -> Unit = {},
)
