package com.emaki.core.designsystem.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.emaki.core.designsystem.theme.FolioShapes
import com.emaki.core.designsystem.theme.FolioTheme
import com.emaki.core.designsystem.theme.FolioTouchTarget
import com.emaki.core.designsystem.theme.FolioTypography
import com.emaki.core.designsystem.theme.hairlineBorder

enum class FolioButtonVariant {
    Primary,
    Tonal,
    Ink,
    Danger,
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FolioButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    variant: FolioButtonVariant = FolioButtonVariant.Primary,
    enabled: Boolean = true,
    icon: ImageVector? = null,
    onLongClick: (() -> Unit)? = null,
) {
    val colors = FolioTheme.colors
    val container = when (variant) {
        FolioButtonVariant.Primary -> colors.primary
        FolioButtonVariant.Tonal -> colors.card
        FolioButtonVariant.Ink -> colors.text
        FolioButtonVariant.Danger -> colors.rose
    }
    val contentColor = when (variant) {
        FolioButtonVariant.Primary -> colors.onPrimary
        FolioButtonVariant.Tonal -> colors.text
        FolioButtonVariant.Ink -> colors.background
        FolioButtonVariant.Danger -> colors.onPrimary
    }
    val borderColor = if (variant == FolioButtonVariant.Tonal) colors.borderStrong else Color.Transparent
    val interactionModifier = if (onLongClick != null) {
        Modifier.combinedClickable(
            enabled = enabled,
            role = Role.Button,
            onClick = onClick,
            onLongClick = onLongClick,
        )
    } else {
        Modifier.clickable(enabled = enabled, role = Role.Button, onClick = onClick)
    }
    Row(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .height(FolioTouchTarget.Button)
            .clip(FolioShapes.Pill)
            .background(if (enabled) container else container.copy(alpha = 0.38f))
            .hairlineBorder(borderColor, FolioShapes.Pill)
            .then(interactionModifier)
            .padding(horizontal = 17.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(16.dp),
            )
            Spacer(Modifier.width(7.dp))
        }
        Text(
            text = text,
            style = FolioTypography.Label,
            color = contentColor,
            maxLines = 1,
        )
    }
}

enum class FolioIconButtonStyle {
    Plain,
    Surface,
    Ink,
    Accent,
}

@Composable
fun FolioIconButton(
    icon: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: FolioIconButtonStyle = FolioIconButtonStyle.Plain,
    enabled: Boolean = true,
) {
    val colors = FolioTheme.colors
    val container = when (style) {
        FolioIconButtonStyle.Plain -> Color.Transparent
        FolioIconButtonStyle.Surface -> colors.surface
        FolioIconButtonStyle.Ink -> colors.text
        FolioIconButtonStyle.Accent -> colors.primary
    }
    val contentColor = when (style) {
        FolioIconButtonStyle.Plain -> colors.textSecondary
        FolioIconButtonStyle.Surface -> colors.textSecondary
        FolioIconButtonStyle.Ink -> colors.background
        FolioIconButtonStyle.Accent -> colors.onPrimary
    }
    val borderColor = when (style) {
        FolioIconButtonStyle.Plain -> Color.Transparent
        FolioIconButtonStyle.Surface -> colors.border
        FolioIconButtonStyle.Ink -> colors.text
        FolioIconButtonStyle.Accent -> colors.primary
    }
    // Color.Transparent is black with alpha 0, so copying alpha would leak a dark tint when disabled.
    val disabledContainer = if (container == Color.Transparent) container else container.copy(alpha = 0.38f)
    val disabledBorder = if (borderColor == Color.Transparent) borderColor else borderColor.copy(alpha = 0.38f)
    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .size(FolioTouchTarget.IconButton)
            .clip(CircleShape)
            .background(if (enabled) container else disabledContainer)
            .hairlineBorder(if (enabled) borderColor else disabledBorder, CircleShape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (enabled) contentColor else contentColor.copy(alpha = 0.4f),
            modifier = Modifier.size(19.dp),
        )
    }
}

@Composable
fun FolioPill(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    count: String? = null,
    leadingIcon: ImageVector? = null,
    accentColor: Color? = null,
    accentSoftColor: Color? = null,
) {
    val colors = FolioTheme.colors
    val container = when {
        accentColor != null && selected -> accentColor
        accentColor != null -> accentSoftColor ?: Color.Transparent
        selected -> colors.text
        else -> Color.Transparent
    }
    val contentColor = when {
        accentColor != null && selected -> colors.onPrimary
        accentColor != null -> accentColor
        selected -> colors.background
        else -> colors.textSecondary
    }
    val borderColor = when {
        selected -> accentColor ?: colors.text
        accentColor != null -> accentColor.copy(alpha = 0.55f)
        else -> colors.border
    }
    Box(
        modifier = modifier
            .heightIn(min = 40.dp)
            .clip(FolioShapes.Pill)
            .selectable(selected = selected, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier
                .height(30.dp)
                .clip(FolioShapes.Pill)
                .background(container)
                .hairlineBorder(borderColor, FolioShapes.Pill)
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(13.dp),
                )
            }
            Text(
                text = text,
                style = FolioTypography.Label.copy(
                    fontSize = 11.5.sp,
                    lineHeight = 16.sp,
                    fontWeight = if (selected) FontWeight.W600 else FontWeight.W500,
                ),
                color = contentColor,
                maxLines = 1,
            )
            if (count != null) {
                Text(
                    text = count,
                    style = FolioTypography.Mono.copy(fontSize = 9.5.sp),
                    color = contentColor.copy(alpha = 0.75f),
                    maxLines = 1,
                )
            }
        }
    }
}
