package com.emaki.core.designsystem.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.emaki.core.designsystem.icons.FolioIcons
import com.emaki.core.designsystem.theme.FolioCategory
import com.emaki.core.designsystem.theme.FolioMetaTone
import com.emaki.core.designsystem.theme.FolioShapes
import com.emaki.core.designsystem.theme.FolioTheme
import com.emaki.core.designsystem.theme.FolioTypography
import com.emaki.core.designsystem.theme.metaToneColor

@Composable
fun FolioCategoryStamp(
    category: FolioCategory,
    modifier: Modifier = Modifier,
    label: String = category.shortLabel,
) {
    FolioCategoryStamp(label = label, color = category.color, modifier = modifier)
}

@Composable
fun FolioCategoryStamp(
    label: String,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .height(16.dp)
            .clip(FolioShapes.Xs)
            .background(color)
            .padding(horizontal = 5.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = FolioTypography.Micro.copy(
                color = Color.White,
                shadow = Shadow(
                    color = Color.Black.copy(alpha = 0.28f),
                    offset = Offset(0f, 1f),
                    blurRadius = 1f,
                ),
            ),
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Clip,
        )
    }
}

@Composable
fun FolioCoverBadge(
    text: String,
    tone: FolioMetaTone,
    modifier: Modifier = Modifier,
) {
    val colors = FolioTheme.colors
    val container = colors.metaToneColor(tone)
    val content = if (colors.isDark) colors.background else Color.White
    Box(
        modifier = modifier
            .heightIn(min = 17.dp)
            .clip(FolioShapes.Xs)
            .background(container)
            .padding(horizontal = 4.dp, vertical = 1.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = FolioTypography.Micro.copy(fontSize = 9.sp, letterSpacing = 0.1.sp),
            color = content,
            maxLines = 1,
            softWrap = false,
        )
    }
}

@Composable
fun FolioMetaDot(
    text: String,
    tone: FolioMetaTone,
    modifier: Modifier = Modifier,
) {
    val colors = FolioTheme.colors
    val tint = colors.metaToneColor(tone)
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(
            modifier = Modifier
                .size(5.dp)
                .clip(CircleShape)
                .background(tint),
        )
        Text(
            text = text,
            style = FolioTypography.Tag.copy(
                color = tint,
                letterSpacing = 0.1.sp,
            ),
            maxLines = 1,
        )
    }
}

@Composable
fun FolioRatingStars(
    rating: Double,
    modifier: Modifier = Modifier,
    starSize: Dp = 11.dp,
    contentDescription: String? = null,
) {
    val colors = FolioTheme.colors
    Row(
        modifier = modifier.then(
            if (contentDescription != null) {
                Modifier.semantics { this.contentDescription = contentDescription }
            } else {
                Modifier
            },
        ),
        horizontalArrangement = Arrangement.spacedBy(1.5.dp),
    ) {
        repeat(5) { index ->
            val fraction = (rating - index).coerceIn(0.0, 1.0).toFloat()
            Box(modifier = Modifier.size(starSize)) {
                Icon(
                    imageVector = FolioIcons.Star,
                    contentDescription = null,
                    tint = colors.star.copy(alpha = 0.22f),
                    modifier = Modifier.fillMaxSize(),
                )
                if (fraction > 0f) {
                    Icon(
                        imageVector = FolioIcons.Star,
                        contentDescription = null,
                        tint = colors.star,
                        modifier = Modifier
                            .fillMaxSize()
                            .drawWithContent {
                                clipRect(right = size.width * fraction) {
                                    this@drawWithContent.drawContent()
                                }
                            },
                    )
                }
            }
        }
    }
}

@Composable
fun FolioProgressBar(
    progress: Float,
    modifier: Modifier = Modifier,
    height: Dp = 4.dp,
    contentDescription: String? = null,
) {
    val colors = FolioTheme.colors
    val clamped = progress.coerceIn(0f, 1f)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(FolioShapes.Pill)
            .background(colors.track)
            .then(
                if (contentDescription != null) {
                    Modifier.semantics { this.contentDescription = contentDescription }
                } else {
                    Modifier
                },
            ),
    ) {
        if (clamped > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(clamped)
                    .clip(FolioShapes.Pill)
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(colors.barFillFrom, colors.barFillTo),
                        ),
                    ),
            )
        }
    }
}
