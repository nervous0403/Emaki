package com.emaki.feature.library

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.emaki.core.designsystem.components.FolioButton
import com.emaki.core.designsystem.components.FolioButtonVariant
import com.emaki.core.designsystem.components.FolioDialog
import com.emaki.core.designsystem.components.FolioGalleryCover
import com.emaki.core.designsystem.components.FolioGalleryCoverCard
import com.emaki.core.designsystem.components.FolioIconButton
import com.emaki.core.designsystem.components.FolioSheet
import com.emaki.core.designsystem.icons.FolioIcons
import com.emaki.core.designsystem.theme.FolioShapes
import com.emaki.core.designsystem.theme.FolioTheme
import com.emaki.core.designsystem.theme.FolioTypography

@Composable
internal fun LibraryThumb(
    thumbUrl: String?,
    modifier: Modifier = Modifier,
    iconSize: Dp = 26.dp,
) {
    FolioGalleryCover(
        thumbUrl = thumbUrl,
        modifier = modifier,
        iconSize = iconSize,
    )
}

@Composable
internal fun DiscoverGalleryCard(
    summary: com.emaki.domain.gallery.GallerySummary,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    FolioGalleryCoverCard(
        data = summary.toFavoriteCardData(),
        thumbUrl = summary.thumbUrl,
        thumbWidth = summary.thumbWidth,
        thumbHeight = summary.thumbHeight,
        onClick = onClick,
        cardModifier = modifier,
    )
}

@Composable
internal fun LibraryOverlay(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    if (expanded) {
        FolioDialog(onDismissRequest = onDismissRequest, content = content)
    } else {
        FolioSheet(
            onDismissRequest = onDismissRequest,
            skipPartiallyExpanded = true,
            content = content,
        )
    }
}

@Composable
internal fun LibraryErrorBanner(
    message: String,
    retryLabel: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    retryTag: String = "library_error_retry",
) {
    val colors = FolioTheme.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(FolioShapes.Md)
            .background(colors.roseSoft)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            imageVector = FolioIcons.Info,
            contentDescription = null,
            tint = colors.rose,
            modifier = Modifier.size(16.dp),
        )
        Text(
            text = message,
            style = FolioTypography.Meta,
            color = colors.text,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = retryLabel,
            style = FolioTypography.Label,
            color = colors.primary,
            modifier = Modifier
                .clip(FolioShapes.Pill)
                .clickable(onClick = onRetry)
                .padding(horizontal = 8.dp, vertical = 4.dp)
                .testTag(retryTag),
        )
    }
}

@Composable
internal fun LibraryLoadMoreFooter(
    loading: Boolean,
    error: com.emaki.core.common.result.AppError?,
    loadMoreLabel: String,
    loadingLabel: String,
    errorLabel: String,
    retryLabel: String,
    onLoadMore: () -> Unit,
    tagPrefix: String,
    modifier: Modifier = Modifier,
) {
    val colors = FolioTheme.colors
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        when {
            loading -> Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.testTag("${tagPrefix}_load_more_loading"),
            ) {
                androidx.compose.material3.CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp,
                    color = colors.primary,
                )
                Text(
                    text = loadingLabel,
                    style = FolioTypography.Meta,
                    color = colors.textTertiary,
                )
            }
            error != null -> Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.testTag("${tagPrefix}_load_more_error"),
            ) {
                Text(
                    text = errorLabel,
                    style = FolioTypography.Meta,
                    color = colors.rose,
                )
                Text(
                    text = stringResource(error.messageRes()),
                    style = FolioTypography.Meta,
                    color = colors.textTertiary,
                )
                FolioButton(
                    text = retryLabel,
                    onClick = onLoadMore,
                    variant = FolioButtonVariant.Tonal,
                    modifier = Modifier.testTag("${tagPrefix}_load_more_retry"),
                )
            }
            else -> FolioButton(
                text = loadMoreLabel,
                onClick = onLoadMore,
                variant = FolioButtonVariant.Tonal,
                modifier = Modifier.testTag("${tagPrefix}_load_more"),
            )
        }
    }
}

@Composable
internal fun LibraryConfirmOverlay(
    expanded: Boolean,
    title: String,
    message: String,
    cancelLabel: String,
    confirmLabel: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
    dialogTag: String,
    cancelTag: String,
    confirmTag: String,
) {
    val colors = FolioTheme.colors
    LibraryOverlay(expanded = expanded, onDismissRequest = onDismiss) {
        Column(modifier = Modifier.testTag(dialogTag)) {
            Text(
                text = title,
                style = FolioTypography.Section,
                color = colors.text,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = message,
                style = FolioTypography.Meta,
                color = colors.textSecondary,
            )
            Spacer(Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FolioButton(
                    text = cancelLabel,
                    onClick = onDismiss,
                    variant = FolioButtonVariant.Tonal,
                    modifier = Modifier.testTag(cancelTag),
                )
                FolioButton(
                    text = confirmLabel,
                    onClick = onConfirm,
                    variant = FolioButtonVariant.Primary,
                    modifier = Modifier.testTag(confirmTag),
                )
            }
        }
    }
}
