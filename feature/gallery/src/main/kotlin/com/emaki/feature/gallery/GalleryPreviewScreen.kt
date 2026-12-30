package com.emaki.feature.gallery

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.emaki.core.designsystem.components.FolioButton
import com.emaki.core.designsystem.components.FolioButtonVariant
import com.emaki.core.designsystem.components.FolioEmptyState
import com.emaki.core.designsystem.components.FolioErrorState
import com.emaki.core.designsystem.components.FolioIconButton
import com.emaki.core.designsystem.components.FolioJumpPageDialog
import com.emaki.core.designsystem.components.FolioSkeletonBlock
import com.emaki.core.designsystem.components.FolioTopBar
import com.emaki.core.designsystem.icons.FolioIcons
import com.emaki.core.designsystem.theme.FolioLayout
import com.emaki.core.designsystem.theme.FolioShapes
import com.emaki.core.designsystem.theme.FolioTheme
import com.emaki.core.designsystem.theme.FolioTypography
import com.emaki.core.designsystem.theme.hairlineBorder
import com.emaki.domain.gallery.GalleryPreviewItem

data class GalleryPreviewActions(
    val onBack: () -> Unit = {},
    val onRetry: () -> Unit = {},
    val onLoadMore: () -> Unit = {},
    val onRetryAppend: () -> Unit = {},
    val onRetryJump: () -> Unit = {},
    val onDismissPageError: () -> Unit = {},
    val onJumpToPage: (Int) -> Unit = {},
    val onOpenReader: (Int) -> Unit = {},
)

@Composable
fun GalleryPreviewScreen(
    state: GalleryPreviewUiState,
    actions: GalleryPreviewActions,
    modifier: Modifier = Modifier,
    compact: Boolean = true,
    expanded: Boolean = false,
) {
    val colors = FolioTheme.colors
    val pageMargin = if (compact) 20.dp else 28.dp
    var jumpDialogVisible by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background),
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxHeight()
                    .then(
                        if (!compact) {
                            Modifier.widthIn(max = FolioLayout.Tablet.ContentMaxWidth)
                        } else {
                            Modifier
                        },
                    )
                    .fillMaxWidth()
                    .statusBarsPadding(),
            ) {
                FolioTopBar(
                    title = stringResource(R.string.preview_title),
                    kicker = stringResource(R.string.preview_kicker),
                    titleStyle = if (compact) FolioTypography.Display else FolioTypography.DisplayTablet,
                    startPadding = pageMargin,
                    navigation = {
                        FolioIconButton(
                            icon = FolioIcons.Back,
                            contentDescription = stringResource(R.string.preview_back),
                            onClick = actions.onBack,
                            modifier = Modifier.testTag("preview_back"),
                        )
                    },
                    actions = {
                        if (state.status is PreviewStatus.Content) {
                            FolioIconButton(
                                icon = FolioIcons.Jump,
                                contentDescription = stringResource(R.string.preview_jump),
                                onClick = { jumpDialogVisible = true },
                                enabled = !state.isJumping,
                                modifier = Modifier.testTag("preview_jump"),
                            )
                        }
                    },
                )
                if (state.title.isNotBlank() || state.status is PreviewStatus.Content) {
                    Text(
                        text = previewSubtitle(state),
                        style = FolioTypography.Meta,
                        color = colors.textTertiary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .padding(horizontal = pageMargin, vertical = 2.dp)
                            .testTag("preview_subtitle"),
                    )
                }
                if (state.pageError != null) {
                    PreviewPageErrorBanner(
                        failedPage = state.failedJumpPage ?: 0,
                        onRetry = actions.onRetryJump,
                        onDismiss = actions.onDismissPageError,
                        modifier = Modifier
                            .padding(horizontal = pageMargin)
                            .padding(top = 6.dp, bottom = 4.dp),
                    )
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                ) {
                    when (val status = state.status) {
                        PreviewStatus.Loading -> PreviewSkeleton(pageMargin)
                        is PreviewStatus.Error -> Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center,
                        ) {
                            FolioErrorState(
                                title = stringResource(status.error.errorTitleRes()),
                                message = stringResource(status.error.messageRes()),
                                retryLabel = stringResource(R.string.gallery_retry),
                                onRetry = actions.onRetry,
                                modifier = Modifier.testTag("preview_error"),
                            )
                        }
                        PreviewStatus.Empty -> Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center,
                        ) {
                            FolioEmptyState(
                                icon = FolioIcons.Image,
                                title = stringResource(R.string.preview_empty_title),
                                message = stringResource(R.string.preview_empty_message),
                                modifier = Modifier.testTag("preview_empty"),
                            )
                        }
                        is PreviewStatus.Content -> {
                            val sharedUrlCounts = remember(status.items) {
                                status.items.groupingBy { it.imageUrl }.eachCount()
                            }
                            LazyVerticalGrid(
                                columns = previewGridColumns(compact),
                                state = rememberLazyGridState(),
                                modifier = Modifier
                                    .fillMaxSize()
                                    .testTag("preview_grid"),
                                contentPadding = PaddingValues(
                                    start = pageMargin,
                                    end = pageMargin,
                                    top = 8.dp,
                                    bottom = 32.dp,
                                ),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                items(
                                    items = status.items,
                                    key = { it.pageNumber },
                                ) { item ->
                                    PreviewTile(
                                        item = item,
                                        isSprite = item.isSpriteTile(sharedUrlCounts[item.imageUrl] ?: 1),
                                        onClick = { actions.onOpenReader(item.pageNumber) },
                                    )
                                }
                                item(
                                    key = "preview_footer",
                                    span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) },
                                ) {
                                    PreviewFooter(
                                        state = state,
                                        actions = actions,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (jumpDialogVisible) {
        FolioJumpPageDialog(
            onConfirm = { page ->
                jumpDialogVisible = false
                actions.onJumpToPage(page)
            },
            onDismissRequest = { jumpDialogVisible = false },
            maxPage = state.totalPages,
            expanded = expanded || !compact,
        )
    }
}

@Composable
private fun previewSubtitle(state: GalleryPreviewUiState): String {
    val total = state.totalPages
    val page = state.currentPage + 1
    return when {
        state.title.isNotBlank() && total != null && total > 0 ->
            stringResource(R.string.preview_subtitle_with_total, state.title, page, total)
        state.title.isNotBlank() ->
            stringResource(R.string.preview_subtitle_only_page, state.title, page)
        else ->
            stringResource(R.string.preview_page_label, page)
    }
}

internal fun previewGridColumns(compact: Boolean): GridCells =
    if (compact) {
        GridCells.Fixed(3)
    } else {
        GridCells.Adaptive(FolioLayout.Grid.AdaptiveMinCellWidth)
    }

@Composable
private fun PreviewTile(
    item: GalleryPreviewItem,
    isSprite: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = FolioTheme.colors
    val pageLabel = stringResource(R.string.preview_page_label, item.pageNumber)
    Column(
        modifier = modifier
            .clip(FolioShapes.Sm)
            .clickable(role = Role.Button, onClick = onClick)
            .testTag("preview_tile_${item.pageNumber}"),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(item.previewAspectRatio())
                .clip(FolioShapes.Sm)
                .background(colors.card2)
                .hairlineBorder(colors.border, FolioShapes.Sm),
            contentAlignment = Alignment.Center,
        ) {
            GalleryPreviewThumbnail(
                item = item,
                isSprite = isSprite,
                modifier = Modifier.matchParentSize(),
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = pageLabel,
            style = FolioTypography.Meta,
            color = colors.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun PreviewFooter(
    state: GalleryPreviewUiState,
    actions: GalleryPreviewActions,
) {
    val colors = FolioTheme.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp, bottom = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (state.isLoadingMore) {
            Text(
                text = stringResource(R.string.gallery_load_more_loading),
                style = FolioTypography.Meta,
                color = colors.textTertiary,
                modifier = Modifier.testTag("preview_loading_more"),
            )
        }
        if (state.appendError != null) {
            Text(
                text = stringResource(R.string.preview_load_more_error),
                style = FolioTypography.Meta,
                color = colors.rose,
                modifier = Modifier.testTag("preview_load_more_error"),
            )
            FolioButton(
                text = stringResource(R.string.gallery_retry),
                onClick = actions.onRetryAppend,
                variant = FolioButtonVariant.Tonal,
                modifier = Modifier.testTag("preview_load_more_retry"),
            )
        } else if (state.hasNext && !state.isLoadingMore) {
            FolioButton(
                text = stringResource(R.string.preview_load_more),
                onClick = actions.onLoadMore,
                variant = FolioButtonVariant.Tonal,
                modifier = Modifier.testTag("preview_load_more"),
            )
        } else if (!state.hasNext && !state.isLoadingMore) {
            Text(
                text = stringResource(R.string.preview_no_more),
                style = FolioTypography.Meta,
                color = colors.textTertiary,
                modifier = Modifier.testTag("preview_no_more"),
            )
        }
        Text(
            text = stringResource(R.string.preview_original_hint),
            style = FolioTypography.Meta,
            color = colors.textTertiary,
            textAlign = TextAlign.Center,
            modifier = Modifier.testTag("preview_original_hint"),
        )
    }
}

@Composable
private fun PreviewPageErrorBanner(
    failedPage: Int,
    onRetry: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = FolioTheme.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(FolioShapes.Sm)
            .background(colors.roseSoft)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = stringResource(R.string.preview_page_error, failedPage),
            style = FolioTypography.Meta,
            color = colors.rose,
            modifier = Modifier
                .weight(1f)
                .testTag("preview_page_error"),
        )
        FolioButton(
            text = stringResource(R.string.gallery_retry),
            onClick = onRetry,
            variant = FolioButtonVariant.Tonal,
            modifier = Modifier.testTag("preview_page_retry"),
        )
        FolioIconButton(
            icon = FolioIcons.Close,
            contentDescription = stringResource(R.string.preview_back),
            onClick = onDismiss,
            modifier = Modifier.testTag("preview_page_dismiss"),
        )
    }
}

@Composable
private fun PreviewSkeleton(pageMargin: androidx.compose.ui.unit.Dp) {
    val columns = 3
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = pageMargin, vertical = 8.dp)
            .testTag("preview_skeleton"),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        repeat(3) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                repeat(columns) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        FolioSkeletonBlock(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(3f / 4f),
                            shape = FolioShapes.Sm,
                        )
                        FolioSkeletonBlock(
                            modifier = Modifier
                                .fillMaxWidth(0.6f)
                                .height(10.dp),
                            shape = FolioShapes.Xs,
                        )
                    }
                }
            }
        }
    }
}
