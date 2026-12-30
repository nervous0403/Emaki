package com.emaki.feature.gallery

import android.app.Application
import com.emaki.core.common.result.AppError
import com.emaki.core.common.result.AppResult
import com.emaki.core.testing.FakeAccountRepository
import com.emaki.core.testing.FakeGalleryCommentsRepository
import com.emaki.core.testing.FakeGalleryData
import com.emaki.core.testing.MainDispatcherRule
import com.emaki.domain.gallery.GalleryComment
import com.emaki.domain.gallery.GalleryCommentVote
import com.emaki.domain.gallery.GalleryCommentsPage
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [36])
class GalleryCommentsViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule(dispatcher)

    private fun createViewModel(
        repository: FakeGalleryCommentsRepository = FakeGalleryCommentsRepository(),
        account: FakeAccountRepository = FakeAccountRepository(signedIn = true),
    ) = GalleryCommentsViewModel(repository, account)

    @Test
    fun loadPaginatesVisibleCommentsAndLoadMoreRevealsRest() = runTest(dispatcher.scheduler) {
        val comments = FakeGalleryData.comments(count = 28)
        val repo = FakeGalleryCommentsRepository(
            onLoad = { _, _ -> AppResult.Success(GalleryCommentsPage(comments, hasMore = false)) },
        )
        val viewModel = createViewModel(repo)

        viewModel.load(7L, "tok7", "标题")
        advanceUntilIdle()

        val loaded = viewModel.uiState.value
        assertEquals(7L, loaded.gid)
        assertEquals("标题", loaded.title)
        val content = loaded.status as CommentsStatus.Content
        assertEquals(28, content.comments.size)
        assertEquals(COMMENTS_PAGE_SIZE, loaded.visibleCount)
        assertEquals(listOf(7L to "tok7"), repo.loadRequests)

        viewModel.loadMore()
        assertEquals(28, viewModel.uiState.value.visibleCount)
        viewModel.loadMore()
        assertEquals(28, viewModel.uiState.value.visibleCount)

        viewModel.load(7L, "tok7", "标题")
        advanceUntilIdle()
        assertEquals(1, repo.loadRequests.size)
    }

    @Test
    fun loadFailureShowsErrorAndRetryRefreshesSignInState() = runTest(dispatcher.scheduler) {
        var attempts = 0
        val repo = FakeGalleryCommentsRepository(
            onLoad = { _, _ ->
                attempts += 1
                if (attempts == 1) {
                    AppResult.Failure(AppError.Network())
                } else {
                    AppResult.Success(GalleryCommentsPage(FakeGalleryData.comments(2)))
                }
            },
        )
        val account = FakeAccountRepository(signedIn = false)
        val viewModel = createViewModel(repo, account)

        viewModel.load(3L, "tok3", "标题")
        advanceUntilIdle()
        assertTrue((viewModel.uiState.value.status as CommentsStatus.Error).error is AppError.Network)

        account.signedIn = true
        viewModel.retry()
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(CommentsStatus.Content::class, state.status::class)
        assertTrue(state.signedIn)
        assertEquals(2, repo.loadRequests.size)
    }

    @Test
    fun newCommentRequiresLoginAndValidatesInput() = runTest(dispatcher.scheduler) {
        val repo = FakeGalleryCommentsRepository(
            onLoad = { _, _ -> AppResult.Success(GalleryCommentsPage(FakeGalleryData.comments(1))) },
        )
        val account = FakeAccountRepository(signedIn = false)
        val viewModel = createViewModel(repo, account)
        viewModel.load(1L, "tok1", "标题")
        advanceUntilIdle()

        viewModel.openNewComment()
        assertTrue(viewModel.uiState.value.loginPrompt)
        assertNull(viewModel.uiState.value.editor)
        viewModel.dismissLoginPrompt()
        assertFalse(viewModel.uiState.value.loginPrompt)

        account.signedIn = true
        viewModel.openNewComment()
        val editor = viewModel.uiState.value.editor
        assertNotNull(editor)
        assertEquals(CommentEditorMode.NEW, editor!!.mode)

        viewModel.onEditorTextChange("   ")
        viewModel.submitEditor()
        assertEquals(CommentValidation.EMPTY, viewModel.uiState.value.editor?.validation)
        assertTrue(repo.submitRequests.isEmpty())

        viewModel.onEditorTextChange("a".repeat(MAX_COMMENT_LENGTH + 1))
        viewModel.submitEditor()
        assertEquals(CommentValidation.TOO_LONG, viewModel.uiState.value.editor?.validation)
        assertTrue(repo.submitRequests.isEmpty())
    }

    @Test
    fun submitNewCommentPostsAndReplacesPage() = runTest(dispatcher.scheduler) {
        val initial = FakeGalleryData.comments(2)
        val posted = listOf(comment(id = 99, user = "me", text = "新评论")) + initial
        val repo = FakeGalleryCommentsRepository(
            onLoad = { _, _ -> AppResult.Success(GalleryCommentsPage(initial)) },
            onSubmit = { _, _, _, _ -> AppResult.Success(GalleryCommentsPage(posted)) },
        )
        val viewModel = createViewModel(repo)
        viewModel.load(1L, "tok1", "标题")
        advanceUntilIdle()

        viewModel.openNewComment()
        viewModel.onEditorTextChange("  新评论  ")
        viewModel.submitEditor()
        advanceUntilIdle()

        assertEquals(
            FakeGalleryCommentsRepository.SubmitRequest(1L, "tok1", "新评论", null),
            repo.submitRequests.single(),
        )
        val state = viewModel.uiState.value
        assertNull(state.editor)
        assertEquals(CommentsMessage.Posted, state.message)
        assertEquals(3, (state.status as CommentsStatus.Content).comments.size)
    }

    @Test
    fun submitFailureKeepsEditorWithError() = runTest(dispatcher.scheduler) {
        val repo = FakeGalleryCommentsRepository(
            onLoad = { _, _ -> AppResult.Success(GalleryCommentsPage(FakeGalleryData.comments(1))) },
            onSubmit = { _, _, _, _ -> AppResult.Failure(AppError.AuthRequired("comment")) },
        )
        val viewModel = createViewModel(repo)
        viewModel.load(1L, "tok1", "标题")
        advanceUntilIdle()

        viewModel.openNewComment()
        viewModel.onEditorTextChange("内容")
        viewModel.submitEditor()
        advanceUntilIdle()

        val editor = viewModel.uiState.value.editor
        assertNotNull(editor)
        assertFalse(editor!!.isSubmitting)
        assertTrue(editor.error is AppError.AuthRequired)
        assertNull(viewModel.uiState.value.message)
    }

    @Test
    fun replyPrefillsMentionAndEditLoadsEditableComment() = runTest(dispatcher.scheduler) {
        val editable = comment(id = 2, user = "user2", text = "旧内容")
        val repo = FakeGalleryCommentsRepository(
            onLoad = { _, _ -> AppResult.Success(GalleryCommentsPage(listOf(comment(1), editable))) },
            onEditable = { _, _, _ -> AppResult.Success("可编辑内容") },
            onSubmit = { _, _, _, _ -> AppResult.Success(GalleryCommentsPage(listOf(editable))) },
        )
        val viewModel = createViewModel(repo)
        viewModel.load(5L, "tok5", "标题")
        advanceUntilIdle()

        viewModel.openReply(editable)
        assertEquals("@user2 ", viewModel.uiState.value.editor?.text)
        assertEquals(CommentEditorMode.NEW, viewModel.uiState.value.editor?.mode)

        viewModel.openEditComment(editable)
        advanceUntilIdle()
        assertEquals(listOf(Triple(5L, "tok5", 2L)), repo.editableRequests)
        val loaded = viewModel.uiState.value.editor!!
        assertEquals(CommentEditorMode.EDIT, loaded.mode)
        assertEquals(2L, loaded.commentId)
        assertEquals("可编辑内容", loaded.text)
        assertFalse(loaded.isLoading)

        viewModel.onEditorTextChange("修改后")
        viewModel.submitEditor()
        advanceUntilIdle()
        assertEquals(
            FakeGalleryCommentsRepository.SubmitRequest(5L, "tok5", "修改后", 2L),
            repo.submitRequests.single(),
        )
        val state = viewModel.uiState.value
        assertNull(state.editor)
        assertEquals(CommentsMessage.Edited, state.message)
    }

    @Test
    fun editRequiresLoginAndSurfacesEditableLoadError() = runTest(dispatcher.scheduler) {
        val editable = comment(id = 2, user = "user2", text = "旧内容")
        val repo = FakeGalleryCommentsRepository(
            onLoad = { _, _ -> AppResult.Success(GalleryCommentsPage(listOf(editable))) },
            onEditable = { _, _, _ -> AppResult.Failure(AppError.Network()) },
        )
        val account = FakeAccountRepository(signedIn = false)
        val viewModel = createViewModel(repo, account)
        viewModel.load(5L, "tok5", "标题")
        advanceUntilIdle()

        viewModel.openEditComment(editable)
        assertTrue(viewModel.uiState.value.loginPrompt)
        assertNull(viewModel.uiState.value.editor)

        account.signedIn = true
        viewModel.openEditComment(editable)
        advanceUntilIdle()
        val editor = viewModel.uiState.value.editor!!
        assertFalse(editor.isLoading)
        assertTrue(editor.error is AppError.Network)
    }

    @Test
    fun voteOptimisticallyUpdatesAndAppliesServerResult() = runTest(dispatcher.scheduler) {
        val comment = comment(id = 1, user = "user1", text = "内容", score = 10)
        val repo = FakeGalleryCommentsRepository(
            onLoad = { _, _ -> AppResult.Success(GalleryCommentsPage(listOf(comment))) },
            onVote = { _, _, id, _ -> AppResult.Success(GalleryCommentVote(id, score = 12, vote = 1)) },
        )
        val viewModel = createViewModel(repo)
        viewModel.load(1L, "tok1", "标题")
        advanceUntilIdle()

        viewModel.voteComment(1L, 1)
        advanceUntilIdle()

        val voted = (viewModel.uiState.value.status as CommentsStatus.Content).comments.single()
        assertEquals(12, voted.score)
        assertTrue(voted.voteUpEd)
        assertFalse(voted.voteDownEd)
        assertEquals(
            listOf(FakeGalleryCommentsRepository.VoteRequest(1L, "tok1", 1L, 1)),
            repo.voteRequests,
        )

        viewModel.voteComment(1L, 1)
        advanceUntilIdle()
        assertEquals(1, repo.voteRequests.size)
    }

    @Test
    fun voteFailureRollsBackOptimisticChange() = runTest(dispatcher.scheduler) {
        val comment = comment(id = 1, user = "user1", text = "内容", score = 10)
        val gate = CompletableDeferred<Unit>()
        val repo = FakeGalleryCommentsRepository(
            onLoad = { _, _ -> AppResult.Success(GalleryCommentsPage(listOf(comment))) },
            onVote = { _, _, _, _ ->
                gate.await()
                AppResult.Failure(AppError.Network())
            },
        )
        val viewModel = createViewModel(repo)
        viewModel.load(1L, "tok1", "标题")
        advanceUntilIdle()

        viewModel.voteComment(1L, -1)
        val optimistic = (viewModel.uiState.value.status as CommentsStatus.Content).comments.single()
        assertEquals(9, optimistic.score)
        assertTrue(optimistic.voteDownEd)

        gate.complete(Unit)
        advanceUntilIdle()

        val rolledBack = (viewModel.uiState.value.status as CommentsStatus.Content).comments.single()
        assertEquals(10, rolledBack.score)
        assertFalse(rolledBack.voteDownEd)
        assertFalse(rolledBack.voteUpEd)
        assertTrue(viewModel.uiState.value.message is CommentsMessage.Failed)
    }

    @Test
    fun voteRequiresLogin() = runTest(dispatcher.scheduler) {
        val comment = comment(id = 1, user = "user1", text = "内容")
        val repo = FakeGalleryCommentsRepository(
            onLoad = { _, _ -> AppResult.Success(GalleryCommentsPage(listOf(comment))) },
        )
        val viewModel = createViewModel(repo, account = FakeAccountRepository(signedIn = false))
        viewModel.load(1L, "tok1", "标题")
        advanceUntilIdle()

        viewModel.voteComment(1L, 1)

        assertTrue(viewModel.uiState.value.loginPrompt)
        assertTrue(repo.voteRequests.isEmpty())
    }

    private fun comment(
        id: Long,
        user: String = "user$id",
        text: String = "评论 $id",
        score: Int = 0,
        editable: Boolean = false,
    ) = GalleryComment(
        id = id,
        user = user,
        postedAt = "2026-12-21 22:10",
        contentHtml = "<p>$text</p>",
        contentText = text,
        score = score,
        editable = editable,
    )
}
