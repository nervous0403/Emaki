package com.emaki.feature.reader

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.emaki.core.common.result.AppError
import com.emaki.core.designsystem.components.FOLIO_TOAST_AUTO_DISMISS_MILLIS
import com.emaki.core.designsystem.components.FolioButton
import com.emaki.core.designsystem.components.FolioSlider
import com.emaki.core.designsystem.icons.FolioIcons
import com.emaki.core.designsystem.theme.FolioColors
import com.emaki.core.designsystem.theme.FolioShapes
import com.emaki.core.designsystem.theme.FolioTheme
import com.emaki.core.designsystem.theme.FolioTouchTarget
import com.emaki.core.designsystem.theme.FolioTypography
import com.emaki.core.designsystem.theme.hairlineBorder
import com.emaki.domain.library.BookmarkColor
import com.emaki.domain.reader.ReaderOfflineInfo
import com.emaki.domain.settings.PageTurningMode
import com.emaki.domain.settings.ReadingDirection
import kotlinx.coroutines.delay
import kotlin.math.max
import kotlin.math.roundToInt

@Composable
internal fun ReaderBackCircle(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = FolioTheme.colors
    Box(
        modifier = modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(colors.glass)
            .hairlineBorder(colors.glassBorder, CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .testTag("reader_back"),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = FolioIcons.Back,
            contentDescription = stringResource(R.string.reader_back),
            tint = colors.text,
            modifier = Modifier.size(19.dp),
        )
    }
}

@Composable
internal fun BoxScope.ReaderOfflineBadge(
    info: ReaderOfflineInfo,
    modifier: Modifier = Modifier,
) {
    val colors = FolioTheme.colors
    val shape = FolioShapes.Pill
    val text = if (info.partial) {
        stringResource(R.string.reader_offline_badge_partial, info.availablePages, info.totalPages)
    } else {
        stringResource(R.string.reader_offline_badge_complete, info.totalPages)
    }
    Row(
        modifier = modifier
            .align(Alignment.TopStart)
            .statusBarsPadding()
            .padding(top = 56.dp, start = 14.dp)
            .clip(shape)
            .background(colors.glass)
            .hairlineBorder(colors.glassBorder, shape)
            .padding(horizontal = 10.dp, vertical = 5.dp)
            .testTag("reader_offline_badge"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Icon(
            imageVector = FolioIcons.Download,
            contentDescription = null,
            tint = colors.primary,
            modifier = Modifier.size(12.dp),
        )
        Text(
            text = text,
            style = FolioTypography.Mono.copy(fontSize = 10.sp, lineHeight = 14.sp),
            color = colors.textSecondary,
            maxLines = 1,
        )
    }
}

@Composable
internal fun BoxScope.ReaderAnimationFallbackBadge(
    modifier: Modifier = Modifier,
) {
    val colors = FolioTheme.colors
    val shape = FolioShapes.Pill
    Row(
        modifier = modifier
            .align(Alignment.TopStart)
            .statusBarsPadding()
            .padding(top = 56.dp, start = 14.dp)
            .clip(shape)
            .background(colors.glass)
            .hairlineBorder(colors.glassBorder, shape)
            .padding(horizontal = 10.dp, vertical = 5.dp)
            .testTag("reader_animation_fallback_badge"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Icon(
            imageVector = FolioIcons.Image,
            contentDescription = null,
            tint = colors.primary,
            modifier = Modifier.size(12.dp),
        )
        Text(
            text = stringResource(R.string.reader_animation_first_frame_only),
            style = FolioTypography.Mono.copy(fontSize = 10.sp, lineHeight = 14.sp),
            color = colors.textSecondary,
            maxLines = 1,
        )
    }
}

@Composable
internal fun BoxScope.ReaderHudTop(
    state: ReaderUiState,
    actions: ReaderActions,
) {
    val colors = FolioTheme.colors
    Row(
        modifier = Modifier
            .align(Alignment.TopCenter)
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(start = 14.dp, end = 14.dp, top = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        ReaderBackCircle(onClick = actions.onBack)
        Box(
            modifier = Modifier.weight(1f),
            contentAlignment = Alignment.CenterStart,
        ) {
            Row(
                modifier = Modifier
                    .widthIn(max = 420.dp)
                    .fillMaxWidth()
                    .height(40.dp)
                    .clip(FolioShapes.Pill)
                    .background(colors.glass)
                    .hairlineBorder(colors.glassBorder, FolioShapes.Pill)
                    .padding(horizontal = 15.dp)
                    .testTag("reader_capsule"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = state.pageTitle,
                    style = FolioTypography.TitlePhone.copy(fontSize = 13.5.sp, lineHeight = 18.sp),
                    color = colors.text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = readerIndicatorText(state),
                    style = FolioTypography.Mono.copy(fontSize = 10.5.sp, lineHeight = 14.sp, letterSpacing = 0.5.sp),
                    color = colors.textSecondary,
                    maxLines = 1,
                    modifier = Modifier.testTag("reader_page_indicator"),
                )
            }
        }
        if (state.hasPlayableAnimation) {
            ReaderHudCircle(
                icon = if (state.animationPlaying) FolioIcons.Pause else FolioIcons.Play,
                contentDescription = stringResource(
                    if (state.animationPlaying) R.string.reader_animation_pause else R.string.reader_animation_play,
                ),
                onClick = actions.onToggleAnimation,
                modifier = Modifier.testTag("reader_animation_toggle"),
            )
        }
        if (state.autoTurnToggleVisible) {
            ReaderHudCircle(
                icon = if (state.autoTurnActive) FolioIcons.Pause else FolioIcons.Play,
                contentDescription = stringResource(
                    if (state.autoTurnActive) R.string.reader_auto_turn_pause else R.string.reader_auto_turn_resume,
                ),
                onClick = actions.onToggleAutoTurn,
                active = state.autoTurnActive,
                modifier = Modifier.testTag("reader_auto_turn_toggle"),
            )
        }
        ReaderHudCircle(
            icon = FolioIcons.Bookmark,
            contentDescription = stringResource(
                if (state.bookmarked) R.string.reader_bookmark_remove else R.string.reader_bookmark_add,
            ),
            onClick = actions.onToggleBookmark,
            onLongClick = actions.onEditBookmark,
            active = state.bookmarked,
            activeTint = state.currentBookmark?.color?.let { bookmarkColor(it, FolioTheme.colors) },
            enabled = !state.bookmarkBusy,
            modifier = Modifier.testTag("reader_bookmark"),
        )
        ReaderHudCircle(
            icon = FolioIcons.More,
            contentDescription = stringResource(R.string.reader_more),
            onClick = actions.onOpenPageMenu,
            modifier = Modifier.testTag("reader_more"),
        )
    }
}

@Composable
private fun readerIndicatorText(state: ReaderUiState): String {
    val spread = state.currentSpread
    return if (spread != null && spread.isPair) {
        stringResource(
            R.string.reader_page_spread_indicator,
            spread.startPageNumber,
            spread.endPageNumber,
            state.pageCount,
        )
    } else {
        stringResource(R.string.reader_page_indicator, state.currentPageNumber, state.pageCount)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ReaderHudCircle(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    active: Boolean = false,
    activeTint: Color? = null,
    enabled: Boolean = true,
) {
    val colors = FolioTheme.colors
    val tint = activeTint ?: colors.primary
    val activeContainer = if (activeTint != null && tint != colors.primary) {
        tint.copy(alpha = 0.16f)
    } else {
        colors.primarySoft
    }
    Box(
        modifier = modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(if (active) activeContainer else colors.glass)
            .hairlineBorder(
                if (active) tint.copy(alpha = 0.4f) else colors.glassBorder,
                CircleShape,
            )
            .combinedClickable(
                enabled = enabled,
                role = Role.Button,
                onLongClick = onLongClick,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = when {
                !enabled -> colors.textSecondary.copy(alpha = 0.4f)
                active -> tint
                else -> colors.text
            },
            modifier = Modifier.size(19.dp),
        )
    }
}

internal fun bookmarkColor(color: BookmarkColor, colors: FolioColors): Color = when (color) {
    BookmarkColor.PRIMARY -> colors.primary
    BookmarkColor.AMBER -> colors.star
    BookmarkColor.PINE -> colors.pine
    BookmarkColor.SLATE -> colors.slate
    BookmarkColor.PLUM -> colors.plum
}

@Composable
internal fun BoxScope.ReaderHudBottom(
    state: ReaderUiState,
    actions: ReaderActions,
    onHeightChanged: (Int) -> Unit = {},
) {
    val colors = FolioTheme.colors
    val pageCount = state.pageCount
    if (pageCount <= 0) return
    val shape = RoundedCornerShape(20.dp)
    val spreadEnabled = state.spreadEnabled
    val spreadCount = state.spreadCount
    val currentSpread = state.currentSpreadIndex
    Column(
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .onSizeChanged { onHeightChanged(it.height) }
            .navigationBarsPadding()
            .padding(start = 14.dp, end = 14.dp, bottom = 20.dp)
            .widthIn(max = ReaderSpreadLayout.BOTTOM_BAR_MAX_WIDTH_DP.dp)
            .fillMaxWidth()
            .clip(shape)
            .background(colors.glass)
            .hairlineBorder(colors.glassBorder, shape)
            .padding(start = 15.dp, end = 15.dp, top = 13.dp, bottom = 11.dp)
            .testTag(if (spreadEnabled) "reader_spread_bottom_bar" else "reader_hud_bottom"),
    ) {
        if (spreadEnabled && state.spreadThumbsVisible) {
            ReaderSpreadThumbs(
                state = state,
                currentSpread = currentSpread,
                spreadCount = spreadCount,
                onSelectSpread = { spreadIndex ->
                    ReaderSpreadPlanner.spreadAt(spreadIndex, pageCount)?.let { spread ->
                        actions.onSeekPage(spread.startIndex)
                    }
                },
            )
            Spacer(Modifier.height(8.dp))
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = "01",
                style = FolioTypography.Mono.copy(fontSize = 10.5.sp, lineHeight = 14.sp, letterSpacing = 0.4.sp),
                color = colors.textSecondary,
                modifier = Modifier.testTag("reader_slider_start"),
            )
            ReaderSlider(
                fraction = if (spreadEnabled) {
                    ReaderSpreadPlanner.fractionForSpread(currentSpread, spreadCount)
                } else {
                    ReaderDisplayPolicy.fractionForPage(state.currentIndex, pageCount)
                },
                onCommit = { fraction ->
                    if (spreadEnabled) {
                        val spreadIndex = ReaderSpreadPlanner.spreadForFraction(fraction, spreadCount)
                        ReaderSpreadPlanner.spreadAt(spreadIndex, pageCount)?.let { spread ->
                            actions.onSeekPage(spread.startIndex)
                        }
                    } else {
                        actions.onSeekPage(ReaderDisplayPolicy.pageForFraction(fraction, pageCount))
                    }
                },
                contentDescription = stringResource(
                    R.string.reader_slider_desc,
                    state.currentPageNumber,
                    pageCount,
                ),
                modifier = Modifier
                    .weight(1f)
                    .height(FolioTouchTarget.Min)
                    .testTag("reader_slider"),
            )
            Text(
                text = pageCount.toString().padStart(2, '0'),
                style = FolioTypography.Mono.copy(fontSize = 10.5.sp, lineHeight = 14.sp, letterSpacing = 0.4.sp),
                color = colors.textSecondary,
                modifier = Modifier.testTag("reader_slider_end"),
            )
        }
        Spacer(Modifier.height(10.dp))
        HorizontalDivider(thickness = 1.dp, color = Color.White.copy(alpha = 0.08f))
        Spacer(Modifier.height(10.dp))
        if (LocalDensity.current.fontScale >= 1.5f) {
            ReaderHudToolFlow(state = state, actions = actions)
        } else {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                ReaderHudTools(state = state, actions = actions)
                Spacer(Modifier.weight(1f))
                ReaderHudNextTool(state = state, actions = actions)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReaderHudToolFlow(
    state: ReaderUiState,
    actions: ReaderActions,
) {
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        ReaderHudTools(state = state, actions = actions)
        ReaderHudNextTool(state = state, actions = actions)
    }
}

@Composable
private fun ReaderHudTools(
    state: ReaderUiState,
    actions: ReaderActions,
) {
    ReaderHudTool(
        icon = FolioIcons.List,
        label = stringResource(R.string.reader_tool_toc),
        onClick = actions.onOpenJump,
        active = state.overlay == ReaderOverlay.JUMP,
        modifier = Modifier.testTag("reader_tool_toc"),
    )
    ReaderHudTool(
        icon = FolioIcons.Sliders,
        label = stringResource(R.string.reader_tool_settings),
        onClick = actions.onOpenSettings,
        active = state.overlay == ReaderOverlay.SETTINGS,
        modifier = Modifier.testTag("reader_tool_settings"),
    )
    ReaderHudTool(
        icon = FolioIcons.Bright,
        label = stringResource(R.string.reader_tool_brightness),
        onClick = actions.onOpenBrightness,
        active = state.overlay == ReaderOverlay.BRIGHTNESS,
        modifier = Modifier.testTag("reader_tool_brightness"),
    )
}

@Composable
private fun ReaderHudNextTool(
    state: ReaderUiState,
    actions: ReaderActions,
) {
    ReaderHudTool(
        icon = readerNextArrowIcon(state.reading.pageTurningMode, state.reading.direction),
        label = stringResource(R.string.reader_tool_next),
        onClick = actions.onNextPage,
        enabled = !state.isLastPage,
        modifier = Modifier.testTag("reader_tool_next"),
    )
}

/** Next-page arrow follows the page axis and reading direction: down / left / right. */
internal fun readerNextArrowIcon(
    pageTurningMode: PageTurningMode,
    direction: ReadingDirection,
): ImageVector = when {
    ReaderGestures.isVertical(pageTurningMode) -> FolioIcons.ArrowDown
    direction == ReadingDirection.RIGHT_TO_LEFT -> FolioIcons.ArrowL
    else -> FolioIcons.ArrowR
}

@Composable
private fun ReaderHudTool(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    active: Boolean = false,
    enabled: Boolean = true,
) {
    val colors = FolioTheme.colors
    val container = if (active) colors.primarySoft else Color.White.copy(alpha = 0.06f)
    val content = when {
        !enabled -> colors.textSecondary.copy(alpha = 0.4f)
        active -> colors.barFillTo
        else -> colors.text
    }
    Row(
        modifier = modifier
            .height(FolioTouchTarget.Min)
            .clip(FolioShapes.Pill)
            .background(container)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = content,
            modifier = Modifier.size(14.dp),
        )
        Text(
            text = label,
            style = FolioTypography.Tag.copy(fontSize = 10.5.sp, lineHeight = 14.sp),
            color = content,
            maxLines = 1,
        )
    }
}

@Composable
internal fun ReaderSlider(
    fraction: Float,
    onCommit: (Float) -> Unit,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    onScrub: ((Float) -> Unit)? = null,
) {
    FolioSlider(
        fraction = fraction,
        onCommit = onCommit,
        modifier = modifier,
        contentDescription = contentDescription,
        onScrub = onScrub,
        trackColor = Color.White.copy(alpha = 0.16f),
    )
}

@Composable
internal fun BoxScope.ReaderEndNotice(
    text: String,
    hudVisible: Boolean,
    bottomClearance: Dp = 150.dp,
) {
    val colors = FolioTheme.colors
    val shape = FolioShapes.Pill
    Row(
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .navigationBarsPadding()
            .padding(bottom = if (hudVisible) bottomClearance else 28.dp)
            .clip(shape)
            .background(colors.glass)
            .hairlineBorder(colors.glassBorder, shape)
            .padding(horizontal = 14.dp, vertical = 8.dp)
            .testTag("reader_end_notice"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(
            imageVector = FolioIcons.Check,
            contentDescription = null,
            tint = colors.primary,
            modifier = Modifier.size(14.dp),
        )
        Text(
            text = text,
            style = FolioTypography.Meta.copy(fontSize = 11.sp, lineHeight = 15.sp),
            color = colors.text,
        )
    }
}

@Composable
internal fun BoxScope.ReaderNoticePill(
    notice: ReaderNotice,
    onDismiss: () -> Unit,
) {
    val colors = FolioTheme.colors
    LaunchedEffect(notice) {
        delay(FOLIO_TOAST_AUTO_DISMISS_MILLIS)
        onDismiss()
    }
    val isError = notice.isError
    val text = when (notice) {
        ReaderNotice.Bookmarked -> stringResource(R.string.reader_bookmarked)
        ReaderNotice.BookmarkRemoved -> stringResource(R.string.reader_bookmark_removed)
        ReaderNotice.BookmarkUpdated -> stringResource(R.string.reader_bookmark_updated)
        is ReaderNotice.ActionFailed -> stringResource(
            R.string.reader_action_failed,
            stringResource(notice.error.readerMessageRes()),
        )
        is ReaderNotice.Saved -> when {
            notice.fellBack -> stringResource(
                R.string.reader_notice_saved_fallback,
                stringResource((notice.fallbackError ?: fallbackError()).readerMessageRes()),
            )
            notice.viaPicker -> stringResource(R.string.reader_notice_saved_document)
            else -> stringResource(R.string.reader_notice_saved_gallery)
        }
        is ReaderNotice.Shared -> if (notice.fellBack) {
            stringResource(
                R.string.reader_notice_shared_fallback,
                stringResource((notice.fallbackError ?: fallbackError()).readerMessageRes()),
            )
        } else {
            stringResource(R.string.reader_notice_shared)
        }
    }
    val shape = FolioShapes.Pill
    Row(
        modifier = Modifier
            .align(Alignment.TopCenter)
            .statusBarsPadding()
            .padding(top = 60.dp, start = 20.dp, end = 20.dp)
            .clip(shape)
            .background(colors.glass)
            .hairlineBorder(
                if (isError) colors.rose.copy(alpha = 0.5f) else colors.glassBorder,
                shape,
            )
            .padding(start = 12.dp, top = 6.dp, bottom = 6.dp, end = 4.dp)
            .testTag("reader_notice"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(
            imageVector = if (isError) FolioIcons.Info else FolioIcons.Check,
            contentDescription = null,
            tint = if (isError) colors.rose else colors.primary,
            modifier = Modifier.size(14.dp),
        )
        Text(
            text = text,
            style = FolioTypography.Meta.copy(fontSize = 11.sp, lineHeight = 15.sp),
            color = colors.text,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        Box(
            modifier = Modifier
                .size(24.dp)
                .clip(CircleShape)
                .clickable(role = Role.Button, onClick = onDismiss)
                .testTag("reader_notice_dismiss"),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = FolioIcons.Close,
                contentDescription = stringResource(R.string.reader_dismiss_notice),
                tint = colors.textSecondary,
                modifier = Modifier.size(13.dp),
            )
        }
    }
}

@Composable
internal fun BoxScope.ReaderBrightnessOverlay(
    state: ReaderUiState,
    actions: ReaderActions,
    bottomHudHeightPx: Int = 0,
) {
    val colors = FolioTheme.colors
    val density = LocalDensity.current
    val bottomOffset = if (bottomHudHeightPx > 0) {
        with(density) { bottomHudHeightPx.toDp() } + 10.dp
    } else {
        170.dp
    }
    Box(
        modifier = Modifier
            .matchParentSize()
            .pointerInput(Unit) {
                detectTapGestures { actions.onDismissOverlay() }
            },
    )
    val shape = RoundedCornerShape(20.dp)
    Column(
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .padding(start = 14.dp, end = 14.dp, bottom = bottomOffset)
            .widthIn(max = 520.dp)
            .fillMaxWidth()
            .clip(shape)
            .background(colors.glass)
            .hairlineBorder(colors.glassBorder, shape)
            .pointerInput(Unit) {
                detectTapGestures { }
            }
            .padding(horizontal = 15.dp, vertical = 13.dp)
            .testTag("reader_brightness_panel"),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = stringResource(R.string.reader_brightness_title),
                style = FolioTypography.Label,
                color = colors.text,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = stringResource(R.string.reader_brightness_value, state.reading.brightnessPercent),
                style = FolioTypography.Mono.copy(fontSize = 11.sp),
                color = colors.textSecondary,
            )
        }
        ReaderSlider(
            fraction = state.reading.brightnessPercent / 100f,
            onScrub = { fraction -> actions.onSetBrightness((fraction * 100f).roundToInt()) },
            onCommit = { fraction -> actions.onSetBrightness((fraction * 100f).roundToInt()) },
            contentDescription = stringResource(R.string.reader_brightness_title),
            modifier = Modifier
                .fillMaxWidth()
                .height(FolioTouchTarget.Min)
                .testTag("reader_brightness_slider"),
        )
    }
}

@Composable
internal fun ReaderGuideOverlay(
    onStart: () -> Unit,
) {
    val colors = FolioTheme.colors
    val shape = RoundedCornerShape(FolioShapes.CornerSheet)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.72f))
            .pointerInput(Unit) {
                detectTapGestures { onStart() }
            }
            .testTag("reader_guide_scrim"),
    ) {
        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .padding(horizontal = 20.dp)
                .widthIn(max = 420.dp)
                .fillMaxWidth()
                .clip(shape)
                .background(colors.surface)
                .hairlineBorder(colors.border, shape)
                .pointerInput(Unit) {
                    detectTapGestures { }
                }
                .padding(20.dp)
                .testTag("reader_guide"),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                text = stringResource(R.string.reader_guide_title),
                style = FolioTypography.Section,
                color = colors.text,
            )
            ReaderGuideRow(
                icon = FolioIcons.ArrowR,
                title = stringResource(R.string.reader_guide_zone_title),
                description = stringResource(R.string.reader_guide_zone_desc),
            )
            ReaderGuideRow(
                icon = FolioIcons.Search,
                title = stringResource(R.string.reader_guide_zoom_title),
                description = stringResource(R.string.reader_guide_zoom_desc),
            )
            ReaderGuideRow(
                icon = FolioIcons.Sliders,
                title = stringResource(R.string.reader_guide_volume_title),
                description = stringResource(R.string.reader_guide_volume_desc),
            )
            ReaderGuideRow(
                icon = FolioIcons.Gear,
                title = stringResource(R.string.reader_guide_settings_title),
                description = stringResource(R.string.reader_guide_settings_desc),
            )
            FolioButton(
                text = stringResource(R.string.reader_guide_action),
                onClick = onStart,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("reader_guide_start"),
            )
        }
    }
}

private fun fallbackError(): AppError = AppError.Parse(pageType = "original_image")

@Composable
private fun ReaderGuideRow(
    icon: ImageVector,
    title: String,
    description: String,
) {
    val colors = FolioTheme.colors
    Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(RoundedCornerShape(9.dp))
                .background(colors.primarySoft),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = colors.primary,
                modifier = Modifier.size(16.dp),
            )
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                style = FolioTypography.Label,
                color = colors.text,
            )
            Text(
                text = description,
                style = FolioTypography.Meta.copy(fontSize = 11.sp, lineHeight = 15.sp),
                color = colors.textSecondary,
            )
        }
    }
}

private const val MAX_VISIBLE_SPREAD_THUMBS = ReaderThumbnailPolicy.MAX_VISIBLE_SPREADS

@Composable
private fun ReaderSpreadThumbs(
    state: ReaderUiState,
    currentSpread: Int,
    spreadCount: Int,
    onSelectSpread: (Int) -> Unit,
) {
    val colors = FolioTheme.colors
    val visibleSpreads = ReaderThumbnailPolicy.visibleSpreadIndices(
        currentSpread = currentSpread,
        spreadCount = spreadCount,
        maxVisible = MAX_VISIBLE_SPREAD_THUMBS,
    )
    if (visibleSpreads.isEmpty()) return
    Row(
        modifier = Modifier.testTag("reader_spread_thumbs"),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        for (spreadIndex in visibleSpreads) {
            val spread = ReaderSpreadPlanner.spreadAt(spreadIndex, state.pageCount) ?: continue
            val isCurrent = spreadIndex == currentSpread
            val isRead = spreadIndex < currentSpread
            val stateLabel = stringResource(
                when {
                    isCurrent -> R.string.reader_thumb_state_current
                    isRead -> R.string.reader_thumb_state_read
                    else -> R.string.reader_thumb_state_unread
                },
            )
            val range = if (spread.isPair) {
                stringResource(R.string.reader_thumb_range_pair, spread.startPageNumber, spread.endPageNumber)
            } else {
                spread.startPageNumber.toString()
            }
            val description = stringResource(R.string.reader_thumb_desc, range, stateLabel)
            val shape = RoundedCornerShape(4.dp)
            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clickable(role = Role.Button) { onSelectSpread(spreadIndex) }
                    .semantics { contentDescription = description }
                    .testTag("reader_thumb_$spreadIndex"),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 24.dp, height = 34.dp)
                        .clip(shape)
                        .background(if (isRead) colors.card2 else colors.card)
                        .hairlineBorder(
                            if (isCurrent) colors.primary else Color.White.copy(alpha = if (isRead) 0.18f else 0.08f),
                            shape,
                            width = if (isCurrent) 1.5.dp else 1.dp,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    val thumbBitmap = spreadThumbnailBitmap(spread, state) ?: state.thumbnails[spread.startIndex]
                    if (thumbBitmap != null) {
                        val image = remember(thumbBitmap) { thumbBitmap.asImageBitmap() }
                        val alpha = if (isCurrent) 1f else if (isRead) 0.78f else 0.55f
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            if (size.width <= 0f || size.height <= 0f) return@Canvas
                            val scale = max(size.width / image.width, size.height / image.height)
                            val dstWidth = image.width * scale
                            val dstHeight = image.height * scale
                            drawImage(
                                image = image,
                                dstOffset = IntOffset(
                                    ((size.width - dstWidth) / 2f).roundToInt(),
                                    ((size.height - dstHeight) / 2f).roundToInt(),
                                ),
                                dstSize = IntSize(dstWidth.roundToInt().coerceAtLeast(1), dstHeight.roundToInt().coerceAtLeast(1)),
                                alpha = alpha,
                            )
                        }
                    } else {
                        Text(
                            text = spread.startPageNumber.toString(),
                            style = FolioTypography.Mono.copy(fontSize = 9.sp, lineHeight = 11.sp),
                            color = (if (isCurrent) colors.primary else colors.textTertiary)
                                .copy(alpha = if (isRead) 0.85f else 0.6f),
                        )
                    }
                }
            }
        }
    }
}

private fun spreadThumbnailBitmap(spread: ReaderSpread, state: ReaderUiState): Bitmap? {
    val index = spread.startIndex
    val pageState = when (index) {
        state.currentIndex -> state.pageState
        state.secondaryPageIndex -> state.secondaryPageState
        else -> null
    }
    return (pageState as? ReaderPageUiState.Ready)?.bitmap
}
