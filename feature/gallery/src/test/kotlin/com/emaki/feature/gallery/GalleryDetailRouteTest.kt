package com.emaki.feature.gallery

import android.app.Application
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.emaki.core.common.result.AppError
import com.emaki.core.common.result.AppResult
import com.emaki.core.designsystem.theme.EmakiTheme
import com.emaki.core.designsystem.theme.FolioThemeMode
import com.emaki.core.testing.FakeGalleryData
import com.emaki.core.testing.FakeGalleryRepository
import com.emaki.domain.gallery.GalleryDetail
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [36], qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
class GalleryDetailRouteTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun showsCachedThenFreshDetailAndActionsCarryLoadedDetail() {
        val cached = FakeGalleryData.detail(gid = 5, token = "tok5", title = "缓存标题")
        val fresh = FakeGalleryData.detail(gid = 5, token = "tok5", title = "最新标题")
        val gate = CompletableDeferred<Unit>()
        val repo = FakeGalleryRepository().apply {
            onCachedDetail = { cached }
            onDetail = { _, _, _ ->
                gate.await()
                AppResult.Success(fresh)
            }
        }
        val openedReader = mutableListOf<GalleryDetail>()
        val openedComments = mutableListOf<GalleryDetail>()
        val openedPreview = mutableListOf<GalleryDetail>()
        setRoute(
            repo = repo,
            gid = 5,
            token = "tok5",
            callbacks = GalleryDetailCallbacks(
                onOpenReader = { openedReader += it },
                onOpenComments = { openedComments += it },
                onOpenPreview = { openedPreview += it },
            ),
        )

        waitForText("缓存标题")
        gate.complete(Unit)
        waitForText("最新标题")
        composeRule.onNodeWithText("缓存标题").assertDoesNotExist()

        composeRule.onNodeWithTag("detail_read").performScrollTo().performClick()
        assertEquals("最新标题", openedReader.single().title)
        composeRule.onNodeWithTag("detail_all_preview").performScrollTo().performClick()
        assertEquals("最新标题", openedPreview.single().title)
        composeRule.onNodeWithTag("detail_all_comments").performScrollTo().performClick()
        assertEquals("最新标题", openedComments.single().title)
    }

    @Test
    fun errorRetryReloadsAndRecovers() {
        var fail = true
        val repo = FakeGalleryRepository().apply {
            onDetail = { gid, token, _ ->
                if (fail) {
                    AppResult.Failure(AppError.Parse(pageType = "gallery", missingFields = listOf("gallery_unavailable")))
                } else {
                    AppResult.Success(FakeGalleryData.detail(gid = gid, token = token, title = "恢复画廊"))
                }
            }
        }
        setRoute(repo = repo, gid = 9, token = "tok9")

        waitForText("画廊不可用")
        fail = false
        composeRule.onNodeWithText("重试").performClick()
        waitForText("恢复画廊")

        assertEquals(2, repo.detailRequests.size)
        composeRule.onNodeWithText("画廊不可用").assertDoesNotExist()
    }

    private fun setRoute(
        repo: FakeGalleryRepository,
        gid: Long,
        token: String,
        callbacks: GalleryDetailCallbacks = GalleryDetailCallbacks(),
    ) {
        val viewModel = createDetailViewModel(galleryRepository = repo)
        composeRule.setContent {
            EmakiTheme(themeMode = FolioThemeMode.Paper) {
                GalleryDetailRoute(
                    viewModel = viewModel,
                    gid = gid,
                    token = token,
                    callbacks = callbacks,
                )
            }
        }
    }

    private fun waitForText(text: String) {
        composeRule.waitUntil(TIMEOUT) {
            composeRule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private companion object {
        const val TIMEOUT = 5_000L
    }
}
