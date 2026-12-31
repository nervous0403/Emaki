package com.emaki.feature.reader

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import com.emaki.core.designsystem.icons.FolioIcons
import com.emaki.domain.reader.PageTargetSize
import com.emaki.domain.settings.PageScaleMode
import com.emaki.domain.settings.PageTurnAnimation
import com.emaki.domain.settings.PageTurningMode
import com.emaki.domain.settings.ReadingDirection
import com.emaki.domain.settings.ReadingSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReaderModelsTest {
    @Test
    fun tapZonesSplitScreenIntoThirds() {
        assertEquals(ReaderTapZone.LEFT, ReaderGestures.tapZone(0f, 100f))
        assertEquals(ReaderTapZone.LEFT, ReaderGestures.tapZone(29.9f, 100f))
        assertEquals(ReaderTapZone.CENTER, ReaderGestures.tapZone(30f, 100f))
        assertEquals(ReaderTapZone.CENTER, ReaderGestures.tapZone(70f, 100f))
        assertEquals(ReaderTapZone.RIGHT, ReaderGestures.tapZone(70.1f, 100f))
        assertEquals(ReaderTapZone.RIGHT, ReaderGestures.tapZone(100f, 100f))
        assertEquals(ReaderTapZone.CENTER, ReaderGestures.tapZone(10f, 0f))
    }

    @Test
    fun tapActionsRespectReadingDirectionAndCenterTogglesHud() {
        assertEquals(
            ReaderTapAction.NEXT,
            ReaderGestures.tapAction(ReaderTapZone.LEFT, ReadingDirection.RIGHT_TO_LEFT),
        )
        assertEquals(
            ReaderTapAction.PREVIOUS,
            ReaderGestures.tapAction(ReaderTapZone.RIGHT, ReadingDirection.RIGHT_TO_LEFT),
        )
        assertEquals(
            ReaderTapAction.PREVIOUS,
            ReaderGestures.tapAction(ReaderTapZone.LEFT, ReadingDirection.LEFT_TO_RIGHT),
        )
        assertEquals(
            ReaderTapAction.NEXT,
            ReaderGestures.tapAction(ReaderTapZone.RIGHT, ReadingDirection.LEFT_TO_RIGHT),
        )
        assertEquals(
            ReaderTapAction.TOGGLE_HUD,
            ReaderGestures.tapAction(ReaderTapZone.CENTER, ReadingDirection.RIGHT_TO_LEFT),
        )
        assertEquals(
            ReaderTapAction.TOGGLE_HUD,
            ReaderGestures.tapAction(ReaderTapZone.CENTER, ReadingDirection.LEFT_TO_RIGHT),
        )
    }

    @Test
    fun phoneDoublePageSettingFallsBackToHorizontalSinglePaging() {
        assertEquals(ReaderAxis.HORIZONTAL, ReaderGestures.axis(PageTurningMode.HORIZONTAL))
        assertEquals(ReaderAxis.VERTICAL, ReaderGestures.axis(PageTurningMode.VERTICAL))
        assertEquals(ReaderAxis.HORIZONTAL, ReaderGestures.axis(PageTurningMode.DOUBLE_PAGE))
        assertTrue(ReaderGestures.isVertical(PageTurningMode.VERTICAL))
    }

    @Test
    fun nextArrowFollowsPageTurningModeAndReadingDirection() {
        assertEquals(
            FolioIcons.ArrowR,
            readerNextArrowIcon(PageTurningMode.HORIZONTAL, ReadingDirection.LEFT_TO_RIGHT),
        )
        assertEquals(
            FolioIcons.ArrowR,
            readerNextArrowIcon(PageTurningMode.DOUBLE_PAGE, ReadingDirection.LEFT_TO_RIGHT),
        )
        assertEquals(
            FolioIcons.ArrowL,
            readerNextArrowIcon(PageTurningMode.HORIZONTAL, ReadingDirection.RIGHT_TO_LEFT),
        )
        assertEquals(
            FolioIcons.ArrowL,
            readerNextArrowIcon(PageTurningMode.DOUBLE_PAGE, ReadingDirection.RIGHT_TO_LEFT),
        )
        assertEquals(
            FolioIcons.ArrowDown,
            readerNextArrowIcon(PageTurningMode.VERTICAL, ReadingDirection.LEFT_TO_RIGHT),
        )
        assertEquals(
            FolioIcons.ArrowDown,
            readerNextArrowIcon(PageTurningMode.VERTICAL, ReadingDirection.RIGHT_TO_LEFT),
        )
    }

    @Test
    fun pageTurnAnimationPoliciesDifferentiateDefaultFromOverlayAnimations() {
        assertFalse(ReaderGestures.usesTransitionOverlay(PageTurnAnimation.DEFAULT))
        assertTrue(ReaderGestures.usesTransitionOverlay(PageTurnAnimation.COVER))
        assertTrue(ReaderGestures.usesTransitionOverlay(PageTurnAnimation.PUSH))
        assertFalse(ReaderGestures.usesInstantPagerSeek(PageTurnAnimation.DEFAULT))
        assertTrue(ReaderGestures.usesInstantPagerSeek(PageTurnAnimation.COVER))
        assertTrue(ReaderGestures.usesInstantPagerSeek(PageTurnAnimation.PUSH))
    }

    @Test
    fun targetSizesCoverFitWidthHeightAndOriginal() {
        assertEquals(
            PageTargetSize(width = 800, height = 3200),
            ReaderDisplayPolicy.targetSize(800, 1600, PageScaleMode.FIT_WIDTH),
        )
        assertEquals(
            PageTargetSize(width = 6400, height = 1600),
            ReaderDisplayPolicy.targetSize(800, 1600, PageScaleMode.FIT_HEIGHT),
        )
        assertEquals(
            PageTargetSize(
                width = ReaderDisplayPolicy.ORIGINAL_TARGET_SIDE,
                height = ReaderDisplayPolicy.ORIGINAL_TARGET_SIDE,
            ),
            ReaderDisplayPolicy.targetSize(800, 1600, PageScaleMode.ORIGINAL),
        )
        // A very tall viewport is not clamped below its own height for fit-width.
        assertEquals(
            PageTargetSize(width = 500, height = 4000),
            ReaderDisplayPolicy.targetSize(500, 4000, PageScaleMode.FIT_WIDTH),
        )
    }

    @Test
    fun baseScaleMatchesSelectedFitMode() {
        assertEquals(
            0.8f,
            ReaderDisplayPolicy.baseScale(PageScaleMode.FIT_WIDTH, 800f, 1600f, 1000f, 1500f),
            0.0001f,
        )
        assertEquals(
            1600f / 1500f,
            ReaderDisplayPolicy.baseScale(PageScaleMode.FIT_HEIGHT, 800f, 1600f, 1000f, 1500f),
            0.0001f,
        )
        assertEquals(
            1f,
            ReaderDisplayPolicy.baseScale(PageScaleMode.ORIGINAL, 800f, 1600f, 1000f, 1500f),
            0.0001f,
        )
        assertEquals(1f, ReaderDisplayPolicy.baseScale(PageScaleMode.FIT_WIDTH, 0f, 1600f, 1000f, 1500f), 0f)
    }

    @Test
    fun brightnessOverlayAlphaIsBoundedAndInverseToBrightness() {
        assertEquals(0f, ReaderDisplayPolicy.overlayAlpha(100), 0.0001f)
        assertEquals(0.128f, ReaderDisplayPolicy.overlayAlpha(60), 0.0001f)
        assertEquals(ReaderDisplayPolicy.MAX_DIM_ALPHA, ReaderDisplayPolicy.overlayAlpha(0), 0.0001f)
        assertEquals(ReaderDisplayPolicy.MAX_DIM_ALPHA, ReaderDisplayPolicy.overlayAlpha(-20), 0.0001f)
        assertEquals(0f, ReaderDisplayPolicy.overlayAlpha(150), 0.0001f)
    }

    @Test
    fun sliderFractionRoundTripsPages() {
        assertEquals(0f, ReaderDisplayPolicy.fractionForPage(0, 24), 0f)
        assertEquals(1f, ReaderDisplayPolicy.fractionForPage(23, 24), 0f)
        assertEquals(0f, ReaderDisplayPolicy.fractionForPage(5, 1), 0f)
        assertEquals(0, ReaderDisplayPolicy.pageForFraction(0f, 24))
        assertEquals(23, ReaderDisplayPolicy.pageForFraction(1f, 24))
        for (pageCount in listOf(2, 5, 24, 101)) {
            for (index in 0 until pageCount) {
                val fraction = ReaderDisplayPolicy.fractionForPage(index, pageCount)
                assertEquals(index, ReaderDisplayPolicy.pageForFraction(fraction, pageCount))
            }
        }
        assertEquals(0, ReaderDisplayPolicy.pageForFraction(0.5f, 0))
        assertEquals(12, ReaderDisplayPolicy.pageForFraction(0.5f, 24))
    }

    @Test
    fun zoomAroundKeepsFocusPointFixedAndClampsScale() {
        val (scale, offset) = ReaderZoom.zoomAround(
            scale = 1f,
            offset = Offset.Zero,
            focus = Offset(600f, 400f),
            center = Offset(400f, 400f),
            targetScale = 2f,
        )
        assertEquals(2f, scale, 0f)
        // Focus is 200px right of center; at 2x the content must shift left so the point stays put.
        assertEquals(-200f, offset.x, 0.001f)
        assertEquals(0f, offset.y, 0.001f)

        val (clampedLow, _) = ReaderZoom.zoomAround(1f, Offset.Zero, Offset.Zero, Offset.Zero, 0.2f)
        assertEquals(ReaderZoom.MIN_SCALE, clampedLow, 0f)
        val (clampedHigh, _) = ReaderZoom.zoomAround(1f, Offset.Zero, Offset.Zero, Offset.Zero, 9f)
        assertEquals(ReaderZoom.MAX_SCALE, clampedHigh, 0f)
    }

    @Test
    fun doubleTapTogglesBetweenFitAndZoomed() {
        val (zoomIn, offset) = ReaderZoom.toggleDoubleTap(
            scale = 1f,
            offset = Offset.Zero,
            focus = Offset(500f, 400f),
            center = Offset(400f, 400f),
        )
        assertEquals(ReaderZoom.DOUBLE_TAP_SCALE, zoomIn, 0f)
        assertTrue(offset.x < 0f)
        val (zoomOut, resetOffset) = ReaderZoom.toggleDoubleTap(
            scale = zoomIn,
            offset = offset,
            focus = Offset(500f, 400f),
            center = Offset(400f, 400f),
        )
        assertEquals(1f, zoomOut, 0f)
        assertEquals(Offset.Zero, resetOffset)
    }

    @Test
    fun clampOffsetBoundsPanToOverflowingContentOnly() {
        val content = Size(1600f, 800f)
        val clamped = ReaderZoom.clampOffset(Offset(900f, -500f), content, 800f, 1600f)
        assertEquals(Offset(400f, 0f), clamped)
        val inverted = ReaderZoom.clampOffset(Offset(-900f, 500f), content, 800f, 1600f)
        assertEquals(Offset(-400f, 0f), inverted)
        assertEquals(Offset.Zero, ReaderZoom.clampOffset(Offset(50f, 50f), Size(800f, 1600f), 800f, 1600f))
    }
}
