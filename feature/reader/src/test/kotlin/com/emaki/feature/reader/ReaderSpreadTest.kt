package com.emaki.feature.reader

import androidx.compose.ui.geometry.Size
import com.emaki.domain.reader.PageTargetSize
import com.emaki.domain.settings.PageScaleMode
import com.emaki.domain.settings.ReadingDirection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReaderSpreadTest {
    @Test
    fun pairingKeepsCoverSinglePairsMiddleAndHandlesOddTail() {
        assertEquals(0, ReaderSpreadPlanner.spreadCount(0))
        assertNull(ReaderSpreadPlanner.spreadAt(0, 0))

        assertEquals(1, ReaderSpreadPlanner.spreadCount(1))
        assertEquals(listOf(listOf(0)), spreads(1))

        assertEquals(2, ReaderSpreadPlanner.spreadCount(2))
        assertEquals(listOf(listOf(0), listOf(1)), spreads(2))

        assertEquals(2, ReaderSpreadPlanner.spreadCount(3))
        assertEquals(listOf(listOf(0), listOf(1, 2)), spreads(3))

        assertEquals(3, ReaderSpreadPlanner.spreadCount(4))
        assertEquals(listOf(listOf(0), listOf(1, 2), listOf(3)), spreads(4))

        assertEquals(3, ReaderSpreadPlanner.spreadCount(5))
        assertEquals(listOf(listOf(0), listOf(1, 2), listOf(3, 4)), spreads(5))

        assertEquals(13, ReaderSpreadPlanner.spreadCount(24))
        assertEquals(listOf(11, 12), ReaderSpreadPlanner.spreadAt(6, 24)?.pages)
        assertEquals(listOf(23), ReaderSpreadPlanner.spreadAt(12, 24)?.pages)
        assertEquals(listOf(12, 13), ReaderSpreadPlanner.spreadAt(6, 24)?.pages?.map { it + 1 })
        assertNull(ReaderSpreadPlanner.spreadAt(13, 24))
        assertNull(ReaderSpreadPlanner.spreadAt(-1, 24))

        assertEquals(13, ReaderSpreadPlanner.spreadCount(25))
        assertEquals(listOf(23, 24), ReaderSpreadPlanner.spreadAt(12, 25)?.pages)
        assertNull(ReaderSpreadPlanner.spreadAt(13, 25))
    }

    @Test
    fun spreadPairAndSingleReportIndicesAndPageNumbers() {
        val pair = ReaderSpreadPlanner.spreadAt(6, 24)!!
        assertTrue(pair.isPair)
        assertEquals(11, pair.startIndex)
        assertEquals(12, pair.endIndex)
        assertEquals(12, pair.startPageNumber)
        assertEquals(13, pair.endPageNumber)
        assertTrue(pair.contains(11))
        assertTrue(pair.contains(12))
        assertFalse(pair.contains(10))
        assertFalse(pair.contains(13))

        val cover = ReaderSpreadPlanner.spreadAt(0, 24)!!
        assertFalse(cover.isPair)
        assertEquals(1, cover.startPageNumber)
        assertEquals(1, cover.endPageNumber)

        val tail = ReaderSpreadPlanner.spreadAt(12, 24)!!
        assertFalse(tail.isPair)
        assertEquals(23, tail.startIndex)
        assertEquals(24, tail.startPageNumber)
    }

    @Test
    fun directionControlsLeftToRightDisplayOrder() {
        val pair = ReaderSpreadPlanner.spreadAt(6, 24)!!
        assertEquals(listOf(11, 12), pair.displayOrder(ReadingDirection.LEFT_TO_RIGHT))
        assertEquals(listOf(12, 11), pair.displayOrder(ReadingDirection.RIGHT_TO_LEFT))

        val single = ReaderSpreadPlanner.spreadAt(0, 24)!!
        assertEquals(listOf(0), single.displayOrder(ReadingDirection.LEFT_TO_RIGHT))
        assertEquals(listOf(0), single.displayOrder(ReadingDirection.RIGHT_TO_LEFT))
    }

    @Test
    fun pageLookupAndSteppingAlignToSpreadStarts() {
        assertEquals(0, ReaderSpreadPlanner.spreadIndexOfPage(0, 24))
        assertEquals(1, ReaderSpreadPlanner.spreadIndexOfPage(1, 24))
        assertEquals(1, ReaderSpreadPlanner.spreadIndexOfPage(2, 24))
        assertEquals(6, ReaderSpreadPlanner.spreadIndexOfPage(11, 24))
        assertEquals(6, ReaderSpreadPlanner.spreadIndexOfPage(12, 24))
        assertEquals(12, ReaderSpreadPlanner.spreadIndexOfPage(23, 24))

        assertEquals(11, ReaderSpreadPlanner.spreadStartForPage(11, 24))
        assertEquals(11, ReaderSpreadPlanner.spreadStartForPage(12, 24))
        assertEquals(1, ReaderSpreadPlanner.spreadStartForPage(2, 24))
        assertEquals(23, ReaderSpreadPlanner.spreadStartForPage(23, 24))
        assertEquals(23, ReaderSpreadPlanner.spreadStartForPage(99, 24))
        assertEquals(0, ReaderSpreadPlanner.spreadStartForPage(5, 0))

        assertEquals(1, ReaderSpreadPlanner.nextSpreadStart(0, 24))
        assertEquals(13, ReaderSpreadPlanner.nextSpreadStart(11, 24))
        assertEquals(21, ReaderSpreadPlanner.nextSpreadStart(19, 24))
        assertEquals(23, ReaderSpreadPlanner.nextSpreadStart(21, 24))
        assertNull(ReaderSpreadPlanner.nextSpreadStart(23, 24))

        assertNull(ReaderSpreadPlanner.previousSpreadStart(0, 24))
        assertEquals(11, ReaderSpreadPlanner.previousSpreadStart(13, 24))
        assertEquals(0, ReaderSpreadPlanner.previousSpreadStart(1, 24))

        assertEquals(23, ReaderSpreadPlanner.nextSpreadStart(21, 25))
        assertNull(ReaderSpreadPlanner.nextSpreadStart(23, 25))
        assertEquals(listOf(23, 24), ReaderSpreadPlanner.spreadForPage(24, 25)?.pages)
    }

    @Test
    fun sliderFractionMapsSpreadsRoundTrip() {
        assertEquals(0f, ReaderSpreadPlanner.fractionForSpread(0, 13))
        assertEquals(1f, ReaderSpreadPlanner.fractionForSpread(12, 13))
        assertEquals(6f / 12f, ReaderSpreadPlanner.fractionForSpread(6, 13))
        assertEquals(6, ReaderSpreadPlanner.spreadForFraction(0.5f, 13))
        assertEquals(0, ReaderSpreadPlanner.spreadForFraction(-1f, 13))
        assertEquals(12, ReaderSpreadPlanner.spreadForFraction(2f, 13))
        assertEquals(0f, ReaderSpreadPlanner.fractionForSpread(3, 1))
        assertEquals(0, ReaderSpreadPlanner.spreadForFraction(1f, 1))
    }

    @Test
    fun spreadViewportNeedsLandscapeAnd600Dp() {
        // E9-05: landscape phones and small tablets (>= 600dp wide) can open spreads.
        assertTrue(ReaderSpreadPlanner.isSpreadViewport(1280, 800))
        assertTrue(ReaderSpreadPlanner.isSpreadViewport(840, 800))
        assertTrue(ReaderSpreadPlanner.isSpreadViewport(600, 390))
        assertTrue(ReaderSpreadPlanner.isSpreadViewport(844, 390))
        assertFalse(ReaderSpreadPlanner.isSpreadViewport(599, 390))
        assertFalse(ReaderSpreadPlanner.isSpreadViewport(800, 1280))
        assertFalse(ReaderSpreadPlanner.isSpreadViewport(1200, 1200))
        assertFalse(ReaderSpreadPlanner.isSpreadViewport(900, 1280))
    }

    @Test
    fun thumbStripHidesOnShortLandscapeWindowsOnly() {
        assertTrue(ReaderSpreadLayout.showsThumbStrip(800))
        assertTrue(ReaderSpreadLayout.showsThumbStrip(480))
        assertFalse(ReaderSpreadLayout.showsThumbStrip(479))
        assertFalse(ReaderSpreadLayout.showsThumbStrip(390))
        assertFalse(ReaderSpreadLayout.showsThumbStrip(0))
    }

    @Test
    fun thumbnailPolicyCentresVisibleSpreadsAndListsStripPageIndices() {
        // 24 pages -> 13 spreads: [0], [1,2], [3,4], ..., [23].
        assertEquals(0..4, ReaderThumbnailPolicy.visibleSpreadIndices(currentSpread = 0, spreadCount = 13))
        assertEquals(4..8, ReaderThumbnailPolicy.visibleSpreadIndices(currentSpread = 6, spreadCount = 13))
        assertEquals(8..12, ReaderThumbnailPolicy.visibleSpreadIndices(currentSpread = 12, spreadCount = 13))
        assertEquals(0..2, ReaderThumbnailPolicy.visibleSpreadIndices(currentSpread = 1, spreadCount = 3))
        assertEquals(IntRange.EMPTY, ReaderThumbnailPolicy.visibleSpreadIndices(currentSpread = 0, spreadCount = 0))
        // Visible strips start pages: cover 0 plus pair starts 1, 3, 5, 7 around spread 4.
        assertEquals(
            listOf(0, 1, 3, 5, 7),
            ReaderThumbnailPolicy.visibleThumbIndices(currentSpread = 2, spreadCount = 13, pageCount = 24),
        )
        // Last page single spread still resolves its start index.
        assertEquals(
            listOf(15, 17, 19, 21, 23),
            ReaderThumbnailPolicy.visibleThumbIndices(currentSpread = 12, spreadCount = 13, pageCount = 24),
        )
        assertEquals(emptyList<Int>(), ReaderThumbnailPolicy.visibleThumbIndices(0, 0, 0))
    }

    @Test
    fun thumbnailEvictionSkipsVisibleKeysAndStopsOnceWithinBudget() {
        val bytes = mapOf(0 to 100L, 1 to 100L, 2 to 100L, 3 to 100L)
        // Over budget by 100 bytes: evicts the oldest non-visible entry only.
        assertEquals(
            listOf(0),
            ReaderThumbnailPolicy.evictOrder(
                keysInLruOrder = listOf(0, 1, 2, 3),
                visible = setOf(1, 2, 3),
                totalBytes = 400L,
                entryCount = 4,
                bytesOf = { bytes.getValue(it) },
                maxBytes = 300L,
            ),
        )
        // Visible entries are never evicted even when they alone exceed the budget.
        assertEquals(
            emptyList<Int>(),
            ReaderThumbnailPolicy.evictOrder(
                keysInLruOrder = listOf(0, 1),
                visible = setOf(0, 1),
                totalBytes = 900L,
                entryCount = 2,
                bytesOf = { bytes.getValue(it) },
                maxBytes = 300L,
            ),
        )
        // Entry-count cap evicts least recently used non-visible entries.
        assertEquals(
            listOf(0, 1),
            ReaderThumbnailPolicy.evictOrder(
                keysInLruOrder = listOf(0, 1, 2, 3),
                visible = setOf(3),
                totalBytes = 400L,
                entryCount = 4,
                bytesOf = { bytes.getValue(it) },
                maxBytes = 10_000L,
                maxEntries = 2,
            ),
        )
        assertEquals(
            emptyList<Int>(),
            ReaderThumbnailPolicy.evictOrder(
                keysInLruOrder = listOf(0, 1),
                visible = setOf(0),
                totalBytes = 200L,
                entryCount = 2,
                bytesOf = { bytes.getValue(it) },
                maxBytes = 1_000L,
                maxEntries = 2,
            ),
        )
    }

    @Test
    fun autoTurnPolicyAdvancesOnlyWhenUnobstructedAndPageIsReady() {
        fun active(
            enabled: Boolean = true,
            paused: Boolean = false,
            foreground: Boolean = true,
            overlay: Boolean = false,
            guide: Boolean = false,
            hasPages: Boolean = true,
            lastPage: Boolean = false,
            ready: Boolean = true,
        ) = ReaderAutoTurnPolicy.shouldAdvance(
            enabled = enabled,
            userPaused = paused,
            foreground = foreground,
            overlayOpen = overlay,
            guideVisible = guide,
            hasPages = hasPages,
            isLastPage = lastPage,
            currentPageReady = ready,
        )

        assertTrue(active())
        assertFalse(active(enabled = false))
        assertFalse(active(paused = true))
        assertFalse(active(foreground = false))
        assertFalse(active(overlay = true))
        assertFalse(active(guide = true))
        assertFalse(active(hasPages = false))
        assertFalse(active(lastPage = true))
        assertFalse(active(ready = false))
        assertEquals(5_000L, ReaderAutoTurnPolicy.intervalMillis(5))
        assertEquals(2_000L, ReaderAutoTurnPolicy.intervalMillis(1))
        assertEquals(60_000L, ReaderAutoTurnPolicy.intervalMillis(999))
    }

    @Test
    fun pageSlotIsScreenRelativeHalfWidthAndFullHeight() {
        val tablet = ReaderSpreadLayout.pageSlot(1280, 800)
        assertEquals(640, tablet.widthDp)
        assertEquals(800, tablet.heightDp)

        val medium = ReaderSpreadLayout.pageSlot(840, 600)
        assertEquals(420, medium.widthDp)
        assertEquals(600, medium.heightDp)

        val shortLandscape = ReaderSpreadLayout.pageSlot(1280, 400)
        assertEquals(640, shortLandscape.widthDp)
        assertEquals(400, shortLandscape.heightDp)

        val narrow = ReaderSpreadLayout.pageSlot(400, 800)
        assertEquals(200, narrow.widthDp)
        assertEquals(800, narrow.heightDp)
    }

    @Test
    fun pageFramesFillScreenByImageAspectRatioWithoutFixedFrame() {
        val pair = ReaderSpreadLayout.pageFrames(
            viewportWidth = 1280f,
            viewportHeight = 800f,
            pageSizes = listOf(Size(720f, 1080f), Size(720f, 1080f)),
        )
        assertEquals(2, pair.size)
        assertEquals(800f, pair[0].height, 0.01f)
        assertEquals(800f, pair[1].height, 0.01f)
        assertEquals(pair[0].right, pair[1].left, 0.01f)
        assertEquals(pair[0].left, 1280f - pair[1].right, 0.01f)

        val cover = ReaderSpreadLayout.pageFrames(
            viewportWidth = 1280f,
            viewportHeight = 800f,
            pageSizes = listOf(Size(720f, 1080f)),
        )
        assertEquals(1, cover.size)
        assertEquals(800f, cover.single().height, 0.01f)
        assertEquals(640f, (cover.single().left + cover.single().right) / 2f, 0.01f)
    }

    @Test
    fun pageTargetSizeUsesSlotDimensionsAndScaleMode() {
        assertEquals(
            PageTargetSize(640, 2560),
            ReaderSpreadLayout.pageTargetSize(1280, 800, 1280, 800, PageScaleMode.FIT_WIDTH),
        )
        assertEquals(
            PageTargetSize(3200, 800),
            ReaderSpreadLayout.pageTargetSize(1280, 800, 1280, 800, PageScaleMode.FIT_HEIGHT),
        )
        assertEquals(
            PageTargetSize(1280, 5120),
            ReaderSpreadLayout.pageTargetSize(2560, 1600, 1280, 800, PageScaleMode.FIT_WIDTH),
        )
        assertEquals(
            PageTargetSize(100_000, 100_000),
            ReaderSpreadLayout.pageTargetSize(1280, 800, 1280, 800, PageScaleMode.ORIGINAL),
        )
    }

    @Test
    fun spreadPageFramesRespectFitWidthFitHeightAndOriginalScaleModes() {
        val sizes = listOf(Size(720f, 1080f), Size(720f, 1080f))
        val fitWidth = ReaderSpreadLayout.pageFrames(1280f, 800f, sizes, PageScaleMode.FIT_WIDTH)
        assertEquals(2, fitWidth.size)
        assertEquals(640f, fitWidth[0].width, 0.01f)
        assertEquals(640f, fitWidth[1].width, 0.01f)
        assertEquals(960f, fitWidth[0].height, 0.01f)
        assertEquals(0f, fitWidth[0].left, 0.01f)
        assertEquals(640f, fitWidth[1].left, 0.01f)
        assertEquals(-80f, fitWidth[0].top, 0.01f)
        assertEquals(880f, fitWidth[0].bottom, 0.01f)

        val fitHeight = ReaderSpreadLayout.pageFrames(1280f, 800f, sizes, PageScaleMode.FIT_HEIGHT)
        assertEquals(800f, fitHeight[0].height, 0.01f)
        assertEquals(0f, fitHeight[0].top, 0.01f)
        assertEquals(533.33f, fitHeight[0].width, 0.05f)
        assertEquals(106.67f, fitHeight[0].left, 0.05f)
        assertEquals(640f, fitHeight[1].left, 0.05f)

        val original = ReaderSpreadLayout.pageFrames(1280f, 800f, sizes, PageScaleMode.ORIGINAL)
        assertEquals(720f, original[0].width, 0.01f)
        assertEquals(1080f, original[0].height, 0.01f)
        assertEquals(-80f, original[0].left, 0.01f)
        assertEquals(-140f, original[0].top, 0.01f)

        val coverFitWidth = ReaderSpreadLayout.pageFrames(
            1280f,
            800f,
            listOf(Size(720f, 1080f)),
            PageScaleMode.FIT_WIDTH,
        ).single()
        assertEquals(1280f, coverFitWidth.width, 0.01f)
        assertEquals(1920f, coverFitWidth.height, 0.01f)
        assertEquals(-560f, coverFitWidth.top, 0.01f)
    }

    @Test
    fun thumbnailStripCapacityGrowsWithWidthAndSpreadsExposeBothPages() {
        val phone = ReaderThumbnailPolicy.visibleItemCount(390, spread = false)
        val tablet = ReaderThumbnailPolicy.visibleItemCount(1280, spread = false)
        assertTrue(phone > 5)
        assertTrue(tablet > phone)
        assertEquals(11, tablet)
        assertEquals(11, ReaderThumbnailPolicy.visibleItemCount(1280, spread = true))
        assertEquals(
            (1..22).toList(),
            ReaderThumbnailPolicy.visibleSpreadPageIndices(
                currentSpread = 6,
                spreadCount = 13,
                pageCount = 24,
                maxVisible = ReaderThumbnailPolicy.visibleItemCount(1280, spread = true),
            ),
        )
        assertEquals(
            (0..5).toList(),
            ReaderThumbnailPolicy.visiblePageIndices(
                currentIndex = 0,
                pageCount = 24,
                maxVisible = ReaderThumbnailPolicy.visibleItemCount(390, spread = false),
            ).toList(),
        )
    }

    private fun spreads(pageCount: Int): List<List<Int>> =
        (0 until ReaderSpreadPlanner.spreadCount(pageCount)).map { index ->
            ReaderSpreadPlanner.spreadAt(index, pageCount)!!.pages
        }
}
