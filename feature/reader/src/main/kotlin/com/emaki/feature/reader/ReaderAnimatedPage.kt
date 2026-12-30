package com.emaki.feature.reader

import android.graphics.drawable.Drawable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import com.emaki.domain.reader.AnimatedPageHandle
import kotlin.math.roundToInt

/**
 * Drives the platform drawable behind an animated page: attaches a [Drawable.Callback] that ticks
 * a Compose state on every frame invalidation, flips drawable visibility with the composition,
 * and starts or stops playback with [playing]. The returned state must be read inside a draw
 * scope so frame invalidations only redraw the affected canvas (no recomposition per frame).
 */
@Composable
internal fun rememberAnimatedDrawableFrame(
    handle: AnimatedPageHandle<Drawable>,
    playing: Boolean,
): State<Int> {
    val drawable = handle.image
    val frameTick = remember(handle) { mutableIntStateOf(0) }
    DisposableEffect(handle) {
        val callback = object : Drawable.Callback {
            override fun invalidateDrawable(who: Drawable) {
                frameTick.intValue += 1
            }

            override fun scheduleDrawable(who: Drawable, what: Runnable, `when`: Long) = Unit

            override fun unscheduleDrawable(who: Drawable, what: Runnable) = Unit
        }
        drawable.callback = callback
        drawable.setVisible(true, false)
        onDispose {
            handle.stop()
            drawable.setVisible(false, false)
            drawable.callback = null
        }
    }
    LaunchedEffect(handle, playing) {
        if (playing) handle.start() else handle.stop()
    }
    return frameTick
}

/** Draws [drawable] into [dst] (device pixels) on the native canvas. */
internal fun DrawScope.drawAnimatedDrawable(drawable: Drawable, dst: Rect) {
    val left = dst.left.roundToInt()
    val top = dst.top.roundToInt()
    val right = dst.right.roundToInt().coerceAtLeast(left + 1)
    val bottom = dst.bottom.roundToInt().coerceAtLeast(top + 1)
    drawIntoCanvas { canvas ->
        drawable.setBounds(left, top, right, bottom)
        drawable.draw(canvas.nativeCanvas)
    }
}
