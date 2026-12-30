package com.emaki.feature.gallery

import com.emaki.core.common.result.AppError
import com.emaki.domain.gallery.GalleryComment

const val COMMENTS_PAGE_SIZE = 20
const val MAX_COMMENT_LENGTH = 2000

sealed interface CommentsStatus {
    data object Loading : CommentsStatus
    data class Content(val comments: List<GalleryComment>) : CommentsStatus
    data class Error(val error: AppError) : CommentsStatus
}

enum class CommentEditorMode {
    NEW,
    EDIT,
}

enum class CommentValidation {
    EMPTY,
    TOO_LONG,
}

data class CommentEditorState(
    val mode: CommentEditorMode,
    val commentId: Long? = null,
    val text: String = "",
    val isLoading: Boolean = false,
    val isSubmitting: Boolean = false,
    val validation: CommentValidation? = null,
    val error: AppError? = null,
)

sealed interface CommentsMessage {
    data object Posted : CommentsMessage
    data object Edited : CommentsMessage
    data class Failed(val error: AppError) : CommentsMessage
}

data class CommentsUiState(
    val gid: Long = 0L,
    val token: String = "",
    val title: String = "",
    val status: CommentsStatus = CommentsStatus.Loading,
    val visibleCount: Int = 0,
    val signedIn: Boolean = false,
    val editor: CommentEditorState? = null,
    val loginPrompt: Boolean = false,
    val message: CommentsMessage? = null,
)
