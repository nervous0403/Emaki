package com.emaki.feature.reader

import android.graphics.Bitmap
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.emaki.core.common.result.AppError
import com.emaki.core.designsystem.components.FolioButton
import com.emaki.core.designsystem.components.FolioButtonVariant
import com.emaki.core.designsystem.components.FolioEmptyState
import com.emaki.core.designsystem.icons.FolioIcons
import com.emaki.core.designsystem.theme.EmakiReaderTheme
import com.emaki.core.designsystem.theme.FolioTheme
import com.emaki.core.designsystem.theme.FolioTypography
import com.emaki.core.designsystem.theme.hairlineBorder
import com.emaki.domain.reader.ReaderPage
import com.emaki.domain.settings.PageScaleMode
import com.emaki.domain.settings.PageTurnAnimation
import com.emaki.domain.settings.ReadingDirection
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop

@Composable
fun ReaderScreen(
    state: ReaderUiState,
    actions: ReaderActions,
    modifier: Modifier = Modifier,
) {
    EmakiReaderTheme {
        val colors = FolioTheme.colors
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(colors.background)
                .testTag("reader_screen"),
        ) {
            when (val pagesState = state.pagesState) {
                ReaderPagesState.Loading -> ReaderLoadingState(onBack = actions.onBack)
                ReaderPagesState.Empty -> ReaderEmptyState(onBack = actions.onBack)
                is ReaderPagesState.Error -> ReaderListErrorState(
                    error = pagesState.error,
                    onRetry = actions.onRetryList,
                    onBack = actions.onBack,
                )
                is ReaderPagesState.Ready -> ReaderReadyContent(state = state, actions = actions)
            }
        }
    }
}

@Composable
private fun ReaderReadyContent(
    state: ReaderUiState,
    actions: ReaderActions,
) {
    val transition = remember { ReaderPageTransitionState() }
    val animation = state.reading.pageTurnAnimation
    var bottomHudHeightPx by remember { mutableIntStateOf(0) }
    val offlineInfo = state.offlineInfo
    var offlineBadgeVisible by remember(state.gid, state.token) { mutableStateOf(offlineInfo != null) }
    LaunchedEffect(state.gid, state.token, offlineInfo) {
        offlineBadgeVisible = offlineInfo != null
        if (offlineInfo != null) {
            delay(OFFLINE_BADGE_AUTO_HIDE_MILLIS)
            offlineBadgeVisible = false
        }
    }
    val displayKey = if (state.spreadEnabled) state.currentSpreadIndex else state.currentIndex
    val primaryReady = state.pageState as? ReaderPageUiState.Ready
    val secondaryReady = state.secondaryPageState as? ReaderPageUiState.Ready
    val displayReady: Boolean
    val displayBitmaps: List<Bitmap>
    if (state.spreadEnabled) {
        val spread = state.currentSpread
        displayReady = spread != null && primaryReady != null &&
            (spread.pages.size < 2 || secondaryReady != null)
        displayBitmaps = if (spread != null && primaryReady != null) {
            spread.displayOrder(state.reading.direction).mapNotNull { index ->
                if (index == state.currentIndex) primaryReady.bitmap else secondaryReady?.bitmap
            }
        } else {
            emptyList()
        }
    } else {
        displayReady = primaryReady != null
        displayBitmaps = listOfNotNull(primaryReady?.bitmap)
    }
    val currentSnapshot = if (displayReady && displayBitmaps.isNotEmpty()) {
        ReaderFrameSnapshot(
            key = displayKey,
            bitmaps = displayBitmaps,
            spread = state.spreadEnabled,
            direction = state.reading.direction,
        )
    } else {
        null
    }
    SideEffect {
        if (!ReaderGestures.usesTransitionOverlay(animation)) {
            transition.clearOverlay()
            transition.lastKey = displayKey
            if (currentSnapshot != null) transition.committed = currentSnapshot
            return@SideEffect
        }
        if (displayKey != transition.lastKey) {
            val previous = transition.committed
            transition.lastKey = displayKey
            if (previous != null && previous.key != displayKey) {
                transition.outgoing = previous
                transition.incoming = null
                transition.targetKey = displayKey
                transition.progress = 0f
            } else {
                transition.clearOverlay()
            }
        }
        val pageError = state.pageState is ReaderPageUiState.Error ||
            (state.spreadEnabled && state.secondaryPageState is ReaderPageUiState.Error)
        if (pageError && transition.targetKey == displayKey) {
            transition.clearOverlay()
        }
        if (currentSnapshot != null) {
            transition.committed = currentSnapshot
            if (transition.targetKey == displayKey && transition.outgoing != null && transition.incoming == null) {
                transition.incoming = currentSnapshot
            }
        }
    }
    val transitionTargetKey = transition.targetKey
    val transitionIncoming = transition.incoming
    LaunchedEffect(transitionTargetKey, transitionIncoming) {
        if (transitionTargetKey == null || transitionIncoming == null) return@LaunchedEffect
        val animatable = Animatable(0f)
        animatable.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing),
        ) {
            transition.progress = value
        }
        if (transition.targetKey == transitionTargetKey && transition.incoming === transitionIncoming) {
            transition.clearOverlay()
        }
    }
    val transitionOutgoing = transition.outgoing
    Box(modifier = Modifier.fillMaxSize()) {
        if (state.spreadEnabled) {
            ReaderSpreadPager(state = state, actions = actions)
        } else {
            ReaderPager(state = state, actions = actions)
        }
        if (transitionOutgoing != null && ReaderGestures.usesTransitionOverlay(animation)) {
            ReaderPageTransitionOverlay(
                outgoing = transitionOutgoing,
                incoming = transitionIncoming,
                animation = animation,
                progress = { transition.progress },
                vertical = ReaderGestures.isVertical(state.reading.pageTurningMode),
                scaleMode = state.reading.scaleMode,
                rtl = state.reading.direction == ReadingDirection.RIGHT_TO_LEFT,
                background = FolioTheme.colors.background,
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("reader_transition_overlay"),
            )
        }

        val dimAlpha = ReaderDisplayPolicy.overlayAlpha(state.reading.brightnessPercent)
        if (dimAlpha > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = dimAlpha)),
            )
        }

        if (state.isLastPage && state.overlay == null && !state.guideVisible) {
            ReaderEndNotice(
                text = stringResource(R.string.reader_end_notice, state.pageCount),
                hudVisible = state.hudVisible,
                bottomClearance = if (state.spreadEnabled) 196.dp else 150.dp,
            )
        }

        if (offlineBadgeVisible && offlineInfo != null) {
            ReaderOfflineBadge(info = offlineInfo)
        }

        if (state.hasFirstFrameOnlyAnimation) {
            ReaderAnimationFallbackBadge(
                modifier = Modifier.padding(
                    top = if (offlineBadgeVisible && offlineInfo != null) 36.dp else 0.dp,
                ),
            )
        }

        if (state.hudVisible) {
            ReaderHudTop(state = state, actions = actions)
            ReaderHudBottom(
                state = state,
                actions = actions,
                onHeightChanged = { bottomHudHeightPx = it },
            )
        }

        val notice = state.notice
        if (notice != null && state.overlay == null && !state.guideVisible) {
            ReaderNoticePill(notice = notice, onDismiss = actions.onDismissNotice)
        }

        if (state.overlay == ReaderOverlay.BRIGHTNESS) {
            ReaderBrightnessOverlay(
                state = state,
                actions = actions,
                bottomHudHeightPx = bottomHudHeightPx,
            )
        }

        if (state.guideVisible) {
            ReaderGuideOverlay(onStart = actions.onDismissGuide)
        }
    }

    when (state.overlay) {
        ReaderOverlay.SETTINGS -> ReaderSettingsSheet(state = state, actions = actions)
        ReaderOverlay.JUMP -> ReaderTocSheet(state = state, actions = actions)
        ReaderOverlay.PAGE_MENU -> ReaderPageMenuSheet(state = state, actions = actions)
        ReaderOverlay.BOOKMARK_EDITOR -> ReaderBookmarkEditorSheet(state = state, actions = actions)
        ReaderOverlay.BRIGHTNESS, null -> Unit
    }
}

@Composable
private fun ReaderPager(
    state: ReaderUiState,
    actions: ReaderActions,
) {
    val pages = state.readyPages ?: return
    val pageCount = pages.size
    val vertical = ReaderGestures.isVertical(state.reading.pageTurningMode)
    val rtl = state.reading.direction == ReadingDirection.RIGHT_TO_LEFT
    key(state.gid, state.token, vertical) {
        val pagerState = rememberPagerState(
            initialPage = state.currentIndex.coerceIn(0, (pageCount - 1).coerceAtLeast(0)),
        ) { pageCount }
        LaunchedEffect(pagerState) {
            snapshotFlow { pagerState.settledPage }.drop(1).collect { settled ->
                actions.onSeekPage(settled)
            }
        }
        LaunchedEffect(state.currentIndex) {
            val target = state.currentIndex.coerceIn(0, pageCount - 1)
            if (pagerState.currentPage != target) {
                val instant = ReaderGestures.usesInstantPagerSeek(state.reading.pageTurnAnimation)
                if (instant || abs(target - pagerState.currentPage) > 1) {
                    pagerState.scrollToPage(target)
                } else {
                    pagerState.animateScrollToPage(target)
                }
            }
        }
        val pagerModifier = Modifier
            .fillMaxSize()
            .testTag("reader_pager")
        if (vertical) {
            VerticalPager(
                state = pagerState,
                modifier = pagerModifier,
                beyondViewportPageCount = 1,
                key = { index -> index },
            ) { index ->
                val page = pages.getOrNull(index) ?: return@VerticalPager
                ReaderPageItem(
                    page = page,
                    currentIndex = state.currentIndex,
                    state = state,
                    actions = actions,
                )
            }
        } else {
            HorizontalPager(
                state = pagerState,
                modifier = pagerModifier,
                reverseLayout = rtl,
                beyondViewportPageCount = 1,
                key = { index -> index },
            ) { index ->
                val page = pages.getOrNull(index) ?: return@HorizontalPager
                ReaderPageItem(
                    page = page,
                    currentIndex = state.currentIndex,
                    state = state,
                    actions = actions,
                )
            }
        }
    }
}

@Composable
private fun ReaderPageItem(
    page: ReaderPage,
    currentIndex: Int,
    state: ReaderUiState,
    actions: ReaderActions,
    modifier: Modifier = Modifier,
) {
    val isCurrent = page.index == currentIndex
    val neighborState = state.neighborPageStates[page.index]
    val pageState: ReaderPageUiState = when {
        isCurrent && (state.pageState is ReaderPageUiState.Ready || state.pageState is ReaderPageUiState.Error) ->
            state.pageState
        neighborState != null -> neighborState
        isCurrent -> state.pageState
        else -> ReaderPageUiState.Loading
    }
    val colors = FolioTheme.colors
    var zoom by remember(page.index) { mutableFloatStateOf(1f) }
    var offset by remember(page.index) { mutableStateOf(Offset.Zero) }
    var viewport by remember(page.index) { mutableStateOf(IntSize.Zero) }
    val ready = pageState as? ReaderPageUiState.Ready
    val bitmap = ready?.bitmap
    val scaleMode = state.reading.scaleMode

    LaunchedEffect(viewport, scaleMode) {
        if (viewport != IntSize.Zero) {
            zoom = 1f
            offset = Offset.Zero
        }
    }
    LaunchedEffect(page.index, currentIndex, isCurrent, pageState, viewport, state.spreadEnabled, scaleMode) {
        if (!isCurrent &&
            viewport != IntSize.Zero &&
            pageState !is ReaderPageUiState.Ready &&
            pageState !is ReaderPageUiState.Error
        ) {
            actions.onRequestNeighborPage(page.index)
        }
    }

    val pageDescription = stringResource(
        R.string.reader_page_desc,
        page.index + 1,
        (zoom * 100f).roundToInt(),
    )
    val a11yActions = readerPageAccessibilityActions(state, actions)

    Box(
        modifier = modifier
            .fillMaxSize()
            .onSizeChanged { viewport = it }
            .testTag("reader_page_${page.index}")
            .semantics {
                contentDescription = pageDescription
                customActions = a11yActions
            }
            .pointerInput(
                page.index,
                isCurrent,
                state.overlay,
                state.guideVisible,
                state.reading.direction,
                bitmap?.width,
                bitmap?.height,
                viewport.width,
                viewport.height,
                scaleMode,
            ) {
                if (!isCurrent) return@pointerInput
                detectTapGestures(
                    onTap = { position ->
                        if (state.overlay == null && !state.guideVisible) {
                            actions.onTapZone(ReaderGestures.tapZone(position.x, size.width.toFloat()))
                        }
                    },
                    onDoubleTap = { position ->
                        if (bitmap == null || state.overlay != null || state.guideVisible) return@detectTapGestures
                        val viewportWidth = size.width.toFloat()
                        val viewportHeight = size.height.toFloat()
                        val base = ReaderDisplayPolicy.baseScale(
                            scaleMode,
                            viewportWidth,
                            viewportHeight,
                            bitmap.width.toFloat(),
                            bitmap.height.toFloat(),
                        )
                        val center = Offset(viewportWidth / 2f, viewportHeight / 2f)
                        val (newZoom, around) = ReaderZoom.toggleDoubleTap(zoom, offset, position, center)
                        val content = ReaderZoom.contentSize(
                            base,
                            newZoom,
                            bitmap.width.toFloat(),
                            bitmap.height.toFloat(),
                        )
                        zoom = newZoom
                        offset = if (newZoom <= ReaderZoom.MIN_SCALE) {
                            Offset.Zero
                        } else {
                            ReaderZoom.clampOffset(around, content, viewportWidth, viewportHeight)
                        }
                    },
                    onLongPress = {
                        if (isCurrent && state.overlay == null && !state.guideVisible) {
                            actions.onOpenPageMenu()
                        }
                    },
                )
            }
            .pointerInput(
                page.index,
                isCurrent,
                bitmap?.width,
                bitmap?.height,
                scaleMode,
                state.overlay,
                state.guideVisible,
            ) {
                if (!isCurrent || bitmap == null || state.overlay != null || state.guideVisible) {
                    return@pointerInput
                }
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    var zoomGesture = false
                    do {
                        val event = awaitPointerEvent()
                        val pressed = event.changes.count { it.pressed }
                        val zoomChange = event.calculateZoom()
                        val panChange = event.calculatePan()
                        val centroid = event.calculateCentroid(useCurrent = false)
                        val viewportWidth = size.width.toFloat()
                        val viewportHeight = size.height.toFloat()
                        val base = ReaderDisplayPolicy.baseScale(
                            scaleMode,
                            viewportWidth,
                            viewportHeight,
                            bitmap.width.toFloat(),
                            bitmap.height.toFloat(),
                        )
                        if (pressed >= 2 || zoomChange != 1f) {
                            zoomGesture = true
                            val targetScale = ReaderZoom.clampScale(zoom * zoomChange)
                            val (newZoom, around) = ReaderZoom.zoomAround(
                                scale = zoom,
                                offset = offset,
                                focus = centroid,
                                center = Offset(viewportWidth / 2f, viewportHeight / 2f),
                                targetScale = targetScale,
                            )
                            val content = ReaderZoom.contentSize(
                                base,
                                newZoom,
                                bitmap.width.toFloat(),
                                bitmap.height.toFloat(),
                            )
                            zoom = newZoom
                            offset = ReaderZoom.clampOffset(around + panChange, content, viewportWidth, viewportHeight)
                            event.changes.forEach { change ->
                                if (change.positionChanged()) change.consume()
                            }
                        } else if (pressed == 1) {
                            val content = ReaderZoom.contentSize(
                                base,
                                zoom,
                                bitmap.width.toFloat(),
                                bitmap.height.toFloat(),
                            )
                            val max = ReaderZoom.maxOffset(content, viewportWidth, viewportHeight)
                            val canPan = max.x > 0.5f || max.y > 0.5f
                            if ((zoomGesture || canPan) && panChange != Offset.Zero) {
                                offset = ReaderZoom.clampOffset(offset + panChange, content, viewportWidth, viewportHeight)
                                event.changes.forEach { change ->
                                    if (change.positionChanged()) change.consume()
                                }
                            }
                        }
                    } while (event.changes.any { it.pressed })
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        when (pageState) {
            ReaderPageUiState.Loading -> if (isCurrent) {
                Column(
                    modifier = Modifier.testTag("reader_page_loading"),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    CircularProgressIndicator(
                        color = colors.primary,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(26.dp),
                    )
                    Text(
                        text = stringResource(R.string.reader_loading_page, page.index + 1),
                        style = FolioTypography.Meta,
                        color = colors.textSecondary,
                    )
                }
            }
            is ReaderPageUiState.Ready -> {
                val pageBitmap = pageState.bitmap
                val animation = pageState.animation
                val imageBitmap = remember(pageBitmap) { pageBitmap.asImageBitmap() }
                val animationFrame = if (animation != null) {
                    rememberAnimatedDrawableFrame(animation, state.animationPlaying)
                } else {
                    null
                }
                Canvas(modifier = Modifier.fillMaxSize()) {
                    if (size.width <= 0f || size.height <= 0f) return@Canvas
                    val base = ReaderDisplayPolicy.baseScale(
                        scaleMode,
                        size.width,
                        size.height,
                        pageBitmap.width.toFloat(),
                        pageBitmap.height.toFloat(),
                    )
                    val content = ReaderZoom.contentSize(
                        base,
                        zoom,
                        pageBitmap.width.toFloat(),
                        pageBitmap.height.toFloat(),
                    )
                    val left = (size.width - content.width) / 2f + offset.x
                    val top = (size.height - content.height) / 2f + offset.y
                    if (animation != null && animationFrame != null) {
                        animationFrame.value
                        drawAnimatedDrawable(
                            drawable = animation.image,
                            dst = Rect(
                                left = left,
                                top = top,
                                right = left + content.width,
                                bottom = top + content.height,
                            ),
                        )
                    } else {
                        drawImage(
                            image = imageBitmap,
                            srcOffset = IntOffset.Zero,
                            srcSize = IntSize(pageBitmap.width, pageBitmap.height),
                            dstOffset = IntOffset(left.roundToInt(), top.roundToInt()),
                            dstSize = IntSize(
                                content.width.roundToInt().coerceAtLeast(1),
                                content.height.roundToInt().coerceAtLeast(1),
                            ),
                            filterQuality = FilterQuality.Medium,
                        )
                    }
                }
            }
            is ReaderPageUiState.Error -> if (isCurrent) {
                ReaderErrorPanel(
                    title = stringResource(R.string.reader_error_page_title),
                    error = pageState.error,
                    onRetry = actions.onRetryPage,
                    onExit = actions.onBack,
                    modifier = Modifier
                        .padding(horizontal = 28.dp)
                        .testTag("reader_page_error"),
                    retryTag = "reader_page_retry",
                    exitTag = "reader_page_exit",
                )
            }
        }
    }
}

@Composable
private fun ReaderSpreadPager(
    state: ReaderUiState,
    actions: ReaderActions,
) {
    val pages = state.readyPages ?: return
    val pageCount = pages.size
    val spreadCount = ReaderSpreadPlanner.spreadCount(pageCount)
    if (spreadCount <= 0) return
    val rtl = state.reading.direction == ReadingDirection.RIGHT_TO_LEFT
    val currentSpread = ReaderSpreadPlanner.spreadIndexOfPage(state.currentIndex, pageCount)
    key(state.gid, state.token, "spread") {
        val pagerState = rememberPagerState(
            initialPage = currentSpread.coerceIn(0, spreadCount - 1),
        ) { spreadCount }
        LaunchedEffect(pagerState) {
            snapshotFlow { pagerState.settledPage }.drop(1).collect { settled ->
                val spread = ReaderSpreadPlanner.spreadAt(settled, pageCount) ?: return@collect
                actions.onSeekPage(spread.startIndex)
            }
        }
        LaunchedEffect(state.currentIndex, spreadCount) {
            val target = ReaderSpreadPlanner.spreadIndexOfPage(state.currentIndex, pageCount)
                .coerceIn(0, spreadCount - 1)
            if (pagerState.currentPage != target) {
                val instant = ReaderGestures.usesInstantPagerSeek(state.reading.pageTurnAnimation)
                if (instant || abs(target - pagerState.currentPage) > 1) {
                    pagerState.scrollToPage(target)
                } else {
                    pagerState.animateScrollToPage(target)
                }
            }
        }
        HorizontalPager(
            state = pagerState,
            modifier = Modifier
                .fillMaxSize()
                .testTag("reader_pager"),
            reverseLayout = rtl,
            beyondViewportPageCount = 1,
            key = { index -> index },
        ) { spreadIndex ->
            val spread = ReaderSpreadPlanner.spreadAt(spreadIndex, pageCount) ?: return@HorizontalPager
            ReaderSpreadItem(
                spread = spread,
                state = state,
                actions = actions,
                isCurrentSpread = spread.contains(state.currentIndex),
            )
        }
    }
}

@Composable
private fun ReaderSpreadItem(
    spread: ReaderSpread,
    state: ReaderUiState,
    actions: ReaderActions,
    isCurrentSpread: Boolean,
) {
    val colors = FolioTheme.colors
    val density = LocalDensity.current
    val pages = state.readyPages ?: return
    val direction = state.reading.direction
    val displayOrder = spread.displayOrder(direction)
    var stageSize by remember { mutableStateOf(IntSize.Zero) }
    var zoom by remember(spread.startIndex) { mutableFloatStateOf(1f) }
    var offset by remember(spread.startIndex) { mutableStateOf(Offset.Zero) }

    val primaryState = if (isCurrentSpread) {
        state.pageState
    } else {
        state.neighborPageStates[spread.startIndex]
    }
    val secondaryState = if (isCurrentSpread) {
        state.secondaryPageState
    } else {
        spread.pages.getOrNull(1)?.let { state.neighborPageStates[it] }
    }
    val primaryBitmap = (primaryState as? ReaderPageUiState.Ready)?.bitmap
    val secondaryBitmap = (secondaryState as? ReaderPageUiState.Ready)?.bitmap
    val interactive = isCurrentSpread && state.overlay == null && !state.guideVisible

    LaunchedEffect(
        spread.startIndex,
        state.currentIndex,
        isCurrentSpread,
        stageSize,
        state.reading.scaleMode,
        state.spreadEnabled,
        primaryState,
        secondaryState,
    ) {
        if (isCurrentSpread || stageSize == IntSize.Zero) return@LaunchedEffect
        spread.pages.forEach { pageIndex ->
            val pageState = state.neighborPageStates[pageIndex]
            if (pageState !is ReaderPageUiState.Ready && pageState !is ReaderPageUiState.Error) {
                actions.onRequestNeighborPage(pageIndex)
            }
        }
    }

    fun stateForPage(index: Int): ReaderPageUiState? = when {
        isCurrentSpread && index == state.currentIndex -> primaryState
        isCurrentSpread && index == state.secondaryPageIndex -> secondaryState
        isCurrentSpread -> null
        else -> state.neighborPageStates[index]
    }

    fun bitmapForPage(index: Int): Bitmap? = (stateForPage(index) as? ReaderPageUiState.Ready)?.bitmap

    val frames = remember(
        stageSize,
        displayOrder,
        state.currentIndex,
        state.secondaryPageIndex,
        primaryBitmap,
        secondaryBitmap,
    ) {
        val sizes = displayOrder.map { index ->
            bitmapForPage(index)?.let { Size(it.width.toFloat(), it.height.toFloat()) }
                ?: ReaderSpreadLayout.FALLBACK_PAGE_SIZE
        }
        ReaderSpreadLayout.pageFrames(
            viewportWidth = stageSize.width.toFloat(),
            viewportHeight = stageSize.height.toFloat(),
            pageSizes = sizes,
        )
    }
    val contentSize = remember(frames) {
        if (frames.isEmpty()) {
            Size.Zero
        } else {
            Size(
                width = frames.maxOf { it.right } - frames.minOf { it.left },
                height = frames.maxOf { it.bottom } - frames.minOf { it.top },
            )
        }
    }

    val gestureKeys: Array<Any?> = arrayOf(
        spread.startIndex,
        interactive,
        direction,
        state.currentIndex,
        state.secondaryPageIndex,
        primaryBitmap,
        secondaryBitmap,
        contentSize,
    )

    val tapModifier = if (interactive) {
        Modifier.pointerInput(*gestureKeys) {
            detectTapGestures(
                onTap = { position ->
                    actions.onTapZone(ReaderGestures.tapZone(position.x, size.width.toFloat()))
                },
                onDoubleTap = { position ->
                    val viewportWidth = size.width.toFloat()
                    val viewportHeight = size.height.toFloat()
                    if (viewportWidth <= 0f || viewportHeight <= 0f || contentSize.width <= 0f) {
                        return@detectTapGestures
                    }
                    val center = Offset(viewportWidth / 2f, viewportHeight / 2f)
                    val (newZoom, around) = ReaderZoom.toggleDoubleTap(zoom, offset, position, center)
                    zoom = newZoom
                    offset = if (newZoom <= ReaderZoom.MIN_SCALE) {
                        Offset.Zero
                    } else {
                        val content = ReaderZoom.contentSize(
                            baseScale = 1f,
                            zoom = newZoom,
                            imageWidth = contentSize.width,
                            imageHeight = contentSize.height,
                        )
                        ReaderZoom.clampOffset(around, content, viewportWidth, viewportHeight)
                    }
                },
                onLongPress = { actions.onOpenPageMenu() },
            )
        }
    } else {
        Modifier
    }

    val pinchModifier = if (interactive) {
        Modifier.pointerInput(*gestureKeys) {
            if (contentSize.width <= 0f || contentSize.height <= 0f) return@pointerInput
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false)
                var zoomGesture = false
                do {
                    val event = awaitPointerEvent()
                    val pressed = event.changes.count { it.pressed }
                    val zoomChange = event.calculateZoom()
                    val panChange = event.calculatePan()
                    val centroid = event.calculateCentroid(useCurrent = false)
                    val viewportWidth = size.width.toFloat()
                    val viewportHeight = size.height.toFloat()
                    val center = Offset(viewportWidth / 2f, viewportHeight / 2f)
                    if (pressed >= 2 || zoomChange != 1f) {
                        zoomGesture = true
                        val targetScale = ReaderZoom.clampScale(zoom * zoomChange)
                        val (newZoom, around) = ReaderZoom.zoomAround(
                            scale = zoom,
                            offset = offset,
                            focus = centroid,
                            center = center,
                            targetScale = targetScale,
                        )
                        val content = ReaderZoom.contentSize(
                            baseScale = 1f,
                            zoom = newZoom,
                            imageWidth = contentSize.width,
                            imageHeight = contentSize.height,
                        )
                        zoom = newZoom
                        offset = ReaderZoom.clampOffset(around + panChange, content, viewportWidth, viewportHeight)
                        event.changes.forEach { change ->
                            if (change.positionChanged()) change.consume()
                        }
                    } else if (pressed == 1) {
                        val content = ReaderZoom.contentSize(
                            baseScale = 1f,
                            zoom = zoom,
                            imageWidth = contentSize.width,
                            imageHeight = contentSize.height,
                        )
                        val max = ReaderZoom.maxOffset(content, viewportWidth, viewportHeight)
                        val canPan = max.x > 0.5f || max.y > 0.5f
                        if ((zoomGesture || canPan) && panChange != Offset.Zero) {
                            offset = ReaderZoom.clampOffset(offset + panChange, content, viewportWidth, viewportHeight)
                            event.changes.forEach { change ->
                                if (change.positionChanged()) change.consume()
                            }
                        }
                    }
                } while (event.changes.any { it.pressed })
            }
        }
    } else {
        Modifier
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .drawBehind {
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0xFF17140F), colors.background),
                        center = Offset(size.width * 0.5f, 0f),
                        radius = max(size.width * 0.9f, size.height * 0.8f) * 1.2f,
                    ),
                )
            }
            .onSizeChanged { stageSize = it }
            .testTag("reader_spread_${spread.startIndex}")
            .then(tapModifier)
            .then(pinchModifier),
        contentAlignment = Alignment.Center,
    ) {
        if (frames.isNotEmpty() && stageSize.width > 0 && stageSize.height > 0) {
            val zoomPercent = (zoom * 100f).roundToInt()
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = zoom
                        scaleY = zoom
                        translationX = offset.x
                        translationY = offset.y
                        transformOrigin = TransformOrigin.Center
                    },
            ) {
                displayOrder.forEachIndexed { position, index ->
                    val frame = frames.getOrNull(position) ?: return@forEachIndexed
                    val widthDp = with(density) { frame.width.toDp() }
                    val heightDp = with(density) { frame.height.toDp() }
                    SpreadPageBox(
                        page = pageAt(pages, index),
                        readiness = stateForPage(index),
                        activeSpread = isCurrentSpread,
                        secondaryTags = index != state.currentIndex,
                        zoomPercent = zoomPercent,
                        state = state,
                        actions = actions,
                        modifier = Modifier
                            .offset { IntOffset(frame.left.roundToInt(), frame.top.roundToInt()) }
                            .size(width = widthDp, height = heightDp),
                    )
                }
            }
        }
    }
}

@Composable
private fun SpreadPageBox(
    page: ReaderPage,
    readiness: ReaderPageUiState?,
    activeSpread: Boolean,
    secondaryTags: Boolean,
    zoomPercent: Int,
    state: ReaderUiState,
    actions: ReaderActions,
    modifier: Modifier = Modifier,
) {
    val colors = FolioTheme.colors
    val description = stringResource(R.string.reader_page_desc, page.index + 1, zoomPercent)
    val a11yActions = readerPageAccessibilityActions(state, actions)
    Box(
        modifier = modifier
            .testTag("reader_page_${page.index}")
            .semantics {
                contentDescription = description
                customActions = a11yActions
            },
        contentAlignment = Alignment.Center,
    ) {
        when (readiness) {
            null -> Unit
            ReaderPageUiState.Loading -> if (activeSpread) {
                Column(
                    modifier = Modifier.testTag(
                        if (secondaryTags) "reader_page_loading_secondary" else "reader_page_loading",
                    ),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    CircularProgressIndicator(
                        color = colors.primary,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(24.dp),
                    )
                    Text(
                        text = stringResource(R.string.reader_loading_page, page.index + 1),
                        style = FolioTypography.Meta,
                        color = colors.textSecondary,
                    )
                }
            }
            is ReaderPageUiState.Ready -> {
                val pageBitmap = readiness.bitmap
                val animation = readiness.animation
                val imageBitmap = remember(pageBitmap) { pageBitmap.asImageBitmap() }
                val animationFrame = if (animation != null) {
                    rememberAnimatedDrawableFrame(animation, state.animationPlaying)
                } else {
                    null
                }
                Canvas(modifier = Modifier.fillMaxSize()) {
                    if (size.width <= 0f || size.height <= 0f) return@Canvas
                    if (animation != null && animationFrame != null) {
                        animationFrame.value
                        drawAnimatedDrawable(
                            drawable = animation.image,
                            dst = Rect(0f, 0f, size.width, size.height),
                        )
                    } else {
                        drawImage(
                            image = imageBitmap,
                            srcOffset = IntOffset.Zero,
                            srcSize = IntSize(pageBitmap.width, pageBitmap.height),
                            dstOffset = IntOffset.Zero,
                            dstSize = IntSize(
                                size.width.roundToInt().coerceAtLeast(1),
                                size.height.roundToInt().coerceAtLeast(1),
                            ),
                            filterQuality = FilterQuality.Medium,
                        )
                    }
                }
            }
            is ReaderPageUiState.Error -> if (activeSpread) {
                ReaderErrorPanel(
                    title = stringResource(R.string.reader_error_page_title),
                    error = readiness.error,
                    onRetry = actions.onRetryPage,
                    onExit = actions.onBack,
                    modifier = Modifier
                        .padding(horizontal = 12.dp)
                        .testTag(if (secondaryTags) "reader_page_error_secondary" else "reader_page_error"),
                    retryTag = if (secondaryTags) "reader_page_retry_secondary" else "reader_page_retry",
                    exitTag = if (secondaryTags) "reader_page_exit_secondary" else "reader_page_exit",
                )
            }
        }
    }
}

private fun pageAt(pages: List<ReaderPage>, index: Int): ReaderPage =
    pages.firstOrNull { it.index == index } ?: ReaderPage(index = index)

private const val OFFLINE_BADGE_AUTO_HIDE_MILLIS = 3_000L

private class ReaderFrameSnapshot(
    val key: Int,
    val bitmaps: List<Bitmap>,
    val spread: Boolean,
    val direction: ReadingDirection,
)

private class ReaderPageTransitionState {
    var lastKey: Int = Int.MIN_VALUE
    var committed: ReaderFrameSnapshot? = null
    var outgoing by mutableStateOf<ReaderFrameSnapshot?>(null)
    var incoming by mutableStateOf<ReaderFrameSnapshot?>(null)
    var targetKey by mutableStateOf<Int?>(null)
    var progress by mutableFloatStateOf(0f)

    fun clearOverlay() {
        outgoing = null
        incoming = null
        targetKey = null
        progress = 0f
    }
}

/**
 * Full-screen transition overlay for COVER/PUSH: it paints an opaque background, the outgoing
 * page and (once ready) the incoming page, so the animation is independent of page loading and
 * pager scrolling.
 */
@Composable
private fun ReaderPageTransitionOverlay(
    outgoing: ReaderFrameSnapshot,
    incoming: ReaderFrameSnapshot?,
    animation: PageTurnAnimation,
    progress: () -> Float,
    vertical: Boolean,
    scaleMode: PageScaleMode,
    rtl: Boolean,
    background: Color,
    modifier: Modifier = Modifier,
) {
    val outgoingImages = remember(outgoing) { outgoing.bitmaps.map { it.asImageBitmap() } }
    val incomingImages = remember(incoming) {
        incoming?.bitmaps?.map { it.asImageBitmap() } ?: emptyList()
    }
    Canvas(modifier = modifier) {
        if (size.width <= 0f || size.height <= 0f) return@Canvas
        drawRect(color = background, size = size)
        val fraction = progress().coerceIn(0f, 1f)
        val incomingSnapshot = incoming
        val horizontal = !vertical
        val sign = if (vertical) 1f else if (rtl) -1f else 1f
        when (animation) {
            PageTurnAnimation.COVER -> {
                drawPageSlab(outgoing, outgoingImages, scaleMode, background, 0f, 0f)
                if (incomingSnapshot != null && incomingImages.isNotEmpty()) {
                    val dx = if (horizontal) sign * (1f - fraction) * size.width else 0f
                    val dy = if (!horizontal) (1f - fraction) * size.height else 0f
                    val shadow = 16.dp.toPx()
                    val shadowAlpha = 0.28f * (1f - fraction) + 0.04f
                    when {
                        horizontal && dx > 0f -> drawRect(
                            color = Color.Black.copy(alpha = shadowAlpha),
                            topLeft = Offset(dx - shadow, 0f),
                            size = Size(shadow, size.height),
                        )
                        horizontal && dx < 0f -> drawRect(
                            color = Color.Black.copy(alpha = shadowAlpha),
                            topLeft = Offset(dx + size.width, 0f),
                            size = Size(shadow, size.height),
                        )
                        !horizontal && dy > 0f -> drawRect(
                            color = Color.Black.copy(alpha = shadowAlpha),
                            topLeft = Offset(0f, dy - shadow),
                            size = Size(size.width, shadow),
                        )
                    }
                    drawPageSlab(incomingSnapshot, incomingImages, scaleMode, background, dx, dy)
                }
            }
            PageTurnAnimation.PUSH -> {
                val oldDx = if (horizontal) -sign * fraction * size.width else 0f
                val oldDy = if (!horizontal) -fraction * size.height else 0f
                drawPageSlab(outgoing, outgoingImages, scaleMode, background, oldDx, oldDy)
                if (incomingSnapshot != null && incomingImages.isNotEmpty()) {
                    val newDx = if (horizontal) sign * (1f - fraction) * size.width else 0f
                    val newDy = if (!horizontal) (1f - fraction) * size.height else 0f
                    drawPageSlab(incomingSnapshot, incomingImages, scaleMode, background, newDx, newDy)
                }
            }
            else -> drawPageSlab(outgoing, outgoingImages, scaleMode, background, 0f, 0f)
        }
    }
}

private fun DrawScope.drawPageSlab(
    snapshot: ReaderFrameSnapshot,
    images: List<ImageBitmap>,
    scaleMode: PageScaleMode,
    background: Color,
    dx: Float,
    dy: Float,
) {
    if (images.isEmpty()) return
    val viewportWidth = size.width
    val viewportHeight = size.height
    if (viewportWidth <= 0f || viewportHeight <= 0f) return
    withTransform({
        translate(dx, dy)
        clipRect(0f, 0f, viewportWidth, viewportHeight)
    }) {
        drawRect(color = background, size = Size(viewportWidth, viewportHeight))
        if (snapshot.spread) {
            val sizes = snapshot.bitmaps.map { Size(it.width.toFloat(), it.height.toFloat()) }
            val frames = ReaderSpreadLayout.pageFrames(viewportWidth, viewportHeight, sizes)
            frames.forEachIndexed { index, frame ->
                val image = images.getOrNull(index) ?: return@forEachIndexed
                drawFrameImage(image, frame)
            }
        } else {
            val bitmap = snapshot.bitmaps.firstOrNull() ?: return@withTransform
            if (bitmap.width <= 0 || bitmap.height <= 0) return@withTransform
            val base = ReaderDisplayPolicy.baseScale(
                scaleMode,
                viewportWidth,
                viewportHeight,
                bitmap.width.toFloat(),
                bitmap.height.toFloat(),
            )
            val contentWidth = bitmap.width * base
            val contentHeight = bitmap.height * base
            val left = (viewportWidth - contentWidth) / 2f
            val top = (viewportHeight - contentHeight) / 2f
            drawFrameImage(
                image = images.first(),
                rect = Rect(left, top, left + contentWidth, top + contentHeight),
            )
        }
    }
}

private fun DrawScope.drawFrameImage(image: ImageBitmap, rect: Rect) {
    drawImage(
        image = image,
        srcOffset = IntOffset.Zero,
        srcSize = IntSize(image.width, image.height),
        dstOffset = IntOffset(rect.left.roundToInt(), rect.top.roundToInt()),
        dstSize = IntSize(
            rect.width.roundToInt().coerceAtLeast(1),
            rect.height.roundToInt().coerceAtLeast(1),
        ),
        filterQuality = FilterQuality.Medium,
    )
}

/** TalkBack equivalents for reader gestures: page turn, HUD toggle and page menu. */
@Composable
private fun readerPageAccessibilityActions(
    state: ReaderUiState,
    actions: ReaderActions,
): List<CustomAccessibilityAction> {
    val previousLabel = stringResource(R.string.reader_a11y_previous)
    val nextLabel = stringResource(R.string.reader_a11y_next)
    val hudLabel = stringResource(R.string.reader_a11y_toggle_hud)
    val menuLabel = stringResource(R.string.reader_a11y_page_menu)
    return buildList {
        if (!state.isFirstPage) {
            add(
                CustomAccessibilityAction(previousLabel) {
                    actions.onPreviousPage()
                    true
                },
            )
        }
        if (!state.isLastPage) {
            add(
                CustomAccessibilityAction(nextLabel) {
                    actions.onNextPage()
                    true
                },
            )
        }
        add(
            CustomAccessibilityAction(hudLabel) {
                actions.onToggleHud()
                true
            },
        )
        add(
            CustomAccessibilityAction(menuLabel) {
                actions.onOpenPageMenu()
                true
            },
        )
    }
}

@Composable
private fun ReaderLoadingState(onBack: () -> Unit) {
    val colors = FolioTheme.colors
    Box(
        modifier = Modifier
            .fillMaxSize()
            .testTag("reader_list_loading"),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            CircularProgressIndicator(
                color = colors.primary,
                strokeWidth = 2.dp,
                modifier = Modifier.size(26.dp),
            )
            Text(
                text = stringResource(R.string.reader_loading_pages),
                style = FolioTypography.Meta,
                color = colors.textSecondary,
            )
        }
        ReaderBackCircle(
            onClick = onBack,
            modifier = Modifier
                .align(Alignment.TopStart)
                .statusBarsPadding()
                .padding(14.dp),
        )
    }
}

@Composable
private fun ReaderEmptyState(onBack: () -> Unit) {
    Box(modifier = Modifier.fillMaxSize()) {
        FolioEmptyState(
            icon = FolioIcons.Book,
            title = stringResource(R.string.reader_empty_title),
            message = stringResource(R.string.reader_empty_message),
            actionLabel = stringResource(R.string.reader_exit),
            onAction = onBack,
            modifier = Modifier
                .align(Alignment.Center)
                .testTag("reader_empty"),
        )
        ReaderBackCircle(
            onClick = onBack,
            modifier = Modifier
                .align(Alignment.TopStart)
                .statusBarsPadding()
                .padding(14.dp),
        )
    }
}

@Composable
private fun ReaderListErrorState(
    error: AppError,
    onRetry: () -> Unit,
    onBack: () -> Unit,
) {
    Box(modifier = Modifier.fillMaxSize()) {
        ReaderErrorPanel(
            title = stringResource(R.string.reader_error_list_title),
            error = error,
            onRetry = onRetry,
            onExit = onBack,
            modifier = Modifier
                .align(Alignment.Center)
                .padding(horizontal = 28.dp)
                .testTag("reader_list_error"),
            retryTag = "reader_list_retry",
            exitTag = "reader_list_exit",
        )
        ReaderBackCircle(
            onClick = onBack,
            modifier = Modifier
                .align(Alignment.TopStart)
                .statusBarsPadding()
                .padding(14.dp),
        )
    }
}

@Composable
internal fun ReaderErrorPanel(
    title: String,
    error: AppError,
    onRetry: () -> Unit,
    onExit: () -> Unit,
    modifier: Modifier = Modifier,
    retryTag: String,
    exitTag: String,
) {
    val colors = FolioTheme.colors
    val shape = RoundedCornerShape(20.dp)
    Column(
        modifier = modifier
            .clip(shape)
            .background(colors.surface)
            .hairlineBorder(colors.border, shape)
            .padding(horizontal = 22.dp, vertical = 22.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(
            imageVector = FolioIcons.Info,
            contentDescription = null,
            tint = colors.rose,
            modifier = Modifier.size(34.dp),
        )
        Text(
            text = title,
            style = FolioTypography.Section,
            color = colors.text,
            textAlign = TextAlign.Center,
        )
        Text(
            text = stringResource(error.readerMessageRes()),
            style = FolioTypography.Meta,
            color = colors.textSecondary,
            textAlign = TextAlign.Center,
        )
        Row(
            modifier = Modifier.padding(top = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FolioButton(
                text = stringResource(R.string.reader_retry),
                onClick = onRetry,
                variant = FolioButtonVariant.Primary,
                modifier = Modifier.testTag(retryTag),
            )
            FolioButton(
                text = stringResource(R.string.reader_exit),
                onClick = onExit,
                variant = FolioButtonVariant.Tonal,
                modifier = Modifier.testTag(exitTag),
            )
        }
    }
}
