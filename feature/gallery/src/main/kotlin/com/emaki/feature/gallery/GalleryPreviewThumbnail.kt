package com.emaki.feature.gallery

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import coil3.BitmapImage
import coil3.compose.AsyncImage
import coil3.compose.AsyncImagePainter
import coil3.compose.rememberAsyncImagePainter
import coil3.request.ImageRequest
import coil3.size.Size
import com.emaki.core.designsystem.icons.FolioIcons
import com.emaki.core.designsystem.theme.FolioTheme
import com.emaki.domain.gallery.GalleryPreviewItem

private const val FALLBACK_PREVIEW_ASPECT_RATIO = 2f / 3f

/** Width / height ratio of the source preview thumbnail, guarding against degenerate metadata. */
internal fun GalleryPreviewItem.previewAspectRatio(): Float {
    if (width <= 0 || height <= 0) return FALLBACK_PREVIEW_ASPECT_RATIO
    return (width.toFloat() / height.toFloat()).coerceIn(0.5f, 2f)
}

/**
 * Modern detail pages pack preview thumbnails into one sprite sheet shared by several items and
 * select a tile through CSS background offsets; rendering the raw URL would repeat the full sheet.
 */
internal fun GalleryPreviewItem.isSpriteTile(sharedUrlCount: Int): Boolean =
    xOffset > 0 || yOffset > 0 || sharedUrlCount > 1

@Composable
internal fun GalleryPreviewThumbnail(
    item: GalleryPreviewItem,
    isSprite: Boolean,
    modifier: Modifier = Modifier,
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
            modifier = Modifier.size(22.dp),
        )
        if (item.imageUrl.isBlank()) return@Box
        if (isSprite && item.width > 0 && item.height > 0) {
            SpriteTileImage(item = item)
        } else {
            AsyncImage(
                model = item.imageUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                filterQuality = FilterQuality.High,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
private fun SpriteTileImage(item: GalleryPreviewItem) {
    val context = LocalContext.current
    val request = remember(item.imageUrl) {
        ImageRequest.Builder(context)
            .data(item.imageUrl)
            .size(Size.ORIGINAL)
            .build()
    }
    val painter = rememberAsyncImagePainter(model = request)
    val state by painter.state.collectAsState()
    val bitmap = ((state as? AsyncImagePainter.State.Success)?.result?.image as? BitmapImage)?.bitmap
        ?: return
    val srcOffset = IntOffset(item.xOffset.coerceAtLeast(0), item.yOffset.coerceAtLeast(0))
    val srcSize = IntSize(item.width, item.height)
    val tilePainter = remember(bitmap, srcOffset, srcSize) {
        val imageBitmap = bitmap.asImageBitmap()
        val fits = srcOffset.x + srcSize.width <= imageBitmap.width &&
            srcOffset.y + srcSize.height <= imageBitmap.height
        if (fits) {
            BitmapPainter(
                image = imageBitmap,
                srcOffset = srcOffset,
                srcSize = srcSize,
                filterQuality = FilterQuality.High,
            )
        } else {
            BitmapPainter(image = imageBitmap, filterQuality = FilterQuality.High)
        }
    }
    Image(
        painter = tilePainter,
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = Modifier.fillMaxSize(),
    )
}
