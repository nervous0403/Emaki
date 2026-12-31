package com.emaki.feature.gallery

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.emaki.core.common.result.AppError
import com.emaki.core.designsystem.components.FolioButton
import com.emaki.core.designsystem.components.FolioButtonVariant
import com.emaki.core.designsystem.components.FolioDialog
import com.emaki.core.designsystem.components.FolioEmptyState
import com.emaki.core.designsystem.components.FolioErrorState
import com.emaki.core.designsystem.components.FolioFab
import com.emaki.core.designsystem.components.FolioIconButton
import com.emaki.core.designsystem.components.FolioSheet
import com.emaki.core.designsystem.components.FolioSkeletonBlock
import com.emaki.core.designsystem.components.FolioToastHost
import com.emaki.core.designsystem.components.FolioToastMessage
import com.emaki.core.designsystem.components.FolioToastPlacement
import com.emaki.core.designsystem.components.FolioTopBar
import com.emaki.core.designsystem.icons.FolioIcons
import com.emaki.core.designsystem.theme.FolioLayout
import com.emaki.core.designsystem.theme.FolioShapes
import com.emaki.core.designsystem.theme.FolioTheme
import com.emaki.core.designsystem.theme.FolioTypography
import com.emaki.core.designsystem.theme.hairlineBorder
import com.emaki.domain.gallery.GalleryComment

data class GalleryCommentsActions(
    val onBack: () -> Unit = {},
    val onRetry: () -> Unit = {},
    val onLoadMore: () -> Unit = {},
    val onNewComment: () -> Unit = {},
    val onReply: (GalleryComment) -> Unit = {},
    val onEditComment: (GalleryComment) -> Unit = {},
    val onVote: (Long, Int) -> Unit = { _, _ -> },
    val onEditorTextChange: (String) -> Unit = {},
    val onEditorSubmit: () -> Unit = {},
    val onEditorDismiss: () -> Unit = {},
    val onLogin: () -> Unit = {},
    val onLoginDismiss: () -> Unit = {},
    val onDismissMessage: () -> Unit = {},
    val onOpenGalleryLink: (Long, String) -> Unit = { _, _ -> },
)

@Composable
fun GalleryCommentsScreen(
    state: CommentsUiState,
    actions: GalleryCommentsActions,
    modifier: Modifier = Modifier,
    compact: Boolean = true,
    expanded: Boolean = false,
) {
    val colors = FolioTheme.colors
    val pageMargin = if (compact) 20.dp else 28.dp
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
                    title = stringResource(R.string.comments_title),
                    kicker = stringResource(R.string.comments_kicker),
                    titleStyle = if (compact) FolioTypography.Display else FolioTypography.DisplayTablet,
                    startPadding = pageMargin,
                    navigation = {
                        FolioIconButton(
                            icon = FolioIcons.Back,
                            contentDescription = stringResource(R.string.comments_back),
                            onClick = actions.onBack,
                            modifier = Modifier.testTag("comments_back"),
                        )
                    },
                )
                if (state.title.isNotBlank()) {
                    Text(
                        text = state.title,
                        style = FolioTypography.Meta,
                        color = colors.textTertiary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = pageMargin, vertical = 2.dp),
                    )
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                ) {
                    when (val status = state.status) {
                        CommentsStatus.Loading -> CommentsSkeleton(pageMargin)
                        is CommentsStatus.Error -> Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center,
                        ) {
                            FolioErrorState(
                                title = stringResource(status.error.errorTitleRes()),
                                message = commentErrorMessage(status.error),
                                retryLabel = stringResource(R.string.gallery_retry),
                                onRetry = actions.onRetry,
                                modifier = Modifier.testTag("comments_error"),
                            )
                        }
                        is CommentsStatus.Content -> {
                            val comments = status.comments
                            if (comments.isEmpty()) {
                                Box(
                                    modifier = Modifier.fillMaxSize(),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    FolioEmptyState(
                                        icon = FolioIcons.Comment,
                                        title = stringResource(R.string.comments_empty_title),
                                        message = stringResource(R.string.comments_empty_message),
                                        actionLabel = stringResource(R.string.comments_empty_action),
                                        onAction = actions.onNewComment,
                                        modifier = Modifier.testTag("comments_empty"),
                                    )
                                }
                            } else {
                                val visible = comments.take(state.visibleCount.coerceAtLeast(0))
                                LazyColumn(
                                    state = rememberLazyListState(),
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .testTag("comments_list"),
                                    contentPadding = PaddingValues(
                                        start = pageMargin,
                                        end = pageMargin,
                                        top = 4.dp,
                                        bottom = 96.dp,
                                    ),
                                ) {
                                    itemsIndexed(
                                        items = visible,
                                        key = { index, comment -> "${comment.id}_$index" },
                                    ) { _, comment ->
                                        CommentRow(
                                            comment = comment,
                                            actions = actions,
                                        )
                                        HorizontalDivider(
                                            thickness = 1.dp,
                                            color = colors.border.copy(alpha = 0.6f),
                                        )
                                    }
                                    item(key = "comments_footer") {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(vertical = 16.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                        ) {
                                            if (state.visibleCount < comments.size) {
                                                FolioButton(
                                                    text = stringResource(R.string.comments_load_more),
                                                    onClick = actions.onLoadMore,
                                                    variant = FolioButtonVariant.Tonal,
                                                    modifier = Modifier.testTag("comments_load_more"),
                                                )
                                            } else {
                                                Text(
                                                    text = stringResource(R.string.comments_no_more),
                                                    style = FolioTypography.Meta,
                                                    color = colors.textTertiary,
                                                    modifier = Modifier.testTag("comments_no_more"),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        if (state.status is CommentsStatus.Content) {
            FolioFab(
                contentDescription = stringResource(R.string.comments_fab_new),
                icon = FolioIcons.Comment,
                onClick = actions.onNewComment,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(20.dp)
                    .testTag("comments_fab"),
            )
        }
        val toast = state.message?.let { commentsMessageToastMessage(it) }
        FolioToastHost(
            message = toast,
            placement = if (compact) FolioToastPlacement.TopCenter else FolioToastPlacement.TopEnd,
            onDismiss = actions.onDismissMessage,
        )
    }

    if (state.loginPrompt) {
        CommentsOverlayContainer(
            expanded = expanded,
            onDismissRequest = actions.onLoginDismiss,
            content = {
                Text(
                    text = stringResource(R.string.comments_login_title),
                    style = FolioTypography.Section,
                    color = colors.text,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.comments_login_message),
                    style = FolioTypography.Meta,
                    color = colors.textSecondary,
                )
                Spacer(Modifier.height(16.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                ) {
                    FolioButton(
                        text = stringResource(R.string.comments_cancel),
                        onClick = actions.onLoginDismiss,
                        variant = FolioButtonVariant.Tonal,
                        modifier = Modifier.testTag("comments_login_cancel"),
                    )
                    FolioButton(
                        text = stringResource(R.string.comments_go_login),
                        onClick = actions.onLogin,
                        modifier = Modifier.testTag("comments_login_go"),
                    )
                }
            },
        )
    }
    val editor = state.editor
    if (editor != null) {
        CommentsEditorOverlay(
            editor = editor,
            expanded = expanded,
            actions = actions,
        )
    }
}

@Composable
private fun CommentsOverlayContainer(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    if (expanded) {
        FolioDialog(onDismissRequest = onDismissRequest, content = content)
    } else {
        FolioSheet(onDismissRequest = onDismissRequest, content = content)
    }
}

@Composable
private fun CommentsEditorOverlay(
    editor: CommentEditorState,
    expanded: Boolean,
    actions: GalleryCommentsActions,
) {
    val colors = FolioTheme.colors
    CommentsOverlayContainer(expanded = expanded, onDismissRequest = actions.onEditorDismiss) {
        Text(
            text = stringResource(
                if (editor.mode == CommentEditorMode.EDIT) {
                    R.string.comments_editor_edit_title
                } else {
                    R.string.comments_editor_new_title
                },
            ),
            style = FolioTypography.Section,
            color = colors.text,
        )
        Spacer(Modifier.height(10.dp))
        if (editor.isLoading) {
            Text(
                text = stringResource(R.string.comments_editor_loading),
                style = FolioTypography.Meta,
                color = colors.textTertiary,
                modifier = Modifier.testTag("comment_editor_loading"),
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 120.dp, max = 220.dp)
                    .clip(FolioShapes.Md)
                    .background(colors.card)
                    .hairlineBorder(
                        if (editor.validation != null || editor.error != null) {
                            colors.rose
                        } else {
                            colors.border
                        },
                        FolioShapes.Md,
                    )
                    .padding(horizontal = 13.dp, vertical = 10.dp),
                contentAlignment = Alignment.TopStart,
            ) {
                if (editor.text.isEmpty()) {
                    Text(
                        text = stringResource(R.string.comments_editor_placeholder),
                        style = FolioTypography.Body.copy(fontSize = 13.sp),
                        color = colors.textTertiary,
                    )
                }
                BasicTextField(
                    value = editor.text,
                    onValueChange = actions.onEditorTextChange,
                    textStyle = FolioTypography.Body.copy(fontSize = 13.sp, color = colors.text),
                    cursorBrush = SolidColor(colors.primary),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 100.dp)
                        .testTag("comment_editor_input"),
                )
            }
        }
        val validationText = when (editor.validation) {
            CommentValidation.EMPTY -> stringResource(R.string.comments_editor_validation_empty)
            CommentValidation.TOO_LONG -> stringResource(
                R.string.comments_editor_validation_too_long,
                MAX_COMMENT_LENGTH,
            )
            null -> null
        }
        if (validationText != null) {
            Spacer(Modifier.height(6.dp))
            Text(
                text = validationText,
                style = FolioTypography.Meta,
                color = colors.rose,
                modifier = Modifier.testTag("comment_editor_validation"),
            )
        }
        if (editor.error != null) {
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(FolioShapes.Md)
                    .background(colors.roseSoft)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = commentErrorMessage(editor.error),
                    style = FolioTypography.Meta,
                    color = colors.text,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("comment_editor_error"),
                )
                if (editor.error is AppError.AuthRequired) {
                    Text(
                        text = stringResource(R.string.comments_go_login),
                        style = FolioTypography.Label.copy(fontSize = 12.sp),
                        color = colors.primary,
                        modifier = Modifier
                            .clip(FolioShapes.Pill)
                            .clickable(role = Role.Button, onClick = actions.onLogin)
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                            .testTag("comment_editor_login"),
                    )
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
        ) {
            FolioButton(
                text = stringResource(R.string.comments_cancel),
                onClick = actions.onEditorDismiss,
                variant = FolioButtonVariant.Tonal,
                modifier = Modifier.testTag("comment_editor_cancel"),
            )
            FolioButton(
                text = stringResource(
                    if (editor.mode == CommentEditorMode.EDIT) {
                        R.string.comments_editor_submit_edit
                    } else {
                        R.string.comments_editor_submit_new
                    },
                ),
                onClick = actions.onEditorSubmit,
                enabled = !editor.isSubmitting && !editor.isLoading,
                modifier = Modifier.testTag("comment_editor_submit"),
            )
        }
    }
}

@Composable
private fun CommentRow(
    comment: GalleryComment,
    actions: GalleryCommentsActions,
) {
    val colors = FolioTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp)
            .testTag("comment_${comment.id}"),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        InitialAvatar(text = comment.user, size = 24.dp)
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = comment.user.ifBlank { "-" },
                    style = FolioTypography.Label.copy(fontSize = 12.5.sp),
                    color = colors.text,
                    maxLines = 1,
                )
                if (comment.isUploaderComment) {
                    Box(
                        modifier = Modifier
                            .clip(FolioShapes.Xs)
                            .background(colors.primarySoft)
                            .padding(horizontal = 4.dp, vertical = 1.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.comments_uploader_badge),
                            style = FolioTypography.Micro.copy(fontSize = 8.5.sp),
                            color = colors.primary,
                        )
                    }
                }
                Spacer(Modifier.weight(1f))
                if (comment.postedAt.isNotBlank()) {
                    Text(
                        text = comment.postedAt,
                        style = FolioTypography.Mono.copy(fontSize = 9.sp),
                        color = colors.textTertiary,
                        maxLines = 1,
                    )
                }
            }
            CommentRichContent(
                comment = comment,
                style = FolioTypography.Body.copy(fontSize = 13.5.sp, lineHeight = 20.sp),
                color = colors.text,
                imageMaxHeight = 240.dp,
                onOpenGallery = actions.onOpenGalleryLink,
                modifier = Modifier.fillMaxWidth(),
            )
            comment.lastEditedAt?.takeIf { it.isNotBlank() }?.let { edited ->
                Text(
                    text = stringResource(R.string.comments_edited_at, edited),
                    style = FolioTypography.Meta.copy(fontSize = 11.sp),
                    color = colors.textTertiary,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(
                    modifier = Modifier
                        .clip(FolioShapes.Pill)
                        .clickable(role = Role.Button) { actions.onVote(comment.id, 1) }
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                        .testTag("comment_up_${comment.id}"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Icon(
                        imageVector = FolioIcons.Like,
                        contentDescription = stringResource(R.string.comments_upvote),
                        tint = if (comment.voteUpEd) colors.primary else colors.textSecondary,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = comment.score.toString(),
                        style = FolioTypography.Mono.copy(fontSize = 10.sp),
                        color = if (comment.voteUpEd) colors.primary else colors.textSecondary,
                    )
                }
                Row(
                    modifier = Modifier
                        .clip(FolioShapes.Pill)
                        .clickable(role = Role.Button) { actions.onVote(comment.id, -1) }
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                        .testTag("comment_down_${comment.id}"),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = FolioIcons.Thumb,
                        contentDescription = stringResource(R.string.comments_downvote),
                        tint = if (comment.voteDownEd) colors.rose else colors.textTertiary,
                        modifier = Modifier
                            .size(14.dp)
                            .rotate(180f),
                    )
                }
                Spacer(Modifier.weight(1f))
                Text(
                    text = stringResource(R.string.comments_reply),
                    style = FolioTypography.Label.copy(fontSize = 12.sp, fontWeight = FontWeight.W500),
                    color = colors.textSecondary,
                    modifier = Modifier
                        .clip(FolioShapes.Pill)
                        .clickable(role = Role.Button) { actions.onReply(comment) }
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                        .testTag("comment_reply_${comment.id}"),
                )
                if (comment.editable) {
                    Text(
                        text = stringResource(R.string.comments_edit),
                        style = FolioTypography.Label.copy(fontSize = 12.sp, fontWeight = FontWeight.W500),
                        color = colors.primary,
                        modifier = Modifier
                            .clip(FolioShapes.Pill)
                            .clickable(role = Role.Button) { actions.onEditComment(comment) }
                            .padding(horizontal = 6.dp, vertical = 4.dp)
                            .testTag("comment_edit_${comment.id}"),
                    )
                }
            }
        }
    }
}

@Composable
private fun commentErrorMessage(error: AppError): String {
    val serverMessage = (error as? AppError.Parse)?.detail?.takeIf { it.isNotBlank() }
    return serverMessage ?: stringResource(error.messageRes())
}

@Composable
private fun commentsMessageToastMessage(message: CommentsMessage): FolioToastMessage {
    val text = when (message) {
        CommentsMessage.Posted -> stringResource(R.string.comments_posted)
        CommentsMessage.Edited -> stringResource(R.string.comments_edited_done)
        is CommentsMessage.Failed ->
            stringResource(R.string.comments_action_failed, commentErrorMessage(message.error))
    }
    return FolioToastMessage(
        text = text,
        isError = message is CommentsMessage.Failed,
        testTag = "comments_message",
        dismissTag = "comments_message_dismiss",
        dismissContentDescription = stringResource(R.string.comments_dismiss_message),
    )
}

@Composable
private fun CommentsSkeleton(pageMargin: androidx.compose.ui.unit.Dp) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = pageMargin, vertical = 12.dp)
            .testTag("comments_skeleton"),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        repeat(3) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                FolioSkeletonBlock(modifier = Modifier.size(24.dp), shape = CircleShape)
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FolioSkeletonBlock(modifier = Modifier.width(96.dp).height(12.dp), shape = FolioShapes.Xs)
                    FolioSkeletonBlock(modifier = Modifier.fillMaxWidth().height(14.dp), shape = FolioShapes.Xs)
                    FolioSkeletonBlock(modifier = Modifier.fillMaxWidth(0.7f).height(14.dp), shape = FolioShapes.Xs)
                }
            }
        }
    }
}
