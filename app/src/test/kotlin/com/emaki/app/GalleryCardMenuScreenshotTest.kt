package com.emaki.app

import android.app.Application
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import com.emaki.core.designsystem.theme.EmakiTheme
import com.emaki.core.designsystem.theme.FolioThemeMode
import com.emaki.core.testing.FakeGalleryData
import com.emaki.feature.gallery.GalleryListStatus
import com.emaki.feature.gallery.GalleryScreen
import com.emaki.feature.gallery.GalleryScreenState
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
class GalleryCardMenuScreenshotTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun galleryCardMenuCompactPaper() = captureMenu(FolioThemeMode.Paper, "card_menu_compact_paper.png")

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun galleryCardMenuCompactInk() = captureMenu(FolioThemeMode.Ink, "card_menu_compact_ink.png")

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun galleryCardMenuCompactBlack() = captureMenu(FolioThemeMode.Black, "card_menu_compact_black.png")

    @Test
    @Config(qualifiers = "zh-rCN-w1280dp-h800dp-xhdpi")
    fun galleryCardMenuExpandedPaper() =
        captureMenu(FolioThemeMode.Paper, "card_menu_expanded_paper.png", expanded = true)

    @Test
    @Config(qualifiers = "zh-rCN-w1280dp-h800dp-xhdpi")
    fun galleryCardMenuExpandedInk() =
        captureMenu(FolioThemeMode.Ink, "card_menu_expanded_ink.png", expanded = true)

    @Test
    @Config(qualifiers = "zh-rCN-w1280dp-h800dp-xhdpi")
    fun galleryCardMenuExpandedBlack() =
        captureMenu(FolioThemeMode.Black, "card_menu_expanded_black.png", expanded = true)

    private fun captureMenu(
        theme: FolioThemeMode,
        fileName: String,
        expanded: Boolean = false,
    ) {
        composeRule.setContent {
            EmakiTheme(themeMode = theme) {
                GalleryScreen(
                    state = GalleryScreenState(
                        items = FakeGalleryData.items(pageIndex = 0, count = 4),
                        listStatus = GalleryListStatus.Content,
                        totalPages = 52,
                    ),
                    onRefresh = {},
                    onRetry = {},
                    onRetryAppend = {},
                    onOpenGallery = {},
                    onJumpToPage = {},
                    onCardMenuAction = { _, _ -> },
                    compact = !expanded,
                    expanded = expanded,
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("gallery_card_1").performTouchInput { longClick() }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("src/test/screenshots/$fileName")
    }
}
