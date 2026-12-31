package com.emaki.app

import android.app.Application
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import com.emaki.core.designsystem.theme.EmakiTheme
import com.emaki.core.designsystem.theme.FolioThemeMode
import com.emaki.core.testing.FakeGalleryData
import com.emaki.feature.downloads.DownloadsActions
import com.emaki.feature.downloads.DownloadsScreen
import com.emaki.feature.gallery.GalleryDetailActions
import com.emaki.feature.gallery.GalleryDetailScreen
import com.emaki.feature.gallery.GalleryDetailStatus
import com.emaki.feature.gallery.GalleryDetailUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 1080×1920 @ 480dpi = 360×640dp, the narrow phone reported with oversized / clipped UI. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    application = Application::class,
    sdk = [36],
    qualifiers = "zh-rCN-w360dp-h640dp-xxhdpi",
)
class NarrowPhoneViewportTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun themeScalesDensityTo390DpReferenceWidth() {
        var density = 0f
        var fontScale = 0f
        composeRule.setContent {
            EmakiTheme(themeMode = FolioThemeMode.Paper) {
                density = LocalDensity.current.density
                fontScale = LocalDensity.current.fontScale
            }
        }
        composeRule.waitForIdle()
        assertEquals(3f * 360f / 390f, density, 0.001f)
        assertEquals(1f, fontScale, 0.001f)
    }

    @Test
    fun narrowPhoneKeepsDownloadDetailActionsVisible() {
        composeRule.setContent {
            EmakiTheme(themeMode = FolioThemeMode.Paper) {
                DownloadsScreen(
                    state = staticDownloadsState().copy(
                        focusedTaskId = 3L,
                        detailOpen = true,
                        detailPages = staticCompletedDownloadPages(),
                    ),
                    actions = DownloadsActions(),
                    compact = true,
                    expanded = false,
                )
            }
        }
        composeRule.waitForIdle()
        val root = composeRule.onRoot().fetchSemanticsNode().boundsInRoot
        listOf(
            "detail_action_directory",
            "detail_action_share",
            "detail_action_rename",
            "detail_action_open_gallery",
            "detail_action_delete",
        ).forEach { tag ->
            composeRule.onNodeWithTag(tag).assertIsDisplayed()
            val bounds = composeRule.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot
            assertTrue("$tag exceeds viewport: $bounds vs $root", bounds.right <= root.right + 1f)
            assertTrue("$tag has zero width", bounds.width > 1f)
        }
    }

    @Test
    fun narrowPhoneGalleryDetailMatchesReferenceProportions() {
        val detail = FakeGalleryData.detail(
            gid = 1L,
            token = "tok1",
            title = "月下的图书馆",
            isFavorited = true,
            favoriteName = "Favorites 0",
        )
        composeRule.setContent {
            EmakiTheme(themeMode = FolioThemeMode.Paper) {
                GalleryDetailScreen(
                    state = GalleryDetailUiState(
                        gid = 1L,
                        token = "tok1",
                        status = GalleryDetailStatus.Content(detail),
                    ),
                    fallbackTitle = "月下的图书馆",
                    wide = false,
                    compact = true,
                    actions = GalleryDetailActions(),
                )
            }
        }
        composeRule.waitForIdle()
        val scaledDensity = 3f * 360f / 390f
        val root = composeRule.onRoot().fetchSemanticsNode().boundsInRoot
        val cover = composeRule.onNodeWithTag("detail_cover").fetchSemanticsNode().boundsInRoot
        assertEquals(20f * scaledDensity, cover.left, 2f)
        assertEquals(152f * scaledDensity, cover.width, 2f)
        listOf("detail_read", "detail_download", "detail_favorite", "detail_rate").forEach { tag ->
            composeRule.onNodeWithTag(tag).assertIsDisplayed()
            val bounds = composeRule.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot
            assertTrue("$tag exceeds viewport: $bounds vs $root", bounds.right <= root.right + 1f)
        }
    }
}
