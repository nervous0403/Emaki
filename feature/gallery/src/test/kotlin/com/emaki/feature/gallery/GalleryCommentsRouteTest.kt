package com.emaki.feature.gallery

import android.app.Application
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTextInput
import com.emaki.core.common.result.AppError
import com.emaki.core.common.result.AppResult
import com.emaki.core.designsystem.theme.EmakiTheme
import com.emaki.core.designsystem.theme.FolioThemeMode
import com.emaki.core.testing.FakeAccountRepository
import com.emaki.core.testing.FakeGalleryCommentsRepository
import com.emaki.core.testing.FakeGalleryData
import com.emaki.domain.gallery.GalleryComment
import com.emaki.domain.gallery.GalleryCommentVote
import com.emaki.domain.gallery.GalleryCommentsPage
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [36], qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
class GalleryCommentsRouteTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun routeLoadsCommentsAndLoadMoreRevealsRemaining() {
        val comments = FakeGalleryData.comments(count = 25) + comment(
            id = 26,
            user = "extra",
            text = "最后一条评论",
        )
        val repo = FakeGalleryCommentsRepository(
            onLoad = { _, _ -> AppResult.Success(GalleryCommentsPage(comments)) },
        )
        setRoute(repo)

        waitForText("评论内容 1")
        composeRule.onNodeWithTag("comments_list").performScrollToIndex(20)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("comments_load_more").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("comments_list").performScrollToIndex(26)
        composeRule.waitForIdle()

        waitForText("最后一条评论")
        assertEquals(listOf(1L to "tok1"), repo.loadRequests)
    }

    @Test
    fun newCommentValidatesInputAndPosts() {
        val initial = FakeGalleryData.comments(count = 1)
        val updated = initial + comment(id = 9, user = "me", text = "新写的评论", score = 0)
        val repo = FakeGalleryCommentsRepository(
            onLoad = { _, _ -> AppResult.Success(GalleryCommentsPage(initial)) },
            onSubmit = { _, _, _, _ -> AppResult.Success(GalleryCommentsPage(updated)) },
        )
        setRoute(repo)
        waitForText("评论内容 1")

        composeRule.onNodeWithTag("comments_fab").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("回复评论").assertExists()
        composeRule.onNodeWithTag("comment_editor_submit").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("comment_editor_validation").assertExists()
        composeRule.onNodeWithText("评论内容不能为空").assertExists()

        composeRule.onNodeWithTag("comment_editor_input").performTextInput("新写的评论")
        composeRule.onNodeWithTag("comment_editor_submit").performClick()
        composeRule.waitUntil(TIMEOUT) { repo.submitRequests.size == 1 }

        assertEquals("新写的评论", repo.submitRequests.single().text)
        assertEquals(null, repo.submitRequests.single().editCommentId)
        waitForText("评论已发布")
        composeRule.onNodeWithTag("comments_message").assertExists()
        composeRule.onNodeWithTag("comments_fab").assertExists()
    }

    @Test
    fun serverCommentMessageIsShownInsteadOfGenericParseError() {
        val initial = FakeGalleryData.comments(count = 1)
        val repo = FakeGalleryCommentsRepository(
            onLoad = { _, _ -> AppResult.Success(GalleryCommentsPage(initial)) },
            onSubmit = { _, _, _, _ ->
                AppResult.Failure(
                    AppError.Parse(
                        pageType = "gallery_comments",
                        missingFields = listOf("error"),
                        detail = "Your comment is too short.",
                    ),
                )
            },
        )
        setRoute(repo)
        waitForText("评论内容 1")

        composeRule.onNodeWithTag("comments_fab").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("comment_editor_input").performTextInput("test")
        composeRule.onNodeWithTag("comment_editor_submit").performClick()
        composeRule.waitUntil(TIMEOUT) { repo.submitRequests.size == 1 }
        waitForText("Your comment is too short.")
        composeRule.onNodeWithTag("comment_editor_error").assertExists()
    }

    @Test
    fun replyPrefillsMentionAndEditLoadsEditableText() {
        val editable = comment(id = 2, user = "user2", text = "旧评论内容", editable = true)
        val repo = FakeGalleryCommentsRepository(
            onLoad = { _, _ -> AppResult.Success(GalleryCommentsPage(listOf(comment(1), editable))) },
            onEditable = { _, _, _ -> AppResult.Success("旧评论内容（可编辑）") },
            onSubmit = { _, _, _, _ -> AppResult.Success(GalleryCommentsPage(listOf(editable))) },
        )
        setRoute(repo)
        waitForText("评论 1")

        composeRule.onNodeWithTag("comment_reply_2").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("comment_editor_input").assertTextContains("@user2 ")
        composeRule.onNodeWithTag("comment_editor_cancel").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("comment_edit_2").performClick()
        composeRule.waitUntil(TIMEOUT) {
            composeRule.onAllNodesWithText("旧评论内容（可编辑）").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("编辑评论").assertExists()
        composeRule.onNodeWithTag("comment_editor_submit").performClick()
        composeRule.waitUntil(TIMEOUT) { repo.submitRequests.size == 1 }

        assertEquals(2L, repo.submitRequests.single().editCommentId)
        waitForText("评论已更新")
    }

    @Test
    fun signedOutPromptsLoginAndPassesCallback() {
        val repo = FakeGalleryCommentsRepository(
            onLoad = { _, _ -> AppResult.Success(GalleryCommentsPage(FakeGalleryData.comments(1))) },
        )
        var loginRequests = 0
        setRoute(
            repo = repo,
            account = FakeAccountRepository(signedIn = false),
            onLoginRequired = { loginRequests += 1 },
        )
        waitForText("评论内容 1")

        composeRule.onNodeWithTag("comments_fab").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("需要登录").assertExists()
        composeRule.onNodeWithTag("comments_login_cancel").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("需要登录").assertDoesNotExist()

        composeRule.onNodeWithTag("comments_fab").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("comments_login_go").performClick()
        composeRule.waitForIdle()
        assertEquals(1, loginRequests)
        composeRule.onNodeWithText("需要登录").assertDoesNotExist()
    }

    @Test
    fun voteUpdatesScoreAndRemovesLoginGateWhenSignedIn() {
        val repo = FakeGalleryCommentsRepository(
            onLoad = { _, _ -> AppResult.Success(GalleryCommentsPage(listOf(comment(1, "user1", "内容", score = 10)))) },
            onVote = { _, _, id, _ -> AppResult.Success(GalleryCommentVote(id, score = 11, vote = 1)) },
        )
        setRoute(repo)
        waitForText("内容")

        composeRule.onNodeWithTag("comment_up_1").performClick()
        composeRule.waitUntil(TIMEOUT) { repo.voteRequests.size == 1 }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("11").assertExists()
        assertEquals(1, repo.voteRequests.single().vote)
    }

    @Test
    fun errorStateRetriesAndRecovers() {
        var attempts = 0
        val repo = FakeGalleryCommentsRepository(
            onLoad = { _, _ ->
                attempts += 1
                if (attempts == 1) {
                    AppResult.Failure(AppError.Network())
                } else {
                    AppResult.Success(GalleryCommentsPage(FakeGalleryData.comments(1)))
                }
            },
        )
        setRoute(repo)

        waitForTag("comments_error")
        composeRule.onNodeWithText("重试").performClick()
        waitForText("评论内容 1")
        composeRule.onNodeWithTag("comments_error").assertDoesNotExist()
        assertEquals(2, repo.loadRequests.size)
    }

    @Test
    fun emptyCommentsShowsEmptyStateAction() {
        val repo = FakeGalleryCommentsRepository(
            onLoad = { _, _ -> AppResult.Success(GalleryCommentsPage(emptyList())) },
        )
        setRoute(repo)

        waitForTag("comments_empty")
        composeRule.onNodeWithText("还没有评论").assertExists()
        composeRule.onNodeWithTag("comments_empty").assertExists()
        composeRule.onNodeWithText("写评论").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("回复评论").assertExists()
    }

    @Test
    fun commentRendersLinksAndImagesFromHtml() {
        val rich = GalleryComment(
            id = 1L,
            user = "xyq305077",
            postedAt = "2026-12-21 22:10",
            contentHtml = """看这个 <a href="https://example.com/g/1">链接</a><br/><img src="https://img.example/a.png">""",
            contentText = "看这个 链接",
        )
        val repo = FakeGalleryCommentsRepository(
            onLoad = { _, _ -> AppResult.Success(GalleryCommentsPage(listOf(rich))) },
        )
        setRoute(repo)

        waitForText("看这个 链接")
        composeRule.onNodeWithTag("comment_image_1", useUnmergedTree = true).assertExists()
    }

    @Test
    fun galleryLinkInCommentIsOpenedInApp() {
        var opened: Pair<Long, String>? = null
        val rich = GalleryComment(
            id = 1L,
            user = "xyq305077",
            postedAt = "2026-12-21 22:10",
            contentHtml = """<a href="https://e-hentai.org/g/4431347/3a4209cd7e/">画廊链接</a>""",
            contentText = "画廊链接",
        )
        val repo = FakeGalleryCommentsRepository(
            onLoad = { _, _ -> AppResult.Success(GalleryCommentsPage(listOf(rich))) },
        )
        setRoute(repo, onOpenGallery = { gid, token -> opened = gid to token })

        waitForText("画廊链接")
        composeRule.onNodeWithText("画廊链接").performClick()
        composeRule.waitForIdle()

        assertEquals(4431347L to "3a4209cd7e", opened)
    }

    private fun setRoute(
        repo: FakeGalleryCommentsRepository,
        account: FakeAccountRepository = FakeAccountRepository(signedIn = true),
        onLoginRequired: () -> Unit = {},
        onOpenGallery: (Long, String) -> Unit = { _, _ -> },
        expanded: Boolean = false,
    ) {
        val viewModel = GalleryCommentsViewModel(repo, account)
        composeRule.setContent {
            EmakiTheme(themeMode = FolioThemeMode.Paper) {
                GalleryCommentsRoute(
                    viewModel = viewModel,
                    gid = 1L,
                    token = "tok1",
                    title = "画廊 01",
                    onBack = {},
                    onLoginRequired = onLoginRequired,
                    onOpenGallery = onOpenGallery,
                    compact = !expanded,
                    expanded = expanded,
                )
            }
        }
    }

    private fun waitForText(text: String) {
        composeRule.waitUntil(TIMEOUT) {
            composeRule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun waitForTag(tag: String) {
        composeRule.waitUntil(TIMEOUT) {
            composeRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
        }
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

    companion object {
        private const val TIMEOUT = 5_000L
    }
}
