package com.emaki.core.designsystem.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridScope
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.emaki.core.designsystem.icons.FolioIcons
import com.emaki.core.designsystem.theme.FolioLayout
import com.emaki.core.designsystem.theme.FolioTheme
import java.io.File

@Immutable
data class FolioGalleryDisplaySettings(
    val titleLines: Int = DEFAULT_TITLE_LINES,
    val columns: Int = DEFAULT_COLUMNS,
) {
    companion object {
        val TITLE_LINES_RANGE: IntRange = 1..3
        const val AUTO_COLUMNS: Int = 0
        val COLUMNS_RANGE: IntRange = AUTO_COLUMNS..6
        val PHONE_COLUMN_OPTIONS: List<Int> = listOf(AUTO_COLUMNS, 1, 2, 3)
        val WIDE_COLUMN_OPTIONS: List<Int> = listOf(AUTO_COLUMNS, 4, 5, 6)
        const val DEFAULT_TITLE_LINES: Int = 1
        const val DEFAULT_COLUMNS: Int = AUTO_COLUMNS
        const val DEFAULT_PHONE_COLUMNS: Int = 2
    }
}

val LocalFolioGalleryDisplaySettings = staticCompositionLocalOf { FolioGalleryDisplaySettings() }

object FolioGalleryDisplay {
    val settings: FolioGalleryDisplaySettings
        @Composable
        @ReadOnlyComposable
        get() = LocalFolioGalleryDisplaySettings.current
}

const val DEFAULT_GALLERY_COVER_ASPECT_RATIO: Float = 3f / 4f

/** Width / height ratio of a list thumbnail so waterfall covers keep the original framing. */
fun folioGalleryCoverAspectRatio(thumbWidth: Int?, thumbHeight: Int?): Float {
    val width = thumbWidth ?: return DEFAULT_GALLERY_COVER_ASPECT_RATIO
    val height = thumbHeight ?: return DEFAULT_GALLERY_COVER_ASPECT_RATIO
    if (width <= 0 || height <= 0) return DEFAULT_GALLERY_COVER_ASPECT_RATIO
    return (width.toFloat() / height.toFloat()).coerceIn(0.5f, 2f)
}

internal fun folioImageModel(raw: Any?): Any? = when (raw) {
    null -> null
    is String -> {
        val value = raw.trim()
        when {
            value.isEmpty() -> null
            value.contains("://") -> value
            else -> File(value)
        }
    }
    else -> raw
}

/** Shared gallery waterfall grid used by the gallery feed, favorites, popular, toplist and subscriptions. */
@Composable
fun FolioGalleryWaterfall(
    compact: Boolean,
    modifier: Modifier = Modifier,
    state: LazyStaggeredGridState = rememberLazyStaggeredGridState(),
    contentPadding: PaddingValues = PaddingValues(0.dp),
    verticalItemSpacing: Dp = if (compact) 18.dp else 20.dp,
    horizontalSpacing: Dp = if (compact) 14.dp else 16.dp,
    userScrollEnabled: Boolean = true,
    content: LazyStaggeredGridScope.() -> Unit,
) {
    val display = LocalFolioGalleryDisplaySettings.current
    val configured = display.columns.coerceIn(FolioGalleryDisplaySettings.COLUMNS_RANGE)
    if (compact) {
        val phoneColumns = if (configured in 1..3) {
            configured
        } else {
            FolioGalleryDisplaySettings.DEFAULT_PHONE_COLUMNS
        }
        LazyVerticalStaggeredGrid(
            columns = StaggeredGridCells.Fixed(phoneColumns),
            state = state,
            modifier = modifier,
            contentPadding = contentPadding,
            horizontalArrangement = Arrangement.spacedBy(horizontalSpacing),
            verticalItemSpacing = verticalItemSpacing,
            userScrollEnabled = userScrollEnabled,
            content = content,
        )
    } else if (configured in 4..6) {
        LazyVerticalStaggeredGrid(
            columns = StaggeredGridCells.Fixed(configured),
            state = state,
            modifier = modifier.fillMaxSize(),
            contentPadding = contentPadding,
            horizontalArrangement = Arrangement.spacedBy(horizontalSpacing),
            verticalItemSpacing = verticalItemSpacing,
            userScrollEnabled = userScrollEnabled,
            content = content,
        )
    } else {
        BoxWithConstraints {
            val layoutDirection = LocalLayoutDirection.current
            val available = (
                maxWidth -
                    contentPadding.calculateStartPadding(layoutDirection) -
                    contentPadding.calculateEndPadding(layoutDirection)
                ).coerceAtLeast(0.dp)
            val minCell = FolioLayout.Grid.AdaptiveMinCellWidth
            val autoColumns = ((available + horizontalSpacing) / (minCell + horizontalSpacing))
                .toInt()
                .coerceAtLeast(FolioGalleryDisplaySettings.DEFAULT_PHONE_COLUMNS)
            LazyVerticalStaggeredGrid(
                columns = StaggeredGridCells.Fixed(autoColumns),
                state = state,
                modifier = modifier.fillMaxSize(),
                contentPadding = contentPadding,
                horizontalArrangement = Arrangement.spacedBy(horizontalSpacing),
                verticalItemSpacing = verticalItemSpacing,
                userScrollEnabled = userScrollEnabled,
                content = content,
            )
        }
    }
}

@Composable
fun FolioGalleryCover(
    thumbUrl: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    iconSize: Dp = 26.dp,
) {
    val colors = FolioTheme.colors
    Box(
        modifier = modifier.background(colors.card2),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = FolioIcons.Image,
            contentDescription = null,
            tint = colors.textTertiary,
            modifier = Modifier.size(iconSize),
        )
        val model = remember(thumbUrl) { folioImageModel(thumbUrl) }
        if (model != null) {
            AsyncImage(
                model = model,
                contentDescription = null,
                contentScale = contentScale,
                filterQuality = FilterQuality.High,
                modifier = Modifier.matchParentSize(),
            )
        }
    }
}

/** Grid card with a shared cover, aspect ratio derived from the thumbnail and selectable overlay. */
@Composable
fun FolioGalleryCoverCard(
    data: FolioGalleryCardData,
    thumbUrl: String?,
    onClick: () -> Unit,
    cardModifier: Modifier = Modifier,
    selected: Boolean = false,
    onLongClick: (() -> Unit)? = null,
    thumbWidth: Int? = null,
    thumbHeight: Int? = null,
    coverModifier: Modifier = Modifier,
    coverOverlay: @Composable BoxScope.() -> Unit = {},
) {
    FolioGalleryCard(
        data = data,
        onClick = onClick,
        layout = FolioGalleryCardLayout.Grid,
        selected = selected,
        onLongClick = onLongClick,
        cover = { coverScopeModifier ->
            Box(modifier = coverScopeModifier) {
                FolioGalleryCover(
                    thumbUrl = thumbUrl,
                    modifier = Modifier.matchParentSize().then(coverModifier),
                )
                coverOverlay()
            }
        },
        modifier = cardModifier,
        coverAspectRatio = folioGalleryCoverAspectRatio(thumbWidth, thumbHeight),
    )
}
