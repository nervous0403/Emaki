package com.emaki.feature.gallery

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@Composable
fun GalleryPreviewRoute(
    viewModel: GalleryPreviewViewModel,
    gid: Long,
    token: String,
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = true,
    expanded: Boolean = false,
    onOpenReader: (Int) -> Unit = {},
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(gid, token) {
        viewModel.load(gid, token, title)
    }
    val actions = GalleryPreviewActions(
        onBack = onBack,
        onRetry = viewModel::retry,
        onLoadMore = viewModel::loadMore,
        onRetryAppend = viewModel::retryAppend,
        onRetryJump = viewModel::retryJump,
        onDismissPageError = viewModel::dismissPageError,
        onJumpToPage = viewModel::jumpToPage,
        onOpenReader = onOpenReader,
    )
    key(gid) {
        GalleryPreviewScreen(
            state = state,
            actions = actions,
            modifier = modifier,
            compact = compact,
            expanded = expanded,
        )
    }
}
