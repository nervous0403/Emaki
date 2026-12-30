package com.emaki.app

import android.app.Application
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.emaki.core.designsystem.components.FolioComponentGallery
import com.emaki.core.designsystem.theme.FolioThemeMode
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, sdk = [36], qualifiers = "zh-rCN-w390dp-h1750dp-xhdpi")
class FolioComponentGalleryScreenshotTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun paperGallery() = capture(FolioThemeMode.Paper, "src/test/screenshots/component_gallery_paper.png")

    @Test
    fun inkGallery() = capture(FolioThemeMode.Ink, "src/test/screenshots/component_gallery_ink.png")

    @Test
    fun blackGallery() = capture(FolioThemeMode.Black, "src/test/screenshots/component_gallery_black.png")

    private fun capture(mode: FolioThemeMode, fileName: String) {
        composeRule.setContent {
            FolioComponentGallery(themeMode = mode)
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage(fileName)
    }
}
