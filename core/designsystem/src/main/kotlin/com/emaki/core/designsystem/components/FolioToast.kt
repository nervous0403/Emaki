package com.emaki.core.designsystem.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.emaki.core.designsystem.icons.FolioIcons
import com.emaki.core.designsystem.theme.FolioShapes
import com.emaki.core.designsystem.theme.FolioTheme
import com.emaki.core.designsystem.theme.FolioTypography
import com.emaki.core.designsystem.theme.hairlineBorder
import kotlinx.coroutines.delay

/** Where a transient message toast anchors: phones use top-center, foldables/tablets top-end. */
enum class FolioToastPlacement {
    TopCenter,
    TopEnd,
}

/** Visual payload for [FolioToastHost]; screens resolve localized text before constructing it. */
data class FolioToastMessage(
    val text: String,
    val isError: Boolean = false,
    val actionLabel: String? = null,
    val onAction: (() -> Unit)? = null,
    val testTag: String = "folio_toast",
    val textTag: String? = null,
    val actionTag: String? = null,
    val dismissTag: String? = null,
    val dismissContentDescription: String? = null,
)

/** Default auto-dismiss delay for transient message toasts. */
const val FOLIO_TOAST_AUTO_DISMISS_MILLIS: Long = 5000L

/**
 * Fixed-position transient message host. It overlays the host screen without affecting layout,
 * slides down from the top edge (top-center on phones, top-end on foldables/tablets) and
 * collapses back automatically after [autoDismissMillis]; a new message restarts the timer.
 */
@Composable
fun BoxScope.FolioToastHost(
    message: FolioToastMessage?,
    placement: FolioToastPlacement,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    autoDismissMillis: Long = FOLIO_TOAST_AUTO_DISMISS_MILLIS,
) {
    val colors = FolioTheme.colors
    var lastMessage by remember { mutableStateOf(message) }
    LaunchedEffect(message) {
        if (message != null) lastMessage = message
    }
    val visible = message != null
    val display = message ?: lastMessage
    val messageKey = message?.let { it.testTag to it.text }
    LaunchedEffect(messageKey, visible) {
        if (visible && autoDismissMillis > 0L) {
            delay(autoDismissMillis)
            onDismiss()
        }
    }
    AnimatedVisibility(
        visible = visible,
        enter = slideInVertically(initialOffsetY = { -it }) + fadeIn(),
        exit = slideOutVertically(targetOffsetY = { -it }) + fadeOut(),
        modifier = modifier
            .align(
                if (placement == FolioToastPlacement.TopCenter) {
                    Alignment.TopCenter
                } else {
                    Alignment.TopEnd
                },
            )
            .statusBarsPadding()
            .padding(top = 60.dp, start = 16.dp, end = 16.dp)
            .zIndex(20f),
    ) {
        val current = display ?: return@AnimatedVisibility
        val container = if (current.isError) colors.roseSoft else colors.pineSoft
        val border = if (current.isError) {
            colors.rose.copy(alpha = 0.35f)
        } else {
            colors.pine.copy(alpha = 0.35f)
        }
        val iconTint = if (current.isError) colors.rose else colors.pine
        Row(
            modifier = Modifier
                .widthIn(
                    max = if (placement == FolioToastPlacement.TopCenter) 460.dp else 360.dp,
                )
                .clip(FolioShapes.Md)
                .background(container)
                .hairlineBorder(border, FolioShapes.Md)
                .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp)
                .testTag(current.testTag),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = if (current.isError) FolioIcons.Info else FolioIcons.Check,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = current.text,
                style = FolioTypography.Meta,
                color = colors.text,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.then(
                    if (current.textTag != null) Modifier.testTag(current.textTag) else Modifier,
                ),
            )
            val actionLabel = current.actionLabel
            val onAction = current.onAction
            if (actionLabel != null && onAction != null) {
                Text(
                    text = actionLabel,
                    style = FolioTypography.Label.copy(fontSize = 12.sp),
                    color = colors.primary,
                    maxLines = 1,
                    modifier = Modifier
                        .clip(FolioShapes.Pill)
                        .clickable(role = Role.Button, onClick = onAction)
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                        .then(if (current.actionTag != null) Modifier.testTag(current.actionTag) else Modifier),
                )
            }
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .clickable(role = Role.Button, onClick = onDismiss)
                    .then(if (current.dismissTag != null) Modifier.testTag(current.dismissTag) else Modifier),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = FolioIcons.Close,
                    contentDescription = current.dismissContentDescription,
                    tint = colors.textTertiary,
                    modifier = Modifier.size(14.dp),
                )
            }
        }
    }
}
