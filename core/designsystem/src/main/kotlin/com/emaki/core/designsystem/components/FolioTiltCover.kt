package com.emaki.core.designsystem.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImagePainter
import coil3.compose.rememberAsyncImagePainter
import com.emaki.core.designsystem.icons.FolioIcons
import com.emaki.core.designsystem.theme.FolioShapes
import com.emaki.core.designsystem.theme.FolioTheme
import com.emaki.core.designsystem.theme.hairlineBorder

/**
 * Cover image that lifts and tilts in 3D toward the touch point while pressed, then springs back
 * on release. Pointer events are consumed on the initial pass so dragging the cover never scrolls
 * the surrounding page.
 */
@Composable
fun FolioTiltCover(
    model: Any?,
    modifier: Modifier = Modifier,
    shape: Shape = FolioShapes.Md,
    fallbackAspectRatio: Float = 3f / 4f,
    minAspectRatio: Float = 0.55f,
    maxAspectRatio: Float = 1.8f,
    maxTiltDegrees: Float = 12f,
    placeholderIconSize: Dp = 30.dp,
) {
    val colors = FolioTheme.colors
    val imageModel = remember(model) { folioImageModel(model) }
    val painter = rememberAsyncImagePainter(model = imageModel)
    val painterState by painter.state.collectAsState()
    val imageRatio = (painterState as? AsyncImagePainter.State.Success)?.result?.image?.let { image ->
        if (image.height > 0) image.width.toFloat() / image.height.toFloat() else null
    }
    val aspectRatio = imageRatio?.coerceIn(minAspectRatio, maxAspectRatio) ?: fallbackAspectRatio
    var pressed by remember { mutableStateOf(false) }
    var targetTiltX by remember { mutableFloatStateOf(0f) }
    var targetTiltY by remember { mutableFloatStateOf(0f) }
    val tiltX by animateFloatAsState(
        targetValue = targetTiltX,
        animationSpec = spring(dampingRatio = 0.75f, stiffness = Spring.StiffnessMedium),
        label = "folioTiltCoverTiltX",
    )
    val tiltY by animateFloatAsState(
        targetValue = targetTiltY,
        animationSpec = spring(dampingRatio = 0.75f, stiffness = Spring.StiffnessMedium),
        label = "folioTiltCoverTiltY",
    )
    val lift by animateFloatAsState(
        targetValue = if (pressed) 1.04f else 1f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMediumLow),
        label = "folioTiltCoverLift",
    )
    val elevation by animateDpAsState(
        targetValue = when {
            !colors.hasElevation -> 0.dp
            pressed -> 16.dp
            else -> 8.dp
        },
        animationSpec = spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessMediumLow),
        label = "folioTiltCoverElevation",
    )
    Box(
        modifier = modifier
            .aspectRatio(aspectRatio)
            .graphicsLayer {
                this.shape = shape
                clip = true
                shadowElevation = elevation.toPx()
                rotationX = tiltX
                rotationY = tiltY
                scaleX = lift
                scaleY = lift
                cameraDistance = 12f * density
            }
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        when (event.type) {
                            PointerEventType.Press, PointerEventType.Move -> {
                                val change = event.changes.firstOrNull { it.pressed } ?: continue
                                event.changes.forEach { if (it.pressed) it.consume() }
                                val halfWidth = size.width / 2f
                                val halfHeight = size.height / 2f
                                if (halfWidth <= 0f || halfHeight <= 0f) continue
                                val normalizedX = ((change.position.x - halfWidth) / halfWidth).coerceIn(-1f, 1f)
                                val normalizedY = ((change.position.y - halfHeight) / halfHeight).coerceIn(-1f, 1f)
                                pressed = true
                                targetTiltY = normalizedX * maxTiltDegrees
                                targetTiltX = -normalizedY * maxTiltDegrees
                            }
                            else -> {
                                pressed = false
                                targetTiltX = 0f
                                targetTiltY = 0f
                            }
                        }
                    }
                }
            }
            .background(colors.card2)
            .hairlineBorder(colors.border, shape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = FolioIcons.Image,
            contentDescription = null,
            tint = colors.textTertiary,
            modifier = Modifier.size(placeholderIconSize),
        )
        if (imageModel == null) return@Box
        Image(
            painter = painter,
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier.matchParentSize(),
        )
    }
}
