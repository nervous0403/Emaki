package com.emaki.app

import android.app.Application
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.emaki.core.common.result.AppError
import com.emaki.core.designsystem.theme.EmakiTheme
import com.emaki.core.designsystem.theme.FolioThemeMode
import com.emaki.core.testing.FakeGalleryData
import com.emaki.domain.gallery.GalleryComment
import com.emaki.feature.gallery.CommentEditorMode
import com.emaki.feature.gallery.CommentEditorState
import com.emaki.feature.gallery.CommentsMessage
import com.emaki.feature.gallery.CommentsStatus
import com.emaki.feature.gallery.CommentsUiState
import com.emaki.feature.gallery.GalleryCommentsActions
import com.emaki.feature.gallery.GalleryCommentsScreen
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, sdk = [36])
class GalleryCommentsScreenshotTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun compactPaper() = capture(FolioThemeMode.Paper, "comments_compact_paper.png", compact = true, expanded = false)

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun compactInk() = capture(FolioThemeMode.Ink, "comments_compact_ink.png", compact = true, expanded = false)

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun compactBlack() = capture(FolioThemeMode.Black, "comments_compact_black.png", compact = true, expanded = false)

    @Test
    @Config(qualifiers = "zh-rCN-w1280dp-h800dp-xhdpi")
    fun expandedPaper() = capture(FolioThemeMode.Paper, "comments_expanded_paper.png", compact = false, expanded = true)

    @Test
    @Config(qualifiers = "zh-rCN-w1280dp-h800dp-xhdpi")
    fun expandedInk() = capture(FolioThemeMode.Ink, "comments_expanded_ink.png", compact = false, expanded = true)

    @Test
    @Config(qualifiers = "zh-rCN-w1280dp-h800dp-xhdpi")
    fun expandedBlack() = capture(FolioThemeMode.Black, "comments_expanded_black.png", compact = false, expanded = true)

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun compactEditorPaper() = capture(
        FolioThemeMode.Paper,
        "comments_compact_editor_paper.png",
        compact = true,
        expanded = false,
        state = contentState().copy(
            editor = CommentEditorState(mode = CommentEditorMode.NEW, text = "写一点感想"),
        ),
    )

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun compactLoginPaper() = capture(
        FolioThemeMode.Paper,
        "comments_compact_login_paper.png",
        compact = true,
        expanded = false,
        state = contentState().copy(signedIn = false, loginPrompt = true),
    )

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun compactErrorPaper() = capture(
        FolioThemeMode.Paper,
        "comments_compact_error_paper.png",
        compact = true,
        expanded = false,
        state = CommentsUiState(
            gid = 1L,
            token = "tok1",
            title = "月下的图书馆",
            status = CommentsStatus.Error(AppError.Offline),
        ),
    )

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun compactEmptyPaper() = capture(
        FolioThemeMode.Paper,
        "comments_compact_empty_paper.png",
        compact = true,
        expanded = false,
        state = CommentsUiState(
            gid = 1L,
            token = "tok1",
            title = "月下的图书馆",
            status = CommentsStatus.Content(emptyList()),
            visibleCount = 0,
            signedIn = true,
        ),
    )

    private fun capture(
        theme: FolioThemeMode,
        fileName: String,
        compact: Boolean,
        expanded: Boolean,
        state: CommentsUiState = contentState(),
    ) {
        composeRule.setContent {
            EmakiTheme(themeMode = theme) {
                GalleryCommentsScreen(
                    state = state,
                    actions = GalleryCommentsActions(),
                    compact = compact,
                    expanded = expanded,
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("src/test/screenshots/$fileName")
    }

    private fun contentState(): CommentsUiState {
        val comments = listOf(
            comment(
                id = 1,
                user = "aoi",
                text = "分镜和光影都很出色，第二层书库那段特别有氛围。",
                score = 42,
                isUploader = true,
                lastEditedAt = "2026-12-22 08:15",
            ),
            comment(
                id = 2,
                user = "reader_hana",
                text = "感谢汉化组，注释整理得很细致。",
                score = 18,
                voteUpEd = true,
                editable = true,
            ),
            FakeGalleryData.comments(count = 2).last(),
            comment(
                id = 4,
                user = "bookworm",
                text = "期待后续章节。",
                score = -1,
                voteDownEd = true,
            ),
        )
        return CommentsUiState(
            gid = 1L,
            token = "tok1",
            title = "月下的图书馆",
            status = CommentsStatus.Content(comments),
            visibleCount = comments.size,
            signedIn = true,
            message = CommentsMessage.Posted,
        )
    }

    private fun comment(
        id: Long,
        user: String,
        text: String,
        score: Int = 0,
        isUploader: Boolean = false,
        editable: Boolean = false,
        voteUpEd: Boolean = false,
        voteDownEd: Boolean = false,
        lastEditedAt: String? = null,
    ) = GalleryComment(
        id = id,
        user = user,
        postedAt = "2026-12-21 22:10",
        contentHtml = "<p>$text</p>",
        contentText = text,
        score = score,
        isUploaderComment = isUploader,
        voteUpEd = voteUpEd,
        voteDownEd = voteDownEd,
        editable = editable,
        lastEditedAt = lastEditedAt,
    )
}
