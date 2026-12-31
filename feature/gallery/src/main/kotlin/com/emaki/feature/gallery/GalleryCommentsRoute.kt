package com.emaki.feature.gallery

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@Composable
fun GalleryCommentsRoute(
    viewModel: GalleryCommentsViewModel,
    gid: Long,
    token: String,
    title: String,
    onBack: () -> Unit,
    onLoginRequired: () -> Unit,
    onOpenGallery: (Long, String) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier,
    compact: Boolean = true,
    expanded: Boolean = false,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(gid, token) {
        viewModel.load(gid, token, title)
    }
    val actions = GalleryCommentsActions(
        onBack = onBack,
        onRetry = viewModel::retry,
        onLoadMore = viewModel::loadMore,
        onNewComment = { viewModel.openNewComment() },
        onReply = viewModel::openReply,
        onEditComment = viewModel::openEditComment,
        onVote = viewModel::voteComment,
        onEditorTextChange = viewModel::onEditorTextChange,
        onEditorSubmit = viewModel::submitEditor,
        onEditorDismiss = viewModel::closeEditor,
        onLogin = {
            viewModel.closeEditor()
            viewModel.dismissLoginPrompt()
            onLoginRequired()
        },
        onLoginDismiss = viewModel::dismissLoginPrompt,
        onDismissMessage = viewModel::dismissMessage,
        onOpenGalleryLink = onOpenGallery,
    )
    key(gid) {
        GalleryCommentsScreen(
            state = state,
            actions = actions,
            modifier = modifier,
            compact = compact,
            expanded = expanded,
        )
    }
}
