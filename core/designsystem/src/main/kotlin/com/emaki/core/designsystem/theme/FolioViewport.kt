package com.emaki.core.designsystem.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density

/**
 * The compact phone layouts are composed against a 390dp-wide reference viewport (390×844).
 * Narrower phones (e.g. 1080×1920 @ 480dpi = 360×640dp) scale density down proportionally so
 * controls, text and fixed-width rows keep the reference proportions instead of overflowing.
 */
object FolioViewport {
    const val CompactReferenceWidthDp = 390f
    const val MinCompactScale = 0.75f

    fun compactScale(screenWidthDp: Float): Float {
        if (screenWidthDp <= 0f) return 1f
        return (screenWidthDp / CompactReferenceWidthDp).coerceIn(MinCompactScale, 1f)
    }
}

@Composable
internal fun ProvideFolioDensity(content: @Composable () -> Unit) {
    val configuration = LocalConfiguration.current
    val current = LocalDensity.current
    val scale = FolioViewport.compactScale(configuration.screenWidthDp.toFloat())
    if (scale == 1f) {
        content()
    } else {
        CompositionLocalProvider(
            LocalDensity provides Density(
                density = current.density * scale,
                fontScale = current.fontScale,
            ),
            content = content,
        )
    }
}
