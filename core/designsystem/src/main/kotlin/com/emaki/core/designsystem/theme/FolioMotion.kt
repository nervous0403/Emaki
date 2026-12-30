package com.emaki.core.designsystem.theme

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.tween
import androidx.compose.ui.unit.IntOffset

object FolioMotion {
    const val FastMs = 150
    const val NormalMs = 220
    const val SlowMs = 300

    /** CSS `FastOutSlowIn` cubic-bezier. */
    val FastOutSlowIn: CubicBezierEasing = CubicBezierEasing(0.4f, 0f, 0.2f, 1f)

    val fast: FiniteAnimationSpec<Float> = tween(durationMillis = FastMs, easing = FastOutSlowIn)
    val normal: FiniteAnimationSpec<Float> = tween(durationMillis = NormalMs, easing = FastOutSlowIn)
    val slow: FiniteAnimationSpec<Float> = tween(durationMillis = SlowMs, easing = FastOutSlowIn)

    val fastOffset: FiniteAnimationSpec<IntOffset> = tween(durationMillis = FastMs, easing = FastOutSlowIn)
    val normalOffset: FiniteAnimationSpec<IntOffset> = tween(durationMillis = NormalMs, easing = FastOutSlowIn)
}
