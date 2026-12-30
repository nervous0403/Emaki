package com.emaki.app

import android.app.Application
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import com.emaki.app.ui.EmakiApp
import com.emaki.core.designsystem.theme.EmakiTheme
import com.emaki.core.designsystem.theme.FolioThemeMode
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, sdk = [36])
class EmakiShellScreenshotTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun compactPaper() = capture(WindowWidthSizeClass.Compact, FolioThemeMode.Paper, "shell_compact_paper.png")

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun compactInk() = capture(WindowWidthSizeClass.Compact, FolioThemeMode.Ink, "shell_compact_ink.png")

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun compactBlack() = capture(WindowWidthSizeClass.Compact, FolioThemeMode.Black, "shell_compact_black.png")

    @Test
    @Config(qualifiers = "zh-rCN-w700dp-h900dp-xhdpi")
    fun mediumPaper() = capture(WindowWidthSizeClass.Medium, FolioThemeMode.Paper, "shell_medium_paper.png")

    @Test
    @Config(qualifiers = "zh-rCN-w700dp-h900dp-xhdpi")
    fun mediumInk() = capture(WindowWidthSizeClass.Medium, FolioThemeMode.Ink, "shell_medium_ink.png")

    @Test
    @Config(qualifiers = "zh-rCN-w700dp-h900dp-xhdpi")
    fun mediumBlack() = capture(WindowWidthSizeClass.Medium, FolioThemeMode.Black, "shell_medium_black.png")

    @Test
    @Config(qualifiers = "zh-rCN-w1280dp-h800dp-xhdpi")
    fun expandedPaper() = capture(WindowWidthSizeClass.Expanded, FolioThemeMode.Paper, "shell_expanded_paper.png")

    @Test
    @Config(qualifiers = "zh-rCN-w1280dp-h800dp-xhdpi")
    fun expandedInk() = capture(WindowWidthSizeClass.Expanded, FolioThemeMode.Ink, "shell_expanded_ink.png")

    @Test
    @Config(qualifiers = "zh-rCN-w1280dp-h800dp-xhdpi")
    fun expandedBlack() = capture(WindowWidthSizeClass.Expanded, FolioThemeMode.Black, "shell_expanded_black.png")

    @Test
    @Config(qualifiers = "zh-rCN-w1120dp-h460dp-xhdpi")
    fun shortWidePaper() = capture(WindowWidthSizeClass.Expanded, FolioThemeMode.Paper, "shell_short_wide_paper.png")

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun compactDrawerPaper() =
        captureDrawer(WindowWidthSizeClass.Compact, FolioThemeMode.Paper, "shell_compact_drawer_paper.png")

    @Test
    @Config(qualifiers = "zh-rCN-w390dp-h844dp-xhdpi")
    fun compactDrawerInk() =
        captureDrawer(WindowWidthSizeClass.Compact, FolioThemeMode.Ink, "shell_compact_drawer_ink.png")

    @Test
    @Config(qualifiers = "zh-rCN-w1120dp-h460dp-xhdpi")
    fun shortWideDrawerPaper() =
        captureDrawer(WindowWidthSizeClass.Expanded, FolioThemeMode.Paper, "shell_short_wide_drawer_paper.png")

    @Test
    @Config(qualifiers = "zh-rCN-w1280dp-h800dp-xhdpi")
    fun expandedSelectedDetailPaper() {
        composeRule.setContent {
            EmakiTheme(themeMode = FolioThemeMode.Paper) {
                EmakiApp(
                    widthSizeClass = WindowWidthSizeClass.Expanded,
                    galleryContent = staticGalleryContent(),
                    searchContent = staticSearchContent(),
                    detailContent = staticDetailScreenContent(),
                    commentsContent = staticCommentsContent(),
                    previewContent = staticPreviewContent(),
                    accountContent = staticAccountContent(),
                    webLoginContent = staticWebLoginContent(),
                    libraryContent = staticLibraryContent(),
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("gallery_card_1").performClick()
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("src/test/screenshots/shell_expanded_selected_paper.png")
    }

    private fun capture(
        width: WindowWidthSizeClass,
        theme: FolioThemeMode,
        fileName: String,
    ) {
        setShell(width, theme)
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("src/test/screenshots/$fileName")
    }

    private fun captureDrawer(
        width: WindowWidthSizeClass,
        theme: FolioThemeMode,
        fileName: String,
    ) {
        setShell(width, theme)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("nav_drawer_open").performClick()
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("src/test/screenshots/$fileName")
    }

    private fun setShell(width: WindowWidthSizeClass, theme: FolioThemeMode) {
        composeRule.setContent {
            EmakiTheme(themeMode = theme) {
                EmakiApp(
                    widthSizeClass = width,
                    galleryContent = staticGalleryContent(),
                    searchContent = staticSearchContent(),
                    detailContent = staticDetailContent(),
                    commentsContent = staticCommentsContent(),
                    previewContent = staticPreviewContent(),
                    accountContent = staticAccountContent(),
                    webLoginContent = staticWebLoginContent(),
                    libraryContent = staticLibraryContent(),
                )
            }
        }
    }
}
