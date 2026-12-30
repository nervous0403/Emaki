package com.emaki.core.designsystem.components

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.emaki.core.designsystem.theme.FolioShapes
import com.emaki.core.designsystem.theme.FolioTheme
import com.emaki.core.designsystem.theme.FolioTouchTarget
import com.emaki.core.designsystem.theme.FolioTypography
import com.emaki.core.designsystem.theme.HairlineBorder
import com.emaki.core.designsystem.theme.hairlineBorder

/** 40×24 Folio pill switch shared by the settings pages and the reader settings sheet. */
@Composable
fun FolioSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    contentDescription: String? = null,
) {
    val colors = FolioTheme.colors
    val thumbStart by animateDpAsState(
        targetValue = if (checked) 19.dp else 3.dp,
        animationSpec = tween(durationMillis = 160),
        label = "folio_switch_thumb",
    )
    val description = contentDescription
    Box(
        modifier = modifier
            .size(48.dp)
            .toggleable(
                value = checked,
                enabled = enabled,
                role = Role.Switch,
                onValueChange = onCheckedChange,
            )
            .then(
                if (description != null) {
                    Modifier.semantics { this.contentDescription = description }
                } else {
                    Modifier
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(width = 40.dp, height = 24.dp)
                .clip(FolioShapes.Pill)
                .background(if (checked) colors.primary else colors.card3)
                .then(
                    if (checked) {
                        Modifier
                    } else {
                        Modifier.hairlineBorder(colors.borderStrong, FolioShapes.Pill)
                    },
                ),
            contentAlignment = Alignment.TopStart,
        ) {
            Box(
                modifier = Modifier
                    .padding(start = thumbStart, top = 3.dp)
                    .size(18.dp)
                    .shadow(elevation = 1.dp, shape = CircleShape, clip = false)
                    .clip(CircleShape)
                    .background(Color(0xFFFFF8F2)),
            )
        }
    }
}

/** Themed 3dp track slider with primary fill and round knob. */
@Composable
fun FolioSlider(
    fraction: Float,
    onCommit: (Float) -> Unit,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    onScrub: ((Float) -> Unit)? = null,
    trackColor: Color? = null,
    enabled: Boolean = true,
) {
    val colors = FolioTheme.colors
    var dragFraction by remember { mutableStateOf<Float?>(null) }
    val effective = (dragFraction ?: fraction).coerceIn(0f, 1f)
    val updatedOnCommit by rememberUpdatedState(onCommit)
    val updatedOnScrub by rememberUpdatedState(onScrub)
    val description = contentDescription
    val resolvedTrack = trackColor ?: colors.track

    Canvas(
        modifier = modifier
            .semantics {
                if (description != null) this.contentDescription = description
                progressBarRangeInfo = ProgressBarRangeInfo(effective, 0f..1f)
                setProgress { target ->
                    if (!enabled) return@setProgress false
                    val value = target.coerceIn(0f, 1f)
                    updatedOnScrub?.invoke(value)
                    updatedOnCommit(value)
                    true
                }
            }
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                detectTapGestures { position ->
                    val value = (position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                    dragFraction = null
                    updatedOnScrub?.invoke(value)
                    updatedOnCommit(value)
                }
            }
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                detectHorizontalDragGestures(
                    onDragStart = { position ->
                        val value = (position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                        dragFraction = value
                        updatedOnScrub?.invoke(value)
                    },
                    onDragEnd = {
                        val value = dragFraction
                        dragFraction = null
                        if (value != null) updatedOnCommit(value)
                    },
                    onDragCancel = { dragFraction = null },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        val value = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                        dragFraction = value
                        updatedOnScrub?.invoke(value)
                    },
                )
            },
    ) {
        val centerY = size.height / 2f
        val trackHeight = 3.dp.toPx()
        val corner = CornerRadius(trackHeight / 2f, trackHeight / 2f)
        drawRoundRect(
            color = resolvedTrack,
            topLeft = Offset(0f, centerY - trackHeight / 2f),
            size = Size(size.width, trackHeight),
            cornerRadius = corner,
        )
        if (effective > 0f) {
            val fillWidth = size.width * effective
            drawRoundRect(
                brush = Brush.horizontalGradient(
                    colors = listOf(colors.primary, colors.barFillTo),
                    startX = 0f,
                    endX = size.width,
                ),
                topLeft = Offset(0f, centerY - trackHeight / 2f),
                size = Size(fillWidth.coerceAtLeast(trackHeight), trackHeight),
                cornerRadius = corner,
            )
        }
        val knobCenter = Offset(size.width * effective, centerY)
        drawCircle(
            color = colors.primary.copy(alpha = 0.22f),
            radius = 10.5.dp.toPx(),
            center = knobCenter,
        )
        drawCircle(
            color = colors.primary,
            radius = 6.5.dp.toPx(),
            center = knobCenter,
        )
    }
}

/** Label + right-aligned segmented control, shared by settings pages and the reader sheet. */
@Composable
fun FolioSettingSegmentedRow(
    label: String,
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    segmentedWidth: Dp = 190.dp,
    showDivider: Boolean = false,
) {
    val colors = FolioTheme.colors
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(1.dp),
            ) {
                Text(
                    text = label,
                    style = FolioTypography.Label.copy(fontWeight = FontWeight.W500),
                    color = colors.text,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (subtitle != null) {
                    Text(
                        text = subtitle,
                        style = FolioTypography.Meta.copy(fontSize = 11.sp, lineHeight = 15.sp),
                        color = colors.textTertiary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            FolioSegmented(
                options = options,
                selectedIndex = selectedIndex,
                onSelect = onSelect,
                modifier = Modifier.width(segmentedWidth),
            )
        }
        if (showDivider) {
            HorizontalDivider(thickness = HairlineBorder.Width, color = colors.border)
        }
    }
}

/** Title/subtitle + pill switch row shared by settings pages and the reader sheet. */
@Composable
fun FolioSettingSwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    showDivider: Boolean = true,
    enabled: Boolean = true,
    switchModifier: Modifier = Modifier,
) {
    val colors = FolioTheme.colors
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(1.dp),
            ) {
                Text(
                    text = title,
                    style = FolioTypography.Label.copy(fontWeight = FontWeight.W500),
                    color = colors.text,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (subtitle != null) {
                    Text(
                        text = subtitle,
                        style = FolioTypography.Meta.copy(fontSize = 11.sp, lineHeight = 15.sp),
                        color = colors.textTertiary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            FolioSwitch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                enabled = enabled,
                contentDescription = title,
                modifier = switchModifier,
            )
        }
        if (showDivider) {
            HorizontalDivider(thickness = HairlineBorder.Width, color = colors.border)
        }
    }
}

/** Label/value header above a full-width themed slider. */
@Composable
fun FolioSettingSliderRow(
    label: String,
    valueText: String,
    fraction: Float,
    onCommit: (Float) -> Unit,
    modifier: Modifier = Modifier,
    onScrub: ((Float) -> Unit)? = null,
    contentDescription: String? = null,
    sliderModifier: Modifier = Modifier,
    showDivider: Boolean = true,
    trackColor: Color? = null,
    enabled: Boolean = true,
) {
    val colors = FolioTheme.colors
    Column(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = label,
                    style = FolioTypography.Label.copy(fontWeight = FontWeight.W500),
                    color = colors.text,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = valueText,
                    style = FolioTypography.Mono.copy(fontSize = 11.sp),
                    color = colors.textSecondary,
                )
            }
            FolioSlider(
                fraction = fraction,
                onCommit = onCommit,
                onScrub = onScrub,
                contentDescription = contentDescription ?: label,
                trackColor = trackColor,
                enabled = enabled,
                modifier = sliderModifier
                    .fillMaxWidth()
                    .height(FolioTouchTarget.Min),
            )
        }
        if (showDivider) {
            HorizontalDivider(thickness = HairlineBorder.Width, color = colors.border)
        }
    }
}
