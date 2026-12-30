package com.emaki.feature.gallery

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.emaki.core.common.result.AppResult
import com.emaki.domain.account.AccountRepository
import com.emaki.domain.gallery.GalleryComment
import com.emaki.domain.gallery.GalleryCommentsPage
import com.emaki.domain.gallery.GalleryCommentsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class GalleryCommentsViewModel @Inject constructor(
    private val commentsRepository: GalleryCommentsRepository,
    private val accountRepository: AccountRepository,
) : ViewModel() {
    private val _uiState = MutableStateFlow(CommentsUiState())
    val uiState: StateFlow<CommentsUiState> = _uiState.asStateFlow()

    private var loadJob: Job? = null

    fun load(gid: Long, token: String, title: String) {
        val current = _uiState.value
        if (current.gid == gid && current.token == token && current.status is CommentsStatus.Content) {
            val signedIn = accountRepository.isSignedIn()
            if (current.signedIn != signedIn) _uiState.update { it.copy(signedIn = signedIn) }
            return
        }
        loadJob?.cancel()
        _uiState.value = CommentsUiState(
            gid = gid,
            token = token,
            title = title,
            signedIn = accountRepository.isSignedIn(),
        )
        loadJob = viewModelScope.launch { fetchComments(gid, token) }
    }

    fun retry() {
        val state = _uiState.value
        if (state.gid <= 0 || state.token.isEmpty()) return
        loadJob?.cancel()
        _uiState.update {
            it.copy(
                status = CommentsStatus.Loading,
                visibleCount = 0,
                message = null,
                signedIn = accountRepository.isSignedIn(),
            )
        }
        loadJob = viewModelScope.launch { fetchComments(state.gid, state.token) }
    }

    private suspend fun fetchComments(gid: Long, token: String) {
        when (val result = commentsRepository.loadComments(gid, token)) {
            is AppResult.Success -> if (isCurrent(gid, token)) {
                val comments = result.value.comments
                _uiState.update {
                    if (it.gid != gid || it.token != token) return@update it
                    it.copy(
                        status = CommentsStatus.Content(comments),
                        visibleCount = comments.size.coerceAtMost(COMMENTS_PAGE_SIZE),
                    )
                }
            }
            is AppResult.Failure -> if (isCurrent(gid, token)) {
                _uiState.update {
                    if (it.gid == gid && it.token == token) {
                        it.copy(status = CommentsStatus.Error(result.error))
                    } else {
                        it
                    }
                }
            }
        }
    }

    fun loadMore() {
        val state = _uiState.value
        val content = state.status as? CommentsStatus.Content ?: return
        if (state.visibleCount >= content.comments.size) return
        _uiState.update {
            it.copy(visibleCount = (state.visibleCount + COMMENTS_PAGE_SIZE).coerceAtMost(content.comments.size))
        }
    }

    fun openNewComment(prefill: String = "") {
        val signedIn = accountRepository.isSignedIn()
        if (!signedIn) {
            _uiState.update { it.copy(signedIn = false, loginPrompt = true) }
            return
        }
        _uiState.update {
            it.copy(
                signedIn = true,
                loginPrompt = false,
                message = null,
                editor = CommentEditorState(mode = CommentEditorMode.NEW, text = prefill),
            )
        }
    }

    fun openReply(comment: GalleryComment) {
        val user = comment.user.trim()
        val prefix = if (user.isEmpty()) "" else "@$user "
        openNewComment(prefill = prefix)
    }

    fun openEditComment(comment: GalleryComment) {
        val signedIn = accountRepository.isSignedIn()
        if (!signedIn) {
            _uiState.update { it.copy(signedIn = false, loginPrompt = true) }
            return
        }
        val state = _uiState.value
        _uiState.update {
            it.copy(
                signedIn = true,
                loginPrompt = false,
                message = null,
                editor = CommentEditorState(
                    mode = CommentEditorMode.EDIT,
                    commentId = comment.id,
                    text = "",
                    isLoading = true,
                ),
            )
        }
        viewModelScope.launch {
            when (val result = commentsRepository.loadEditableComment(state.gid, state.token, comment.id)) {
                is AppResult.Success -> updateEditor(state.gid, comment.id) {
                    it?.copy(text = result.value, isLoading = false, error = null)
                }
                is AppResult.Failure -> updateEditor(state.gid, comment.id) {
                    it?.copy(isLoading = false, error = result.error)
                }
            }
        }
    }

    fun onEditorTextChange(text: String) {
        _uiState.update { state ->
            val editor = state.editor ?: return@update state
            state.copy(editor = editor.copy(text = text, validation = null, error = null))
        }
    }

    fun closeEditor() {
        _uiState.update { it.copy(editor = null) }
    }

    fun submitEditor() {
        val state = _uiState.value
        val editor = state.editor ?: return
        if (editor.isSubmitting || editor.isLoading) return
        val trimmed = editor.text.trim()
        val validation = when {
            trimmed.isEmpty() -> CommentValidation.EMPTY
            trimmed.length > MAX_COMMENT_LENGTH -> CommentValidation.TOO_LONG
            else -> null
        }
        if (validation != null) {
            _uiState.update { it.copy(editor = editor.copy(validation = validation, error = null)) }
            return
        }
        val submitGid = state.gid
        val submitToken = state.token
        _uiState.update {
            it.copy(editor = editor.copy(isSubmitting = true, validation = null, error = null))
        }
        viewModelScope.launch {
            val editId = editor.commentId.takeIf { editor.mode == CommentEditorMode.EDIT }
            val result = commentsRepository.submitComment(submitGid, submitToken, trimmed, editId)
            if (!isCurrent(submitGid, submitToken)) return@launch
            when (result) {
                is AppResult.Success -> applySubmittedPage(
                    submitGid = submitGid,
                    submitToken = submitToken,
                    page = result.value,
                    message = if (editId == null) CommentsMessage.Posted else CommentsMessage.Edited,
                )
                is AppResult.Failure -> updateEditor(submitGid, editor.commentId) {
                    it?.copy(isSubmitting = false, error = result.error)
                }
            }
        }
    }

    private fun applySubmittedPage(
        submitGid: Long,
        submitToken: String,
        page: GalleryCommentsPage,
        message: CommentsMessage,
    ) {
        _uiState.update { state ->
            if (state.gid != submitGid || state.token != submitToken) return@update state
            val comments = page.comments
            state.copy(
                status = CommentsStatus.Content(comments),
                visibleCount = if (comments.isEmpty()) 0 else state.visibleCount.coerceAtLeast(
                    comments.size.coerceAtMost(COMMENTS_PAGE_SIZE),
                ),
                editor = null,
                loginPrompt = false,
                message = message,
            )
        }
    }

    fun voteComment(commentId: Long, vote: Int) {
        if (vote !in setOf(-1, 1)) return
        val signedIn = accountRepository.isSignedIn()
        if (!signedIn) {
            _uiState.update { it.copy(signedIn = false, loginPrompt = true) }
            return
        }
        val state = _uiState.value
        val content = state.status as? CommentsStatus.Content ?: return
        val original = content.comments.firstOrNull { it.id == commentId } ?: return
        if ((vote == 1 && original.voteUpEd) || (vote == -1 && original.voteDownEd)) return
        val optimistic = original.copy(
            score = original.score + vote,
            voteUpEd = original.voteUpEd || vote == 1,
            voteDownEd = original.voteDownEd || vote == -1,
            voteState = null,
        )
        replaceComment(state.gid, commentId, optimistic)
        viewModelScope.launch {
            when (val result = commentsRepository.voteComment(state.gid, state.token, commentId, vote)) {
                is AppResult.Success -> {
                    if (!isCurrent(state.gid, state.token)) return@launch
                    val current = currentComment(commentId)
                    if (current != null) {
                        val serverVote = result.value.vote
                        val updated = current.copy(
                            score = result.value.score,
                            voteUpEd = if (serverVote == 0) vote == 1 else serverVote > 0,
                            voteDownEd = if (serverVote == 0) vote == -1 else serverVote < 0,
                        )
                        replaceComment(state.gid, commentId, updated)
                    }
                }
                is AppResult.Failure -> {
                    if (!isCurrent(state.gid, state.token)) return@launch
                    replaceComment(state.gid, commentId, original)
                    _uiState.update { it.copy(message = CommentsMessage.Failed(result.error)) }
                }
            }
        }
    }

    fun dismissLoginPrompt() {
        _uiState.update { it.copy(loginPrompt = false) }
    }

    fun dismissMessage() {
        _uiState.update { it.copy(message = null) }
    }

    private fun replaceComment(gid: Long, commentId: Long, updated: GalleryComment) {
        _uiState.update { state ->
            if (state.gid != gid) return@update state
            val content = state.status as? CommentsStatus.Content ?: return@update state
            state.copy(
                status = CommentsStatus.Content(
                    content.comments.map { if (it.id == commentId) updated else it },
                ),
            )
        }
    }

    private fun currentComment(commentId: Long): GalleryComment? {
        val content = _uiState.value.status as? CommentsStatus.Content ?: return null
        return content.comments.firstOrNull { it.id == commentId }
    }

    private fun updateEditor(gid: Long, commentId: Long?, transform: (CommentEditorState?) -> CommentEditorState?) {
        _uiState.update { state ->
            if (state.gid != gid) return@update state
            val editor = state.editor ?: return@update state
            if (commentId != null && editor.commentId != commentId) return@update state
            state.copy(editor = transform(editor))
        }
    }

    private fun isCurrent(gid: Long, token: String): Boolean {
        val state = _uiState.value
        return state.gid == gid && state.token == token
    }
}
