package com.emaki.core.designsystem.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.emaki.core.designsystem.R
import com.emaki.core.designsystem.icons.FolioIcons
import com.emaki.core.designsystem.theme.FolioCategory
import com.emaki.core.designsystem.theme.FolioMetaTone
import com.emaki.core.designsystem.theme.FolioShapes
import com.emaki.core.designsystem.theme.FolioTheme
import com.emaki.core.designsystem.theme.FolioTypography
import com.emaki.core.designsystem.theme.hairlineBorder

enum class FolioGalleryCardLayout {
    Grid,
    List,
}

data class FolioGalleryCardTag(
    val text: String,
    val tone: FolioMetaTone,
)

data class FolioGalleryCardData(
    val title: String,
    val category: FolioCategory? = null,
    /** Author and page count line, e.g. `@aoi · 24 页`; hidden when null. */
    val metaText: String? = null,
    val rating: Double? = null,
    /** Mono date shown in the list layout top row. */
    val dateText: String? = null,
    /** Colored square badges floating at the cover's top-left corner. */
    val tags: List<FolioGalleryCardTag> = emptyList(),
    val isPinned: Boolean = false,
    /** Local reading progress (0..1) drawn as a thin bar along the cover's bottom edge; null hides it. */
    val readProgress: Float? = null,
    /** Completed galleries keep the full progress bar and are tagged as finished by the mapper. */
    val readCompleted: Boolean = false,
)

/**
 * Folio gallery card shared by the gallery waterfall grid and the tablet list pane.
 * Covers carry status badges at the top-left corner; category stamps, pinned markers and
 * ratings live below the cover (grid, aspect ratio follows the source thumbnail) or beside
 * the 68x91 cover (list).
 */
@Composable
fun FolioGalleryCard(
    data: FolioGalleryCardData,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    layout: FolioGalleryCardLayout = FolioGalleryCardLayout.Grid,
    selected: Boolean = false,
    onLongClick: (() -> Unit)? = null,
    cover: @Composable (Modifier) -> Unit = { DefaultCover(it) },
    coverAspectRatio: Float = DEFAULT_COVER_ASPECT_RATIO,
    titleMaxLines: Int? = null,
) {
    when (layout) {
        FolioGalleryCardLayout.Grid -> GridGalleryCard(
            data = data,
            onClick = onClick,
            onLongClick = onLongClick,
            modifier = modifier,
            selected = selected,
            coverAspectRatio = coverAspectRatio,
            titleMaxLines = titleMaxLines,
            cover = cover,
        )
        FolioGalleryCardLayout.List -> ListGalleryCard(
            data = data,
            onClick = onClick,
            onLongClick = onLongClick,
            modifier = modifier,
            selected = selected,
            titleMaxLines = titleMaxLines,
            cover = cover,
        )
    }
}

private const val DEFAULT_COVER_ASPECT_RATIO = 3f / 4f

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BoxScope.CoverTagsOverlay(
    tags: List<FolioGalleryCardTag>,
    padding: Dp,
) {
    if (tags.isEmpty()) return
    FlowRow(
        modifier = Modifier
            .align(Alignment.TopStart)
            .fillMaxWidth()
            .padding(padding),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        tags.forEach { tag ->
            FolioCoverBadge(text = tag.text, tone = tag.tone)
        }
    }
}

/** Thin cover-bottom bar summarizing local reading progress (SXJ-style read marker). */
@Composable
private fun BoxScope.CoverReadProgressBar(
    progress: Float?,
    completed: Boolean,
) {
    if (progress == null) return
    val colors = FolioTheme.colors
    val fraction = progress.coerceIn(0f, 1f)
    Box(
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .fillMaxWidth()
            .height(3.dp)
            .background(Color.Black.copy(alpha = 0.32f))
            .semantics { progressBarRangeInfo = ProgressBarRangeInfo(fraction, 0f..1f) },
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(fraction)
                .fillMaxHeight()
                .background(if (completed) colors.primary else colors.primary.copy(alpha = 0.85f)),
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
private fun Modifier.cardClickable(
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?,
): Modifier = if (onLongClick != null) {
    combinedClickable(role = Role.Button, onClick = onClick, onLongClick = onLongClick)
} else {
    clickable(role = Role.Button, onClick = onClick)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GridGalleryCard(
    data: FolioGalleryCardData,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?,
    modifier: Modifier,
    selected: Boolean,
    coverAspectRatio: Float,
    titleMaxLines: Int?,
    cover: @Composable (Modifier) -> Unit,
) {
    val colors = FolioTheme.colors
    val resolvedTitleLines = (
        titleMaxLines ?: LocalFolioGalleryDisplaySettings.current.titleLines
        ).coerceIn(FolioGalleryDisplaySettings.TITLE_LINES_RANGE)
    Column(
        modifier = modifier
            .clip(FolioShapes.Card)
            .cardClickable(onClick = onClick, onLongClick = onLongClick)
            .semantics { this.selected = selected },
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(coverAspectRatio)
                .clip(FolioShapes.Md)
                .background(colors.card2)
                .hairlineBorder(
                    if (selected) colors.primary else colors.border,
                    FolioShapes.Md,
                    width = if (selected) 2.dp else 1.dp,
                ),
        ) {
            cover(Modifier.matchParentSize())
            CoverTagsOverlay(tags = data.tags, padding = 6.dp)
            CoverReadProgressBar(progress = data.readProgress, completed = data.readCompleted)
        }
        Spacer(Modifier.height(9.dp))
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = data.title,
                style = FolioTypography.CardTitle.copy(
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                ),
                color = colors.text,
                maxLines = resolvedTitleLines,
                overflow = TextOverflow.Ellipsis,
            )
            if (data.metaText != null) {
                Text(
                    text = data.metaText,
                    style = FolioTypography.Meta.copy(
                        fontSize = 11.5.sp,
                        lineHeight = 16.sp,
                    ),
                    color = colors.textTertiary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (data.category != null || data.rating != null || data.isPinned) {
                FlowRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    itemVerticalAlignment = Alignment.CenterVertically,
                ) {
                    if (data.category != null) {
                        FolioCategoryStamp(data.category)
                    }
                    if (data.rating != null) {
                        RatingStars(rating = data.rating, starSize = 11.dp)
                    }
                    if (data.isPinned) {
                        PinnedStamp()
                    }
                }
            }
        }
    }
}

@Composable
private fun ListGalleryCard(
    data: FolioGalleryCardData,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?,
    modifier: Modifier,
    selected: Boolean,
    titleMaxLines: Int?,
    cover: @Composable (Modifier) -> Unit,
) {
    val colors = FolioTheme.colors
    val resolvedTitleLines = (
        titleMaxLines ?: LocalFolioGalleryDisplaySettings.current.titleLines
        ).coerceIn(FolioGalleryDisplaySettings.TITLE_LINES_RANGE)
    val indicatorInset = 22.dp
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(FolioShapes.Card)
            .background(if (selected) colors.card else Color.Transparent)
            .hairlineBorder(if (selected) colors.border else Color.Transparent, FolioShapes.Card)
            .drawBehind {
                if (selected) {
                    val inset = indicatorInset.toPx()
                    val height = (size.height - inset * 2).coerceAtLeast(0f)
                    drawRoundRect(
                        color = colors.primary,
                        topLeft = Offset(0f, inset),
                        size = Size(3.dp.toPx(), height),
                        cornerRadius = CornerRadius(2.dp.toPx()),
                    )
                }
            }
            .cardClickable(onClick = onClick, onLongClick = onLongClick)
            .semantics { this.selected = selected },
    ) {
        Row(
            modifier = Modifier.padding(11.dp),
            horizontalArrangement = Arrangement.spacedBy(13.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(width = 68.dp, height = 91.dp)
                    .clip(FolioShapes.CoverSm)
                    .background(colors.card2)
                    .hairlineBorder(colors.border, FolioShapes.CoverSm),
            ) {
                cover(Modifier.matchParentSize())
                CoverTagsOverlay(tags = data.tags, padding = 4.dp)
                CoverReadProgressBar(progress = data.readProgress, completed = data.readCompleted)
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(vertical = 1.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (data.category != null) {
                        FolioCategoryStamp(data.category)
                    }
                    if (data.isPinned) {
                        PinnedStamp()
                    }
                    Spacer(Modifier.weight(1f))
                    if (data.dateText != null) {
                        Text(
                            text = data.dateText,
                            style = FolioTypography.Mono.copy(
                                fontSize = 9.sp,
                                letterSpacing = 0.3.sp,
                            ),
                            color = colors.textTertiary,
                            maxLines = 1,
                        )
                    }
                }
                Text(
                    text = data.title,
                    style = FolioTypography.CardTitle.copy(
                        fontSize = 14.sp,
                        lineHeight = 19.sp,
                    ),
                    color = colors.text,
                    maxLines = resolvedTitleLines,
                    overflow = TextOverflow.Ellipsis,
                )
                if (data.metaText != null) {
                    Text(
                        text = data.metaText,
                        style = FolioTypography.Meta.copy(
                            fontSize = 11.5.sp,
                            lineHeight = 16.sp,
                        ),
                        color = colors.textTertiary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (data.rating != null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        RatingStars(rating = data.rating, starSize = 10.dp)
                    }
                }
            }
        }
    }
}

@Composable
private fun RatingStars(rating: Double, starSize: androidx.compose.ui.unit.Dp) {
    val locale = LocalConfiguration.current.locales[0]
    val description = stringResource(
        R.string.folio_rating_description,
        String.format(locale, "%.1f", rating),
    )
    FolioRatingStars(
        rating = rating,
        starSize = starSize,
        contentDescription = description,
    )
}

@Composable
private fun PinnedStamp() {
    val colors = FolioTheme.colors
    Box(
        modifier = Modifier
            .height(16.dp)
            .clip(FolioShapes.Xs)
            .background(colors.primarySoft)
            .padding(horizontal = 5.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = stringResource(R.string.folio_pinned),
            style = FolioTypography.Micro.copy(
                fontSize = 9.sp,
                letterSpacing = 0.2.sp,
            ),
            color = colors.primary,
            maxLines = 1,
            softWrap = false,
        )
    }
}

@Composable
private fun DefaultCover(modifier: Modifier) {
    val colors = FolioTheme.colors
    Box(
        modifier = modifier.background(colors.card2),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = FolioIcons.Image,
            contentDescription = null,
            tint = colors.textTertiary,
            modifier = Modifier.size(26.dp),
        )
    }
}
